package com.elfr8d.chichatuminecraft.economy;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EconomyMathTest {

    @Test
    void jobsLevelUpCostAndScalablePersonalCap() {
        // Lv 2 = 800, Lv 3 = 1200, ..., Lv 10 = 4000 => total 21,600 S/
        assertEquals(800.0, JobManager.computeLevelUpCost(2), 0.001);
        assertEquals(4000.0, JobManager.computeLevelUpCost(10), 0.001);
        assertEquals(21600.0, JobManager.computeTotalMaxUpgradeCost(), 0.001);

        // Per-job exclusive daily cap: 6000 base + 200 per level of THAT job (Lv1=6200, Lv5=7000, Lv10=8000)
        assertEquals(0.0, JobManager.computeJobDailyCap(0), 0.001);
        assertEquals(6200.0, JobManager.computeJobDailyCap(1), 0.001);
        assertEquals(7000.0, JobManager.computeJobDailyCap(5), 0.001);
        assertEquals(8000.0, JobManager.computeJobDailyCap(10), 0.001);
        assertEquals(8000.0, JobManager.computeJobDailyCap(15), 0.001);

        // Total combined cap sums each unlocked non-clandestine job independently
        var jobs = java.util.Map.of(
            "miner", new com.elfr8d.chichatuminecraft.db.DatabaseManager.JobData("miner", 10, 0.0, 0, 1500.0, "2026-12-26"),
            "woodcutter", new com.elfr8d.chichatuminecraft.db.DatabaseManager.JobData("woodcutter", 1, 0.0, 0, 500.0, "2026-12-26"),
            "choro", new com.elfr8d.chichatuminecraft.db.DatabaseManager.JobData("choro", 5, 0.0, 0, 0.0, "2026-12-26")
        );
        assertEquals(14200.0, JobManager.computeTotalDailyCap(jobs, 6000.0, 200.0, 8000.0), 0.001);
        assertEquals(2000.0, JobManager.computeTotalDailyEarned(jobs, "2026-12-26"), 0.001);
        assertEquals(0.0, JobManager.computeTotalDailyEarned(jobs, "2026-12-27"), 0.001);

        // Spawner anti-exploit pays strictly 15%, +10% per job level -> Lv10 = 1.90x
        assertEquals(1.5, JobManager.computePayout(10.0, 1, 0.10, true), 0.001);
        assertEquals(19.0, JobManager.computePayout(10.0, 10, 0.10, false), 0.001);
    }

    @Test
    void shopDynamicSoftPricingFloorAt40Percent() {
        // 0 sold -> 100%
        assertEquals(1.0, ShopManager.computeDynamicMultiplier(0), 0.001);
        // 640 items (10 stacks) -> 95%
        assertEquals(0.95, ShopManager.computeDynamicMultiplier(640), 0.001);
        // 6400 items (100 stacks) -> 50%
        assertEquals(0.50, ShopManager.computeDynamicMultiplier(6400), 0.001);
        // 7680+ items (120+ stacks) -> clamped at 40% floor
        assertEquals(0.40, ShopManager.computeDynamicMultiplier(7680), 0.001);
        assertEquals(0.40, ShopManager.computeDynamicMultiplier(50000), 0.001);
        assertEquals(4.0, ShopManager.computeSellPrice(10.0, 10000), 0.001);
    }

    @Test
    void claimLimitsScaleByRank() {
        assertEquals(1, ClaimManager.maxClaimsForRank(0));
        assertEquals(2, ClaimManager.maxClaimsForRank(1));
        assertEquals(3, ClaimManager.maxClaimsForRank(2));
        assertEquals(4, ClaimManager.maxClaimsForRank(3));
        assertEquals(5, ClaimManager.maxClaimsForRank(4));
        assertEquals(6, ClaimManager.maxClaimsForRank(5));
    }
}
