package com.elfr8d.chichatuminecraft.botany;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Matemática pura de Genética Botánica (100% libre de Bukkit para pruebas deterministas en JUnit 5).
 * Cubre generación silvestre, cálculo de VisualTier, cirugía, cruce con mutación silvestre
 * y progresión del oficio Agricultor (farmer).
 */
public final class BotanyGeneticsMath {

    public static final int MAX_CROSS_POSITIVES = 2;
    public static final int MAX_CROSS_POSITIVES_IRIDIUM_MUTATION = 3;
    public static final int MAX_CROSS_NEGATIVES = 3;
    public static final double DEFAULT_WILD_MUTATION_CHANCE = 0.05;

    public static final int DEFAULT_SLOTS_BASE = 0;
    public static final int DEFAULT_SLOTS_PER_LEVEL = 2;
    public static final int DEFAULT_LEVEL_10_BONUS_SLOTS = 5;
    public static final int DEFAULT_MAX_ACTIVE_CROPS_CAP = 25;

    private BotanyGeneticsMath() {}

    public enum SurgeryOutcome {
        WEAKENED_NEGATIVE,
        REMOVED_NEGATIVE,
        WEAKENED_POSITIVE,
        REMOVED_POSITIVE,
        BOOSTED_POSITIVE,
        BOOSTED_NEGATIVE,
        MUTATED_SAME_TIER,
        NO_CHANGE
    }

    public record SurgeryResult(
        BotanyGenome genome,
        SurgeryOutcome outcome,
        BotanyEffect affectedEffect,
        BotanyVisualTier previousTier,
        BotanyVisualTier newTier,
        boolean degradedToWithered
    ) {}

    public enum CrossOutcome {
        PURE,
        HYBRID,
        DOMINANT,
        CURSED
    }

    public record CrossResult(
        BotanyGenome genome,
        CrossOutcome outcome,
        boolean wildMutationTriggered,
        BotanyEffect mutatedEffect,
        BotanyVisualTier visualTier
    ) {}

    // ==================== SEMILLA SILVESTRE ====================

    /**
     * Genera una Semilla Silvestre:
     * - 1 positivo Nv. I (70% T1, 25% T2, 5% T3)
     * - 1 negativo del mismo Tier (80% Nv. I, 20% Nv. II)
     * - 1 color aleatorio de la Paleta Estándar
     * - edits = 0, generation = 1, sin dueño (breederUuid = null)
     */
    public static BotanyGenome rollWildSeed(Random rng) {
        Random effectiveRng = rng != null ? rng : new Random();
        return rollWildSeed(
            effectiveRng.nextDouble(),
            effectiveRng.nextDouble(),
            effectiveRng.nextDouble(),
            effectiveRng.nextDouble(),
            effectiveRng.nextDouble()
        );
    }

    /**
     * Sobrecarga determinista por rolls en [0.0, 1.0) para pruebas unitarias.
     */
    public static BotanyGenome rollWildSeed(
        double tierRoll,
        double posRoll,
        double negRoll,
        double negLevelRoll,
        double colorRoll
    ) {
        double t = clamp01(tierRoll);
        BotanyTier tier;
        if (t < 0.70) {
            tier = BotanyTier.T1;
        } else if (t < 0.95) {
            tier = BotanyTier.T2;
        } else {
            tier = BotanyTier.T3;
        }

        List<BotanyEffect> posPool = BotanyEffect.byTier(true, tier);
        List<BotanyEffect> negPool = BotanyEffect.byTier(false, tier);

        BotanyEffect positive = pickByRoll(posPool, posRoll);
        BotanyEffect negative = pickByRoll(negPool, negRoll);
        int negLevel = clamp01(negLevelRoll) < 0.20 ? 2 : 1;

        int colorIdx = indexForRoll(BotanyColorPalette.STANDARD_COLORS.size(), colorRoll);
        int rgb = BotanyColorPalette.STANDARD_COLORS.get(colorIdx);

        return new BotanyGenome(
            Map.of(positive, 1),
            Map.of(negative, negLevel),
            0,
            1,
            rgb,
            null,
            ""
        );
    }

