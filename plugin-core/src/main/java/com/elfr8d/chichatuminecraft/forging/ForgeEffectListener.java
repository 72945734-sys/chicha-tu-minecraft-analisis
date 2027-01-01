package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockPlaceEvent;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Central runtime executor for all 14 Block 5C Forge Special Effects:
 * - WEAPON (6): SANGUINARIO, VERDUGO, MATAGIGANTES, FILO_CRITICO, PULSO_ARCANO, INQUEBRANTABLE
 * - ARMOR  (5): ALIENTO_ANDINO, BALUARTE, ESPINAS_APU, PASO_LIGERO, VIGOR
 * - TOOL   (3): VETA_FERTIL, TEMPLADO, IMPULSO
 */
public final class ForgeEffectListener implements Listener {

    public static final NamespacedKey KEY_FORGE_PASO_LIGERO_SPEED = new NamespacedKey("ctm", "forge_paso_ligero_speed");
    private static final NamespacedKey KEY_PLACED_BLOCKS_CHUNK = new NamespacedKey("ctm", "forge_placed_blocks");
    private static final int MAX_CHUNK_PLACED_ENTRIES = 256;
    private static final int MAX_MEM_PLACED_ENTRIES = 8_192;

    public record ArmorForgeSummary(
        double alientoReduction,
        double baluarteReduction,
        double espinasRatio,
        double pasoLigeroSpeed,
        double vigorRawHp
    ) {
        public static final ArmorForgeSummary EMPTY = new ArmorForgeSummary(0.0, 0.0, 0.0, 0.0, 0.0);
    }

    private record ActiveItemEffect(ForgeEffect effect, int tier) {}

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, ArmorForgeSummary> armorCache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> sanguinarioLastTrigger = new ConcurrentHashMap<>();
    private final Map<UUID, ForgeEffectMath.ImpulsoChainState> impulsoStates = new ConcurrentHashMap<>();
    private final Set<String> recentPlayerPlacedBlocks = ConcurrentHashMap.newKeySet();

