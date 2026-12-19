package com.elfr8d.chichatuminecraft.boss;

import com.elfr8d.chichatuminecraft.util.TeamBridge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RinconadaGrandRewardTest {

    @Test
    void enforcesThreePercentSpawnChance() {
        assertEquals(0.03, RinconadaMobManager.GRAND_REWARD_CHANCE, 1e-9);
        assertTrue(RinconadaMobManager.shouldBecomeGrandReward(0.0));
        assertTrue(RinconadaMobManager.shouldBecomeGrandReward(0.029999));
        assertFalse(RinconadaMobManager.shouldBecomeGrandReward(0.03));
        assertFalse(RinconadaMobManager.shouldBecomeGrandReward(0.5));
        assertFalse(RinconadaMobManager.shouldBecomeGrandReward(-0.01));
        assertFalse(RinconadaMobManager.shouldBecomeGrandReward(Double.NaN));
    }

    @Test
    void rollsAndFormatsRewardWithin150To900Soles() {
        assertEquals(150, RinconadaMobManager.rollRewardAmount(0.0));
        assertEquals(900, RinconadaMobManager.rollRewardAmount(0.999999));
        assertEquals(150, RinconadaMobManager.rollRewardAmount(-1.0));
        assertEquals(900, RinconadaMobManager.rollRewardAmount(1.5));

        for (int i = 0; i < 100; i++) {
            int rolled = RinconadaMobManager.rollRewardAmount(i / 100.0);
            assertTrue(rolled >= 150 && rolled <= 900, "Out of range: " + rolled);
        }

        assertEquals(150, RinconadaMobManager.clampRewardAmount(50));
        assertEquals(485, RinconadaMobManager.clampRewardAmount(485));
        assertEquals(900, RinconadaMobManager.clampRewardAmount(999));
        assertEquals("Gran Recompensa - S/ 485", RinconadaMobManager.formatGrandRewardName(485));
    }

    @Test
    void computesScaledMaxHealthWithFloorOf120() {
        // Espectro (24 * 5.0 = 120.0) & weak mobs (<24) stay at 120.0 floor
        assertEquals(120.0, RinconadaMobManager.computeGrandRewardMaxHealth(10.0), 1e-9);
        assertEquals(120.0, RinconadaMobManager.computeGrandRewardMaxHealth(20.0), 1e-9);
        assertEquals(120.0, RinconadaMobManager.computeGrandRewardMaxHealth(24.0), 1e-9);
        // Minero (32 * 5.0 = 160.0) and Golem (70 * 5.0 = 350.0)
        assertEquals(160.0, RinconadaMobManager.computeGrandRewardMaxHealth(32.0), 1e-9);
        assertEquals(350.0, RinconadaMobManager.computeGrandRewardMaxHealth(70.0), 1e-9);
        // Invalid/zero falls back safely to 120.0
        assertEquals(120.0, RinconadaMobManager.computeGrandRewardMaxHealth(0.0), 1e-9);
        assertEquals(120.0, RinconadaMobManager.computeGrandRewardMaxHealth(Double.NaN), 1e-9);
    }

    @Test
    void boostsGrandRewardMovementAndFleeSpeed() {
        assertEquals(1.50, RinconadaMobManager.FLEE_SPEED_MODIFIER, 1e-9);
        assertEquals(0.45, RinconadaMobManager.VEX_FLEE_VELOCITY, 1e-9);
        assertEquals(0.2875, RinconadaMobManager.computeGrandRewardMoveSpeed(0.23), 1e-9);
        assertEquals(0.3125, RinconadaMobManager.computeGrandRewardMoveSpeed(0.25), 1e-9);
        assertEquals(0.40, RinconadaMobManager.computeGrandRewardMoveSpeed(0.32), 1e-9);
        assertEquals(0.50, RinconadaMobManager.computeGrandRewardMoveSpeed(0.45), 1e-9);
        assertEquals(0.34, RinconadaMobManager.computeGrandRewardMoveSpeed(0.0), 1e-9);
        assertEquals(0.34, RinconadaMobManager.computeGrandRewardMoveSpeed(Double.NaN), 1e-9);
    }

    @Test
    void excludesBossesDomeReinforcementsAndNonRinconadaMobs() {
        assertTrue(RinconadaMobManager.canBecomeGrandReward(true, false, true, false, false, false));

        assertFalse(RinconadaMobManager.canBecomeGrandReward(false, false, true, false, false, false));
        assertFalse(RinconadaMobManager.canBecomeGrandReward(true, true, true, false, false, false));
        assertFalse(RinconadaMobManager.canBecomeGrandReward(true, false, false, false, false, false));
        assertFalse(RinconadaMobManager.canBecomeGrandReward(true, false, true, true, false, false));
        assertFalse(RinconadaMobManager.canBecomeGrandReward(true, false, true, false, true, false));
        assertFalse(RinconadaMobManager.canBecomeGrandReward(true, false, true, false, false, true));
    }

    @Test
    void enforcesReinforcementChanceCooldownAndMaxThreeSummons() {
        long t0 = 100_000L;
        long cd = RinconadaMobManager.REINFORCEMENT_COOLDOWN_MS;
        assertEquals(7_000L, cd);
        assertEquals(3, RinconadaMobManager.MAX_REINFORCEMENT_SUMMONS);
        assertEquals(0.10, RinconadaMobManager.REINFORCEMENT_CHANCE, 1e-9);

        // First summon allowed with lastSummonMs == 0 and roll < 0.10
        assertTrue(RinconadaMobManager.canTriggerReinforcement(true, true, 0, 0L, t0, 0.05));
        assertFalse(RinconadaMobManager.canTriggerReinforcement(true, true, 0, 0L, t0, 0.10));
        assertFalse(RinconadaMobManager.canTriggerReinforcement(false, true, 0, 0L, t0, 0.01));
        assertFalse(RinconadaMobManager.canTriggerReinforcement(true, false, 0, 0L, t0, 0.01));

        // 7-second cooldown enforced strictly
        assertFalse(RinconadaMobManager.canTriggerReinforcement(true, true, 1, t0, t0 + cd - 1L, 0.01));
        assertTrue(RinconadaMobManager.canTriggerReinforcement(true, true, 1, t0, t0 + cd, 0.099));

        // Up to 3 summons allowed (counts 0, 1, 2); blocked at 3+
        assertTrue(RinconadaMobManager.canTriggerReinforcement(true, true, 2, t0, t0 + cd, 0.0));
        assertFalse(RinconadaMobManager.canTriggerReinforcement(true, true, 3, t0, t0 + cd + 60_000L, 0.0));

        // Defender count always in [1, 2]
        assertEquals(1, RinconadaMobManager.rollReinforcementCount(0.0));
        assertEquals(1, RinconadaMobManager.rollReinforcementCount(0.49));
        assertEquals(2, RinconadaMobManager.rollReinforcementCount(0.50));
        assertEquals(2, RinconadaMobManager.rollReinforcementCount(0.99));
    }

    @Test
    void validatesOffensiveGoalFilteringFleeVectorAndGoldGlowGuard() {
        assertTrue(RinconadaMobManager.isOffensiveGoalKey("melee_attack"));
        assertTrue(RinconadaMobManager.isOffensiveGoalKey("nearest_attackable_target"));
        assertTrue(RinconadaMobManager.isOffensiveGoalKey("hurt_by_target"));
        assertFalse(RinconadaMobManager.isOffensiveGoalKey("random_stroll"));
        assertFalse(RinconadaMobManager.isOffensiveGoalKey("float"));

        double[] step = RinconadaMobManager.computeFleeStep(10.0, 0.0, 0.0, 0.0, 10.0);
        assertEquals(10.0, step[0], 1e-6);
        assertEquals(0.0, step[1], 1e-6);

        double[] samePos = RinconadaMobManager.computeFleeStep(5.0, 5.0, 5.0, 5.0, 8.0);
        assertEquals(8.0, Math.hypot(samePos[0], samePos[1]), 1e-6);

        assertTrue(TeamBridge.isValidGoldGlowEntity(true, false));
        assertFalse(TeamBridge.isValidGoldGlowEntity(true, true));
        assertFalse(TeamBridge.isValidGoldGlowEntity(false, false));
    }
}
