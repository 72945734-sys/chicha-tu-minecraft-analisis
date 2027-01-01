package com.elfr8d.chichatuminecraft.boss;

import com.destroystokyo.paper.entity.RangedEntity;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Natural rare spawning of the 3 Major Bosses (3h CD in SQLite, no fixed arenas, Glowing through walls,
 * global coords broadcast + ctm:event.boss_warning) and 3 Mini-Bosses (1h CD, 120m broadcast) (Spec 03).
 */
public final class BossSpawnManager implements Listener {

    public record BossSpec(
        String id,
        String displayName,
        String modelName,
        boolean major,
        EntityType baseType,
        double baseHp,
        double speed,
        double meleeDamage,
        double kbRes,
        double entityScale,
        int requiredClearance,
        boolean requireOpenSky,
        NamedTextColor glowColor,
        String soundPrefix,
        String dimensionLabel
    ) {}

    public static final int MIN_PLAYTIME_TICKS_FOR_BOSS = 4 * 60 * 60 * 20;
    public static final double SPAWN_PROTECTION_RADIUS = 64.0;
    public static final double SPAWN_FALLBACK_RADIUS = 128.0;

    private static final Set<String> CONTAINER_MATERIAL_NAMES = Set.of(
        "CHEST", "TRAPPED_CHEST", "ENDER_CHEST", "BARREL", "SHULKER_BOX",
        "HOPPER", "DROPPER", "DISPENSER", "FURNACE", "BLAST_FURNACE", "SMOKER",
        "BREWING_STAND", "CHISELED_BOOKSHELF", "DECORATED_POT", "CRAFTER",
        "JUKEBOX", "LECTERN", "COMPOSTER", "VAULT", "TRIAL_SPAWNER", "SPAWNER"
    );

    public static final BossSpec EL_MUKI = new BossSpec(
        "el_muki", "El Muki, Señor de las Vetas", "el_muki", true,
        EntityType.WITHER_SKELETON, 450.0, 0.28, 9.0, 0.80, 1.10, 4, false,
        NamedTextColor.AQUA, "ctm:boss.muki", "La Rinconada"
    );
    public static final BossSpec EL_TUNCHE = new BossSpec(
        "el_tunche", "El Tunche, Espectro del Silbido", "el_tunche", true,
        EntityType.STRAY, 550.0, 0.34, 10.0, 0.65, 1.45, 4, true,
        NamedTextColor.DARK_AQUA, "ctm:boss.tunche", "Overworld"
    );
    public static final BossSpec AMARU = new BossSpec(
        "amaru", "Amaru, Serpiente de los Dos Mundos", "amaru_boss", true,
        EntityType.WITHER_SKELETON, 750.0, 0.30, 12.0, 0.90, 1.85, 5, true,
        NamedTextColor.GOLD, "ctm:boss.amaru", "El End"
    );

    public static final BossSpec CHULLACHAQUI = new BossSpec(
        "chullachaqui", "Chullachaqui", "chullachaqui", false,
        EntityType.HUSK, 160.0, 0.31, 7.0, 0.45, 1.25, 3, true,
        NamedTextColor.GREEN, "ctm:boss.chullachaqui", "Overworld"
    );
    public static final BossSpec SUPAY_AZUFRE = new BossSpec(
        "supay_azufre", "Supay de Azufre", "supay_nether", false,
        EntityType.WITHER_SKELETON, 240.0, 0.29, 8.5, 0.60, 1.25, 5, false,
        NamedTextColor.RED, "ctm:boss.supay", "Nether"
    );
    public static final BossSpec CENTINELA_VACIO = new BossSpec(
        "centinela_vacio", "Centinela del Vacío", "void_sentinel", false,
        EntityType.ENDERMAN, 320.0, 0.32, 9.5, 0.70, 1.25, 4, true,
        NamedTextColor.LIGHT_PURPLE, "ctm:boss.centinela", "El End"
    );

    public static final List<BossSpec> MAJOR_BOSSES = List.of(EL_MUKI, EL_TUNCHE, AMARU);
    public static final List<BossSpec> ALL_BOSSES = List.of(
        EL_MUKI, EL_TUNCHE, AMARU, CHULLACHAQUI, SUPAY_AZUFRE, CENTINELA_VACIO
    );

