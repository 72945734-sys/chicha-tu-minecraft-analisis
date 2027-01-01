package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.Locale;

/**
 * Matriz pura de Sinergias y Reacciones Elementales para la VM Rúnica (Fase 4).
 * Cero dependencias de Bukkit/Paper.
 */
public final class SorcerySynergyMath {

    public static final long MARK_TTL_MS = 5_000L;
    public static final long REACTION_ICD_MS = 1_500L;
    public static final long CORROSION_DURATION_MS = 4_000L;
    public static final double CORROSION_RESIST_PENALTY = 0.15;

    public enum ElementTag {
        FIRE("Fuego", "#F97316"),
        WATER("Agua", "#0EA5E9"),
        ICE("Hielo", "#38BDF8"),
        LIGHTNING("Rayo", "#FACC15"),
        POISON("Toxina", "#4ADE80"),
        ARCANE("Arcano", "#A855F7");

        private final String displayName;
        private final String hexColor;

        ElementTag(String displayName, String hexColor) {
            this.displayName = displayName;
            this.hexColor = hexColor;
        }

        public String displayName() { return displayName; }
        public String hexColor() { return hexColor; }
    }

    public enum ReactionType {
        OVERLOAD("Sobrecarga", "#F97316", 1.25, 2.5),
        ELECTROCUTION("Electrocución", "#38BDF8", 1.30, 4.0),
        VAPORIZE("Vaporización", "#E0F2FE", 1.20, 2.0),
        THERMAL_SHOCK("Choque Térmico", "#7DD3FC", 1.35, 0.0),
        DEEP_FREEZE("Congelación Profunda", "#0EA5E9", 1.15, 0.0),
        TOXIC_COMBUSTION("Combustión Tóxica", "#4ADE80", 1.25, 2.2),
        ARCANE_CORROSION("Corrosión Arcana", "#C084FC", 1.15, 0.0);

        private final String displayName;
        private final String hexColor;
        private final double damageMultiplier;
        private final double aoeRadius;

        ReactionType(String displayName, String hexColor, double damageMultiplier, double aoeRadius) {
            this.displayName = displayName;
            this.hexColor = hexColor;
            this.damageMultiplier = damageMultiplier;
            this.aoeRadius = aoeRadius;
        }

        public String displayName() { return displayName; }
        public String hexColor() { return hexColor; }
        public double damageMultiplier() { return damageMultiplier; }
        public double aoeRadius() { return aoeRadius; }
    }

    private SorcerySynergyMath() {}

    /**
     * Resuelve de forma simétrica (sin importar orden A+B o B+A) la reacción elemental
     * entre una marca previa en el objetivo y el elemento entrante.
     */
    public static ReactionType resolveReaction(ElementTag first, ElementTag second) {
        if (first == null || second == null || first == second) {
            return null;
        }
        if (pair(first, second, ElementTag.FIRE, ElementTag.LIGHTNING)) {
            return ReactionType.OVERLOAD;
        }
        if (pair(first, second, ElementTag.WATER, ElementTag.LIGHTNING)) {
            return ReactionType.ELECTROCUTION;
        }
        if (pair(first, second, ElementTag.FIRE, ElementTag.WATER)) {
            return ReactionType.VAPORIZE;
        }
        if (pair(first, second, ElementTag.FIRE, ElementTag.ICE)) {
            return ReactionType.THERMAL_SHOCK;
        }
        if (pair(first, second, ElementTag.ICE, ElementTag.WATER)) {
            return ReactionType.DEEP_FREEZE;
        }
        if (pair(first, second, ElementTag.POISON, ElementTag.FIRE)) {
            return ReactionType.TOXIC_COMBUSTION;
        }
        if (pair(first, second, ElementTag.POISON, ElementTag.ARCANE)) {
            return ReactionType.ARCANE_CORROSION;
        }
        return null;
    }

    public static ElementTag tagForRune(RuneType type, String param1, String param2) {
        if (type == null) return null;
        return switch (type) {
            case DANO_FUEGO -> ElementTag.FIRE;
            case DANO_AGUA -> ElementTag.WATER;
            case DANO_HIELO -> ElementTag.ICE;
            case DANO_RAYO -> ElementTag.LIGHTNING;
            case DANO_ARCANO -> ElementTag.ARCANE;
            case EXPLOSION -> {
                String e = param2 == null ? "" : param2.trim().toLowerCase(Locale.ROOT);
                yield switch (e) {
                    case "hielo" -> ElementTag.ICE;
                    case "agua" -> ElementTag.WATER;
                    case "rayo" -> ElementTag.LIGHTNING;
                    case "arcano", "umbra" -> ElementTag.ARCANE;
                    default -> ElementTag.FIRE;
                };
            }
            case ESTADO -> {
                String k = param1 == null ? "" : param1.trim().toLowerCase(Locale.ROOT);
                yield switch (k) {
                    case "quemar" -> ElementTag.FIRE;
                    case "congelar" -> ElementTag.ICE;
                    case "mojar" -> ElementTag.WATER;
                    case "veneno", "wither" -> ElementTag.POISON;
                    default -> null;
                };
            }
            default -> null;
        };
    }

    public static SorceryElement armorElementForRune(RuneType type) {
        if (type == null) return null;
        return switch (type) {
            case DANO_FUEGO, EXPLOSION -> SorceryElement.FIRE;
            case DANO_HIELO, DANO_AGUA -> SorceryElement.ICE;
            case DANO_RAYO -> SorceryElement.LIGHTNING;
            case DANO_ARCANO -> SorceryElement.UMBRA;
            case TAJO_ARCANO -> SorceryElement.GRAVITY;
            default -> null;
        };
    }

    private static boolean pair(ElementTag a, ElementTag b, ElementTag x, ElementTag y) {
        return (a == x && b == y) || (a == y && b == x);
    }
}
