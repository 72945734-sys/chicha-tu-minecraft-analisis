package com.elfr8d.chichatuminecraft.world;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ExpansionAssetsBlockTest {

    @Test
    void condorMountAnimationStatesCoverIdleWalkFlapAndGlide() {
        assertEquals("idle", MountManager.selectMountAnimation(true, true, false, 0.0, 0.0));
        assertEquals("walk", MountManager.selectMountAnimation(true, true, false, 0.05, 0.0));
        assertEquals("flap", MountManager.selectMountAnimation(true, true, true, 0.0, 0.44));
        assertEquals("flap", MountManager.selectMountAnimation(true, false, true, 0.25, 0.44));
        assertEquals("glide", MountManager.selectMountAnimation(true, false, false, 0.20, -0.05));
    }

    @Test
    void llamaMountAnimationStatesCoverIdleWalkAndJump() {
        assertEquals("idle", MountManager.selectMountAnimation(false, true, false, 0.0, 0.0));
        assertEquals("walk", MountManager.selectMountAnimation(false, true, false, 0.12, 0.0));
        assertEquals("jump", MountManager.selectMountAnimation(false, false, true, 0.10, 0.68));
        assertEquals("jump", MountManager.selectMountAnimation(false, false, false, 0.10, 0.25));
        assertEquals("idle", MountManager.selectMountAnimation(false, false, false, 0.0, -0.08));
    }

    @Test
    void cuyNormalizeFallsBackToClassic() {
        assertEquals("cuy", ExpansionMobManager.normalizeCuyVariant(null));
        assertEquals("cuy", ExpansionMobManager.normalizeCuyVariant(""));
        assertEquals("cuy", ExpansionMobManager.normalizeCuyVariant("invalid_coat"));
        for (String v : ExpansionMobManager.CUY_VARIANTS) {
            assertEquals(v, ExpansionMobManager.normalizeCuyVariant(v));
        }
    }

    @Test
    void cuyRandomVariantRollReachesAllSixCoats() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            seen.add(ExpansionMobManager.pickRandomCuyVariant(i / 100.0));
        }
        assertEquals(Set.copyOf(ExpansionMobManager.CUY_VARIANTS), seen);
        assertEquals("cuy", ExpansionMobManager.pickRandomCuyVariant(-5.0));
        assertEquals("cuy_manchado", ExpansionMobManager.pickRandomCuyVariant(2.0));
    }

    @Test
    void cuyBreedingRespectsMotherFatherAndMutationRatios() {
        assertEquals("cuy_tricolor", ExpansionMobManager.pickBredCuyVariant("cuy_tricolor", "cuy_negro", 0.10, 0.99));
        assertEquals("cuy_negro", ExpansionMobManager.pickBredCuyVariant("cuy_tricolor", "cuy_negro", 0.55, 0.99));
        assertEquals("cuy_blanco", ExpansionMobManager.pickBredCuyVariant("cuy_tricolor", "cuy_negro", 0.90, 0.50));
        assertEquals("cuy", ExpansionMobManager.pickBredCuyVariant(null, "unknown", 0.10, 0.50));
    }

    @Test
    void cuyVariantIdRecognizesOnlyTheSixRealCoats() {
        for (String v : ExpansionMobManager.CUY_VARIANTS) {
            assertTrue(ExpansionMobManager.isCuyVariantId(v));
            assertTrue(ExpansionMobManager.isCuyVariantId(v.toUpperCase()));
        }
        assertFalse(ExpansionMobManager.isCuyVariantId(null));
        assertFalse(ExpansionMobManager.isCuyVariantId(""));
        assertFalse(ExpansionMobManager.isCuyVariantId("puma_andino"));
        assertFalse(ExpansionMobManager.isCuyVariantId("cuy_dorado"));
    }
}
