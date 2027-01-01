package com.elfr8d.chichatuminecraft.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure, testable math and catalog helpers for the Muki Pickaxe ("Ojo del Socavón v2") scanner.
 * Keeps all logic free of Paper RegistryAccess/Material runtime initialization for JUnit 5 tests.
 */
public final class MukiOreScannerMath {

    public static final int SCAN_RADIUS = 12;
    public static final int SONAR_SHELLS = 4;
    public static final int MAX_HIGHLIGHTS = 16;
    public static final long HIGHLIGHT_DURATION_TICKS = 240L; // 12 seconds
    public static final int GUIDE_PULSES = 4;
    public static final long GUIDE_PULSE_INTERVAL_TICKS = 16L;
    public static final double BASE_MANA_COST = 20.0;
    public static final long BASE_COOLDOWN_MS = 15_000L;
    public static final double EMPTY_REFUND_RATIO = 0.5;

    private static final Set<String> FAST_SKIP_VANILLA_MATERIALS = Set.of(
        "AIR", "CAVE_AIR", "VOID_AIR", "WATER", "LAVA", "BEDROCK", "SNOW", "SHORT_GRASS", "TALL_GRASS"
    );

    private static final String[] COMPASS_DIRECTIONS = {
        "Norte", "Noreste", "Este", "Sureste", "Sur", "Suroeste", "Oeste", "Noroeste"
    };

    private MukiOreScannerMath() {}

    public enum OreTarget {
        ALL("all", "Todos", "#22D3EE", 0x22D3EE, null, Set.of()),
        IRIDIUM("iridium", "Iridio", "#FACC15", 0xFACC15, "ctm:iridium_ore", Set.of()),
        OSMIUM("osmium", "Osmio", "#22D3EE", 0x22D3EE, "ctm:osmium_ore", Set.of()),
        TUNGSTEN("tungsten", "Tungsteno", "#FB923C", 0xFB923C, "ctm:tungsten_ore", Set.of()),
        TITANIUM("titanium", "Titanio", "#E2E8F0", 0xE2E8F0, "ctm:titanium_ore", Set.of()),
        COBALT("cobalt", "Cobalto", "#38BDF8", 0x38BDF8, "ctm:cobalt_ore", Set.of()),
        DIAMOND("diamond", "Diamante", "#00E5FF", 0x00E5FF, null, Set.of("DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE")),
        ANCIENT_DEBRIS("ancient_debris", "Escombros Ancestrales", "#D97706", 0xD97706, null, Set.of("ANCIENT_DEBRIS"));

        private final String pdcKey;
        private final String displayName;
        private final String hexColor;
        private final int rgb;
        private final String customBlockId;
        private final Set<String> vanillaMaterials;

        OreTarget(String pdcKey, String displayName, String hexColor, int rgb,
                  String customBlockId, Set<String> vanillaMaterials) {
            this.pdcKey = pdcKey;
            this.displayName = displayName;
            this.hexColor = hexColor;
            this.rgb = rgb;
            this.customBlockId = customBlockId;
            this.vanillaMaterials = vanillaMaterials;
        }

        public String pdcKey() { return pdcKey; }
        public String displayName() { return displayName; }
        public String hexColor() { return hexColor; }
        public int rgb() { return rgb; }
        public String customBlockId() { return customBlockId; }
        public Set<String> vanillaMaterials() { return vanillaMaterials; }

        public static OreTarget parseTarget(String pdcValue) {
            if (pdcValue == null || pdcValue.isBlank()) {
                return ALL;
            }
            String normalized = pdcValue.trim().toLowerCase(Locale.ROOT);
            for (OreTarget target : values()) {
                if (target.pdcKey.equals(normalized) || target.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                    return target;
                }
            }
            return ALL;
        }

        public static OreTarget nextTarget(OreTarget current) {
            if (current == null) {
                return IRIDIUM;
            }
            OreTarget[] all = values();
            return all[(current.ordinal() + 1) % all.length];
        }
    }

    public record BlockOffset(int dx, int dy, int dz, int distSq) {}

    public record OreHit(int x, int y, int z, double distSq, OreTarget oreType) {}

    public static OreTarget resolveOreType(String customBlockId, String vanillaMaterialName) {
        if (customBlockId != null && !customBlockId.isBlank()) {
            for (OreTarget target : OreTarget.values()) {
                if (customBlockId.equals(target.customBlockId)) {
                    return target;
                }
            }
            return null;
        }
        if (vanillaMaterialName != null && !vanillaMaterialName.isBlank()) {
            String upper = vanillaMaterialName.toUpperCase(Locale.ROOT);
            for (OreTarget target : OreTarget.values()) {
                if (!target.vanillaMaterials.isEmpty() && target.vanillaMaterials.contains(upper)) {
                    return target;
                }
            }
        }
        return null;
    }

