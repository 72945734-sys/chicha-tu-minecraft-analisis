package com.elfr8d.chichatuminecraft.forging;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure static formulas, strict caps, cooldown evaluators, and anti-dupe validations
 * for all 14 Block 5C Forge Effects.
 *
 * Intentionally free of Bukkit ItemStack / Material.isItem() / RegistryAccess calls
 * so all rules can be exhaustively unit-tested under JUnit 5.
 */
public final class ForgeEffectMath {

    public static final int MAX_TIER = 3;
    public static final int MAX_ARMOR_PIECES = 4;

    // ==================== WEAPON CONSTANTS ====================
    public static final long SANGUINARIO_COOLDOWN_MS = 500L;
    public static final double SANGUINARIO_MAX_HEAL_PER_HIT = 4.0;
    public static final double VERDUGO_HP_THRESHOLD = 0.30;
    public static final double FILO_CRITICO_MULTIPLIER = 1.25;
    public static final double MAX_COMBINED_COOLDOWN_REDUCTION = 0.50;

    // ==================== ARMOR CONSTANTS ====================
    public static final double ALIENTO_ANDINO_MAX_REDUCTION = 0.70;
    public static final double BALUARTE_MAX_REDUCTION = 0.20;
    public static final double ESPINAS_APU_MAX_REFLECT_RATIO = 0.25;
    public static final double ESPINAS_APU_MAX_REFLECT_DAMAGE = 6.0;
    public static final double PASO_LIGERO_MAX_SPEED_BONUS = 0.20;
    public static final double MAX_PLAYER_HP_CEILING = 30.0;
    public static final double VIGOR_MAX_RAW_BONUS_HP = 10.0;

    // ==================== TOOL CONSTANTS ====================
    public static final int IMPULSO_CHAIN_THRESHOLD = 3;
    public static final long IMPULSO_CHAIN_WINDOW_MS = 2_500L;
    public static final long IMPULSO_COOLDOWN_MS = 12_000L;

    private static final Set<String> BOSS_SCOREBOARD_TAGS = Set.of(
        "ctm_major_boss",
        "ctm_mini_boss"
    );

    /**
     * Vanilla ores whose mined drop differs from the ore block itself (anti-dupe safe).
     * Excludes ANCIENT_DEBRIS because it drops itself as a block.
     */
    private static final Set<String> VANILLA_DISTINCT_ORE_MATERIALS = Set.of(
        "COAL_ORE", "DEEPSLATE_COAL_ORE",
        "COPPER_ORE", "DEEPSLATE_COPPER_ORE",
        "IRON_ORE", "DEEPSLATE_IRON_ORE",
        "GOLD_ORE", "DEEPSLATE_GOLD_ORE",
        "NETHER_GOLD_ORE",
        "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE",
        "LAPIS_ORE", "DEEPSLATE_LAPIS_ORE",
        "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE",
        "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE",
        "NETHER_QUARTZ_ORE"
    );

    private static final Map<String, String> CUSTOM_ORE_DROP_IDS = Map.of(
        "ctm:cobalt_ore", "ctm:raw_cobalt",
        "ctm:titanium_ore", "ctm:raw_titanium",
        "ctm:tungsten_ore", "ctm:raw_tungsten",
        "ctm:osmium_ore", "ctm:raw_osmium",
        "ctm:iridium_ore", "ctm:raw_iridium"
    );

    private static final ThreadLocal<Integer> THORNS_REFLECT_DEPTH = ThreadLocal.withInitial(() -> 0);

    public record ImpulsoChainState(int streak, long lastBreakMs, long cooldownUntilMs) {
        public static final ImpulsoChainState EMPTY = new ImpulsoChainState(0, 0L, 0L);
    }

    public record ImpulsoStepResult(
        ImpulsoChainState nextState,
        boolean triggered,
        int hasteAmplifier,
        int durationTicks
    ) {}

    private ForgeEffectMath() {}

    // ==================== VALIDATION & TIER HELPERS ====================

    public static int clampTier(int tier) {
        if (tier <= 0) return 0;
        return Math.min(MAX_TIER, tier);
    }

    /**
     * Validates that an item identified by its CraftEngine custom ID can execute the given effect
     * in the given slot category at the given tier.
     */
    public static boolean isEffectActive(String customId, ForgeCategory expectedCategory, ForgeEffect effect, int tier) {
        if (customId == null || customId.isBlank() || expectedCategory == null || effect == null) {
            return false;
        }
        if (clampTier(tier) <= 0 || !effect.isCompatibleWith(expectedCategory)) {
            return false;
        }
        return ForgeRecipeCatalog.findByResultCustomId(customId)
            .map(recipe -> recipe.category() == expectedCategory)
            .orElse(true);
    }

