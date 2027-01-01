package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.combat.ManaManager;
import com.elfr8d.chichatuminecraft.combat.PvpDuelManager;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.SorcerySynergyMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.sorcery.db.SorceryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Phase 4 (Sorcery rework, rune recovery,
 * rank-scaled PvP balance, duels, per-category cooldowns, wand-switch penalty,
 * elemental synergies, Spellsword, utility runes & permanent Mana Crystals).
 */
class Phase4SorceryReworkTest {

    @Test
    void scrollExtractionRulesBlockSealedCopiesAndPartialCharges() {
        assertEquals(SorceryMath.ScrollExtractResult.OK,
            SorceryMath.validateScrollExtraction(false, false, 12, 12));
        assertEquals(SorceryMath.ScrollExtractResult.DENIED_SEALED,
            SorceryMath.validateScrollExtraction(true, false, 12, 12));
        assertEquals(SorceryMath.ScrollExtractResult.DENIED_COPY,
            SorceryMath.validateScrollExtraction(false, true, 12, 12));
        assertEquals(SorceryMath.ScrollExtractResult.DENIED_PARTIAL_CHARGES,
            SorceryMath.validateScrollExtraction(false, false, 11, 12));
        assertEquals(SorceryMath.ScrollExtractResult.DENIED_EMPTY,
            SorceryMath.validateScrollExtraction(false, false, 0, 12));
    }

    @Test
    void balancedPvpDamageUsesFixed45OpenWorldAndFull100DuelWithoutCaps() {
        // Mundo libre: 45% fijo sin cap ni factor de rango
        double n5VsN0 = SorceryMath.computeBalancedPvpDamage(40.0, 0.0, 5, 0, false, 0.0, 0.0, 0.0);
        double n5VsN5 = SorceryMath.computeBalancedPvpDamage(40.0, 0.0, 5, 5, false, 0.0, 0.0, 0.0);
        double freeHigh = SorceryMath.computeBalancedPvpDamage(240.0, 0.0, 5, 0, false, 0.0, 0.0, 0.0);
        assertEquals(18.0, n5VsN0, 1e-6); // 40 * 0.45
        assertEquals(18.0, n5VsN5, 1e-6); // 40 * 0.45
        assertEquals(108.0, freeHigh, 1e-6); // 240 * 0.45 (sin cap)

        // Duelo / arena: 100% puro sin cap ni factor de rango
        double duel40 = SorceryMath.computeBalancedPvpDamage(40.0, 0.0, 0, 5, true, 0.0, 0.0, 0.0);
        double duel120 = SorceryMath.computeBalancedPvpDamage(120.0, 0.0, 5, 5, true, 0.0, 0.0, 0.0);
        double duel240 = SorceryMath.computeBalancedPvpDamage(240.0, 0.0, 5, 5, true, 0.0, 0.0, 0.0);
        assertEquals(40.0, duel40, 1e-6);
        assertEquals(120.0, duel120, 1e-6);
        assertEquals(240.0, duel240, 1e-6);

        // Resistencia Mágica de Trims (48%) + Resistencia Elemental (45%) siguen aplicando
        double mitigated = SorceryMath.computeBalancedPvpDamage(40.0, 0.0, 5, 5, true, 0.48, 0.45, 0.0);
        assertEquals(11.44, mitigated, 0.01); // 40 * 0.52 * 0.55 = 11.44

        // Corrosión Arcana reduce 15% de resistencia
        double corroded = SorceryMath.computeBalancedPvpDamage(40.0, 0.0, 5, 5, true, 0.48, 0.45,
            SorcerySynergyMath.CORROSION_RESIST_PENALTY);
        assertTrue(corroded > mitigated, "Corrosion must increase damage taken");
    }

