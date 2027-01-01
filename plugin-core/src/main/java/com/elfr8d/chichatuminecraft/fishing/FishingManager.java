package com.elfr8d.chichatuminecraft.fishing;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath;
import com.elfr8d.chichatuminecraft.botany.BotanyEffect;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.roulette.OverchargedBookFactory;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Orchestrates the custom fishing expansion:
 * - Overworld custom fish (12 species, weight-based pricing).
 * - La Rinconada glacial fishing (12 species, enchanted books, exclusive +1 overcharged books outside Cúpula Blanca).
 *   Does NOT cancel BlockFormEvent so players must carry torches/lanterns to keep water thawed.
 * - Nether lava fishing (requires Pescador Infernal Lv.11 + ctm:netherite_fishing_rod forged at Herrero Lv.8).
 */
public final class FishingManager implements Listener {

    private static final String RINCONADA_SAFE_REGION = "ctm_rinconada_camp";

    private static final class LavaHookSession {
        final UUID playerUuid;
        final FishHook hook;
        final EquipmentSlot handSlot;
        final int lureLevel;
        final int luckOfSeaLevel;
        final boolean allowed;
        boolean inLava;
        boolean biting;
        long biteAtTick;
        long biteExpireTick;

        LavaHookSession(
            UUID playerUuid,
            FishHook hook,
            EquipmentSlot handSlot,
            int lureLevel,
            int luckOfSeaLevel,
            boolean allowed
        ) {
            this.playerUuid = playerUuid;
            this.hook = hook;
            this.handSlot = handSlot;
            this.lureLevel = lureLevel;
            this.luckOfSeaLevel = luckOfSeaLevel;
            this.allowed = allowed;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, LavaHookSession> lavaSessions = new ConcurrentHashMap<>();
    private BukkitTask lavaTask;
    private long tickCounter = 0L;

    public FishingManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (this.lavaTask == null) {
            this.lavaTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickLavaSessions, 2L, 2L);
        }
    }

    public void stop() {
        if (this.lavaTask != null) {
            this.lavaTask.cancel();
            this.lavaTask = null;
        }
        lavaSessions.clear();
    }

    public boolean isNetheriteFishingRod(ItemStack item) {
        return item != null && ItemUtil.isCustomId(item, FishCatalog.NETHERITE_FISHING_ROD_ID);
    }

    private EquipmentSlot findRodHand(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        if (main.getType() == Material.FISHING_ROD) {
            return EquipmentSlot.HAND;
        }
        ItemStack off = p.getInventory().getItemInOffHand();
        if (off.getType() == Material.FISHING_ROD) {
            return EquipmentSlot.OFF_HAND;
        }
        return null;
    }

    private ItemStack rodInHand(Player p, EquipmentSlot slot) {
        if (slot == EquipmentSlot.OFF_HAND) {
            return p.getInventory().getItemInOffHand();
        }
        return p.getInventory().getItemInMainHand();
    }

    // ==================== WATER FISHING (OVERWORLD & LA RINCONADA) ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFishEvent(PlayerFishEvent event) {
        Player p = event.getPlayer();
        PlayerFishEvent.State state = event.getState();