    // ==================== VISUAL TIER ====================

    /**
     * Calcula la categoría visual según las reglas congeladas:
     * - WITHERED: 0 positivos
     * - PURE_RELIC: (T3 positivo y 0 negativos) o (3+ positivos y 0 negativos)
     * - PREMIUM: (T3 positivo con negativos) o (2+ positivos con 0 negativos)
     * - SELECTA: T2 positivo (sin T3) y <= 1 negativo
     * - COMMON: resto
     */
    public static BotanyVisualTier computeVisualTier(BotanyGenome genome) {
        if (genome == null || genome.positives().isEmpty()) {
            return BotanyVisualTier.WITHERED;
        }
        int posCount = genome.positives().size();
        int negCount = genome.negatives().size();
        boolean hasT3 = false;
        boolean hasT2 = false;
        for (BotanyEffect effect : genome.positives().keySet()) {
            if (effect.tier() == BotanyTier.T3) {
                hasT3 = true;
            } else if (effect.tier() == BotanyTier.T2) {
                hasT2 = true;
            }
        }

        if ((hasT3 && negCount == 0) || (posCount >= 3 && negCount == 0)) {
            return BotanyVisualTier.PURE_RELIC;
        }
        if ((hasT3 && negCount > 0) || (posCount >= 2 && negCount == 0)) {
            return BotanyVisualTier.PREMIUM;
        }
        if (!hasT3 && hasT2 && negCount <= 1) {
            return BotanyVisualTier.SELECTA;
        }
        return BotanyVisualTier.COMMON;
    }

    // ==================== CIRUGÍA ====================

    public static boolean canApplySurgery(BotanyGenome genome, int maxEdits) {
        return genome != null
            && (!genome.positives().isEmpty() || !genome.negatives().isEmpty())
            && maxEdits > 0
            && genome.edits() < maxEdits;
    }

