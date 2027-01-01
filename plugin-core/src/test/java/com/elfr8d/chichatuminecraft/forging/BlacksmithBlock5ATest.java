package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.JobPerksManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Block 5A:
 * - Blacksmith job replaces Explorer (unlock requires Lv. 3 in >= 2 basic jobs)
 * - Idempotent SQLite migration from legacy 'explorer' to clean Lv. 0 start
 * - Blacksmith rarity probability scaling by level + optional catalyst
 * - Integral ForgeRecipeCatalog validation (Early/Mid/Late, S/ costs, vanilla base mapping, vanilla-craft guard)
 * - Vanilla equipment craft filter, anti-exploit throttle, and Block 5B forge XP helper
 */
class BlacksmithBlock5ATest {

    @Test
    void blacksmithReplacesExplorerAndRequiresTwoBasicJobsAtLevelThree() {
        assertTrue(JobManager.JOBS.stream().anyMatch(j -> JobManager.BLACKSMITH_JOB_ID.equals(j.id())));
        assertTrue(JobManager.JOBS.stream().noneMatch(j -> JobManager.LEGACY_EXPLORER_JOB_ID.equals(j.id())));
        assertEquals(8, JobManager.baseJobs().size());

        // No jobs -> locked
        assertFalse(JobManager.canUnlockBlacksmith(Map.of()));

        // Only 1 basic job at Lv. 3 and another at Lv. 2 -> locked
        assertFalse(JobManager.canUnlockBlacksmith(Map.of(
            "miner", new DatabaseManager.JobData("miner", 3, 120.0, 100),
            "woodcutter", new DatabaseManager.JobData("woodcutter", 2, 60.0, 80)
        )));

        // Clandestine jobs and legacy explorer must NOT satisfy basic job requirement
        assertFalse(JobManager.canUnlockBlacksmith(Map.of(
            "miner", new DatabaseManager.JobData("miner", 5, 500.0, 300),
            "choro", new DatabaseManager.JobData("choro", 5, 400.0, 20),
            "asesino", new DatabaseManager.JobData("asesino", 4, 300.0, 10),
            "explorer", new DatabaseManager.JobData("explorer", 10, 9999.0, 99)
        )));

        // Exactly 2 basic jobs at Lv. 3 -> unlocked
        assertTrue(JobManager.canUnlockBlacksmith(Map.of(
            "miner", new DatabaseManager.JobData("miner", 3, 120.0, 100),
            "woodcutter", new DatabaseManager.JobData("woodcutter", 3, 120.0, 160)
        )));

        // Any other 2 basic jobs at Lv. 3+ -> unlocked
        assertTrue(JobManager.canUnlockBlacksmith(Map.of(
            "hunter", new DatabaseManager.JobData("hunter", 4, 300.0, 90),
            "fisher", new DatabaseManager.JobData("fisher", 3, 200.0, 60)
        )));
    }

