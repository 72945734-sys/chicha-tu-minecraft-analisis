package com.elfr8d.chichatuminecraft.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure 3D particle geometry generators, yaw rotation, and movement-adaptive stride sampling.
 * Zero Bukkit/Paper dependencies so JUnit 5 can test math and geometry directly.
 */
public final class CosmeticParticleGeometry {

    public static final double MAX_RENDER_RADIUS = 32.0;
    public static final double MAX_RENDER_RADIUS_SQ = MAX_RENDER_RADIUS * MAX_RENDER_RADIUS;
    public static final double RUNIC_GROUND_Y = 0.06;

    public static final double SPEED_WALK_THRESHOLD_BPS = 2.5;
    public static final double SPEED_SPRINT_THRESHOLD_BPS = 4.8;
    public static final double SPEED_FAST_THRESHOLD_BPS = 8.0;

    /**
     * Relative particle offset around player origin (feet) plus particle channel (0=primary, 1=secondary, 2=accent).
     */
    public record ParticlePoint(double dx, double dy, double dz, int channel) {}

    public enum ParticleCosmeticKind {
        TRAIL_CHICHA,
        TRAIL_RINCONADA,
        TRAIL_SUPAY,
        TRAIL_SOL,
        SPIRAL_FIRE,
        SPIRAL_ANDINO,
        SPIRAL_ARCANE,
        ANGEL_HALO,
        WINGS_VAMPIRE,
        WINGS_FIRE,
        RUNIC_CYAN,
        RUNIC_CRIMSON,
        RUNIC_GOLD
    }

    public record ParticleCosmeticSpec(
        String id,
        String displayName,
        String desc,
        int requiredRank,
        boolean requiresBossKill,
        double priceSoles,
        ParticleCosmeticKind kind
    ) {}

    public static final List<ParticleCosmeticSpec> PARTICLE_CATALOG = List.of(
        new ParticleCosmeticSpec("aura_chicha",    "<#F472B6>Estela Neón Chicha",      "Partículas fucsia y cian al caminar",              1, false, 5000.0,  ParticleCosmeticKind.TRAIL_CHICHA),
        new ParticleCosmeticSpec("aura_rinconada", "<#38BDF8>Velo de La Rinconada",    "Copos de nieve y flama fría andina",               1, false, 6500.0,  ParticleCosmeticKind.TRAIL_RINCONADA),
        new ParticleCosmeticSpec("aura_supay",     "<#FB923C>Brasas del Supay",        "Llamas doradas de cazador de jefes",               2, true,  8500.0,  ParticleCosmeticKind.TRAIL_SUPAY),
        new ParticleCosmeticSpec("aura_sol",       "<#FACC15>Aura Solar del Inti",     "Anillo giratorio de luz dorada imperial",          3, false, 12000.0, ParticleCosmeticKind.TRAIL_SOL),
        new ParticleCosmeticSpec("espiral_fuego",  "<#FB923C>Aura Espiral: Fuego",     "Hélices ascendentes de llamas y brasas",           2, false, 9000.0,  ParticleCosmeticKind.SPIRAL_FIRE),
        new ParticleCosmeticSpec("espiral_andino", "<#2DD4BF>Aura Espiral: Andino",    "Hélices ascendentes turquesa, nieve y oro",        2, false, 10500.0, ParticleCosmeticKind.SPIRAL_ANDINO),
        new ParticleCosmeticSpec("espiral_arcano", "<#C084FC>Aura Espiral: Arcano",    "Hélices ascendentes violeta y cian místico",       3, false, 12500.0, ParticleCosmeticKind.SPIRAL_ARCANE),
        new ParticleCosmeticSpec("corona_angel",   "<#FEF08A>Corona de Ángel (Halo)",  "Anillo flotante celestial sobre la cabeza",        3, false, 15000.0, ParticleCosmeticKind.ANGEL_HALO),
        new ParticleCosmeticSpec("alas_vampiro",   "<#DC2626>Alas de Vampiro",         "Alas oscuras de murciélago con humo carmesí",      4, false, 20000.0, ParticleCosmeticKind.WINGS_VAMPIRE),
        new ParticleCosmeticSpec("alas_fuego",     "<#F97316>Alas de Fuego",           "Alas flameantes simétricas detrás de la espalda",  4, false, 22000.0, ParticleCosmeticKind.WINGS_FIRE),
        new ParticleCosmeticSpec("runico_cian",    "<#22D3EE>Círculo Rúnico: Cian",    "Anillos concéntricos y estrella giratoria cian",  4, false, 22500.0, ParticleCosmeticKind.RUNIC_CYAN),
        new ParticleCosmeticSpec("runico_carmesi", "<#F43F5E>Círculo Rúnico: Carmesí", "Sello rúnico giratorio de sangre en el suelo",     5, false, 24000.0, ParticleCosmeticKind.RUNIC_CRIMSON),
        new ParticleCosmeticSpec("runico_dorado",  "<#FACC15>Círculo Rúnico: Dorado",  "Sello imperial giratorio a ras del suelo",         5, false, 25000.0, ParticleCosmeticKind.RUNIC_GOLD)
    );

