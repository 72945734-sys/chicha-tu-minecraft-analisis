package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Controles en combate, estaciones físicas, consumibles de maná y Meditación con báculo (SPEC_SORCERY §2.2 y §7.1).
 * NUNCA usa ignoreCancelled = true en PlayerInteractEvent (RIGHT_CLICK_AIR llega cancelado en Paper 26.3).
 */
public final class SorceryCombatListener implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final SpellVmExecutor vm;
    private final SorceryGuiManager gui;
    private final SorceryAltarManager altar;

    private final Map<UUID, Long> potionCooldownMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCombatMs = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastPosByPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> cachedManaCrystals = new ConcurrentHashMap<>();
    private BukkitTask meditationTask;

    public SorceryCombatListener(ChichaTuMinecraftCore plugin, SpellVmExecutor vm, SorceryGuiManager gui, SorceryAltarManager altar) {
        this.plugin = plugin;
        this.vm = vm;
        this.gui = gui;
        this.altar = altar;
    }

    public void start() {
        if (meditationTask != null) meditationTask.cancel();
        meditationTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickMeditationAndStats, 10L, 10L);
    }

    public void stop() {
        if (meditationTask != null) {
            meditationTask.cancel();
            meditationTask = null;
        }
        potionCooldownMs.clear();
        lastCombatMs.clear();
        lastPosByPlayer.clear();
        cachedManaCrystals.clear();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;
        Action action = event.getAction();

        // Estaciones físicas
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            String blockId = getCustomBlockId(event.getClickedBlock());
            if (SorceryRecipeCatalog.RUNIC_LOOM_BLOCK.equals(blockId)) {
                event.setCancelled(true);
                gui.openLoom(p);
                return;
            }
            if (SorceryRecipeCatalog.TRANSMUTATION_TABLE_BLOCK.equals(blockId)) {
                event.setCancelled(true);
                gui.openTransmutation(p);
                return;
            }
            if (SorceryRecipeCatalog.ARCANE_ALTAR_BLOCK.equals(blockId) && altar != null) {
                event.setCancelled(true);
                altar.handleAltarInteract(p, event.getClickedBlock(), p.getInventory().getItemInMainHand());
                return;
            }
        }

        ItemStack held = p.getInventory().getItemInMainHand();
        String cid = ItemUtil.getCustomId(held);

        if (cid != null) {
            // Consumibles de maná
            if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
                if (handleManaConsumable(p, held, cid)) {
                    event.setCancelled(true);
                    return;
                }
            }

            // Varita / Báculo
            SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(cid);
            if (spec != null) {
                // Auto-migración sin pérdida de cobalt_staff / amaru_staff existentes
                SorceryMetadata.ensureClassicStaffMigrated(held);
                if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
                    event.setCancelled(true);
                    if (p.isSneaking() && action == Action.RIGHT_CLICK_AIR) {
                        gui.openLoom(p);
                        return;
                    }
                    List<SpellProgram> slots = SorceryMetadata.readStaffSlots(held, spec);
                    int active = SorceryMetadata.getActiveStaffSlot(held, spec);
                    SpellProgram sp = slots.get(active);
                    if (sp == null) {
                        p.sendActionBar(TextUtil.mm("<#94A3B8>Ranura #" + (active + 1) + " vacía. <#38BDF8>Shift+Clic Der. <#94A3B8>para programar."));
                        return;
                    }
                    String wandUid = SorceryMetadata.getOrCreateStaffUid(held);
                    vm.cast(p, sp, spec, SorceryMetadata.readStaffEssences(held), wandUid);
                    return;
                }
                if (p.isSneaking() && (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK)) {
                    event.setCancelled(true);
                    List<SpellProgram> slots = SorceryMetadata.readStaffSlots(held, spec);
                    SpellProgram sp = slots.get(SorceryMetadata.getActiveStaffSlot(held, spec));
                    if (sp != null) {
                        vm.toggleLoop(p, sp, spec);
                    }
                    return;
                }
            }

            // Pergamino compilado
            if ((action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)
                && SorceryRecipeCatalog.SPELL_SCROLL.equals(cid) && SorceryMetadata.isCompiledScroll(held)) {
                event.setCancelled(true);
                SpellProgram sp = SorceryMetadata.readScrollProgram(held);
                if (sp == null) return;
                if (vm.cast(p, sp, null)) {
                    int rem = SorceryMetadata.decrementScrollCharge(held);
                    if (rem <= 0) {
                        p.getInventory().setItemInMainHand(null);
                        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.8f, 0.6f);
                        p.sendActionBar(TextUtil.mm("<#94A3B8>El pergamino se consumió en cenizas arcanas."));
                    }
                }
                return;
            }
        }

        // Disparador Spellsword ON_RIGHT_CLICK en armas vanilla o custom imbuidas
        if ((action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)
            && !p.isSneaking() && !held.getType().isAir()) {
            if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && event.getClickedBlock().getType().isInteractable()) {
                return;
            }
            SpellProgram rcProg = SorceryMetadata.readImbueTriggerProgram(held);
            if (rcProg != null && rcProg.imbueTrigger() == SpellMode.ImbueTrigger.ON_RIGHT_CLICK) {
                boolean fired = vm.castImbued(p, rcProg, null, null);
                if (fired && p.getInventory().getItemInOffHand().getType() != org.bukkit.Material.SHIELD) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p) || p.isSneaking()) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(hand));
        if (spec == null || spec.savedSpells() <= 1) return;

        event.setCancelled(true);
        int cur = SorceryMetadata.getActiveStaffSlot(hand, spec);
        int next = (cur + 1) % spec.savedSpells();
        SorceryMetadata.setActiveStaffSlot(hand, next, spec);
        SpellProgram sp = SorceryMetadata.readStaffSlots(hand, spec).get(next);
        String label = sp == null ? "Vacía" : ("T" + sp.maxTier() + " · " + String.format("%.0fM", sp.estimatedMana()));
        p.sendActionBar(TextUtil.mm("<#C084FC>✦ Ranura #" + (next + 1) + ": <#F8FAFC>" + label));
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.6f, 1.35f);
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        syncStats(event.getPlayer());
        vm.stopLoop(event.getPlayer().getUniqueId(), false);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) syncStats(p);
            }, 1L);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (plugin.sorcery() != null && plugin.sorcery().repository() != null) {
            cachedManaCrystals.put(p.getUniqueId(), plugin.sorcery().repository().getManaCrystalCount(p.getUniqueId()));
        }
        syncStats(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        vm.clearPlayer(uuid);
        lastCombatMs.remove(uuid);
        lastPosByPlayer.remove(uuid);
        potionCooldownMs.remove(uuid);
        cachedManaCrystals.remove(uuid);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) {
            lastCombatMs.put(p.getUniqueId(), System.currentTimeMillis());
            plugin.mana().setMeditationRegen(p.getUniqueId(), 0.0);

            // Resistencia elemental de armadura imbuida (cap global 45%) + Resistencia Mágica de Trims Evolucionados (cap 48%)
            SorceryElement incoming = mapDamageCauseToElement(event.getCause());
            if (incoming != null) {
                double resist = 0.0;
                for (ItemStack armor : p.getInventory().getArmorContents()) {
                    if (SorceryMetadata.readImbueElement(armor) == incoming) {
                        resist += SorceryElement.armorResistanceRatio(SorceryMetadata.readImbueElementTier(armor));
                    }
                }
                double finalDamage = event.getDamage();
                if (resist > 0.0) {
                    finalDamage *= (1.0 - Math.min(SorceryElement.MAX_ARMOR_ELEMENT_RESISTANCE, resist));
                }
                if (plugin.armorSets() != null) {
                    double trimMagicRes = plugin.armorSets().getTrimMagicResistance(p.getUniqueId());
                    if (trimMagicRes > 0.0) {
                        finalDamage *= (1.0 - trimMagicRes);
                    }
                }
                event.setDamage(finalDamage);
            }

            // Trigger reactivo ON_DAMAGED en armadura imbuida
            if (AuthBridge.isAuthenticated(p)) {
                for (ItemStack armor : p.getInventory().getArmorContents()) {
                    SpellProgram prog = SorceryMetadata.readImbueTriggerProgram(armor);
                    if (prog != null && prog.imbueTrigger() == SpellMode.ImbueTrigger.ON_DAMAGED) {
                        vm.castImbued(p, prog, p, p.getLocation());
                        break;
                    }
                }
            }
        }
    }

    @EventHandler
    public void onDealDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) {
            lastCombatMs.put(p.getUniqueId(), System.currentTimeMillis());
            plugin.mana().setMeditationRegen(p.getUniqueId(), 0.0);
            if (!AuthBridge.isAuthenticated(p) || !(event.getEntity() instanceof org.bukkit.entity.LivingEntity victim)) return;

            ItemStack weapon = p.getInventory().getItemInMainHand();
            SorceryElement el = SorceryMetadata.readImbueElement(weapon);
            int elTier = SorceryMetadata.readImbueElementTier(weapon);
            if (el != null && elTier > 0) {
                double bonus = (victim instanceof Player)
                    ? SorceryElement.weaponFlatPvpBonus(elTier)
                    : SorceryElement.weaponFlatPveBonus(elTier);
                event.setDamage(event.getDamage() + bonus);
            }
            SpellProgram onHitProg = SorceryMetadata.readImbueTriggerProgram(weapon);
            if (onHitProg != null && onHitProg.imbueTrigger() == SpellMode.ImbueTrigger.ON_HIT) {
                vm.castImbued(p, onHitProg, victim, victim.getLocation());
            }
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !AuthBridge.isAuthenticated(killer)) return;
        ItemStack weapon = killer.getInventory().getItemInMainHand();
        SpellProgram onKillProg = SorceryMetadata.readImbueTriggerProgram(weapon);
        if (onKillProg != null && onKillProg.imbueTrigger() == SpellMode.ImbueTrigger.ON_KILL) {
            vm.castImbued(killer, onKillProg, killer, event.getEntity().getLocation());
        }
        // Drops arcanos comunes en mobs (3% chance de piedra rúnica, tinta arcana o amatista cargada)
        if (!(event.getEntity() instanceof Player)
            && !event.getEntity().getScoreboardTags().contains("ctm_spawner_mob")
            && java.util.concurrent.ThreadLocalRandom.current().nextDouble() < 0.03) {
            String[] pool = {
                SorceryRecipeCatalog.BLANK_RUNE_STONE,
                SorceryRecipeCatalog.ARCANE_INK,
                SorceryRecipeCatalog.CHARGED_AMETHYST
            };
            String dropId = pool[java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.length)];
            event.getDrops().add(ItemUtil.buildItem(dropId, 1));
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;
        if (vm.isInside3x3Mine(event.getBlock().getLocation())) return;
        SpellProgram onMineProg = SorceryMetadata.readImbueTriggerProgram(p.getInventory().getItemInMainHand());
        if (onMineProg != null && onMineProg.imbueTrigger() == SpellMode.ImbueTrigger.ON_MINE) {
            vm.castImbued(p, onMineProg, p, event.getBlock().getLocation().add(0.5, 0.5, 0.5));
        }
    }

    private static SorceryElement mapDamageCauseToElement(EntityDamageEvent.DamageCause cause) {
        return switch (cause) {
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR -> SorceryElement.FIRE;
            case FREEZE -> SorceryElement.ICE;
            case LIGHTNING -> SorceryElement.LIGHTNING;
            case FALL -> SorceryElement.GRAVITY;
            case WITHER, MAGIC -> SorceryElement.UMBRA;
            default -> null;
        };
    }

    public void syncStats(Player p) {
        if (p == null || !p.isOnline()) return;
        UUID uuid = p.getUniqueId();
        int sorcLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, JobManager.SORCERER_JOB_ID) : 0;
        SorceryMath.StaffSpec staff = SorceryMath.getStaffSpec(ItemUtil.getCustomId(p.getInventory().getItemInMainHand()));
        SorceryMath.GrimoireSpec grim = SorceryMath.getGrimoireSpec(ItemUtil.getCustomId(p.getInventory().getItemInOffHand()));
        double imbueMana = 0.0;
        double imbueRegen = 0.0;
        for (ItemStack armor : p.getInventory().getArmorContents()) {
            int sealTier = SorceryMetadata.readImbueManaSealTier(armor);
            if (sealTier > 0) {
                imbueMana += SorceryElement.manaSealMaxBonus(sealTier);
                imbueRegen += SorceryElement.manaSealRegenBonus(sealTier);
            }
        }
        plugin.mana().setSorceryEquipmentStats(
            uuid,
            JobManager.sorcererMaxManaBonus(sorcLvl),
            JobManager.sorcererRegenBonus(sorcLvl),
            grim != null ? grim.bonusMana() : 0.0,
            grim != null ? grim.bonusRegenPerSec() : 0.0,
            staff != null ? staff.bonusMana() : 0.0,
            staff != null ? staff.bonusRegenPerSec() : 0.0,
            imbueMana,
            imbueRegen
        );
        Integer crystals = cachedManaCrystals.get(uuid);
        if (crystals == null && plugin.sorcery() != null && plugin.sorcery().repository() != null) {
            crystals = plugin.sorcery().repository().getManaCrystalCount(uuid);
            cachedManaCrystals.put(uuid, crystals);
        }
        if (crystals != null) {
            plugin.mana().setCrystalManaCount(uuid, crystals);
        }
    }

    private boolean handleManaConsumable(Player p, ItemStack held, String cid) {
        UUID uuid = p.getUniqueId();
        long now = System.currentTimeMillis();
        Long cdUntil = potionCooldownMs.get(uuid);
        if (cdUntil != null && now < cdUntil) {
            if (SorceryRecipeCatalog.MANA_POTION_MINOR.equals(cid)
                || SorceryRecipeCatalog.MANA_ELIXIR_REFINED.equals(cid)
                || SorceryRecipeCatalog.ARCANE_OVERLOAD_NECTAR.equals(cid)
                || SorceryRecipeCatalog.MEDITATION_INCENSE.equals(cid)) {
                p.sendActionBar(TextUtil.mm("<#FACC15>⏳ Espera " + String.format("%.1fs", (cdUntil - now) / 1000.0)));
                return true;
            }
            return false;
        }
        return switch (cid) {
            case SorceryRecipeCatalog.MANA_POTION_MINOR -> {
                plugin.mana().addMana(uuid, 65.0);
                potionCooldownMs.put(uuid, now + 12_000L);
                consumeOne(held);
                p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 0.8f, 1.25f);
                p.sendActionBar(TextUtil.mm("<#38BDF8>+65 Maná restaurado"));
                yield true;
            }
            case SorceryRecipeCatalog.MANA_ELIXIR_REFINED -> {
                plugin.mana().addMana(uuid, 150.0);
                plugin.mana().applyTemporaryRegen(uuid, 6.0, 20_000L);
                potionCooldownMs.put(uuid, now + 25_000L);
                consumeOne(held);
                p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 0.85f, 1.05f);
                p.sendActionBar(TextUtil.mm("<#38BDF8>+150 Maná · +6/s regen (20s)"));
                yield true;
            }
            case SorceryRecipeCatalog.ARCANE_OVERLOAD_NECTAR -> {
                plugin.mana().applyTemporaryOvermana(uuid, 120.0, 30_000L);
                plugin.mana().addMana(uuid, 240.0);
                potionCooldownMs.put(uuid, now + 45_000L);
                consumeOne(held);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.35f);
                p.sendActionBar(TextUtil.mm("<#E879F9>⚡ Néctar Arcano: +240 Maná · +120 Sobremaná máx. (30s)"));
                yield true;
            }
            case SorceryRecipeCatalog.MEDITATION_INCENSE -> {
                potionCooldownMs.put(uuid, now + 60_000L);
                consumeOne(held);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CAMPFIRE_CRACKLE, SoundCategory.PLAYERS, 0.8f, 1.2f);
                for (Player nearby : p.getWorld().getPlayers()) {
                    if (nearby.getLocation().distanceSquared(p.getLocation()) <= 16.0) {
                        plugin.mana().applyTemporaryRegen(nearby.getUniqueId(), 10.0, 25_000L);
                        nearby.sendActionBar(TextUtil.mm("<#C084FC>✦ Incienso de Meditación: +10 Maná/s (25s)"));
                    }
                }
                yield true;
            }
            case SorceryRecipeCatalog.MANA_CRYSTAL_CORE -> {
                if (plugin.sorcery() == null || plugin.sorcery().repository() == null) {
                    yield false;
                }
                int nextCount = plugin.sorcery().repository().tryConsumeManaCrystal(uuid, SorceryMath.MAX_MANA_CRYSTAL_CORES);
                if (nextCount < 0) {
                    p.sendMessage(TextUtil.msg("<#FACC15>✦ Ya alcanzaste el máximo permanente de Cristales de Maná (<#38BDF8>"
                        + SorceryMath.MAX_MANA_CRYSTAL_CORES + "/" + SorceryMath.MAX_MANA_CRYSTAL_CORES + "<#FACC15>: +100 Maná / +2.5/s)."));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 1.0f);
                    yield true;
                }
                cachedManaCrystals.put(uuid, nextCount);
                plugin.mana().setCrystalManaCount(uuid, nextCount);
                consumeOne(held);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85f, 1.25f);
                p.getWorld().spawnParticle(org.bukkit.Particle.END_ROD, p.getLocation().add(0, 1.2, 0), 22, 0.45, 0.5, 0.45, 0.04);
                p.sendMessage(TextUtil.msg("<#38BDF8>✦ Cristal de Maná absorbido: <#4ADE80>+20 Maná máx. y +0.5/s regen permanentes <#94A3B8>("
                    + nextCount + "/" + SorceryMath.MAX_MANA_CRYSTAL_CORES + ")."));
                yield true;
            }
            default -> false;
        };
    }

    private void tickMeditationAndStats() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            syncStats(p);
            Location prev = lastPosByPlayer.put(uuid, p.getLocation().clone());
            boolean still = prev != null && prev.getWorld() == p.getWorld() && prev.distanceSquared(p.getLocation()) < 0.04;
            boolean outOfCombat = (now - lastCombatMs.getOrDefault(uuid, 0L)) >= 5_000L;
            SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(ItemUtil.getCustomId(p.getInventory().getItemInMainHand()));
            if (p.isSneaking() && still && outOfCombat && spec != null) {
                plugin.mana().setMeditationRegen(uuid, spec.meditationRegenPerSec());
            } else {
                plugin.mana().setMeditationRegen(uuid, 0.0);
            }
        }
    }

    private static void consumeOne(ItemStack stack) {
        if (stack != null && stack.getAmount() > 0) {
            stack.setAmount(stack.getAmount() - 1);
        }
    }

    private static String getCustomBlockId(Block block) {
        try {
            ImmutableBlockState state = CraftEngineBlocks.getCustomBlockState(block);
            return state != null ? state.owner().value().id().asString() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
