package com.elfr8d.chichatuminecraft.forging;

/**
 * Equipment progression ladder for custom forging:
 * - EARLY: Iron -> Titanium
 * - MID: Diamond -> Cobalt (mobility/arcane offense) & Tungsten (defense/tank)
 * - LATE: Netherite -> Osmium & Iridium/Platinum (endgame / La Rinconada)
 */
public enum ForgeTier {
    EARLY("Early", "Hierro → Titanio", "IRON_", 1, "<#E2E8F0>"),
    MID("Mid", "Diamante → Cobalto / Tungsteno", "DIAMOND_", 4, "<#38BDF8>"),
    LATE("Late", "Netherita → Osmio / Iridio", "NETHERITE_", 7, "<#FACC15>");

    private final String displayName;
    private final String ladderLabel;
    private final String baseMaterialPrefix;
    private final int recommendedMinLevel;
    private final String colorTag;

    ForgeTier(String displayName, String ladderLabel, String baseMaterialPrefix,
              int recommendedMinLevel, String colorTag) {
        this.displayName = displayName;
        this.ladderLabel = ladderLabel;
        this.baseMaterialPrefix = baseMaterialPrefix;
        this.recommendedMinLevel = recommendedMinLevel;
        this.colorTag = colorTag;
    }

    public String displayName() {
        return displayName;
    }

    public String ladderLabel() {
        return ladderLabel;
    }

    public String baseMaterialPrefix() {
        return baseMaterialPrefix;
    }

    public int recommendedMinLevel() {
        return recommendedMinLevel;
    }

    public String colorTag() {
        return colorTag;
    }

    public boolean matchesBaseMaterial(String vanillaMaterialName) {
        if (vanillaMaterialName == null) {
            return false;
        }
        String upper = vanillaMaterialName.toUpperCase(java.util.Locale.ROOT);
        if (this == LATE && "FISHING_ROD".equals(upper)) {
            return true;
        }
        if ((this == MID || this == LATE) && "SHULKER_BOX".equals(upper)) {
            return true;
        }
        return upper.startsWith(baseMaterialPrefix);
    }
}
