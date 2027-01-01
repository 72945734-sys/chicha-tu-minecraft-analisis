package com.elfr8d.chichatuminecraft.combat;

import java.util.UUID;

/**
 * Fórmulas puras de Power Score (0–100), detección de abuso PvP, bounty acumulado diferido,
 * deuda negativa, escalado de detección/bonos de Choro y Asesino, sorteo de refuerzos 1–3,
 * reparto de devolución de robo y pasivas PvE de Choro / Rondero-Policía.
 * Sin imports de Bukkit/Paper para pruebas JUnit 5 directas.
 */
public final class PvpPowerScoreMath {

    public static final int MAX_RANK_POINTS = 30;
    public static final int MAX_PROGRESS_POINTS = 20;
    public static final int MAX_GEAR_POINTS = 50;
    public static final int DEFAULT_FAIR_GAP = 25;
    public static final int DEFAULT_SEVERE_GAP = 45;
    public static final int DEFAULT_VETERAN_FLOOR = 60;

    public static final long NORMAL_LOCK_SECONDS = 40L * 60L;       // 40 min online
    public static final long REPEAT_VICTIM_LOCK_SECONDS = 80L * 60L; // 1h 20m online
    public static final long SELF_DEFENSE_WINDOW_MS = 60_000L;       // 60s
    public static final long ASSASSIN_FORCED_DUEL_IMMUNITY_MS = 3L * 3600L * 1000L; // 3h
    public static final long CRIMINAL_ALERT_ESCAPE_LOCK_SEC = 60L;   // 60s

    public static final double DEFAULT_SERVER_BONUS_MIN = 200.0;
    public static final double DEFAULT_SERVER_BONUS_MAX = 500.0;

    public enum AbuseLevel {
        FAIR,
        MODERATE_ABUSE,
        SEVERE_ABUSE
    }

    public record RefundSplit(double victimSoles, double lawSoles) {}

    private PvpPowerScoreMath() {}

    public static int computeRankPoints(int rankLevel) {
        int clamped = Math.max(0, Math.min(5, rankLevel));
        return clamped * 6; // N0=0, N1=6, N2=12, N3=18, N4=24, N5=30
    }

    public static int computeProgressPoints(int topJobsLevelSum, int bossKills) {
        int jobPts = Math.max(0, topJobsLevelSum) / 2;
        int bossPts = Math.min(8, Math.max(0, bossKills) * 2);
        return Math.min(MAX_PROGRESS_POINTS, jobPts + bossPts);
    }

    /** Usa el máximo entre armadura y arma/báculo para impedir el exploit de desvestirse. */
    public static int computeGearPoints(int armorTierScore, int weaponTierScore) {
        int best = Math.max(Math.max(0, armorTierScore), Math.max(0, weaponTierScore));
        return Math.min(MAX_GEAR_POINTS, best);
    }

    public static int computeTotalPowerScore(
        int rankLevel,
        int topJobsLevelSum,
        int bossKills,
        int armorTierScore,
        int weaponTierScore
    ) {
        int sum = computeRankPoints(rankLevel)
            + computeProgressPoints(topJobsLevelSum, bossKills)
            + computeGearPoints(armorTierScore, weaponTierScore);
        return Math.max(0, Math.min(100, sum));
    }

    public static AbuseLevel classifyGap(
        int attackerScore,
        int victimScore,
        int fairThreshold,
        int veteranFloor,
        int severeThreshold
    ) {
        if (victimScore >= veteranFloor) {
            return AbuseLevel.FAIR;
        }
        int gap = attackerScore - victimScore;
        if (gap <= fairThreshold) {
            return AbuseLevel.FAIR;
        }
        if (gap > severeThreshold) {
            return AbuseLevel.SEVERE_ABUSE;
        }
        return AbuseLevel.MODERATE_ABUSE;
    }

    /**
     * El Asesino puede iniciar duelo forzado salvo en brechas extremas (veterano vs. novato).
     */
    public static boolean canAssassinForceDuel(int attackerScore, int victimScore, int extremeGapThreshold) {
        if (victimScore >= DEFAULT_VETERAN_FLOOR) {
            return true;
        }
        return (attackerScore - victimScore) <= extremeGapThreshold;
    }

    /**
     * Incremento acumulado de bounty por strike:
     * Strike 1: 1,000 + 2% · Strike 2: 2,000 + 4% · Strike 3: 4,000 + 6% · Strike 4+: 5,000 + 8%
     */
    public static double computeAbuseBountyIncrement(int strikeNumber, double attackerBalance, double maxPerStrike) {
        int strike = Math.max(1, strikeNumber);
        double fixed;
        double pct;
        switch (strike) {
            case 1 -> {
                fixed = 1000.0;
                pct = 0.02;
            }
            case 2 -> {
                fixed = 2000.0;
                pct = 0.04;
            }
            case 3 -> {
                fixed = 4000.0;
                pct = 0.06;
            }
            default -> {
                fixed = 5000.0;
                pct = 0.08;
            }
        }
        double bal = Math.max(0.0, attackerBalance);
        double raw = fixed + (bal * pct);
        double capped = maxPerStrike > 0.0 ? Math.min(maxPerStrike, raw) : raw;
        return round2(Math.max(0.0, capped));
    }

