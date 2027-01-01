package com.elfr8d.chichatuminecraft.sorcery.core;

import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath;

import java.util.List;
import java.util.Map;

/**
 * Fórmulas de balance T1–T5, multi-hit, PvP cap, cooldown y especificaciones de varitas/báculos/grimorios.
 * Cero dependencias de Bukkit/Paper (SPEC_SORCERY §4 y §5.4).
 */
public final class SorceryMath {

    public static final double MAX_PVE_DAMAGE_PER_CAST_PER_TARGET = 240.0;
    public static final double MAX_PVP_DAMAGE_PER_CAST_PER_TARGET = 24.0;
    public static final double PVP_DAMAGE_RATIO = 0.25;
    public static final double MAX_COST_REDUCTION_RATIO = 0.50;
    public static final double MAX_RADIUS = 7.5;
    public static final double MAX_IMPULSE = 1.8;
    public static final double MAX_CC_SECONDS_PVE = 4.0;
    public static final double MAX_CC_SECONDS_PVP = 2.0;
    public static final long PVP_CC_IMMUNITY_MS = 4_000L;
    public static final double TELEGRAPH_THRESHOLD_PVE = 60.0;
    public static final double OVERLOAD_DEFICIT_THRESHOLD = 80.0;
    public static final int ABSOLUTE_OPS_LIMIT = 64;
    public static final int ABSOLUTE_MAX_PROJECTILES = 12;
    public static final int ABSOLUTE_MAX_DEPTH = 2;
    public static final int ABSOLUTE_MAX_TARGETS = 16;
    public static final int MAX_LOOP_DURATION_TICKS = 300; // 15s

    private static final double[] TIER_DMG_MULT = {1.00, 1.45, 2.10, 3.00, 4.30};
    private static final double[] TIER_MANA_MULT = {1.00, 1.40, 2.00, 2.85, 4.00};
    private static final double[] TIER_RADIUS_MULT = {1.00, 1.10, 1.20, 1.35, 1.50};
    private static final double[] TIER_DURATION_MULT = {1.00, 1.15, 1.30, 1.45, 1.60};
    private static final double[] TIER_IMPULSE_MULT = {1.00, 1.10, 1.20, 1.30, 1.40};
    private static final double[] MULTIHIT_SCALE = {1.00, 0.75, 0.55, 0.40};

    public record StaffSpec(
        String id,
        String displayName,
        int tier,
        int maxSlots,
        int opsLimit,
        int maxRegisters,
        boolean allowsLoop,
        double bonusMana,
        double bonusRegenPerSec,
        double powerBonus,
        double costReduction,
        int essenceSlots,
        int savedSpells,
        double meditationRegenPerSec
    ) {}

    public record GrimoireSpec(
        String id,
        String displayName,
        int tier,
        double bonusMana,
        double bonusRegenPerSec,
        int quickScrollSlots
    ) {}

    public static final List<StaffSpec> STAFFS = List.of(
        new StaffSpec("ctm:algarrobo_wand", "Varita de Algarrobo", 1, 6, 16, 0, false, 15.0, 0.5, 0.00, 0.00, 0, 1, 20.0),
        new StaffSpec("ctm:copper_amethyst_wand", "Varita de Cobre y Amatista", 2, 9, 24, 1, false, 25.0, 0.8, 0.05, 0.05, 1, 2, 22.0),
        new StaffSpec("ctm:cobalt_staff", "Bastón de Cobalto", 3, 14, 36, 2, false, 40.0, 1.2, 0.10, 0.12, 1, 2, 25.0),
        new StaffSpec("ctm:sulfur_staff", "Báculo de Azufre", 3, 14, 38, 2, false, 35.0, 1.0, 0.12, 0.10, 2, 3, 25.0),
        new StaffSpec("ctm:tunche_staff", "Báculo Silbante", 4, 16, 46, 2, false, 55.0, 1.8, 0.15, 0.15, 2, 3, 27.0),
        new StaffSpec("ctm:muki_scepter", "Cetro de Osmio del Muki", 4, 20, 64, 3, true, 65.0, 2.4, 0.18, 0.18, 2, 4, 27.0),
        new StaffSpec("ctm:amaru_staff", "Báculo de Amaru", 5, 24, 64, 3, true, 80.0, 3.0, 0.25, 0.25, 3, 4, 30.0)
    );

    public static final List<GrimoireSpec> GRIMOIRES = List.of(
        new GrimoireSpec("ctm:grimoire_apprentice", "Grimorio de Aprendiz", 1, 20.0, 1.0, 1),
        new GrimoireSpec("ctm:grimoire_cobalt", "Grimorio de Cobalto", 2, 40.0, 1.8, 1),
        new GrimoireSpec("ctm:grimoire_titanium", "Grimorio de Titanio", 3, 65.0, 2.8, 2),
        new GrimoireSpec("ctm:grimoire_osmium", "Grimorio de Osmio", 4, 90.0, 3.8, 2),
        new GrimoireSpec("ctm:grimoire_eclipse_iridium", "Grimorio de Iridio Oscuro", 5, 120.0, 5.0, 3)
    );