    @Test
    void legacyExplorerMigrationClearsExplorerWithoutTransferringXpAndIsIdempotent(@TempDir Path tmp) throws Exception {
        Path dbPath = tmp.resolve("ctm.db");
        UUID playerUuid = UUID.randomUUID();
        Logger logger = Logger.getLogger("BlacksmithBlock5ATest");

        // 1. Seed a legacy ctm.db containing Explorer Lv. 8 + Miner Lv. 4 + Woodcutter Lv. 3
        DatabaseManager firstOpen = new DatabaseManager(dbPath.toFile(), logger);
        firstOpen.init();
        firstOpen.savePlayerJob(playerUuid, "miner", 4, 1250.0, 210);
        firstOpen.savePlayerJob(playerUuid, "woodcutter", 3, 640.0, 160);
        firstOpen.close();

        try (Connection raw = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
             PreparedStatement ps = raw.prepareStatement(
                 "INSERT INTO player_jobs(uuid, job_id, level, xp, actions_done) VALUES(?, 'explorer', 8, 5400.0, 42)")) {
            ps.setString(1, playerUuid.toString());
            ps.executeUpdate();
        }

        // 2. Reopen DatabaseManager: automatic idempotent migration runs during init()
        DatabaseManager migrated = new DatabaseManager(dbPath.toFile(), logger);
        migrated.init();
        Map<String, DatabaseManager.JobData> jobs = migrated.getPlayerJobs(playerUuid);

        assertFalse(jobs.containsKey("explorer"), "Legacy explorer row must be removed");
        assertNull(jobs.get(JobManager.BLACKSMITH_JOB_ID), "Former explorer must start Blacksmith from Lv. 0 (no XP transfer)");
        assertEquals(4, jobs.get("miner").level());
        assertEquals(1250.0, jobs.get("miner").xp(), 0.001);
        assertEquals(3, jobs.get("woodcutter").level());

        // Refund of 1,000 S/ must be queued once in offline_payouts for the migrated Explorer
        List<DatabaseManager.OfflinePayoutRecord> refunds = migrated.claimOfflinePayouts(playerUuid);
        assertEquals(1, refunds.size(), "Migrated Explorer must receive exactly one 1,000 S/ refund");
        assertEquals(DatabaseManager.LEGACY_EXPLORER_REFUND_SOLES, refunds.get(0).amount(), 0.001);

        // 3. Running migration again must be a no-op and preserve newly unlocked Blacksmith progress without duplicate refunds
        migrated.savePlayerJob(playerUuid, JobManager.BLACKSMITH_JOB_ID, 1, 45.0, 2);
        assertEquals(0, migrated.migrateLegacyExplorerJobs());
        assertTrue(migrated.claimOfflinePayouts(playerUuid).isEmpty(), "Re-running migration must not queue duplicate refunds");
        migrated.close();

        DatabaseManager reopened = new DatabaseManager(dbPath.toFile(), logger);
        reopened.init();
        DatabaseManager.JobData bs = reopened.getPlayerJobs(playerUuid).get(JobManager.BLACKSMITH_JOB_ID);
        assertNotNull(bs);
        assertEquals(1, bs.level());
        assertEquals(45.0, bs.xp(), 0.001);
        assertEquals(2, bs.actionsDone());
        reopened.close();
    }

    @Test
    void blacksmithRarityOddsScaleWithLevelAndCatalystAndSumToOne() {
        // Level 0 baseline -> 100% COMUN
        Map<ForgeRarity, Double> lv0 = JobPerksManager.computeBlacksmithRarityOdds(0, 0.15);
        assertEquals(1.0, lv0.get(ForgeRarity.COMUN), 1e-9);
        assertEquals(0.0, lv0.get(ForgeRarity.UNICO), 1e-9);

        // Verify all levels 1..10 with and without catalyst
        double[] catalysts = {0.0, 0.10, 0.15, 0.30};
        for (int lvl = 1; lvl <= JobManager.MAX_JOB_LEVEL; lvl++) {
            for (double cat : catalysts) {
                Map<ForgeRarity, Double> odds = JobPerksManager.computeBlacksmithRarityOdds(lvl, cat);
                double sum = 0.0;
                for (ForgeRarity r : ForgeRarity.values()) {
                    double p = odds.get(r);
                    assertTrue(p >= 0.0 && p <= 1.0, "Probability out of bounds for lvl=" + lvl + " cat=" + cat);
                    sum += p;
                }
                assertEquals(1.0, sum, 1e-9, "Odds must sum strictly to 1.0 for lvl=" + lvl + " cat=" + cat);
                assertTrue(odds.get(ForgeRarity.COMUN) >= JobPerksManager.MIN_COMMON_FLOOR - 1e-9);
            }
        }

        // Strict monotonic improvement with level
        Map<ForgeRarity, Double> lv1 = JobPerksManager.computeBlacksmithRarityOdds(1);
        Map<ForgeRarity, Double> lv5 = JobPerksManager.computeBlacksmithRarityOdds(5);
        Map<ForgeRarity, Double> lv10 = JobPerksManager.computeBlacksmithRarityOdds(10);

        assertTrue(lv1.get(ForgeRarity.COMUN) > lv5.get(ForgeRarity.COMUN));
        assertTrue(lv5.get(ForgeRarity.COMUN) > lv10.get(ForgeRarity.COMUN));
        assertTrue(lv1.get(ForgeRarity.RARO) < lv5.get(ForgeRarity.RARO));
        assertTrue(lv5.get(ForgeRarity.RARO) < lv10.get(ForgeRarity.RARO));
        assertTrue(lv1.get(ForgeRarity.EPICO) < lv5.get(ForgeRarity.EPICO));
        assertTrue(lv5.get(ForgeRarity.EPICO) < lv10.get(ForgeRarity.EPICO));
        assertTrue(lv1.get(ForgeRarity.UNICO) < lv5.get(ForgeRarity.UNICO));
        assertTrue(lv5.get(ForgeRarity.UNICO) < lv10.get(ForgeRarity.UNICO));

        // Optional catalyst shifts odds upward
        Map<ForgeRarity, Double> lv10Cat = JobPerksManager.computeBlacksmithRarityOdds(10, 0.15);
        assertTrue(lv10Cat.get(ForgeRarity.COMUN) < lv10.get(ForgeRarity.COMUN));
        assertTrue(lv10Cat.get(ForgeRarity.RARO) > lv10.get(ForgeRarity.RARO));
        assertTrue(lv10Cat.get(ForgeRarity.EPICO) > lv10.get(ForgeRarity.EPICO));
        assertTrue(lv10Cat.get(ForgeRarity.UNICO) > lv10.get(ForgeRarity.UNICO));

        // Deterministic roll boundaries
        assertEquals(ForgeRarity.COMUN, JobPerksManager.rollBlacksmithRarity(1, 0.0, 0.0));
        assertEquals(ForgeRarity.UNICO, JobPerksManager.rollBlacksmithRarity(10, 0.15, 0.999));
    }