    private record LocalWingSample(double lateralX, double heightY, double forwardZ, int channel) {}

    private static final List<LocalWingSample> FIRE_WING_HALF = List.of(
        // Upper golden arch ridge (channel 2 = gold dust)
        new LocalWingSample(0.22, 1.38, -0.28, 2),
        new LocalWingSample(0.42, 1.58, -0.34, 2),
        new LocalWingSample(0.65, 1.75, -0.40, 2),
        new LocalWingSample(0.90, 1.88, -0.46, 2),
        new LocalWingSample(1.15, 1.94, -0.52, 2),
        new LocalWingSample(1.36, 1.90, -0.58, 2),
        // Mid orange plumage (channel 1 = orange dust)
        new LocalWingSample(0.26, 1.18, -0.30, 1),
        new LocalWingSample(0.48, 1.34, -0.36, 1),
        new LocalWingSample(0.74, 1.48, -0.43, 1),
        new LocalWingSample(1.00, 1.56, -0.49, 1),
        new LocalWingSample(1.22, 1.58, -0.54, 1),
        new LocalWingSample(0.58, 1.12, -0.38, 1),
        new LocalWingSample(0.84, 1.22, -0.45, 1),
        new LocalWingSample(1.06, 1.28, -0.50, 1),
        // Lower flame feather tips (channel 0 = FLAME)
        new LocalWingSample(0.32, 0.96, -0.32, 0),
        new LocalWingSample(0.52, 0.90, -0.38, 0),
        new LocalWingSample(0.74, 0.98, -0.44, 0),
        new LocalWingSample(0.94, 1.06, -0.48, 0),
        new LocalWingSample(1.12, 1.15, -0.52, 0),
        new LocalWingSample(1.28, 1.38, -0.56, 0)
    );

    private static final List<LocalWingSample> VAMPIRE_WING_HALF = List.of(
        // Crimson bat-wing bone spine & pointed apex (channel 1 = crimson dust)
        new LocalWingSample(0.20, 1.35, -0.28, 1),
        new LocalWingSample(0.38, 1.62, -0.34, 1),
        new LocalWingSample(0.56, 1.88, -0.38, 1),
        new LocalWingSample(0.76, 1.72, -0.42, 1),
        new LocalWingSample(0.96, 1.92, -0.47, 1),
        new LocalWingSample(1.18, 2.02, -0.52, 1),
        new LocalWingSample(1.26, 1.66, -0.54, 1),
        // Dark bat membrane (channel 0 = black dust)
        new LocalWingSample(0.30, 1.12, -0.30, 0),
        new LocalWingSample(0.52, 1.26, -0.36, 0),
        new LocalWingSample(0.74, 1.38, -0.41, 0),
        new LocalWingSample(0.96, 1.44, -0.46, 0),
        new LocalWingSample(1.16, 1.40, -0.50, 0),
        new LocalWingSample(0.42, 0.88, -0.34, 0),
        new LocalWingSample(0.66, 0.96, -0.40, 0),
        new LocalWingSample(0.90, 0.84, -0.45, 0),
        new LocalWingSample(1.12, 1.05, -0.49, 0),
        // Scalloped lower smoke wisps (channel 2 = SMOKE)
        new LocalWingSample(0.36, 0.72, -0.33, 2),
        new LocalWingSample(0.64, 0.76, -0.39, 2),
        new LocalWingSample(0.92, 0.70, -0.45, 2),
        new LocalWingSample(1.20, 1.18, -0.52, 2)
    );

