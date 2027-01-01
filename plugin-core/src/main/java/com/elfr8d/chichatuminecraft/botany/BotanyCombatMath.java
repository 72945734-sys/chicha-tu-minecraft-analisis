package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.forging.ForgeEffectMath;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Matemática pura de consumo, máquina de estados (Viaje → Bajón + Sobredosis)
 * y fórmulas de combate/utilidad de Genética Botánica. 100% libre de Bukkit para JUnit 5.
 */
public final class BotanyCombatMath {

    public static final double GLOBAL_MAX_HP_CEILING = 30.0;
    public static final double FAST_POISON_FLOOR_HP = 2.0;
    public static final double MANA_OVERFLOW_COOLDOWN_MULTIPLIER = 0.50;
    public static final double DEFAULT_PVP_CRIT_FURY_MULTIPLIER = 0.50;
    public static final double DEFAULT_CONSECUTIVE_CRASH_PENALTY = 0.15;
    public static final String IRIDIUM_ORE_ID = "ctm:iridium_ore";

    private static final Set<String> VANILLA_FORTUNE_TARGET_BLOCKS = Set.of(
        "COAL_ORE", "DEEPSLATE_COAL_ORE",
        "IRON_ORE", "DEEPSLATE_IRON_ORE",
        "COPPER_ORE", "DEEPSLATE_COPPER_ORE",
        "GOLD_ORE", "DEEPSLATE_GOLD_ORE",
        "NETHER_GOLD_ORE", "NETHER_QUARTZ_ORE",
        "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE",
        "LAPIS_ORE", "DEEPSLATE_LAPIS_ORE",
        "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE",
        "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE",
        "AMETHYST_CLUSTER", "GLOWSTONE", "SEA_LANTERN",
        "MELON", "SWEET_BERRY_BUSH", "GRAVEL"
    );

    private static final String[] FLOATY_SUFFIXES = {
        " ~ 🌿",
        "... creo jaja",
        " (andando en las nubes)",
        " ✨"
    };

    private BotanyCombatMath() {}

    @FunctionalInterface
    public interface DurationLookup {
        int durationSeconds(BotanyEffect effect, int level);
    }

    public record TimedEffect(BotanyEffect effect, int level, long untilMs) {}