    @Test
    void forgeRecipeCatalogValidatesAllTiersCostsAndVanillaBases() {
        List<ForgeRecipe> all = ForgeRecipeCatalog.allRecipes();
        assertEquals(47, all.size());
        assertTrue(ForgeRecipeCatalog.findById("forge_netherite_fishing_rod").isPresent());
        assertEquals(8, ForgeRecipeCatalog.findById("forge_netherite_fishing_rod").orElseThrow().minBlacksmithLevel());
        assertTrue(ForgeRecipeCatalog.findById("forge_iridium_dark_helmet").isPresent());
        assertTrue(ForgeRecipeCatalog.findById("forge_iridium_dark_chestplate").isPresent());
        assertTrue(ForgeRecipeCatalog.findById("forge_iridium_dark_leggings").isPresent());
        assertTrue(ForgeRecipeCatalog.findById("forge_iridium_dark_boots").isPresent());

        // All tiers and categories populated
        List<ForgeRecipe> early = ForgeRecipeCatalog.byTier(ForgeTier.EARLY);
        List<ForgeRecipe> mid = ForgeRecipeCatalog.byTier(ForgeTier.MID);
        List<ForgeRecipe> late = ForgeRecipeCatalog.byTier(ForgeTier.LATE);

        assertFalse(early.isEmpty(), "EARLY tier must have recipes (Iron -> Titanium)");
        assertFalse(mid.isEmpty(), "MID tier must have recipes (Diamond -> Cobalt/Tungsten)");
        assertFalse(late.isEmpty(), "LATE tier must have recipes (Netherite -> Osmium/Iridium)");

        assertFalse(ForgeRecipeCatalog.byCategory(ForgeCategory.ARMOR).isEmpty());
        assertFalse(ForgeRecipeCatalog.byCategory(ForgeCategory.WEAPON).isEmpty());
        assertFalse(ForgeRecipeCatalog.byCategory(ForgeCategory.TOOL).isEmpty());
        assertFalse(ForgeRecipeCatalog.byTierAndCategory(ForgeTier.LATE, ForgeCategory.TOOL).isEmpty());

        for (ForgeRecipe r : all) {
            assertTrue(r.costSoles() > 0.0, "Cost in S/ must be positive: " + r.id());
            assertTrue(r.minBlacksmithLevel() >= 1 && r.minBlacksmithLevel() <= JobManager.MAX_JOB_LEVEL,
                "minBlacksmithLevel out of bounds: " + r.id());
            assertTrue(r.tier().matchesBaseMaterial(r.baseVanillaMaterialName()),
                "Vanilla base " + r.baseVanillaMaterialName() + " must match tier " + r.tier() + " for " + r.id());
            if (r.isStyleConversion()) {
                assertTrue(r.ingredients().isEmpty(), "Style conversion must require zero extra ingredients: " + r.id());
                assertEquals(2000.0, r.costSoles(), 1e-6, "Style conversion must cost 2,000 S/: " + r.id());
                assertEquals(0.0, r.forgeXpReward(), 1e-6, "Style conversion must grant 0 XP: " + r.id());
                assertFalse(r.hasCatalyst(), "Style conversion must not accept a catalyst: " + r.id());
                ForgeRecipe basis = ForgeService.resolveReforgeBasis(r);
                assertNotEquals(r.id(), basis.id(), "Reforge basis must resolve to base progression recipe: " + r.id());
                assertEquals(r.baseCustomId(), basis.resultCustomId());
                assertTrue(ForgeService.validateForgeEligibility(1, r, true, Map.of(), false, 2000.0).isEmpty());
                assertTrue(ForgeService.validateForgeEligibility(1, r, true, Map.of(), false, 1999.0).isPresent());
            } else {
                assertTrue(r.forgeXpReward() > 0.0, "Forge XP reward must be positive: " + r.id());
                assertFalse(r.ingredients().isEmpty(), "Ingredients required: " + r.id());
                assertTrue(r.ingredients().keySet().stream().anyMatch(k -> k.startsWith("ctm:")),
                    "Each custom forge recipe must require at least one ctm: ingredient: " + r.id());
            }
            assertEquals(r, ForgeRecipeCatalog.findById(r.id()).orElseThrow());
            assertEquals(r, ForgeRecipeCatalog.findByResultCustomId(r.resultCustomId()).orElseThrow());
            assertTrue(ForgeCraftGuardListener.shouldBlockVanillaCraft(r.resultCustomId()),
                "Vanilla crafting must be blocked for forge-exclusive item: " + r.resultCustomId());
        }

        // Non-forge items must never be blocked
        assertFalse(ForgeCraftGuardListener.shouldBlockVanillaCraft(null));
        assertFalse(ForgeCraftGuardListener.shouldBlockVanillaCraft("ctm:mate_de_coca"));
        assertFalse(ForgeCraftGuardListener.shouldBlockVanillaCraft("minecraft:iron_sword"));

        // Progressive Soles cost ladder on progression recipes (excluding 2,000 S/ style conversions)
        double maxEarlyCost = early.stream().filter(r -> !r.isStyleConversion()).mapToDouble(ForgeRecipe::costSoles).max().orElseThrow();
        double minMidCost = mid.stream().filter(r -> !r.isStyleConversion()).mapToDouble(ForgeRecipe::costSoles).min().orElseThrow();
        double maxMidCost = mid.stream().filter(r -> !r.isStyleConversion()).mapToDouble(ForgeRecipe::costSoles).max().orElseThrow();
        double minLateCost = late.stream().filter(r -> !r.isStyleConversion()).mapToDouble(ForgeRecipe::costSoles).min().orElseThrow();
        assertTrue(maxEarlyCost < minMidCost, "MID recipes must cost more S/ than EARLY recipes");
        assertTrue(maxMidCost < minLateCost, "LATE recipes must cost more S/ than MID recipes");

        // Level progression filter
        assertTrue(ForgeRecipeCatalog.availableForLevel(0).isEmpty());
        assertTrue(ForgeRecipeCatalog.availableForLevel(1).size() < ForgeRecipeCatalog.availableForLevel(5).size());
        assertEquals(all.size(), ForgeRecipeCatalog.availableForLevel(10).size());
    }