    private static final Map<String, StaffSpec> STAFF_BY_ID = STAFFS.stream()
        .collect(java.util.stream.Collectors.toUnmodifiableMap(StaffSpec::id, s -> s));

    private static final Map<String, GrimoireSpec> GRIMOIRE_BY_ID = GRIMOIRES.stream()
        .collect(java.util.stream.Collectors.toUnmodifiableMap(GrimoireSpec::id, g -> g));

    private SorceryMath() {}

    public static StaffSpec getStaffSpec(String customId) {
        return customId == null ? null : STAFF_BY_ID.get(customId);
    }

    public static GrimoireSpec getGrimoireSpec(String customId) {
        return customId == null ? null : GRIMOIRE_BY_ID.get(customId);
    }

    public static boolean isStaffOrWand(String customId) {
        return getStaffSpec(customId) != null;
    }

    public static boolean isGrimoire(String customId) {
        return getGrimoireSpec(customId) != null;
    }

    public static int clampTier(int tier) {
        return Math.max(1, Math.min(5, tier));
    }

    public static double tierDamageMultiplier(int tier) {
        return TIER_DMG_MULT[clampTier(tier) - 1];
    }

    public static double tierManaMultiplier(int tier) {
        return TIER_MANA_MULT[clampTier(tier) - 1];
    }

    public static double tierRadiusMultiplier(int tier) {
        return TIER_RADIUS_MULT[clampTier(tier) - 1];
    }

    public static double tierDurationMultiplier(int tier) {
        return TIER_DURATION_MULT[clampTier(tier) - 1];
    }

    public static double tierImpulseMultiplier(int tier) {
        return TIER_IMPULSE_MULT[clampTier(tier) - 1];
    }

    public static double multiHitScale(int hitIndex) {
        return MULTIHIT_SCALE[Math.max(0, Math.min(MULTIHIT_SCALE.length - 1, hitIndex))];
    }

    public static double computeScaledRadius(double baseRadius, int tier) {
        return Math.min(MAX_RADIUS, Math.max(0.5, baseRadius * tierRadiusMultiplier(tier)));
    }

    public static double computeScaledImpulse(double baseImpulse, int tier) {
        return Math.min(MAX_IMPULSE, Math.max(0.1, baseImpulse * tierImpulseMultiplier(tier)));
    }

    public static double computeScaledCcSeconds(double baseSeconds, int tier, boolean pvp) {
        double scaled = baseSeconds * tierDurationMultiplier(tier);
        return Math.min(pvp ? MAX_CC_SECONDS_PVP : MAX_CC_SECONDS_PVE, Math.max(0.25, scaled));
    }

    public static double computeStepManaCost(double baseMana, int tier, double totalReductionRatio) {
        if (baseMana <= 0.0) {
            return 0.0;
        }
        double scaled = baseMana * tierManaMultiplier(tier);
        double clampedRed = Math.max(0.0, Math.min(MAX_COST_REDUCTION_RATIO, totalReductionRatio));
        return Math.max(1.0, Math.round(scaled * (1.0 - clampedRed) * 10.0) / 10.0);
    }

    public static double computePveDamage(
        double baseDmg,
        int tier,
        double staffPowerBonus,
        double essenceBonus,
        double armorImbueBonus,
        int hitIndex,
        double alreadyDealtToTarget
    ) {
        if (baseDmg <= 0.0) {
            return 0.0;
        }
        double remaining = Math.max(0.0, MAX_PVE_DAMAGE_PER_CAST_PER_TARGET - Math.max(0.0, alreadyDealtToTarget));
        if (remaining <= 0.0) {
            return 0.0;
        }
        double raw = baseDmg
            * tierDamageMultiplier(tier)
            * (1.0 + Math.max(0.0, staffPowerBonus))
            * (1.0 + Math.max(0.0, essenceBonus))
            * (1.0 + Math.max(0.0, armorImbueBonus));
        double finalDmg = raw * multiHitScale(hitIndex);
        return Math.min(remaining, Math.round(finalDmg * 100.0) / 100.0);
    }

    public static double computePvpDamage(double pveDamage, double alreadyDealtPvpToTarget) {
        if (pveDamage <= 0.0) {
            return 0.0;
        }
        double remaining = Math.max(0.0, MAX_PVP_DAMAGE_PER_CAST_PER_TARGET - Math.max(0.0, alreadyDealtPvpToTarget));
        if (remaining <= 0.0) {
            return 0.0;
        }
        double scaled = pveDamage * PVP_DAMAGE_RATIO;
        return Math.min(remaining, Math.round(scaled * 100.0) / 100.0);
    }

