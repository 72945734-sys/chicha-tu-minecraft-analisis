package com.elfr8d.chichatuminecraft.fishing;

/**
 * Dimensions supported by the custom fishing expansion.
 */
public enum FishDimension {
    OVERWORLD("Overworld", "<#4ADE80>"),
    NETHER("Nether", "<#F97316>"),
    RINCONADA("La Rinconada", "<#38BDF8>");

    private final String displayName;
    private final String colorTag;

    FishDimension(String displayName, String colorTag) {
        this.displayName = displayName;
        this.colorTag = colorTag;
    }

    public String displayName() {
        return displayName;
    }

    public String colorTag() {
        return colorTag;
    }
}
