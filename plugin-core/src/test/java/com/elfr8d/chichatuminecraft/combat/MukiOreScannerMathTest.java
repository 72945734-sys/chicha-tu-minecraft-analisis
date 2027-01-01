package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.combat.MukiOreScannerMath.BlockOffset;
import com.elfr8d.chichatuminecraft.combat.MukiOreScannerMath.OreHit;
import com.elfr8d.chichatuminecraft.combat.MukiOreScannerMath.OreTarget;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MukiOreScannerMathTest {

    @Test
    void targetCycleAndParsingFollowDefinedOrder() {
        OreTarget cur = OreTarget.ALL;
        List<OreTarget> seen = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            seen.add(cur);
            cur = OreTarget.nextTarget(cur);
        }
        assertEquals(List.of(
            OreTarget.ALL,
            OreTarget.IRIDIUM,
            OreTarget.OSMIUM,
            OreTarget.TUNGSTEN,
            OreTarget.TITANIUM,
            OreTarget.COBALT,
            OreTarget.DIAMOND,
            OreTarget.ANCIENT_DEBRIS
        ), seen);
        assertEquals(OreTarget.ALL, cur);
        assertEquals(OreTarget.IRIDIUM, OreTarget.nextTarget(null));

        assertEquals(OreTarget.IRIDIUM, OreTarget.parseTarget("IRIDIUM"));
        assertEquals(OreTarget.ANCIENT_DEBRIS, OreTarget.parseTarget("ancient_debris"));
        assertEquals(OreTarget.ALL, OreTarget.parseTarget(null));
        assertEquals(OreTarget.ALL, OreTarget.parseTarget(""));
        assertEquals(OreTarget.ALL, OreTarget.parseTarget("unknown_ore"));
    }

    @Test
    void resolveOreTypeAndFilterSupportCustomAndVanillaOres() {
        assertEquals(OreTarget.IRIDIUM, MukiOreScannerMath.resolveOreType("ctm:iridium_ore", "NOTE_BLOCK"));
        assertEquals(OreTarget.OSMIUM, MukiOreScannerMath.resolveOreType("ctm:osmium_ore", "NOTE_BLOCK"));
        assertEquals(OreTarget.TUNGSTEN, MukiOreScannerMath.resolveOreType("ctm:tungsten_ore", "STONE"));
        assertEquals(OreTarget.TITANIUM, MukiOreScannerMath.resolveOreType("ctm:titanium_ore", "STONE"));
        assertEquals(OreTarget.COBALT, MukiOreScannerMath.resolveOreType("ctm:cobalt_ore", "DEEPSLATE"));
        assertNull(MukiOreScannerMath.resolveOreType("ctm:cobalt_block", "NOTE_BLOCK"));

        assertEquals(OreTarget.DIAMOND, MukiOreScannerMath.resolveOreType(null, "DIAMOND_ORE"));
        assertEquals(OreTarget.DIAMOND, MukiOreScannerMath.resolveOreType(null, "deepslate_diamond_ore"));
        assertEquals(OreTarget.ANCIENT_DEBRIS, MukiOreScannerMath.resolveOreType(null, "ANCIENT_DEBRIS"));
        assertNull(MukiOreScannerMath.resolveOreType(null, "STONE"));
        assertNull(MukiOreScannerMath.resolveOreType(null, "NOTE_BLOCK"));

        assertTrue(MukiOreScannerMath.matchesFilter(OreTarget.ALL, OreTarget.IRIDIUM));
        assertTrue(MukiOreScannerMath.matchesFilter(null, OreTarget.DIAMOND));
        assertTrue(MukiOreScannerMath.matchesFilter(OreTarget.IRIDIUM, OreTarget.IRIDIUM));
        assertFalse(MukiOreScannerMath.matchesFilter(OreTarget.IRIDIUM, OreTarget.OSMIUM));
        assertFalse(MukiOreScannerMath.matchesFilter(OreTarget.ALL, null));
    }

    @Test
    void fastSkipDoesNotSkipCraftEngineBackingBlocks() {
        assertTrue(MukiOreScannerMath.isFastSkipVanillaMaterial("AIR"));
        assertTrue(MukiOreScannerMath.isFastSkipVanillaMaterial("CAVE_AIR"));
        assertTrue(MukiOreScannerMath.isFastSkipVanillaMaterial("WATER"));
        assertTrue(MukiOreScannerMath.isFastSkipVanillaMaterial("LAVA"));
        assertTrue(MukiOreScannerMath.isFastSkipVanillaMaterial("BEDROCK"));
        assertTrue(MukiOreScannerMath.isFastSkipVanillaMaterial(null));

        assertFalse(MukiOreScannerMath.isFastSkipVanillaMaterial("NOTE_BLOCK"));
        assertFalse(MukiOreScannerMath.isFastSkipVanillaMaterial("STONE"));
        assertFalse(MukiOreScannerMath.isFastSkipVanillaMaterial("DEEPSLATE"));
        assertFalse(MukiOreScannerMath.isFastSkipVanillaMaterial("DIAMOND_ORE"));
        assertFalse(MukiOreScannerMath.isFastSkipVanillaMaterial("ANCIENT_DEBRIS"));
    }

    @Test
    void sphericalShellsCoverRadius12InFourSortedNonOverlappingLayers() {
        List<List<BlockOffset>> shells = MukiOreScannerMath.buildSphericalShells(12, 4);
        assertEquals(4, shells.size());

        int[] minExpected = {0, 10, 37, 82};
        int[] maxExpected = {9, 36, 81, 144};
        Set<String> seen = new HashSet<>();

        for (int s = 0; s < 4; s++) {
            List<BlockOffset> shell = shells.get(s);
            assertFalse(shell.isEmpty(), "Shell " + s + " should not be empty");
            int prevDistSq = -1;
            for (BlockOffset off : shell) {
                int computed = off.dx() * off.dx() + off.dy() * off.dy() + off.dz() * off.dz();
                assertEquals(computed, off.distSq());
                assertTrue(off.distSq() >= minExpected[s] && off.distSq() <= maxExpected[s],
                    "Unexpected distSq " + off.distSq() + " in shell " + s);
                assertTrue(off.distSq() >= prevDistSq, "Shell " + s + " must be sorted ascending");
                prevDistSq = off.distSq();
                assertTrue(seen.add(off.dx() + "," + off.dy() + "," + off.dz()), "Duplicate offset found");
            }
        }
        // Standard lattice sphere volume for radius 12 is ~7153 points
        assertTrue(seen.size() > 7000 && seen.size() < 7500, "Unexpected sphere volume: " + seen.size());
    }

    @Test
    void selectClosestCapsAtLimitSortedByDistance() {
        List<OreHit> hits = new ArrayList<>();
        for (int i = 25; i >= 1; i--) {
            hits.add(new OreHit(i, 0, 0, i * i, OreTarget.IRIDIUM));
        }
        List<OreHit> selected = MukiOreScannerMath.selectClosest(hits, MukiOreScannerMath.MAX_HIGHLIGHTS);
        assertEquals(16, selected.size());
        assertEquals(1.0, selected.get(0).distSq());
        assertEquals(256.0, selected.get(15).distSq());
        assertTrue(MukiOreScannerMath.selectClosest(List.of(), 16).isEmpty());
    }

    @Test
    void formatDirectionHintCoversCardinalsAndVertical() {
        assertEquals("Norte", MukiOreScannerMath.formatDirectionHint(0, 0, -5));
        assertEquals("Noreste", MukiOreScannerMath.formatDirectionHint(4, 0, -4));
        assertEquals("Este", MukiOreScannerMath.formatDirectionHint(5, 0, 0));
        assertEquals("Sureste", MukiOreScannerMath.formatDirectionHint(4, 0, 4));
        assertEquals("Sur", MukiOreScannerMath.formatDirectionHint(0, 0, 5));
        assertEquals("Suroeste", MukiOreScannerMath.formatDirectionHint(-4, 0, 4));
        assertEquals("Oeste", MukiOreScannerMath.formatDirectionHint(-5, 0, 0));
        assertEquals("Noroeste", MukiOreScannerMath.formatDirectionHint(-4, 0, -4));

        assertEquals("Abajo · Noreste", MukiOreScannerMath.formatDirectionHint(4, -3, -4));
        assertEquals("Arriba · Sur", MukiOreScannerMath.formatDirectionHint(0, 3, 5));
        assertEquals("Justo abajo", MukiOreScannerMath.formatDirectionHint(0.5, -4, 0.5));
        assertEquals("Justo arriba", MukiOreScannerMath.formatDirectionHint(0, 2.5, -0.5));
        assertEquals("Muy cerca", MukiOreScannerMath.formatDirectionHint(0.5, 0.5, 0.5));
    }

    @Test
    void refundMathReturnsHalfWithSafeBounds() {
        assertEquals(10.0, MukiOreScannerMath.computeRefundedMana(20.0));
        assertEquals(7.5, MukiOreScannerMath.computeRefundedMana(15.0));
        assertEquals(0.0, MukiOreScannerMath.computeRefundedMana(-5.0));

        assertEquals(7500L, MukiOreScannerMath.computeRefundedCooldownMs(15_000L));
        assertEquals(6000L, MukiOreScannerMath.computeRefundedCooldownMs(12_000L));
        assertEquals(1000L, MukiOreScannerMath.computeRefundedCooldownMs(500L));
        assertEquals(1000L, MukiOreScannerMath.computeRefundedCooldownMs(0L));
    }
}