    @Test
    void blacksmithCraftFilterThrottleAndForgeXpMathWorkProperly() {
        // Equipment material filter
        assertTrue(JobManager.isBlacksmithCraftableEquipment("IRON_SWORD"));
        assertTrue(JobManager.isBlacksmithCraftableEquipment("DIAMOND_CHESTPLATE"));
        assertTrue(JobManager.isBlacksmithCraftableEquipment("NETHERITE_PICKAXE"));
        assertTrue(JobManager.isBlacksmithCraftableEquipment("SHIELD"));
        assertFalse(JobManager.isBlacksmithCraftableEquipment("OAK_PLANKS"));
        assertFalse(JobManager.isBlacksmithCraftableEquipment("STICK"));
        assertFalse(JobManager.isBlacksmithCraftableEquipment(null));

        // Material tier weight prevents wooden/leather spam parity with iron/diamond/netherite
        assertTrue(JobManager.computeVanillaCraftWeight("WOODEN_HOE") < JobManager.computeVanillaCraftWeight("IRON_SWORD"));
        assertTrue(JobManager.computeVanillaCraftWeight("IRON_SWORD") < JobManager.computeVanillaCraftWeight("DIAMOND_SWORD"));
        assertTrue(JobManager.computeVanillaCraftWeight("DIAMOND_SWORD") < JobManager.computeVanillaCraftWeight("NETHERITE_SWORD"));

        // Cooldown and rolling 60s window anti-exploit
        long now = 100_000L;
        assertTrue(JobManager.canGrantBlacksmithCraftXp(List.of(), now, 4_000L, 12));
        assertFalse(JobManager.canGrantBlacksmithCraftXp(List.of(now - 2_000L), now, 4_000L, 12));
        assertTrue(JobManager.canGrantBlacksmithCraftXp(List.of(now - 5_000L), now, 4_000L, 12));
        assertFalse(JobManager.canGrantBlacksmithCraftXp(
            List.of(now - 50_000L, now - 40_000L, now - 10_000L), now, 4_000L, 3));

        // Block 5B forge XP helper scales with level and Soles invested (capped)
        assertEquals(0.0, JobManager.computeBlacksmithForgeXpGain(0, 50.0, 2000.0, 0.02), 1e-9);
        double lv1NoSoles = JobManager.computeBlacksmithForgeXpGain(1, 100.0, 0.0, 0.02);
        double lv1WithSoles = JobManager.computeBlacksmithForgeXpGain(1, 100.0, 2000.0, 0.02);
        double lv10WithSoles = JobManager.computeBlacksmithForgeXpGain(10, 100.0, 2000.0, 0.02);
        assertEquals(100.0, lv1NoSoles, 0.01);
        assertTrue(lv1WithSoles > lv1NoSoles);
        assertTrue(lv10WithSoles > lv1WithSoles);

        // First basic job is free only when player has zero active jobs (ignoring legacy explorer)
        assertTrue(JobManager.isFirstBaseJobFree(Map.of(), "miner"));
        assertTrue(JobManager.isFirstBaseJobFree(
            Map.of("explorer", new DatabaseManager.JobData("explorer", 2, 0.0, 0)), "woodcutter"));
        assertFalse(JobManager.isFirstBaseJobFree(Map.of(), JobManager.BLACKSMITH_JOB_ID));
        assertFalse(JobManager.isFirstBaseJobFree(Map.of(), "choro"));
        assertFalse(JobManager.isFirstBaseJobFree(Map.of(), "asesino"));
        assertFalse(JobManager.isFirstBaseJobFree(
            Map.of("miner", new DatabaseManager.JobData("miner", 1, 0.0, 0)), "woodcutter"));
    }