    @Test
    void categoryCooldownsAndWandSwitchPenaltyWorkAsSpecified() {
        long utilCd = SorceryMath.computeCategoryCooldownMs(10, 2, 0, 0, SorceryMath.SpellCooldownCategory.UTILITY, false);
        long tpCd = SorceryMath.computeCategoryCooldownMs(2, 1, 0, 0, SorceryMath.SpellCooldownCategory.UTILITY, true);
        long ctrlCd = SorceryMath.computeCategoryCooldownMs(10, 2, 0, 0, SorceryMath.SpellCooldownCategory.CONTROL, false);
        long offCd = SorceryMath.computeCategoryCooldownMs(10, 2, 0, 0, SorceryMath.SpellCooldownCategory.OFFENSIVE, false);

        assertTrue(utilCd < ctrlCd && ctrlCd < offCd, "Expected utility < control < offensive cooldown");
        assertTrue(tpCd >= SorceryMath.TELEPORT_MIN_COOLDOWN_MS, "Teleport must enforce minimum floor");

        assertEquals(1.00, SorceryMath.computeWandSwitchManaMultiplier(0), 1e-6);
        assertEquals(1.25, SorceryMath.computeWandSwitchManaMultiplier(1), 1e-6);
        assertEquals(1.50, SorceryMath.computeWandSwitchManaMultiplier(2), 1e-6);
        assertEquals(1.75, SorceryMath.computeWandSwitchManaMultiplier(3), 1e-6);
        assertEquals(1.75, SorceryMath.computeWandSwitchManaMultiplier(99), 1e-6);
    }

    @Test
    void allSevenElementalSynergiesResolveSymmetrically() {
        var f = SorcerySynergyMath.ElementTag.FIRE;
        var w = SorcerySynergyMath.ElementTag.WATER;
        var i = SorcerySynergyMath.ElementTag.ICE;
        var l = SorcerySynergyMath.ElementTag.LIGHTNING;
        var p = SorcerySynergyMath.ElementTag.POISON;
        var a = SorcerySynergyMath.ElementTag.ARCANE;

        assertEquals(SorcerySynergyMath.ReactionType.OVERLOAD, SorcerySynergyMath.resolveReaction(f, l));
        assertEquals(SorcerySynergyMath.ReactionType.OVERLOAD, SorcerySynergyMath.resolveReaction(l, f));
        assertEquals(SorcerySynergyMath.ReactionType.ELECTROCUTION, SorcerySynergyMath.resolveReaction(w, l));
        assertEquals(SorcerySynergyMath.ReactionType.ELECTROCUTION, SorcerySynergyMath.resolveReaction(l, w));
        assertEquals(SorcerySynergyMath.ReactionType.VAPORIZE, SorcerySynergyMath.resolveReaction(f, w));
        assertEquals(SorcerySynergyMath.ReactionType.VAPORIZE, SorcerySynergyMath.resolveReaction(w, f));
        assertEquals(SorcerySynergyMath.ReactionType.THERMAL_SHOCK, SorcerySynergyMath.resolveReaction(f, i));
        assertEquals(SorcerySynergyMath.ReactionType.THERMAL_SHOCK, SorcerySynergyMath.resolveReaction(i, f));
        assertEquals(SorcerySynergyMath.ReactionType.DEEP_FREEZE, SorcerySynergyMath.resolveReaction(i, w));
        assertEquals(SorcerySynergyMath.ReactionType.DEEP_FREEZE, SorcerySynergyMath.resolveReaction(w, i));
        assertEquals(SorcerySynergyMath.ReactionType.TOXIC_COMBUSTION, SorcerySynergyMath.resolveReaction(p, f));
        assertEquals(SorcerySynergyMath.ReactionType.TOXIC_COMBUSTION, SorcerySynergyMath.resolveReaction(f, p));
        assertEquals(SorcerySynergyMath.ReactionType.ARCANE_CORROSION, SorcerySynergyMath.resolveReaction(p, a));
        assertEquals(SorcerySynergyMath.ReactionType.ARCANE_CORROSION, SorcerySynergyMath.resolveReaction(a, p));
        assertNull(SorcerySynergyMath.resolveReaction(f, f));
        assertNull(SorcerySynergyMath.resolveReaction(null, f));

        assertEquals(w, SorcerySynergyMath.tagForRune(RuneType.DANO_AGUA, "", ""));
        assertEquals(w, SorcerySynergyMath.tagForRune(RuneType.ESTADO, "mojar", ""));
        assertEquals(p, SorcerySynergyMath.tagForRune(RuneType.ESTADO, "veneno", ""));
        assertEquals(w, SorcerySynergyMath.tagForRune(RuneType.EXPLOSION, "3.5", "agua"));
    }