    public record PlayerBotanyState(
        long activeUntil,
        long crashUntil,
        long toleranceUntil,
        int crashStacks,
        Map<BotanyEffect, TimedEffect> activeEffects,
        Map<BotanyEffect, Integer> pendingNegatives,
        Map<BotanyEffect, TimedEffect> crashEffects
    ) {
        public static final PlayerBotanyState EMPTY = new PlayerBotanyState(
            0L, 0L, 0L, 0, Map.of(), Map.of(), Map.of()
        );

        public PlayerBotanyState {
            activeUntil = Math.max(0L, activeUntil);
            crashUntil = Math.max(0L, crashUntil);
            toleranceUntil = Math.max(0L, toleranceUntil);
            crashStacks = Math.max(0, crashStacks);
            activeEffects = (activeEffects == null || activeEffects.isEmpty())
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(activeEffects));
            pendingNegatives = (pendingNegatives == null || pendingNegatives.isEmpty())
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(pendingNegatives));
            crashEffects = (crashEffects == null || crashEffects.isEmpty())
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(crashEffects));
        }

        public boolean overdose() {
            return crashStacks > 0;
        }

        public boolean isTripActive(long nowMs) {
            return activeUntil > nowMs;
        }

        public boolean isCrashActive(long nowMs) {
            return crashUntil > nowMs;
        }

        public boolean isToleranceActive(long nowMs) {
            return toleranceUntil > nowMs;
        }

        public boolean hasAnyPending(long nowMs) {
            return activeUntil > nowMs || crashUntil > nowMs || toleranceUntil > nowMs;
        }

        public int activeLevel(BotanyEffect effect, long nowMs) {
            if (effect == null || !isTripActive(nowMs)) {
                return 0;
            }
            TimedEffect te = activeEffects.get(effect);
            if (te == null || te.untilMs() <= nowMs) {
                return 0;
            }
            return clampLevel(te.level());
        }

        public int crashLevel(BotanyEffect effect, long nowMs) {
            if (effect == null || !isCrashActive(nowMs)) {
                return 0;
            }
            TimedEffect te = crashEffects.get(effect);
            if (te == null || te.untilMs() <= nowMs) {
                return 0;
            }
            return clampLevel(te.level());
        }
    }

    public enum ConsumeDenyReason {
        NONE,
        ALREADY_IN_TRIP,
        ALREADY_IN_CRASH,
        EMPTY_GENOME
    }

    public record ConsumptionResult(
        boolean allowed,
        ConsumeDenyReason denyReason,
        int crashStacks,
        boolean enteredCrashImmediately,
        PlayerBotanyState nextState
    ) {
        public boolean overdose() {
            return crashStacks > 0;
        }
    }

    public record TickTransitionResult(
        PlayerBotanyState nextState,
        boolean tripExpired,
        boolean enteredCrash,
        boolean crashExpired,
        boolean stateChanged,
        boolean fullyExpired
    ) {}

    // ==================== DURACIONES Y TRANSICIONES DE ESTADO ====================

    public static int clampLevel(int level) {
        if (level <= 0) return 0;
        return Math.min(BotanyEffect.MAX_LEVEL, level);
    }

    /**
     * Duración efectiva:
     * - Efectos positivos (Viaje): SIEMPRE 100% de duración (sin penalidad por consumo seguido).
     * - Efectos negativos (Bajón): acumulan +penaltyPerStack (default +15%) por cada stack consecutivo.
     */
    public static long computeEffectDurationMillis(
        int baseSeconds,
        boolean isPositive,
        int crashStacks,
        double penaltyPerStack
    ) {
        if (baseSeconds <= 0) {
            return 0L;
        }
        if (isPositive) {
            return baseSeconds * 1000L;
        }
        int stacks = Math.max(0, crashStacks);
        double mult = 1.0 + stacks * Math.max(0.0, penaltyPerStack);
        return Math.max(1000L, Math.round(baseSeconds * 1000.0 * mult));
    }

    public static long computeEffectDurationMillis(int baseSeconds, boolean isPositive, boolean overdose) {
        return computeEffectDurationMillis(baseSeconds, isPositive, overdose ? 1 : 0, DEFAULT_CONSECUTIVE_CRASH_PENALTY);
    }

    public static long computePhaseDurationMillis(
        Map<BotanyEffect, Integer> effects,
        DurationLookup durations,
        boolean isPositive,
        int crashStacks,
        double penaltyPerStack
    ) {
        if (effects == null || effects.isEmpty() || durations == null) {
            return 0L;
        }
        long maxMs = 0L;
        for (Map.Entry<BotanyEffect, Integer> entry : effects.entrySet()) {
            BotanyEffect eff = entry.getKey();
            Integer lvl = entry.getValue();
            if (eff == null || lvl == null || lvl <= 0 || eff.isPositive() != isPositive) {
                continue;
            }
            int baseSec = durations.durationSeconds(eff, clampLevel(lvl));
            long durMs = computeEffectDurationMillis(baseSec, isPositive, crashStacks, penaltyPerStack);
            if (durMs > maxMs) {
                maxMs = durMs;
            }
        }
        return maxMs;
    }

    public static long computePhaseDurationMillis(
        Map<BotanyEffect, Integer> effects,
        DurationLookup durations,
        boolean isPositive,
        boolean overdose
    ) {
        return computePhaseDurationMillis(effects, durations, isPositive, overdose ? 1 : 0, DEFAULT_CONSECUTIVE_CRASH_PENALTY);
    }

    public static ConsumptionResult evaluateConsumption(
        PlayerBotanyState current,
        BotanyGenome genome,
        long nowMs,
        int toleranceSeconds,
        DurationLookup durations
    ) {
        return evaluateConsumption(current, genome, nowMs, toleranceSeconds, durations, DEFAULT_CONSECUTIVE_CRASH_PENALTY);
    }

    public static ConsumptionResult evaluateConsumption(
        PlayerBotanyState current,
        BotanyGenome genome,
        long nowMs,
        int toleranceSeconds,
        DurationLookup durations,
        double crashPenaltyPerStack
    ) {
        if (current != null) {
            if (current.isTripActive(nowMs)) {
                return new ConsumptionResult(false, ConsumeDenyReason.ALREADY_IN_TRIP, current.crashStacks(), false, current);
            }
            if (current.isCrashActive(nowMs)) {
                return new ConsumptionResult(false, ConsumeDenyReason.ALREADY_IN_CRASH, current.crashStacks(), false, current);
            }
        }
        if (genome == null || (genome.positives().isEmpty() && genome.negatives().isEmpty())) {
            return new ConsumptionResult(
                false, ConsumeDenyReason.EMPTY_GENOME, 0, false, current != null ? current : PlayerBotanyState.EMPTY
            );
        }

        int nextStacks = (current != null && current.isToleranceActive(nowMs))
            ? current.crashStacks() + 1
            : 0;
        long nextToleranceUntil = nowMs + Math.max(0, toleranceSeconds) * 1000L;

        Map<BotanyEffect, TimedEffect> active = buildTimedMap(genome.positives(), nowMs, durations, true, 0, crashPenaltyPerStack);
        long activeUntil = maxUntil(active);

        if (activeUntil <= nowMs) {
            // Cogollo marchito (solo efectos negativos): entra directo al Bajón
            Map<BotanyEffect, TimedEffect> crash = buildTimedMap(genome.negatives(), nowMs, durations, false, nextStacks, crashPenaltyPerStack);
            long crashUntil = maxUntil(crash);
            PlayerBotanyState next = new PlayerBotanyState(
                0L, crashUntil, nextToleranceUntil, nextStacks, Map.of(), Map.of(), crash
            );
            return new ConsumptionResult(true, ConsumeDenyReason.NONE, nextStacks, crashUntil > nowMs, next);
        }

        PlayerBotanyState next = new PlayerBotanyState(
            activeUntil, 0L, nextToleranceUntil, nextStacks, active, genome.negatives(), Map.of()
        );
        return new ConsumptionResult(true, ConsumeDenyReason.NONE, nextStacks, false, next);
    }

    public static TickTransitionResult advanceState(
        PlayerBotanyState current,
        long nowMs,
        DurationLookup durations
    ) {
        return advanceState(current, nowMs, durations, DEFAULT_CONSECUTIVE_CRASH_PENALTY);
    }

    public static TickTransitionResult advanceState(
        PlayerBotanyState current,
        long nowMs,
        DurationLookup durations,
        double crashPenaltyPerStack
    ) {
        if (current == null) {
            return new TickTransitionResult(PlayerBotanyState.EMPTY, false, false, false, false, true);
        }

        boolean tripExpired = false;
        boolean enteredCrash = false;
        boolean crashExpired = false;
        boolean changed = false;

        long activeUntil = current.activeUntil();
        long crashUntil = current.crashUntil();
        long toleranceUntil = current.toleranceUntil();
        int crashStacks = current.crashStacks();
        Map<BotanyEffect, TimedEffect> activeEffects = current.activeEffects();
        Map<BotanyEffect, Integer> pendingNegatives = current.pendingNegatives();
        Map<BotanyEffect, TimedEffect> crashEffects = current.crashEffects();

        if (activeUntil > 0L && nowMs >= activeUntil) {
            tripExpired = true;
            changed = true;
            activeUntil = 0L;
            activeEffects = Map.of();

            if (!pendingNegatives.isEmpty()) {
                crashEffects = buildTimedMap(pendingNegatives, nowMs, durations, false, crashStacks, crashPenaltyPerStack);
                crashUntil = maxUntil(crashEffects);
                pendingNegatives = Map.of();
                enteredCrash = crashUntil > nowMs;
            }
        }

        if (crashUntil > 0L && nowMs >= crashUntil) {
            crashExpired = true;
            changed = true;
            crashUntil = 0L;
            crashEffects = Map.of();
            // Mantener crashStacks mientras siga vigente toleranceUntil
        }

        if (toleranceUntil > 0L && nowMs >= toleranceUntil && activeUntil == 0L && crashUntil == 0L) {
            changed = true;
            toleranceUntil = 0L;
            crashStacks = 0;
        }

        boolean fullyExpired = activeUntil <= nowMs && crashUntil <= nowMs && toleranceUntil <= nowMs;
        PlayerBotanyState next = fullyExpired
            ? PlayerBotanyState.EMPTY
            : new PlayerBotanyState(activeUntil, crashUntil, toleranceUntil, crashStacks, activeEffects, pendingNegatives, crashEffects);

        return new TickTransitionResult(next, tripExpired, enteredCrash, crashExpired, changed, fullyExpired);
    }

    public static TickTransitionResult rehydrateState(
        long activeUntil,
        long crashUntil,
        long toleranceUntil,
        String activePayload,
        String crashPayload,
        long nowMs,
        DurationLookup durations
    ) {
        return rehydrateState(activeUntil, crashUntil, toleranceUntil, activePayload, crashPayload, nowMs, durations, DEFAULT_CONSECUTIVE_CRASH_PENALTY);
    }

    public static TickTransitionResult rehydrateState(
        long activeUntil,
        long crashUntil,
        long toleranceUntil,
        String activePayload,
        String crashPayload,
        long nowMs,
        DurationLookup durations,
        double crashPenaltyPerStack
    ) {
        PlayerBotanyState decoded = decodeState(activeUntil, crashUntil, toleranceUntil, activePayload, crashPayload);
        return advanceState(decoded, nowMs, durations, crashPenaltyPerStack);
    }

    // ==================== CODIFICACIÓN DE PAYLOADS ====================

    public static String encodeActivePayload(PlayerBotanyState state) {
        if (state == null || state.activeEffects().isEmpty()) {
            return "";
        }
        return encodeTimedEffects(state.activeEffects());
    }

    public static String encodeCrashPayload(PlayerBotanyState state) {
        if (state == null) {
            return "";
        }
        String stackPrefix = state.crashStacks() + "|";
        if (!state.crashEffects().isEmpty()) {
            return "C|" + stackPrefix + encodeTimedEffects(state.crashEffects());
        }
        if (!state.pendingNegatives().isEmpty()) {
            return "P|" + stackPrefix + BotanyGenome.encodeEffects(state.pendingNegatives());
        }
        if (state.crashStacks() > 0 && state.toleranceUntil() > 0L) {
            return "T|" + stackPrefix;
        }
        return "";
    }

    public static PlayerBotanyState decodeState(
        long activeUntil,
        long crashUntil,
        long toleranceUntil,
        String activePayload,
        String crashPayload
    ) {
        Map<BotanyEffect, TimedEffect> active = decodeTimedEffects(activePayload, activeUntil, true);
        int crashStacks = 0;
        Map<BotanyEffect, Integer> pending = Map.of();
        Map<BotanyEffect, TimedEffect> crash = Map.of();

        if (crashPayload != null && !crashPayload.isBlank()) {
            String raw = crashPayload.trim();
            if (raw.startsWith("C|") || raw.startsWith("P|") || raw.startsWith("T|")) {
                char kind = raw.charAt(0);
                String rest = raw.substring(2);
                int pipeIdx = rest.indexOf('|');
                if (pipeIdx >= 0) {
                    String stackStr = rest.substring(0, pipeIdx).trim();
                    try {
                        crashStacks = Math.max(0, Integer.parseInt(stackStr));
                    } catch (NumberFormatException ignored) {
                        crashStacks = 0;
                    }
                    rest = rest.substring(pipeIdx + 1);
                }
                if (kind == 'C') {
                    crash = decodeTimedEffects(rest, crashUntil, false);
                } else if (kind == 'P') {
                    pending = BotanyGenome.decodeEffects(rest, false);
                }
            } else if (crashUntil > 0L) {
                crash = decodeTimedEffects(raw, crashUntil, false);
            } else {
                pending = BotanyGenome.decodeEffects(raw, false);
            }
        }

        return new PlayerBotanyState(activeUntil, crashUntil, toleranceUntil, crashStacks, active, pending, crash);
    }

    private static Map<BotanyEffect, TimedEffect> buildTimedMap(
        Map<BotanyEffect, Integer> source,
        long startMs,
        DurationLookup durations,
        boolean isPositive,
        int crashStacks,
        double crashPenaltyPerStack
    ) {
        if (source == null || source.isEmpty() || durations == null) {
            return Map.of();
        }
        EnumMap<BotanyEffect, TimedEffect> out = new EnumMap<>(BotanyEffect.class);
        for (Map.Entry<BotanyEffect, Integer> entry : source.entrySet()) {
            BotanyEffect eff = entry.getKey();
            Integer rawLvl = entry.getValue();
            if (eff == null || rawLvl == null || rawLvl <= 0 || eff.isPositive() != isPositive) {
                continue;
            }
            int lvl = clampLevel(rawLvl);
            long durMs = computeEffectDurationMillis(durations.durationSeconds(eff, lvl), isPositive, crashStacks, crashPenaltyPerStack);
            if (durMs > 0L) {
                out.put(eff, new TimedEffect(eff, lvl, startMs + durMs));
            }
        }
        return out.isEmpty() ? Map.of() : Collections.unmodifiableMap(out);
    }

    private static long maxUntil(Map<BotanyEffect, TimedEffect> effects) {
        long max = 0L;
        for (TimedEffect te : effects.values()) {
            if (te.untilMs() > max) {
                max = te.untilMs();
            }
        }
        return max;
    }

    private static String encodeTimedEffects(Map<BotanyEffect, TimedEffect> effects) {
        if (effects == null || effects.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (TimedEffect te : effects.values()) {
            if (!sb.isEmpty()) {
                sb.append(',');
            }
            sb.append(te.effect().name()).append(':').append(te.level()).append(':').append(te.untilMs());
        }
        return sb.toString();
    }

    private static Map<BotanyEffect, TimedEffect> decodeTimedEffects(String raw, long fallbackUntilMs, boolean expectedPositive) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        EnumMap<BotanyEffect, TimedEffect> out = new EnumMap<>(BotanyEffect.class);
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            String[] pieces = trimmed.split(":");
            var effOpt = BotanyEffect.fromKey(pieces[0]);
            if (effOpt.isEmpty() || effOpt.get().isPositive() != expectedPositive) {
                continue;
            }
            int lvl = 1;
            if (pieces.length >= 2) {
                try {
                    lvl = clampLevel(Integer.parseInt(pieces[1].trim()));
                } catch (NumberFormatException ignored) {
                    lvl = 1;
                }
            }
            long until = fallbackUntilMs;
            if (pieces.length >= 3) {
                try {
                    until = Math.max(0L, Long.parseLong(pieces[2].trim()));
                } catch (NumberFormatException ignored) {
                    until = fallbackUntilMs;
                }
            }
            if (lvl > 0 && until > 0L) {
                out.put(effOpt.get(), new TimedEffect(effOpt.get(), lvl, until));
            }
        }
        return out.isEmpty() ? Map.of() : Collections.unmodifiableMap(out);
    }

    // ==================== FÓRMULAS PURAS DE COMBATE Y UTILIDAD ====================

    public static double critFuryBonusRatio(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 0.25;
            case 2 -> 0.40;
            case 3 -> 0.60;
            default -> 0.0;
        };
    }

    public static double computeCritFuryDamage(
        double baseDamage,
        int level,
        boolean targetIsPlayer,
        double pvpCritFuryMultiplier
    ) {
        if (baseDamage <= 0.0) {
            return 0.0;
        }
        double bonus = critFuryBonusRatio(level);
        if (bonus <= 0.0) {
            return baseDamage;
        }
        if (targetIsPlayer) {
            bonus *= Math.max(0.0, pvpCritFuryMultiplier);
        }
        return baseDamage * (1.0 + bonus);
    }

    public static double bloodThirstRatio(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 0.15;
            case 2 -> 0.25;
            case 3 -> 0.35;
            default -> 0.0;
        };
    }

    public static double computeBloodThirstTargetHealth(
        double finalDamage,
        int level,
        double currentHealth,
        double currentMaxHp
    ) {
        double effectiveCap = Math.min(GLOBAL_MAX_HP_CEILING, Math.max(0.0, currentMaxHp));
        if (currentHealth <= 0.0) {
            return 0.0;
        }
        if (currentHealth >= effectiveCap || finalDamage <= 0.0) {
            return Math.min(effectiveCap, currentHealth);
        }
        double ratio = bloodThirstRatio(level);
        if (ratio <= 0.0) {
            return currentHealth;
        }
        double heal = finalDamage * ratio;
        return Math.min(effectiveCap, currentHealth + heal);
    }

    public static double glassBonesMultiplier(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 1.60;
            case 2 -> 1.80;
            case 3 -> 2.00;
            default -> 1.0;
        };
    }

    public static double computeGlassBonesDamage(double incomingDamage, int level) {
        if (incomingDamage <= 0.0) {
            return 0.0;
        }
        return incomingDamage * glassBonesMultiplier(level);
    }

    public static double xpSurgeMultiplier(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 2.0;
            case 2 -> 3.5;
            case 3 -> 5.0;
            default -> 1.0;
        };
    }

    public static int computeXpSurgeAmount(int rawXp, int level, boolean fromPlayerXpBottle) {
        if (rawXp <= 0) {
            return 0;
        }
        if (fromPlayerXpBottle || level <= 0) {
            return rawXp;
        }
        return (int) Math.round(rawXp * xpSurgeMultiplier(level));
    }

    public static boolean isMegaFortuneEligible(
        boolean hasSilkTouch,
        boolean isContainer,
        boolean isPlayerPlaced,
        String customBlockId
    ) {
        return !hasSilkTouch
            && !isContainer
            && !isPlayerPlaced
            && !IRIDIUM_ORE_ID.equals(customBlockId);
    }

    public static boolean isMegaFortuneTargetBlock(String vanillaMaterialName, String customBlockId) {
        if (customBlockId != null && !customBlockId.isBlank()) {
            return !IRIDIUM_ORE_ID.equals(customBlockId) && ForgeEffectMath.customOreDropId(customBlockId) != null;
        }
        if (vanillaMaterialName == null || vanillaMaterialName.isBlank()) {
            return false;
        }
        return VANILLA_FORTUNE_TARGET_BLOCKS.contains(vanillaMaterialName);
    }

    public static int megaFortuneExtraDrops(int level) {
        return clampLevel(level);
    }

    public static int megaLootingExtraRolls(int level) {
        return clampLevel(level);
    }

    public static boolean isMegaLootingEligibleEntity(
        boolean isPlayer,
        boolean isBossOrMinion,
        boolean isReinforcement,
        boolean isGrandReward
    ) {
        return !isPlayer && !isBossOrMinion && !isReinforcement && !isGrandReward;
    }

    public static boolean shouldUntouchableCancelDamage(
        int level,
        boolean attackerIsPlayer,
        boolean untouchableAllowedInPvp
    ) {
        if (clampLevel(level) <= 0) {
            return false;
        }
        return !attackerIsPlayer || untouchableAllowedInPvp;
    }

    public static double manaOverflowCooldownMultiplier(int level) {
        return clampLevel(level) > 0 ? MANA_OVERFLOW_COOLDOWN_MULTIPLIER : 1.0;
    }

    public static long applyManaOverflowCooldown(long cooldownMs, int level) {
        if (cooldownMs <= 0L) {
            return 0L;
        }
        if (clampLevel(level) <= 0) {
            return cooldownMs;
        }
        return Math.max(1L, Math.round(cooldownMs * MANA_OVERFLOW_COOLDOWN_MULTIPLIER));
    }

    public static double manaOverflowBonusRegenPerSec(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 12.0;
            case 2 -> 20.0;
            case 3 -> 30.0;
            default -> 0.0;
        };
    }

    public static double fastPoisonDrainPerSecond(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 1.5;
            case 2 -> 2.5;
            case 3 -> 3.5;
            default -> 0.0;
        };
    }

    public static double computeFastPoisonNextHealth(double currentHealth, int level, boolean lethalWither) {
        if (currentHealth <= 0.0) {
            return 0.0;
        }
        double drain = fastPoisonDrainPerSecond(level);
        if (drain <= 0.0) {
            return currentHealth;
        }
        if (lethalWither) {
            return Math.max(0.0, currentHealth - drain);
        }
        if (currentHealth <= FAST_POISON_FLOOR_HP) {
            return currentHealth;
        }
        return Math.max(FAST_POISON_FLOOR_HP, currentHealth - drain);
    }

    public static double acuteSorocheDrainPerSecond(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 1.0;
            case 2 -> 1.5;
            case 3 -> 2.0;
            default -> 0.0;
        };
    }

    public static int emptyStomachTargetFoodLevel(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 4;
            case 2 -> 3;
            case 3 -> 2;
            default -> 20;
        };
    }

    public static double fisherLuckTreasureChance(int level) {
        return switch (clampLevel(level)) {
            case 1 -> 0.25;
            case 2 -> 0.45;
            case 3 -> 0.65;
            default -> 0.0;
        };
    }

    public static int applyFisherBiteSpeedup(int ticks, int level) {
        if (ticks <= 0) {
            return 0;
        }
        double mult = switch (clampLevel(level)) {
            case 1 -> 0.65;
            case 2 -> 0.50;
            case 3 -> 0.35;
            default -> 1.0;
        };
        return Math.max(5, (int) Math.round(ticks * mult));
    }

    public static String applyFloatyChatFlavor(String message, double roll01) {
        if (message == null || message.isBlank()) {
            return "";
        }
        int idx = Math.max(0, Math.min(FLOATY_SUFFIXES.length - 1, (int) Math.floor(roll01 * FLOATY_SUFFIXES.length)));
        return message + FLOATY_SUFFIXES[idx];
    }
}