    @Test
    void blacksmithLevelsUpWithSolesOnlyAtThirtyPercentSurcharge() {
        assertTrue(JobManager.isSolesOnlyUpgradeJob(JobManager.BLACKSMITH_JOB_ID));
        for (String other : List.of("miner", "woodcutter", "hunter", "farmer", "fisher", "choro", "asesino")) {
            assertFalse(JobManager.isSolesOnlyUpgradeJob(other), other + " must still require activity");
        }

        JobManager.JobDef blacksmithDef = JobManager.JOBS.stream()
            .filter(j -> JobManager.BLACKSMITH_JOB_ID.equals(j.id()))
            .findFirst().orElseThrow();
        JobManager.JobDef minerDef = JobManager.JOBS.stream()
            .filter(j -> "miner".equals(j.id()))
            .findFirst().orElseThrow();

        for (int lvl = 2; lvl <= JobManager.MAX_JOB_LEVEL; lvl++) {
            assertEquals(0, JobManager.computeRequiredActions(blacksmithDef, lvl),
                "Blacksmith Lv." + lvl + " must not require craft/forge actions");
        }
        assertTrue(JobManager.computeRequiredActions(minerDef, 2) > 0);

        // +30% surcharge on Blacksmith level-ups vs base 250 S/ multiplier, other jobs unchanged
        assertEquals(650.0, JobManager.computeLevelUpCost(JobManager.BLACKSMITH_JOB_ID, 2, 250.0, 600.0), 1e-6);
        assertEquals(3250.0, JobManager.computeLevelUpCost(JobManager.BLACKSMITH_JOB_ID, 10, 250.0, 600.0), 1e-6);
        assertEquals(500.0, JobManager.computeLevelUpCost("miner", 2, 250.0, 600.0), 1e-6);
        assertEquals(1200.0, JobManager.computeLevelUpCost("choro", 2, 250.0, 600.0), 1e-6);
    }
}
