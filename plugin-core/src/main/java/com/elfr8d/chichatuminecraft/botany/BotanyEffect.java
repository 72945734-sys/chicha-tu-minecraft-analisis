package com.elfr8d.chichatuminecraft.botany;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Catálogo completo de efectos positivos ("El Viaje": 10) y negativos ("El Bajón": 8)
 * de Genética Botánica. Pure enum sin dependencias de Bukkit.
 */
public enum BotanyEffect {

    // ==================== POSITIVOS (10) ====================
    FISHER_LUCK(true, BotanyTier.T1, "Suerte de Pescador", "Mayor suerte y picada más rápida al pescar"),
    FLOATY(true, BotanyTier.T1, "Voladora", "Salto elevado, caída lenta y velocidad"),
    HOT_HANDS(true, BotanyTier.T1, "Manos Calientes", "Prisa de picado acelerado"),

    XP_SURGE(true, BotanyTier.T2, "Lluvia de XP", "Multiplica la experiencia ganada"),
    MEGA_FORTUNE(true, BotanyTier.T2, "Fortuna Desmedida", "Niveles virtuales extra de Fortuna al minar"),
    MEGA_LOOTING(true, BotanyTier.T2, "Botín Desmesurado", "Tiradas extra de loot al eliminar mobs"),
    BLOOD_THIRST(true, BotanyTier.T2, "Sed de Sangre", "Robo de vida por golpe cuerpo a cuerpo"),

    MANA_OVERFLOW(true, BotanyTier.T3, "Maná Desbordado", "Regeneración extrema de Maná y -50% cooldown"),
    CRIT_FURY(true, BotanyTier.T3, "Furia Crítica", "Golpes cuerpo a cuerpo críticos garantizados"),
    UNTOUCHABLE(true, BotanyTier.T3, "Intocable", "Inmunidad total temporal a todo tipo de daño"),

    // ==================== NEGATIVOS (8) ====================
    CLASSIC_MUNCHIES(false, BotanyTier.T1, "Bajón Clásico", "Hambre intensa y lentitud leve"),
    PARANOIA(false, BotanyTier.T1, "Paranoia", "Oscuridad intermitente y sonidos falsos"),

    EMPTY_STOMACH(false, BotanyTier.T2, "Estómago Vacío", "Saturación a 0 y hambre reducida de golpe"),
    LEAD_BODY(false, BotanyTier.T2, "Cuerpo de Plomo", "Lentitud severa, fatiga minera y sprint bloqueado"),
    MANA_BLACKOUT(false, BotanyTier.T2, "Apagón Mágico", "Maná a 0 y habilidades custom bloqueadas"),

    FAST_POISON(false, BotanyTier.T3, "Veneno Rápido", "Veneno acelerado que drena vida rápidamente"),
    GLASS_BONES(false, BotanyTier.T3, "Cristal Roto", "Recibes daño amplificado de cualquier fuente"),
    ACUTE_SOROCHE(false, BotanyTier.T3, "Soroche Fulminante", "Congelamiento visual, debilidad, náusea y drenaje");

    public static final int MAX_LEVEL = 3;

    private static final List<BotanyEffect> POSITIVES;
    private static final List<BotanyEffect> NEGATIVES;
    private static final Map<BotanyTier, List<BotanyEffect>> POSITIVES_BY_TIER;
    private static final Map<BotanyTier, List<BotanyEffect>> NEGATIVES_BY_TIER;

    static {
        POSITIVES = Arrays.stream(values()).filter(BotanyEffect::isPositive).toList();
        NEGATIVES = Arrays.stream(values()).filter(BotanyEffect::isNegative).toList();

        EnumMap<BotanyTier, List<BotanyEffect>> posMap = new EnumMap<>(BotanyTier.class);
        EnumMap<BotanyTier, List<BotanyEffect>> negMap = new EnumMap<>(BotanyTier.class);
        for (BotanyTier tier : BotanyTier.values()) {
            posMap.put(tier, POSITIVES.stream().filter(e -> e.tier == tier).toList());
            negMap.put(tier, NEGATIVES.stream().filter(e -> e.tier == tier).toList());
        }
        POSITIVES_BY_TIER = Collections.unmodifiableMap(posMap);
        NEGATIVES_BY_TIER = Collections.unmodifiableMap(negMap);
    }

    private final boolean positive;
    private final BotanyTier tier;
    private final String displayName;
    private final String description;

    BotanyEffect(boolean positive, BotanyTier tier, String displayName, String description) {
        this.positive = positive;
        this.tier = tier;
        this.displayName = displayName;
        this.description = description;
    }

    public boolean isPositive() {
        return positive;
    }

    public boolean isNegative() {
        return !positive;
    }

    public BotanyTier tier() {
        return tier;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public int maxLevel() {
        return MAX_LEVEL;
    }

    public static List<BotanyEffect> positives() {
        return POSITIVES;
    }

    public static List<BotanyEffect> negatives() {
        return NEGATIVES;
    }

    public static List<BotanyEffect> byTier(boolean positive, BotanyTier tier) {
        if (tier == null) {
            return List.of();
        }
        return (positive ? POSITIVES_BY_TIER : NEGATIVES_BY_TIER).getOrDefault(tier, List.of());
    }

    public static Optional<BotanyEffect> fromKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        for (BotanyEffect effect : values()) {
            if (effect.name().equals(norm)) {
                return Optional.of(effect);
            }
        }
        return Optional.empty();
    }

    public static String romanLevel(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            default -> String.valueOf(level);
        };
    }
}
