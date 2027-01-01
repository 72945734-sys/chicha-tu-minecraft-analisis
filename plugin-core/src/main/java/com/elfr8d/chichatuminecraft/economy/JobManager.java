package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.boss.RinconadaMobManager;
import com.elfr8d.chichatuminecraft.combat.PvpPowerScoreMath;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.fishing.FishingMath;
import com.elfr8d.chichatuminecraft.forging.ForgeRecipeCatalog;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.raid.RaidFinishEvent;
import org.bukkit.entity.Raider;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Native 6-Job progression system (Spec 04 §1 + QA Activity Progression):
 *   - All 6 jobs can be active simultaneously; each starts locked (Lv 0) and unlocks with S/.
 *   - Leveling up to Lv 2..10 requires BOTH Soles (400 * nextLevel S/) AND real job activity
 *     (mined ores/blocks, logs chopped, mobs slain, crops harvested, fish caught, loot chests opened).
 *   - Scalable personal daily cap: 6,000 + 100 * sum(jobLevels) capped at 12,000 S/ / day.
 *   - Anti-exploit: player-placed blocks never pay or grant progress; spawner mobs pay 15%.
 */
public final class JobManager implements Listener {

    public record JobDef(
        String id,
        String displayName,
        Material icon,
        double unlockCost,
        double moneyPctPerLvl,
        double xpPctPerLvl,
        String perkDescription,
        int actionsPerTier,
        String actionLabel
    ) {}

    public static final int MAX_JOB_LEVEL = 10;
    public static final String MINER_JOB_ID = "miner";
    public static final int MINER_MAX_LEVEL = 11;
    public static final String WOODCUTTER_JOB_ID = "woodcutter";
    public static final int WOODCUTTER_MAX_LEVEL = 11;
    public static final String HUNTER_JOB_ID = "hunter";
    public static final int HUNTER_MAX_LEVEL = 16;
    public static final String FISHER_JOB_ID = "fisher";
    public static final int FISHER_MAX_LEVEL = 11;
    public static final int FISHER_INFERNAL_REQUIRED_ACTIONS = 350;
    public static final double BASE_DAILY_CAP = 6000.0;
    public static final double CAP_PER_LEVEL = 200.0;
    public static final double MAX_DAILY_CAP = 8000.0;
    public static final double DEFAULT_MONEY_PCT_PER_LEVEL = 0.10;
    public static final double LEVEL_COST_MULT = 400.0;
    public static final double SPAWNER_PAY_RATIO = 0.15;

    public static final String BLACKSMITH_JOB_ID = "blacksmith";
    public static final String SORCERER_JOB_ID = "sorcerer";
    public static final String LAW_JOB_ID = "law";
    public static final double BLACKSMITH_LEVEL_COST_FACTOR = 1.30;
    public static final String LEGACY_EXPLORER_JOB_ID = "explorer";
    public static final Set<String> BASIC_JOB_IDS = Set.of("miner", "woodcutter", "hunter", "farmer", "fisher");
    public static final int BLACKSMITH_REQUIRED_BASIC_JOBS = 2;
    public static final int BLACKSMITH_REQUIRED_BASIC_LEVEL = 3;

    public static final List<JobDef> JOBS = List.of(
        new JobDef("miner", "Minero", Material.IRON_PICKAXE, 1000.0, 0.10, 0.02, "+1.5% vel. minado/nv. · Trueque diario · Nv.11: Iridio", 50, "menas"),
        new JobDef("woodcutter", "Leñador", Material.IRON_AXE, 800.0, 0.10, 0.02, "+1.5% vel. hacha/nv. · Encargos diarios · Nv.11: +25% pago", 80, "troncos"),
        new JobDef("hunter", "Cazador", Material.IRON_SWORD, 1200.0, 0.10, 0.02, "+1% daño PvE común/nv. · Nv.11–16: Invocar Jefes", 25, "mobs"),
        new JobDef("farmer", "Agricultor", Material.IRON_HOE, 800.0, 0.10, 0.02, "+2% cultivo extra/nv.", 80, "cultivos"),
        new JobDef("fisher", "Pescador", Material.FISHING_ROD, 600.0, 0.10, 0.02, "+suerte pesca · Nv.11: Pescador Infernal (Lava)", 25, "capturas"),
        new JobDef(BLACKSMITH_JOB_ID, "Herrero", Material.ANVIL, 1500.0, 0.10, 0.02, "+rareza en Forja/nv. · Encargos diarios", 12, "forjas"),
        new JobDef(SORCERER_JOB_ID, "Hechicero", Material.AMETHYST_SHARD, 1000.0, 0.10, 0.02, "+15 Maná y +0.6/s regen/nv. · +slots Mesa de Tejido", 20, "artes arcanas"),
        new JobDef("choro", "Choro", Material.GOLD_NUGGET, 2500.0, 0.03, 0.02, "Carterista PvP (CD 15-20m) · Mano Larga PvE · Req: 3 jobs Nv.3", 5, "robos"),
        new JobDef("asesino", "Asesino", Material.NETHERITE_SWORD, 5000.0, 0.03, 0.02, "Contratos /bounty · Duelo forzado · Req: Choro Nv.2", 2, "contratos"),
        new JobDef(LAW_JOB_ID, "Rondero / Policía", Material.SHIELD, 1800.0, 0.10, 0.02, "Ley (/ley) · Raids con Looting extra · Redadas 1–3", 10, "operativos")
    );

    private static final String SPAWNER_TAG = "ctm_spawner_mob";

    private record KillSample(long timeMs, String world, double x, double y, double z) {}

    private static final class FishPoseState {
        final String world;
        final int bx, by, bz, yawBucket, pitchBucket;
        final int count;

        FishPoseState(String world, int bx, int by, int bz, int yawBucket, int pitchBucket, int count) {
            this.world = world;
            this.bx = bx;
            this.by = by;
            this.bz = bz;
            this.yawBucket = yawBucket;
            this.pitchBucket = pitchBucket;
            this.count = count;
        }

        boolean samePose(FishPoseState o) {
            return o != null && bx == o.bx && by == o.by && bz == o.bz
                && yawBucket == o.yawBucket && pitchBucket == o.pitchBucket
                && world.equals(o.world);
        }
    }

    public static final Set<String> CLANDESTINE_IDS = Set.of("choro", "asesino");

    public static String getJobDisplayNameForBranch(String jobId, String rankBranch) {
        if (LAW_JOB_ID.equals(jobId)) {
            return "VIRREINAL".equalsIgnoreCase(rankBranch) ? "Policía" : "Rondero";
        }
        return JOBS.stream()
            .filter(j -> j.id().equals(jobId))
            .map(JobDef::displayName)
            .findFirst()
            .orElse(jobId);
    }

    public static boolean isRaidIllagerType(EntityType type) {
        return type == EntityType.PILLAGER || type == EntityType.VINDICATOR
            || type == EntityType.EVOKER || type == EntityType.RAVAGER
            || type == EntityType.ILLUSIONER;
    }

    public static List<JobDef> baseJobs() {
        return JOBS.stream().filter(j -> !CLANDESTINE_IDS.contains(j.id())).toList();
    }

    public static List<JobDef> clandestineJobs() {
        return JOBS.stream().filter(j -> CLANDESTINE_IDS.contains(j.id())).toList();
    }

