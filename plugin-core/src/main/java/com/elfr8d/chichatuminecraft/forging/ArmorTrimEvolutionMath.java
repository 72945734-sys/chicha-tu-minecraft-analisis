package com.elfr8d.chichatuminecraft.forging;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Fórmulas puras de Resistencia Mágica, costos de Evolución/Traspaso y colores rúnicos
 * para el sistema de Evolución de Armor Trims (Fase 3 Herrería & Bloque 2 PvP).
 * Cero dependencias de Bukkit/RegistryAccess (100% testeable en JUnit 5).
 */
public final class ArmorTrimEvolutionMath {

    public static final int MAX_EVO_LEVEL = 2;
    public static final double MAX_TOTAL_TRIM_MAGIC_RESIST = 0.48;

    public static final int TRANSFER_MIN_BLACKSMITH_LEVEL = 3;
    public static final double TRANSFER_COST_SOLES = 2000.0;
    public static final Map<String, Integer> TRANSFER_INGREDIENTS = Map.of(
        "ctm:smithing_template_andino", 1,
        "minecraft:amethyst_shard", 2
    );

    private ArmorTrimEvolutionMath() {}

    public enum TrimRarityTier {
        COMMON("Común", "#38BDF8", 0.03, 0.05),
        RARE("Raro", "#FACC15", 0.05, 0.08),
        EPIC("Épico", "#E879F9", 0.08, 0.12);

        private final String displayName;
        private final String hexColor;
        private final double resistLevel1;
        private final double resistLevel2;

        TrimRarityTier(String displayName, String hexColor, double resistLevel1, double resistLevel2) {
            this.displayName = displayName;
            this.hexColor = hexColor;
            this.resistLevel1 = resistLevel1;
            this.resistLevel2 = resistLevel2;
        }

        public String displayName() { return displayName; }
        public String hexColor() { return hexColor; }

        public double resistForLevel(int evoLevel) {
            if (evoLevel <= 0) return 0.0;
            return evoLevel >= 2 ? resistLevel2 : resistLevel1;
        }
    }

    public enum ArmorSlotKind {
        HELMET, CHESTPLATE, LEGGINGS, BOOTS;

        public static ArmorSlotKind classify(String materialName, String customId) {
            String probe = (customId != null && !customId.isBlank())
                ? customId.toUpperCase(Locale.ROOT)
                : (materialName != null ? materialName.toUpperCase(Locale.ROOT) : "");
            if (probe.endsWith("_HELMET") || "TURTLE_HELMET".equals(probe)) return HELMET;
            if (probe.endsWith("_CHESTPLATE")) return CHESTPLATE;
            if (probe.endsWith("_LEGGINGS")) return LEGGINGS;
            if (probe.endsWith("_BOOTS")) return BOOTS;
            return null;
        }
    }

    public record EvolutionRequirement(
        int targetEvoLevel,
        int minBlacksmithLevel,
        double costSoles,
        double forgeXpReward,
        Map<String, Integer> ingredients
    ) {
        public EvolutionRequirement {
            ingredients = Collections.unmodifiableMap(new LinkedHashMap<>(ingredients));
        }
    }

    public static String normalizeKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) return "";
        String norm = rawKey.trim().toLowerCase(Locale.ROOT);
        int colon = norm.indexOf(':');
        return colon >= 0 ? norm.substring(colon + 1) : norm;
    }

    /**
     * Clasifica cualquiera de los 18 patrones vanilla de Armor Trim en Común / Raro / Épico.
     */
    public static TrimRarityTier classifyPattern(String patternKey) {
        String k = normalizeKey(patternKey);
        if (k.isEmpty()) return null;
        return switch (k) {
            case "ward", "silence", "bolt", "flow" -> TrimRarityTier.EPIC;
            case "coast", "dune", "sentry", "wild" -> TrimRarityTier.COMMON;
            default -> TrimRarityTier.RARE;
        };
    }

    /**
     * Calcula la Resistencia Mágica aportada por una sola pieza según su patrón y nivel evolucionado (1..2).
     */
    public static double computePieceMagicResistance(String patternKey, int evoLevel) {
        if (evoLevel <= 0) return 0.0;
        TrimRarityTier tier = classifyPattern(patternKey);
        if (tier == null) return 0.0;
        return tier.resistForLevel(Math.min(MAX_EVO_LEVEL, evoLevel));
    }

    /**
     * Suma la Resistencia Mágica total de las piezas equipadas, con techo global de 48%.
     */
    public static double computeTotalMagicResistance(List<Double> pieceResistances) {
        if (pieceResistances == null || pieceResistances.isEmpty()) return 0.0;
        double sum = 0.0;
        for (Double val : pieceResistances) {
            if (val != null && val > 0.0 && Double.isFinite(val)) {
                sum += val;
            }
        }
        return Math.min(MAX_TOTAL_TRIM_MAGIC_RESIST, Math.round(sum * 10000.0) / 10000.0);
    }

    /**
     * Requisitos de nivel de Herrero, Soles y materiales para evolucionar una pieza al siguiente nivel (I o II).
     */
    public static EvolutionRequirement requirementForNextLevel(TrimRarityTier rarity, int currentEvoLevel) {
        if (rarity == null || currentEvoLevel < 0 || currentEvoLevel >= MAX_EVO_LEVEL) {
            return null;
        }
        int next = currentEvoLevel + 1;
        if (next == 1) {
            return switch (rarity) {
                case COMMON -> new EvolutionRequirement(1, 4, 2500.0, 45.0,
                    ordered("ctm:osmium_ingot", 1, "minecraft:amethyst_shard", 2));
                case RARE -> new EvolutionRequirement(1, 5, 4000.0, 70.0,
                    ordered("ctm:osmium_ingot", 2, "minecraft:amethyst_shard", 4));
                case EPIC -> new EvolutionRequirement(1, 6, 6500.0, 110.0,
                    ordered("ctm:osmium_rune_plate", 1, "ctm:osmium_ingot", 2));
            };
        }
        return switch (rarity) {
            case COMMON -> new EvolutionRequirement(2, 7, 6000.0, 95.0,
                ordered("ctm:osmium_rune_plate", 1, "ctm:osmium_ingot", 2));
            case RARE -> new EvolutionRequirement(2, 8, 9500.0, 150.0,
                ordered("ctm:osmium_rune_plate", 1, "ctm:iridium_ingot", 1));
            case EPIC -> new EvolutionRequirement(2, 9, 15000.0, 230.0,
                ordered("ctm:iridium_rune_plate", 1, "ctm:iridium_ingot", 2));
        };
    }

    /**
     * Color RGB para las runas orbitales flotantes según el material del Trim.
     */
    public static int colorRgbForMaterial(String materialKey) {
        return switch (normalizeKey(materialKey)) {
            case "amethyst" -> 0xC084FC;
            case "gold" -> 0xFACC15;
            case "diamond" -> 0x38BDF8;
            case "emerald" -> 0x4ADE80;
            case "redstone" -> 0xEF4444;
            case "lapis" -> 0x60A5FA;
            case "quartz", "iron" -> 0xF8FAFC;
            case "copper" -> 0xFB923C;
            case "resin" -> 0xF97316;
            case "netherite" -> 0xA855F7;
            default -> 0xE879F9;
        };
    }

    public static String prettyId(String rawKey) {
        String norm = normalizeKey(rawKey);
        if (norm.isEmpty()) return "Desconocido";
        String[] parts = norm.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static Map<String, Integer> ordered(String k1, int v1, String k2, int v2) {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }
}
