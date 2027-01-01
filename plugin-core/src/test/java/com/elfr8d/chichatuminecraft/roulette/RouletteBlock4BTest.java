package com.elfr8d.chichatuminecraft.roulette;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class RouletteBlock4BTest {

    @Test
    void weightedSelectionIsStrictlyProportionalAndAppliesFivePercentSink() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID carla = UUID.randomUUID();

        // Total pot = 10,000 S/: Alice 10% (1,000), Bob 30% (3,000), Carla 60% (6,000)
        // Note: planResolution sorts descending by stake -> Carla [0..0.6), Bob [0.6..0.9), Alice [0.9..1.0)
        List<RouletteLogic.ParticipantStake> stakes = List.of(
            new RouletteLogic.ParticipantStake(alice, "Alice", 1000.0),
            new RouletteLogic.ParticipantStake(bob, "Bob", 3000.0),
            new RouletteLogic.ParticipantStake(carla, "Carla", 6000.0)
        );

        var planCarla = RouletteLogic.planResolution(stakes, 0.05, 2, 0.59);
        assertEquals(RouletteLogic.RoundStatus.DRAWN, planCarla.outcome());
        assertEquals(carla, planCarla.winner().uuid());
        assertEquals(10000.0, planCarla.payout().totalPot(), 1e-6);
        assertEquals(500.0, planCarla.payout().feeAmount(), 1e-6);
        assertEquals(9500.0, planCarla.payout().winnerPayout(), 1e-6);
        assertTrue(planCarla.refunds().isEmpty());

        var planBob = RouletteLogic.planResolution(stakes, 0.05, 2, 0.60);
        assertEquals(bob, planBob.winner().uuid());

        var planAlice = RouletteLogic.planResolution(stakes, 0.05, 2, 0.95);
        assertEquals(alice, planAlice.winner().uuid());

        // Empirical distribution check over 10,000 uniform quantiles
        int carlaWins = 0;
        int bobWins = 0;
        int aliceWins = 0;
        for (int i = 0; i < 10_000; i++) {
            double roll = (i + 0.5) / 10_000.0;
            UUID w = RouletteLogic.planResolution(stakes, 0.05, 2, roll).winner().uuid();
            if (w.equals(carla)) carlaWins++;
            else if (w.equals(bob)) bobWins++;
            else if (w.equals(alice)) aliceWins++;
        }
        assertEquals(6000, carlaWins);
        assertEquals(3000, bobWins);
        assertEquals(1000, aliceWins);

        // Win chance helper and spin reel stop invariant
        assertEquals(60.0, RouletteLogic.computeWinChancePercent(6000.0, 10000.0), 1e-6);
        List<RouletteLogic.ParticipantStake> reel = RouletteLogic.buildSpinReel(
            stakes, planBob.winner(), 46, 38, new Random(42L)
        );
        assertEquals(46, reel.size());
        assertEquals(bob, reel.get(38).uuid());
    }

    @Test
    void fewerThanTwoDistinctParticipantsTriggersFullRefund() {
        UUID solo = UUID.randomUUID();

        // Zero participants
        var emptyPlan = RouletteLogic.planResolution(List.of(), 0.05, 2, 0.5);
        assertEquals(RouletteLogic.RoundStatus.REFUNDED, emptyPlan.outcome());
        assertNull(emptyPlan.winner());
        assertEquals(0.0, emptyPlan.payout().totalPot(), 1e-6);
        assertTrue(emptyPlan.refunds().isEmpty());

        // Single participant with multiple contributions still counts as 1 distinct participant
        List<RouletteLogic.ParticipantStake> singlePlayerMultipleBets = List.of(
            new RouletteLogic.ParticipantStake(solo, "SoloPlayer", 500.0),
            new RouletteLogic.ParticipantStake(solo, "SoloPlayer", 1500.0)
        );
        var refundPlan = RouletteLogic.planResolution(singlePlayerMultipleBets, 0.05, 2, 0.25);
        assertEquals(RouletteLogic.RoundStatus.REFUNDED, refundPlan.outcome());
        assertNull(refundPlan.winner());
        assertEquals(2000.0, refundPlan.payout().totalPot(), 1e-6);
        assertEquals(0.0, refundPlan.payout().feeAmount(), 1e-6);
        assertEquals(0.0, refundPlan.payout().winnerPayout(), 1e-6);
        assertEquals(1, refundPlan.refunds().size());
        assertEquals(solo, refundPlan.refunds().get(0).uuid());
        assertEquals(2000.0, refundPlan.refunds().get(0).amount(), 1e-6);
    }

    @Test
    void limaScheduleWindowHourlyNoticesAndCatchUpDetection() {
        ZonedDateTime t1159 = ZonedDateTime.of(2026, 12, 14, 11, 59, 0, 0, RouletteLogic.LIMA_ZONE);
        ZonedDateTime t1200 = ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, RouletteLogic.LIMA_ZONE);
        ZonedDateTime t2129 = ZonedDateTime.of(2026, 12, 14, 21, 29, 59, 0, RouletteLogic.LIMA_ZONE);
        ZonedDateTime t2130 = ZonedDateTime.of(2026, 12, 14, 21, 30, 0, 0, RouletteLogic.LIMA_ZONE);
        ZonedDateTime t2159 = ZonedDateTime.of(2026, 12, 14, 21, 59, 59, 0, RouletteLogic.LIMA_ZONE);
        ZonedDateTime t2200 = ZonedDateTime.of(2026, 12, 14, 22, 0, 0, 0, RouletteLogic.LIMA_ZONE);

        assertEquals(RouletteLogic.SchedulePhase.BEFORE_OPEN, RouletteLogic.phaseAt(t1159));
        assertEquals(RouletteLogic.SchedulePhase.OPEN, RouletteLogic.phaseAt(t1200));
        assertEquals(RouletteLogic.SchedulePhase.OPEN, RouletteLogic.phaseAt(t2129));
        assertEquals(RouletteLogic.SchedulePhase.LOCKED, RouletteLogic.phaseAt(t2130));
        assertEquals(RouletteLogic.SchedulePhase.LOCKED, RouletteLogic.phaseAt(t2159));
        assertEquals(RouletteLogic.SchedulePhase.AFTER_DRAW, RouletteLogic.phaseAt(t2200));

        // Lock check
        assertFalse(RouletteLogic.isRoundDueForLock("2026-12-14", t2129));
        assertTrue(RouletteLogic.isRoundDueForLock("2026-12-14", t2130));
        assertFalse(RouletteLogic.isRoundDueForLock("2026-12-14", t2200));

        // Resolution & catch-up checks (same day >= 22:00 AND any previous day)
        assertFalse(RouletteLogic.isRoundDueForResolution("2026-12-14", t2159));
        assertTrue(RouletteLogic.isRoundDueForResolution("2026-12-14", t2200));
        assertTrue(RouletteLogic.isRoundDueForResolution("2026-12-13", t1159));

        // Cross-timezone instant verification: 2026-12-15 03:00 UTC == 2026-12-14 22:00 America/Lima
        ZonedDateTime utcAtLima22 = ZonedDateTime.of(2026, 12, 15, 3, 0, 0, 0, ZoneOffset.UTC);
        assertEquals("2026-12-14", RouletteLogic.roundIdFor(utcAtLima22));
        assertEquals(RouletteLogic.SchedulePhase.AFTER_DRAW, RouletteLogic.phaseAt(utcAtLima22));
        assertTrue(RouletteLogic.isRoundDueForResolution("2026-12-14", utcAtLima22));

        // Hourly notice window 12:00..22:00
        assertTrue(RouletteLogic.hourlyNoticeKey(t1159, false).isEmpty());
        assertEquals(Optional.of("2026-12-14-12"), RouletteLogic.hourlyNoticeKey(t1200, false));
        assertEquals(Optional.of("2026-12-14-21"), RouletteLogic.hourlyNoticeKey(t2130, false));
        assertEquals(Optional.of("2026-12-14-22"), RouletteLogic.hourlyNoticeKey(t2200, false));
        assertTrue(RouletteLogic.hourlyNoticeKey(t2200, true).isEmpty());
    }

    @Test
    void sqliteRoulettePersistenceDynamicContributionsAndAtomicResolution(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("roulette_test.db").toFile();
        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();
        // Second init must remain idempotent
        db.init();

        String roundId = "2026-12-14";
        assertTrue(db.createRouletteRoundIfAbsent(roundId, "overcharged_book_plus1", "Libro Sobrecargado (+1)", 1000L));
        // Duplicate creation must be ignored idempotently
        assertFalse(db.createRouletteRoundIfAbsent(roundId, "other_key", "Otro", 2000L));

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        // Player 1 makes initial deposit + two additional top-ups
        assertTrue(db.addRouletteContribution(roundId, p1, "Inti", 500.0, 1100L));
        assertTrue(db.addRouletteContribution(roundId, p1, "Inti", 1000.0, 1200L));
        assertTrue(db.addRouletteContribution(roundId, p2, "Muki", 5000.0, 1300L));
        assertTrue(db.addRouletteContribution(roundId, p1, "IntiRenamed", 500.0, 1400L));

        List<DatabaseManager.RouletteEntryRecord> entries = db.getRouletteEntries(roundId);
        assertEquals(2, entries.size());
        // Sorted descending by amount: Muki (5000) then IntiRenamed (2000)
        assertEquals(p2, entries.get(0).playerUuid());
        assertEquals(5000.0, entries.get(0).amount(), 1e-6);
        assertEquals(p1, entries.get(1).playerUuid());
        assertEquals("IntiRenamed", entries.get(1).playerName());
        assertEquals(2000.0, entries.get(1).amount(), 1e-6);

        var round = db.getRouletteRound(roundId).orElseThrow();
        assertEquals("OPEN", round.status());
        assertEquals(7000.0, round.totalPot(), 1e-6);
        assertEquals("overcharged_book_plus1", round.basePrizeKey());

        // Lock round at 21:30 -> further bets must be rejected atomically
        assertTrue(db.lockRouletteRound(roundId));
        assertFalse(db.lockRouletteRound(roundId));
        assertFalse(db.addRouletteContribution(roundId, p1, "IntiRenamed", 1000.0, 1500L));
        assertEquals(7000.0, db.getRouletteRound(roundId).orElseThrow().totalPot(), 1e-6);

        // Unresolved query still returns LOCKED round for catch-up/draw
        assertEquals(1, db.getUnresolvedRouletteRounds().size());

        // First atomic resolution succeeds (rowsAffected == 1)
        assertTrue(db.resolveRouletteRoundAtomically(
            roundId, "DRAWN", p2.toString(), "Muki", 7000.0, 6650.0, 9999L
        ));
        // Second resolution attempt (simulating restart or double trigger) MUST fail
        assertFalse(db.resolveRouletteRoundAtomically(
            roundId, "REFUNDED", "", "", 7000.0, 0.0, 10000L
        ));
        assertFalse(db.resolveRouletteRoundAtomically(
            roundId, "DRAWN", p1.toString(), "IntiRenamed", 7000.0, 6650.0, 10001L
        ));

        var resolved = db.getRouletteRound(roundId).orElseThrow();
        assertEquals("DRAWN", resolved.status());
        assertEquals(p2.toString(), resolved.winnerUuid());
        assertEquals("Muki", resolved.winnerName());
        assertEquals(6650.0, resolved.payoutAmount(), 1e-6);
        assertTrue(db.getUnresolvedRouletteRounds().isEmpty());
        assertEquals(roundId, db.getLatestResolvedRouletteRound().orElseThrow().roundId());

        db.close();
    }

    @Test
    void overchargedEligibilityAndAnvilPreservationRespectConflictsAndCap() {
        // Eligible scalable enchantments (maxLevel >= 2)
        assertTrue(RouletteLogic.isEligibleForOvercharge("sharpness", 5, false));
        assertTrue(RouletteLogic.isEligibleForOvercharge("minecraft:protection", 4, false));
        assertTrue(RouletteLogic.isEligibleForOvercharge("efficiency", 5, false));
        assertTrue(RouletteLogic.isEligibleForOvercharge("fortune", 3, false));
        assertTrue(RouletteLogic.isEligibleForOvercharge("unbreaking", 3, false));
        assertEquals(6, RouletteLogic.overchargedLevel(5));
        assertEquals(5, RouletteLogic.overchargedLevel(4));

        // Explicitly excluded enchantments & curses & non-scalable (maxLevel == 1)
        for (String excluded : List.of(
            "mending", "silk_touch", "infinity", "flame", "channeling",
            "aqua_affinity", "multishot", "binding_curse", "vanishing_curse"
        )) {
            assertFalse(RouletteLogic.isEligibleForOvercharge(excluded, 2, false), "Must exclude " + excluded);
            assertFalse(RouletteLogic.isEligibleForOvercharge("minecraft:" + excluded, 1, false));
        }
        assertFalse(RouletteLogic.isEligibleForOvercharge("custom_curse", 3, true));
        assertFalse(RouletteLogic.isEligibleForOvercharge("some_single_level", 1, false));

        Map<String, RouletteLogic.EnchantmentDef> defs = Map.of(
            "sharpness", new RouletteLogic.EnchantmentDef("sharpness", 5, false, Set.of("smite", "bane_of_arthropods")),
            "smite", new RouletteLogic.EnchantmentDef("smite", 5, false, Set.of("sharpness", "bane_of_arthropods")),
            "unbreaking", new RouletteLogic.EnchantmentDef("unbreaking", 3, false, Set.of()),
            "protection", new RouletteLogic.EnchantmentDef("protection", 4, false, Set.of("blast_protection")),
            "blast_protection", new RouletteLogic.EnchantmentDef("blast_protection", 4, false, Set.of("protection"))
        );

        // 1. Applying Sharpness VI book onto Sharpness V + Unbreaking III sword preserves Sharpness VI
        var upgrade = RouletteLogic.mergeOverchargedAnvil(
            Map.of("sharpness", 5, "unbreaking", 3),
            Map.of("sharpness", 6),
            defs,
            key -> Set.of("sharpness", "smite", "unbreaking").contains(key)
        );
        assertTrue(upgrade.changed());
        assertEquals(1, upgrade.appliedOverchargedCount());
        assertEquals(6, upgrade.mergedEnchantments().get("sharpness"));
        assertEquals(3, upgrade.mergedEnchantments().get("unbreaking"));

        // 2. Conflict check: Sharpness VI book MUST NOT apply onto Smite V sword
        var conflict = RouletteLogic.mergeOverchargedAnvil(
            Map.of("smite", 5, "unbreaking", 3),
            Map.of("sharpness", 6),
            defs,
            key -> Set.of("sharpness", "smite", "unbreaking").contains(key)
        );
        assertFalse(conflict.changed());
        assertEquals(0, conflict.appliedOverchargedCount());
        assertFalse(conflict.mergedEnchantments().containsKey("sharpness"));
        assertEquals(5, conflict.mergedEnchantments().get("smite"));

        // 3. Compatibility check: Protection V book MUST NOT apply onto a sword
        var incompatible = RouletteLogic.mergeOverchargedAnvil(
            Map.of("sharpness", 5),
            Map.of("protection", 5),
            defs,
            key -> Set.of("sharpness", "smite", "unbreaking").contains(key)
        );
        assertFalse(incompatible.changed());
        assertFalse(incompatible.mergedEnchantments().containsKey("protection"));

        // 4. Anti-stacking cap: applying another Sharpness VI book onto an already Sharpness VI sword stays at VI (never VII)
        var alreadyOvercharged = RouletteLogic.mergeOverchargedAnvil(
            Map.of("sharpness", 6),
            Map.of("sharpness", 6),
            defs,
            key -> true
        );
        assertFalse(alreadyOvercharged.changed());
        assertEquals(6, alreadyOvercharged.mergedEnchantments().get("sharpness"));

        // 5. Preserving existing overcharged level when vanilla anvil tries to clamp VI -> V during repair/combine
        Map<String, Integer> preserved = RouletteLogic.preserveExistingOvercharges(
            Map.of("sharpness", 6, "unbreaking", 3),
            Map.of("sharpness", 5, "unbreaking", 3),
            defs
        );
        assertEquals(6, preserved.get("sharpness"));
        assertEquals(3, preserved.get("unbreaking"));
    }

    @Test
    void economyConfigLoadsRouletteSettingsAndWeightedBasePrizes() {
        File economyFile = new File("src/main/resources/economy.yml");
        assertTrue(economyFile.exists(), "economy.yml must exist in plugin-core/src/main/resources/");

        EconomyConfig eco = new EconomyConfig(economyFile, null, Logger.getLogger("test"));
        assertEquals(200.0, eco.rouletteMinBetSoles(), 1e-6);
        assertEquals(0.05, eco.rouletteHouseFeeRate(), 1e-6);
        assertEquals(2, eco.rouletteMinParticipants());

        List<RouletteLogic.PrizeSpec> prizes = eco.rouletteBasePrizes();
        assertTrue(prizes.size() >= 6);
        assertTrue(prizes.stream().anyMatch(p -> p.itemId().startsWith("ctm:")));
        assertTrue(prizes.stream().anyMatch(p -> RouletteLogic.PRIZE_TYPE_SOLES.equals(p.type()) && p.solesBonus() > 0));
        assertTrue(prizes.stream().anyMatch(p -> RouletteLogic.PRIZE_TYPE_OVERCHARGED_BOOK.equals(p.type())));

        // Verify weighted base prize selector always picks a valid prize across [0, 1)
        for (int i = 0; i < 100; i++) {
            RouletteLogic.PrizeSpec picked = RouletteLogic.selectWeightedBasePrize(prizes, i / 100.0);
            assertNotNull(picked);
            assertTrue(picked.isValid());
        }
    }
}