    private final ChichaTuMinecraftCore plugin;
    private final Map<String, UUID> activeBossById = new ConcurrentHashMap<>();
    private final Map<UUID, BossSpec> activeSpecByEntity = new ConcurrentHashMap<>();
    private BossCombatManager combatManager;

    public BossSpawnManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void setCombatManager(BossCombatManager combatManager) {
        this.combatManager = combatManager;
    }

    public static Optional<BossSpec> findSpec(String id) {
        return ALL_BOSSES.stream().filter(b -> b.id().equalsIgnoreCase(id)).findFirst();
    }

    public long getCooldownMs(BossSpec spec) {
        return spec.major()
            ? plugin.getConfig().getLong("bosses.major_cooldown_ms", 10_800_000L)
            : plugin.getConfig().getLong("bosses.mini_cooldown_ms", 3_600_000L);
    }

    public long getRemainingCooldownMs(BossSpec spec) {
        long last = plugin.db().getBossLastSpawnMs(spec.id());
        if (last <= 0L) return 0L;
        long rem = (last + getCooldownMs(spec)) - System.currentTimeMillis();
        return Math.max(0L, rem);
    }

    public Optional<LivingEntity> getActiveBoss(String bossId) {
        UUID eid = activeBossById.get(bossId);
        if (eid == null) return Optional.empty();
        Entity e = Bukkit.getEntity(eid);
        if (e instanceof LivingEntity le && le.isValid() && !le.isDead()) {
            return Optional.of(le);
        }
        activeBossById.remove(bossId);
        activeSpecByEntity.remove(eid);
        return Optional.empty();
    }

    public BossSpec getBossSpec(UUID entityUuid) {
        return activeSpecByEntity.get(entityUuid);
    }

    public Map<UUID, BossSpec> getActiveBosses() {
        return activeSpecByEntity;
    }

    public void unregisterBoss(UUID entityUuid, String bossId) {
        activeSpecByEntity.remove(entityUuid);
        activeBossById.remove(bossId, entityUuid);
    }

    public static double computeScaledHp(double baseHp, int nearbyPlayers, double perExtraPlayer) {
        int extra = Math.max(0, nearbyPlayers - 2);
        return Math.round(baseHp * (1.0 + perExtraPlayer * extra));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onNaturalSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        if (!(event.getEntity() instanceof Monster)) return;

        Location loc = event.getLocation();
        World w = loc.getWorld();
        if (w == null) return;
        if (plugin.wg().isInAnyProtectedRegion(loc)) return;
        if (isLocationProtectedByNearbyPlayer(loc)) return;

        double roll = ThreadLocalRandom.current().nextDouble();

        // 1. La Rinconada -> El Muki (Y < 30, outside Cúpula Blanca, 0.3%)
        if (plugin.isRinconada(w)) {
            if (!plugin.soroche().isInSafeCamp(loc) && loc.getBlockY() < 30 && roll < 0.003) {
                if (canNaturallySpawn(EL_MUKI, loc)) {
                    event.setCancelled(true);
                    spawnBoss(EL_MUKI, loc);
                }
            }
            return;
        }

        // 2. Overworld -> El Tunche (night, forest/jungle/swamp/taiga, 0.25%) or Chullachaqui (night surface, 1.5%)
        if (w.getEnvironment() == World.Environment.NORMAL) {
            long time = w.getTime();
            boolean isNight = time >= 13000 && time <= 23000;
            if (isNight && isTuncheBiome(loc.getBlock().getBiome()) && roll < 0.0025 && canNaturallySpawn(EL_TUNCHE, loc)) {
                event.setCancelled(true);
                spawnBoss(EL_TUNCHE, loc);
            } else if (isNight && roll < 0.015 && canNaturallySpawn(CHULLACHAQUI, loc)) {
                event.setCancelled(true);
                spawnBoss(CHULLACHAQUI, loc);
            }
            return;
        }

        // 3. Nether -> Supay de Azufre (2.0%)
        if (w.getEnvironment() == World.Environment.NETHER) {
            if (roll < 0.020 && canNaturallySpawn(SUPAY_AZUFRE, loc)) {
                event.setCancelled(true);
                spawnBoss(SUPAY_AZUFRE, loc);
            }
            return;
        }

        // 4. The End -> Amaru (outer islands with 12x12 safe solid ground, 0.4%) or Centinela del Vacío (2.5%)
        if (w.getEnvironment() == World.Environment.THE_END) {
            double distOrigin = Math.hypot(loc.getX(), loc.getZ());
            if (distOrigin > 150.0) {
                if (roll < 0.004 && canNaturallySpawn(AMARU, loc) && hasSafeSolidPlatform(loc, 6)) {
                    event.setCancelled(true);
                    spawnBoss(AMARU, loc);
                } else if (event.getEntityType() == EntityType.ENDERMAN && roll < 0.025 && canNaturallySpawn(CENTINELA_VACIO, loc)) {
                    event.setCancelled(true);
                    spawnBoss(CENTINELA_VACIO, loc);
                }
            }
        }
    }

