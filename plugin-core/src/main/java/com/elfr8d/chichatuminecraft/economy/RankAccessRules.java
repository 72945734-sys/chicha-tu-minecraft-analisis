package com.elfr8d.chichatuminecraft.economy;

/**
 * Pure static rank-gating rules (zero Bukkit/LuckPerms dependencies for JUnit 5).
 */
public final class RankAccessRules {

    public static final int MAX_RANK_LEVEL = 5;
    public static final int CRAFTING_TABLE_MIN_RANK = 2;

    private RankAccessRules() {}

    public static boolean meetsRankLevel(int rankLevel, int requiredLevel) {
        return rankLevel >= requiredLevel;
    }

    public static boolean hasAtLeastRankLevel(int dbRankLevel, boolean hasRankPermission, int requiredLevel) {
        return meetsRankLevel(dbRankLevel, requiredLevel) || hasRankPermission;
    }

    public static boolean hasCraftingTableUnlock(int dbRankLevel, boolean hasRankPermission) {
        return hasAtLeastRankLevel(dbRankLevel, hasRankPermission, CRAFTING_TABLE_MIN_RANK);
    }

    public static String rankLevelPermissionNode(int level) {
        return "ctm.rank.level." + level;
    }

    public enum CosmeticPurchaseDenial {
        NONE,
        ALREADY_OWNED,
        RANK_TOO_LOW,
        BOSS_KILL_REQUIRED,
        INSUFFICIENT_SOLES
    }

    public record CosmeticPurchaseCheck(
        boolean allowed,
        CosmeticPurchaseDenial denial,
        int requiredRank,
        double missingSoles
    ) {}

    public static boolean meetsCosmeticRank(int dbRankLevel, boolean hasRankPermission, int requiredRank, boolean isAdmin) {
        if (isAdmin || requiredRank <= 0) return true;
        return hasAtLeastRankLevel(dbRankLevel, hasRankPermission, requiredRank);
    }

    /**
     * Pure hybrid unlock/purchase rule: requires both minimum noble rank (or admin/perm) and S/ balance.
     */
    public static CosmeticPurchaseCheck evaluateCosmeticPurchase(
        boolean alreadyOwned,
        int dbRankLevel,
        boolean hasRankPermission,
        int requiredRank,
        boolean requiresBossKill,
        int totalBossKills,
        double balanceSoles,
        double priceSoles,
        boolean isAdmin
    ) {
        if (alreadyOwned) {
            return new CosmeticPurchaseCheck(false, CosmeticPurchaseDenial.ALREADY_OWNED, requiredRank, 0.0);
        }
        if (!meetsCosmeticRank(dbRankLevel, hasRankPermission, requiredRank, isAdmin)) {
            return new CosmeticPurchaseCheck(false, CosmeticPurchaseDenial.RANK_TOO_LOW, requiredRank, 0.0);
        }
        if (!isAdmin && requiresBossKill && totalBossKills <= 0) {
            return new CosmeticPurchaseCheck(false, CosmeticPurchaseDenial.BOSS_KILL_REQUIRED, requiredRank, 0.0);
        }
        double safePrice = Double.isFinite(priceSoles) ? Math.max(0.0, priceSoles) : 0.0;
        double safeBalance = Double.isFinite(balanceSoles) ? Math.max(0.0, balanceSoles) : 0.0;
        if (!isAdmin && safeBalance + 1e-6 < safePrice) {
            return new CosmeticPurchaseCheck(false, CosmeticPurchaseDenial.INSUFFICIENT_SOLES, requiredRank, safePrice - safeBalance);
        }
        return new CosmeticPurchaseCheck(true, CosmeticPurchaseDenial.NONE, requiredRank, 0.0);
    }
}
