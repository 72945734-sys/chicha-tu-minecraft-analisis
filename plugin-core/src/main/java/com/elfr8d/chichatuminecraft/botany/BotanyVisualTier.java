package com.elfr8d.chichatuminecraft.botany;

import java.util.Locale;
import java.util.Optional;

/**
 * Categorías visuales de hoja/semilla y sus claves de modelo para CustomModelData.
 * Enum puro sin dependencias de Bukkit.
 */
public enum BotanyVisualTier {
    WITHERED("withered", "Marchita / Bamba", "<#94A3B8>", false),
    COMMON("common", "Común", "<#86EFAC>", false),
    SELECTA("selecta", "Selecta", "<#60A5FA>", false),
    PREMIUM("premium", "Premium", "<#A855F7>", true),
    PURE_RELIC("pure_relic", "Reliquia Pura", "<#FACC15>", true);

    private final String modelKey;
    private final String displayName;
    private final String colorTag;
    private final boolean glint;

    BotanyVisualTier(String modelKey, String displayName, String colorTag, boolean glint) {
        this.modelKey = modelKey;
        this.displayName = displayName;
        this.colorTag = colorTag;
        this.glint = glint;
    }

    public String modelKey() {
        return modelKey;
    }

    public String displayName() {
        return displayName;
    }

    public String colorTag() {
        return colorTag;
    }

    public boolean hasGlint() {
        return glint;
    }

    public boolean isPremiumOrHigher() {
        return this == PREMIUM || this == PURE_RELIC;
    }

    public static Optional<BotanyVisualTier> fromModelKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        for (BotanyVisualTier tier : values()) {
            if (tier.modelKey.equals(norm) || tier.name().toLowerCase(Locale.ROOT).equals(norm)) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }
}