    /**
     * Aplica una cirugía genética respetando {@code edits < maxEdits}.
     * Permite operar cepas "Solo Bajón" (0 positivos, >= 1 negativo) para potenciar/mutar negativos.
     * Recalcula VisualTier y actualiza el color según ascenso/descenso o degradación a WITHERED.
     */
    public static SurgeryResult applySurgery(
        BotanyGenome genome,
        BotanyCatalyst.Surgery catalyst,
        int maxEdits,
        Random rng
    ) {
        if (genome == null) {
            throw new IllegalArgumentException("genome must not be null");
        }
        if (catalyst == null) {
            throw new IllegalArgumentException("catalyst must not be null");
        }
        if (genome.positives().isEmpty() && genome.negatives().isEmpty()) {
            throw new IllegalStateException("No se puede operar una semilla sin efectos");
        }
        if (maxEdits <= 0 || genome.edits() >= maxEdits) {
            throw new IllegalStateException("Límite de cirugías alcanzado: " + genome.edits() + "/" + maxEdits);
        }

        Random effectiveRng = rng != null ? rng : new Random();
        BotanyVisualTier previousTier = computeVisualTier(genome);

        EnumMap<BotanyEffect, Integer> nextPos = new EnumMap<>(BotanyEffect.class);
        nextPos.putAll(genome.positives());
        EnumMap<BotanyEffect, Integer> nextNeg = new EnumMap<>(BotanyEffect.class);
        nextNeg.putAll(genome.negatives());

        double roll = effectiveRng.nextDouble();
        SurgeryOutcome outcome = SurgeryOutcome.NO_CHANGE;
        BotanyEffect affected = null;

        switch (catalyst) {
            case DIAMOND -> {
                if (roll < catalyst.negativeChance()) {
                    if (!nextNeg.isEmpty()) {
                        affected = pickRandomKey(nextNeg, effectiveRng);
                        int lvl = nextNeg.get(affected);
                        if (lvl <= 1) {
                            // No dejar la semilla completamente vacía (0 pos y 0 neg)
                            if (!nextPos.isEmpty() || nextNeg.size() > 1) {
                                nextNeg.remove(affected);
                                outcome = SurgeryOutcome.REMOVED_NEGATIVE;
                            } else {
                                affected = null;
                            }
                        } else {
                            nextNeg.put(affected, lvl - 1);
                            outcome = SurgeryOutcome.WEAKENED_NEGATIVE;
                        }
                    }
                } else if (roll < catalyst.negativeChance() + catalyst.positiveChance()) {
                    if (!nextPos.isEmpty()) {
                        affected = pickRandomKey(nextPos, effectiveRng);
                        int lvl = nextPos.get(affected);
                        if (lvl <= 1) {
                            nextPos.remove(affected);
                            outcome = SurgeryOutcome.REMOVED_POSITIVE;
                        } else {
                            nextPos.put(affected, lvl - 1);
                            outcome = SurgeryOutcome.WEAKENED_POSITIVE;
                        }
                    }
                }
            }
            case COBALT_TITANIUM -> {
                boolean crashOnly = nextPos.isEmpty() && !nextNeg.isEmpty();
                if (crashOnly) {
                    if (roll < 0.90) {
                        affected = pickRandomKey(nextNeg, effectiveRng);
                        int lvl = nextNeg.get(affected);
                        nextNeg.put(affected, Math.min(BotanyEffect.MAX_LEVEL, lvl + 1));
                        outcome = SurgeryOutcome.BOOSTED_NEGATIVE;
                    } else {
                        BotanyEffect source = pickRandomKey(nextNeg, effectiveRng);
                        int lvl = nextNeg.get(source);
                        List<BotanyEffect> sameTierPool = BotanyEffect.byTier(false, source.tier());
                        List<BotanyEffect> candidates = sameTierPool.stream()
                            .filter(e -> e != source && !nextNeg.containsKey(e))
                            .toList();
                        if (candidates.isEmpty()) {
                            candidates = sameTierPool.stream().filter(e -> e != source).toList();
                        }
                        if (!candidates.isEmpty()) {
                            BotanyEffect replacement = candidates.get(effectiveRng.nextInt(candidates.size()));
                            nextNeg.remove(source);
                            nextNeg.merge(replacement, lvl, Math::max);
                            affected = replacement;
                            outcome = SurgeryOutcome.MUTATED_SAME_TIER;
                        }
                    }
                } else if (roll < catalyst.positiveChance()) {
                    if (!nextPos.isEmpty()) {
                        affected = pickRandomKey(nextPos, effectiveRng);
                        int lvl = nextPos.get(affected);
                        nextPos.put(affected, Math.min(BotanyEffect.MAX_LEVEL, lvl + 1));
                        outcome = SurgeryOutcome.BOOSTED_POSITIVE;
                    }
                } else if (roll < catalyst.positiveChance() + catalyst.negativeChance()) {
                    if (!nextNeg.isEmpty()) {
                        affected = pickRandomKey(nextNeg, effectiveRng);
                        int lvl = nextNeg.get(affected);
                        nextNeg.put(affected, Math.min(BotanyEffect.MAX_LEVEL, lvl + 1));
                        outcome = SurgeryOutcome.BOOSTED_NEGATIVE;
                    }
                } else {
                    List<BotanyEffect> allEffects = new ArrayList<>();
                    allEffects.addAll(nextPos.keySet());
                    allEffects.addAll(nextNeg.keySet());
                    if (!allEffects.isEmpty()) {
                        BotanyEffect source = allEffects.get(effectiveRng.nextInt(allEffects.size()));
                        EnumMap<BotanyEffect, Integer> targetMap = source.isPositive() ? nextPos : nextNeg;
                        int lvl = targetMap.get(source);
                        List<BotanyEffect> sameTierPool = BotanyEffect.byTier(source.isPositive(), source.tier());
                        List<BotanyEffect> candidates = sameTierPool.stream()
                            .filter(e -> e != source && !targetMap.containsKey(e))
                            .toList();
                        if (candidates.isEmpty()) {
                            candidates = sameTierPool.stream().filter(e -> e != source).toList();
                        }
                        if (!candidates.isEmpty()) {
                            BotanyEffect replacement = candidates.get(effectiveRng.nextInt(candidates.size()));
                            targetMap.remove(source);
                            targetMap.merge(replacement, lvl, Math::max);
                            affected = replacement;
                            outcome = SurgeryOutcome.MUTATED_SAME_TIER;
                        }
                    }
                }
            }
            case NETHERITE, TUNGSTEN_OSMIUM, IRIDIUM -> {
                if (roll < catalyst.negativeChance()) {
                    if (!nextNeg.isEmpty() && (!nextPos.isEmpty() || nextNeg.size() > 1)) {
                        affected = pickRandomKey(nextNeg, effectiveRng);
                        nextNeg.remove(affected);
                        outcome = SurgeryOutcome.REMOVED_NEGATIVE;
                    }
                } else {
                    if (!nextPos.isEmpty()) {
                        affected = pickRandomKey(nextPos, effectiveRng);
                        nextPos.remove(affected);
                        outcome = SurgeryOutcome.REMOVED_POSITIVE;
                    }
                }
            }
        }

        int nextEdits = Math.min(BotanyGenome.MAX_EDITS, genome.edits() + 1);
        BotanyGenome draft = new BotanyGenome(
            nextPos,
            nextNeg,
            nextEdits,
            genome.generation(),
            genome.tintRgb(),
            genome.breederUuid(),
            genome.breederName()
        );
        BotanyVisualTier nextTier = computeVisualTier(draft);
        int resolvedRgb = BotanyColorPalette.resolveColorForTransition(
            previousTier,
            nextTier,
            genome.tintRgb(),
            effectiveRng
        );

        BotanyGenome finalGenome = new BotanyGenome(
            nextPos,
            nextNeg,
            nextEdits,
            genome.generation(),
            resolvedRgb,
            genome.breederUuid(),
            genome.breederName()
        );
        return new SurgeryResult(
            finalGenome,
            outcome,
            affected,
            previousTier,
            nextTier,
            nextTier == BotanyVisualTier.WITHERED
        );
    }

