package com.elfr8d.chichatuminecraft.fishing;

/**
 * Rarity tiers for custom caught fish.
 * Controls color styling, default drop weight, enchantment glint, animated sparkle, and server broadcast.
 */
public enum FishRarity {
    COMUN("Común", "<#CBD5E1>", 54.0, false, false, false),
    RARO("Raro", "<#38BDF8>", 29.0, false, false, false),
    EPICO("Épico", "<#A855F7>", 13.0, true, false, false),
    LEGENDARIO("Legendario", "<#FACC15>", 4.0, true, true, true);

    private final String displayName;
    private final String colorTag;
    private final double defaultWeight;
    private final boolean hasGlint;
    private final boolean hasAnimatedSparkle;
    private final boolean announceOnCatch;

    FishRarity(
        String displayName,
        String colorTag,
        double defaultWeight,
        boolean hasGlint,
        boolean hasAnimatedSparkle,
        boolean announceOnCatch
    ) {
        this.displayName = displayName;
        this.colorTag = colorTag;
        this.defaultWeight = defaultWeight;
        this.hasGlint = hasGlint;
        this.hasAnimatedSparkle = hasAnimatedSparkle;
        this.announceOnCatch = announceOnCatch;
    }

    public String displayName() {
        return displayName;
    }

    public String colorTag() {
        return colorTag;
    }

    public double defaultWeight() {
        return defaultWeight;
    }

    public boolean hasGlint() {
        return hasGlint;
    }

    public boolean hasAnimatedSparkle() {
        return hasAnimatedSparkle;
    }

    public boolean announceOnCatch() {
        return announceOnCatch;
    }
}
