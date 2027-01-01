package com.elfr8d.chichatuminecraft.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Geometría orbital 3D, límites espaciales y serialización pura (sin dependencias de Bukkit/Registry)
 * para el Expositor Giratorio Configurable ({@code ctm:orbital_display_pedestal}).
 */
public final class OrbitalDisplayMath {

    public static final String PEDESTAL_BLOCK_ID = "ctm:orbital_display_pedestal";
    public static final int MAX_SLOTS = 6;
    public static final int MAX_PER_CHUNK = 2;
    public static final int BASE_MAX_PER_PLAYER = 4;
    public static final int INTERPOLATION_TICKS = 6;
    public static final double INV_SQRT2 = 1.0 / Math.sqrt(2.0);

    private OrbitalDisplayMath() {}

    public enum OrbitPlane {
        HORIZONTAL("Horizontal", "#38BDF8"),
        VERTICAL_EW("Vertical (E-O)", "#FACC15"),
        VERTICAL_NS("Vertical (N-S)", "#4ADE80"),
        DIAGONAL_A("Diagonal +45°", "#C084FC"),
        DIAGONAL_B("Diagonal -45°", "#F472B6");

        private final String label;
        private final String hexColor;

        OrbitPlane(String label, String hexColor) {
            this.label = label;
            this.hexColor = hexColor;
        }

        public String label() { return label; }
        public String hexColor() { return hexColor; }

        public OrbitPlane next() {
            OrbitPlane[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }

        public static OrbitPlane parse(String raw) {
            if (raw == null || raw.isBlank()) return HORIZONTAL;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return HORIZONTAL;
            }
        }
    }

    public enum OrbitRadius {
        COMPACT("Compacto (0.60m)", 0.60),
        STANDARD("Estándar (0.88m)", 0.88),
        WIDE("Amplio (1.15m)", 1.15);

        private final String label;
        private final double meters;

        OrbitRadius(String label, double meters) {
            this.label = label;
            this.meters = meters;
        }

        public String label() { return label; }
        public double meters() { return meters; }

        public OrbitRadius next() {
            OrbitRadius[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }

        public static OrbitRadius parse(String raw) {
            if (raw == null || raw.isBlank()) return STANDARD;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return STANDARD;
            }
        }
    }

    public enum OrbitSpeed {
        NORMAL_CW("Normal ↻", 0.055),
        FAST_CW("Rápida ↻", 0.088),
        SLOW_CCW("Suave ↺", -0.040),
        NORMAL_CCW("Inversa ↺", -0.060);

        private final String label;
        private final double radPerTick;

        OrbitSpeed(String label, double radPerTick) {
            this.label = label;
            this.radPerTick = radPerTick;
        }

        public String label() { return label; }
        public double radPerTick() { return radPerTick; }

        public OrbitSpeed next() {
            OrbitSpeed[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }

        public static OrbitSpeed parse(String raw) {
            if (raw == null || raw.isBlank()) return NORMAL_CW;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return NORMAL_CW;
            }
        }
    }

    public enum OrbitPreset {
        SOLAR_RING,
        ATOM_CROSS,
        GYROSCOPE,
        CROWN_VERTICAL
    }

    public record SlotConfig(
        String itemBase64,
        OrbitPlane plane,
        OrbitRadius radius,
        OrbitSpeed speed
    ) {
        public SlotConfig {
            itemBase64 = itemBase64 == null ? "" : itemBase64.trim();
            plane = plane == null ? OrbitPlane.HORIZONTAL : plane;
            radius = radius == null ? OrbitRadius.STANDARD : radius;
            speed = speed == null ? OrbitSpeed.NORMAL_CW : speed;
        }

        public static SlotConfig emptyDefault() {
            return new SlotConfig("", OrbitPlane.HORIZONTAL, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW);
        }

        public boolean isEmpty() {
            return itemBase64.isEmpty();
        }

        public SlotConfig withItem(String nextBase64) {
            return new SlotConfig(nextBase64, plane, radius, speed);
        }

        public SlotConfig withPlane(OrbitPlane nextPlane) {
            return new SlotConfig(itemBase64, nextPlane, radius, speed);
        }

        public SlotConfig withRadius(OrbitRadius nextRadius) {
            return new SlotConfig(itemBase64, plane, nextRadius, speed);
        }

        public SlotConfig withSpeed(OrbitSpeed nextSpeed) {
            return new SlotConfig(itemBase64, plane, radius, nextSpeed);
        }
    }

    /**
     * Límite de expositores por jugador escalado por rango (N0=4 .. N5=9).
     */
    public static int maxDisplaysForRank(int rankLevel) {
        int clamped = Math.max(0, Math.min(5, rankLevel));
        return BASE_MAX_PER_PLAYER + clamped;
    }

