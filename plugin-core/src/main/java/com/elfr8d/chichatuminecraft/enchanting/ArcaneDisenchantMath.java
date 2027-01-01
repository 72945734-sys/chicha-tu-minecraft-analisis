package com.elfr8d.chichatuminecraft.enchanting;

import java.util.Locale;
import java.util.Set;

/**
 * Pure static math and rules for the Mesa de Desencanto Arcano
 * (selective removal, 3-tier single-enchantment extraction, job discount,
 * and wear-free Arcane Anvil cost stripping).
 *
 * Intentionally free of Bukkit Material/ItemStack/RegistryAccess references
 * so every rule is cleanly unit-testable with JUnit 5.
 */
public final class ArcaneDisenchantMath {

    public static final int UNLIMITED_ANVIL_CAP = 100_000;

    public enum TabMode {
        REMOVE,
        EXTRACT
    }

    public enum ExtractTier {
        SACRIFICE,
        STANDARD,
        SURGICAL
    }

    public record PricingConfig(
        double removeBaseSoles,
        double removePerLevelSoles,
        double removeCurseSoles,
        double extractStandardBaseSoles,
        double extractStandardPerLevelSoles,
        double extractSurgicalBaseSoles,
        double extractSurgicalPerLevelSoles,
        double treasureMultiplier,
        double overchargedMultiplier,
        double jobDiscountPerLevel,
        double jobDiscountMax,
        double arcaneAnvilFeeSoles
    ) {
        public static PricingConfig defaults() {
            return new PricingConfig(
                250.0,
                150.0,
                1300.0,
                600.0,
                350.0,
                1100.0,
                600.0,
                1.25,
                1.65,
                0.01,
                0.15,
                0.0
            );
        }
    }

    public static final Set<String> TREASURE_ENCHANT_KEYS = Set.of(
        "mending",
        "frost_walker",
        "soul_speed",
        "swift_sneak",
        "wind_burst",
        "binding_curse",
        "vanishing_curse"
    );

    public static final Set<String> CURSE_ENCHANT_KEYS = Set.of(
        "binding_curse",
        "vanishing_curse"
    );

    private ArcaneDisenchantMath() {}

    public static String normalizeKey(String key) {
        if (key == null) return "";
        String k = key.trim().toLowerCase(Locale.ROOT);
        int colon = k.indexOf(':');
        if (colon >= 0 && colon + 1 < k.length()) {
            k = k.substring(colon + 1);
        }
        return k;
    }

    public static boolean isTreasureKey(String key) {
        return TREASURE_ENCHANT_KEYS.contains(normalizeKey(key));
    }

    public static boolean isCurseKey(String key) {
        return CURSE_ENCHANT_KEYS.contains(normalizeKey(key));
    }

    public static boolean isOvercharged(int level, int vanillaMaxLevel) {
        return level > Math.max(1, vanillaMaxLevel);
    }

    public static double computeJobDiscountRate(int sorcererLevel, int blacksmithLevel, PricingConfig cfg) {
        PricingConfig c = cfg != null ? cfg : PricingConfig.defaults();
        int bestLevel = Math.max(0, Math.max(sorcererLevel, blacksmithLevel));
        return Math.max(0.0, Math.min(c.jobDiscountMax(), bestLevel * c.jobDiscountPerLevel()));
    }

    public static double computeRemoveCost(
        String key,
        int level,
        int vanillaMaxLevel,
        boolean cursed,
        int sorcererLevel,
        int blacksmithLevel,
        PricingConfig cfg
    ) {
        PricingConfig c = cfg != null ? cfg : PricingConfig.defaults();
        double base;
        if (cursed || isCurseKey(key)) {
            base = c.removeCurseSoles();
        } else {
            base = c.removeBaseSoles() + c.removePerLevelSoles() * Math.max(1, level);
        }
        double discount = computeJobDiscountRate(sorcererLevel, blacksmithLevel, c);
        return Math.max(0.0, Math.round(base * (1.0 - discount)));
    }

    public static double computeExtractCost(
        ExtractTier tier,
        String key,
        int level,
        int vanillaMaxLevel,
        boolean cursed,
        int sorcererLevel,
        int blacksmithLevel,
        PricingConfig cfg
    ) {
        if (tier == null || tier == ExtractTier.SACRIFICE) {
            return 0.0;
        }
        PricingConfig c = cfg != null ? cfg : PricingConfig.defaults();
        int lvl = Math.max(1, level);
        double base = switch (tier) {
            case STANDARD -> c.extractStandardBaseSoles() + c.extractStandardPerLevelSoles() * lvl;
            case SURGICAL -> c.extractSurgicalBaseSoles() + c.extractSurgicalPerLevelSoles() * lvl;
            case SACRIFICE -> 0.0;
        };

        double multiplier = 1.0;
        if (isOvercharged(level, vanillaMaxLevel)) {
            multiplier = c.overchargedMultiplier();
        } else if (isTreasureKey(key) || cursed) {
            multiplier = c.treasureMultiplier();
        }

        double discount = computeJobDiscountRate(sorcererLevel, blacksmithLevel, c);
        return Math.max(0.0, Math.round(base * multiplier * (1.0 - discount)));
    }

    public static double computeArcaneAnvilFee(int sorcererLevel, int blacksmithLevel, PricingConfig cfg) {
        PricingConfig c = cfg != null ? cfg : PricingConfig.defaults();
        if (c.arcaneAnvilFeeSoles() <= 0.0) {
            return 0.0;
        }
        double discount = computeJobDiscountRate(sorcererLevel, blacksmithLevel, c);
        return Math.max(0.0, Math.round(c.arcaneAnvilFeeSoles() * (1.0 - discount)));
    }

    public static boolean isExtractTierAllowed(ExtractTier tier, boolean sourceIsBook, int enchantCount) {
        if (tier == null || enchantCount < 1) {
            return false;
        }
        return switch (tier) {
            case SACRIFICE -> enchantCount >= 1;
            case STANDARD -> !sourceIsBook && enchantCount >= 1;
            case SURGICAL -> enchantCount >= 2;
        };
    }

    public static int computeArcaneAnvilXpCost(int vanillaCost, int leftPriorWorkPenalty, int rightPriorWorkPenalty) {
        if (vanillaCost <= 0) {
            return 0;
        }
        int penalty = Math.max(0, leftPriorWorkPenalty) + Math.max(0, rightPriorWorkPenalty);
        return Math.max(1, vanillaCost - penalty);
    }
}
