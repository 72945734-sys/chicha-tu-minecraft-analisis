package com.elfr8d.chichatuminecraft.forging;

/**
 * Equipment categories for the Forge Station and Recipe Viewer (/recetas).
 */
public enum ForgeCategory {
    ARMOR("Armaduras"),
    WEAPON("Armas"),
    TOOL("Herramientas");

    private final String displayName;

    ForgeCategory(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
