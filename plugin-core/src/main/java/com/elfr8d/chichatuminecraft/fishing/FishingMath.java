package com.elfr8d.chichatuminecraft.fishing;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Pure deterministic math helpers for custom fishing, weight pricing, Nether lava fishing,
 * La Rinconada overcharged books, fish shop daily caps, and Infernal Fisher upgrade discounts.
 * Zero Bukkit/Paper RegistryAccess dependencies so it is 100% JUnit 5 testable.
 */
public final class FishingMath {

    public static final double MIN_WEIGHT_MULT = 0.50;
    public static final double MAX_WEIGHT_MULT = 2.20;
    public static final double MAX_INFERNAL_DISCOUNT = 0.75;

    public static final double[] DEFAULT_FISH_SHOP_DAILY_CAPS = {
        2000.0, 3500.0, 5000.0, 6500.0, 8000.0, 9500.0,
        11000.0, 12500.0, 14000.0, 15500.0, 17500.0, 20000.0
    };

    public enum SizeTier {
        PEQUENO("Pequeño", "<#94A3B8>"),
        NORMAL("Normal", "<#CBD5E1>"),
        GRANDE("Grande", "<#38BDF8>"),
        TROFEO("★ Trofeo", "<#FACC15>");

        private final String displayName;
        private final String colorTag;

