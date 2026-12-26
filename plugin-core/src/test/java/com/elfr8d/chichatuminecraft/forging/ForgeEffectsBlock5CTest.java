package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.combat.WeaponAbilityListener;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Block 5C (all 14 Forge Special Effects):
 * - Tier 0..3 scaling across all 6 WEAPON, 5 ARMOR, and 3 TOOL effects
 * - Strict 20% global cap on BALUARTE
 * - Strict 30.0 HP global ceiling on VIGOR combined with Tungsten 4p & Cucardas
 * - -8% / -15% / -22% cooldown reduction on PULSO_ARCANO
 * - 15% / 25% / 35% durability save on INQUEBRANTABLE & TEMPLADO
 * - ESPINAS_APU anti-reentrancy loop guard & direct-attack restriction
 * - SANGUINARIO 500ms cooldown & per-hit heal cap
 * - VETA_FERTIL anti-dupe guards (Silk Touch, containers, player-placed blocks)
 * - IMPULSO chain mining trigger & finite cooldown guard
 */
class ForgeEffectsBlock5CTest {

    private static final double EPS = 1.0E-6;

    @Test
    void tierZeroToThreeScalingCoversAllFourteenEffects() {
        // WEAPON (6)
        assertEquals(0.00, ForgeEffectMath.getSanguinarioLifestealRatio(0), EPS);
        assertEquals(0.04, ForgeEffectMath.getSanguinarioLifestealRatio(1), EPS);
        assertEquals(0.07, ForgeEffectMath.getSanguinarioLifestealRatio(2), EPS);
        assertEquals(0.10, ForgeEffectMath.getSanguinarioLifestealRatio(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getVerdugoBonusRatio(0), EPS);
        assertEquals(0.08, ForgeEffectMath.getVerdugoBonusRatio(1), EPS);
        assertEquals(0.15, ForgeEffectMath.getVerdugoBonusRatio(2), EPS);
        assertEquals(0.22, ForgeEffectMath.getVerdugoBonusRatio(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getMatagigantesBonusRatio(0), EPS);
        assertEquals(0.06, ForgeEffectMath.getMatagigantesBonusRatio(1), EPS);
        assertEquals(0.12, ForgeEffectMath.getMatagigantesBonusRatio(2), EPS);
        assertEquals(0.18, ForgeEffectMath.getMatagigantesBonusRatio(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getFiloCriticoChance(0), EPS);
        assertEquals(0.08, ForgeEffectMath.getFiloCriticoChance(1), EPS);
        assertEquals(0.14, ForgeEffectMath.getFiloCriticoChance(2), EPS);
        assertEquals(0.20, ForgeEffectMath.getFiloCriticoChance(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getPulsoArcanoCooldownReduction(0), EPS);
        assertEquals(0.08, ForgeEffectMath.getPulsoArcanoCooldownReduction(1), EPS);
        assertEquals(0.15, ForgeEffectMath.getPulsoArcanoCooldownReduction(2), EPS);
        assertEquals(0.22, ForgeEffectMath.getPulsoArcanoCooldownReduction(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.INQUEBRANTABLE, 0), EPS);
        assertEquals(0.15, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.INQUEBRANTABLE, 1), EPS);
        assertEquals(0.25, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.INQUEBRANTABLE, 2), EPS);
        assertEquals(0.35, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.INQUEBRANTABLE, 3), EPS);

        // ARMOR (5)
        assertEquals(0.00, ForgeEffectMath.getAlientoAndinoPerPieceReduction(0), EPS);
        assertEquals(0.10, ForgeEffectMath.getAlientoAndinoPerPieceReduction(1), EPS);
        assertEquals(0.16, ForgeEffectMath.getAlientoAndinoPerPieceReduction(2), EPS);
        assertEquals(0.22, ForgeEffectMath.getAlientoAndinoPerPieceReduction(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getBaluartePerPieceReduction(0), EPS);
        assertEquals(0.03, ForgeEffectMath.getBaluartePerPieceReduction(1), EPS);
        assertEquals(0.05, ForgeEffectMath.getBaluartePerPieceReduction(2), EPS);
        assertEquals(0.07, ForgeEffectMath.getBaluartePerPieceReduction(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getEspinasApuPerPieceRatio(0), EPS);
        assertEquals(0.04, ForgeEffectMath.getEspinasApuPerPieceRatio(1), EPS);
        assertEquals(0.07, ForgeEffectMath.getEspinasApuPerPieceRatio(2), EPS);
        assertEquals(0.10, ForgeEffectMath.getEspinasApuPerPieceRatio(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getPasoLigeroPerPieceSpeedBonus(0), EPS);
        assertEquals(0.03, ForgeEffectMath.getPasoLigeroPerPieceSpeedBonus(1), EPS);
        assertEquals(0.05, ForgeEffectMath.getPasoLigeroPerPieceSpeedBonus(2), EPS);
        assertEquals(0.08, ForgeEffectMath.getPasoLigeroPerPieceSpeedBonus(3), EPS);

        assertEquals(0.0, ForgeEffectMath.getVigorPerPieceHpBonus(0), EPS);
        assertEquals(1.0, ForgeEffectMath.getVigorPerPieceHpBonus(1), EPS);
        assertEquals(2.0, ForgeEffectMath.getVigorPerPieceHpBonus(2), EPS);
        assertEquals(3.0, ForgeEffectMath.getVigorPerPieceHpBonus(3), EPS);

        // TOOL (3)
        assertEquals(0.00, ForgeEffectMath.getVetaFertilChance(0), EPS);
        assertEquals(0.10, ForgeEffectMath.getVetaFertilChance(1), EPS);
        assertEquals(0.18, ForgeEffectMath.getVetaFertilChance(2), EPS);
        assertEquals(0.25, ForgeEffectMath.getVetaFertilChance(3), EPS);

        assertEquals(0.00, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.TEMPLADO, 0), EPS);
        assertEquals(0.15, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.TEMPLADO, 1), EPS);
        assertEquals(0.25, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.TEMPLADO, 2), EPS);
        assertEquals(0.35, ForgeEffectMath.getDurabilitySaveChance(ForgeEffect.TEMPLADO, 3), EPS);

        assertEquals(0, ForgeEffectMath.getImpulsoDurationTicks(0));
        assertEquals(60, ForgeEffectMath.getImpulsoDurationTicks(1));
        assertEquals(80, ForgeEffectMath.getImpulsoDurationTicks(2));
        assertEquals(100, ForgeEffectMath.getImpulsoDurationTicks(3));
        assertEquals(0, ForgeEffectMath.getImpulsoHasteAmplifier(1));
        assertEquals(0, ForgeEffectMath.getImpulsoHasteAmplifier(2));
        assertEquals(1, ForgeEffectMath.getImpulsoHasteAmplifier(3));
    }

    @Test
    void baluarteStrictlyEnforcesTwentyPercentGlobalCap() {
        assertEquals(0.12, ForgeEffectMath.computeBaluarteTotalReduction(List.of(1, 1, 1, 1)), EPS);
        assertEquals(0.20, ForgeEffectMath.computeBaluarteTotalReduction(List.of(2, 2, 2, 2)), EPS);
        // 4x Tier 3 = 0.28 raw -> strictly clamped to 0.20 (20%)
        assertEquals(0.20, ForgeEffectMath.computeBaluarteTotalReduction(List.of(3, 3, 3, 3)), EPS);
        assertEquals(80.0, ForgeEffectMath.applyBaluarteDamageReduction(100.0, 0.20), EPS);
        // Even if an oversized ratio is passed, applyBaluarteDamageReduction clamps to 20%
        assertEquals(80.0, ForgeEffectMath.applyBaluarteDamageReduction(100.0, 0.90), EPS);
    }

    @Test
    void vigorRespectsStrictThirtyHpCeilingWithArmorSetAndCucardas() {
        // 4x Tier 3 Vigor raw = 12.0 -> raw cap 10.0
        double raw4xT3 = ForgeEffectMath.computeVigorTotalRawHp(List.of(3, 3, 3, 3));
        assertEquals(10.0, raw4xT3, EPS);

        // Base 20 + 10 Vigor = 30.0 HP
        assertEquals(30.0, ForgeEffectMath.computeEffectiveMaxHealthWithVigor(false, 0.0, raw4xT3), EPS);
        // Heavy 4p (+4 HP) + 10 Vigor -> Vigor capped to +6 HP -> 30.0 HP total
        assertEquals(6.0, ForgeEffectMath.computeCappedVigorBonusHp(24.0, raw4xT3), EPS);
        assertEquals(30.0, ForgeEffectMath.computeEffectiveMaxHealthWithVigor(true, 0.0, raw4xT3), EPS);
        // Heavy 4p (+4 HP) + Cucardas (+6 HP) -> 0 HP headroom -> Vigor adds 0, total 30.0 HP
        assertEquals(0.0, ForgeEffectMath.computeCappedVigorBonusHp(30.0, raw4xT3), EPS);
        assertEquals(30.0, ForgeEffectMath.computeEffectiveMaxHealthWithVigor(true, 6.0, raw4xT3), EPS);
        // Compatibility with ArmorSetManager baseline
        assertEquals(30.0, ArmorSetManager.computeEffectiveMaxHealth(true, 6.0), EPS);
    }

    @Test
    void pulsoArcanoReducesCooldownBy8_15_22PercentAndCombinesSafely() {
        long baseCd = 10_000L;
        assertEquals(10_000L, WeaponAbilityListener.computeCooldownMs(baseCd, ForgeEffectMath.getPulsoArcanoCooldownReduction(0)));
        assertEquals(9_200L, WeaponAbilityListener.computeCooldownMs(baseCd, ForgeEffectMath.getPulsoArcanoCooldownReduction(1)));
        assertEquals(8_500L, WeaponAbilityListener.computeCooldownMs(baseCd, ForgeEffectMath.getPulsoArcanoCooldownReduction(2)));
        assertEquals(7_800L, WeaponAbilityListener.computeCooldownMs(baseCd, ForgeEffectMath.getPulsoArcanoCooldownReduction(3)));

        // Combined with Magic 4p (15%) + Pulso Arcano III (22%) = 37%
        double combined = ForgeEffectMath.combineAbilityCooldownReduction(0.15, ForgeEffectMath.getPulsoArcanoCooldownReduction(3));
        assertEquals(0.37, combined, EPS);
        assertEquals(6_300L, WeaponAbilityListener.computeCooldownMs(baseCd, combined));
    }

    @Test
    void durabilitySaveMatches15_25_35PercentForWeaponAndTool() {
        for (ForgeEffect effect : List.of(ForgeEffect.INQUEBRANTABLE, ForgeEffect.TEMPLADO)) {
            assertFalse(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 0, 0.01));
            assertTrue(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 1, 0.149));
            assertFalse(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 1, 0.15));
            assertTrue(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 2, 0.249));
            assertFalse(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 2, 0.25));
            assertTrue(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 3, 0.349));
            assertFalse(ForgeEffectMath.shouldCancelDurabilityLoss(effect, 3, 0.35));
        }
        assertFalse(ForgeEffectMath.shouldCancelDurabilityLoss(ForgeEffect.VERDUGO, 3, 0.01));
    }

    @Test
    void espinasApuBlocksInfiniteLoopReentrancyAndIndirectHits() {
        double ratio = ForgeEffectMath.computeEspinasApuTotalRatio(List.of(3, 3, 3, 3));
        assertEquals(0.25, ratio, EPS);

        // Normal direct melee hit reflects 25% capped at 6.0 HP
        assertEquals(2.5, ForgeEffectMath.computeEspinasApuReflectDamage(10.0, ratio, true, false), EPS);
        assertEquals(6.0, ForgeEffectMath.computeEspinasApuReflectDamage(100.0, ratio, true, false), EPS);

        // Indirect hit (e.g. projectile) never reflects
        assertEquals(0.0, ForgeEffectMath.computeEspinasApuReflectDamage(10.0, ratio, false, false), EPS);

        // Reentrancy guard prevents infinite PvP loop when both players wear Espinas del Apu
        assertFalse(ForgeEffectMath.isReflectingThorns());
        ForgeEffectMath.enterThornsReflection();
        try {
            assertTrue(ForgeEffectMath.isReflectingThorns());
            assertEquals(0.0, ForgeEffectMath.computeEspinasApuReflectDamage(10.0, ratio, true, ForgeEffectMath.isReflectingThorns()), EPS);
        } finally {
            ForgeEffectMath.exitThornsReflection();
        }
        assertFalse(ForgeEffectMath.isReflectingThorns());
    }

    @Test
    void sanguinarioEnforces500MsCooldownAndPerHitHealCap() {
        long t0 = 10_000L;
        // Tier 3 = 10% of 20 dmg = 2.0 HP
        assertEquals(2.0, ForgeEffectMath.computeSanguinarioHeal(20.0, 3, 10.0, 20.0, t0, 0L), EPS);
        // Huge AoE / crit damage (100 dmg * 10% = 10 HP) is capped at 4.0 HP per hit
        assertEquals(4.0, ForgeEffectMath.computeSanguinarioHeal(100.0, 3, 10.0, 20.0, t0, 0L), EPS);
        // Within 500 ms cooldown -> 0.0 HP
        assertEquals(0.0, ForgeEffectMath.computeSanguinarioHeal(20.0, 3, 10.0, 20.0, t0 + 499L, t0), EPS);
        // At 500 ms cooldown expired -> heals again
        assertEquals(2.0, ForgeEffectMath.computeSanguinarioHeal(20.0, 3, 10.0, 20.0, t0 + 500L, t0), EPS);
        // Already at full HP -> 0.0 HP
        assertEquals(0.0, ForgeEffectMath.computeSanguinarioHeal(20.0, 3, 20.0, 20.0, t0 + 1000L, t0), EPS);
    }

    @Test
    void verdugoMatagigantesAndFiloCriticoBehaviors() {
        // Verdugo strictly < 30% HP
        assertEquals(1.00, ForgeEffectMath.computeVerdugoMultiplier(3, 6.0, 20.0), EPS); // exactly 30% -> inactive
        assertEquals(1.22, ForgeEffectMath.computeVerdugoMultiplier(3, 5.9, 20.0), EPS); // < 30% -> +22%

        // Matagigantes +6% / +12% / +18% vs bosses/minibosses
        assertTrue(ForgeEffectMath.isBossOrMinibossTags(Set.of("ctm_major_boss")));
        assertTrue(ForgeEffectMath.isBossOrMinibossTags(Set.of("ctm_mini_boss")));
        assertFalse(ForgeEffectMath.isBossOrMinibossTags(Set.of("ctm_rinconada_mob")));
        assertEquals(1.06, ForgeEffectMath.computeMatagigantesMultiplier(1, true), EPS);
        assertEquals(1.12, ForgeEffectMath.computeMatagigantesMultiplier(2, true), EPS);
        assertEquals(1.18, ForgeEffectMath.computeMatagigantesMultiplier(3, true), EPS);
        assertEquals(1.00, ForgeEffectMath.computeMatagigantesMultiplier(3, false), EPS);

        // Filo Crítico
        assertEquals(1.25, ForgeEffectMath.computeFiloCriticoMultiplier(3, 0.19), EPS);
        assertEquals(1.00, ForgeEffectMath.computeFiloCriticoMultiplier(3, 0.20), EPS);
    }

    @Test
    void alientoAndinoAndPasoLigeroAccumulateWithStrictCaps() {
        assertEquals(0.70, ForgeEffectMath.computeAlientoAndinoTotalReduction(List.of(3, 3, 3, 3)), EPS);
        assertEquals(3.0, ForgeEffectMath.applyAlientoAndinoReduction(10.0, 0.70), EPS);

        assertEquals(0.20, ForgeEffectMath.computePasoLigeroTotalSpeedBonus(List.of(3, 3, 3, 3)), EPS);
        assertEquals(0.12, ForgeEffectMath.computePasoLigeroTotalSpeedBonus(List.of(1, 1, 1, 1)), EPS);
    }

    @Test
    void vetaFertilStrictlyBlocksSilkTouchContainersAndPlayerPlacedBlocks() {
        assertTrue(ForgeEffectMath.isNaturalOreOrLog("DIAMOND_ORE", null));
        assertTrue(ForgeEffectMath.isNaturalOreOrLog("OAK_LOG", null));
        assertTrue(ForgeEffectMath.isNaturalOreOrLog(null, "ctm:cobalt_ore"));
        assertFalse(ForgeEffectMath.isNaturalOreOrLog("STRIPPED_OAK_LOG", null));
        assertFalse(ForgeEffectMath.isNaturalOreOrLog("CHEST", null));
        assertFalse(ForgeEffectMath.isNaturalOreOrLog("ANCIENT_DEBRIS", null));

        // Valid natural diamond ore without Silk Touch
        assertTrue(ForgeEffectMath.shouldDropExtraVetaFertil(3, false, false, false, true, 0.10));
        // Blocked by Silk Touch
        assertFalse(ForgeEffectMath.shouldDropExtraVetaFertil(3, true, false, false, true, 0.01));
        // Blocked on containers
        assertFalse(ForgeEffectMath.shouldDropExtraVetaFertil(3, false, true, false, true, 0.01));
        // Blocked on player-placed blocks
        assertFalse(ForgeEffectMath.shouldDropExtraVetaFertil(3, false, false, true, true, 0.01));
        // Blocked on ineligible blocks
        assertFalse(ForgeEffectMath.shouldDropExtraVetaFertil(3, false, false, false, false, 0.01));
    }

    @Test
    void impulsoRequiresChainAndEnforcesFiniteCooldown() {
        long t0 = 50_000L;
        var s1 = ForgeEffectMath.evaluateImpulsoBreak(ForgeEffectMath.ImpulsoChainState.EMPTY, 3, t0);
        assertFalse(s1.triggered());
        assertEquals(1, s1.nextState().streak());

        var s2 = ForgeEffectMath.evaluateImpulsoBreak(s1.nextState(), 3, t0 + 800L);
        assertFalse(s2.triggered());
        assertEquals(2, s2.nextState().streak());

        // 3rd break within 2.5s triggers Haste II (5s) and starts 12s cooldown
        var s3 = ForgeEffectMath.evaluateImpulsoBreak(s2.nextState(), 3, t0 + 1_600L);
        assertTrue(s3.triggered());
        assertEquals(1, s3.hasteAmplifier());
        assertEquals(100, s3.durationTicks());
        assertTrue(s3.nextState().cooldownUntilMs() > t0 + 1_600L);

        // Further breaks during cooldown cannot trigger or stack uptime
        var duringCd = ForgeEffectMath.evaluateImpulsoBreak(s3.nextState(), 3, t0 + 5_000L);
        assertFalse(duringCd.triggered());
        assertEquals(0, duringCd.nextState().streak());
    }

    @Test
    void customItemAndCategoryValidationRejectsVanillaAndMismatchedPieces() {
        assertFalse(ForgeEffectMath.isEffectActive(null, ForgeCategory.WEAPON, ForgeEffect.MATAGIGANTES, 3));
        assertFalse(ForgeEffectMath.isEffectActive("", ForgeCategory.WEAPON, ForgeEffect.MATAGIGANTES, 3));
        assertFalse(ForgeEffectMath.isEffectActive("ctm:solar_blade", ForgeCategory.WEAPON, ForgeEffect.MATAGIGANTES, 0));
        assertFalse(ForgeEffectMath.isEffectActive("ctm:solar_blade", ForgeCategory.ARMOR, ForgeEffect.MATAGIGANTES, 3));
        assertFalse(ForgeEffectMath.isEffectActive("ctm:muki_pickaxe", ForgeCategory.WEAPON, ForgeEffect.PULSO_ARCANO, 3));
        assertTrue(ForgeEffectMath.isEffectActive("ctm:solar_blade", ForgeCategory.WEAPON, ForgeEffect.PULSO_ARCANO, 3));
        assertTrue(ForgeEffectMath.isEffectActive("ctm:muki_pickaxe", ForgeCategory.TOOL, ForgeEffect.VETA_FERTIL, 2));
    }
}