    public static boolean isBossOrMinibossTags(Collection<String> scoreboardTags) {
        if (scoreboardTags == null || scoreboardTags.isEmpty()) {
            return false;
        }
        for (String tag : BOSS_SCOREBOARD_TAGS) {
            if (scoreboardTags.contains(tag)) {
                return true;
            }
        }
        return false;
    }

    // ==================== WEAPON EFFECTS (6) ====================

    /** Sanguinario lifesteal ratio: 4% / 7% / 10% for tiers 1..3. */
    public static double getSanguinarioLifestealRatio(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.04;
            case 2 -> 0.07;
            case 3 -> 0.10;
            default -> 0.0;
        };
    }

    /**
     * Computes Sanguinario heal amount enforcing:
     * - tier > 0
     * - 500 ms internal cooldown per player
     * - per-hit heal cap (4.0 HP) to prevent AoE abuse
     * - never exceeding maxHealth
     */
    public static double computeSanguinarioHeal(
        double damageDealt,
        int tier,
        double currentHealth,
        double maxHealth,
        long nowMs,
        long lastTriggerMs
    ) {
        if (clampTier(tier) <= 0 || !Double.isFinite(damageDealt) || damageDealt <= 0.0) {
            return 0.0;
        }
        if (!Double.isFinite(currentHealth) || !Double.isFinite(maxHealth)
            || currentHealth <= 0.0 || maxHealth <= 0.0 || currentHealth >= maxHealth) {
            return 0.0;
        }
        if (lastTriggerMs > 0L && (nowMs - lastTriggerMs) < SANGUINARIO_COOLDOWN_MS) {
            return 0.0;
        }
        double raw = damageDealt * getSanguinarioLifestealRatio(tier);
        double capped = Math.min(SANGUINARIO_MAX_HEAL_PER_HIT, raw);
        double missing = Math.max(0.0, maxHealth - currentHealth);
        return Math.min(missing, capped);
    }

    /** Verdugo damage bonus ratio below 30% HP: +8% / +15% / +22% for tiers 1..3. */
    public static double getVerdugoBonusRatio(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.08;
            case 2 -> 0.15;
            case 3 -> 0.22;
            default -> 0.0;
        };
    }

    public static double computeVerdugoMultiplier(int tier, double targetHealth, double targetMaxHealth) {
        if (clampTier(tier) <= 0 || !Double.isFinite(targetHealth) || !Double.isFinite(targetMaxHealth)
            || targetHealth <= 0.0 || targetMaxHealth <= 0.0) {
            return 1.0;
        }
        if ((targetHealth / targetMaxHealth) < VERDUGO_HP_THRESHOLD) {
            return 1.0 + getVerdugoBonusRatio(tier);
        }
        return 1.0;
    }

    /** Matagigantes damage bonus ratio vs bosses/minibosses: +6% / +12% / +18% for tiers 1..3. */
    public static double getMatagigantesBonusRatio(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.06;
            case 2 -> 0.12;
            case 3 -> 0.18;
            default -> 0.0;
        };
    }

    public static double computeMatagigantesMultiplier(int tier, boolean targetIsBossOrMiniboss) {
        if (!targetIsBossOrMiniboss || clampTier(tier) <= 0) {
            return 1.0;
        }
        return 1.0 + getMatagigantesBonusRatio(tier);
    }

    /** Filo Crítico proc chance: 8% / 14% / 20% for tiers 1..3. */
    public static double getFiloCriticoChance(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.08;
            case 2 -> 0.14;
            case 3 -> 0.20;
            default -> 0.0;
        };
    }

    public static boolean shouldTriggerFiloCritico(int tier, double roll01) {
        double chance = getFiloCriticoChance(tier);
        return chance > 0.0 && Double.isFinite(roll01) && roll01 >= 0.0 && roll01 < chance;
    }

    public static double computeFiloCriticoMultiplier(int tier, double roll01) {
        return shouldTriggerFiloCritico(tier, roll01) ? FILO_CRITICO_MULTIPLIER : 1.0;
    }

    /** Pulso Arcano active-skill cooldown reduction: -8% / -15% / -22% for tiers 1..3. */
    public static double getPulsoArcanoCooldownReduction(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.08;
            case 2 -> 0.15;
            case 3 -> 0.22;
            default -> 0.0;
        };
    }

    public static double combineAbilityCooldownReduction(double armorSetReduction, double pulsoArcanoReduction) {
        double a = (Double.isFinite(armorSetReduction) && armorSetReduction > 0.0) ? armorSetReduction : 0.0;
        double w = (Double.isFinite(pulsoArcanoReduction) && pulsoArcanoReduction > 0.0) ? pulsoArcanoReduction : 0.0;
        return Math.min(MAX_COMBINED_COOLDOWN_REDUCTION, a + w);
    }

    /** Shared durability-save probability for INQUEBRANTABLE (WEAPON) and TEMPLADO (TOOL): 15% / 25% / 35%. */
    public static double getDurabilitySaveChance(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.15;
            case 2 -> 0.25;
            case 3 -> 0.35;
            default -> 0.0;
        };
    }

    public static double getDurabilitySaveChance(ForgeEffect effect, int tier) {
        if (effect != ForgeEffect.INQUEBRANTABLE && effect != ForgeEffect.TEMPLADO) {
            return 0.0;
        }
        return getDurabilitySaveChance(tier);
    }

    public static boolean shouldCancelDurabilityLoss(ForgeEffect effect, int tier, double roll01) {
        double chance = getDurabilitySaveChance(effect, tier);
        return chance > 0.0 && Double.isFinite(roll01) && roll01 >= 0.0 && roll01 < chance;
    }

    // ==================== ARMOR EFFECTS (5) ====================

    private static double sumArmorPieces(List<Integer> pieceTiers, java.util.function.IntToDoubleFunction perPieceFn, double maxCap) {
        if (pieceTiers == null || pieceTiers.isEmpty()) {
            return 0.0;
        }
        double sum = 0.0;
        int counted = 0;
        for (Integer rawTier : pieceTiers) {
            if (counted >= MAX_ARMOR_PIECES) break;
            if (rawTier == null) continue;
            int tier = clampTier(rawTier);
            if (tier > 0) {
                sum += perPieceFn.applyAsDouble(tier);
            }
            counted++;
        }
        return Math.max(0.0, Math.min(maxCap, sum));
    }

    /** Aliento Andino per-piece Soroche reduction: 10% / 16% / 22%. */
    public static double getAlientoAndinoPerPieceReduction(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.10;
            case 2 -> 0.16;
            case 3 -> 0.22;
            default -> 0.0;
        };
    }

    public static double computeAlientoAndinoTotalReduction(List<Integer> pieceTiers) {
        return sumArmorPieces(pieceTiers, ForgeEffectMath::getAlientoAndinoPerPieceReduction, ALIENTO_ANDINO_MAX_REDUCTION);
    }

    public static double applyAlientoAndinoReduction(double baseAmount, double totalReduction) {
        if (!Double.isFinite(baseAmount) || baseAmount <= 0.0) {
            return 0.0;
        }
        double clamped = Double.isFinite(totalReduction)
            ? Math.max(0.0, Math.min(ALIENTO_ANDINO_MAX_REDUCTION, totalReduction))
            : 0.0;
        return Math.max(0.0, baseAmount * (1.0 - clamped));
    }

    /** Baluarte per-piece damage reduction: 3% / 5% / 7% (strict global cap 20%). */
    public static double getBaluartePerPieceReduction(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.03;
            case 2 -> 0.05;
            case 3 -> 0.07;
            default -> 0.0;
        };
    }

    public static double computeBaluarteTotalReduction(List<Integer> pieceTiers) {
        return sumArmorPieces(pieceTiers, ForgeEffectMath::getBaluartePerPieceReduction, BALUARTE_MAX_REDUCTION);
    }

    public static double applyBaluarteDamageReduction(double incomingDamage, double totalReduction) {
        if (!Double.isFinite(incomingDamage) || incomingDamage <= 0.0) {
            return 0.0;
        }
        double clamped = Double.isFinite(totalReduction)
            ? Math.max(0.0, Math.min(BALUARTE_MAX_REDUCTION, totalReduction))
            : 0.0;
        return Math.max(0.0, incomingDamage * (1.0 - clamped));
    }

    /** Espinas del Apu per-piece reflect ratio: 4% / 7% / 10% (global cap 25%). */
    public static double getEspinasApuPerPieceRatio(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.04;
            case 2 -> 0.07;
            case 3 -> 0.10;
            default -> 0.0;
        };
    }

    public static double computeEspinasApuTotalRatio(List<Integer> pieceTiers) {
        return sumArmorPieces(pieceTiers, ForgeEffectMath::getEspinasApuPerPieceRatio, ESPINAS_APU_MAX_REFLECT_RATIO);
    }

    public static double computeEspinasApuReflectDamage(
        double incomingDamage,
        double totalReflectRatio,
        boolean isDirectAttack,
        boolean reentrancyActive
    ) {
        if (reentrancyActive || !isDirectAttack || !Double.isFinite(incomingDamage) || incomingDamage <= 0.0) {
            return 0.0;
        }
        double ratio = Double.isFinite(totalReflectRatio)
            ? Math.max(0.0, Math.min(ESPINAS_APU_MAX_REFLECT_RATIO, totalReflectRatio))
            : 0.0;
        if (ratio <= 0.0) {
            return 0.0;
        }
        return Math.min(ESPINAS_APU_MAX_REFLECT_DAMAGE, incomingDamage * ratio);
    }

    public static boolean isReflectingThorns() {
        return THORNS_REFLECT_DEPTH.get() > 0;
    }

    public static void enterThornsReflection() {
        THORNS_REFLECT_DEPTH.set(THORNS_REFLECT_DEPTH.get() + 1);
    }

    public static void exitThornsReflection() {
        int next = THORNS_REFLECT_DEPTH.get() - 1;
        if (next <= 0) {
            THORNS_REFLECT_DEPTH.remove();
        } else {
            THORNS_REFLECT_DEPTH.set(next);
        }
    }

    /** Paso Ligero per-piece speed scalar: +3% / +5% / +8% (global cap +20%). */
    public static double getPasoLigeroPerPieceSpeedBonus(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.03;
            case 2 -> 0.05;
            case 3 -> 0.08;
            default -> 0.0;
        };
    }

    public static double computePasoLigeroTotalSpeedBonus(List<Integer> pieceTiers) {
        return sumArmorPieces(pieceTiers, ForgeEffectMath::getPasoLigeroPerPieceSpeedBonus, PASO_LIGERO_MAX_SPEED_BONUS);
    }

    /** Vigor per-piece HP bonus: +1.0 / +2.0 / +3.0 HP (raw cap 10.0 HP, global ceiling 30.0 HP). */
    public static double getVigorPerPieceHpBonus(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 1.0;
            case 2 -> 2.0;
            case 3 -> 3.0;
            default -> 0.0;
        };
    }

    public static double computeVigorTotalRawHp(List<Integer> pieceTiers) {
        return sumArmorPieces(pieceTiers, ForgeEffectMath::getVigorPerPieceHpBonus, VIGOR_MAX_RAW_BONUS_HP);
    }

    /**
     * Clamps Vigor's AttributeModifier bonus against the player's current max HP without Vigor
     * so total effective Max Health NEVER exceeds 30.0 HP.
     */
    public static double computeCappedVigorBonusHp(double currentMaxHpWithoutVigor, double rawVigorHp) {
        if (!Double.isFinite(rawVigorHp) || rawVigorHp <= 0.0) {
            return 0.0;
        }
        double base = Double.isFinite(currentMaxHpWithoutVigor) ? Math.max(0.0, currentMaxHpWithoutVigor) : MAX_PLAYER_HP_CEILING;
        double headroom = Math.max(0.0, MAX_PLAYER_HP_CEILING - base);
        double boundedRaw = Math.min(VIGOR_MAX_RAW_BONUS_HP, rawVigorHp);
        return Math.min(boundedRaw, headroom);
    }

    /**
     * Pure combined Max Health calculation (Tungsten 4p + Cucardas + Vigor), strictly capped at 30.0 HP.
     */
    public static double computeEffectiveMaxHealthWithVigor(boolean hasHeavy4, double cucardasExtraHp, double rawVigorHp) {
        double tung = hasHeavy4 ? 4.0 : 0.0;
        double cuc = Double.isFinite(cucardasExtraHp) ? Math.max(0.0, Math.min(6.0, cucardasExtraHp)) : 0.0;
        double withoutVigor = 20.0 + tung + cuc;
        double vigor = computeCappedVigorBonusHp(withoutVigor, rawVigorHp);
        return Math.min(MAX_PLAYER_HP_CEILING, withoutVigor + vigor);
    }

    // ==================== TOOL EFFECTS (3) ====================

    /** Veta Fértil extra-drop chance: 10% / 18% / 25% for tiers 1..3. */
    public static double getVetaFertilChance(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 0.10;
            case 2 -> 0.18;
            case 3 -> 0.25;
            default -> 0.0;
        };
    }

    public static String customOreDropId(String customBlockId) {
        if (customBlockId == null || customBlockId.isBlank()) {
            return null;
        }
        return CUSTOM_ORE_DROP_IDS.get(customBlockId);
    }

    public static boolean isNaturalOreOrLog(String vanillaMaterialName, String customBlockId) {
        if (customBlockId != null && !customBlockId.isBlank()) {
            return CUSTOM_ORE_DROP_IDS.containsKey(customBlockId);
        }
        if (vanillaMaterialName == null || vanillaMaterialName.isBlank()) {
            return false;
        }
        if (VANILLA_DISTINCT_ORE_MATERIALS.contains(vanillaMaterialName)) {
            return true;
        }
        return (vanillaMaterialName.endsWith("_LOG") || vanillaMaterialName.endsWith("_STEM"))
            && !vanillaMaterialName.startsWith("STRIPPED_");
    }

    public static boolean canTriggerVetaFertil(
        int tier,
        boolean hasSilkTouch,
        boolean isContainerBlock,
        boolean isPlayerPlaced,
        boolean isEligibleOreOrLog
    ) {
        return clampTier(tier) > 0
            && !hasSilkTouch
            && !isContainerBlock
            && !isPlayerPlaced
            && isEligibleOreOrLog;
    }

    public static boolean shouldDropExtraVetaFertil(
        int tier,
        boolean hasSilkTouch,
        boolean isContainerBlock,
        boolean isPlayerPlaced,
        boolean isEligibleOreOrLog,
        double roll01
    ) {
        if (!canTriggerVetaFertil(tier, hasSilkTouch, isContainerBlock, isPlayerPlaced, isEligibleOreOrLog)) {
            return false;
        }
        double chance = getVetaFertilChance(tier);
        return Double.isFinite(roll01) && roll01 >= 0.0 && roll01 < chance;
    }

    /** Impulso Haste duration (ticks) when triggered: 60 / 80 / 100 ticks (3s / 4s / 5s). */
    public static int getImpulsoDurationTicks(int tier) {
        return switch (clampTier(tier)) {
            case 1 -> 60;
            case 2 -> 80;
            case 3 -> 100;
            default -> 0;
        };
    }

    /** Impulso Haste amplifier: 0 (Haste I) for tiers 1-2, 1 (Haste II) for tier 3. */
    public static int getImpulsoHasteAmplifier(int tier) {
        return clampTier(tier) >= 3 ? 1 : 0;
    }

    /**
     * Pure chain-mining evaluator for Impulso:
     * triggers Haste only after IMPULSO_CHAIN_THRESHOLD consecutive block breaks within 2.5s
     * and enforces a 12s cooldown so uptime can never become infinite.
     */
    public static ImpulsoStepResult evaluateImpulsoBreak(ImpulsoChainState prev, int tier, long nowMs) {
        int clampedTier = clampTier(tier);
        if (clampedTier <= 0) {
            return new ImpulsoStepResult(ImpulsoChainState.EMPTY, false, 0, 0);
        }
        ImpulsoChainState safePrev = prev != null ? prev : ImpulsoChainState.EMPTY;
        if (nowMs < safePrev.cooldownUntilMs()) {
            return new ImpulsoStepResult(
                new ImpulsoChainState(0, nowMs, safePrev.cooldownUntilMs()),
                false,
                0,
                0
            );
        }
        boolean inWindow = safePrev.lastBreakMs() > 0L
            && (nowMs - safePrev.lastBreakMs()) >= 0L
            && (nowMs - safePrev.lastBreakMs()) <= IMPULSO_CHAIN_WINDOW_MS;
        int nextStreak = inWindow ? safePrev.streak() + 1 : 1;
        if (nextStreak >= IMPULSO_CHAIN_THRESHOLD) {
            return new ImpulsoStepResult(
                new ImpulsoChainState(0, nowMs, nowMs + IMPULSO_COOLDOWN_MS),
                true,
                getImpulsoHasteAmplifier(clampedTier),
                getImpulsoDurationTicks(clampedTier)
            );
        }
        return new ImpulsoStepResult(
            new ImpulsoChainState(nextStreak, nowMs, safePrev.cooldownUntilMs()),
            false,
            0,
            0
        );
    }
}