    public static double accumulateBounty(double currentBounty, double increment, double maxTotalBounty) {
        double sum = Math.max(0.0, currentBounty) + Math.max(0.0, increment);
        double capped = maxTotalBounty > 0.0 ? Math.min(maxTotalBounty, sum) : sum;
        return round2(capped);
    }

    public static double computeScaledDetectionChance(double baseChance, int powerGap) {
        double base = Math.max(0.0, Math.min(1.0, baseChance));
        if (powerGap <= 0) {
            return base;
        }
        double boosted = base + (powerGap * 0.014);
        return Math.max(base, Math.min(0.98, round4(boosted)));
    }

    public static double computeServerBonusBounty(int powerGap, double minBonus, double maxBonus) {
        if (powerGap <= 0) {
            return 0.0;
        }
        double lo = Math.max(0.0, minBonus);
        double hi = Math.max(lo, maxBonus);
        double t = Math.min(1.0, powerGap / 50.0);
        return round2(lo + (hi - lo) * t);
    }

    /**
     * Sorteo ponderado de cupos policiales (1, 2 o 3):
     * - Brecha leve: 70% -> 1, 25% -> 2, 5% -> 3
     * - Brecha media o bounty >= 4,000: 40% -> 1, 45% -> 2, 15% -> 3
     * - Brecha grave o bounty >= 8,000: 15% -> 1, 45% -> 2, 40% -> 3
     */
    public static int rollOfficerSlots(int powerGap, double totalBounty, double roll01) {
        double r = Math.max(0.0, Math.min(0.999999, roll01));
        if (powerGap > DEFAULT_SEVERE_GAP || totalBounty >= 8000.0) {
            if (r < 0.15) return 1;
            if (r < 0.60) return 2;
            return 3;
        }
        if (powerGap > DEFAULT_FAIR_GAP || totalBounty >= 4000.0) {
            if (r < 0.40) return 1;
            if (r < 0.85) return 2;
            return 3;
        }
        if (r < 0.70) return 1;
        if (r < 0.95) return 2;
        return 3;
    }

    /**
     * Anti-lavado de bounty: rechaza auto-kill, mismo clan o misma IP.
     */
    public static boolean isValidBountyClaim(
        UUID killer,
        UUID victim,
        boolean sameClan,
        String killerIp,
        String victimIp
    ) {
        if (killer == null || victim == null || killer.equals(victim) || sameClan) {
            return false;
        }
        String kIp = normalizeIp(killerIp);
        String vIp = normalizeIp(victimIp);
        return kIp.isEmpty() || vIp.isEmpty() || !kIp.equals(vIp);
    }

    public static String normalizeIp(String rawIp) {
        if (rawIp == null) return "";
        String s = rawIp.trim();
        if (s.startsWith("/")) s = s.substring(1);
        int colon = s.indexOf(':');
        if (colon > 0 && s.indexOf(':', colon + 1) < 0) {
            s = s.substring(0, colon);
        }
        return s.toLowerCase();
    }

    /**
     * Reparto de lo robado cuando capturan/matan a un Choro descubierto:
     * - Solo víctima: 100% víctima
     * - Solo Rondero/Policía: 50% víctima / 50% policía
     * - Ambos hicieron daño: proporcional al daño realizado
     */
    public static RefundSplit computeStolenRefundSplit(double stolenAmount, double victimDamage, double lawDamage) {
        double stolen = Math.max(0.0, stolenAmount);
        if (stolen <= 0.0) {
            return new RefundSplit(0.0, 0.0);
        }
        double vDmg = Math.max(0.0, victimDamage);
        double lDmg = Math.max(0.0, lawDamage);
        if (vDmg > 0.0 && lDmg <= 0.0) {
            return new RefundSplit(round2(stolen), 0.0);
        }
        if (vDmg <= 0.0 && lDmg > 0.0) {
            double half = round2(stolen * 0.5);
            return new RefundSplit(half, round2(stolen - half));
        }
        if (vDmg > 0.0 && lDmg > 0.0) {
            double victimShare = round2(stolen * (vDmg / (vDmg + lDmg)));
            return new RefundSplit(victimShare, round2(stolen - victimShare));
        }
        double half = round2(stolen * 0.5);
        return new RefundSplit(half, round2(stolen - half));
    }

    /** Pasiva PvE de Choro ("Mano Larga"): Nv.1-2 = 0%, Nv.3+ = +3%/nivel (máx. 21%). */
    public static double computeChoroManoLargaChance(int choroLevel) {
        if (choroLevel < 3) return 0.0;
        return Math.min(0.21, round4((choroLevel - 2) * 0.03));
    }

    /** Looting extra exclusivo de Rondero/Policía contra Illagers/mobs de Raid. */
    public static int computeLawRaidLootingExtra(int lawLevel) {
        if (lawLevel <= 0) return 0;
        return Math.min(3, 1 + (lawLevel - 1) / 3);
    }

    /** Recompensa estimada del Tabloide de Asesino según Power Score del objetivo. */
    public static double computeAssassinTabloidReward(int targetScore, double minPay, double maxPay) {
        int clamped = Math.max(0, Math.min(100, targetScore));
        double lo = Math.max(0.0, minPay);
        double hi = Math.max(lo, maxPay);
        return round2(lo + (hi - lo) * (clamped / 100.0));
    }

    public static double computeNetBalanceDisplay(double vaultBalance, double debt) {
        return round2(vaultBalance - Math.max(0.0, debt));
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