        SizeTier(String displayName, String colorTag) {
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

    public enum NetherLootOutcome {
        CUSTOM_FISH,
        COOKED_OVERWORLD_FISH,
        NETHER_ITEM,
        NETHERITE_SCRAP
    }

    public enum RinconadaLootOutcome {
        CUSTOM_FISH,
        ENCHANTED_BOOK,
        OVERCHARGED_BOOK,
        VANILLA_FALLBACK
    }

    private FishingMath() {}

    /**
     * Rolls a fish weight using a bell-curved blend of two uniform samples in [0, 1)
     * with a gentle right tail for trophy catches, strictly clamped to [0.50x, 2.20x] average.
     */
    public static double rollWeightKg(double avgWeightKg, double u1, double u2) {
        if (!Double.isFinite(avgWeightKg) || avgWeightKg <= 0.0) {
            return 0.10;
        }
        double a = clamp01(u1);
        double b = clamp01(u2);
        double tri = (a + b) * 0.5; // centered around 0.5
        // Smooth mapping: center (~0.5) -> ~1.0x, low (0.0) -> 0.50x, high (1.0) -> 2.20x with slight trophy tail
        double mult;
        if (tri <= 0.5) {
            mult = MIN_WEIGHT_MULT + (tri / 0.5) * (1.0 - MIN_WEIGHT_MULT);
        } else {
            double t = (tri - 0.5) / 0.5;
            mult = 1.0 + Math.pow(t, 1.35) * (MAX_WEIGHT_MULT - 1.0);
        }
        mult = Math.max(MIN_WEIGHT_MULT, Math.min(MAX_WEIGHT_MULT, mult));
        double raw = Math.round(avgWeightKg * mult * 100.0) / 100.0;
        double minKg = Math.max(0.01, Math.round(avgWeightKg * MIN_WEIGHT_MULT * 100.0) / 100.0);
        double maxKg = Math.max(minKg, Math.round(avgWeightKg * MAX_WEIGHT_MULT * 100.0) / 100.0);
        return Math.max(minKg, Math.min(maxKg, raw));
    }

    /**
     * Computes exact Pescadería sell price: basePrice * (weightKg / avgWeightKg), rounded to 2 decimals.
     */
    public static double computeWeightSellPrice(double basePrice, double avgWeightKg, double weightKg) {
        if (!Double.isFinite(basePrice) || basePrice <= 0.0
            || !Double.isFinite(avgWeightKg) || avgWeightKg <= 0.0
            || !Double.isFinite(weightKg) || weightKg <= 0.0) {
            return 0.01;
        }
        double scaled = basePrice * (weightKg / avgWeightKg);
        return Math.max(0.01, Math.round(scaled * 100.0) / 100.0);
    }

    public static SizeTier classifyWeightTier(double weightKg, double avgWeightKg) {
        if (!Double.isFinite(weightKg) || !Double.isFinite(avgWeightKg) || avgWeightKg <= 0.0) {
            return SizeTier.NORMAL;
        }
        double ratio = weightKg / avgWeightKg;
        if (ratio >= 1.80) return SizeTier.TROFEO;
        if (ratio >= 1.35) return SizeTier.GRANDE;
        if (ratio < 0.80) return SizeTier.PEQUENO;
        return SizeTier.NORMAL;
    }

    /**
     * Independent Pescadería Chicha daily cap scaling with fisher level (0..11).
     */
    public static double computeFishDailyCap(int fisherLevel, double[] capsByLevel) {
        double[] table = (capsByLevel != null && capsByLevel.length > 0)
            ? capsByLevel
            : DEFAULT_FISH_SHOP_DAILY_CAPS;
        int idx = Math.max(0, Math.min(table.length - 1, fisherLevel));
        double cap = table[idx];
        return (Double.isFinite(cap) && cap > 0.0) ? cap : DEFAULT_FISH_SHOP_DAILY_CAPS[Math.min(idx, DEFAULT_FISH_SHOP_DAILY_CAPS.length - 1)];
    }

    public static double computeInfernalUpgradeDiscount(
        boolean caughtRare,
        boolean caughtEpic,
        boolean caughtLegendary,
        double rareDisc,
        double epicDisc,
        double legDisc
    ) {
        double sum = 0.0;
        if (caughtRare && Double.isFinite(rareDisc) && rareDisc > 0.0) sum += rareDisc;
        if (caughtEpic && Double.isFinite(epicDisc) && epicDisc > 0.0) sum += epicDisc;
        if (caughtLegendary && Double.isFinite(legDisc) && legDisc > 0.0) sum += legDisc;
        return Math.max(0.0, Math.min(MAX_INFERNAL_DISCOUNT, sum));
    }

    public static double computeInfernalUpgradeCost(
        double baseCost,
        boolean caughtRare,
        boolean caughtEpic,
        boolean caughtLegendary,
        double rareDisc,
        double epicDisc,
        double legDisc
    ) {
        double safeBase = (Double.isFinite(baseCost) && baseCost > 0.0) ? baseCost : 0.0;
        double disc = computeInfernalUpgradeDiscount(caughtRare, caughtEpic, caughtLegendary, rareDisc, epicDisc, legDisc);
        return Math.max(0.0, Math.round(safeBase * (1.0 - disc) * 100.0) / 100.0);
    }

    /**
     * Computes normalized rarity probabilities summing strictly to 1.0,
     * shifting weight from COMUN toward RARO/EPICO/LEGENDARIO as luckScore increases.
     */
    public static Map<FishRarity, Double> computeRarityOdds(double luckScore) {
        double luck = (Double.isFinite(luckScore) && luckScore > 0.0) ? Math.min(10.0, luckScore) : 0.0;
        double wCommon = Math.max(22.0, FishRarity.COMUN.defaultWeight() - luck * 2.4);
        double wRare = FishRarity.RARO.defaultWeight() + luck * 1.2;
        double wEpic = FishRarity.EPICO.defaultWeight() + luck * 0.8;
        double wLeg = FishRarity.LEGENDARIO.defaultWeight() + luck * 0.4;
        double total = wCommon + wRare + wEpic + wLeg;

        EnumMap<FishRarity, Double> map = new EnumMap<>(FishRarity.class);
        map.put(FishRarity.COMUN, wCommon / total);
        map.put(FishRarity.RARO, wRare / total);
        map.put(FishRarity.EPICO, wEpic / total);
        map.put(FishRarity.LEGENDARIO, wLeg / total);
        return Collections.unmodifiableMap(map);
    }

    public static FishRarity rollRarity(double luckScore, double roll01) {
        Map<FishRarity, Double> odds = computeRarityOdds(luckScore);
        double cursor = 0.0;
        double r = clamp01(roll01);
        for (FishRarity rarity : FishRarity.values()) {
            cursor += odds.getOrDefault(rarity, 0.0);
            if (r < cursor) {
                return rarity;
            }
        }
        return FishRarity.LEGENDARIO;
    }

    public static double computeNetheriteScrapChance(double baseChance, double luckScore, double maxChance) {
        double safeBase = (Double.isFinite(baseChance) && baseChance > 0.0) ? baseChance : 0.0;
        double safeMax = (Double.isFinite(maxChance) && maxChance >= safeBase) ? maxChance : safeBase;
        double luck = (Double.isFinite(luckScore) && luckScore > 0.0) ? luckScore : 0.0;
        return Math.min(safeMax, safeBase + luck * 0.0015);
    }

    /**
     * Overcharged Books (+1) are STRICTLY exclusive to La Rinconada within fishing:
     * returns 0.0 everywhere else, inside Cúpula Blanca safe zone, in non-open water, or under anti-AFK block.
     */
    public static double computeOverchargedBookChance(
        FishDimension dim,
        boolean outsideSafeZone,
        boolean openWater,
        boolean antiAfkBlocked,
        double baseChance,
        double luckScore,
        double maxChance
    ) {
        if (dim != FishDimension.RINCONADA || !outsideSafeZone || !openWater || antiAfkBlocked) {
            return 0.0;
        }
        double safeBase = (Double.isFinite(baseChance) && baseChance > 0.0) ? baseChance : 0.0;
        double safeMax = (Double.isFinite(maxChance) && maxChance >= safeBase) ? maxChance : safeBase;
        double luck = (Double.isFinite(luckScore) && luckScore > 0.0) ? luckScore : 0.0;
        return Math.min(safeMax, safeBase + luck * 0.0012);
    }

    public static NetherLootOutcome rollNetherOutcome(
        double fishChance,
        double cookedChance,
        double scrapChance,
        boolean antiAfkBlocked,
        double roll01
    ) {
        double r = clamp01(roll01);
        double effectiveScrap = antiAfkBlocked ? 0.0 : Math.max(0.0, scrapChance);
        double effectiveFish = antiAfkBlocked ? 0.0 : Math.max(0.0, fishChance);
        double effectiveCooked = Math.max(0.0, cookedChance);

        double cursor = effectiveScrap;
        if (r < cursor) return NetherLootOutcome.NETHERITE_SCRAP;
        cursor += effectiveFish;
        if (r < cursor) return NetherLootOutcome.CUSTOM_FISH;
        cursor += effectiveCooked;
        if (r < cursor) return NetherLootOutcome.COOKED_OVERWORLD_FISH;
        return NetherLootOutcome.NETHER_ITEM;
    }

    public static RinconadaLootOutcome rollRinconadaOutcome(
        double fishChance,
        double enchantedBookChance,
        double overchargedBookChance,
        boolean antiAfkBlocked,
        double roll01
    ) {
        if (antiAfkBlocked) {
            return RinconadaLootOutcome.VANILLA_FALLBACK;
        }
        double r = clamp01(roll01);
        double cursor = Math.max(0.0, overchargedBookChance);
        if (r < cursor) return RinconadaLootOutcome.OVERCHARGED_BOOK;
        cursor += Math.max(0.0, enchantedBookChance);
        if (r < cursor) return RinconadaLootOutcome.ENCHANTED_BOOK;
        cursor += Math.max(0.0, fishChance);
        if (r < cursor) return RinconadaLootOutcome.CUSTOM_FISH;
        return RinconadaLootOutcome.VANILLA_FALLBACK;
    }

    private static double clamp01(double v) {
        if (!Double.isFinite(v)) return 0.0;
        return Math.max(0.0, Math.min(0.999999999, v));
    }
}