    public static boolean matchesFilter(OreTarget filter, OreTarget detected) {
        if (detected == null) {
            return false;
        }
        return filter == null || filter == OreTarget.ALL || filter == detected;
    }

    /**
     * Skips only trivial non-ore materials. Do NOT skip NOTE_BLOCK, STONE, DEEPSLATE, etc.,
     * because CraftEngine may back solid custom blocks with those vanilla states.
     */
    public static boolean isFastSkipVanillaMaterial(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return true;
        }
        return FAST_SKIP_VANILLA_MATERIALS.contains(materialName.toUpperCase(Locale.ROOT));
    }

    public static int shellIndexForSquaredDistance(int distSq, int maxRadius, int shellCount) {
        if (maxRadius <= 0 || shellCount <= 0) {
            return 0;
        }
        if (distSq <= 0) {
            return 0;
        }
        for (int shell = 0; shell < shellCount; shell++) {
            double upperRadius = ((double) maxRadius * (shell + 1)) / shellCount;
            double upperSq = upperRadius * upperRadius;
            if (distSq <= upperSq) {
                return shell;
            }
        }
        return shellCount - 1;
    }

    public static List<List<BlockOffset>> buildSphericalShells(int radius, int shellCount) {
        if (radius < 0 || shellCount <= 0) {
            throw new IllegalArgumentException("radius must be >= 0 and shellCount must be > 0");
        }
        List<List<BlockOffset>> shells = new ArrayList<>(shellCount);
        for (int i = 0; i < shellCount; i++) {
            shells.add(new ArrayList<>());
        }
        int radiusSq = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            int dxSq = dx * dx;
            for (int dy = -radius; dy <= radius; dy++) {
                int dxySq = dxSq + dy * dy;
                if (dxySq > radiusSq) {
                    continue;
                }
                for (int dz = -radius; dz <= radius; dz++) {
                    int distSq = dxySq + dz * dz;
                    if (distSq > radiusSq) {
                        continue;
                    }
                    int shellIdx = shellIndexForSquaredDistance(distSq, radius, shellCount);
                    shells.get(shellIdx).add(new BlockOffset(dx, dy, dz, distSq));
                }
            }
        }
        Comparator<BlockOffset> byDist = Comparator.comparingInt(BlockOffset::distSq);
        for (List<BlockOffset> shell : shells) {
            shell.sort(byDist);
        }
        return shells;
    }

    public static List<OreHit> selectClosest(List<OreHit> hits, int limit) {
        if (hits == null || hits.isEmpty() || limit <= 0) {
            return List.of();
        }
        List<OreHit> sorted = new ArrayList<>(hits);
        sorted.sort(Comparator.comparingDouble(OreHit::distSq));
        if (sorted.size() <= limit) {
            return sorted;
        }
        return new ArrayList<>(sorted.subList(0, limit));
    }

    public static String formatDirectionHint(double dx, double dy, double dz) {
        String vertical;
        if (dy >= 2.0) {
            vertical = "Arriba";
        } else if (dy <= -2.0) {
            vertical = "Abajo";
        } else {
            vertical = "";
        }

        double horizDist = Math.hypot(dx, dz);
        if (horizDist < 1.5) {
            if ("Arriba".equals(vertical)) {
                return "Justo arriba";
            }
            if ("Abajo".equals(vertical)) {
                return "Justo abajo";
            }
            return "Muy cerca";
        }

        // Minecraft: -Z = North, +Z = South, +X = East, -X = West
        double angleDeg = Math.toDegrees(Math.atan2(dx, -dz));
        if (angleDeg < 0.0) {
            angleDeg += 360.0;
        }
        int sector = (int) Math.floor((angleDeg + 22.5) / 45.0) % 8;
        String cardinal = COMPASS_DIRECTIONS[sector];
        if (!vertical.isEmpty()) {
            return vertical + " · " + cardinal;
        }
        return cardinal;
    }

    public static double computeRefundedMana(double spentMana) {
        return Math.round(Math.max(0.0, spentMana) * EMPTY_REFUND_RATIO * 10.0) / 10.0;
    }

    public static long computeRefundedCooldownMs(long fullCooldownMs) {
        return Math.max(1000L, Math.round(Math.max(0L, fullCooldownMs) * EMPTY_REFUND_RATIO));
    }
}
