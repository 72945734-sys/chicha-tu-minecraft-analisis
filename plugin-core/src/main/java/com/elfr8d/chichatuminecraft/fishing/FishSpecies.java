package com.elfr8d.chichatuminecraft.fishing;

/**
 * Immutable definition of a custom fish species.
 * Pure value record (no Bukkit/Paper RegistryAccess dependencies).
 */
public record FishSpecies(
    String id,
    String displayName,
    FishDimension dimension,
    FishRarity rarity,
    double avgWeightKg,
    double basePriceSoles,
    String description
) {
    public FishSpecies {
        if (id == null || !id.startsWith("ctm:fish_")) {
            throw new IllegalArgumentException("FishSpecies id must start with 'ctm:fish_': " + id);
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("FishSpecies displayName must not be blank for " + id);
        }
        if (dimension == null) {
            throw new IllegalArgumentException("FishSpecies dimension must not be null for " + id);
        }
        if (rarity == null) {
            throw new IllegalArgumentException("FishSpecies rarity must not be null for " + id);
        }
        if (!Double.isFinite(avgWeightKg) || avgWeightKg <= 0.0) {
            throw new IllegalArgumentException("FishSpecies avgWeightKg must be positive for " + id);
        }
        if (!Double.isFinite(basePriceSoles) || basePriceSoles <= 0.0) {
            throw new IllegalArgumentException("FishSpecies basePriceSoles must be positive for " + id);
        }
        if (description == null) {
            description = "";
        }
    }

    public String slug() {
        return id.substring("ctm:fish_".length());
    }
}
