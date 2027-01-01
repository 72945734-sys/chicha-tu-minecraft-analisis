package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.economy.ClandestineJobManager.AssassinPhase;
import com.elfr8d.chichatuminecraft.economy.ClandestineJobManager.AssassinSessionState;
import com.elfr8d.chichatuminecraft.economy.ClandestineJobManager.ChoroAlertBounty;
import com.elfr8d.chichatuminecraft.economy.ClandestineJobManager.ChoroVictimStreak;
import com.elfr8d.chichatuminecraft.util.TeamBridge;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClandestineJobLogicTest {

    @Test
    void choroAlertChanceScalesFrom50PercentTo20PercentByLevel() {
        assertEquals(0.50, ClandestineJobManager.computeChoroAlertChance(0), 0.0001);
        assertEquals(0.50, ClandestineJobManager.computeChoroAlertChance(1), 0.0001);
        assertEquals(0.40, ClandestineJobManager.computeChoroAlertChance(4), 0.0001);
        assertEquals(0.30, ClandestineJobManager.computeChoroAlertChance(7), 0.0001);
        assertEquals(0.20, ClandestineJobManager.computeChoroAlertChance(10), 0.0001);
        assertEquals(0.20, ClandestineJobManager.computeChoroAlertChance(15), 0.0001);

        double prev = 1.0;
        for (int lvl = 1; lvl <= JobManager.MAX_JOB_LEVEL; lvl++) {
            double current = ClandestineJobManager.computeChoroAlertChance(lvl);
            assertTrue(current <= prev);
            assertTrue(current >= 0.20 && current <= 0.50);
            prev = current;
        }
    }

    @Test
    void repeatVictimDecayReducesStolenAmountAndResetsOnDifferentVictim() {
        UUID victimA = UUID.randomUUID();
        UUID victimB = UUID.randomUUID();

        ChoroVictimStreak s1 = new ChoroVictimStreak(null, 0).nextForVictim(victimA);
        assertEquals(1, s1.consecutiveCount());
        double firstSteal = ClandestineJobManager.applyVictimAbusePenalty(400.0, s1.consecutiveCount(), 5000.0);
        assertEquals(400.0, firstSteal, 0.001);

        ChoroVictimStreak s2 = s1.nextForVictim(victimA);
        assertEquals(2, s2.consecutiveCount());
        double secondSteal = ClandestineJobManager.applyVictimAbusePenalty(400.0, s2.consecutiveCount(), 5000.0);
        assertEquals(120.0, secondSteal, 0.001); // 30% of 400

        ChoroVictimStreak s3 = s2.nextForVictim(victimA);
        assertEquals(3, s3.consecutiveCount());
        double thirdSteal = ClandestineJobManager.applyVictimAbusePenalty(400.0, s3.consecutiveCount(), 5000.0);
        assertEquals(36.0, thirdSteal, 0.001); // 9% of 400

        ChoroVictimStreak s4 = s3.nextForVictim(victimA);
        assertEquals(4, s4.consecutiveCount());
        double fourthSteal = ClandestineJobManager.applyVictimAbusePenalty(400.0, s4.consecutiveCount(), 5000.0);
        assertEquals(20.0, fourthSteal, 0.001); // 5% floor

        // Switching to a different victim resets the streak and restores 100%
        ChoroVictimStreak switched = s4.nextForVictim(victimB);
        assertEquals(1, switched.consecutiveCount());
        assertEquals(victimB, switched.lastVictimUuid());
        double resetSteal = ClandestineJobManager.applyVictimAbusePenalty(400.0, switched.consecutiveCount(), 5000.0);
        assertEquals(400.0, resetSteal, 0.001);

        // Caps cleanly at victim's available balance
        assertEquals(15.0, ClandestineJobManager.applyVictimAbusePenalty(400.0, 1, 15.0), 0.001);
        assertEquals(0.0, ClandestineJobManager.applyVictimAbusePenalty(400.0, 1, 0.0), 0.001);
    }

    @Test
    void choroAlertBountyIs100PercentAndPreventsTeammateOrDuplicateClaims() {
        UUID thief = UUID.randomUUID();
        UUID enemyKiller = UUID.randomUUID();
        UUID clanMate = UUID.randomUUID();

        double stolen = 345.67;
        double bounty = ClandestineJobManager.computeChoroAlertBounty(stolen);
        assertEquals(345.67, bounty, 0.001);
        assertEquals(0.0, ClandestineJobManager.computeChoroAlertBounty(-50.0), 0.001);

        ChoroAlertBounty alert = new ChoroAlertBounty(thief, bounty, 60L);
        assertFalse(ClandestineJobManager.canClaimChoroBounty(thief, clanMate, true, alert.isClaimed()));
        assertFalse(ClandestineJobManager.canClaimChoroBounty(thief, thief, false, alert.isClaimed()));
        assertTrue(ClandestineJobManager.canClaimChoroBounty(thief, enemyKiller, false, alert.isClaimed()));

        assertTrue(alert.tryClaim());
        assertFalse(alert.tryClaim());
        assertFalse(ClandestineJobManager.canClaimChoroBounty(thief, enemyKiller, false, alert.isClaimed()));
    }

    @Test
    void assassinVulnerabilityStateMachineSupportsPausable20MinTimerAndDeathExit() {
        long vulnDuration = ClandestineJobManager.ASSASSIN_VULNERABILITY_SEC; // 1200s = 20m
        long normalCd = ClandestineJobManager.ASSASSIN_TOGGLE_COOLDOWN_SEC;   // 3600s = 1h

        AssassinSessionState state = new AssassinSessionState(AssassinPhase.INACTIVE, 0L, 0L);
        assertFalse(state.isActiveOrVulnerable());
        assertFalse(state.canPerformAssassinKill());
        assertTrue(state.canToggle(false));

        state.activate(normalCd);
        assertEquals(AssassinPhase.ACTIVE, state.phase());
        assertTrue(state.isActiveOrVulnerable());
        assertTrue(state.canPerformAssassinKill());
        assertFalse(state.isVulnerable());

        // Completing a contract/kill blocks new kills immediately and enters 20-min vulnerability
        state.onKillCompleted(vulnDuration);
        assertEquals(AssassinPhase.VULNERABLE, state.phase());
        assertTrue(state.isActiveOrVulnerable());
        assertTrue(state.isVulnerable());
        assertFalse(state.canPerformAssassinKill());
        assertFalse(state.canToggle(true));

        // Grave must be bypassed during vulnerability
        assertTrue(GraveManager.shouldBypassGrave(false, state.isActiveOrVulnerable(), state.isVulnerable()));

        // Tick 500 online seconds, then simulate disconnect/reconnect pause
        for (int i = 0; i < 500; i++) {
            assertFalse(state.tickOnlineOneSecond(normalCd));
        }
        long savedRemaining = state.vulnerabilityRemainingSec();
        assertEquals(700L, savedRemaining);

        // Reconnect restores exact remaining time without losing seconds offline
        AssassinSessionState resumed = new AssassinSessionState(AssassinPhase.VULNERABLE, savedRemaining, state.cooldownRemainingSec());
        assertTrue(resumed.isVulnerable());
        assertFalse(resumed.canPerformAssassinKill());

        // Tick remaining 699 seconds -> still vulnerable with 1s left
        for (int i = 0; i < 699; i++) {
            assertFalse(resumed.tickOnlineOneSecond(normalCd));
        }
        assertEquals(1L, resumed.vulnerabilityRemainingSec());
        assertTrue(resumed.isVulnerable());

        // Final 1200th online second auto-deactivates job and starts normal cooldown
        assertTrue(resumed.tickOnlineOneSecond(normalCd));
        assertEquals(AssassinPhase.INACTIVE, resumed.phase());
        assertFalse(resumed.isActiveOrVulnerable());
        assertFalse(resumed.isVulnerable());
        assertEquals(0L, resumed.vulnerabilityRemainingSec());
        assertEquals(normalCd, resumed.cooldownRemainingSec());

        // Separate scenario: dying during the 20-min window closes vulnerability immediately
        AssassinSessionState deathScenario = new AssassinSessionState(AssassinPhase.ACTIVE, 0L, 100L);
        deathScenario.onKillCompleted(vulnDuration);
        for (int i = 0; i < 120; i++) {
            assertFalse(deathScenario.tickOnlineOneSecond(normalCd));
        }
        assertTrue(deathScenario.onDeath(normalCd));
        assertEquals(AssassinPhase.INACTIVE, deathScenario.phase());
        assertFalse(deathScenario.isVulnerable());
        assertEquals(0L, deathScenario.vulnerabilityRemainingSec());
        assertEquals(normalCd, deathScenario.cooldownRemainingSec());
    }

    @Test
    void graveBypassAndSafeTeamRestoreHelpersWorkAsExpected() {
        assertFalse(GraveManager.shouldBypassGrave(false, false, false));
        assertTrue(GraveManager.shouldBypassGrave(true, false, false));
        assertTrue(GraveManager.shouldBypassGrave(false, true, false));
        assertTrue(GraveManager.shouldBypassGrave(false, false, true));

        assertTrue(TeamBridge.shouldRestorePreviousTeam("ClanA", null, true, true));
        assertTrue(TeamBridge.shouldRestorePreviousTeam("ClanA", TeamBridge.RED_GLOW_TEAM, true, true));
        assertFalse(TeamBridge.shouldRestorePreviousTeam("ClanA", TeamBridge.RED_GLOW_TEAM, true, false));
        assertFalse(TeamBridge.shouldRestorePreviousTeam("ClanA", "ClanB", true, true));
        assertFalse(TeamBridge.shouldRestorePreviousTeam(TeamBridge.RED_GLOW_TEAM, null, true, true));
    }
}
