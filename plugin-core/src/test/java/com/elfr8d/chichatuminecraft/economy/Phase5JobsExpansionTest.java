package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.boss.BossSpawnManager;
import com.elfr8d.chichatuminecraft.boss.HunterBossSummonManager;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Phase 5:
 * - Extended job levels & titles (Hunter 11–16, Woodcutter 11, Miner 11)
 * - Hunter personal boss summoning catalog (incl. El Muki at Lv.14) & arena radius math
 * - Deterministic daily Woodcutter commissions & Lv.11 +25% payout
 * - Deterministic daily Miner barter & orders (incl. Lv.11 Iridium barter)
 * - SQLite idempotent once-per-day claim/summon guards
 */
class Phase5JobsExpansionTest {

    @Test
    void extendedJobLevelsTitlesAndRequiredActionsScaleCleanly() {
        assertEquals(16, JobManager.maxLevelForJob(JobManager.HUNTER_JOB_ID));
        assertEquals(11, JobManager.maxLevelForJob(JobManager.WOODCUTTER_JOB_ID));
        assertEquals(11, JobManager.maxLevelForJob(JobManager.MINER_JOB_ID));
        assertEquals(11, JobManager.maxLevelForJob(JobManager.FISHER_JOB_ID));
        assertEquals(10, JobManager.maxLevelForJob("farmer"));
        assertEquals(10, JobManager.maxLevelForJob(JobManager.BLACKSMITH_JOB_ID));

        assertEquals("Maestro Prospectador", JobManager.specialLevelTitle(JobManager.MINER_JOB_ID, 11));
        assertEquals("Maestro Carpintero", JobManager.specialLevelTitle(JobManager.WOODCUTTER_JOB_ID, 11));
        assertEquals("Pescador Infernal", JobManager.specialLevelTitle(JobManager.FISHER_JOB_ID, 11));
        assertEquals("Rastreador del Monte", JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 11));
        assertEquals("Cazador de Espectros", JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 12));
        assertEquals("Purificador del Azufre", JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 13));
        assertEquals("Señor de la Mina", JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 14));
        assertEquals("Vigia del Vacío", JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 15));
        assertEquals("Matador de Amaru", JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 16));
        assertNull(JobManager.specialLevelTitle(JobManager.HUNTER_JOB_ID, 10));

        JobManager.JobDef hunter = JobManager.JOBS.stream()
            .filter(j -> JobManager.HUNTER_JOB_ID.equals(j.id())).findFirst().orElseThrow();
        int prev = 0;
        for (int lvl = 2; lvl <= JobManager.HUNTER_MAX_LEVEL; lvl++) {
            int req = JobManager.computeRequiredActions(hunter, lvl);
            assertTrue(req > prev, "Hunter required actions must strictly increase at Lv." + lvl);
            prev = req;
        }
    }

    @Test
    void hunterBossSummonTiersResolveAndEnforceArenaBounds() {
        var tiers = HunterBossSummonManager.tiers();
        assertEquals(6, tiers.size());
        assertEquals("el_muki", HunterBossSummonManager.tierForLevel(14).bossId());
        assertEquals("amaru", HunterBossSummonManager.tierForLevel(16).bossId());

        for (var t : tiers) {
            assertTrue(BossSpawnManager.findSpec(t.bossId()).isPresent(), "Missing BossSpec for " + t.bossId());
        }
        assertTrue(HunterBossSummonManager.unlockedTiers(10).isEmpty());
        assertEquals(4, HunterBossSummonManager.unlockedTiers(14).size());
        assertTrue(HunterBossSummonManager.unlockedTiers(14).stream().anyMatch(t -> "el_muki".equals(t.bossId())));
        assertEquals(6, HunterBossSummonManager.unlockedTiers(16).size());

        assertTrue(HunterBossSummonManager.isWithinArena(20.0, 0.0, 20.0, HunterBossSummonManager.ARENA_RADIUS));
        assertFalse(HunterBossSummonManager.isWithinArena(25.0, 0.0, 25.0, HunterBossSummonManager.ARENA_RADIUS));
    }

    @Test
    void woodcutterAndMinerDailyGeneratorsAreDeterministicAndBalanced() {
        var wcA1 = WoodcutterCommissionGenerator.generateForDay("2026-12-30");
        var wcA2 = WoodcutterCommissionGenerator.generateForDay("2026-12-30");
        var wcB = WoodcutterCommissionGenerator.generateForDay("2026-12-31");
        assertEquals(5, wcA1.size());
        assertEquals(wcA1, wcA2);
        assertNotEquals(wcA1.get(0).id(), wcB.get(0).id());
        assertEquals(1, wcA1.stream().filter(WoodcutterCommissionGenerator.WoodcutterCommission::vip).count());
        assertEquals(2000.0, WoodcutterCommissionGenerator.computePayoutSoles(2000.0, 10), 1e-6);
        assertEquals(2500.0, WoodcutterCommissionGenerator.computePayoutSoles(2000.0, 11), 1e-6);

        var mtA1 = MinerTradeGenerator.generateForDay("2026-12-30");
        var mtA2 = MinerTradeGenerator.generateForDay("2026-12-30");
        var mtB = MinerTradeGenerator.generateForDay("2026-12-31");
        assertEquals(5, mtA1.size());
        assertEquals(mtA1, mtA2);
        assertNotEquals(mtA1.get(0).id(), mtB.get(0).id());
        assertTrue(mtA1.stream().anyMatch(t -> t.vip() && t.outputItem() != null && "ctm:iridium_ingot".equals(t.outputItem().itemId())));
        for (var t : mtA1) {
            assertFalse(t.inputs().isEmpty(), t.id());
            assertTrue(t.outputItem() != null || t.solesReward() > 0.0, t.id());
        }
    }

    @Test
    void sqliteDailyGuardsWorkAtomicallyForHunterWoodcutterAndMiner(@TempDir Path tmp) throws Exception {
        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("Phase5Test"));
        db.init();
        try {
            UUID u = UUID.randomUUID();

            // Hunter summon: 1/day + rollback delete + next day reset
            assertFalse(db.hasHunterSummonedToday("2026-12-30", u));
            assertTrue(db.tryRecordHunterSummon("2026-12-30", u, "el_muki"));
            assertTrue(db.hasHunterSummonedToday("2026-12-30", u));
            assertFalse(db.tryRecordHunterSummon("2026-12-30", u, "amaru"));
            assertFalse(db.hasHunterSummonedToday("2026-12-31", u));
            db.deleteHunterSummon("2026-12-30", u);
            assertFalse(db.hasHunterSummonedToday("2026-12-30", u));

            // Woodcutter commission claims
            assertTrue(db.tryRecordWoodcutterCommission("2026-12-30", u, "wc_stairs_2026-12-30", 1500.0, 30.0));
            assertFalse(db.tryRecordWoodcutterCommission("2026-12-30", u, "wc_stairs_2026-12-30", 1500.0, 30.0));
            assertTrue(db.getClaimedWoodcutterCommissions("2026-12-30", u).contains("wc_stairs_2026-12-30"));
            assertTrue(db.getClaimedWoodcutterCommissions("2026-12-31", u).isEmpty());

            // Miner daily trade claims
            assertTrue(db.tryRecordMinerTrade("2026-12-30", u, "mt_vip_2026-12-30"));
            assertFalse(db.tryRecordMinerTrade("2026-12-30", u, "mt_vip_2026-12-30"));
            assertTrue(db.getClaimedMinerTrades("2026-12-30", u).contains("mt_vip_2026-12-30"));
            assertTrue(db.getClaimedMinerTrades("2026-12-31", u).isEmpty());
        } finally {
            db.close();
        }
    }
}
