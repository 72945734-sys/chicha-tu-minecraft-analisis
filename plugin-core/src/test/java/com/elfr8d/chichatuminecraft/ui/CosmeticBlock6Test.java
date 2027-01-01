package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.economy.RankAccessRules;
import com.elfr8d.chichatuminecraft.ui.CosmeticParticleGeometry.ParticlePoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CosmeticBlock6Test {

    @Test
    void wingsRotateWithYawAndStaySymmetric() {
        float[] testYaws = {0.0f, 37.5f, 90.0f, 145.0f, 180.0f, -90.0f};
        for (float yaw : testYaws) {
            List<ParticlePoint> fire = CosmeticParticleGeometry.fireWings(yaw, 0.4, 1);
            List<ParticlePoint> vampire = CosmeticParticleGeometry.vampireWings(yaw, 0.4, 1);

            assertFalse(fire.isEmpty());
            assertFalse(vampire.isEmpty());
            assertEquals(0, fire.size() % 2);
            assertEquals(0, vampire.size() % 2);

            assertWingSymmetry(fire, yaw);
            assertWingSymmetry(vampire, yaw);
        }

        // Cardinal orientation checks: behind player's back
        for (ParticlePoint pt : CosmeticParticleGeometry.fireWings(0.0f, 0.0, 1)) {
            assertTrue(pt.dz() < 0.0, "At yaw=0 (facing +Z), wings must be behind back (-Z)");
        }
        for (ParticlePoint pt : CosmeticParticleGeometry.fireWings(90.0f, 0.0, 1)) {
            assertTrue(pt.dx() > 0.0, "At yaw=90 (facing -X), wings must be behind back (+X)");
        }
        for (ParticlePoint pt : CosmeticParticleGeometry.fireWings(180.0f, 0.0, 1)) {
            assertTrue(pt.dz() > 0.0, "At yaw=180 (facing -Z), wings must be behind back (+Z)");
        }
        for (ParticlePoint pt : CosmeticParticleGeometry.fireWings(-90.0f, 0.0, 1)) {
            assertTrue(pt.dx() < 0.0, "At yaw=-90 (facing +X), wings must be behind back (-X)");
        }
    }

    private static void assertWingSymmetry(List<ParticlePoint> pts, float yawDeg) {
        double rad = Math.toRadians(yawDeg);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        double rx = -Math.cos(rad);
        double rz = -Math.sin(rad);

        for (int i = 0; i < pts.size(); i += 2) {
            ParticlePoint a = pts.get(i);
            ParticlePoint b = pts.get(i + 1);
            assertEquals(a.dy(), b.dy(), 1e-6);
            assertEquals(a.channel(), b.channel());

            double aRight = a.dx() * rx + a.dz() * rz;
            double bRight = b.dx() * rx + b.dz() * rz;
            assertEquals(aRight, -bRight, 1e-6, "Symmetric wing pair must have opposite lateral offsets");
            assertTrue(Math.abs(aRight) > 0.1, "Wing points must extend laterally");

            double aForward = a.dx() * fx + a.dz() * fz;
            double bForward = b.dx() * fx + b.dz() * fz;
            assertEquals(aForward, bForward, 1e-6, "Symmetric wing pair must share same back offset");
            assertTrue(aForward < 0.0, "Wings must sit behind the player's back");
        }
    }

    @Test
    void runicCircleLiesFlatOnXzGroundPlaneAndCoversAllQuadrants() {
        List<ParticlePoint> runic = CosmeticParticleGeometry.runicCircle(0.75, 1);
        assertTrue(runic.size() >= 40);

        boolean hasPosX = false, hasNegX = false, hasPosZ = false, hasNegZ = false;
        for (ParticlePoint pt : runic) {
            assertEquals(CosmeticParticleGeometry.RUNIC_GROUND_Y, pt.dy(), 1e-6,
                "Runic circle must remain strictly on ground XZ plane");
            double r = Math.hypot(pt.dx(), pt.dz());
            assertTrue(r >= 0.50 && r <= 1.40, "Unexpected runic radius: " + r);
            if (pt.dx() > 0.2) hasPosX = true;
            if (pt.dx() < -0.2) hasNegX = true;
            if (pt.dz() > 0.2) hasPosZ = true;
            if (pt.dz() < -0.2) hasNegZ = true;
        }
        assertTrue(hasPosX && hasNegX && hasPosZ && hasNegZ, "Runic circle must cover all 4 XZ quadrants");

        List<ParticlePoint> halo = CosmeticParticleGeometry.angelHalo(0.0, 1);
        assertTrue(halo.stream().allMatch(pt -> pt.dy() > 2.0));

        List<ParticlePoint> spiral = CosmeticParticleGeometry.spiralAura(0.0, 1);
        double minY = spiral.stream().mapToDouble(ParticlePoint::dy).min().orElse(0);
        double maxY = spiral.stream().mapToDouble(ParticlePoint::dy).max().orElse(0);
        assertTrue(minY < 0.3 && maxY > 1.7);
    }

    @Test
    void adaptiveStrideReducesDensityOnHigherHorizontalSpeed() {
        assertEquals(0.0, CosmeticParticleGeometry.computeHorizontalSpeedPerSec(0.0, 0.0, 0.15), 1e-6);
        assertEquals(6.0, CosmeticParticleGeometry.computeHorizontalSpeedPerSec(0.9, 0.0, 0.15), 1e-6);

        int idleStride = CosmeticParticleGeometry.computeAdaptiveStride(0.0);
        int slowWalkStride = CosmeticParticleGeometry.computeAdaptiveStride(1.8);
        int walkStride = CosmeticParticleGeometry.computeAdaptiveStride(4.3);
        int sprintStride = CosmeticParticleGeometry.computeAdaptiveStride(5.6);
        int fastStride = CosmeticParticleGeometry.computeAdaptiveStride(10.5);

        assertEquals(1, idleStride);
        assertEquals(1, slowWalkStride);
        assertEquals(2, walkStride);
        assertEquals(3, sprintStride);
        assertEquals(4, fastStride);

        int n1 = CosmeticParticleGeometry.fireWings(0f, 0.0, idleStride).size();
        int n2 = CosmeticParticleGeometry.fireWings(0f, 0.0, walkStride).size();
        int n3 = CosmeticParticleGeometry.fireWings(0f, 0.0, sprintStride).size();
        int n4 = CosmeticParticleGeometry.fireWings(0f, 0.0, fastStride).size();
        assertTrue(n1 > n2 && n2 > n3 && n3 > n4, "Wing particle count must strictly decrease as stride increases");
        assertWingSymmetry(CosmeticParticleGeometry.fireWings(45f, 0.2, sprintStride), 45f);

        int r1 = CosmeticParticleGeometry.runicCircle(0.0, idleStride).size();
        int r3 = CosmeticParticleGeometry.runicCircle(0.0, sprintStride).size();
        assertTrue(r1 > r3 && r3 > 0);
    }

    @Test
    void hybridPurchaseRequiresBothNobleRankAndSoles() {
        // High soles, insufficient rank -> RANK_TOO_LOW
        var lowRank = RankAccessRules.evaluateCosmeticPurchase(
            false, 2, false, 5, false, 0, 50_000.0, 25_000.0, false);
        assertFalse(lowRank.allowed());
        assertEquals(RankAccessRules.CosmeticPurchaseDenial.RANK_TOO_LOW, lowRank.denial());

        // Sufficient rank, insufficient soles -> INSUFFICIENT_SOLES
        var lowSoles = RankAccessRules.evaluateCosmeticPurchase(
            false, 5, false, 5, false, 0, 10_000.0, 25_000.0, false);
        assertFalse(lowSoles.allowed());
        assertEquals(RankAccessRules.CosmeticPurchaseDenial.INSUFFICIENT_SOLES, lowSoles.denial());
        assertEquals(15_000.0, lowSoles.missingSoles(), 1e-6);

        // Boss kill required check
        var noBoss = RankAccessRules.evaluateCosmeticPurchase(
            false, 2, false, 2, true, 0, 15_000.0, 8_500.0, false);
        assertFalse(noBoss.allowed());
        assertEquals(RankAccessRules.CosmeticPurchaseDenial.BOSS_KILL_REQUIRED, noBoss.denial());

        // Already owned check
        var owned = RankAccessRules.evaluateCosmeticPurchase(
            true, 5, false, 5, false, 3, 50_000.0, 25_000.0, false);
        assertFalse(owned.allowed());
        assertEquals(RankAccessRules.CosmeticPurchaseDenial.ALREADY_OWNED, owned.denial());

        // Both noble rank (via DB or LuckPerms perm) and soles met -> allowed
        var okDb = RankAccessRules.evaluateCosmeticPurchase(
            false, 4, false, 4, false, 0, 22_000.0, 22_000.0, false);
        assertTrue(okDb.allowed());
        assertEquals(RankAccessRules.CosmeticPurchaseDenial.NONE, okDb.denial());

        var okPerm = RankAccessRules.evaluateCosmeticPurchase(
            false, 0, true, 4, true, 1, 22_000.0, 22_000.0, false);
        assertTrue(okPerm.allowed());

        // Catalog invariants: prices in 5,000..25,000 S/ and Wings/Runic reserved for high ranks (>= 4)
        for (var spec : CosmeticParticleGeometry.PARTICLE_CATALOG) {
            assertTrue(spec.priceSoles() >= 5000.0 && spec.priceSoles() <= 25000.0,
                "Price out of expected range for " + spec.id());
            if (spec.id().startsWith("alas_") || spec.id().startsWith("runico_")) {
                assertTrue(spec.requiredRank() >= 4, "High-tier cosmetic must require rank >= 4: " + spec.id());
            }
        }
    }

    @Test
    void stealthSpectatorClandestineAndViewerAntiLagSuppression() {
        // Wearer suppression
        assertFalse(CosmeticParticleGeometry.isWearerSuppressed(true, false, false, false, false));
        assertTrue(CosmeticParticleGeometry.isWearerSuppressed(false, false, false, false, false)); // offline
        assertTrue(CosmeticParticleGeometry.isWearerSuppressed(true, true, false, false, false));  // dead
        assertTrue(CosmeticParticleGeometry.isWearerSuppressed(true, false, true, false, false));  // invisible
        assertTrue(CosmeticParticleGeometry.isWearerSuppressed(true, false, false, true, false));  // spectator
        assertTrue(CosmeticParticleGeometry.isWearerSuppressed(true, false, false, false, true));  // clandestine active/vulnerable

        // Viewer filtering: 32-block radius + third-party anti-lag toggle
        double maxSq = CosmeticParticleGeometry.MAX_RENDER_RADIUS_SQ;
        assertEquals(1024.0, maxSq, 1e-6);

        assertTrue(CosmeticParticleGeometry.shouldRenderToViewer(true, true, 0.0, maxSq));
        assertTrue(CosmeticParticleGeometry.shouldRenderToViewer(false, false, 31.0 * 31.0, maxSq));
        assertTrue(CosmeticParticleGeometry.shouldRenderToViewer(false, false, 32.0 * 32.0, maxSq));
        assertFalse(CosmeticParticleGeometry.shouldRenderToViewer(false, false, 32.1 * 32.1, maxSq));
        assertFalse(CosmeticParticleGeometry.shouldRenderToViewer(false, true, 5.0 * 5.0, maxSq));
    }
}