    // ==================== CRUCE GENÉTICO ====================

    /**
     * Cruza dos genomas A y B produciendo Semilla C con {@code edits = 0}
     * y {@code generation = max(genA, genB) + 1}.
     * Tope: 2 positivos (3 solo con IRIDIUM + mutación silvestre) y 3 negativos.
     */
    public static CrossResult crossGenomes(
        BotanyGenome a,
        BotanyGenome b,
        BotanyCatalyst.Cross catalyst,
        double wildMutationChance,
        Random rng
    ) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("Parent genomes must not be null");
        }
        if (catalyst == null) {
            throw new IllegalArgumentException("Cross catalyst must not be null");
        }

        Random effectiveRng = rng != null ? rng : new Random();
        double roll = effectiveRng.nextDouble();
        CrossOutcome outcome;
        if (roll < catalyst.pureChance()) {
            outcome = CrossOutcome.PURE;
        } else if (roll < catalyst.pureChance() + catalyst.hybridChance()) {
            outcome = CrossOutcome.HYBRID;
        } else if (roll < catalyst.pureChance() + catalyst.hybridChance() + catalyst.dominantChance()) {
            outcome = CrossOutcome.DOMINANT;
        } else {
            outcome = CrossOutcome.CURSED;
        }

        EnumMap<BotanyEffect, Integer> childPos = new EnumMap<>(BotanyEffect.class);
        EnumMap<BotanyEffect, Integer> childNeg = new EnumMap<>(BotanyEffect.class);

        BotanyGenome colorParent = null;

        switch (outcome) {
            case PURE -> {
                EnumMap<BotanyEffect, Integer> mergedPos = mergeMax(a.positives(), b.positives());
                capEffectsRandomly(mergedPos, MAX_CROSS_POSITIVES, effectiveRng);
                childPos.putAll(mergedPos);
                colorParent = effectiveRng.nextBoolean() ? a : b;
            }
            case HYBRID -> {
                EnumMap<BotanyEffect, Integer> poolPos = mergeMax(a.positives(), b.positives());
                for (Map.Entry<BotanyEffect, Integer> e : poolPos.entrySet()) {
                    if (effectiveRng.nextBoolean()) {
                        childPos.put(e.getKey(), e.getValue());
                    }
                }
                if (childPos.isEmpty() && !poolPos.isEmpty()) {
                    BotanyEffect fallback = pickRandomKey(poolPos, effectiveRng);
                    childPos.put(fallback, poolPos.get(fallback));
                }
                capEffectsRandomly(childPos, MAX_CROSS_POSITIVES, effectiveRng);

                EnumMap<BotanyEffect, Integer> poolNeg = mergeMax(a.negatives(), b.negatives());
                for (Map.Entry<BotanyEffect, Integer> e : poolNeg.entrySet()) {
                    if (effectiveRng.nextBoolean()) {
                        childNeg.put(e.getKey(), e.getValue());
                    }
                }
                capEffectsRandomly(childNeg, MAX_CROSS_NEGATIVES, effectiveRng);
                colorParent = effectiveRng.nextBoolean() ? a : b;
            }
            case DOMINANT -> {
                BotanyGenome dom = effectiveRng.nextBoolean() ? a : b;
                childPos.putAll(dom.positives());
                capEffectsRandomly(childPos, MAX_CROSS_POSITIVES, effectiveRng);
                childNeg.putAll(dom.negatives());
                capEffectsRandomly(childNeg, MAX_CROSS_NEGATIVES, effectiveRng);
                colorParent = dom;
            }
            case CURSED -> {
                EnumMap<BotanyEffect, Integer> mergedNeg = mergeMax(a.negatives(), b.negatives());
                if (mergedNeg.isEmpty()) {
                    List<BotanyEffect> t1Negs = BotanyEffect.byTier(false, BotanyTier.T1);
                    mergedNeg.put(t1Negs.get(effectiveRng.nextInt(t1Negs.size())), 1);
                }
                capEffectsRandomly(mergedNeg, MAX_CROSS_NEGATIVES, effectiveRng);
                childNeg.putAll(mergedNeg);
            }
        }

        // Mutación silvestre (5% por defecto): añade 1 efecto sorpresa que ninguno de los padres tenía
        double clampedMutChance = clamp01(wildMutationChance);
        boolean mutationTriggered = false;
        BotanyEffect mutatedEffect = null;

        if (clampedMutChance > 0.0 && effectiveRng.nextDouble() < clampedMutChance) {
            int maxPosCap = (catalyst == BotanyCatalyst.Cross.IRIDIUM)
                ? MAX_CROSS_POSITIVES_IRIDIUM_MUTATION
                : MAX_CROSS_POSITIVES;
            boolean wantPositive = effectiveRng.nextBoolean();
            boolean canAddPos = childPos.size() < maxPosCap;
            boolean canAddNeg = childNeg.size() < MAX_CROSS_NEGATIVES;

            if (wantPositive && !canAddPos && canAddNeg) {
                wantPositive = false;
            } else if (!wantPositive && !canAddNeg && canAddPos) {
                wantPositive = true;
            }

            if ((wantPositive && canAddPos) || (!wantPositive && canAddNeg)) {
                List<BotanyEffect> pool = wantPositive ? BotanyEffect.positives() : BotanyEffect.negatives();
                List<BotanyEffect> surprisePool = pool.stream()
                    .filter(e -> !a.positives().containsKey(e) && !a.negatives().containsKey(e)
                              && !b.positives().containsKey(e) && !b.negatives().containsKey(e)
                              && !childPos.containsKey(e) && !childNeg.containsKey(e))
                    .toList();
                if (surprisePool.isEmpty()) {
                    surprisePool = pool.stream()
                        .filter(e -> !childPos.containsKey(e) && !childNeg.containsKey(e))
                        .toList();
                }
                if (!surprisePool.isEmpty()) {
                    mutatedEffect = surprisePool.get(effectiveRng.nextInt(surprisePool.size()));
                    if (mutatedEffect.isPositive()) {
                        childPos.put(mutatedEffect, 1);
                    } else {
                        childNeg.put(mutatedEffect, 1);
                    }
                    mutationTriggered = true;
                }
            }
        }

        int nextGen = Math.max(a.generation(), b.generation()) + 1;
        String inheritedUuid = a.breederUuid() != null ? a.breederUuid() : b.breederUuid();
        String inheritedName = a.breederUuid() != null ? a.breederName() : b.breederName();

        BotanyGenome draft = new BotanyGenome(
            childPos,
            childNeg,
            0,
            nextGen,
            BotanyColorPalette.MINT_GREEN,
            inheritedUuid,
            inheritedName
        );
        BotanyVisualTier nextTier = computeVisualTier(draft);
        BotanyVisualTier prevParentTier = colorParent != null ? computeVisualTier(colorParent) : BotanyVisualTier.WITHERED;
        int parentRgb = colorParent != null ? colorParent.tintRgb() : BotanyColorPalette.WITHERED_RGB;
        int resolvedRgb = BotanyColorPalette.resolveColorForTransition(prevParentTier, nextTier, parentRgb, effectiveRng);

        BotanyGenome finalChild = new BotanyGenome(
            childPos,
            childNeg,
            0,
            nextGen,
            resolvedRgb,
            inheritedUuid,
            inheritedName
        );
        return new CrossResult(finalChild, outcome, mutationTriggered, mutatedEffect, nextTier);
    }

    // ==================== HELPERS DE OFICIO AGRICULTOR (FARMER) ====================

    /**
     * Cupo máximo de plantas genéticas activas simultáneas por nivel de Agricultor.
     * Default congelado: 0 + level * 1, tope 10 (Nv.0 -> 0, Nv.1 -> 1 .. Nv.10 -> 10).
     */
    public static int maxActiveCropsForFarmerLevel(
        int farmerLevel,
        int slotsBase,
        int slotsPerLevel,
        int level10Bonus,
        int maxCap
    ) {
        if (farmerLevel <= 0 || maxCap <= 0) {
            return 0;
        }
        long raw = (long) slotsBase
            + (long) farmerLevel * Math.max(0, slotsPerLevel)
            + (farmerLevel >= 10 ? Math.max(0, level10Bonus) : 0L);
        return (int) Math.max(0L, Math.min(maxCap, raw));
    }

    public static int maxActiveCropsForFarmerLevel(int farmerLevel, int slotsBase, int slotsPerLevel, int maxCap) {
        return maxActiveCropsForFarmerLevel(farmerLevel, slotsBase, slotsPerLevel, DEFAULT_LEVEL_10_BONUS_SLOTS, maxCap);
    }

    public static int maxActiveCropsForFarmerLevel(int farmerLevel) {
        return maxActiveCropsForFarmerLevel(
            farmerLevel,
            DEFAULT_SLOTS_BASE,
            DEFAULT_SLOTS_PER_LEVEL,
            DEFAULT_LEVEL_10_BONUS_SLOTS,
            DEFAULT_MAX_ACTIVE_CROPS_CAP
        );
    }

    /**
     * Nivel 3+ de Agricultor otorga -5% en el costo en S/ del Laboratorio Genético.
     */
    public static double labDiscountRateForFarmerLevel(int farmerLevel) {
        return farmerLevel >= 3 ? 0.05 : 0.0;
    }

    public static double applyLabDiscount(double baseCostSoles, int farmerLevel) {
        if (!Double.isFinite(baseCostSoles) || baseCostSoles <= 0.0) {
            return 0.0;
        }
        double rate = labDiscountRateForFarmerLevel(farmerLevel);
        return Math.round(baseCostSoles * (1.0 - rate) * 100.0) / 100.0;
    }

    /**
     * Calcula los minutos de crecimiento según el Tier máximo de la cepa y el nivel de Agricultor:
     * Nv.2+: -5%, Nv.4+: -10%.
     */
    public static double computeGrowthMinutes(
        BotanyTier maxTier,
        int farmerLevel,
        int tier1Minutes,
        int tier2Minutes,
        int tier3Minutes
    ) {
        BotanyTier effectiveTier = maxTier != null ? maxTier : BotanyTier.T1;
        int baseMinutes = switch (effectiveTier) {
            case T1 -> Math.max(1, tier1Minutes);
            case T2 -> Math.max(1, tier2Minutes);
            case T3 -> Math.max(1, tier3Minutes);
        };
        double multiplier = 1.0;
        if (farmerLevel >= 4) {
            multiplier = 0.90;
        } else if (farmerLevel >= 2) {
            multiplier = 0.95;
        }
        return Math.max(1.0, baseMinutes * multiplier);
    }

    public static long computeGrowthMillis(
        BotanyTier maxTier,
        int farmerLevel,
        int tier1Minutes,
        int tier2Minutes,
        int tier3Minutes
    ) {
        double minutes = computeGrowthMinutes(maxTier, farmerLevel, tier1Minutes, tier2Minutes, tier3Minutes);
        return Math.round(minutes * 60_000.0);
    }

    /**
     * Nivel 5+ de Agricultor otorga +5% de probabilidad de obtener 2.ª semilla al cosechar (todos los tiers).
     */
    public static double doubleSeedChanceForFarmerLevel(int farmerLevel, BotanyTier maxTier) {
        return farmerLevel >= 5 ? 0.05 : 0.0;
    }

    // ==================== HELPERS INTERNOS ====================

    private static EnumMap<BotanyEffect, Integer> mergeMax(
        Map<BotanyEffect, Integer> a,
        Map<BotanyEffect, Integer> b
    ) {
        EnumMap<BotanyEffect, Integer> merged = new EnumMap<>(BotanyEffect.class);
        if (a != null) {
            merged.putAll(a);
        }
        if (b != null) {
            for (Map.Entry<BotanyEffect, Integer> e : b.entrySet()) {
                merged.merge(e.getKey(), e.getValue(), Math::max);
            }
        }
        return merged;
    }

    private static void capEffectsRandomly(EnumMap<BotanyEffect, Integer> map, int cap, Random rng) {
        if (map.size() <= cap) {
            return;
        }
        List<BotanyEffect> keys = new ArrayList<>(map.keySet());
        Collections.shuffle(keys, rng);
        for (int i = cap; i < keys.size(); i++) {
            map.remove(keys.get(i));
        }
    }

    private static BotanyEffect pickRandomKey(Map<BotanyEffect, Integer> map, Random rng) {
        List<BotanyEffect> keys = new ArrayList<>(map.keySet());
        return keys.get(rng.nextInt(keys.size()));
    }

    private static BotanyEffect pickByRoll(List<BotanyEffect> pool, double roll01) {
        int idx = indexForRoll(pool.size(), roll01);
        return pool.get(idx);
    }

    private static int indexForRoll(int size, double roll01) {
        if (size <= 1) return 0;
        double clamped = Math.min(0.999999999, clamp01(roll01));
        int idx = (int) Math.floor(clamped * size);
        return Math.max(0, Math.min(size - 1, idx));
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) return 0.0;
        return Math.max(0.0, Math.min(1.0, value));
    }
}