    private static final int MAX_CACHED_BLOCKS = 25_000;
    private static final int MAX_CHUNK_PLACED_ENTRIES = 1024;

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey placedBlocksChunkKey;
    private final Set<String> playerPlacedBlocks = Collections.synchronizedSet(
        Collections.newSetFromMap(new LinkedHashMap<>(MAX_CACHED_BLOCKS + 1, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > MAX_CACHED_BLOCKS;
            }
        })
    );
    private final Set<String> bonemealedCrops = Collections.synchronizedSet(
        Collections.newSetFromMap(new LinkedHashMap<>(4097, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > 4096;
            }
        })
    );
    private final Map<UUID, Deque<KillSample>> recentHunterKills = new ConcurrentHashMap<>();
    private final Map<UUID, FishPoseState> lastFishPose = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Long>> recentBlacksmithCrafts = new ConcurrentHashMap<>();

    public JobManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.placedBlocksChunkKey = new NamespacedKey(plugin, "placed_blocks");
    }

    public static double computeLevelUpCost(int nextLevel) {
        return computeLevelUpCost(nextLevel, LEVEL_COST_MULT);
    }

    public static double computeLevelUpCost(int nextLevel, double costMultiplier) {
        if (nextLevel < 2 || nextLevel > MAX_JOB_LEVEL) return 0.0;
        return costMultiplier * nextLevel;
    }

    /**
     * Pure helper: returns true for jobs that level up using Soles only (no action threshold required).
     */
    public static boolean isSolesOnlyUpgradeJob(String jobId) {
        return BLACKSMITH_JOB_ID.equals(jobId);
    }

    /**
     * Pure helper: computes job level-up cost in Soles for a specific jobId, applying the
     * clandestine multiplier or the +30% Blacksmith surcharge when applicable.
     */
    public static double computeLevelUpCost(String jobId, int nextLevel, double baseMultiplier, double clandestineMultiplier) {
        if (nextLevel < 2 || nextLevel > MAX_JOB_LEVEL) return 0.0;
        if (CLANDESTINE_IDS.contains(jobId)) {
            return computeLevelUpCost(nextLevel, clandestineMultiplier);
        }
        double baseCost = computeLevelUpCost(nextLevel, baseMultiplier);
        if (BLACKSMITH_JOB_ID.equals(jobId)) {
            return Math.round(baseCost * BLACKSMITH_LEVEL_COST_FACTOR * 100.0) / 100.0;
        }
        return baseCost;
    }

    public static int maxLevelForJob(String jobId) {
        if (FISHER_JOB_ID.equals(jobId)) return FISHER_MAX_LEVEL;
        if (MINER_JOB_ID.equals(jobId)) return MINER_MAX_LEVEL;
        if (WOODCUTTER_JOB_ID.equals(jobId)) return WOODCUTTER_MAX_LEVEL;
        if (HUNTER_JOB_ID.equals(jobId)) return HUNTER_MAX_LEVEL;
        return MAX_JOB_LEVEL;
    }

    public static String specialLevelTitle(String jobId, int level) {
        if (jobId == null) return null;
        return switch (jobId) {
            case FISHER_JOB_ID -> level >= FISHER_MAX_LEVEL ? "Pescador Infernal" : null;
            case MINER_JOB_ID -> level >= MINER_MAX_LEVEL ? "Maestro Prospectador" : null;
            case WOODCUTTER_JOB_ID -> level >= WOODCUTTER_MAX_LEVEL ? "Maestro Carpintero" : null;
            case HUNTER_JOB_ID -> switch (level) {
                case 11 -> "Rastreador del Monte";
                case 12 -> "Cazador de Espectros";
                case 13 -> "Purificador del Azufre";
                case 14 -> "Señor de la Mina";
                case 15 -> "Vigia del Vacío";
                case 16 -> "Matador de Amaru";
                default -> level > 16 ? "Matador de Amaru" : null;
            };
            default -> null;
        };
    }

    public static int totalMaxJobLevels() {
        int sum = 0;
        for (JobDef def : JOBS) {
            sum += maxLevelForJob(def.id());
        }
        return sum;
    }

    public static int computeRequiredActions(JobDef def, int nextLevel) {
        if (def == null || isSolesOnlyUpgradeJob(def.id())) return 0;
        int maxLvl = maxLevelForJob(def.id());
        if (nextLevel < 2 || nextLevel > maxLvl) return 0;
        if (FISHER_JOB_ID.equals(def.id()) && nextLevel == FISHER_MAX_LEVEL) {
            return FISHER_INFERNAL_REQUIRED_ACTIONS;
        }
        return def.actionsPerTier() * (nextLevel - 1);
    }

    public static String renderProgressBar(int current, int required) {
        if (required <= 0) return "<#4ADE80>██████████";
        double ratio = Math.max(0.0, Math.min(1.0, (double) current / required));
        int filled = (int) Math.round(ratio * 10);
        return "<#4ADE80>" + "█".repeat(filled) + "<#475569>" + "░".repeat(10 - filled);
    }

    public static double computeTotalMaxUpgradeCost() {
        double sum = 0.0;
        for (int lvl = 2; lvl <= MAX_JOB_LEVEL; lvl++) {
            sum += computeLevelUpCost(lvl);
        }
        return sum;
    }

    public static double computeJobDailyCap(int jobLevel) {
        return computeJobDailyCap(jobLevel, BASE_DAILY_CAP, CAP_PER_LEVEL, MAX_DAILY_CAP);
    }

    /**
     * Per-job daily cap: exclusive to each job.
     * Lv 0 (locked) = 0, Lv 1 = baseCap + capPerLevel (6,200), ..., Lv 10 = min(maxCap, baseCap + 10 * capPerLevel) (8,000).
     */
    public static double computeJobDailyCap(int jobLevel, double baseCap, double capPerLevel, double maxCap) {
        if (jobLevel <= 0) return 0.0;
        double uncapped = Math.max(0.0, baseCap) + jobLevel * Math.max(0.0, capPerLevel);
        return maxCap > 0.0 ? Math.min(maxCap, uncapped) : uncapped;
    }

    public static double computeTotalDailyCap(
        Map<String, DatabaseManager.JobData> jobs, double baseCap, double capPerLevel, double maxCap
    ) {
        if (jobs == null || jobs.isEmpty()) return 0.0;
        double sum = 0.0;
        for (DatabaseManager.JobData jd : jobs.values()) {
            if (jd == null || jd.level() <= 0) continue;
            if (CLANDESTINE_IDS.contains(jd.jobId()) || LEGACY_EXPLORER_JOB_ID.equals(jd.jobId())) continue;
            sum += computeJobDailyCap(jd.level(), baseCap, capPerLevel, maxCap);
        }
        return sum;
    }

    public static double computeTotalDailyEarned(Map<String, DatabaseManager.JobData> jobs, String dayKey) {
        if (jobs == null || jobs.isEmpty() || dayKey == null || dayKey.isBlank()) return 0.0;
        double sum = 0.0;
        for (DatabaseManager.JobData jd : jobs.values()) {
            if (jd == null) continue;
            if (CLANDESTINE_IDS.contains(jd.jobId()) || LEGACY_EXPLORER_JOB_ID.equals(jd.jobId())) continue;
            sum += jd.earnedForDay(dayKey);
        }
        return sum;
    }

    public static double computePersonalDailyCap(int jobLevel) {
        return computeJobDailyCap(jobLevel, BASE_DAILY_CAP, CAP_PER_LEVEL, MAX_DAILY_CAP);
    }

    public static double computePersonalDailyCap(int jobLevel, double baseCap, double capPerLevel, double maxCap) {
        return computeJobDailyCap(jobLevel, baseCap, capPerLevel, maxCap);
    }

    public static double computePayout(double baseAmount, int jobLevel, double pctPerLevel, boolean fromSpawner) {
        return computePayout(baseAmount, jobLevel, pctPerLevel, fromSpawner, SPAWNER_PAY_RATIO);
    }

    public static long countBasicJobsAtLevel(Map<String, DatabaseManager.JobData> jobs, int minLevel) {
        if (jobs == null || jobs.isEmpty()) return 0L;
        return jobs.values().stream()
            .filter(j -> j != null && BASIC_JOB_IDS.contains(j.jobId()) && j.level() >= minLevel)
            .count();
    }

    /**
     * Pure helper for JUnit 5: Blacksmith unlocks after reaching Level 3 in at least 2 basic jobs
     * (miner, woodcutter, hunter, farmer, fisher). Clandestine jobs and legacy explorer do not count.
     */
    public static boolean canUnlockBlacksmith(Map<String, DatabaseManager.JobData> jobs) {
        return countBasicJobsAtLevel(jobs, BLACKSMITH_REQUIRED_BASIC_LEVEL) >= BLACKSMITH_REQUIRED_BASIC_JOBS;
    }

    /**
     * Pure helper: returns true when unlocking {@code jobId} qualifies for the free first basic job
     * (player has no active jobs at level &gt; 0, excluding legacy explorer).
     */
    public static boolean isFirstBaseJobFree(Map<String, DatabaseManager.JobData> jobs, String jobId) {
        if (jobId == null || CLANDESTINE_IDS.contains(jobId)
                || BLACKSMITH_JOB_ID.equals(jobId) || LEGACY_EXPLORER_JOB_ID.equals(jobId)) {
            return false;
        }
        if (jobs == null || jobs.isEmpty()) return true;
        return jobs.values().stream()
            .noneMatch(j -> j != null && j.level() > 0 && !LEGACY_EXPLORER_JOB_ID.equals(j.jobId()));
    }

    /**
     * Pure helper: returns true if a vanilla material name is a craftable weapon, tool, or armor piece
     * eligible for Blacksmith vanilla-craft XP progression.
     */
    public static boolean isBlacksmithCraftableEquipment(String materialName) {
        if (materialName == null || materialName.isBlank()) return false;
        String upper = materialName.toUpperCase(java.util.Locale.ROOT);
        if (upper.endsWith("_SWORD") || upper.endsWith("_PICKAXE") || upper.endsWith("_AXE")
            || upper.endsWith("_SHOVEL") || upper.endsWith("_HOE")
            || upper.endsWith("_HELMET") || upper.endsWith("_CHESTPLATE")
            || upper.endsWith("_LEGGINGS") || upper.endsWith("_BOOTS")) {
            return true;
        }
        return switch (upper) {
            case "BOW", "CROSSBOW", "SHIELD", "MACE", "SHEARS", "FLINT_AND_STEEL", "FISHING_ROD" -> true;
            default -> false;
        };
    }

    /**
     * Pure helper: weights vanilla equipment crafting rewards by material tier so spamming
     * cheap wooden/leather pieces yields minimal XP/S/ compared to iron/diamond/netherite gear.
     */
    public static double computeVanillaCraftWeight(String materialName) {
        if (materialName == null || materialName.isBlank()) return 0.0;
        String upper = materialName.toUpperCase(java.util.Locale.ROOT);
        if (upper.startsWith("NETHERITE_")) return 2.2;
        if (upper.startsWith("DIAMOND_")) return 1.6;
        if (upper.startsWith("IRON_") || upper.startsWith("CHAINMAIL_")) return 1.0;
        if (upper.startsWith("GOLDEN_")) return 0.7;
        if (upper.startsWith("STONE_") || upper.startsWith("LEATHER_")) return 0.5;
        if (upper.startsWith("WOODEN_")) return 0.35;
        return 0.8;
    }

    /**
     * Pure anti-exploit craft throttle check: verifies cooldown since last craft and rolling 60s window limit.
     */
    public static boolean canGrantBlacksmithCraftXp(Collection<Long> recentTimestampsMs, long nowMs,
                                                    long cooldownMs, int maxPerMinute) {
        if (maxPerMinute <= 0) return false;
        if (recentTimestampsMs == null || recentTimestampsMs.isEmpty()) return true;
        int withinWindow = 0;
        long lastTs = Long.MIN_VALUE;
        for (long ts : recentTimestampsMs) {
            if (nowMs - ts <= 60_000L) {
                withinWindow++;
            }
            if (ts > lastTs) {
                lastTs = ts;
            }
        }
        if (cooldownMs > 0L && lastTs != Long.MIN_VALUE && (nowMs - lastTs) < cooldownMs) {
            return false;
        }
        return withinWindow < maxPerMinute;
    }

    /**
     * Pure helper for Block 5B Forge Station XP calculation: scales base forge XP with
     * Blacksmith level and Soles invested (capped bonus to prevent runaway XP inflation).
     */
    public static double computeBlacksmithForgeXpGain(int blacksmithLevel, double baseXp,
                                                      double solesInvested, double xpPctPerLevel) {
        if (blacksmithLevel <= 0 || !Double.isFinite(baseXp) || baseXp <= 0.0) return 0.0;
        double safeSoles = (Double.isFinite(solesInvested) && solesInvested > 0.0) ? solesInvested : 0.0;
        double solesBonusXp = Math.min(baseXp * 0.75, safeSoles * 0.015);
        double levelMult = 1.0 + Math.max(0, blacksmithLevel - 1) * Math.max(0.0, xpPctPerLevel);
        double raw = (baseXp + solesBonusXp) * levelMult;
        return Math.round(raw * 100.0) / 100.0;
    }

    public static double computePayout(double baseAmount, int jobLevel, double pctPerLevel, boolean fromSpawner, double spawnerPayRatio) {
        if (jobLevel <= 0 || baseAmount <= 0) return 0.0;
        double mult = 1.0 + (jobLevel - 1) * pctPerLevel;
        double raw = baseAmount * mult * (fromSpawner ? spawnerPayRatio : 1.0);
        return Math.round(raw * 100.0) / 100.0;
    }

    public List<JobDef> getJobs() {
        var eco = plugin.economyConfig();
        return JOBS.stream().map(j -> new JobDef(
            j.id(), j.displayName(), j.icon(),
            eco.jobUnlockCost(j.id(), j.unlockCost()),
            CLANDESTINE_IDS.contains(j.id()) ? j.moneyPctPerLvl() : eco.jobMoneyPctPerLevel(j.id()),
            j.xpPctPerLvl(), j.perkDescription(), j.actionsPerTier(), j.actionLabel()
        )).toList();
    }

    public List<JobDef> getBaseJobs() {
        return getJobs().stream().filter(j -> !CLANDESTINE_IDS.contains(j.id())).toList();
    }

    public List<JobDef> getClandestineJobs() {
        return getJobs().stream().filter(j -> CLANDESTINE_IDS.contains(j.id())).toList();
    }

    public double getLevelUpCost(int nextLevel) {
        return computeLevelUpCost(nextLevel, plugin.economyConfig().jobsLevelCostMultiplier());
    }

    public double getLevelUpCost(String jobId, int nextLevel) {
        return computeLevelUpCost(
            jobId,
            nextLevel,
            plugin.economyConfig().jobsLevelCostMultiplier(),
            plugin.economyConfig().clandestineLevelCostMultiplier()
        );
    }

    public double getLevelUpCostForPlayer(UUID uuid, String jobId, int nextLevel) {
        if (FISHER_JOB_ID.equals(jobId) && nextLevel == FISHER_MAX_LEVEL) {
            var eco = plugin.economyConfig();
            var st = plugin.db().getFishPlayerState(uuid);
            return FishingMath.computeInfernalUpgradeCost(
                eco.fishingInfernalBaseCost(),
                st.caughtRare(),
                st.caughtEpic(),
                st.caughtLegendary(),
                eco.fishingInfernalDiscountRare(),
                eco.fishingInfernalDiscountEpic(),
                eco.fishingInfernalDiscountLegendary()
            );
        }
        return getLevelUpCost(jobId, nextLevel);
    }

    public int getTotalLevels(UUID uuid) {
        return plugin.db().getPlayerJobs(uuid).values().stream().mapToInt(DatabaseManager.JobData::level).sum();
    }

    public double getJobDailyCap(UUID uuid, String jobId) {
        var eco = plugin.economyConfig();
        int lvl = getJobLevel(uuid, jobId);
        return computeJobDailyCap(lvl, eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
    }

    public double getJobDailyEarned(UUID uuid, String jobId) {
        DatabaseManager.JobData jd = plugin.db().getPlayerJobs(uuid).get(jobId);
        return jd != null ? jd.earnedForDay(plugin.currentDayKey()) : 0.0;
    }

    public double getTotalDailyEarned(UUID uuid) {
        return computeTotalDailyEarned(plugin.db().getPlayerJobs(uuid), plugin.currentDayKey());
    }

    public double getPersonalDailyCap(UUID uuid) {
        var eco = plugin.economyConfig();
        return computeTotalDailyCap(plugin.db().getPlayerJobs(uuid), eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
    }

    public int getJobLevel(UUID uuid, String jobId) {
        DatabaseManager.JobData jd = plugin.db().getPlayerJobs(uuid).get(jobId);
        return jd != null ? jd.level() : 0;
    }

    public boolean unlockOrUpgradeJob(Player p, String jobId) {
        JobDef def = getJobs().stream().filter(j -> j.id().equals(jobId)).findFirst().orElse(null);
        if (def == null) return false;

        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        DatabaseManager.JobData cur = jobs.getOrDefault(jobId, new DatabaseManager.JobData(jobId, 0, 0.0, 0));
        if (cur.level() == 0 && BLACKSMITH_JOB_ID.equals(jobId)) {
            long basicAt3 = countBasicJobsAtLevel(jobs, BLACKSMITH_REQUIRED_BASIC_LEVEL);
            if (!canUnlockBlacksmith(jobs)) {
                p.sendMessage(TextUtil.msg("<#F87171>Para desbloquear <#FACC15>Herrero <#F87171>necesitas "
                    + BLACKSMITH_REQUIRED_BASIC_JOBS + " oficios base a Nivel " + BLACKSMITH_REQUIRED_BASIC_LEVEL
                    + " (" + basicAt3 + "/" + BLACKSMITH_REQUIRED_BASIC_JOBS + ")."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                return false;
            }
        }
        if (cur.level() == 0 && "choro".equals(jobId)) {
            long baseAt3 = jobs.values().stream()
                .filter(j -> !CLANDESTINE_IDS.contains(j.jobId()) && !LEGACY_EXPLORER_JOB_ID.equals(j.jobId()) && j.level() >= 3)
                .count();
            if (baseAt3 < 3) {
                p.sendMessage(TextUtil.msg("<#F87171>Para desbloquear <#FACC15>Choro <#F87171>necesitas 3 profesiones base a Nivel 3 (" + baseAt3 + "/3)."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                return false;
            }
        }
        if (cur.level() == 0 && "asesino".equals(jobId)) {
            int choroLvl = jobs.getOrDefault("choro", new DatabaseManager.JobData("choro", 0, 0.0, 0)).level();
            if (choroLvl < 2) {
                p.sendMessage(TextUtil.msg("<#F87171>Para desbloquear <#FACC15>Asesino <#F87171>necesitas <#FACC15>Choro Nivel 2 <#94A3B8>(actual: Nv." + choroLvl + ")."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                return false;
            }
        }
        int maxLvl = maxLevelForJob(jobId);
        if (cur.level() >= maxLvl) {
            String title = specialLevelTitle(jobId, maxLvl);
            String extra = title != null ? " (" + title + ")" : "";
            p.sendMessage(TextUtil.msg("<#FACC15>" + def.displayName() + " ya está al Nivel máximo (" + maxLvl + ")" + extra + "."));
            return false;
        }
        int nextLevel = cur.level() + 1;
        int reqActions = computeRequiredActions(def, nextLevel);
        if (cur.level() > 0 && cur.actionsDone() < reqActions) {
            int remaining = reqActions - cur.actionsDone();
            p.sendMessage(TextUtil.msg("<#F87171>Aún te faltan <#FACC15>" + remaining + " " + def.actionLabel()
                + " <#F87171>en <#38BDF8>" + def.displayName() + " <#94A3B8>(" + cur.actionsDone() + "/" + reqActions + ") <#F87171>para subir a Nv." + nextLevel + "."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        boolean firstFree = cur.level() == 0 && isFirstBaseJobFree(jobs, jobId);
        double cost = (cur.level() == 0) ? (firstFree ? 0.0 : def.unlockCost()) : getLevelUpCostForPlayer(p.getUniqueId(), jobId, nextLevel);
        if (cost > 0.0) {
            if (!plugin.eco().has(p, cost)) {
                double missing = cost - plugin.eco().getBalance(p);
                p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing) + " <#F87171>para subir " + def.displayName() + "."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                return false;
            }
            if (!plugin.eco().withdraw(p, cost)) return false;
        }

        plugin.db().savePlayerJob(p.getUniqueId(), jobId, nextLevel, cur.xp(), cur.actionsDone());
        if (SORCERER_JOB_ID.equals(jobId) && plugin.sorcery() != null) {
            plugin.sorcery().syncPlayerStats(p);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.25f);
        var eco = plugin.economyConfig();
        if (FISHER_JOB_ID.equals(jobId) && nextLevel == FISHER_MAX_LEVEL) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F97316><bold>🔥 ¡ASCENDISTE A PESCADOR INFERNAL (Nv.11)!</bold> <#CBD5E1>Ahora puedes pescar en la lava del <#F97316>Nether <#CBD5E1>usando una <#FACC15>Caña de Pescar de Netherite<#CBD5E1>."));
            Bukkit.broadcast(TextUtil.msg("<#F97316>🔥 <#FACC15>" + p.getName() + " <#CBD5E1>desbloqueó el estatus de <#F97316><bold>Pescador Infernal (Nv.11)</bold><#CBD5E1>!"));
        } else if (MINER_JOB_ID.equals(jobId) && nextLevel == MINER_MAX_LEVEL) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
            p.sendMessage(TextUtil.msg("<#38BDF8><bold>⛏ ¡ASCENDISTE A MAESTRO PROSPECTADOR (Nv.11)!</bold> <#CBD5E1>Desbloqueaste el <#FACC15>Trueque VIP de Iridio <#CBD5E1>en <#38BDF8>/minero<#CBD5E1>."));
            Bukkit.broadcast(TextUtil.msg("<#38BDF8>⛏ <#FACC15>" + p.getName() + " <#CBD5E1>alcanzó <#38BDF8><bold>Maestro Prospectador (Nv.11)</bold><#CBD5E1>!"));
        } else if (WOODCUTTER_JOB_ID.equals(jobId) && nextLevel == WOODCUTTER_MAX_LEVEL) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
            p.sendMessage(TextUtil.msg("<#4ADE80><bold>🪓 ¡ASCENDISTE A MAESTRO CARPINTERO (Nv.11)!</bold> <#CBD5E1>Ahora recibes <#FACC15>+25% de pago <#CBD5E1>y encargos VIP en <#38BDF8>/lenador<#CBD5E1>."));
            Bukkit.broadcast(TextUtil.msg("<#4ADE80>🪓 <#FACC15>" + p.getName() + " <#CBD5E1>alcanzó <#4ADE80><bold>Maestro Carpintero (Nv.11)</bold><#CBD5E1>!"));
        } else if (HUNTER_JOB_ID.equals(jobId) && nextLevel >= 11) {
            String title = specialLevelTitle(HUNTER_JOB_ID, nextLevel);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.05f);
            p.sendMessage(TextUtil.msg("<#F59E0B><bold>⚔ ¡" + title + " (Cazador Nv." + nextLevel + ")!</bold> <#CBD5E1>Desbloqueaste una nueva invocación diaria en <#38BDF8>/cazador<#CBD5E1>."));
            if (nextLevel == HUNTER_MAX_LEVEL) {
                Bukkit.broadcast(TextUtil.msg("<#F59E0B>⚔ <#FACC15>" + p.getName() + " <#CBD5E1>alcanzó <#F59E0B><bold>Matador de Amaru (Cazador Nv.16)</bold><#CBD5E1>!"));
            }
        } else if (CLANDESTINE_IDS.contains(jobId)) {
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ " + def.displayName() + " ahora es <#FACC15>Nivel " + nextLevel));
        } else {
            double newJobCap = computeJobDailyCap(nextLevel, eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
            int bonusPct = (int) Math.round(Math.max(0, nextLevel - 1) * eco.jobMoneyPctPerLevel(jobId) * 100.0);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ " + def.displayName() + " ahora es <#FACC15>Nivel " + nextLevel
                + " <#CBD5E1>· Tope diario de " + def.displayName() + ": <#4ADE80>" + TextUtil.formatSoles(newJobCap)
                + " <#94A3B8>(Pago +" + bonusPct + "%)"));
        }
        return true;
    }

    public void grantDirectJobXpAndActions(Player p, String jobId, double xp, int actionPoints) {
        if (p == null || jobId == null) return;
        JobDef def = JOBS.stream().filter(j -> j.id().equals(jobId)).findFirst().orElse(null);
        if (def == null) return;
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        DatabaseManager.JobData jd = jobs.get(jobId);
        if (jd == null || jd.level() <= 0) return;
        int prevActions = jd.actionsDone();
        int newActions = prevActions + Math.max(0, actionPoints);
        double newXp = jd.xp() + Math.max(0.0, xp);
        plugin.db().savePlayerJob(p.getUniqueId(), jobId, jd.level(), newXp, newActions);
        int maxLvl = maxLevelForJob(jobId);
        if (jd.level() < maxLvl) {
            int req = computeRequiredActions(def, jd.level() + 1);
            if (req > 0 && prevActions < req && newActions >= req) {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.3f);
                p.sendMessage(TextUtil.msg("<#FACC15>★ ¡Meta alcanzada en <#4ADE80>" + def.displayName()
                    + " <#CBD5E1>(" + newActions + "/" + req + " " + def.actionLabel() + ")! Ya puedes subir a <#FACC15>Nv."
                    + (jd.level() + 1) + " <#CBD5E1>en <#38BDF8>/jobs<#CBD5E1>."));
            }
        }
    }

    private void payJob(Player p, String jobId, double basePay, double baseXp, int actionPoints, boolean fromSpawner) {
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        DatabaseManager.JobData jd = jobs.get(jobId);
        if (jd == null || jd.level() <= 0) return;

        JobDef def = JOBS.stream().filter(j -> j.id().equals(jobId)).findFirst().orElse(null);
        if (def == null) return;

        ensureDaySynced(p.getUniqueId());
        String today = plugin.currentDayKey();
        // Reload after potential day reset so daily_earned is fresh
        jd = plugin.db().getPlayerJobs(p.getUniqueId()).getOrDefault(jobId, jd);
        var eco = plugin.economyConfig();
        double cap = computeJobDailyCap(jd.level(), eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
        double earnedToday = jd.earnedForDay(today);
        double remaining = Math.max(0.0, cap - earnedToday);

        int prevActions = jd.actionsDone();
        int addedActions = (actionPoints <= 0) ? 0
            : (fromSpawner ? Math.max(0, actionPoints / 3) : actionPoints);
        int newActions = prevActions + addedActions;
        double xpGain = baseXp * (1.0 + (jd.level() - 1) * def.xpPctPerLvl());
        double moneyPct = CLANDESTINE_IDS.contains(jobId) ? def.moneyPctPerLvl() : eco.jobMoneyPctPerLevel(jobId);

        double actual = 0.0;
        if (remaining > 0.0) {
            double amount = computePayout(basePay, jd.level(), moneyPct, fromSpawner, eco.jobsSpawnerPayRatio());
            actual = Math.min(remaining, amount);
            if (actual > 0.0) {
                plugin.eco().deposit(p, actual);
                plugin.db().savePlayerJobDailyEarned(p.getUniqueId(), jobId, today, earnedToday + actual);
            }
        }

        plugin.db().savePlayerJob(p.getUniqueId(), jobId, jd.level(), jd.xp() + xpGain, newActions);

        // Notify once the moment the player crosses the activity threshold for the next level!
        int maxLvl = maxLevelForJob(jobId);
        if (jd.level() < maxLvl) {
            int req = computeRequiredActions(def, jd.level() + 1);
            if (req > 0 && prevActions < req && newActions >= req) {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.3f);
                p.sendMessage(TextUtil.msg("<#FACC15>★ ¡Meta alcanzada en <#4ADE80>" + def.displayName()
                    + " <#CBD5E1>(" + newActions + "/" + req + " " + def.actionLabel() + ")! Ya puedes subir a <#FACC15>Nv."
                    + (jd.level() + 1) + " <#CBD5E1>en <#38BDF8>/jobs<#CBD5E1>."));
            }
        }

        if (actual > 0.0) {
            int nextReq = jd.level() < maxLvl ? computeRequiredActions(def, jd.level() + 1) : 0;
            String progStr = nextReq > 0
                ? " · " + newActions + "/" + nextReq + " " + def.actionLabel()
                : "";
            p.sendActionBar(TextUtil.mm("<#4ADE80>+" + String.format("%.1f", actual) + " S/ <#94A3B8>(" + def.displayName()
                + " Nv." + jd.level() + progStr + " · " + Math.round(earnedToday + actual) + "/" + Math.round(cap) + " S/)"));
        } else if (remaining <= 0.0 && basePay > 0.0) {
            p.sendActionBar(TextUtil.mm("<#FACC15>⚠ Tope diario de " + def.displayName()
                + " alcanzado (" + Math.round(cap) + " S/) <#94A3B8>· Sigue sumando progreso"));
        }
    }

    private void ensureDaySynced(UUID uuid) {
        String today = plugin.currentDayKey();
        var profile = plugin.db().getPlayerProfile(uuid);
        if (!today.equals(profile.dailyResetDay())) {
            plugin.db().updatePlayerColumn(uuid, "daily_jobs_earned", 0.0);
            plugin.db().updatePlayerColumn(uuid, "daily_sell_earned", 0.0);
            plugin.db().updatePlayerColumn(uuid, "daily_reset_day", today);
            plugin.db().resetPlayerJobDailyEarned(uuid, today);
        }
    }

    /**
     * Public API for Block 5B (Estación de Forja): credits Blacksmith XP and forge activity
     * when forging custom equipment and investing Soles (S/).
     *
     * @param p             Blacksmith player (must have blacksmith unlocked, level >= 1)
     * @param baseXp        Base forge XP reward (e.g. ForgeRecipe.forgeXpReward())
     * @param solesInvested Soles (S/) invested in the forge
     * @return actual XP credited (0.0 if ineligible)
     */
    public double grantBlacksmithForgeXp(Player p, double baseXp, double solesInvested) {
        if (p == null) return 0.0;
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        DatabaseManager.JobData jd = jobs.get(BLACKSMITH_JOB_ID);
        if (jd == null || jd.level() <= 0) return 0.0;

        JobDef def = JOBS.stream().filter(j -> BLACKSMITH_JOB_ID.equals(j.id())).findFirst().orElse(null);
        if (def == null) return 0.0;

        double xpGain = computeBlacksmithForgeXpGain(jd.level(), baseXp, solesInvested, def.xpPctPerLvl());
        if (xpGain <= 0.0) return 0.0;

        int prevActions = jd.actionsDone();
        int newActions = prevActions + 1;
        plugin.db().savePlayerJob(p.getUniqueId(), BLACKSMITH_JOB_ID, jd.level(), jd.xp() + xpGain, newActions);

        if (jd.level() < MAX_JOB_LEVEL) {
            int req = computeRequiredActions(def, jd.level() + 1);
            if (req > 0 && prevActions < req && newActions >= req) {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.3f);
                p.sendMessage(TextUtil.msg("<#FACC15>★ ¡Meta alcanzada en <#4ADE80>" + def.displayName()
                    + " <#CBD5E1>(" + newActions + "/" + req + " " + def.actionLabel() + ")! Ya puedes subir a <#FACC15>Nv."
                    + (jd.level() + 1) + " <#CBD5E1>en <#38BDF8>/jobs<#CBD5E1>."));
            }
        }

        int nextReq = jd.level() < MAX_JOB_LEVEL ? computeRequiredActions(def, jd.level() + 1) : 0;
        String progStr = nextReq > 0
            ? " · " + newActions + "/" + nextReq + " " + def.actionLabel()
            : "";
        p.sendActionBar(TextUtil.mm("<#38BDF8>+" + String.format("%.1f", xpGain) + " XP Forja <#94A3B8>("
            + def.displayName() + " Nv." + jd.level() + progStr + ")"));
        return xpGain;
    }

    // ==================== HELPERS PUROS DE HECHICERO (JUNIT 5 TESTEABLES) ====================

    public static int sorcererMaxSlots(int level) {
        int clamped = Math.max(1, Math.min(MAX_JOB_LEVEL, level));
        return Math.min(24, 4 + clamped * 2);
    }

    public static double sorcererMaxManaBonus(int level) {
        return Math.max(0, Math.min(MAX_JOB_LEVEL, level)) * 15.0;
    }

    public static double sorcererRegenBonus(int level) {
        return Math.max(0, Math.min(MAX_JOB_LEVEL, level)) * 0.6;
    }

    public static int sorcererMaxRegisterCount(int level) {
        if (level >= 8) return 3;
        if (level >= 5) return 2;
        if (level >= 3) return 1;
        return 0;
    }

    public static boolean sorcererAllowsLoop(int level) {
        return level >= 8;
    }

    /**
     * Otorga progreso de Hechicero (acciones, XP y Soles) respetando tope diario y penalización de spawner.
     */
    public double grantSorceryProgress(Player p, double baseSoles, double baseXp, boolean fromSpawner) {
        if (p == null) return 0.0;
        ensureDaySynced(p.getUniqueId());
        String today = plugin.currentDayKey();
        var eco = plugin.economyConfig();
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        DatabaseManager.JobData jd = jobs.get(SORCERER_JOB_ID);
        if (jd == null || jd.level() <= 0) return 0.0;

        JobDef def = JOBS.stream().filter(j -> SORCERER_JOB_ID.equals(j.id())).findFirst().orElse(null);
        if (def == null) return 0.0;

        double mult = fromSpawner ? eco.jobsSpawnerPayRatio() : 1.0;
        double xpGain = Math.max(0.0, baseXp * mult * (1.0 + Math.max(0, jd.level() - 1) * def.xpPctPerLvl()));
        int prevActions = jd.actionsDone();
        int newActions = prevActions + 1;
        plugin.db().savePlayerJob(p.getUniqueId(), SORCERER_JOB_ID, jd.level(), jd.xp() + xpGain, newActions);

        double actualSoles = 0.0;
        if (baseSoles > 0.0) {
            double cap = computeJobDailyCap(jd.level(), eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap());
            double earnedToday = jd.earnedForDay(today);
            double remaining = Math.max(0.0, cap - earnedToday);
            double raw = computePayout(baseSoles, jd.level(), def.moneyPctPerLvl(), fromSpawner, eco.jobsSpawnerPayRatio());
            actualSoles = Math.min(remaining, Math.round(raw * 100.0) / 100.0);
            if (actualSoles > 0.0) {
                plugin.eco().deposit(p, actualSoles);
                plugin.db().savePlayerJobDailyEarned(p.getUniqueId(), SORCERER_JOB_ID, today, earnedToday + actualSoles);
            }
        }

        if (jd.level() < MAX_JOB_LEVEL) {
            int req = computeRequiredActions(def, jd.level() + 1);
            if (req > 0 && prevActions < req && newActions >= req) {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.3f);
                p.sendMessage(TextUtil.msg("<#C084FC>✦ ¡Meta alcanzada en <#E879F9>" + def.displayName()
                    + " <#CBD5E1>(" + newActions + "/" + req + " " + def.actionLabel() + ")! Ya puedes subir a <#FACC15>Nv."
                    + (jd.level() + 1) + " <#CBD5E1>en <#38BDF8>/jobs<#CBD5E1>."));
            }
        }
        return actualSoles;
    }

    /**
     * Pays direct Soles (e.g. Rinconada mob drops) while strictly enforcing the player's
     * daily Hunter job cap and grinder/spawner density throttling.
     */
    public double payDirectJobSoles(Player p, double baseAmount, boolean fromGrinder) {
        return payDirectJobSoles(p, "hunter", baseAmount, fromGrinder);
    }

    public double payDirectJobSoles(Player p, String jobId, double baseAmount, boolean fromGrinder) {
        if (p == null || baseAmount <= 0.0) return 0.0;
        String targetJob = (jobId != null && !jobId.isBlank()) ? jobId : "hunter";
        ensureDaySynced(p.getUniqueId());
        String today = plugin.currentDayKey();
        var eco = plugin.economyConfig();
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        DatabaseManager.JobData jd = jobs.get(targetJob);
        int lvl = jd != null ? jd.level() : 0;
        double cap = lvl > 0
            ? computeJobDailyCap(lvl, eco.jobsBaseDailyCap(), eco.jobsCapPerLevel(), eco.jobsMaxDailyCap())
            : eco.jobsBaseDailyCap();
        double earnedToday = jd != null ? jd.earnedForDay(today) : 0.0;
        double remaining = Math.max(0.0, cap - earnedToday);
        if (remaining <= 0.0) return 0.0;

        double raw = baseAmount * (fromGrinder ? eco.jobsSpawnerPayRatio() : 1.0);
        double actual = Math.min(remaining, Math.round(raw * 100.0) / 100.0);
        if (actual > 0.0) {
            plugin.eco().deposit(p, actual);
            plugin.db().savePlayerJobDailyEarned(p.getUniqueId(), targetJob, today, earnedToday + actual);
        }
        return actual;
    }

    public boolean isGrinderBurst(Player killer, Location loc) {
        if (killer == null || loc == null) return false;
        return isHunterGrinderBurst(killer.getUniqueId(), loc, plugin.economyConfig());
    }

    private String blockKey(Block b) {
        return b.getWorld().getName() + ":" + b.getX() + ":" + b.getY() + ":" + b.getZ();
    }

    private static int packChunkLocalCoords(Block b) {
        int lx = b.getX() & 0xF;
        int lz = b.getZ() & 0xF;
        int yOff = Math.max(0, Math.min(4095, b.getY() + 64));
        return lx | (lz << 4) | (yOff << 8);
    }

    private void markPlayerPlaced(Block b) {
        playerPlacedBlocks.add(blockKey(b));
        Chunk ch = b.getChunk();
        PersistentDataContainer pdc = ch.getPersistentDataContainer();
        int packed = packChunkLocalCoords(b);
        int[] existing = pdc.get(placedBlocksChunkKey, PersistentDataType.INTEGER_ARRAY);
        if (existing == null || existing.length == 0) {
            pdc.set(placedBlocksChunkKey, PersistentDataType.INTEGER_ARRAY, new int[]{packed});
            return;
        }
        for (int v : existing) {
            if (v == packed) return;
        }
        int start = existing.length >= MAX_CHUNK_PLACED_ENTRIES ? existing.length - MAX_CHUNK_PLACED_ENTRIES + 1 : 0;
        int len = existing.length - start;
        int[] next = new int[len + 1];
        System.arraycopy(existing, start, next, 0, len);
        next[len] = packed;
        pdc.set(placedBlocksChunkKey, PersistentDataType.INTEGER_ARRAY, next);
    }

    public boolean isPlayerPlacedReadOnly(Block b) {
        if (b == null) {
            return false;
        }
        if (playerPlacedBlocks.contains(blockKey(b))) {
            return true;
        }
        PersistentDataContainer pdc = b.getChunk().getPersistentDataContainer();
        int[] existing = pdc.get(placedBlocksChunkKey, PersistentDataType.INTEGER_ARRAY);
        if (existing == null || existing.length == 0) {
            return false;
        }
        int packed = packChunkLocalCoords(b);
        for (int v : existing) {
            if (v == packed) {
                return true;
            }
        }
        return false;
    }

    public boolean isFisherAntiAfkBlocked(UUID uuid) {
        if (uuid == null) {
            return false;
        }
        FishPoseState state = lastFishPose.get(uuid);
        if (state == null) {
            return false;
        }
        var eco = plugin.economyConfig();
        int maxStatic = eco != null ? eco.fisherAntiAfkMaxStatic() : 10;
        return state.count > maxStatic;
    }

    private boolean consumePlayerPlaced(Block b) {
        boolean inMem = playerPlacedBlocks.remove(blockKey(b));
        Chunk ch = b.getChunk();
        PersistentDataContainer pdc = ch.getPersistentDataContainer();
        int[] existing = pdc.get(placedBlocksChunkKey, PersistentDataType.INTEGER_ARRAY);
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
            pdc.remove(placedBlocksChunkKey);
        } else {
            int[] next = new int[existing.length - 1];
            System.arraycopy(existing, 0, next, 0, foundIdx);
            System.arraycopy(existing, foundIdx + 1, next, foundIdx, existing.length - foundIdx - 1);
            pdc.set(placedBlocksChunkKey, PersistentDataType.INTEGER_ARRAY, next);
        }
        return true;
    }

    private static boolean isFarmCrop(Material m) {
        return m == Material.WHEAT || m == Material.CARROTS || m == Material.POTATOES
            || m == Material.BEETROOTS || m == Material.NETHER_WART;
    }

    private static boolean hasSilkTouch(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        return hand != null && !hand.getType().isAir() && hand.containsEnchantment(Enchantment.SILK_TOUCH);
    }

    private static boolean isEliteMob(EntityType type) {
        return type == EntityType.BLAZE || type == EntityType.WITHER_SKELETON
            || type == EntityType.RAVAGER || type == EntityType.WARDEN
            || type == EntityType.ELDER_GUARDIAN || type == EntityType.EVOKER
            || type == EntityType.PIGLIN_BRUTE;
    }

    private static boolean isGrinderMob(EntityType type) {
        return type == EntityType.ENDERMAN || type == EntityType.ZOMBIFIED_PIGLIN;
    }

    private boolean isHunterGrinderBurst(UUID uuid, Location loc, EconomyConfig eco) {
        if (loc == null || loc.getWorld() == null) return false;
        long now = System.currentTimeMillis();
        long windowMs = Math.max(5L, eco.hunterGrinderWindowSeconds()) * 1000L;
        double r = eco.hunterGrinderRadius();
        double rSq = r * r;
        String wName = loc.getWorld().getName();
        Deque<KillSample> deque = recentHunterKills.computeIfAbsent(uuid, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && (now - deque.peekFirst().timeMs()) > windowMs) {
                deque.pollFirst();
            }
            deque.addLast(new KillSample(now, wName, loc.getX(), loc.getY(), loc.getZ()));
            int nearby = 0;
            for (KillSample ks : deque) {
                if (!wName.equals(ks.world())) continue;
                double dx = ks.x() - loc.getX();
                double dy = ks.y() - loc.getY();
                double dz = ks.z() - loc.getZ();
                if (dx * dx + dy * dy + dz * dz <= rSq) {
                    nearby++;
                }
            }
            return nearby > eco.hunterGrinderMaxKills();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID u = event.getPlayer().getUniqueId();
        recentHunterKills.remove(u);
        lastFishPose.remove(u);
        recentBlacksmithCrafts.remove(u);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block b = event.getBlock();
        // Farm crops are planted manually by design; bonemeal abuse is tracked separately.
        if (!isFarmCrop(b.getType())) {
            markPlayerPlaced(b);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFertilize(BlockFertilizeEvent event) {
        Block base = event.getBlock();
        if (isFarmCrop(base.getType())) {
            bonemealedCrops.add(blockKey(base));
        }
        for (BlockState bs : event.getBlocks()) {
            if (isFarmCrop(bs.getType())) {
                bonemealedCrops.add(blockKey(bs.getBlock()));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        markPistonTargets(event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        markPistonTargets(event.getBlocks(), event.getDirection());
    }

    private void markPistonTargets(List<Block> blocks, BlockFace dir) {
        for (Block b : blocks) {
            markPlayerPlaced(b.getRelative(dir));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobSpawn(CreatureSpawnEvent event) {
        var reason = event.getSpawnReason();
        if (reason == CreatureSpawnEvent.SpawnReason.SPAWNER
                || reason == CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER
                || reason == CreatureSpawnEvent.SpawnReason.REINFORCEMENTS
                || reason == CreatureSpawnEvent.SpawnReason.NETHER_PORTAL
                || reason == CreatureSpawnEvent.SpawnReason.SILVERFISH_BLOCK
                || reason == CreatureSpawnEvent.SpawnReason.ENDER_PEARL) {
            event.getEntity().addScoreboardTag(SPAWNER_TAG);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCustomBlockBreak(CustomBlockBreakEvent event) {
        String id = event.customBlock().id().asString();
        Player p = Bukkit.getPlayer(event.player().uuid());
        if (p == null) return;
        if (consumePlayerPlaced(event.bukkitBlock())) return;

        var eco = plugin.economyConfig();
        if (eco.jobsBlockSilkTouchOres() && hasSilkTouch(p)) {
            return;
        }

        double pay;
        int pts;
        switch (id) {
            case "ctm:cobalt_ore" -> { pay = eco.minerCobaltPay(); pts = 3; }
            case "ctm:titanium_ore" -> { pay = eco.minerTitaniumPay(); pts = 3; }
            case "ctm:tungsten_ore" -> { pay = eco.minerTungstenPay(); pts = 4; }
            case "ctm:osmium_ore" -> { pay = eco.minerOsmiumPay(); pts = 4; }
            case "ctm:iridium_ore" -> { pay = eco.minerIridiumPay(); pts = 5; }
            default -> { pay = 0.0; pts = 0; }
        }
        if (id.equals("ctm:cobalt_ore") || id.equals("ctm:titanium_ore")) {
            plugin.db().incrementPlayerInt(p.getUniqueId(), "cobalt_titanium_mined", 1);
        }
        if (pay > 0) {
            payJob(p, "miner", pay, pay * 0.5, pts, false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVanillaBlockBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        Player p = event.getPlayer();
        String key = blockKey(b);
        if (consumePlayerPlaced(b)) {
            bonemealedCrops.remove(key);
            return;
        }

        Material m = b.getType();
        var eco = plugin.economyConfig();

        // 1. Miner: stone_common (0 by default) & natural vanilla ores (Silk Touch blocked except Ancient Debris)
        double orePay = 0.0;
        int orePts = 0;
        boolean isStoneCommon = false;
        switch (m) {
            case STONE, DEEPSLATE, GRANITE, DIORITE, ANDESITE, TUFF, NETHERRACK, BLACKSTONE -> {
                orePay = eco.minerStoneCommonPay();
                orePts = 0;
                isStoneCommon = true;
            }
            case NETHER_QUARTZ_ORE -> { orePay = eco.minerNetherQuartzPay(); orePts = 1; }
            case COAL_ORE, DEEPSLATE_COAL_ORE, COPPER_ORE, DEEPSLATE_COPPER_ORE -> {
                orePay = eco.minerCoalCopperPay();
                orePts = 1;
            }
            case NETHER_GOLD_ORE -> { orePay = eco.minerNetherGoldPay(); orePts = 1; }
            case IRON_ORE, DEEPSLATE_IRON_ORE, REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE, LAPIS_ORE, DEEPSLATE_LAPIS_ORE -> {
                orePay = eco.minerIronRedstoneLapisPay();
                orePts = 1;
            }
            case GOLD_ORE, DEEPSLATE_GOLD_ORE -> { orePay = eco.minerGoldPay(); orePts = 2; }
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, EMERALD_ORE, DEEPSLATE_EMERALD_ORE -> {
                orePay = eco.minerDiamondEmeraldPay();
                orePts = 3;
            }
            case ANCIENT_DEBRIS -> { orePay = eco.minerAncientDebrisPay(); orePts = 4; }
            default -> {}
        }
        if (isStoneCommon || orePts > 0) {
            if (!isStoneCommon && m != Material.ANCIENT_DEBRIS && eco.jobsBlockSilkTouchOres() && hasSilkTouch(p)) {
                return;
            }
            if (orePay > 0.0) {
                payJob(p, "miner", orePay, orePay * 0.4, orePts, false);
            }
            return;
        }

        // 2. Woodcutter: natural logs
        String name = m.name();
        if ((name.endsWith("_LOG") || name.endsWith("_STEM")) && !name.startsWith("STRIPPED_")) {
            double logPay = eco.woodcutterLogPay();
            if (logPay > 0.0) {
                payJob(p, "woodcutter", logPay, logPay * 0.5, 1, false);
            }
            return;
        }

        // 3. Farmer: ripe crops (anti-bonemeal)
        if (isFarmCrop(m) && b.getBlockData() instanceof Ageable ageable && ageable.getAge() >= ageable.getMaximumAge()) {
            boolean wasBonemealed = bonemealedCrops.remove(key);
            if (wasBonemealed && eco.jobsBlockBonemealedCrops()) {
                return;
            }
            double cropPay = (m == Material.NETHER_WART) ? eco.farmerNetherWartPay() : eco.farmerCropPay();
            if (cropPay > 0.0) {
                payJob(p, "farmer", cropPay, cropPay * 0.5, 1, false);
            }
            int farmerLvl = getJobLevel(p.getUniqueId(), "farmer");
            if (farmerLvl > 0 && ThreadLocalRandom.current().nextDouble() < Math.max(0, farmerLvl - 1) * 0.02) {
                Collection<ItemStack> drops = b.getDrops(p.getInventory().getItemInMainHand());
                for (ItemStack drop : drops) {
                    b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.3, 0.5), drop);
                    break;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobDeath(EntityDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (RinconadaMobManager.isReinforcement(victim) || RinconadaMobManager.isGrandReward(victim)) {
            return;
        }
        Player killer = victim.getKiller();
        if (killer == null) return;

        var eco = plugin.economyConfig();
        boolean fromSpawner = victim.getScoreboardTags().contains(SPAWNER_TAG);

        double pay = 0.0;
        int pts = 1;
        boolean isBoss = false;
        if (victim.getScoreboardTags().contains("ctm_major_boss")) {
            pay = eco.hunterMajorBossPay();
            pts = 6;
            isBoss = true;
        } else if (victim.getScoreboardTags().contains("ctm_mini_boss")) {
            pay = eco.hunterMiniBossPay();
            pts = 4;
            isBoss = true;
        } else if (victim.getScoreboardTags().contains("ctm_rinconada_mob")) {
            pay = eco.hunterRinconadaMobPay();
            pts = 2;
        } else if (victim instanceof Monster) {
            EntityType type = victim.getType();
            if (isEliteMob(type)) {
                pay = eco.hunterEliteMobPay();
                pts = 2;
            } else if (isGrinderMob(type)) {
                pay = eco.hunterGrinderMobPay();
                pts = 1;
            } else {
                pay = eco.hunterCommonMobPay();
                pts = 1;
            }
        }
        if (pay > 0.0) {
            boolean effectiveFromSpawner = fromSpawner;
            if (!effectiveFromSpawner && !isBoss && isHunterGrinderBurst(killer.getUniqueId(), victim.getLocation(), eco)) {
                effectiveFromSpawner = true;
            }
            payJob(killer, "hunter", pay, pay * 0.5, pts, effectiveFromSpawner);
        }

        // Pasiva PvE de Choro ("Mano Larga"): Nv.3+ probabilidad de drop extra vanilla
        int choroLvl = getJobLevel(killer.getUniqueId(), "choro");
        if (choroLvl >= 3 && !event.getDrops().isEmpty() && !fromSpawner) {
            double extraChance = PvpPowerScoreMath.computeChoroManoLargaChance(choroLvl);
            if (extraChance > 0.0 && ThreadLocalRandom.current().nextDouble() < extraChance) {
                List<ItemStack> eligible = event.getDrops().stream()
                    .filter(it -> it != null && !it.getType().isAir() && ItemUtil.getCustomId(it) == null && it.getMaxStackSize() > 1)
                    .toList();
                if (!eligible.isEmpty()) {
                    ItemStack pick = eligible.get(ThreadLocalRandom.current().nextInt(eligible.size())).clone();
                    pick.setAmount(1);
                    event.getDrops().add(pick);
                }
            }
        }

        // Progresión PvE de Rondero / Policía: solo contra Illagers / Raids con daño directo del jugador
        boolean isRaidMob = isRaidIllagerType(victim.getType()) || (victim instanceof Raider r && r.getRaid() != null);
        if (isRaidMob) {
            int lawLvl = getJobLevel(killer.getUniqueId(), LAW_JOB_ID);
            if (lawLvl > 0) {
                double raidPay = eco.lawIllagerPay();
                payJob(killer, LAW_JOB_ID, raidPay, raidPay * 0.6, 1, fromSpawner);
                int extraRolls = PvpPowerScoreMath.computeLawRaidLootingExtra(lawLvl);
                if (extraRolls > 0 && !event.getDrops().isEmpty()) {
                    List<ItemStack> vanillaDrops = event.getDrops().stream()
                        .filter(it -> it != null && !it.getType().isAir() && ItemUtil.getCustomId(it) == null && it.getMaxStackSize() > 1)
                        .toList();
                    for (int i = 0; i < extraRolls && !vanillaDrops.isEmpty(); i++) {
                        if (ThreadLocalRandom.current().nextDouble() < 0.55) {
                            ItemStack bonus = vanillaDrops.get(ThreadLocalRandom.current().nextInt(vanillaDrops.size())).clone();
                            bonus.setAmount(1);
                            event.getDrops().add(bonus);
                        }
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRaidFinish(RaidFinishEvent event) {
        double reward = plugin.economyConfig().lawRaidWinPay();
        for (Player winner : event.getWinners()) {
            if (winner == null || !winner.isOnline()) continue;
            int lawLvl = getJobLevel(winner.getUniqueId(), LAW_JOB_ID);
            if (lawLvl > 0) {
                payJob(winner, LAW_JOB_ID, reward, reward * 0.5, 3, false);
                String role = getJobDisplayNameForBranch(LAW_JOB_ID, plugin.db().getPlayerProfile(winner.getUniqueId()).rankBranch());
                winner.sendMessage(TextUtil.msg("<#38BDF8>🛡 ¡Raid repelida! Bono de <#FACC15>" + role + "<#38BDF8>: <#4ADE80>+"
                    + TextUtil.formatSoles(reward) + "<#94A3B8> (respeta tope diario)."));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunterPveBonus(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        Entity target = event.getEntity();
        if (target instanceof Player) return; // Strictly PvE only, NEVER PvP!
        if (!(target instanceof Monster)) return;
        int lvl = getJobLevel(attacker.getUniqueId(), "hunter");
        if (lvl > 0) {
            event.setDamage(event.getDamage() * (1.0 + Math.max(0, lvl - 1) * 0.01));
        }
    }

    public boolean recordAndCheckFisherAntiAfk(Player p) {
        if (p == null) return false;
        var eco = plugin.economyConfig();
        Location loc = p.getLocation();
        String world = loc.getWorld() != null ? loc.getWorld().getName() : "";
        FishPoseState probe = new FishPoseState(
            world, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(),
            Math.round(loc.getYaw() / 2.0f), Math.round(loc.getPitch() / 2.0f), 1
        );
        FishPoseState prev = lastFishPose.get(p.getUniqueId());
        int streak = probe.samePose(prev) ? prev.count + 1 : 1;
        lastFishPose.put(p.getUniqueId(), new FishPoseState(
            probe.world, probe.bx, probe.by, probe.bz, probe.yawBucket, probe.pitchBucket, streak
        ));
        return streak > eco.fisherAntiAfkMaxStatic();
    }

    public void rewardFisherCatch(Player p, double payMultiplier) {
        if (p == null) return;
        double catchPay = plugin.economyConfig().fisherCatchPay() * Math.max(0.1, payMultiplier);
        if (catchPay > 0.0) {
            payJob(p, FISHER_JOB_ID, catchPay, catchPay * 0.4, 1, false);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player p = event.getPlayer();
        if (recordAndCheckFisherAntiAfk(p)) {
            p.sendActionBar(TextUtil.mm("<#F87171>⚓ Anti-AFK: muévete o gira la cámara para seguir cobrando y obteniendo peces raros."));
            return;
        }
        rewardFisherCatch(p, 1.0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraftEquipment(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        ItemStack result = event.getRecipe() != null ? event.getRecipe().getResult() : event.getCurrentItem();
        if (result == null || result.getType().isAir()) return;

        // Forge-exclusive custom equipment is crafted solely in the Forge Station (Block 5B)
        String customId = ItemUtil.getCustomId(result);
        if (ForgeRecipeCatalog.isForgeExclusiveItem(customId)) return;

        String matName = result.getType().name();
        if (!isBlacksmithCraftableEquipment(matName)) return;

        if (getJobLevel(p.getUniqueId(), BLACKSMITH_JOB_ID) <= 0) return;

        var eco = plugin.economyConfig();
        long now = System.currentTimeMillis();
        long cooldownMs = eco.blacksmithCraftCooldownSeconds() * 1000L;
        int maxPerMinute = eco.blacksmithMaxCraftsPerMinute();

        Deque<Long> history = recentBlacksmithCrafts.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        synchronized (history) {
            while (!history.isEmpty() && (now - history.peekFirst()) > 60_000L) {
                history.pollFirst();
            }
            if (!canGrantBlacksmithCraftXp(history, now, cooldownMs, maxPerMinute)) {
                return;
            }
            history.addLast(now);
        }

        double weight = computeVanillaCraftWeight(matName);
        double pay = Math.round(eco.blacksmithVanillaCraftPay() * weight * 100.0) / 100.0;
        double xp = Math.round(eco.blacksmithVanillaCraftXp() * weight * 100.0) / 100.0;
        if (pay > 0.0 || xp > 0.0) {
            payJob(p, BLACKSMITH_JOB_ID, pay, xp, 1, false);
        }
    }
}
