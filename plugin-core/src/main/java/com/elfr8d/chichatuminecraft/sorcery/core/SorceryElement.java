package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.Locale;

/**
 * Las 6 Esencias Elementales y fórmulas de imbuición/engarce T1–T5 (SPEC_SORCERY §5.5).
 * Cero dependencias de Bukkit/Paper.
 */
public enum SorceryElement {
    FIRE("Fuego", "#F97316", 0xF97316),
    ICE("Hielo", "#38BDF8", 0x38BDF8),
    LIGHTNING("Rayo", "#FACC15", 0xFACC15),
    LIFE("Vida", "#4ADE80", 0x4ADE80),
    GRAVITY("Gravedad", "#2DD4BF", 0x2DD4BF),
    UMBRA("Umbra", "#A855F7", 0xA855F7);

    public static final double MAX_ARMOR_ELEMENT_RESISTANCE = 0.45;
    private static final double[] STAFF_DMG_BONUS = {0.07, 0.14, 0.21, 0.28, 0.35};
    private static final double[] STAFF_COST_RED = {0.02, 0.04, 0.07, 0.10, 0.12};
    private static final double[] WEAPON_FLAT_PVE = {1.0, 2.0, 3.0, 4.0, 5.0};
    private static final double[] ARMOR_RESIST = {0.03, 0.05, 0.08, 0.11, 0.14};
    private static final double[] MANA_SEAL_MAX = {10.0, 15.0, 22.0, 28.0, 35.0};
    private static final double[] MANA_SEAL_REGEN = {0.2, 0.4, 0.6, 0.8, 1.0};

    private final String displayName;
    private final String hexColor;
    private final int rgb;

    SorceryElement(String displayName, String hexColor, int rgb) {
        this.displayName = displayName;
        this.hexColor = hexColor;
        this.rgb = rgb;
    }

    public String displayName() { return displayName; }
    public String hexColor() { return hexColor; }
    public int rgb() { return rgb; }

    public String essenceItemId() {
        return "ctm:essence_" + name().toLowerCase(Locale.ROOT);
    }

    public boolean matchesRune(RuneType rt) {
        if (rt == null) return false;
        return switch (this) {
            case FIRE -> rt == RuneType.DANO_FUEGO || rt == RuneType.EXPLOSION;
            case ICE -> rt == RuneType.DANO_HIELO || rt == RuneType.DANO_AGUA;
            case LIGHTNING -> rt == RuneType.DANO_RAYO;
            case LIFE -> rt == RuneType.APOYO;
            case GRAVITY -> rt == RuneType.IMPULSAR || rt == RuneType.TELETRANSPORTAR || rt == RuneType.MOVER_POS || rt == RuneType.TAJO_ARCANO;
            case UMBRA -> rt == RuneType.DANO_ARCANO || rt == RuneType.ESTADO;
        };
    }

    public static double staffDamageBonus(int tier) {
        return STAFF_DMG_BONUS[SorceryMath.clampTier(tier) - 1];
    }

    public static double staffCostReduction(int tier) {
        return STAFF_COST_RED[SorceryMath.clampTier(tier) - 1];
    }

    public static double weaponFlatPveBonus(int tier) {
        return WEAPON_FLAT_PVE[SorceryMath.clampTier(tier) - 1];
    }

    public static double weaponFlatPvpBonus(int tier) {
        return Math.round(weaponFlatPveBonus(tier) * 0.35 * 100.0) / 100.0;
    }

    public static double armorResistanceRatio(int tier) {
        return ARMOR_RESIST[SorceryMath.clampTier(tier) - 1];
    }

    public static double manaSealMaxBonus(int tier) {
        return MANA_SEAL_MAX[SorceryMath.clampTier(tier) - 1];
    }

    public static double manaSealRegenBonus(int tier) {
        return MANA_SEAL_REGEN[SorceryMath.clampTier(tier) - 1];
    }

    public static SorceryElement fromEssenceId(String customId) {
        if (customId == null || customId.isBlank()) return null;
        String norm = customId.trim().toLowerCase(Locale.ROOT);
        for (SorceryElement e : values()) {
            if (e.essenceItemId().equals(norm)) return e;
        }
        return null;
    }

    public static SorceryElement fromName(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