    public static long computeCooldownMs(int opsExecuted, int maxTier, int extraMulticastCopies, int manaOverflowLevel) {
        int ops = Math.max(0, opsExecuted);
        int tier = clampTier(maxTier);
        int extra = Math.max(0, extraMulticastCopies);
        long baseCd = 600L + (ops * 120L) + (tier * 1200L) + (extra * 900L);
        long clamped = Math.max(600L, Math.min(30_000L, baseCd));
        return BotanyCombatMath.applyManaOverflowCooldown(clamped, manaOverflowLevel);
    }

    // ==================== FASE 4: BALANCE PVP POR RANGO, COOLDOWNS POR CATEGORÍA Y UTILIDADES ====================

    public enum SpellCooldownCategory {
        UTILITY(0.45, 500L, 6_000L),
        CONTROL(0.70, 800L, 18_000L),
        OFFENSIVE(0.80, 600L, 24_000L);

        private final double multiplier;
        private final long minMs;
        private final long maxMs;

        SpellCooldownCategory(double multiplier, long minMs, long maxMs) {
            this.multiplier = multiplier;
            this.minMs = minMs;
            this.maxMs = maxMs;
        }

        public double multiplier() { return multiplier; }
        public long minMs() { return minMs; }
        public long maxMs() { return maxMs; }
    }

    public enum ScrollExtractResult {
        OK,
        DENIED_SEALED,
        DENIED_COPY,
        DENIED_PARTIAL_CHARGES,
        DENIED_EMPTY
    }

    /** Escalado histórico (conservado por compatibilidad de referencia; ya no recorta daño PvP). */
    public static final double[] RANK_PVP_FACTORS = {0.15, 0.25, 0.40, 0.60, 0.80, 1.00};
    public static final double PVP_UNRESTRICTED_BASE_RATIO = 0.45;
    public static final double PVP_OPEN_WORLD_RATIO = 0.45;
    public static final double PVP_SOFT_KNEE = 28.0;
    public static final double PVP_ABOVE_KNEE_SLOPE = 0.35;
    public static final double MAX_UNRESTRICTED_RAW_PVP_PER_CAST = 52.0;

    public static final long OFFENSIVE_GCD_MS = 500L;
    public static final long WAND_SWITCH_WINDOW_MS = 3_000L;
    public static final int MAX_WAND_SWITCH_STACKS = 3;
    public static final double WAND_SWITCH_PENALTY_PER_STACK = 0.25;
    public static final long TELEPORT_MIN_COOLDOWN_MS = 1_800L;

    public static final int MAX_MANA_CRYSTAL_CORES = 5;
    public static final double MANA_PER_CRYSTAL_CORE = 20.0;
    public static final double REGEN_PER_CRYSTAL_CORE = 0.5;

    public static double rankPvpFactor(int rankLevel) {
        int idx = Math.max(0, Math.min(RANK_PVP_FACTORS.length - 1, rankLevel));
        return RANK_PVP_FACTORS[idx];
    }

    public static double effectivePvpRankFactor(int attackerRank, int victimRank, boolean unrestrictedPvp) {
        return 1.0;
    }

    public static double applyPvpSoftKnee(double rawPvp) {
        return Math.max(0.0, rawPvp);
    }

    /**
     * Calcula el daño mágico PvP proporcional sin caps artificiales ni factor de rango:
     * - En /duelo, domo forzado o arena ({@code unrestrictedPvp = true}): 100% del daño mágico real.
     * - En mundo libre ({@code unrestrictedPvp = false}): 45% fijo sin soft knee ni techo plano.
     * - Siempre aplica mitigación multiplicativa por Resistencia Mágica de Armor Trims (hasta 48%)
     *   y Resistencia Elemental de armadura imbuida (hasta 45%), menos penalización de Corrosión Arcana.
     */
    public static double computeBalancedPvpDamage(
        double pveDamage,
        double alreadyRawUnkneedPvp,
        int attackerRank,
        int victimRank,
        boolean unrestrictedPvp,
        double trimMagicResistance,
        double elementalArmorResistance,
        double corrosionResistReduction
    ) {
        if (pveDamage <= 0.0) return 0.0;
        double rawBase = unrestrictedPvp ? pveDamage : (pveDamage * PVP_OPEN_WORLD_RATIO);
        if (rawBase <= 0.0) return 0.0;

        double effTrim = Math.max(0.0, Math.min(0.48, trimMagicResistance));
        double effElem = Math.max(0.0, Math.min(SorceryElement.MAX_ARMOR_ELEMENT_RESISTANCE, elementalArmorResistance));
        double combinedMitigation = 1.0 - ((1.0 - effTrim) * (1.0 - effElem));
        double netMitigation = Math.max(-0.15, combinedMitigation - Math.max(0.0, Math.min(0.30, corrosionResistReduction)));
        double mitigated = rawBase * (1.0 - netMitigation);
        return Math.max(0.0, Math.round(mitigated * 100.0) / 100.0);
    }