    @Test
    void spellswordAndUtilityRunesCompileAndRespectSafetyRules() {
        var lim = new SorceryCompiler.CompileLimits(8, 24, 1, false, true);
        var rcRes = SorceryCompiler.compile(
            List.of(new RuneInstruction(RuneType.TAJO_ARCANO, 2, "cruz", "9")),
            SpellMode.IMBUE_TRIGGER, 0, SpellMode.ImbueTrigger.ON_RIGHT_CLICK, lim
        );
        assertTrue(rcRes.ok(), () -> "Expected ok, got " + rcRes.errorMessage());
        assertEquals(SorceryMath.SpellCooldownCategory.OFFENSIVE, rcRes.program().cooldownCategory());

        SpellProgram rt = SpellProgram.deserialize(rcRes.program().serialize(), lim);
        assertNotNull(rt);
        assertEquals(SpellMode.ImbueTrigger.ON_RIGHT_CLICK, rt.imbueTrigger());

        assertTrue(SorceryMath.computeSpellswordBaseDamage(12.0) > SorceryMath.computeSpellswordBaseDamage(7.0));
        assertTrue(RuneType.APOYO.param1Values().contains("saturar"));
        assertTrue(RuneType.ALTERAR_BLOQUE.param1Values().contains("minar_3x3"));
        assertTrue(RuneType.ALTERAR_BLOQUE.param1Values().contains("eficiencia"));
        assertTrue(RuneType.ESTADO.param1Values().contains("mojar"));

        assertTrue(SorceryMath.isSafe3x3MineableBlockName("DEEPSLATE_IRON_ORE", false));
        assertTrue(SorceryMath.isSafe3x3MineableBlockName("STONE", false));
        assertFalse(SorceryMath.isSafe3x3MineableBlockName("OBSIDIAN", false));
        assertFalse(SorceryMath.isSafe3x3MineableBlockName("BEDROCK", false));
        assertFalse(SorceryMath.isSafe3x3MineableBlockName("CHEST", false));
        assertFalse(SorceryMath.isSafe3x3MineableBlockName("STONE", true));

        assertEquals(8, SorceryMath.compute3x3NeighborOffsets(0, 1, 0).size());
        assertEquals(8, SorceryMath.compute3x3NeighborOffsets(1, 0, 0).size());
        assertEquals(8, SorceryMath.compute3x3NeighborOffsets(0, 0, 1).size());
    }

    @Test
    void manaProgressionRankScalingCrystalsAndDuelArenaPersistSafely(@TempDir Path tmp) throws Exception {
        // Rank bonus scaling N0..N5
        assertEquals(0, ManaManager.rankMaxManaBonusForLevel(0));
        assertEquals(10, ManaManager.rankMaxManaBonusForLevel(1));
        assertEquals(80, ManaManager.rankMaxManaBonusForLevel(5));
        assertEquals(2.2, ManaManager.rankRegenBonusForLevel(5), 1e-6);

        // Crystal caps
        assertEquals(100.0, ManaManager.crystalMaxManaBonus(5), 1e-6);
        assertEquals(100.0, ManaManager.crystalMaxManaBonus(99), 1e-6);
        assertEquals(2.5, ManaManager.crystalRegenBonus(5), 1e-6);
        assertNotNull(SorceryRecipeCatalog.byId("pot_mana_crystal_core"));

        // Overloaded computeMaxMana & computeRegenPerSec preserve compatibility
        assertEquals(720.0, ManaManager.computeMaxMana(40.0, 10, 150.0, 120.0, 80.0, 0.0, 120.0, 100.0), 1e-6);
        assertEquals(26.7, ManaManager.computeRegenPerSec(2.0, 0.0, 6.0, 5.0, 3.0, 2.0, 0.0, 0.0, 2.2, 2.5), 1e-6);

        // Duel arena bounds
        assertTrue(PvpDuelManager.isWithinArena(30.0, 0.0, 30.0, 48.0));
        assertFalse(PvpDuelManager.isWithinArena(40.0, 0.0, 40.0, 48.0));

        // SQLite crystal persistence & 5-crystal cap
        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("Phase4Test"));
        db.init();
        try {
            SorceryRepository repo = new SorceryRepository(db, Logger.getLogger("Phase4Test"));
            UUID u = UUID.randomUUID();
            assertEquals(0, repo.getManaCrystalCount(u));
            for (int i = 1; i <= 5; i++) {
                assertEquals(i, repo.tryConsumeManaCrystal(u, SorceryMath.MAX_MANA_CRYSTAL_CORES));
            }
            assertEquals(-1, repo.tryConsumeManaCrystal(u, SorceryMath.MAX_MANA_CRYSTAL_CORES));
            assertEquals(5, repo.getManaCrystalCount(u));
        } finally {
            db.close();
        }
    }
}
