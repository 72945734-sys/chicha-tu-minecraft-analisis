package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.AccentKind;
import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.ElytraTrailSpec;
import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.Vec3;
import com.elfr8d.chichatuminecraft.combat.ElytraTrailMath.WingTipPair;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElytraTrailMathTest {

    @Test
    void allFiveWingedChestplateIdsMapToExpectedTrailSpecs() {
        ElytraTrailSpec netherite = ElytraTrailMath.specForCustomId("ctm:netherite_elytra_chestplate").orElseThrow();
        assertEquals(0x3F2E32, netherite.primaryRgb());
        assertEquals(0xC2572C, netherite.secondaryRgb());
        assertEquals(0.90f, netherite.dustSize(), 1e-6f);
        assertEquals(AccentKind.NETHERITE_EMBER, netherite.accentKind());
        assertEquals(2, netherite.accentEveryCycles());

        ElytraTrailSpec cobalt = ElytraTrailMath.specForCustomId("ctm:cobalt_elytra_chestplate").orElseThrow();
        assertEquals(0x38BDF8, cobalt.primaryRgb());
        assertEquals(0xBAE6FD, cobalt.secondaryRgb());
        assertEquals(0.90f, cobalt.dustSize(), 1e-6f);
        assertEquals(AccentKind.COBALT_SPARK, cobalt.accentKind());
        assertEquals(2, cobalt.accentEveryCycles());

        ElytraTrailSpec tungsten = ElytraTrailMath.specForCustomId("ctm:tungsten_elytra_chestplate").orElseThrow();
        assertEquals(0x64748B, tungsten.primaryRgb());
        assertEquals(0xF59E0B, tungsten.secondaryRgb());
        assertEquals(0.90f, tungsten.dustSize(), 1e-6f);
        assertEquals(AccentKind.TUNGSTEN_FORGE, tungsten.accentKind());
        assertEquals(3, tungsten.accentEveryCycles());

        ElytraTrailSpec iridium = ElytraTrailMath.specForCustomId("ctm:iridium_elytra_chestplate").orElseThrow();
        assertEquals(0xFEF3C7, iridium.primaryRgb());
        assertEquals(0xFBBF24, iridium.secondaryRgb());
        assertEquals(0.95f, iridium.dustSize(), 1e-6f);
        assertEquals(AccentKind.IRIDIUM_RADIANCE, iridium.accentKind());
        assertEquals(3, iridium.accentEveryCycles());

        ElytraTrailSpec dark = ElytraTrailMath.specForCustomId("ctm:iridium_dark_elytra_chestplate").orElseThrow();
        assertEquals(0xA855F7, dark.primaryRgb());
        assertEquals(0xC026D3, dark.secondaryRgb());
        assertEquals(0.90f, dark.dustSize(), 1e-6f);
        assertEquals(AccentKind.IRIDIUM_DARK_VOID, dark.accentKind());
        assertEquals(2, dark.accentEveryCycles());

        // Non-winged / invalid IDs
        assertTrue(ElytraTrailMath.specForCustomId("ctm:iridium_chestplate").isEmpty());
        assertTrue(ElytraTrailMath.specForCustomId("ctm:titanium_chestplate").isEmpty());
        assertTrue(ElytraTrailMath.specForCustomId("").isEmpty());
        assertTrue(ElytraTrailMath.specForCustomId(null).isEmpty());
    }

    @Test
    void wingTipsStaySymmetricBehindPlayerAcrossOrientationsAndFallback() {
        double px = 10.0, py = 80.0, pz = -20.0;

        // North, South, East, West, Diagonal using velocity > 0.1
        double[][] forwards = {
            {0.0, 0.0, -1.0},
            {0.0, 0.0, 1.0},
            {1.0, 0.0, 0.0},
            {-1.0, 0.0, 0.0},
            {0.6, -0.2, 0.77459667},
        };
        for (double[] f : forwards) {
            WingTipPair tips = ElytraTrailMath.computeWingTips(px, py, pz, f[0], f[1], f[2], 0.0, 0.0, 1.0);
            assertTipGeometry(px, py, pz, f[0], f[1], f[2], tips);
        }

        // Low velocity (<= 0.1) must fall back to look direction
        WingTipPair fallback = ElytraTrailMath.computeWingTips(px, py, pz, 0.02, 0.0, 0.01, -1.0, 0.0, 0.0);
        assertTipGeometry(px, py, pz, -1.0, 0.0, 0.0, fallback);

        // Pure vertical dive must still yield valid symmetric lateral tips
        WingTipPair dive = ElytraTrailMath.computeWingTips(px, py, pz, 0.0, -1.5, 0.0, 0.0, 0.0, 1.0);
        assertTipGeometry(px, py, pz, 0.0, -1.0, 0.0, dive);
    }

    @Test
    void accentSchedulingAndColorAlternationWork() {
        assertFalse(ElytraTrailMath.shouldEmitAccent(0, 2));
        assertFalse(ElytraTrailMath.shouldEmitAccent(1, 2));
        assertTrue(ElytraTrailMath.shouldEmitAccent(2, 2));
        assertFalse(ElytraTrailMath.shouldEmitAccent(3, 2));
        assertTrue(ElytraTrailMath.shouldEmitAccent(6, 3));

        ElytraTrailSpec spec = ElytraTrailMath.specForCustomId("ctm:tungsten_elytra_chestplate").orElseThrow();
        assertNotEquals(
            ElytraTrailMath.rgbForCycle(spec, 1, false),
            ElytraTrailMath.rgbForCycle(spec, 1, true)
        );
    }

    private static void assertTipGeometry(
        double px, double py, double pz,
        double fx, double fy, double fz,
        WingTipPair tips
    ) {
        double fLen = Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= fLen;
        fy /= fLen;
        fz /= fLen;

        Vec3 l = tips.leftTip();
        Vec3 r = tips.rightTip();

        double mx = (l.x() + r.x()) * 0.5;
        double my = (l.y() + r.y()) * 0.5;
        double mz = (l.z() + r.z()) * 0.5;

        double backDot = (mx - px) * fx + (my - (py + ElytraTrailMath.BASE_Y_OFFSET)) * fy + (mz - pz) * fz;
        assertEquals(-ElytraTrailMath.BACK_OFFSET, backDot, 1e-6, "Midpoint must sit behind player along forward");

        double dx = r.x() - l.x();
        double dy = r.y() - l.y();
        double dz = r.z() - l.z();
        double span = Math.sqrt(dx * dx + dy * dy + dz * dz);
        assertEquals(ElytraTrailMath.WINGTIP_LATERAL_OFFSET * 2.0, span, 1e-6, "Wingtip span mismatch");
        assertEquals(0.0, dy, 1e-6, "Left and right wingtips must share Y");
        assertEquals(0.0, dx * fx + dy * fy + dz * fz, 1e-6, "Span vector must be perpendicular to forward");
    }
}