    private boolean canNaturallySpawn(BossSpec spec, Location loc) {
        return getActiveBoss(spec.id()).isEmpty()
            && getRemainingCooldownMs(spec) == 0L
            && !isLocationProtectedByNearbyPlayer(loc)
            && isSafeBossSpawnLocation(spec, loc);
    }

    public static boolean isPlayerProtectedFromBossSpawn(int playTimeTicks, boolean hasActiveAntiBossAmulet) {
        return playTimeTicks < MIN_PLAYTIME_TICKS_FOR_BOSS || hasActiveAntiBossAmulet;
    }

    public static boolean hasActiveAntiBossAmulet(Player player) {
        if (player == null) return false;
        for (ItemStack item : player.getInventory().getContents()) {
            if (ItemUtil.isAntiBossAmuletActive(item)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPlayerProtectedFromBossSpawn(Player player) {
        if (player == null) return false;
        int ticks = player.getStatistic(Statistic.PLAY_ONE_MINUTE);
        return isPlayerProtectedFromBossSpawn(ticks, hasActiveAntiBossAmulet(player));
    }

    private boolean isLocationProtectedByNearbyPlayer(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        World w = loc.getWorld();
        double r64Sq = SPAWN_PROTECTION_RADIUS * SPAWN_PROTECTION_RADIUS;
        double r128Sq = SPAWN_FALLBACK_RADIUS * SPAWN_FALLBACK_RADIUS;
        Player nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (Player p : w.getPlayers()) {
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) continue;
            double dSq = p.getLocation().distanceSquared(loc);
            if (dSq <= r64Sq && isPlayerProtectedFromBossSpawn(p)) {
                return true;
            }
            if (dSq <= r128Sq && dSq < nearestDistSq) {
                nearestDistSq = dSq;
                nearest = p;
            }
        }
        return nearest != null && isPlayerProtectedFromBossSpawn(nearest);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onAntiBossAmuletInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND && event.getHand() != EquipmentSlot.OFF_HAND) return;
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;
        ItemStack item = event.getItem();
        if (!ItemUtil.isCustomId(item, ItemUtil.ANTI_BOSS_AMULET_ID)) return;

        event.setCancelled(true);
        boolean active = ItemUtil.toggleAntiBossAmulet(item);
        p.playSound(p.getLocation(), active ? Sound.BLOCK_ENCHANTMENT_TABLE_USE : Sound.BLOCK_BEACON_DEACTIVATE,
            0.8f, active ? 1.25f : 0.95f);
        p.sendMessage(TextUtil.msg(active
            ? "<#4ADE80>✦ Amuleto Apu Anti-Boss <#FACC15>ACTIVO<#4ADE80>: bloquea spawns cercanos de Jefes y Mini-Jefes."
            : "<#94A3B8>✦ Amuleto Apu Anti-Boss <#F87171>INACTIVO<#94A3B8>: spawn natural de Jefes restaurado."));
    }

    public static boolean isContainerMaterialName(String materialName) {
        if (materialName == null || materialName.isBlank()) return false;
        String upper = materialName.trim().toUpperCase(Locale.ROOT);
        return CONTAINER_MATERIAL_NAMES.contains(upper) || upper.endsWith("_SHULKER_BOX");
    }

    public static boolean isValidSupportBlock(String materialName, boolean isSolid, boolean isLiquid, boolean isContainerState) {
        return isSolid && !isLiquid && !isContainerState && !isContainerMaterialName(materialName);
    }

    public static boolean isSafeSpawnColumn(boolean supportValid, int requiredClearance, boolean[] solidAboveOffsets,
                                            boolean hasSolidAboveToSky, boolean requireOpenSky) {
        if (!supportValid || requiredClearance <= 0 || solidAboveOffsets == null
                || solidAboveOffsets.length < requiredClearance) {
            return false;
        }
        for (int i = 0; i < requiredClearance; i++) {
            if (solidAboveOffsets[i]) return false;
        }
        return !requireOpenSky || !hasSolidAboveToSky;
    }

    public static boolean isIgnoredSkyBlockName(String materialName) {
        if (materialName == null || materialName.isBlank()) return true;
        String upper = materialName.toUpperCase(java.util.Locale.ROOT);
        return upper.equals("AIR")
            || upper.equals("CAVE_AIR")
            || upper.equals("VOID_AIR")
            || upper.endsWith("_LEAVES");
    }

    public static boolean isSkyObstruction(String materialName, boolean isAir) {
        return !isAir && !isIgnoredSkyBlockName(materialName);
    }

    public boolean isSafeBossSpawnLocation(BossSpec spec, Location loc) {
        if (spec == null || loc == null || loc.getWorld() == null) return false;
        World w = loc.getWorld();
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        // Support block is at y if standing on a partial block (e.g. chest 0.875 / slab 0.5), else y - 1
        Block atFeet = w.getBlockAt(x, y, z);
        boolean partialSupport = (loc.getY() - y) >= 0.4 && atFeet.getType().isSolid();
        int supportY = partialSupport ? y : y - 1;
        int clearStartY = supportY + 1;

        Block support = w.getBlockAt(x, supportY, z);
        boolean containerState = support.getState() instanceof Container || support.getState() instanceof InventoryHolder;
        boolean supportValid = isValidSupportBlock(
            support.getType().name(),
            support.getType().isSolid(),
            support.isLiquid(),
            containerState
        );

        int clearance = Math.max(1, spec.requiredClearance());
        boolean[] solidAbove = new boolean[clearance];
        for (int i = 0; i < clearance; i++) {
            int checkY = clearStartY + i;
            if (checkY >= w.getMaxHeight()) break;
            Block b = w.getBlockAt(x, checkY, z);
            solidAbove[i] = b.getType().isSolid() || b.isLiquid();
        }

        boolean hasSolidAboveToSky = false;
        if (spec.requireOpenSky()) {
            // Check 3x3 open-sky halo from clearStartY up to world maxHeight, ignoring only air & tree leaves
            outer:
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int cy = clearStartY; cy < w.getMaxHeight(); cy++) {
                        Block b = w.getBlockAt(x + dx, cy, z + dz);
                        if (isSkyObstruction(b.getType().name(), b.getType().isAir())) {
                            hasSolidAboveToSky = true;
                            break outer;
                        }
                    }
                }
            }
        }

        if ("supay_azufre".equals(spec.id())) {
            // Nether exception: require a wide 3x3 x clearance (5 blocks) open cavern (no tight tunnels)
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int i = 0; i < clearance; i++) {
                        int checkY = clearStartY + i;
                        if (checkY >= w.getMaxHeight()) break;
                        Block b = w.getBlockAt(x + dx, checkY, z + dz);
                        if (b.getType().isSolid() || b.isLiquid()) {
                            return false;
                        }
                    }
                }
            }
        }

        return isSafeSpawnColumn(supportValid, clearance, solidAbove, hasSolidAboveToSky, spec.requireOpenSky());
    }

    private boolean isTuncheBiome(Biome biome) {
        String key = biome.getKey().getKey().toLowerCase();
        return key.contains("dark_forest") || key.contains("jungle") || key.contains("swamp")
            || key.contains("taiga") || key.contains("forest");
    }

    private boolean hasSafeSolidPlatform(Location center, int halfSize) {
        World w = center.getWorld();
        if (w == null) return false;
        int cx = center.getBlockX();
        int cy = center.getBlockY() - 1;
        int cz = center.getBlockZ();
        int solid = 0;
        int checked = 0;
        for (int dx = -halfSize; dx <= halfSize; dx += 2) {
            for (int dz = -halfSize; dz <= halfSize; dz += 2) {
                checked++;
                for (int dy = -2; dy <= 2; dy++) {
                    Block b = w.getBlockAt(cx + dx, cy + dy, cz + dz);
                    boolean containerState = b.getState() instanceof Container || b.getState() instanceof InventoryHolder;
                    if (isValidSupportBlock(b.getType().name(), b.getType().isSolid(), b.isLiquid(), containerState)) {
                        solid++;
                        break;
                    }
                }
            }
        }
        return checked > 0 && ((double) solid / checked) >= 0.80;
    }

    public LivingEntity spawnBoss(BossSpec spec, Location loc) {
        if (spec == null || loc == null || loc.getWorld() == null) return null;
        World w = loc.getWorld();
        if (!isSafeBossSpawnLocation(spec, loc)) {
            plugin.getLogger().warning("[BossSpawn] Ubicación insegura para " + spec.id()
                + " en " + w.getName() + " [" + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ()
                + "] (soporte inválido o sin espacio vertical libre).");
            return null;
        }

        int nearbyPlayers = 0;
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= 64.0 * 64.0) nearbyPlayers++;
        }
        double perExtra = plugin.getConfig().getDouble("bosses.hp_scale_per_extra_player", 0.25);
        double scaledHp = computeScaledHp(spec.baseHp(), nearbyPlayers, perExtra);

        LivingEntity entity = (LivingEntity) w.spawnEntity(loc, spec.baseType());
        entity.customName(TextUtil.mm((spec.major() ? "<#FACC15><bold>⚡ " : "<#38BDF8><bold>✦ ") + spec.displayName() + "</bold>"));
        entity.setCustomNameVisible(true);
        entity.setRemoveWhenFarAway(false);
        entity.setGlowing(true);
        entity.setSilent(true); // Silencia 100% los sonidos vanilla del mob base (solo audios custom ctm:boss.*)
        stripRangedBehavior(entity);
        entity.addScoreboardTag(spec.major() ? "ctm_major_boss" : "ctm_mini_boss");
        entity.addScoreboardTag("ctm_boss_" + spec.id());

        var hpAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(scaledHp); // Mob entity (NOT player!)
            entity.setHealth(scaledHp);
        }
        var spdAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spdAttr != null) spdAttr.setBaseValue(spec.speed());
        var atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(spec.meleeDamage());
        var kbAttr = entity.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(spec.kbRes());
        var scaleAttr = entity.getAttribute(Attribute.SCALE);
        if (scaleAttr != null && spec.entityScale() > 0.0) {
            scaleAttr.setBaseValue(spec.entityScale());
        }

        applyGlowTeamColor(entity, spec);
        attachBetterModel(entity, spec);

        // Persist cooldown in SQLite immediately on spawn (Spec 03 §1)
        plugin.db().setBossLastSpawnMs(spec.id(), System.currentTimeMillis());
        activeBossById.put(spec.id(), entity.getUniqueId());
        activeSpecByEntity.put(entity.getUniqueId(), spec);
        if (combatManager != null) {
            combatManager.registerActiveBoss(entity, spec);
        }

        // Sounds + announcements
        w.playSound(loc, spec.soundPrefix() + ".spawn", SoundCategory.HOSTILE, 2.0f, 1.0f);
        String coordStr = "[X: " + loc.getBlockX() + ", Y: " + loc.getBlockY() + ", Z: " + loc.getBlockZ() + "]";

        if (spec.major()) {
            Bukkit.broadcast(TextUtil.msg("<#FACC15><bold>⚡ ¡" + spec.displayName() + " ha despertado</bold> <#CBD5E1>en <#38BDF8>"
                + spec.dimensionLabel() + " <#CBD5E1>en <#FACC15>" + coordStr + "<#CBD5E1>! <#94A3B8>(Visible a través de las paredes)"));
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(p.getLocation(), "ctm:event.boss_warning", SoundCategory.MASTER, 1.0f, 1.0f);
            }
            if (plugin.hud() != null) {
                plugin.hud().triggerBossBanner(spec.displayName(), spec.dimensionLabel() + " " + coordStr);
            }
        } else {
            for (Player p : w.getPlayers()) {
                if (p.getLocation().distanceSquared(loc) <= 120.0 * 120.0) {
                    p.sendMessage(TextUtil.msg("<#38BDF8>✦ Mini-Jefe <#FACC15>" + spec.displayName()
                        + " <#CBD5E1>apareció cerca en <#FACC15>" + coordStr));
                }
            }
        }

        plugin.getLogger().info("[BossSpawn] Spawned " + spec.id() + " (HP=" + scaledHp + ") at " + w.getName() + " " + coordStr);
        return entity;
    }

    /**
     * Invoca un jefe privado instanciado para un Cazador Nv.11–16 sin afectar
     * el cooldown global de 3h ni el radar público de {@code /boss}.
     */
    public LivingEntity spawnPersonalHunterBoss(BossSpec spec, Location loc, Player summoner) {
        if (spec == null || loc == null || loc.getWorld() == null || summoner == null) return null;
        World w = loc.getWorld();
        if (!isSafeBossSpawnLocation(spec, loc)) {
            return null;
        }
        double hp = spec.baseHp();
        LivingEntity entity = (LivingEntity) w.spawnEntity(loc, spec.baseType());
        entity.customName(TextUtil.mm("<#F59E0B><bold>⚔ " + spec.displayName() + "</bold> <#94A3B8>(" + summoner.getName() + ")"));
        entity.setCustomNameVisible(true);
        entity.setRemoveWhenFarAway(false);
        entity.setGlowing(true);
        entity.setSilent(true);
        stripRangedBehavior(entity);
        entity.addScoreboardTag("ctm_personal_hunter_boss");
        entity.addScoreboardTag("ctm_boss_" + spec.id());

        var hpAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(hp);
            entity.setHealth(hp);
        }
        var spdAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spdAttr != null) spdAttr.setBaseValue(spec.speed());
        var atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(spec.meleeDamage());
        var kbAttr = entity.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(spec.kbRes());
        var scaleAttr = entity.getAttribute(Attribute.SCALE);
        if (scaleAttr != null && spec.entityScale() > 0.0) {
            scaleAttr.setBaseValue(spec.entityScale());
        }

        applyGlowTeamColor(entity, spec);
        attachBetterModel(entity, spec);

        // Solo se registra por entityUuid (NO en activeBossById ni setBossLastSpawnMs)
        activeSpecByEntity.put(entity.getUniqueId(), spec);
        if (combatManager != null) {
            combatManager.registerPersonalBoss(entity, spec, summoner.getUniqueId());
        }
        w.playSound(loc, spec.soundPrefix() + ".spawn", SoundCategory.HOSTILE, 1.5f, 1.0f);
        return entity;
    }

    private void applyGlowTeamColor(LivingEntity entity, BossSpec spec) {
        try {
            Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
            String teamName = "ctm_g_" + spec.id().substring(0, Math.min(8, spec.id().length()));
            Team team = sb.getTeam(teamName);
            if (team == null) {
                team = sb.registerNewTeam(teamName);
            }
            team.color(spec.glowColor());
            team.addEntry(entity.getUniqueId().toString());
        } catch (Throwable ignored) {
        }
    }

    public static void stripRangedBehavior(LivingEntity entity) {
        if (entity == null) return;
        if (entity.getEquipment() != null) {
            entity.getEquipment().setItemInMainHand(null);
            entity.getEquipment().setItemInOffHand(null);
            entity.getEquipment().clear();
        }
        if (entity instanceof AbstractSkeleton sk) {
            sk.setShouldBurnInDay(false);
        }
        if (entity instanceof Mob mob) {
            try {
                var goals = Bukkit.getMobGoals();
                if (mob instanceof Monster monster) {
                    goals.removeGoal(monster, VanillaGoal.RANGED_BOW_ATTACK);
                    goals.removeGoal(monster, VanillaGoal.RANGED_CROSSBOW_ATTACK);
                }
                if (mob instanceof RangedEntity ranged) {
                    goals.removeGoal(ranged, VanillaGoal.RANGED_ATTACK);
                }
                for (var goal : new ArrayList<>(goals.getAllGoals(mob))) {
                    String key = goal.getKey().getNamespacedKey().getKey().toLowerCase(Locale.ROOT);
                    if (key.contains("ranged") || key.contains("bow") || key.contains("crossbow")) {
                        goals.removeGoal(mob, goal);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void attachBetterModel(LivingEntity entity, BossSpec spec) {
        BetterModelBridge.attachModel(
            entity, spec.modelName(), true, true, spec.glowColor().value(), spec.entityScale(), plugin.getLogger()
        );
    }

    public void syncBetterModelGlow(LivingEntity entity, BossSpec spec) {
        if (spec == null) return;
        BetterModelBridge.syncGlow(entity, spec.glowColor().value());
    }

    public void playModelAnimation(LivingEntity entity, String animation) {
        BetterModelBridge.playAnimation(entity, animation);
    }
}