    private CosmeticParticleGeometry() {}

    /**
     * Rotates local player-space coordinates (right=+X, up=+Y, forward=+Z) by Minecraft body yaw (degrees).
     */
    public static ParticlePoint rotateByYaw(double localX, double localY, double localZ, float yawDeg, int channel) {
        double yawRad = Math.toRadians(yawDeg);
        double sin = Math.sin(yawRad);
        double cos = Math.cos(yawRad);
        // Minecraft forward = (-sin, 0, cos), right = (-cos, 0, -sin)
        double dx = localX * (-cos) + localZ * (-sin);
        double dz = localX * (-sin) + localZ * cos;
        return new ParticlePoint(dx, localY, dz, channel);
    }

    public static double computeHorizontalSpeedPerSec(double dx, double dz, double deltaSeconds) {
        if (deltaSeconds <= 1e-6 || !Double.isFinite(deltaSeconds)) return 0.0;
        if (!Double.isFinite(dx) || !Double.isFinite(dz)) return 0.0;
        return Math.hypot(dx, dz) / deltaSeconds;
    }

    /**
     * Computes adaptive sampling stride from horizontal speed (blocks/second).
     * Idle/slow walk -> 1 (full detail); walking -> 2; sprinting -> 3; fast flight/mount -> 4.
     */
    public static int computeAdaptiveStride(double horizontalSpeedBlocksPerSec) {
        double speed = Double.isFinite(horizontalSpeedBlocksPerSec) ? Math.max(0.0, horizontalSpeedBlocksPerSec) : 0.0;
        if (speed <= SPEED_WALK_THRESHOLD_BPS) {
            return 1;
        }
        if (speed <= SPEED_SPRINT_THRESHOLD_BPS) {
            return 2;
        }
        if (speed <= SPEED_FAST_THRESHOLD_BPS) {
            return 3;
        }
        return 4;
    }

    public static <T> List<T> applyStride(List<T> points, int stride) {
        if (points == null || points.isEmpty()) return List.of();
        int safeStride = Math.max(1, stride);
        if (safeStride == 1) return points;
        List<T> sampled = new ArrayList<>((points.size() + safeStride - 1) / safeStride);
        for (int i = 0; i < points.size(); i += safeStride) {
            sampled.add(points.get(i));
        }
        return sampled;
    }

    public static List<ParticlePoint> fireWings(float yawDeg, double phase, int stride) {
        return buildSymmetricalWings(FIRE_WING_HALF, yawDeg, phase, stride, 1.36);
    }

    public static List<ParticlePoint> vampireWings(float yawDeg, double phase, int stride) {
        return buildSymmetricalWings(VAMPIRE_WING_HALF, yawDeg, phase, stride, 1.26);
    }

    private static List<ParticlePoint> buildSymmetricalWings(
        List<LocalWingSample> halfTemplate,
        float yawDeg,
        double phase,
        int stride,
        double maxSpanX
    ) {
        int safeStride = Math.max(1, stride);
        List<ParticlePoint> out = new ArrayList<>(((halfTemplate.size() + safeStride - 1) / safeStride) * 2);
        for (int i = 0; i < halfTemplate.size(); i += safeStride) {
            LocalWingSample s = halfTemplate.get(i);
            double weight = s.lateralX() / maxSpanX;
            double animZ = s.forwardZ() - Math.sin(phase) * 0.07 * weight;
            double animY = s.heightY() + Math.cos(phase) * 0.04 * weight;
            out.add(rotateByYaw(s.lateralX(), animY, animZ, yawDeg, s.channel()));
            out.add(rotateByYaw(-s.lateralX(), animY, animZ, yawDeg, s.channel()));
        }
        return out;
    }

