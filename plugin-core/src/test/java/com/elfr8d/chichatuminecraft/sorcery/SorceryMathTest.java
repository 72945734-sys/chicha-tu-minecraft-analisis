package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.combat.ManaManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SorceryMathTest {

    @Test
    void validatesTierMultipliersAndHardCaps() {
        assertEquals(1.00, SorceryMath.tierDamageMultiplier(1), 1e-6);
        assertEquals(1.45, SorceryMath.tierDamageMultiplier(2), 1e-6);
        assertEquals(2.10, SorceryMath.tierDamageMultiplier(3), 1e-6);
        assertEquals(3.00, SorceryMath.tierDamageMultiplier(4), 1e-6);
        assertEquals(4.30, SorceryMath.tierDamageMultiplier(5), 1e-6);

        assertEquals(1.00, SorceryMath.tierManaMultiplier(1), 1e-6);
        assertEquals(4.00, SorceryMath.tierManaMultiplier(5), 1e-6);

        assertEquals(7.5, SorceryMath.computeScaledRadius(10.0, 5), 1e-6);
        assertEquals(1.8, SorceryMath.computeScaledImpulse(5.0, 5), 1e-6);
        assertEquals(4.0, SorceryMath.computeScaledCcSeconds(6.0, 5, false), 1e-6);
        assertEquals(2.0, SorceryMath.computeScaledCcSeconds(6.0, 5, true), 1e-6);
    }

    @Test
    void validatesMultiHitDecayPvpCapAndReductionCap() {
        double h1 = SorceryMath.computePveDamage(20.0, 1, 0.0, 0.0, 0.0, 0, 0.0);
        double h2 = SorceryMath.computePveDamage(20.0, 1, 0.0, 0.0, 0.0, 1, 0.0);
        double h3 = SorceryMath.computePveDamage(20.0, 1, 0.0, 0.0, 0.0, 2, 0.0);
        double h4 = SorceryMath.computePveDamage(20.0, 1, 0.0, 0.0, 0.0, 3, 0.0);
        assertEquals(20.0, h1, 1e-6);
        assertEquals(15.0, h2, 1e-6);
        assertEquals(11.0, h3, 1e-6);
        assertEquals(8.0, h4, 1e-6);

        // PvE cap 240
        assertEquals(40.0, SorceryMath.computePveDamage(200.0, 5, 0.0, 0.0, 0.0, 0, 200.0), 1e-6);
        assertEquals(0.0, SorceryMath.computePveDamage(200.0, 5, 0.0, 0.0, 0.0, 0, 240.0), 1e-6);

        // PvP cap 24 (0.25x ratio)
        assertEquals(24.0, SorceryMath.computePvpDamage(200.0, 0.0), 1e-6);
        assertEquals(4.0, SorceryMath.computePvpDamage(100.0, 20.0), 1e-6);

        // Cost reduction cap 50%
        assertEquals(20.0, SorceryMath.computeStepManaCost(10.0, 5, 0.90), 1e-6);
        assertTrue(SorceryMath.triggersOverload(80.0));
        assertFalse(SorceryMath.triggersOverload(79.9));
        assertTrue(SorceryMath.requiresTelegraph(60.0));
        assertEquals(24, SorceryMath.telegraphTicks(5));
        assertEquals(16, SorceryMath.telegraphTicks(4));
    }

    @Test
    void validatesExtendedManaAndSorcererProgression() {
        assertEquals(150.0, ManaManager.computeMaxMana(40.0, 10), 1e-6);
        assertEquals(620.0, ManaManager.computeMaxMana(40.0, 10, 150.0, 120.0, 80.0, 0.0, 120.0), 1e-6);
        assertEquals(22.0, ManaManager.computeRegenPerSec(2.0, 0.0, 6.0, 5.0, 3.0, 2.0, 0.0, 0.0), 1e-6);

        assertEquals(6, JobManager.sorcererMaxSlots(1));
        assertEquals(12, JobManager.sorcererMaxSlots(4));
        assertEquals(24, JobManager.sorcererMaxSlots(10));
        assertEquals(0, JobManager.sorcererMaxRegisterCount(2));
        assertEquals(1, JobManager.sorcererMaxRegisterCount(3));
        assertEquals(2, JobManager.sorcererMaxRegisterCount(5));
        assertEquals(3, JobManager.sorcererMaxRegisterCount(8));
        assertFalse(JobManager.sorcererAllowsLoop(7));
        assertTrue(JobManager.sorcererAllowsLoop(8));
        assertEquals(150.0, JobManager.sorcererMaxManaBonus(10), 1e-6);
        assertEquals(6.0, JobManager.sorcererRegenBonus(10), 1e-6);
    }

    @Test
    void validatesCooldownAndHardwareSpecs() {
        long cd = SorceryMath.computeCooldownMs(10, 1, 0, 0);
        assertEquals(600L + 1200L + 1200L, cd);
        assertEquals(23_280L, SorceryMath.computeCooldownMs(64, 5, 10, 0));
        long capped = SorceryMath.computeCooldownMs(64, 5, 20, 0);
        assertEquals(30_000L, capped);
        long overflowCd = SorceryMath.computeCooldownMs(10, 1, 0, 3);
        assertTrue(overflowCd < cd, "ManaOverflow level 3 must reduce cooldown");

        assertEquals(7, SorceryMath.STAFFS.size());
        assertEquals(5, SorceryMath.GRIMOIRES.size());
        assertTrue(SorceryMath.getStaffSpec("ctm:amaru_staff").allowsLoop());
        assertFalse(SorceryMath.getStaffSpec("ctm:cobalt_staff").allowsLoop());
    }
}