        if (state == PlayerFishEvent.State.FISHING) {
            handleCast(p, event.getHook());
            return;
        }
        if (state == PlayerFishEvent.State.REEL_IN || state == PlayerFishEvent.State.IN_GROUND) {
            handleLavaReelIn(p);
            return;
        }
        if (state == PlayerFishEvent.State.CAUGHT_FISH) {
            handleWaterCatch(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHookLavaDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof FishHook hook)) return;
        for (LavaHookSession session : lavaSessions.values()) {
            if (session.allowed && session.hook.getUniqueId().equals(hook.getUniqueId())) {
                EntityDamageEvent.DamageCause cause = event.getCause();
                if (cause == EntityDamageEvent.DamageCause.LAVA
                    || cause == EntityDamageEvent.DamageCause.FIRE
                    || cause == EntityDamageEvent.DamageCause.FIRE_TICK
                    || cause == EntityDamageEvent.DamageCause.HOT_FLOOR) {
                    event.setCancelled(true);
                    hook.setFireTicks(0);
                }
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lavaSessions.remove(event.getPlayer().getUniqueId());
    }

    private void handleCast(Player p, FishHook hook) {
        lavaSessions.remove(p.getUniqueId());
        World world = p.getWorld();
        if (world.getEnvironment() != World.Environment.NETHER) {
            return;
        }
        EquipmentSlot slot = findRodHand(p);
        if (slot == null) {
            return;
        }
        ItemStack rod = rodInHand(p, slot);
        int fisherLvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.FISHER_JOB_ID);
        boolean hasNetheriteRod = isNetheriteFishingRod(rod);
        boolean allowed = hasNetheriteRod && fisherLvl >= JobManager.FISHER_MAX_LEVEL;
        int lure = rod.getEnchantmentLevel(Enchantment.LURE);
        int luck = rod.getEnchantmentLevel(Enchantment.LUCK_OF_THE_SEA);
        lavaSessions.put(p.getUniqueId(), new LavaHookSession(p.getUniqueId(), hook, slot, lure, luck, allowed));
    }

    private void handleWaterCatch(PlayerFishEvent event) {
        Player p = event.getPlayer();
        if (!(event.getCaught() instanceof Item caughtItem)) {
            return;
        }
        World world = p.getWorld();
        boolean isRinconada = plugin.isRinconada(world);
        if (!isRinconada && world.getEnvironment() != World.Environment.NORMAL) {
            return;
        }

        // JobManager runs at EventPriority.LOW so anti-AFK pose streak is already updated for this catch
        boolean antiAfk = plugin.jobs() != null && plugin.jobs().isFisherAntiAfkBlocked(p.getUniqueId());
        if (antiAfk) {
            return;
        }

        EquipmentSlot slot = findRodHand(p);
        ItemStack rod = slot != null ? rodInHand(p, slot) : null;
        double luckScore = computePlayerLuckScore(p, rod);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        var eco = plugin.economyConfig();

        if (isRinconada) {
            Location hookLoc = event.getHook().getLocation();
            boolean outsideSafeZone = plugin.wg() == null || !plugin.wg().isInRegion(hookLoc, RINCONADA_SAFE_REGION);
            boolean openWater = event.getHook().isInOpenWater();
            double overchargedChance = FishingMath.computeOverchargedBookChance(
                FishDimension.RINCONADA,
                outsideSafeZone,
                openWater,
                false,
                eco.fishingRinconadaOverchargedBaseChance(),
                luckScore,
                eco.fishingRinconadaOverchargedMaxChance()
            );
            FishingMath.RinconadaLootOutcome outcome = FishingMath.rollRinconadaOutcome(
                eco.fishingCustomChanceRinconada(),
                eco.fishingRinconadaBookBaseChance(),
                overchargedChance,
                false,
                rng.nextDouble()
            );
            switch (outcome) {
                case OVERCHARGED_BOOK -> {
                    OverchargedBookFactory.CreatedBook created = OverchargedBookFactory.createRandomOverchargedBook(
                        rng,
                        "Hallazgo mítico en las aguas heladas de La Rinconada"
                    );
                    caughtItem.setItemStack(created.item());
                    celebrateOverchargedBook(p, created.friendlyLabel());
                }
                case ENCHANTED_BOOK -> {
                    ItemStack book = createRinconadaEnchantedBook(rng, luckScore);
                    caughtItem.setItemStack(book);
                    p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.85f, 1.25f);
                    p.sendActionBar(TextUtil.mm("<#38BDF8>📖 ¡Pescaste un Libro Encantado de La Rinconada!"));
                }
                case CUSTOM_FISH -> {
                    FishRarity rarity = FishingMath.rollRarity(luckScore, rng.nextDouble());
                    if (!outsideSafeZone && rarity == FishRarity.LEGENDARIO) {
                        rarity = FishRarity.RARO;
                    }
                    ItemStack fish = rollAndRecordCustomFish(p, FishDimension.RINCONADA, rarity, rng);
                    if (fish != null) {
                        caughtItem.setItemStack(fish);
                    }
                }
                case VANILLA_FALLBACK -> { /* keep vanilla drop */ }
            }
            return;
        }

