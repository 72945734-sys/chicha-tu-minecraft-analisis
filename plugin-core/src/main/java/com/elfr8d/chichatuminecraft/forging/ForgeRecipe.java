package com.elfr8d.chichatuminecraft.forging;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable definition of a progressive custom forge recipe (Block 5A/5B).
 * Uses plain String material/item identifiers so it stays 100% pure for JUnit 5 tests
 * (no Material.isItem() or ItemStack instantiation).
 */
public record ForgeRecipe(
    String id,
    String displayName,
    String resultCustomId,
    ForgeTier tier,
    ForgeCategory category,
    String roleTag,
    String baseVanillaMaterialName,
    Map<String, Integer> ingredients,
    double costSoles,
    int minBlacksmithLevel,
    String catalystId,
    double catalystRarityBonus,
    double forgeXpReward,
    String baseCustomId
) {
    /**
     * Backward-compatible 13-arg constructor for normal progression recipes (vanilla base piece).
     */
    public ForgeRecipe(
        String id,
        String displayName,
        String resultCustomId,
        ForgeTier tier,
        ForgeCategory category,
        String roleTag,
        String baseVanillaMaterialName,
        Map<String, Integer> ingredients,
        double costSoles,
        int minBlacksmithLevel,
        String catalystId,
        double catalystRarityBonus,
        double forgeXpReward
    ) {
        this(
            id, displayName, resultCustomId, tier, category, roleTag,
            baseVanillaMaterialName, ingredients, costSoles, minBlacksmithLevel,
            catalystId, catalystRarityBonus, forgeXpReward, null
        );
    }

    public ForgeRecipe {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ForgeRecipe id must not be blank");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("ForgeRecipe displayName must not be blank");
        }
        if (resultCustomId == null || !resultCustomId.startsWith("ctm:")) {
            throw new IllegalArgumentException("ForgeRecipe resultCustomId must start with 'ctm:'");
        }
        if (tier == null) {
            throw new IllegalArgumentException("ForgeRecipe tier must not be null");
        }
        if (category == null) {
            throw new IllegalArgumentException("ForgeRecipe category must not be null");
        }
        if (roleTag == null) {
            roleTag = "";
        }
        if (baseVanillaMaterialName == null || baseVanillaMaterialName.isBlank()) {
            throw new IllegalArgumentException("ForgeRecipe baseVanillaMaterialName must not be blank");
        }
        if (baseCustomId != null && baseCustomId.isBlank()) {
            baseCustomId = null;
        }
        if (baseCustomId != null && !baseCustomId.startsWith("ctm:")) {
            throw new IllegalArgumentException("ForgeRecipe baseCustomId must start with 'ctm:' when provided");
        }
        boolean customBase = baseCustomId != null;
        boolean styleConversion = customBase && (ingredients == null || ingredients.isEmpty());
        if (!styleConversion && (ingredients == null || ingredients.isEmpty())) {
            throw new IllegalArgumentException("ForgeRecipe ingredients must not be empty");
        }
        Map<String, Integer> copy = new LinkedHashMap<>();
        if (ingredients != null) {
            for (Map.Entry<String, Integer> entry : ingredients.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()) {
                    throw new IllegalArgumentException("Ingredient key must not be blank");
                }
                if (entry.getValue() == null || entry.getValue() <= 0) {
                    throw new IllegalArgumentException("Ingredient quantity must be positive for " + entry.getKey());
                }
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        ingredients = Collections.unmodifiableMap(copy);

        if (costSoles <= 0.0 || !Double.isFinite(costSoles)) {
            throw new IllegalArgumentException("ForgeRecipe costSoles must be positive");
        }
        if (minBlacksmithLevel < 1 || minBlacksmithLevel > 10) {
            throw new IllegalArgumentException("ForgeRecipe minBlacksmithLevel must be in [1, 10]");
        }
        if (catalystId != null && catalystId.isBlank()) {
            catalystId = null;
        }
        if (catalystRarityBonus < 0.0 || catalystRarityBonus > 0.30 || !Double.isFinite(catalystRarityBonus)) {
            throw new IllegalArgumentException("ForgeRecipe catalystRarityBonus must be in [0.0, 0.30]");
        }
        if (styleConversion) {
            if (forgeXpReward < 0.0 || !Double.isFinite(forgeXpReward)) {
                throw new IllegalArgumentException("ForgeRecipe forgeXpReward must be non-negative for style conversions");
            }
        } else if (forgeXpReward <= 0.0 || !Double.isFinite(forgeXpReward)) {
            throw new IllegalArgumentException("ForgeRecipe forgeXpReward must be positive");
        }
    }

    public boolean hasCustomBase() {
        return baseCustomId != null;
    }

    public boolean isStyleConversion() {
        return baseCustomId != null && ingredients.isEmpty();
    }

    public boolean isCustomUpgrade() {
        return baseCustomId != null && !ingredients.isEmpty();
    }

    public String requiredBaseItemId() {
        return baseCustomId != null ? baseCustomId : baseVanillaMaterialName;
    }

    public Optional<String> optionalCatalystId() {
        return Optional.ofNullable(catalystId);
    }

    public boolean hasCatalyst() {
        return catalystId != null;
    }

    public boolean canCraftAtLevel(int blacksmithLevel) {
        return blacksmithLevel >= minBlacksmithLevel;
    }
}