    public static List<ParticlePoint> angelHalo(double phase, int stride) {
        int count = 16;
        double y = 2.18 + Math.sin(phase) * 0.04;
        double radius = 0.38;
        List<ParticlePoint> raw = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double theta = phase * 0.35 + (Math.PI * 2.0 * i) / count;
            int channel = (i % 4 == 0) ? 0 : (i % 2 == 1 ? 1 : 2);
            raw.add(new ParticlePoint(Math.cos(theta) * radius, y, Math.sin(theta) * radius, channel));
        }
        return applyStride(raw, stride);
    }

    public static List<ParticlePoint> spiralAura(double phase, int stride) {
        int steps = 20;
        int safeStride = Math.max(1, stride);
        List<ParticlePoint> out = new ArrayList<>(((steps + safeStride - 1) / safeStride) * 2);
        for (int i = 0; i < steps; i += safeStride) {
            double t = i / (double) (steps - 1);
            double y = 0.15 + t * 1.75;
            double radius = 0.68 - 0.10 * t;
            double theta = phase + t * Math.PI * 2.5;
            double x = Math.cos(theta) * radius;
            double z = Math.sin(theta) * radius;
            out.add(new ParticlePoint(x, y, z, 0));
            out.add(new ParticlePoint(-x, y, -z, 1));
        }
        return out;
    }

    public static List<ParticlePoint> runicCircle(double phase, int stride) {
        List<ParticlePoint> raw = new ArrayList<>(64);
        double rot = phase * 0.5;

        // Outer concentric ring (24 points, channel 0)
        int outerCount = 24;
        double outerR = 1.35;
        for (int i = 0; i < outerCount; i++) {
            double a = (Math.PI * 2.0 * i) / outerCount;
            raw.add(new ParticlePoint(Math.cos(a) * outerR, RUNIC_GROUND_Y, Math.sin(a) * outerR, 0));
        }

        // Inner concentric ring (16 points, channel 0)
        int innerCount = 16;
        double innerR = 0.85;
        for (int i = 0; i < innerCount; i++) {
            double a = (Math.PI * 2.0 * i) / innerCount;
            raw.add(new ParticlePoint(Math.cos(a) * innerR, RUNIC_GROUND_Y, Math.sin(a) * innerR, 0));
        }

        // Warcraft-style rotating 6-point hexagram star (two equilateral triangles, channel 1)
        double starR = 1.30;
        addTriangleEdges(raw, starR, rot, 1);
        addTriangleEdges(raw, starR, rot + Math.PI / 3.0, 1);

        // 6 rotating rune glyph nodes (channel 2)
        double nodeR = 1.12;
        for (int i = 0; i < 6; i++) {
            double a = rot + (Math.PI * 2.0 * i) / 6.0;
            raw.add(new ParticlePoint(Math.cos(a) * nodeR, RUNIC_GROUND_Y, Math.sin(a) * nodeR, 2));
        }

        return applyStride(raw, stride);
    }

    private static void addTriangleEdges(List<ParticlePoint> out, double radius, double startAngle, int channel) {
        double[] vx = new double[3];
        double[] vz = new double[3];
        for (int i = 0; i < 3; i++) {
            double a = startAngle + (Math.PI * 2.0 * i) / 3.0;
            vx[i] = Math.cos(a) * radius;
            vz[i] = Math.sin(a) * radius;
        }
        int samplesPerEdge = 3;
        for (int e = 0; e < 3; e++) {
            int next = (e + 1) % 3;
            for (int s = 0; s < samplesPerEdge; s++) {
                double t = s / (double) samplesPerEdge;
                double x = vx[e] + (vx[next] - vx[e]) * t;
                double z = vz[e] + (vz[next] - vz[e]) * t;
                out.add(new ParticlePoint(x, RUNIC_GROUND_Y, z, channel));
            }
        }
    }

    /**
     * Pure suppression predicate for stealth, death, spectator, or clandestine jobs.
     */
    public static boolean isWearerSuppressed(
        boolean online,
        boolean dead,
        boolean invisible,
        boolean spectator,
        boolean clandestineActiveOrVulnerable
    ) {
        return !online || dead || invisible || spectator || clandestineActiveOrVulnerable;
    }

    /**
     * Pure viewer filtering predicate: enforces max 32-block radius and per-viewer third-party anti-lag toggle.
     */
    public static boolean shouldRenderToViewer(
        boolean samePlayer,
        boolean viewerHidesThirdPartyParticles,
        double distanceSquared,
        double maxRadiusSquared
    ) {
        if (!Double.isFinite(distanceSquared) || distanceSquared < 0.0 || distanceSquared > maxRadiusSquared) {
            return false;
        }
        if (!samePlayer && viewerHidesThirdPartyParticles) {
            return false;
        }
        return true;
    }
}