        // Overworld custom fish
        if (rng.nextDouble() < eco.fishingCustomChanceOverworld()) {
            FishRarity rarity = FishingMath.rollRarity(luckScore, rng.nextDouble());
            ItemStack fish = rollAndRecordCustomFish(p, FishDimension.OVERWORLD, rarity, rng);
            if (fish != null) {
                caughtItem.setItemStack(fish);
            }
        }
    }

    // ==================== NETHER LAVA FISHING ====================

    private void tickLavaSessions() {
        tickCounter += 2L;
        if (lavaSessions.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, LavaHookSession>> it = lavaSessions.entrySet().iterator();
        while (it.hasNext()) {
            LavaHookSession s = it.next().getValue();
            Player p = Bukkit.getPlayer(s.playerUuid);
            if (p == null || !p.isOnline() || !s.hook.isValid() || s.hook.isDead()
                || p.getWorld().getEnvironment() != World.Environment.NETHER) {
                it.remove();
                continue;
            }
            Location hLoc = s.hook.getLocation();
            Block at = hLoc.getBlock();
            Block below = hLoc.clone().add(0, -0.25, 0).getBlock();
            boolean touchingLava = at.getType() == Material.LAVA || below.getType() == Material.LAVA;
            if (!touchingLava) {
                continue;
            }

            if (!s.allowed) {
                hLoc.getWorld().spawnParticle(Particle.LARGE_SMOKE, hLoc, 8, 0.2, 0.2, 0.2, 0.02);
                p.playSound(p.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 0.7f, 1.1f);
                p.sendActionBar(TextUtil.mm("<#F87171>🔥 Necesitas <#F97316>Pescador Infernal (Nv.11) <#F87171>y <#FACC15>Caña de Pescar de Netherite <#F87171>para pescar en lava."));
                s.hook.remove();
                it.remove();
                continue;
            }

            // Keep hook floating on lava surface and immune to burning
            s.hook.setFireTicks(0);
            if (at.getType() == Material.LAVA) {
                Vector v = s.hook.getVelocity();
                s.hook.setVelocity(new Vector(v.getX() * 0.5, 0.06, v.getZ() * 0.5));
            } else {
                Vector v = s.hook.getVelocity();
                if (v.getY() < 0.0) {
                    s.hook.setVelocity(new Vector(v.getX() * 0.5, 0.0, v.getZ() * 0.5));
                }
            }

            if (!s.inLava) {
                s.inLava = true;
                scheduleNextLavaBite(p, s);
            }

            if (!s.biting) {
                if (tickCounter % 6L == 0L) {
                    hLoc.getWorld().spawnParticle(Particle.FLAME, hLoc.clone().add(0, 0.15, 0), 2, 0.15, 0.05, 0.15, 0.01);
                }
                if (tickCounter >= s.biteAtTick) {
                    s.biting = true;
                    s.biteExpireTick = tickCounter + plugin.economyConfig().fishingLavaBiteWindowTicks();
                    hLoc.getWorld().spawnParticle(Particle.LAVA, hLoc.clone().add(0, 0.2, 0), 14, 0.35, 0.15, 0.35, 0.05);
                    p.playSound(p.getLocation(), Sound.BLOCK_LAVA_POP, 1.0f, 1.25f);
                    p.playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_SPLASH, 0.9f, 0.75f);
                    p.sendActionBar(TextUtil.mm("<#F97316><bold>🔥 ¡PICÓ EN LA LAVA! Recoge la caña ahora</bold>"));
                }
            } else {
                hLoc.getWorld().spawnParticle(Particle.LAVA, hLoc.clone().add(0, 0.2, 0), 4, 0.25, 0.1, 0.25, 0.02);
                if (tickCounter >= s.biteExpireTick) {
                    s.biting = false;
                    scheduleNextLavaBite(p, s);
                }
            }
        }
    }

    private void scheduleNextLavaBite(Player p, LavaHookSession s) {
        var eco = plugin.economyConfig();
        int minWait = eco.fishingLavaMinWaitTicks();
        int maxWait = eco.fishingLavaMaxWaitTicks();
        // Lure reduces wait time (20% per level, floor 35%)
        double lureMult = Math.max(0.35, 1.0 - s.lureLevel * 0.20);
        int adjMin = Math.max(20, (int) Math.round(minWait * lureMult));
        int adjMax = Math.max(adjMin, (int) Math.round(maxWait * lureMult));
        if (plugin.botanyConsume() != null) {
            int botanyLvl = plugin.botanyConsume().getActiveEffectLevel(p.getUniqueId(), BotanyEffect.FISHER_LUCK);
            if (botanyLvl > 0) {
                adjMin = BotanyCombatMath.applyFisherBiteSpeedup(adjMin, botanyLvl);
                adjMax = Math.max(adjMin, BotanyCombatMath.applyFisherBiteSpeedup(adjMax, botanyLvl));
            }
        }
        int delay = adjMin + (adjMax > adjMin ? ThreadLocalRandom.current().nextInt(adjMax - adjMin + 1) : 0);
        s.biteAtTick = tickCounter + delay;
    }

    private void handleLavaReelIn(Player p) {
        LavaHookSession s = lavaSessions.remove(p.getUniqueId());
        if (s == null || !s.allowed || !s.biting) {
            return;
        }
        ItemStack rod = rodInHand(p, s.handSlot);
        if (!isNetheriteFishingRod(rod)) {
            return;
        }
        damageRod(p, s.handSlot, rod);

        boolean antiAfk = plugin.jobs() != null && plugin.jobs().recordAndCheckFisherAntiAfk(p);
        if (antiAfk) {
            p.sendActionBar(TextUtil.mm("<#F87171>⚓ Anti-AFK: muévete o gira la cámara para seguir pescando en lava."));
        } else if (plugin.jobs() != null) {
            plugin.jobs().rewardFisherCatch(p, 1.35);
        }

        double luckScore = computePlayerLuckScore(p, rod);
        var eco = plugin.economyConfig();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double scrapChance = FishingMath.computeNetheriteScrapChance(
            eco.fishingNetherScrapBaseChance(),
            luckScore,
            eco.fishingNetherScrapMaxChance()
        );
        FishingMath.NetherLootOutcome outcome = FishingMath.rollNetherOutcome(
            eco.fishingCustomChanceNether(),
            eco.fishingNetherCookedChance(),
            scrapChance,
            antiAfk,
            rng.nextDouble()
        );

        ItemStack reward;
        switch (outcome) {
            case NETHERITE_SCRAP -> {
                reward = new ItemStack(Material.NETHERITE_SCRAP, 1);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.3f);
                p.sendMessage(TextUtil.msg("<#F97316>🔥 <#FACC15><bold>¡INCREÍBLE!</bold> <#CBD5E1>Pescaste un <#A855F7>Fragmento de Netherite <#CBD5E1>en la lava."));
                Bukkit.broadcast(TextUtil.msg("<#F97316>🔥 <#FACC15>" + p.getName() + " <#CBD5E1>pescó un <#A855F7>Fragmento de Netherite <#CBD5E1>en el Nether."));
            }
            case CUSTOM_FISH -> {
                FishRarity rarity = FishingMath.rollRarity(luckScore, rng.nextDouble());
                reward = rollAndRecordCustomFish(p, FishDimension.NETHER, rarity, rng);
                if (reward == null) {
                    reward = new ItemStack(Material.COOKED_SALMON, 1);
                }
            }
            case COOKED_OVERWORLD_FISH -> {
                Material mat = rng.nextBoolean() ? Material.COOKED_COD : Material.COOKED_SALMON;
                int qty = rng.nextInt(1, 3);
                reward = new ItemStack(mat, qty);
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.15f);
            }
            default -> {
                reward = rollNetherLootItem(rng);
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.75f, 1.1f);
            }
        }

        giveFireSafe(p, reward);
        p.giveExp(rng.nextInt(2, 7));
    }

    private void damageRod(Player p, EquipmentSlot slot, ItemStack rod) {
        int unbreaking = rod.getEnchantmentLevel(Enchantment.UNBREAKING);
        if (unbreaking > 0 && ThreadLocalRandom.current().nextInt(unbreaking + 1) != 0) {
            return;
        }
        ItemMeta meta = rod.getItemMeta();
        if (meta instanceof Damageable dmg) {
            int maxDmg = dmg.hasMaxDamage() ? dmg.getMaxDamage() : rod.getType().getMaxDurability();
            int next = dmg.getDamage() + 1;
            if (next >= maxDmg) {
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.9f, 1.0f);
                if (slot == EquipmentSlot.OFF_HAND) {
                    p.getInventory().setItemInOffHand(null);
                } else {
                    p.getInventory().setItemInMainHand(null);
                }
            } else {
                dmg.setDamage(next);
                rod.setItemMeta(meta);
            }
        }
    }

    private void giveFireSafe(Player p, ItemStack item) {
        if (item == null || item.getType().isAir()) return;
        var leftovers = p.getInventory().addItem(item);
        for (ItemStack left : leftovers.values()) {
            Item dropped = p.getWorld().dropItemNaturally(p.getLocation(), left);
            dropped.setInvulnerable(true);
            dropped.setFireTicks(0);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (dropped.isValid()) {
                    dropped.setInvulnerable(false);
                }
            }, 100L);
        }
    }

    // ==================== HELPERS ====================

    private double computePlayerLuckScore(Player p, ItemStack rod) {
        double luck = 0.0;
        if (rod != null && !rod.getType().isAir()) {
            luck += rod.getEnchantmentLevel(Enchantment.LUCK_OF_THE_SEA);
        }
        int fisherLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.FISHER_JOB_ID) : 0;
        luck += fisherLvl * 0.25;
        if (plugin.botanyConsume() != null) {
            luck += plugin.botanyConsume().getActiveEffectLevel(p.getUniqueId(), BotanyEffect.FISHER_LUCK) * 0.75;
        }
        return luck;
    }

    private ItemStack rollAndRecordCustomFish(Player p, FishDimension dimension, FishRarity rarity, ThreadLocalRandom rng) {
        List<FishSpecies> pool = FishCatalog.byDimensionAndRarity(dimension, rarity);
        if (pool.isEmpty()) {
            pool = FishCatalog.byDimension(dimension);
        }
        if (pool.isEmpty()) {
            return null;
        }
        FishSpecies species = pool.get(rng.nextInt(pool.size()));
        double weightKg = FishingMath.rollWeightKg(species.avgWeightKg(), rng.nextDouble(), rng.nextDouble());
        ItemStack fish = FishItemFactory.buildCustomFish(species, weightKg);
        FishingMath.SizeTier tier = FishingMath.classifyWeightTier(weightKg, species.avgWeightKg());

        if (plugin.db() != null) {
            plugin.db().recordFishCatch(p.getUniqueId(), species, weightKg);
        }

        String prefix = rarity.colorTag() + species.displayName() + " <#F8FAFC>(" + FishItemFactory.formatWeight(weightKg) + " kg " + tier.colorTag() + tier.displayName() + "<#F8FAFC>)";
        if (rarity == FishRarity.LEGENDARIO) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
            p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1.2, 0), 24, 0.6, 0.6, 0.6, 0.15);
            Bukkit.broadcast(TextUtil.msg("<#FACC15>★ <bold>¡PESCA LEGENDARIA!</bold> <#38BDF8>" + p.getName() + " <#CBD5E1>capturó " + prefix));
        } else if (rarity == FishRarity.EPICO) {
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
            p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1.1, 0), 12, 0.4, 0.4, 0.4, 0.05);
            p.sendActionBar(TextUtil.mm("<#A855F7>✨ ¡Pez Épico! " + prefix));
        } else {
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, rarity == FishRarity.RARO ? 1.35f : 1.05f);
            p.sendActionBar(TextUtil.mm("🎣 Capturaste: " + prefix));
        }
        return fish;
    }

    private void celebrateOverchargedBook(Player p, String friendlyLabel) {
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.95f);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1.2, 0), 30, 0.7, 0.7, 0.7, 0.12);
        p.sendMessage(TextUtil.msg("<#FACC15>✦ <bold>¡HALLAZGO MÍTICO!</bold> <#CBD5E1>Pescaste un <#38BDF8>" + friendlyLabel + " <#CBD5E1>en La Rinconada."));
        Bukkit.broadcast(TextUtil.msg("<#38BDF8>❄ <#FACC15>" + p.getName() + " <#CBD5E1>pescó un <#FACC15><bold>" + friendlyLabel + "</bold> <#CBD5E1>en La Rinconada!"));
    }

    private ItemStack createRinconadaEnchantedBook(ThreadLocalRandom rng, double luckScore) {
        Enchantment[] pool = {
            Enchantment.SHARPNESS, Enchantment.PROTECTION, Enchantment.EFFICIENCY,
            Enchantment.UNBREAKING, Enchantment.FORTUNE, Enchantment.LOOTING,
            Enchantment.FEATHER_FALLING, Enchantment.POWER, Enchantment.RESPIRATION,
            Enchantment.DEPTH_STRIDER, Enchantment.MENDING, Enchantment.SILK_TOUCH,
            Enchantment.LUCK_OF_THE_SEA, Enchantment.LURE
        };
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        ItemMeta raw = book.getItemMeta();
        if (raw instanceof EnchantmentStorageMeta meta) {
            int rolls = luckScore >= 4.0 && rng.nextDouble() < 0.25 ? 2 : 1;
            List<Enchantment> picked = new ArrayList<>();
            for (int i = 0; i < rolls; i++) {
                Enchantment ench = pool[rng.nextInt(pool.length)];
                if (picked.contains(ench)) continue;
                picked.add(ench);
                int max = ench.getMaxLevel();
                int min = Math.max(1, max - 2);
                int lvl = min + rng.nextInt(max - min + 1);
                meta.addStoredEnchant(ench, lvl, false);
            }
            book.setItemMeta(meta);
        }
        return book;
    }

    private ItemStack rollNetherLootItem(ThreadLocalRandom rng) {
        return switch (rng.nextInt(10)) {
            case 0 -> new ItemStack(Material.MAGMA_CREAM, rng.nextInt(1, 3));
            case 1 -> new ItemStack(Material.BLAZE_ROD, 1);
            case 2 -> new ItemStack(Material.GHAST_TEAR, 1);
            case 3 -> new ItemStack(Material.QUARTZ, rng.nextInt(2, 6));
            case 4 -> new ItemStack(Material.GOLD_INGOT, rng.nextInt(1, 3));
            case 5 -> new ItemStack(Material.GOLD_NUGGET, rng.nextInt(4, 10));
            case 6 -> new ItemStack(Material.CRYING_OBSIDIAN, rng.nextInt(1, 3));
            case 7 -> new ItemStack(Material.NETHER_WART, rng.nextInt(2, 5));
            case 8 -> new ItemStack(Material.EXPERIENCE_BOTTLE, rng.nextInt(1, 3));
            default -> new ItemStack(Material.BLACKSTONE, rng.nextInt(3, 8));
        };
    }
}
