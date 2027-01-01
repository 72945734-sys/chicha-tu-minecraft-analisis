package com.elfr8d.chichatuminecraft.combat;

import java.util.Locale;
import java.util.Optional;

/**
 * Especificaciones y matemática vectorial 3D pura para estelas de partículas al planear
 * con Pecheras Aladas (cero dependencias Bukkit/Paper; 100% testeable en JUnit 5).
 */
public final class ElytraTrailMath {

    public static final int TRAIL_TICK_INTERVAL = 2;
    public static final double BASE_Y_OFFSET = 0.55;
    public static final double BACK_OFFSET = 0.75;
    public static final double WINGTIP_LATERAL_OFFSET = 0.65;
    public static final double MIN_VELOCITY_LENGTH_SQ = 0.01; // 0.1^2

    public enum AccentKind {
        NETHERITE_EMBER,
        COBALT_SPARK,
        TUNGSTEN_FORGE,
        IRIDIUM_RADIANCE,
        IRIDIUM_DARK_VOID
    }

    public record ElytraTrailSpec(
        String chestplateId,
        int primaryRgb,
        int secondaryRgb,
        float dustSize,
        AccentKind accentKind,
        int accentEveryCycles
    ) {}

    public record Vec3(double x, double y, double z) {}

    public record WingTipPair(Vec3 leftTip, Vec3 rightTip) {}

    private static final ElytraTrailSpec SPEC_NETHERITE = new ElytraTrailSpec(
        "ctm:netherite_elytra_chestplate", 0x3F2E32, 0xC2572C, 0.90f, AccentKind.NETHERITE_EMBER, 2
    );
    private static final ElytraTrailSpec SPEC_COBALT = new ElytraTrailSpec(
        "ctm:cobalt_elytra_chestplate", 0x38BDF8, 0xBAE6FD, 0.90f, AccentKind.COBALT_SPARK, 2
    );
    private static final ElytraTrailSpec SPEC_TUNGSTEN = new ElytraTrailSpec(
        "ctm:tungsten_elytra_chestplate", 0x64748B, 0xF59E0B, 0.90f, AccentKind.TUNGSTEN_FORGE, 3
    );
    private static final ElytraTrailSpec SPEC_IRIDIUM = new ElytraTrailSpec(
        "ctm:iridium_elytra_chestplate", 0xFEF3C7, 0xFBBF24, 0.95f, AccentKind.IRIDIUM_RADIANCE, 3
    );
    private static final ElytraTrailSpec SPEC_IRIDIUM_DARK = new ElytraTrailSpec(
        "ctm:iridium_dark_elytra_chestplate", 0xA855F7, 0xC026D3, 0.90f, AccentKind.IRIDIUM_DARK_VOID, 2
    );

    private ElytraTrailMath() {}

    public static Optional<ElytraTrailSpec> specForCustomId(String customId) {
        if (customId == null || customId.isBlank()) {
            return Optional.empty();
        }
        return switch (customId.trim().toLowerCase(Locale.ROOT)) {
            case "ctm:netherite_elytra_chestplate" -> Optional.of(SPEC_NETHERITE);
            case "ctm:cobalt_elytra_chestplate" -> Optional.of(SPEC_COBALT);
            case "ctm:tungsten_elytra_chestplate" -> Optional.of(SPEC_TUNGSTEN);
            case "ctm:iridium_elytra_chestplate" -> Optional.of(SPEC_IRIDIUM);
            case "ctm:iridium_dark_elytra_chestplate" -> Optional.of(SPEC_IRIDIUM_DARK);
            default -> Optional.empty();
        };
    }

    /**
     * Calcula las puntas izquierda y derecha detrás de la espalda del jugador al planear.
     * Usa la velocidad normalizada si {@code |v| > 0.1}; en caso contrario usa {@code direction}.
     */
    public static WingTipPair computeWingTips(
        double px, double py, double pz,
        double vx, double vy, double vz,
        double dirX, double dirY, double dirZ
    ) {
        double vLenSq = vx * vx + vy * vy + vz * vz;
        double fx, fy, fz;
        if (Double.isFinite(vLenSq) && vLenSq > MIN_VELOCITY_LENGTH_SQ) {
            double inv = 1.0 / Math.sqrt(vLenSq);
            fx = vx * inv;
            fy = vy * inv;
            fz = vz * inv;
        } else {
            double dLenSq = dirX * dirX + dirY * dirY + dirZ * dirZ;
            if (Double.isFinite(dLenSq) && dLenSq > 1e-8) {
                double inv = 1.0 / Math.sqrt(dLenSq);
                fx = dirX * inv;
                fy = dirY * inv;
                fz = dirZ * inv;
            } else {
                fx = 0.0;
                fy = 0.0;
                fz = 1.0;
            }
        }

        // right = normalize(forward x (0, 1, 0)) = normalize(-fz, 0, fx)
        double rx = -fz;
        double rz = fx;
        double rLen = Math.hypot(rx, rz);
        if (rLen < 1e-4) {
            rx = -dirZ;
            rz = dirX;
            rLen = Math.hypot(rx, rz);
        }
        if (rLen < 1e-4) {
            rx = 1.0;
            rz = 0.0;
        } else {
            double invR = 1.0 / rLen;
            rx *= invR;
            rz *= invR;
        }

        double bx = px - fx * BACK_OFFSET;
        double by = py + BASE_Y_OFFSET - fy * BACK_OFFSET;
        double bz = pz - fz * BACK_OFFSET;

        double ox = rx * WINGTIP_LATERAL_OFFSET;
        double oz = rz * WINGTIP_LATERAL_OFFSET;

        Vec3 leftTip = new Vec3(bx - ox, by, bz - oz);
        Vec3 rightTip = new Vec3(bx + ox, by, bz + oz);
        return new WingTipPair(leftTip, rightTip);
    }

    public static boolean shouldEmitAccent(long cycle, int accentEveryCycles) {
        if (accentEveryCycles <= 0) {
            return false;
        }
        return cycle > 0 && (cycle % accentEveryCycles == 0);
    }

    public static int rgbForCycle(ElytraTrailSpec spec, long cycle, boolean rightTip) {
        if (spec == null) {
            return 0xFFFFFF;
        }
        boolean useSecondary = ((cycle + (rightTip ? 1L : 0L)) & 1L) == 1L;
        return useSecondary ? spec.secondaryRgb() : spec.primaryRgb();
    }
}
