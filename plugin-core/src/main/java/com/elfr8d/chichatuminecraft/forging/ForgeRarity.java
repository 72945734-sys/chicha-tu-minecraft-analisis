package com.elfr8d.chichatuminecraft.forging;

/**
 * Rarity grades produced by the Blacksmith Forge Station (Block 5A/5B).
 * Pure enum without Bukkit runtime dependencies for JUnit 5 testing.
 */
public enum ForgeRarity {
    COMUN("Común", "<#CBD5E1>", 1.00, 0),
    RARO("Raro", "<#38BDF8>", 1.06, 1),
    EPICO("Épico", "<#C084FC>", 1.12, 2),
    UNICO("Único", "<#FACC15>", 1.20, 3);

    private final String displayName;
    private final String colorTag;
    private final double statMultiplier;
    private final int rankIndex;

    ForgeRarity(String displayName, String colorTag, double statMultiplier, int rankIndex) {
        this.displayName = displayName;
        this.colorTag = colorTag;
        this.statMultiplier = statMultiplier;
        this.rankIndex = rankIndex;
    }

    public String displayName() {
        return displayName;
    }

    public String colorTag() {
        return colorTag;
    }

    public double statMultiplier() {
        return statMultiplier;
    }

    public int rankIndex() {
        return rankIndex;
    }
}
