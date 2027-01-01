package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.ConsumeDenyReason;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.ConsumptionResult;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.DurationLookup;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.PlayerBotanyState;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath.TickTransitionResult;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BotanyConsumeMathTest {

    private static final DurationLookup FIXED_DURATIONS = (effect, level) -> switch (effect) {
        case CRIT_FURY -> new int[]{8, 10, 12}[level - 1];
        case UNTOUCHABLE -> new int[]{4, 6, 8}[level - 1];
        case FISHER_LUCK -> new int[]{25, 30, 35}[level - 1];
        case FAST_POISON -> new int[]{12, 15, 18}[level - 1];
        case GLASS_BONES -> new int[]{15, 20, 25}[level - 1];
        case EMPTY_STOMACH -> 20;
        default -> 20;
    };

    @Test
    void tripToCrashTransitionAndAntiStackingWorkDeterministically() {
        long t0 = 1_000_000L;
        BotanyGenome genome = new BotanyGenome(
            Map.of(BotanyEffect.CRIT_FURY, 2),
            Map.of(BotanyEffect.GLASS_BONES, 2),
            1, 2, BotanyColorPalette.SOLAR_GOLD, null, ""
        );

        ConsumptionResult start = BotanyCombatMath.evaluateConsumption(
            PlayerBotanyState.EMPTY, genome, t0, 240, FIXED_DURATIONS
        );
        assertTrue(start.allowed());
        assertFalse(start.overdose());
        assertFalse(start.enteredCrashImmediately());
        assertEquals(t0 + 10_000L, start.nextState().activeUntil());
        assertEquals(0L, start.nextState().crashUntil());
        assertEquals(t0 + 240_000L, start.nextState().toleranceUntil());
        assertEquals(2, start.nextState().activeLevel(BotanyEffect.CRIT_FURY, t0 + 5_000L));

        // Bloquea fumar en cadena durante viaje
        ConsumptionResult whileTrip = BotanyCombatMath.evaluateConsumption(
            start.nextState(), genome, t0 + 5_000L, 240, FIXED_DURATIONS
        );
        assertFalse(whileTrip.allowed());
        assertEquals(ConsumeDenyReason.ALREADY_IN_TRIP, whileTrip.denyReason());

        // Al expirar viaje pasa automáticamente a bajón
        TickTransitionResult toCrash = BotanyCombatMath.advanceState(
            start.nextState(), t0 + 10_000L, FIXED_DURATIONS
        );
        assertTrue(toCrash.tripExpired());
        assertTrue(toCrash.enteredCrash());
        assertFalse(toCrash.fullyExpired());
        assertEquals(0L, toCrash.nextState().activeUntil());
        assertEquals(t0 + 30_000L, toCrash.nextState().crashUntil());
        assertEquals(2, toCrash.nextState().crashLevel(BotanyEffect.GLASS_BONES, t0 + 15_000L));

        // Bloquea fumar durante bajón
        ConsumptionResult whileCrash = BotanyCombatMath.evaluateConsumption(
            toCrash.nextState(), genome, t0 + 15_000L, 240, FIXED_DURATIONS
        );
        assertFalse(whileCrash.allowed());
        assertEquals(ConsumeDenyReason.ALREADY_IN_CRASH, whileCrash.denyReason());

        // Al expirar bajón queda solo tolerancia
        TickTransitionResult afterCrash = BotanyCombatMath.advanceState(
            toCrash.nextState(), t0 + 30_000L, FIXED_DURATIONS
        );
        assertTrue(afterCrash.crashExpired());
        assertFalse(afterCrash.fullyExpired());
        assertTrue(afterCrash.nextState().isToleranceActive(t0 + 30_000L));
    }

    @Test
    void consecutiveConsumptionKeepsFullTripAndStacksCrashPenaltyBy15Percent() {
        long t0 = 2_000_000L;
        BotanyGenome genome = new BotanyGenome(
            Map.of(BotanyEffect.CRIT_FURY, 1), // 8s base -> SIEMPRE 8s sin penalidad
            Map.of(BotanyEffect.EMPTY_STOMACH, 1), // 20s base -> +15% por stack
            0, 1, BotanyColorPalette.MINT_GREEN, null, ""
        );
        PlayerBotanyState tolerant = new PlayerBotanyState(
            0L, 0L, t0 + 120_000L, 0, Map.of(), Map.of(), Map.of()
        );

        // 1.ª dosis seguida (stack = 1 -> +15% bajón = 23s, viaje = 8s íntegro)
        ConsumptionResult dose1 = BotanyCombatMath.evaluateConsumption(
            tolerant, genome, t0, 240, FIXED_DURATIONS, 0.15
        );
        assertTrue(dose1.allowed());
        assertEquals(1, dose1.crashStacks());
        assertTrue(dose1.overdose());
        assertEquals(t0 + 8_000L, dose1.nextState().activeUntil());

        // Verificar persistencia y rehidratación con stack 1
        String activePayload = BotanyCombatMath.encodeActivePayload(dose1.nextState());
        String crashPayload = BotanyCombatMath.encodeCrashPayload(dose1.nextState());
        TickTransitionResult rejoinedLate = BotanyCombatMath.rehydrateState(
            dose1.nextState().activeUntil(),
            0L,
            dose1.nextState().toleranceUntil(),
            activePayload,
            crashPayload,
            t0 + 20_000L,
            FIXED_DURATIONS,
            0.15
        );
        assertTrue(rejoinedLate.enteredCrash());
        assertEquals((t0 + 20_000L) + 23_000L, rejoinedLate.nextState().crashUntil());
        assertEquals(1, rejoinedLate.nextState().crashStacks());

        // Al terminar el bajón (t0 + 43s), crashStacks sigue guardado mientras dure la tolerancia
        TickTransitionResult afterCrash1 = BotanyCombatMath.advanceState(
            rejoinedLate.nextState(), t0 + 45_000L, FIXED_DURATIONS, 0.15
        );
        assertTrue(afterCrash1.crashExpired());
        assertFalse(afterCrash1.fullyExpired());
        assertEquals(1, afterCrash1.nextState().crashStacks());
        String tolPayload = BotanyCombatMath.encodeCrashPayload(afterCrash1.nextState());
        assertEquals("T|1|", tolPayload);

        // Rehidratar desde payload T|1| y consumir 2.ª dosis seguida -> stack = 2 (+30% bajón = 26s, viaje = 8s íntegro)
        PlayerBotanyState rehydratedTol = BotanyCombatMath.decodeState(
            0L, 0L, afterCrash1.nextState().toleranceUntil(), "", tolPayload
        );
        assertEquals(1, rehydratedTol.crashStacks());
        ConsumptionResult dose2 = BotanyCombatMath.evaluateConsumption(
            rehydratedTol, genome, t0 + 50_000L, 240, FIXED_DURATIONS, 0.15
        );
        assertEquals(2, dose2.crashStacks());
        assertEquals(t0 + 58_000L, dose2.nextState().activeUntil());
        TickTransitionResult crash2 = BotanyCombatMath.advanceState(
            dose2.nextState(), t0 + 58_000L, FIXED_DURATIONS, 0.15
        );
        assertEquals((t0 + 58_000L) + 26_000L, crash2.nextState().crashUntil());

        // Al expirar la tolerancia, crashStacks se reinicia a 0
        TickTransitionResult cleared = BotanyCombatMath.advanceState(
            afterCrash1.nextState(), afterCrash1.nextState().toleranceUntil() + 1_000L, FIXED_DURATIONS, 0.15
        );
        assertTrue(cleared.fullyExpired());
        assertEquals(0, cleared.nextState().crashStacks());

        // Retrocompatibilidad con payload antiguo P|1|...
        PlayerBotanyState legacy = BotanyCombatMath.decodeState(
            t0 + 8_000L, 0L, t0 + 240_000L, "", "P|1|FAST_POISON:1"
        );
        assertEquals(1, legacy.crashStacks());
        assertEquals(1, legacy.pendingNegatives().get(BotanyEffect.FAST_POISON));
    }

    @Test
    void witheredBudEntersCrashImmediatelyAndPureRelicSkipsCrash() {
        long t0 = 3_000_000L;
        BotanyGenome withered = new BotanyGenome(
            Map.of(), Map.of(BotanyEffect.EMPTY_STOMACH, 3), 0, 1, BotanyColorPalette.WITHERED_RGB, null, ""
        );
        ConsumptionResult witheredRes = BotanyCombatMath.evaluateConsumption(
            PlayerBotanyState.EMPTY, withered, t0, 240, FIXED_DURATIONS
        );
        assertTrue(witheredRes.allowed());
        assertTrue(witheredRes.enteredCrashImmediately());
        assertEquals(0L, witheredRes.nextState().activeUntil());
        assertEquals(t0 + 20_000L, witheredRes.nextState().crashUntil());

        BotanyGenome pureRelic = new BotanyGenome(
            Map.of(BotanyEffect.UNTOUCHABLE, 3), Map.of(), 2, 3, BotanyColorPalette.PLATINUM_RGB, null, ""
        );
        ConsumptionResult pureRes = BotanyCombatMath.evaluateConsumption(
            PlayerBotanyState.EMPTY, pureRelic, t0, 240, FIXED_DURATIONS
        );
        TickTransitionResult pureEnd = BotanyCombatMath.advanceState(
            pureRes.nextState(), t0 + 8_000L, FIXED_DURATIONS
        );
        assertTrue(pureEnd.tripExpired());
        assertFalse(pureEnd.enteredCrash());
        assertEquals(0L, pureEnd.nextState().crashUntil());
    }

    @Test
    void critFuryAndBloodThirstEnforcePvpMultiplierAndMaxHpCeiling() {
        // CRIT_FURY: +25% / +40% / +60% PvE, x0.50 en PvP
        assertEquals(12.5, BotanyCombatMath.computeCritFuryDamage(10.0, 1, false, 0.50), 1e-6);
        assertEquals(14.0, BotanyCombatMath.computeCritFuryDamage(10.0, 2, false, 0.50), 1e-6);
        assertEquals(16.0, BotanyCombatMath.computeCritFuryDamage(10.0, 3, false, 0.50), 1e-6);
        assertEquals(11.25, BotanyCombatMath.computeCritFuryDamage(10.0, 1, true, 0.50), 1e-6);
        assertEquals(12.0, BotanyCombatMath.computeCritFuryDamage(10.0, 2, true, 0.50), 1e-6);
        assertEquals(13.0, BotanyCombatMath.computeCritFuryDamage(10.0, 3, true, 0.50), 1e-6);

        // BLOOD_THIRST: 15% / 25% / 35%, techo global 30.0 HP
        assertEquals(11.5, BotanyCombatMath.computeBloodThirstTargetHealth(10.0, 1, 10.0, 20.0), 1e-6);
        assertEquals(12.5, BotanyCombatMath.computeBloodThirstTargetHealth(10.0, 2, 10.0, 20.0), 1e-6);
        assertEquals(20.0, BotanyCombatMath.computeBloodThirstTargetHealth(20.0, 3, 18.0, 20.0), 1e-6);
        // Si maxHp excediera 30.0, el techo absoluto sigue siendo 30.0 HP
        assertEquals(30.0, BotanyCombatMath.computeBloodThirstTargetHealth(40.0, 3, 28.0, 34.0), 1e-6);
    }

    @Test
    void glassBonesXpSurgeAndUntouchableFollowExactRules() {
        // GLASS_BONES: +60% / +80% / +100%
        assertEquals(16.0, BotanyCombatMath.computeGlassBonesDamage(10.0, 1), 1e-6);
        assertEquals(18.0, BotanyCombatMath.computeGlassBonesDamage(10.0, 2), 1e-6);
        assertEquals(20.0, BotanyCombatMath.computeGlassBonesDamage(10.0, 3), 1e-6);

        // XP_SURGE: x2.0 / x3.5 / x5.0; ignora botellas de jugador
        assertEquals(20, BotanyCombatMath.computeXpSurgeAmount(10, 1, false));
        assertEquals(35, BotanyCombatMath.computeXpSurgeAmount(10, 2, false));
        assertEquals(50, BotanyCombatMath.computeXpSurgeAmount(10, 3, false));
        assertEquals(10, BotanyCombatMath.computeXpSurgeAmount(10, 3, true));

        // UNTOUCHABLE: inmune en PvE; PvP depende de untouchableAllowedInPvp
        assertTrue(BotanyCombatMath.shouldUntouchableCancelDamage(1, false, false));
        assertFalse(BotanyCombatMath.shouldUntouchableCancelDamage(3, true, false));
        assertTrue(BotanyCombatMath.shouldUntouchableCancelDamage(3, true, true));
        assertFalse(BotanyCombatMath.shouldUntouchableCancelDamage(0, false, true));
    }

    @Test
    void megaFortuneBlocksSilkContainersPlacedAndIridiumAndGrantsExtraDrops() {
        assertTrue(BotanyCombatMath.isMegaFortuneEligible(false, false, false, null));
        assertTrue(BotanyCombatMath.isMegaFortuneEligible(false, false, false, "ctm:cobalt_ore"));
        assertFalse(BotanyCombatMath.isMegaFortuneEligible(true, false, false, null));
        assertFalse(BotanyCombatMath.isMegaFortuneEligible(false, true, false, null));
        assertFalse(BotanyCombatMath.isMegaFortuneEligible(false, false, true, null));
        assertFalse(BotanyCombatMath.isMegaFortuneEligible(false, false, false, "ctm:iridium_ore"));

        assertTrue(BotanyCombatMath.isMegaFortuneTargetBlock("DIAMOND_ORE", null));
        assertTrue(BotanyCombatMath.isMegaFortuneTargetBlock(null, "ctm:osmium_ore"));
        assertFalse(BotanyCombatMath.isMegaFortuneTargetBlock(null, "ctm:iridium_ore"));
        assertFalse(BotanyCombatMath.isMegaFortuneTargetBlock("STONE", null));

        assertEquals(1, BotanyCombatMath.megaFortuneExtraDrops(1));
        assertEquals(2, BotanyCombatMath.megaFortuneExtraDrops(2));
        assertEquals(3, BotanyCombatMath.megaFortuneExtraDrops(3));
    }

    @Test
    void manaOverflowFastPoisonAndFrozenEconomyDefaults() throws Exception {
        assertEquals(0.50, BotanyCombatMath.manaOverflowCooldownMultiplier(1), 1e-6);
        assertEquals(4000L, BotanyCombatMath.applyManaOverflowCooldown(8000L, 2));
        assertTrue(BotanyCombatMath.manaOverflowBonusRegenPerSec(3) > BotanyCombatMath.manaOverflowBonusRegenPerSec(1));

        // FAST_POISON: piso 2.0 HP sin lethalWither, drena a 0 con lethalWither
        assertEquals(2.0, BotanyCombatMath.computeFastPoisonNextHealth(2.5, 3, false), 1e-6);
        assertEquals(2.0, BotanyCombatMath.computeFastPoisonNextHealth(2.0, 3, false), 1e-6);
        assertEquals(0.0, BotanyCombatMath.computeFastPoisonNextHealth(2.5, 3, true), 1e-6);

        assertEquals(4, BotanyCombatMath.emptyStomachTargetFoodLevel(1));
        assertEquals(3, BotanyCombatMath.emptyStomachTargetFoodLevel(2));
        assertEquals(2, BotanyCombatMath.emptyStomachTargetFoodLevel(3));

        // Validar nueva clave pvp_crit_fury_multiplier y banderas congeladas en economy.yml real
        Path sourceYml = Path.of("src/main/resources/economy.yml");
        assertTrue(Files.exists(sourceYml));
        File tmpEco = Files.createTempFile("ctm-eco-b3", ".yml").toFile();
        tmpEco.deleteOnExit();
        Files.write(tmpEco.toPath(), Files.readAllBytes(sourceYml));

        EconomyConfig eco = new EconomyConfig(tmpEco, null, Logger.getLogger("test"));
        assertFalse(eco.botanyUntouchableAllowedInPvp());
        assertTrue(eco.botanyAcuteSorocheIgnoresCoca());
        assertFalse(eco.botanyFastPoisonLethalWither());
        assertEquals(0.50, eco.botanyPvpCritFuryMultiplier(), 1e-6);
    }

    @Test
    void megaLootingExcludesPlayersBossesReinforcementsAndGrandRewards() {
        assertTrue(BotanyCombatMath.isMegaLootingEligibleEntity(false, false, false, false));
        assertFalse(BotanyCombatMath.isMegaLootingEligibleEntity(true, false, false, false));
        assertFalse(BotanyCombatMath.isMegaLootingEligibleEntity(false, true, false, false));
        assertFalse(BotanyCombatMath.isMegaLootingEligibleEntity(false, false, true, false));
        assertFalse(BotanyCombatMath.isMegaLootingEligibleEntity(false, false, false, true));
    }
}
