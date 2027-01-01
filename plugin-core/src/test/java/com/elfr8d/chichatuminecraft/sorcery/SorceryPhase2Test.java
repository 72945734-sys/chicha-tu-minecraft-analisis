package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.sorcery.core.AltarRitualCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryClassicSpells;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Sorcery Phase 2:
 * - SorceryElement bonuses, resistance cap, mana seals and rune matching
 * - AltarRitualCatalog integrity and exact matching (Echo Core, Staves, Grimoires, T4/T5 Runes, Essences/Seals)
 * - SorceryClassicSpells migration defaults for cobalt_staff and amaru_staff
 */
class SorceryPhase2Test {

    @Test
    void sorceryElementMathScalesMonotonicallyAndRespectsCaps() {
        assertEquals(6, SorceryElement.values().length);
        for (SorceryElement el : SorceryElement.values()) {
            assertEquals(el, SorceryElement.fromEssenceId(el.essenceItemId()));
            assertEquals(el, SorceryElement.fromName(el.name()));
        }
        assertTrue(SorceryElement.FIRE.matchesRune(RuneType.DANO_FUEGO));
        assertTrue(SorceryElement.FIRE.matchesRune(RuneType.EXPLOSION));
        assertFalse(SorceryElement.FIRE.matchesRune(RuneType.DANO_HIELO));
        assertTrue(SorceryElement.ICE.matchesRune(RuneType.DANO_HIELO));
        assertTrue(SorceryElement.ICE.matchesRune(RuneType.DANO_AGUA));
        assertTrue(SorceryElement.LIGHTNING.matchesRune(RuneType.DANO_RAYO));
        assertTrue(SorceryElement.LIFE.matchesRune(RuneType.APOYO));
        assertTrue(SorceryElement.GRAVITY.matchesRune(RuneType.IMPULSAR));
        assertTrue(SorceryElement.GRAVITY.matchesRune(RuneType.TAJO_ARCANO));
        assertTrue(SorceryElement.UMBRA.matchesRune(RuneType.DANO_ARCANO));

        for (int t = 1; t < 5; t++) {
            assertTrue(SorceryElement.staffDamageBonus(t) < SorceryElement.staffDamageBonus(t + 1));
            assertTrue(SorceryElement.staffCostReduction(t) < SorceryElement.staffCostReduction(t + 1));
            assertTrue(SorceryElement.weaponFlatPveBonus(t) < SorceryElement.weaponFlatPveBonus(t + 1));
            assertTrue(SorceryElement.weaponFlatPvpBonus(t) < SorceryElement.weaponFlatPvpBonus(t + 1));
            assertTrue(SorceryElement.armorResistanceRatio(t) < SorceryElement.armorResistanceRatio(t + 1));
            assertTrue(SorceryElement.manaSealMaxBonus(t) < SorceryElement.manaSealMaxBonus(t + 1));
            assertTrue(SorceryElement.manaSealRegenBonus(t) < SorceryElement.manaSealRegenBonus(t + 1));
        }
        assertEquals(0.45, SorceryElement.MAX_ARMOR_ELEMENT_RESISTANCE, 1e-9);
    }

    @Test
    void altarRitualCatalogHasValidNonConflictingExactMatches() {
        var all = AltarRitualCatalog.all();
        // 1 Echo Core + 5 Staves + 3 Grimoires + 64 T4/T5 Runes + 12 T4/T5 Essences + 2 T4/T5 Mana Seals = 87
        assertEquals(87, all.size());

        for (var r : all) {
            assertNotNull(AltarRitualCatalog.byId(r.id()));
            assertFalse(r.inputs().isEmpty(), r.id());
            assertTrue(r.minSorcererLevel() >= 1 && r.minSorcererLevel() <= 10, r.id());
            assertTrue(r.xpReward() > 0.0, r.id());

            Map<String, Integer> placed = new LinkedHashMap<>();
            for (var in : r.inputs()) {
                assertTrue(in.amount() >= 1, r.id());
                String key = in.requiredTier() > 0 ? (in.itemId() + "#T" + in.requiredTier()) : in.itemId();
                placed.merge(key, in.amount(), Integer::sum);
            }
            var matched = AltarRitualCatalog.matchExact(placed);
            assertNotNull(matched, "Ritual did not match its own exact inputs: " + r.id());
            assertEquals(r.id(), matched.id(), "Input collision between rituals: " + r.id() + " vs " + matched.id());
        }

        // Extra unknown item must NOT match
        Map<String, Integer> echoWithExtra = Map.of(
            "minecraft:echo_shard", 2,
            "minecraft:ender_eye", 1,
            "ctm:osmium_ingot", 2,
            SorceryRecipeCatalog.MEMORY_PRISM, 1,
            "minecraft:dirt", 1
        );
        assertNull(AltarRitualCatalog.matchExact(echoWithExtra));
    }

    @Test
    void classicStaffDefaultSpellsCompileAndSerializeRoundTrip() {
        SpellProgram cobalt = SorceryClassicSpells.defaultForStaff("ctm:cobalt_staff");
        SpellProgram amaru = SorceryClassicSpells.defaultForStaff("ctm:amaru_staff");
        assertNotNull(cobalt);
        assertNotNull(amaru);
        assertNull(SorceryClassicSpells.defaultForStaff("ctm:algarrobo_wand"));

        assertEquals(3, cobalt.maxTier());
        assertEquals(5, amaru.maxTier());
        assertTrue(amaru.estimatedPveDamage() > cobalt.estimatedPveDamage());

        var lim = SorceryCompiler.CompileLimits.unlimitedForDeserialization();
        SpellProgram cobaltRt = SpellProgram.deserialize(cobalt.serialize(), lim);
        SpellProgram amaruRt = SpellProgram.deserialize(amaru.serialize(), lim);
        assertNotNull(cobaltRt);
        assertNotNull(amaruRt);
        assertEquals(cobalt.programHash(), cobaltRt.programHash());
        assertEquals(amaru.programHash(), amaruRt.programHash());
    }
}
