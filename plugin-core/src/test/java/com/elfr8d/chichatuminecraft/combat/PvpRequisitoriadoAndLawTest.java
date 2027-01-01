package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for:
 * - Power Score (0–100) & anti-strip gear rule (max(armor, weapon))
 * - Abuse classification, accumulated deferred bounty & negative debt persistence
 * - Anti-laundering (same clan / same IP)
 * - Scaled detection chance, server bonus bounty & weighted 1–3 officer slot roll
 * - Stolen refund split (100% victim / 50-50 law / damage proportional)
 * - Choro Mano Larga passive & Rondero/Policía Raid Looting extra
 */
class PvpRequisitoriadoAndLawTest {

    @Test
    void powerScoreUsesMaxOfArmorOrWeaponAndClassifiesGaps() {
        assertEquals(0, PvpPowerScoreMath.computeTotalPowerScore(0, 0, 0, 0, 0));
        assertEquals(100, PvpPowerScoreMath.computeTotalPowerScore(5, 40, 10, 50, 50));

        // Stripping armor while holding a T5 weapon still counts weapon score
        int strippedWithT5 = PvpPowerScoreMath.computeGearPoints(0, 50);
        int armoredNoWeapon = PvpPowerScoreMath.computeGearPoints(50, 0);
        assertEquals(50, strippedWithT5);
        assertEquals(armoredNoWeapon, strippedWithT5);

        // Fair vs Moderate vs Severe vs Veteran Floor
        assertEquals(PvpPowerScoreMath.AbuseLevel.FAIR,
            PvpPowerScoreMath.classifyGap(50, 30, 25, 60, 45));
        assertEquals(PvpPowerScoreMath.AbuseLevel.FAIR,
            PvpPowerScoreMath.classifyGap(100, 60, 25, 60, 45));
        assertEquals(PvpPowerScoreMath.AbuseLevel.MODERATE_ABUSE,
            PvpPowerScoreMath.classifyGap(65, 30, 25, 60, 45));
        assertEquals(PvpPowerScoreMath.AbuseLevel.SEVERE_ABUSE,
            PvpPowerScoreMath.classifyGap(85, 20, 25, 60, 45));

        // Assassin forced duel blocks only extreme gap against non-veteran
        assertFalse(PvpPowerScoreMath.canAssassinForceDuel(85, 20, 45));
        assertTrue(PvpPowerScoreMath.canAssassinForceDuel(70, 35, 45));
        assertTrue(PvpPowerScoreMath.canAssassinForceDuel(100, 60, 45));
    }

    @Test
    void bountyAccumulationScaledDetectionServerBonusAndOfficerSlots() {
        assertEquals(1200.0, PvpPowerScoreMath.computeAbuseBountyIncrement(1, 10000.0, 25000.0), 1e-6);
        assertEquals(2400.0, PvpPowerScoreMath.computeAbuseBountyIncrement(2, 10000.0, 25000.0), 1e-6);
        assertEquals(4600.0, PvpPowerScoreMath.computeAbuseBountyIncrement(3, 10000.0, 25000.0), 1e-6);
        assertEquals(5800.0, PvpPowerScoreMath.computeAbuseBountyIncrement(4, 10000.0, 25000.0), 1e-6);
        assertEquals(5000.0, PvpPowerScoreMath.computeAbuseBountyIncrement(4, 1_000_000.0, 5000.0), 1e-6);
        assertEquals(10000.0, PvpPowerScoreMath.accumulateBounty(8000.0, 5000.0, 10000.0), 1e-6);

        // Scaled detection
        assertEquals(0.30, PvpPowerScoreMath.computeScaledDetectionChance(0.30, 0), 1e-6);
        assertTrue(PvpPowerScoreMath.computeScaledDetectionChance(0.30, 25) > 0.60);
        assertEquals(0.98, PvpPowerScoreMath.computeScaledDetectionChance(0.50, 90), 1e-6);

        // Server bonus bounty (+200..+500 when powerGap > 0)
        assertEquals(0.0, PvpPowerScoreMath.computeServerBonusBounty(0, 200.0, 500.0), 1e-6);
        assertEquals(206.0, PvpPowerScoreMath.computeServerBonusBounty(1, 200.0, 500.0), 1e-6);
        assertEquals(500.0, PvpPowerScoreMath.computeServerBonusBounty(60, 200.0, 500.0), 1e-6);

        // Weighted officer slots 1–3
        assertEquals(1, PvpPowerScoreMath.rollOfficerSlots(10, 1000.0, 0.50));
        assertEquals(2, PvpPowerScoreMath.rollOfficerSlots(10, 1000.0, 0.80));
        assertEquals(3, PvpPowerScoreMath.rollOfficerSlots(10, 1000.0, 0.96));
        assertEquals(3, PvpPowerScoreMath.rollOfficerSlots(50, 9000.0, 0.70));
    }