    /**
     * Valida si un nombre de Material está prohibido en el expositor (ej. Shulker Boxes)
     * para evitar almacenamiento anidado abusivo.
     */
    public static boolean isDisallowedMaterialName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return true;
        }
        String upper = materialName.trim().toUpperCase(Locale.ROOT);
        return upper.equals("AIR") || upper.endsWith("_AIR") || upper.contains("SHULKER_BOX");
    }

    /**
     * Calcula el desplazamiento 3D {@code [dx, dy, dz]} respecto al centro orbital del pedestal.
     */
    public static double[] computeOffset(OrbitPlane plane, double radiusMeters, double angleRad, double bobRad) {
        double r = Math.max(0.1, radiusMeters);
        double c = Math.cos(angleRad);
        double s = Math.sin(angleRad);
        OrbitPlane p = plane != null ? plane : OrbitPlane.HORIZONTAL;
        return switch (p) {
            case HORIZONTAL -> new double[]{c * r, Math.sin(bobRad) * 0.045, s * r};
            case VERTICAL_EW -> new double[]{c * r, s * r, 0.0};
            case VERTICAL_NS -> new double[]{0.0, s * r, c * r};
            case DIAGONAL_A -> new double[]{c * r, s * r * INV_SQRT2, s * r * INV_SQRT2};
            case DIAGONAL_B -> new double[]{c * r, -s * r * INV_SQRT2, s * r * INV_SQRT2};
        };
    }

    /**
     * Calcula el desfase angular equiespaciado {@code [0, 2π)} agrupando los objetos activos
     * que comparten el mismo plano y radio (para formar polígonos simétricos perfectos).
     */
    public static double computeGroupPhaseOffset(int slotIndex, List<SlotConfig> slots) {
        if (slots == null || slotIndex < 0 || slotIndex >= slots.size()) {
            return 0.0;
        }
        SlotConfig target = slots.get(slotIndex);
        if (target == null || target.isEmpty()) {
            return 0.0;
        }
        int groupCount = 0;
        int indexInGroup = 0;
        for (int i = 0; i < slots.size(); i++) {
            SlotConfig s = slots.get(i);
            if (s == null || s.isEmpty()) continue;
            if (s.plane() == target.plane() && s.radius() == target.radius()) {
                if (i == slotIndex) {
                    indexInGroup = groupCount;
                }
                groupCount++;
            }
        }
        if (groupCount <= 1) {
            return 0.0;
        }
        return (Math.PI * 2.0 * indexInGroup) / groupCount;
    }

    public static List<SlotConfig> applyPreset(List<SlotConfig> current, OrbitPreset preset) {
        List<SlotConfig> norm = normalizeSlots(current);
        List<SlotConfig> out = new ArrayList<>(MAX_SLOTS);
        for (int i = 0; i < MAX_SLOTS; i++) {
            SlotConfig cur = norm.get(i);
            SlotConfig next = switch (preset) {
                case SOLAR_RING -> new SlotConfig(cur.itemBase64(), OrbitPlane.HORIZONTAL, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW);
                case ATOM_CROSS -> (i % 2 == 0)
                    ? new SlotConfig(cur.itemBase64(), OrbitPlane.DIAGONAL_A, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW)
                    : new SlotConfig(cur.itemBase64(), OrbitPlane.DIAGONAL_B, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CCW);
                case GYROSCOPE -> switch (i % 3) {
                    case 0 -> new SlotConfig(cur.itemBase64(), OrbitPlane.HORIZONTAL, OrbitRadius.COMPACT, OrbitSpeed.FAST_CW);
                    case 1 -> new SlotConfig(cur.itemBase64(), OrbitPlane.VERTICAL_EW, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW);
                    default -> new SlotConfig(cur.itemBase64(), OrbitPlane.VERTICAL_NS, OrbitRadius.WIDE, OrbitSpeed.SLOW_CCW);
                };
                case CROWN_VERTICAL -> (i % 2 == 0)
                    ? new SlotConfig(cur.itemBase64(), OrbitPlane.VERTICAL_EW, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW)
                    : new SlotConfig(cur.itemBase64(), OrbitPlane.VERTICAL_NS, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CCW);
            };
            out.add(next);
        }
        return List.copyOf(out);
    }

    public static List<SlotConfig> createDefaultSlots() {
        List<SlotConfig> out = new ArrayList<>(MAX_SLOTS);
        for (int i = 0; i < MAX_SLOTS; i++) {
            out.add(SlotConfig.emptyDefault());
        }
        return List.copyOf(out);
    }

    public static List<SlotConfig> normalizeSlots(List<SlotConfig> input) {
        List<SlotConfig> out = new ArrayList<>(MAX_SLOTS);
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (input != null && i < input.size() && input.get(i) != null) {
                out.add(input.get(i));
            } else {
                out.add(SlotConfig.emptyDefault());
            }
        }
        return List.copyOf(out);
    }

    public static String encodeSlots(List<SlotConfig> slots) {
        List<SlotConfig> norm = normalizeSlots(slots);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (i > 0) sb.append('\n');
            SlotConfig s = norm.get(i);
            sb.append(i)
                .append('|').append(s.plane().name())
                .append('|').append(s.radius().name())
                .append('|').append(s.speed().name())
                .append('|').append(s.itemBase64().replace("\n", "").replace("|", ""));
        }
        return sb.toString();
    }

    public static List<SlotConfig> decodeSlots(String raw) {
        List<SlotConfig> out = new ArrayList<>(createDefaultSlots());
        if (raw == null || raw.isBlank()) {
            return List.copyOf(out);
        }
        for (String line : raw.split("\n")) {
            if (line.isBlank()) continue;
            String[] parts = line.split("\\|", -1);
            if (parts.length < 5) continue;
            try {
                int idx = Integer.parseInt(parts[0].trim());
                if (idx < 0 || idx >= MAX_SLOTS) continue;
                out.set(idx, new SlotConfig(
                    parts[4].trim(),
                    OrbitPlane.parse(parts[1]),
                    OrbitRadius.parse(parts[2]),
                    OrbitSpeed.parse(parts[3])
                ));
            } catch (NumberFormatException ignored) {
            }
        }
        return List.copyOf(out);
    }
}