    public ForgeEffectListener(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void stop() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            clearPlayerModifiers(p);
        }
        armorCache.clear();
        sanguinarioLastTrigger.clear();
        impulsoStates.clear();
        recentPlayerPlacedBlocks.clear();
    }

    // ==================== PUBLIC / HOOK HELPERS ====================

    /**
     * Returns the Pulso Arcano cooldown reduction ratio [0.0..0.22] for the equipped weapon.
     */
    public static double getPulsoArcanoCooldownReduction(ItemStack mainHand) {
        ActiveItemEffect active = readActiveEffect(mainHand, ForgeCategory.WEAPON);
        if (active == null || active.effect() != ForgeEffect.PULSO_ARCANO) {
            return 0.0;
        }
        return ForgeEffectMath.getPulsoArcanoCooldownReduction(active.tier());
    }

    public double getAlientoAndinoReduction(UUID uuid) {
        return armorCache.getOrDefault(uuid, ArmorForgeSummary.EMPTY).alientoReduction();
    }

    public ArmorForgeSummary getArmorSummary(Player player) {
        if (player == null) {
            return ArmorForgeSummary.EMPTY;
        }
        return armorCache.computeIfAbsent(player.getUniqueId(), id -> computeArmorSummary(player));
    }

    /**
     * Recomputes all 5 armor forge effects across the player's 4 armor slots,
     * updating Paso Ligero speed modifier and Vigor max health modifier (strictly <= 30.0 HP).
     */
    public void recalculateArmor(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        ArmorForgeSummary summary = computeArmorSummary(player);
        armorCache.put(player.getUniqueId(), summary);
        applyPasoLigeroSpeedModifier(player, summary.pasoLigeroSpeed());
        ArmorSetManager.applyVigorHealthModifier(player, summary.vigorRawHp());
    }

    private ArmorForgeSummary computeArmorSummary(Player player) {
        List<Integer> aliento = new ArrayList<>(4);
        List<Integer> baluarte = new ArrayList<>(4);
        List<Integer> espinas = new ArrayList<>(4);
        List<Integer> paso = new ArrayList<>(4);
        List<Integer> vigor = new ArrayList<>(4);

        ItemStack[] armor = player.getInventory().getArmorContents();
        for (ItemStack piece : armor) {
            ActiveItemEffect active = readActiveEffect(piece, ForgeCategory.ARMOR);
            if (active == null) {
                continue;
            }
            switch (active.effect()) {
                case ALIENTO_ANDINO -> aliento.add(active.tier());
                case BALUARTE -> baluarte.add(active.tier());
                case ESPINAS_APU -> espinas.add(active.tier());
                case PASO_LIGERO -> paso.add(active.tier());
                case VIGOR -> vigor.add(active.tier());
                default -> {}
            }
        }

        return new ArmorForgeSummary(
            ForgeEffectMath.computeAlientoAndinoTotalReduction(aliento),
            ForgeEffectMath.computeBaluarteTotalReduction(baluarte),
            ForgeEffectMath.computeEspinasApuTotalRatio(espinas),
            ForgeEffectMath.computePasoLigeroTotalSpeedBonus(paso),
            ForgeEffectMath.computeVigorTotalRawHp(vigor)
        );
    }

    private static void applyPasoLigeroSpeedModifier(Player player, double speedBonus) {
        AttributeInstance spd = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spd == null) {
            return;
        }
        spd.removeModifier(KEY_FORGE_PASO_LIGERO_SPEED);
        double clamped = Math.max(0.0, Math.min(ForgeEffectMath.PASO_LIGERO_MAX_SPEED_BONUS, speedBonus));
        if (clamped > 0.0001) {
            spd.addModifier(new AttributeModifier(
                KEY_FORGE_PASO_LIGERO_SPEED,
                clamped,
                AttributeModifier.Operation.ADD_SCALAR,
                EquipmentSlotGroup.ANY
            ));
        }
    }

    private void clearPlayerModifiers(Player player) {
        applyPasoLigeroSpeedModifier(player, 0.0);
        ArmorSetManager.applyVigorHealthModifier(player, 0.0);
    }

    private static ActiveItemEffect readActiveEffect(ItemStack item, ForgeCategory expectedCategory) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        String customId = ItemUtil.getCustomId(item);
        if (customId == null || customId.isBlank()) {
            return null;
        }
        Optional<ForgeEffect> opt = ForgeMetadata.getEffect(item);
        if (opt.isEmpty()) {
            return null;
        }
        ForgeEffect effect = opt.get();
        int tier = ForgeEffectMath.clampTier(ForgeMetadata.getEffectTier(item));
        if (!ForgeEffectMath.isEffectActive(customId, expectedCategory, effect, tier)) {
            return null;
        }
        return new ActiveItemEffect(effect, tier);
    }

    // ==================== WEAPON & ARMOR COMBAT EVENTS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWeaponAttack(EntityDamageByEntityEvent event) {
        if (ForgeEffectMath.isReflectingThorns()) {
            return;
        }
        if (!(event.getDamager() instanceof Player attacker)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (plugin.weapons() != null && !plugin.weapons().canAffectTarget(attacker, target)) {
            return;
        }

        ActiveItemEffect active = readActiveEffect(attacker.getInventory().getItemInMainHand(), ForgeCategory.WEAPON);
        if (active == null) {
            return;
        }

        switch (active.effect()) {
            case VERDUGO -> {
                AttributeInstance maxAttr = target.getAttribute(Attribute.MAX_HEALTH);
                double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
                double mult = ForgeEffectMath.computeVerdugoMultiplier(active.tier(), target.getHealth(), maxHp);
                if (mult > 1.0) {
                    event.setDamage(event.getDamage() * mult);
                }
            }
            case MATAGIGANTES -> {
                boolean isBoss = ForgeEffectMath.isBossOrMinibossTags(target.getScoreboardTags());
                double mult = ForgeEffectMath.computeMatagigantesMultiplier(active.tier(), isBoss);
                if (mult > 1.0) {
                    event.setDamage(event.getDamage() * mult);
                }
            }
            case FILO_CRITICO -> {
                double roll = ThreadLocalRandom.current().nextDouble();
                double mult = ForgeEffectMath.computeFiloCriticoMultiplier(active.tier(), roll);
                if (mult > 1.0) {
                    event.setDamage(event.getDamage() * mult);
                    target.getWorld().spawnParticle(
                        Particle.CRIT,
                        target.getLocation().add(0, 1.0, 0),
                        8,
                        0.25, 0.3, 0.25,
                        0.08
                    );
                    attacker.getWorld().playSound(
                        target.getLocation(),
                        Sound.ENTITY_PLAYER_ATTACK_CRIT,
                        SoundCategory.PLAYERS,
                        0.6f,
                        1.2f
                    );
                }
            }
            default -> {}
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBaluarteDamageReduction(EntityDamageEvent event) {
        if (ForgeEffectMath.isReflectingThorns()) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.SUICIDE) {
            return;
        }

        double reduction = getArmorSummary(victim).baluarteReduction();
        if (reduction > 0.0) {
            event.setDamage(ForgeEffectMath.applyBaluarteDamageReduction(event.getDamage(), reduction));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombatPostDamage(EntityDamageByEntityEvent event) {
        if (ForgeEffectMath.isReflectingThorns()) {
            return;
        }
        double finalDamage = event.getFinalDamage();
        if (finalDamage <= 0.0) {
            return;
        }

        // 1. SANGUINARIO (Weapon lifesteal with 500ms cooldown & per-hit cap)
        if (event.getDamager() instanceof Player attacker && event.getEntity() instanceof LivingEntity target) {
            if (plugin.weapons() == null || plugin.weapons().canAffectTarget(attacker, target)) {
                ActiveItemEffect active = readActiveEffect(attacker.getInventory().getItemInMainHand(), ForgeCategory.WEAPON);
                if (active != null && active.effect() == ForgeEffect.SANGUINARIO) {
                    AttributeInstance maxAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
                    double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
                    long now = System.currentTimeMillis();
                    long lastTrigger = sanguinarioLastTrigger.getOrDefault(attacker.getUniqueId(), 0L);
                    double heal = ForgeEffectMath.computeSanguinarioHeal(
                        finalDamage, active.tier(), attacker.getHealth(), maxHp, now, lastTrigger
                    );
                    if (heal > 0.0) {
                        sanguinarioLastTrigger.put(attacker.getUniqueId(), now);
                        attacker.setHealth(Math.min(maxHp, attacker.getHealth() + heal));
                        attacker.getWorld().spawnParticle(
                            Particle.HEART,
                            attacker.getLocation().add(0, 1.1, 0),
                            2,
                            0.25, 0.25, 0.25,
                            0.01
                        );
                    }
                }
            }
        }

        // 2. ESPINAS_APU (Armor direct-hit reflection with global cap + strict anti-reentrancy guard)
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof LivingEntity directAttacker) {
            if (directAttacker.equals(victim) || !directAttacker.isValid() || directAttacker.isDead()) {
                return;
            }
            if (directAttacker instanceof Player attackerPlayer
                && plugin.weapons() != null
                && !plugin.weapons().canAffectTarget(victim, attackerPlayer)) {
                return;
            }
            double reflectRatio = getArmorSummary(victim).espinasRatio();
            double reflected = ForgeEffectMath.computeEspinasApuReflectDamage(
                finalDamage,
                reflectRatio,
                true,
                ForgeEffectMath.isReflectingThorns()
            );
            if (reflected > 0.0) {
                ForgeEffectMath.enterThornsReflection();
                try {
                    directAttacker.damage(reflected, victim);
                } finally {
                    ForgeEffectMath.exitThornsReflection();
                }
                directAttacker.getWorld().spawnParticle(
                    Particle.DAMAGE_INDICATOR,
                    directAttacker.getLocation().add(0, 1.0, 0),
                    3,
                    0.2, 0.2, 0.2,
                    0.02
                );
            }
        }
    }

    // ==================== DURABILITY SAVING (INQUEBRANTABLE + TEMPLADO) ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) {
            return;
        }
        ActiveItemEffect weapon = readActiveEffect(item, ForgeCategory.WEAPON);
        if (weapon != null && weapon.effect() == ForgeEffect.INQUEBRANTABLE) {
            if (ForgeEffectMath.shouldCancelDurabilityLoss(
                weapon.effect(), weapon.tier(), ThreadLocalRandom.current().nextDouble())) {
                event.setCancelled(true);
            }
            return;
        }

        ActiveItemEffect tool = readActiveEffect(item, ForgeCategory.TOOL);
        if (tool != null && tool.effect() == ForgeEffect.TEMPLADO) {
            if (ForgeEffectMath.shouldCancelDurabilityLoss(
                tool.effect(), tool.tier(), ThreadLocalRandom.current().nextDouble())) {
                event.setCancelled(true);
            }
        }
    }

    // ==================== TOOL MINING EFFECTS (VETA_FERTIL + IMPULSO) ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVanillaBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        if (ForgeEffectMath.isNaturalOreOrLog(block.getType().name(), null)) {
            markPlayerPlaced(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCustomBlockPlace(CustomBlockPlaceEvent event) {
        String customBlockId = event.customBlock().id().asString();
        if (ForgeEffectMath.isNaturalOreOrLog(null, customBlockId)) {
            markPlayerPlaced(event.location().getBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        markPistonMovedTargets(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        markPistonMovedTargets(event.getBlocks(), event.getDirection());
    }

    private void markPistonMovedTargets(List<Block> blocks, BlockFace direction) {
        for (Block b : blocks) {
            if (ForgeEffectMath.isNaturalOreOrLog(b.getType().name(), null)) {
                markPlayerPlaced(b.getRelative(direction));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVanillaBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        boolean wasPlayerPlaced = consumePlayerPlaced(block);
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        ActiveItemEffect active = readActiveEffect(tool, ForgeCategory.TOOL);
        if (active == null) {
            return;
        }

        if (active.effect() == ForgeEffect.VETA_FERTIL && event.isDropItems()) {
            boolean hasSilkTouch = tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
            boolean isContainer = block.getState() instanceof InventoryHolder;
            boolean eligible = ForgeEffectMath.isNaturalOreOrLog(block.getType().name(), null);
            if (ForgeEffectMath.shouldDropExtraVetaFertil(
                active.tier(), hasSilkTouch, isContainer, wasPlayerPlaced, eligible,
                ThreadLocalRandom.current().nextDouble())) {
                Collection<ItemStack> drops = block.getDrops(tool, player);
                for (ItemStack drop : drops) {
                    if (drop != null && !drop.getType().isAir()) {
                        ItemStack extra = drop.clone();
                        extra.setAmount(1);
                        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), extra);
                        block.getWorld().spawnParticle(
                            Particle.HAPPY_VILLAGER,
                            block.getLocation().add(0.5, 0.5, 0.5),
                            4,
                            0.25, 0.25, 0.25,
                            0.01
                        );
                        break;
                    }
                }
            }
        } else if (active.effect() == ForgeEffect.IMPULSO) {
            triggerImpulsoIfReady(player, active.tier());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCustomBlockBreak(CustomBlockBreakEvent event) {
        Block block = event.bukkitBlock();
        boolean wasPlayerPlaced = consumePlayerPlaced(block);
        Player player = Bukkit.getPlayer(event.player().uuid());
        if (player == null || player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        ActiveItemEffect active = readActiveEffect(tool, ForgeCategory.TOOL);
        if (active == null) {
            return;
        }

        String customBlockId = event.customBlock().id().asString();
        if (active.effect() == ForgeEffect.VETA_FERTIL) {
            boolean hasSilkTouch = tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
            boolean isContainer = block.getState() instanceof InventoryHolder;
            boolean eligible = ForgeEffectMath.isNaturalOreOrLog(null, customBlockId);
            if (ForgeEffectMath.shouldDropExtraVetaFertil(
                active.tier(), hasSilkTouch, isContainer, wasPlayerPlaced, eligible,
                ThreadLocalRandom.current().nextDouble())) {
                String dropId = ForgeEffectMath.customOreDropId(customBlockId);
                if (dropId != null) {
                    ItemStack extra = ItemUtil.buildItem(dropId, 1);
                    if (!extra.getType().isAir()) {
                        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), extra);
                        block.getWorld().spawnParticle(
                            Particle.HAPPY_VILLAGER,
                            block.getLocation().add(0.5, 0.5, 0.5),
                            4,
                            0.25, 0.25, 0.25,
                            0.01
                        );
                    }
                }
            }
        } else if (active.effect() == ForgeEffect.IMPULSO) {
            triggerImpulsoIfReady(player, active.tier());
        }
    }

    private void triggerImpulsoIfReady(Player player, int tier) {
        long now = System.currentTimeMillis();
        ForgeEffectMath.ImpulsoChainState prev = impulsoStates.getOrDefault(
            player.getUniqueId(), ForgeEffectMath.ImpulsoChainState.EMPTY
        );
        ForgeEffectMath.ImpulsoStepResult step = ForgeEffectMath.evaluateImpulsoBreak(prev, tier, now);
        impulsoStates.put(player.getUniqueId(), step.nextState());
        if (step.triggered()) {
            PotionEffect existingHaste = player.getPotionEffect(PotionEffectType.HASTE);
            if (existingHaste == null || existingHaste.getAmplifier() < step.hasteAmplifier()) {
                player.addPotionEffect(new PotionEffect(
                    PotionEffectType.HASTE,
                    step.durationTicks(),
                    step.hasteAmplifier(),
                    true,
                    false
                ));
            }
            player.getWorld().spawnParticle(
                Particle.ELECTRIC_SPARK,
                player.getLocation().add(0, 1.0, 0),
                6,
                0.3, 0.3, 0.3,
                0.02
            );
        }
    }

    // ==================== PLAYER QUIT CLEANUP ====================

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        clearPlayerModifiers(p);
        armorCache.remove(p.getUniqueId());
        sanguinarioLastTrigger.remove(p.getUniqueId());
        impulsoStates.remove(p.getUniqueId());
    }

    // ==================== LIGHTWEIGHT PLAYER-PLACED TRACKER ====================

    private static String blockKey(Block b) {
        return b.getWorld().getName() + ":" + b.getX() + ":" + b.getY() + ":" + b.getZ();
    }

    private static int packChunkLocalCoords(Block b) {
        int lx = b.getX() & 0xF;
        int lz = b.getZ() & 0xF;
        int yOff = Math.max(0, Math.min(4095, b.getY() + 64));
        return lx | (lz << 4) | (yOff << 8);
    }

    private void markPlayerPlaced(Block b) {
        if (recentPlayerPlacedBlocks.size() >= MAX_MEM_PLACED_ENTRIES) {
            recentPlayerPlacedBlocks.clear();
        }
        recentPlayerPlacedBlocks.add(blockKey(b));

        Chunk ch = b.getChunk();
        PersistentDataContainer pdc = ch.getPersistentDataContainer();
        int packed = packChunkLocalCoords(b);
        int[] existing = pdc.get(KEY_PLACED_BLOCKS_CHUNK, PersistentDataType.INTEGER_ARRAY);
        if (existing == null || existing.length == 0) {
            pdc.set(KEY_PLACED_BLOCKS_CHUNK, PersistentDataType.INTEGER_ARRAY, new int[]{packed});
            return;
        }
        for (int v : existing) {
            if (v == packed) {
                return;
            }
        }
        int start = existing.length >= MAX_CHUNK_PLACED_ENTRIES
            ? existing.length - MAX_CHUNK_PLACED_ENTRIES + 1
            : 0;
        int len = existing.length - start;
        int[] next = new int[len + 1];
        System.arraycopy(existing, start, next, 0, len);
        next[len] = packed;
        pdc.set(KEY_PLACED_BLOCKS_CHUNK, PersistentDataType.INTEGER_ARRAY, next);
    }

    private boolean consumePlayerPlaced(Block b) {
        boolean inMem = recentPlayerPlacedBlocks.remove(blockKey(b));
        Chunk ch = b.getChunk();
        PersistentDataContainer pdc = ch.getPersistentDataContainer();
        int[] existing = pdc.get(KEY_PLACED_BLOCKS_CHUNK, PersistentDataType.INTEGER_ARRAY);
        if (existing == null || existing.length == 0) {
            return inMem;
        }
        int packed = packChunkLocalCoords(b);
        int foundIdx = -1;
        for (int i = 0; i < existing.length; i++) {
            if (existing[i] == packed) {
                foundIdx = i;
                break;
            }
        }
        if (foundIdx < 0) {
            return inMem;
        }
        if (existing.length == 1) {
            pdc.remove(KEY_PLACED_BLOCKS_CHUNK);
        } else {
            int[] next = new int[existing.length - 1];
            System.arraycopy(existing, 0, next, 0, foundIdx);
            System.arraycopy(existing, foundIdx + 1, next, foundIdx, existing.length - foundIdx - 1);
            pdc.set(KEY_PLACED_BLOCKS_CHUNK, PersistentDataType.INTEGER_ARRAY, next);
        }
        return true;
    }
}
