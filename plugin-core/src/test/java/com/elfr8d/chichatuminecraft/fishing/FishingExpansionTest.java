package com.elfr8d.chichatuminecraft.fishing;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.forging.ForgeRecipe;
import com.elfr8d.chichatuminecraft.forging.ForgeRecipeCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class FishingExpansionTest {

    @Test
    void catalogHas36UniqueSpeciesWith12PerDimensionAndRaritySplit() {
        List<FishSpecies> all = FishCatalog.all();
        assertEquals(36, all.size());

        Set<String> ids = new HashSet<>();
        for (FishSpecies sp : all) {
            assertTrue(ids.add(sp.id()), "Duplicate species id: " + sp.id());
            assertTrue(sp.id().startsWith("ctm:fish_"));
            assertTrue(sp.avgWeightKg() > 0.0);
            assertTrue(sp.basePriceSoles() > 0.0);
            assertTrue(FishCatalog.isCustomFishId(sp.id()));
        }

        for (FishDimension dim : FishDimension.values()) {
            assertEquals(12, FishCatalog.byDimension(dim).size(), "Expected 12 species in " + dim);
            assertEquals(4, FishCatalog.byDimensionAndRarity(dim, FishRarity.COMUN).size());
            assertEquals(4, FishCatalog.byDimensionAndRarity(dim, FishRarity.RARO).size());
            assertEquals(2, FishCatalog.byDimensionAndRarity(dim, FishRarity.EPICO).size());
            assertEquals(2, FishCatalog.byDimensionAndRarity(dim, FishRarity.LEGENDARIO).size());
        }
    }

    @Test
    void weightRollAndPriceScalingMatchSpec() {
        double avg = 1.0;
        assertEquals(600.0, FishingMath.computeWeightSellPrice(400.0, 1.0, 1.5), 1e-6);
        assertEquals(200.0, FishingMath.computeWeightSellPrice(400.0, 1.0, 0.5), 1e-6);
        assertEquals(FishingMath.SizeTier.PEQUENO, FishingMath.classifyWeightTier(0.65, 1.0));
        assertEquals(FishingMath.SizeTier.NORMAL, FishingMath.classifyWeightTier(1.0, 1.0));
        assertEquals(FishingMath.SizeTier.GRANDE, FishingMath.classifyWeightTier(1.5, 1.0));
        assertEquals(FishingMath.SizeTier.TROFEO, FishingMath.classifyWeightTier(1.9, 1.0));

        for (int i = 0; i <= 10; i++) {
            for (int j = 0; j <= 10; j++) {
                double w = FishingMath.rollWeightKg(avg, i / 10.0, j / 10.0);
                assertTrue(w >= 0.50 && w <= 2.20, "Weight out of bounds: " + w);
            }
        }
    }

    @Test
    void fishDailyCapScalesUpTo20000AtLevel11() {
        assertEquals(2000.0, FishingMath.computeFishDailyCap(0, null), 1e-6);
        assertEquals(17500.0, FishingMath.computeFishDailyCap(10, null), 1e-6);
        assertEquals(20000.0, FishingMath.computeFishDailyCap(11, null), 1e-6);
        assertEquals(20000.0, FishingMath.computeFishDailyCap(99, null), 1e-6);

        double prev = 0.0;
        for (int lvl = 0; lvl <= 11; lvl++) {
            double cap = FishingMath.computeFishDailyCap(lvl, null);
            assertTrue(cap > prev, "Daily cap must strictly increase at level " + lvl);
            prev = cap;
        }
    }

    @Test
    void infernalLevel11DiscountsAndJobMaxLevelWork() {
        assertEquals(11, JobManager.maxLevelForJob(JobManager.FISHER_JOB_ID));
        assertEquals(11, JobManager.maxLevelForJob(JobManager.MINER_JOB_ID));
        assertEquals(11, JobManager.maxLevelForJob(JobManager.WOODCUTTER_JOB_ID));
        assertEquals(16, JobManager.maxLevelForJob(JobManager.HUNTER_JOB_ID));
        assertEquals(10, JobManager.maxLevelForJob("farmer"));
        assertEquals(10, JobManager.maxLevelForJob(JobManager.BLACKSMITH_JOB_ID));

        assertEquals(40000.0, FishingMath.computeInfernalUpgradeCost(40000.0, false, false, false, 0.10, 0.15, 0.25), 1e-6);
        assertEquals(36000.0, FishingMath.computeInfernalUpgradeCost(40000.0, true, false, false, 0.10, 0.15, 0.25), 1e-6);
        assertEquals(30000.0, FishingMath.computeInfernalUpgradeCost(40000.0, true, true, false, 0.10, 0.15, 0.25), 1e-6);
        assertEquals(20000.0, FishingMath.computeInfernalUpgradeCost(40000.0, true, true, true, 0.10, 0.15, 0.25), 1e-6);

        ForgeRecipe rod = ForgeRecipeCatalog.findByResultCustomId(FishCatalog.NETHERITE_FISHING_ROD_ID).orElseThrow();
        assertEquals(8, rod.minBlacksmithLevel());
        assertEquals("FISHING_ROD", rod.baseVanillaMaterialName());
    }

    @Test
    void overchargedBooksAreExclusiveToRinconadaOutsideSafeZoneAndOpenWater() {
        assertEquals(0.0, FishingMath.computeOverchargedBookChance(FishDimension.OVERWORLD, true, true, false, 0.006, 5.0, 0.015), 1e-9);
        assertEquals(0.0, FishingMath.computeOverchargedBookChance(FishDimension.NETHER, true, true, false, 0.006, 5.0, 0.015), 1e-9);
        assertEquals(0.0, FishingMath.computeOverchargedBookChance(FishDimension.RINCONADA, false, true, false, 0.006, 5.0, 0.015), 1e-9);
        assertEquals(0.0, FishingMath.computeOverchargedBookChance(FishDimension.RINCONADA, true, false, false, 0.006, 5.0, 0.015), 1e-9);
        assertEquals(0.0, FishingMath.computeOverchargedBookChance(FishDimension.RINCONADA, true, true, true, 0.006, 5.0, 0.015), 1e-9);

        double chance = FishingMath.computeOverchargedBookChance(FishDimension.RINCONADA, true, true, false, 0.006, 4.0, 0.015);
        assertTrue(chance > 0.006 && chance <= 0.015, "Unexpected overcharged chance: " + chance);
    }

    @Test
    void netherScrapAndAntiAfkGatingWork() {
        double scrap = FishingMath.computeNetheriteScrapChance(0.012, 4.0, 0.022);
        assertTrue(scrap > 0.012 && scrap <= 0.022);

        assertEquals(FishingMath.NetherLootOutcome.NETHERITE_SCRAP,
            FishingMath.rollNetherOutcome(0.38, 0.22, 0.015, false, 0.005));
        assertNotEquals(FishingMath.NetherLootOutcome.NETHERITE_SCRAP,
            FishingMath.rollNetherOutcome(0.38, 0.22, 0.015, true, 0.005));
        assertNotEquals(FishingMath.NetherLootOutcome.CUSTOM_FISH,
            FishingMath.rollNetherOutcome(0.38, 0.22, 0.015, true, 0.10));

        assertEquals(FishingMath.RinconadaLootOutcome.VANILLA_FALLBACK,
            FishingMath.rollRinconadaOutcome(0.36, 0.10, 0.01, true, 0.001));
    }

    @Test
    void rarityOddsNormalizeToOneAndIncreaseWithLuck() {
        Map<FishRarity, Double> base = FishingMath.computeRarityOdds(0.0);
        Map<FishRarity, Double> lucky = FishingMath.computeRarityOdds(5.0);
        assertEquals(1.0, base.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(1.0, lucky.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertTrue(lucky.get(FishRarity.LEGENDARIO) > base.get(FishRarity.LEGENDARIO));
        assertTrue(lucky.get(FishRarity.EPICO) > base.get(FishRarity.EPICO));
        assertTrue(lucky.get(FishRarity.COMUN) < base.get(FishRarity.COMUN));
    }

    @Test
    void sqliteFishStateRecordsRaritiesWeightsAndResetsOnlyDailyEarned(@TempDir Path tempDir) throws Exception {
        DatabaseManager db = new DatabaseManager(tempDir.resolve("test_fish.db").toFile(), Logger.getLogger("FishTest"));
        db.init();
        try {
            UUID u = UUID.randomUUID();
            FishSpecies rare = FishCatalog.byId("ctm:fish_trucha_andina").orElseThrow();
            FishSpecies leg = FishCatalog.byId("ctm:fish_dorado_titicaca").orElseThrow();

            db.recordFishCatch(u, rare, 2.15);
            db.recordFishCatch(u, rare, 1.40);
            db.recordFishCatch(u, leg, 11.20);

            DatabaseManager.FishPlayerState st = db.getFishPlayerState(u);
            assertTrue(st.caughtRare());
            assertFalse(st.caughtEpic());
            assertTrue(st.caughtLegendary());

            Map<String, DatabaseManager.FishSpeciesRecord> recs = db.getPlayerFishRecords(u);
            assertEquals(2, recs.get(rare.id()).catchCount());
            assertEquals(2.15, recs.get(rare.id()).maxWeightKg(), 1e-6);
            assertEquals(1, recs.get(leg.id()).catchCount());

            db.addDailyFishSellEarned(u, "2026-12-27", 3500.0);
            assertEquals(3500.0, db.getDailyFishSellEarned(u, "2026-12-27"), 1e-6);
            assertEquals(0.0, db.getDailyFishSellEarned(u, "2026-12-28"), 1e-6);

            db.resetAllDailyCaps("2026-12-28");
            DatabaseManager.FishPlayerState after = db.getFishPlayerState(u);
            assertEquals(0.0, after.earnedForDay("2026-12-28"), 1e-6);
            assertTrue(after.caughtRare(), "Rarity flags must persist across daily resets");
            assertTrue(after.caughtLegendary(), "Rarity flags must persist across daily resets");
        } finally {
            db.close();
        }
    }
}
