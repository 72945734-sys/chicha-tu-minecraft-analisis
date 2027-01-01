package com.elfr8d.chichatuminecraft.forging;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Special RPG effects rolled by the Blacksmith Forge Station (Block 5B)
 * and consumed in combat/armor/mining listeners in Block 5C.
 * Pure enum without Bukkit runtime dependencies for JUnit 5 testing.
 */
public enum ForgeEffect {
    // ==================== WEAPON ====================
    SANGUINARIO(
        "Sanguinario",
        ForgeCategory.WEAPON,
        "Robo de vida al golpear enemigos"
    ),
    VERDUGO(
        "Verdugo",
        ForgeCategory.WEAPON,
        "+Daño contra objetivos con baja vida"
    ),
    MATAGIGANTES(
        "Matagigantes",
        ForgeCategory.WEAPON,
        "+Daño adicional contra Jefes y Mini-Jefes"
    ),
    FILO_CRITICO(
        "Filo Crítico",
        ForgeCategory.WEAPON,
        "Probabilidad extra de golpe crítico"
    ),
    PULSO_ARCANO(
        "Pulso Arcano",
        ForgeCategory.WEAPON,
        "Reduce el cooldown de habilidades del arma"
    ),
    INQUEBRANTABLE(
        "Inquebrantable",
        ForgeCategory.WEAPON,
        "Probabilidad de ahorrar durabilidad al atacar"
    ),

    // ==================== ARMOR ====================
    ALIENTO_ANDINO(
        "Aliento Andino",
        ForgeCategory.ARMOR,
        "Reduce la acumulación de Soroche en altura"
    ),
    BALUARTE(
        "Baluarte",
        ForgeCategory.ARMOR,
        "Reducción porcentual de daño recibido"
    ),
    ESPINAS_APU(
        "Espinas del Apu",
        ForgeCategory.ARMOR,
        "Refleja parte del daño al atacante"
    ),
    PASO_LIGERO(
        "Paso Ligero",
        ForgeCategory.ARMOR,
        "Aumenta la velocidad de movimiento"
    ),
    VIGOR(
        "Vigor",
        ForgeCategory.ARMOR,
        "Vida máxima adicional (techo global 30.0 HP)"
    ),

    // ==================== TOOL ====================
    VETA_FERTIL(
        "Veta Fértil",
        ForgeCategory.TOOL,
        "Probabilidad de drop extra al minar"
    ),
    TEMPLADO(
        "Templado",
        ForgeCategory.TOOL,
        "Probabilidad de ahorrar durabilidad al picar"
    ),
    IMPULSO(
        "Impulso",
        ForgeCategory.TOOL,
        "Otorga Prisa breve al picar bloques en cadena"
    );

    private static final Map<ForgeCategory, List<ForgeEffect>> BY_CATEGORY;

    static {
        EnumMap<ForgeCategory, List<ForgeEffect>> map = new EnumMap<>(ForgeCategory.class);
        for (ForgeCategory cat : ForgeCategory.values()) {
            List<ForgeEffect> filtered = Arrays.stream(values())
                .filter(e -> e.category == cat)
                .toList();
            map.put(cat, filtered);
        }
        BY_CATEGORY = Collections.unmodifiableMap(map);
    }

    private final String displayName;
    private final ForgeCategory category;
    private final String description;

    ForgeEffect(String displayName, ForgeCategory category, String description) {
        this.displayName = displayName;
        this.category = category;
        this.description = description;
    }

    public String displayName() {
        return displayName;
    }

    public ForgeCategory category() {
        return category;
    }

    public String description() {
        return description;
    }

    public boolean isCompatibleWith(ForgeCategory targetCategory) {
        return targetCategory != null && this.category == targetCategory;
    }

    public static List<ForgeEffect> forCategory(ForgeCategory category) {
        if (category == null) {
            return List.of();
        }
        return BY_CATEGORY.getOrDefault(category, List.of());
    }

    public static Optional<ForgeEffect> fromKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return Optional.empty();
        }
        String normalized = rawKey.trim().toUpperCase(Locale.ROOT);
        for (ForgeEffect effect : values()) {
            if (effect.name().equals(normalized)) {
                return Optional.of(effect);
            }
        }
        return Optional.empty();
    }

    /**
     * Pure deterministic effect selector for a category given a uniform roll in [0.0, 1.0).
     */
    public static Optional<ForgeEffect> rollForCategory(ForgeCategory category, double roll01) {
        List<ForgeEffect> pool = forCategory(category);
        if (pool.isEmpty()) {
            return Optional.empty();
        }
        double clamped = Double.isFinite(roll01) ? Math.max(0.0, Math.min(0.999999999, roll01)) : 0.0;
        int idx = (int) Math.floor(clamped * pool.size());
        if (idx < 0) idx = 0;
        if (idx >= pool.size()) idx = pool.size() - 1;
        return Optional.of(pool.get(idx));
    }

    /**
     * Pure deterministic effect selector respecting rarity scaling:
     * COMUN (tier 0) never receives a special effect; RARO/EPICO/UNICO select one from the category pool.
     */
    public static Optional<ForgeEffect> rollForCategoryAndRarity(ForgeCategory category, ForgeRarity rarity, double roll01) {
        if (rarity == null || ForgeMetadata.effectTierForRarity(rarity) <= 0) {
            return Optional.empty();
        }
        return rollForCategory(category, roll01);
    }

    public static String romanTier(int tier) {
        return switch (tier) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            default -> "";
        };
    }
}