    @Test
    void antiLaunderingRefundSplitAndJobPassives() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertFalse(PvpPowerScoreMath.isValidBountyClaim(a, a, false, "1.1.1.1", "2.2.2.2"));
        assertFalse(PvpPowerScoreMath.isValidBountyClaim(a, b, true, "1.1.1.1", "2.2.2.2"));
        assertFalse(PvpPowerScoreMath.isValidBountyClaim(a, b, false, "/192.168.1.5:1234", "192.168.1.5"));
        assertTrue(PvpPowerScoreMath.isValidBountyClaim(a, b, false, "1.1.1.1", "2.2.2.2"));

        // Refund split: 100% victim alone / 50-50 law alone / proportional to damage
        var victimOnly = PvpPowerScoreMath.computeStolenRefundSplit(1000.0, 20.0, 0.0);
        assertEquals(1000.0, victimOnly.victimSoles(), 1e-6);
        assertEquals(0.0, victimOnly.lawSoles(), 1e-6);

        var lawOnly = PvpPowerScoreMath.computeStolenRefundSplit(1000.0, 0.0, 20.0);
        assertEquals(500.0, lawOnly.victimSoles(), 1e-6);
        assertEquals(500.0, lawOnly.lawSoles(), 1e-6);

        var assisted = PvpPowerScoreMath.computeStolenRefundSplit(1000.0, 30.0, 10.0);
        assertEquals(750.0, assisted.victimSoles(), 1e-6);
        assertEquals(250.0, assisted.lawSoles(), 1e-6);

        // Passives & dynamic law role name
        assertEquals(0.0, PvpPowerScoreMath.computeChoroManoLargaChance(2), 1e-6);
        assertEquals(0.03, PvpPowerScoreMath.computeChoroManoLargaChance(3), 1e-6);
        assertEquals(0.21, PvpPowerScoreMath.computeChoroManoLargaChance(15), 1e-6);
        assertEquals(0, PvpPowerScoreMath.computeLawRaidLootingExtra(0));
        assertEquals(1, PvpPowerScoreMath.computeLawRaidLootingExtra(1));
        assertEquals(2, PvpPowerScoreMath.computeLawRaidLootingExtra(4));
        assertEquals(3, PvpPowerScoreMath.computeLawRaidLootingExtra(10));
        assertEquals("Rondero", JobManager.getJobDisplayNameForBranch(JobManager.LAW_JOB_ID, "ANDINA"));
        assertEquals("Policía", JobManager.getJobDisplayNameForBranch(JobManager.LAW_JOB_ID, "VIRREINAL"));
    }

    @Test
    void sqlitePersistsWantedDebtAndAbuseProtectedGraves(@TempDir Path tempDir) throws Exception {
        DatabaseManager db = new DatabaseManager(tempDir.resolve("ctm_test.db").toFile(), Logger.getLogger("test"));
        db.init();
        try {
            UUID killer = UUID.randomUUID();
            UUID victim = UUID.randomUUID();

            // Wanted record round-trip
            DatabaseManager.WantedRecord rec = new DatabaseManager.WantedRecord(
                killer, "Abusivo", 3200.0, 2, 4800L, victim.toString(), 123456L
            );
            db.saveWantedRecord(rec);
            DatabaseManager.WantedRecord loaded = db.getWantedRecord(killer);
            assertNotNull(loaded);
            assertEquals(3200.0, loaded.bountySoles(), 1e-6);
            assertEquals(2, loaded.strikes());
            assertEquals(4800L, loaded.lockRemainingSec());
            assertEquals(victim.toString(), loaded.lastVictimUuid());
            assertEquals(1, db.listAllWantedRecords().size());
            db.deleteWantedRecord(killer);
            assertNull(db.getWantedRecord(killer));

            // Negative debt & garnishment round-trip
            assertEquals(0.0, db.getPlayerDebt(killer), 1e-6);
            assertEquals(3000.0, db.addPlayerDebt(killer, 3000.0), 1e-6);
            assertEquals(1200.0, db.reducePlayerDebt(killer, 1200.0), 1e-6);
            assertEquals(1800.0, db.getPlayerDebt(killer), 1e-6);
            assertEquals(1800.0, db.reducePlayerDebt(killer, 5000.0), 1e-6);
            assertEquals(0.0, db.getPlayerDebt(killer), 1e-6);

            // Grave abuse_protected flag round-trip
            DatabaseManager.GraveRecord g = new DatabaseManager.GraveRecord(
                "g1", victim, "Novato", "world", 10, 64, 10, 1000L, 0L, "e30=", true
            );
            db.saveGrave(g);
            var graves = db.getAllGraves();
            assertEquals(1, graves.size());
            assertTrue(graves.get(0).abuseProtected());
        } finally {
            db.close();
        }
    }
}