    public static long computeCategoryCooldownMs(
        int opsExecuted,
        int maxTier,
        int extraMulticastCopies,
        int manaOverflowLevel,
        SpellCooldownCategory category,
        boolean hasTeleport
    ) {
        SpellCooldownCategory cat = category == null ? SpellCooldownCategory.OFFENSIVE : category;
        long raw = computeCooldownMs(opsExecuted, maxTier, extraMulticastCopies, 0);
        long minFloor = (cat == SpellCooldownCategory.UTILITY && hasTeleport)
            ? Math.max(cat.minMs(), TELEPORT_MIN_COOLDOWN_MS)
            : cat.minMs();
        long scaled = Math.round(raw * cat.multiplier());
        long clamped = Math.max(minFloor, Math.min(cat.maxMs(), scaled));
        return BotanyCombatMath.applyManaOverflowCooldown(clamped, manaOverflowLevel);
    }

    public static double computeWandSwitchManaMultiplier(int switchStacks) {
        int clamped = Math.max(0, Math.min(MAX_WAND_SWITCH_STACKS, switchStacks));
        return 1.0 + (clamped * WAND_SWITCH_PENALTY_PER_STACK);
    }

    public static ScrollExtractResult validateScrollExtraction(boolean sealed, boolean isCopy, int charges, int maxCharges) {
        if (sealed) return ScrollExtractResult.DENIED_SEALED;
        if (isCopy) return ScrollExtractResult.DENIED_COPY;
        if (maxCharges <= 0 || charges <= 0) return ScrollExtractResult.DENIED_EMPTY;
        if (charges < maxCharges) return ScrollExtractResult.DENIED_PARTIAL_CHARGES;
        return ScrollExtractResult.OK;
    }

    public static double computeSpellswordBaseDamage(double weaponAttackDamage) {
        double clamped = Math.max(1.0, Math.min(30.0, weaponAttackDamage));
        return Math.round((RuneType.TAJO_ARCANO.basePveDamage() + clamped * 0.65) * 100.0) / 100.0;
    }

    public static boolean isSafe3x3MineableBlockName(String materialName, boolean isCustomBlock) {
        if (isCustomBlock || materialName == null || materialName.isBlank()) return false;
        String m = materialName.toUpperCase(java.util.Locale.ROOT);
        if ("BUDDING_AMETHYST".equals(m) || "REINFORCED_DEEPSLATE".equals(m) || "BEDROCK".equals(m)
            || m.contains("OBSIDIAN") || m.contains("SHULKER") || m.contains("CHEST") || m.contains("BARREL")
            || m.contains("SPAWNER") || m.contains("VAULT") || m.contains("PORTAL") || m.contains("COMMAND")) {
            return false;
        }
        if (m.endsWith("_ORE") || (m.startsWith("RAW_") && m.endsWith("_BLOCK")) || m.endsWith("_TERRACOTTA")) {
            return true;
        }
        return switch (m) {
            case "STONE", "COBBLESTONE", "MOSSY_COBBLESTONE", "DEEPSLATE", "COBBLED_DEEPSLATE",
                 "TUFF", "ANDESITE", "DIORITE", "GRANITE", "CALCITE", "DRIPSTONE_BLOCK",
                 "SMOOTH_BASALT", "BASALT", "BLACKSTONE", "GILDED_BLACKSTONE", "NETHERRACK",
                 "END_STONE", "SANDSTONE", "RED_SANDSTONE", "PRISMARINE", "DARK_PRISMARINE",
                 "TERRACOTTA", "AMETHYST_BLOCK", "MAGMA_BLOCK" -> true;
            default -> false;
        };
    }

    public static List<int[]> compute3x3NeighborOffsets(int normalX, int normalY, int normalZ) {
        List<int[]> out = new java.util.ArrayList<>(8);
        if (normalY != 0) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) out.add(new int[]{dx, 0, dz});
                }
            }
        } else if (normalX != 0) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dy != 0 || dz != 0) out.add(new int[]{0, dy, dz});
                }
            }
        } else {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx != 0 || dy != 0) out.add(new int[]{dx, dy, 0});
                }
            }
        }
        return out;
    }

    public static boolean requiresTelegraph(double potentialPveDamage) {
        return potentialPveDamage >= TELEGRAPH_THRESHOLD_PVE;
    }

    public static int telegraphTicks(int maxTier) {
        return clampTier(maxTier) >= 5 ? 24 : 16;
    }

    public static boolean triggersOverload(double manaDeficit) {
        return manaDeficit >= OVERLOAD_DEFICIT_THRESHOLD;
    }
}
