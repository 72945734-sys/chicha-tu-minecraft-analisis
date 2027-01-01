package com.elfr8d.chichatuminecraft.botany;

import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Reglas puras (100% libres de Bukkit) para obtención, plantado, crecimiento,
 * anti-exploits y cosecha de Genética Botánica.
 */
public final class BotanyCropRules {

    public static final String WEED_SEED_ID = "ctm:weed_seed";
    public static final String WEED_BUD_ID = "ctm:weed_bud";
    public static final String WEED_BUD_DRIED_ID = "ctm:weed_bud_dried";
    public static final String WEED_JOINT_ID = "ctm:weed_joint";
    public static final String AMETHYST_BONEMEAL_ID = "ctm:amethyst_bonemeal";
    public static final String WATERING_CAN_ID = "ctm:watering_can";
    public static final int DEFAULT_WATERING_CAN_MAX_CHARGES = 5;
    public static final int DEFAULT_JOINT_MAX_PUFFS = 3;
    public static final String CROP_BLOCK_COMMON = "ctm:weed_crop_common";
    public static final String CROP_BLOCK_PREMIUM = "ctm:weed_crop_premium";
    public static final String CROP_BLOCK_WITHERED = "ctm:weed_crop_withered";

    public static final int MATURE_STAGE = 3;
    public static final int UPPER_MATURE_STAGE = 4;
    public static final int AMETHYST_BONEMEAL_MAX_TARGET_STAGE = 2;
    public static final int GROWTH_TRANSITIONS = 3;

    public static final double BASE_EXTRA_SEED_CHANCE = 0.25;
    public static final double FORTUNE_EXTRA_SEED_CHANCE_PER_LEVEL = 0.15;
    public static final int MAX_HARVEST_SEEDS = 3;

    public static final Set<String> VALID_SOIL_NAMES = Set.of(
        "FARMLAND",
        "DIRT",
        "GRASS_BLOCK",
        "PODZOL",
        "MOSS_BLOCK"
    );

    private BotanyCropRules() {}

    public enum CropBlockType {
        COMMON(CROP_BLOCK_COMMON),
        PREMIUM(CROP_BLOCK_PREMIUM),
        WITHERED(CROP_BLOCK_WITHERED);

        private final String blockId;

        CropBlockType(String blockId) {
            this.blockId = blockId;
        }

        public String blockId() {
            return blockId;
        }
    }

    public enum PlantDenyReason {
        NONE,
        DISABLED,
        INVALID_SOIL,
        BLOCKED_ABOVE,
        NO_BUILD_PERMISSION,
        FARMER_REQUIRED,
        CROP_LIMIT_REACHED
    }

    public record PlantDecision(
        boolean allowed,
        PlantDenyReason denyReason,
        boolean corrupted,
        BotanyGenome plantedGenome,
        CropBlockType blockType,
        int maxSlots,
        int activeGeneticCrops
    ) {}

    public enum BonemealMode {
        BLOCK,
        CORRUPT;

        public static BonemealMode fromString(String raw) {
            if (raw != null && "CORRUPT".equalsIgnoreCase(raw.trim())) {
                return CORRUPT;
            }
            return BLOCK;
        }
    }

    public enum BonemealAction {
        ALLOW,
        CANCEL_ONLY,
        CORRUPT_TO_WITHERED
    }

    public enum AmethystBonemealResult {
        APPLY_ADVANCE,
        STAGE_LIMIT_REACHED,
        ALREADY_MATURE,
        NOT_REGISTERED
    }

    public enum WateringCanResult {
        APPLY_MATURE,
        EMPTY_CAN,
        TOO_YOUNG,
        ALREADY_MATURE,
        BLOCKED_ABOVE,
        NOT_REGISTERED
    }

    public record HarvestOutcome(
        boolean dropBud,
        BotanyGenome budGenome,
        int seedCount,
        BotanyGenome primarySeedGenome,
        BotanyGenome bonusSeedGenome,
        boolean corruptedOutcome,
        boolean foreignHarvest
    ) {}

    // ==================== SUELO, PROPIEDAD Y BLOQUE VISUAL ====================

    public static boolean isValidSoilName(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        return VALID_SOIL_NAMES.contains(materialName.trim().toUpperCase(java.util.Locale.ROOT));
    }

    public static boolean isForeignBreeder(BotanyGenome genome, UUID playerUuid) {
        if (genome == null || genome.isWild()) {
            return false;
        }
        if (playerUuid == null) {
            return true;
        }
        return !genome.breederUuid().equalsIgnoreCase(playerUuid.toString());
    }

    public static CropBlockType resolveCropBlockType(BotanyGenome genome, boolean corrupted) {
        if (corrupted || genome == null || genome.isWithered()) {
            return CropBlockType.WITHERED;
        }
        if (BotanyGeneticsMath.computeVisualTier(genome).isPremiumOrHigher()) {
            return CropBlockType.PREMIUM;
        }
        return CropBlockType.COMMON;
    }

    // ==================== PLANTADO ====================

    public static PlantDecision evaluatePlanting(
        boolean botanyEnabled,
        BotanyGenome seedGenome,
        UUID planterUuid,
        int farmerLevel,
        int activeGeneticCrops,
        int slotsBase,
        int slotsPerLevel,
        int maxCap,
        boolean validSoil,
        boolean airAbove,
        boolean canBuild
    ) {
        return evaluatePlanting(
            botanyEnabled, seedGenome, planterUuid, farmerLevel, activeGeneticCrops,
            slotsBase, slotsPerLevel, BotanyGeneticsMath.DEFAULT_LEVEL_10_BONUS_SLOTS, maxCap,
            validSoil, airAbove, canBuild
        );
    }

    public static PlantDecision evaluatePlanting(
        boolean botanyEnabled,
        BotanyGenome seedGenome,
        UUID planterUuid,
        int farmerLevel,
        int activeGeneticCrops,
        int slotsBase,
        int slotsPerLevel,
        int level10Bonus,
        int maxCap,
        boolean validSoil,
        boolean airAbove,
        boolean canBuild
    ) {
        if (!botanyEnabled) {
            return new PlantDecision(false, PlantDenyReason.DISABLED, false, seedGenome, CropBlockType.COMMON, 0, activeGeneticCrops);
        }
        if (seedGenome == null) {
            throw new IllegalArgumentException("seedGenome must not be null");
        }
        if (!validSoil) {
            return new PlantDecision(false, PlantDenyReason.INVALID_SOIL, false, seedGenome, CropBlockType.COMMON, 0, activeGeneticCrops);
        }
        if (!airAbove) {
            return new PlantDecision(false, PlantDenyReason.BLOCKED_ABOVE, false, seedGenome, CropBlockType.COMMON, 0, activeGeneticCrops);
        }
        if (!canBuild) {
            return new PlantDecision(false, PlantDenyReason.NO_BUILD_PERMISSION, false, seedGenome, CropBlockType.COMMON, 0, activeGeneticCrops);
        }

        boolean signed = seedGenome.isSigned();
        if (!signed) {
            CropBlockType blockType = resolveCropBlockType(seedGenome, false);
            return new PlantDecision(true, PlantDenyReason.NONE, false, seedGenome, blockType, 0, activeGeneticCrops);
        }

        if (farmerLevel < 1) {
            return new PlantDecision(false, PlantDenyReason.FARMER_REQUIRED, false, seedGenome, CropBlockType.COMMON, 0, activeGeneticCrops);
        }

        int maxSlots = BotanyGeneticsMath.maxActiveCropsForFarmerLevel(farmerLevel, slotsBase, slotsPerLevel, level10Bonus, maxCap);
        if (activeGeneticCrops >= maxSlots) {
            return new PlantDecision(
                false,
                PlantDenyReason.CROP_LIMIT_REACHED,
                false,
                seedGenome,
                CropBlockType.COMMON,
                maxSlots,
                activeGeneticCrops
            );
        }

        boolean foreign = isForeignBreeder(seedGenome, planterUuid);
        BotanyGenome effectiveGenome = foreign ? seedGenome.withWitheredCorruption() : seedGenome;
        CropBlockType blockType = resolveCropBlockType(effectiveGenome, foreign);
        return new PlantDecision(true, PlantDenyReason.NONE, foreign, effectiveGenome, blockType, maxSlots, activeGeneticCrops);
    }

    // ==================== CRECIMIENTO POR ETAPA ====================

    /**
     * Divide el tiempo total de crecimiento (con descuento de Agricultor) entre las 3 transiciones (0->1->2->3).
     */
    public static long computeStageDurationMillis(
        BotanyGenome genome,
        int farmerLevel,
        int tier1Minutes,
        int tier2Minutes,
        int tier3Minutes
    ) {
        BotanyTier maxTier = genome != null ? genome.maxTier() : BotanyTier.T1;
        long totalMillis = BotanyGeneticsMath.computeGrowthMillis(
            maxTier,
            farmerLevel,
            tier1Minutes,
            tier2Minutes,
            tier3Minutes
        );
        return Math.max(1_000L, Math.round((double) totalMillis / GROWTH_TRANSITIONS));
    }

    // ==================== BONE MEAL & ANTI-EXPLOIT ====================

    public static BonemealAction evaluateBonemeal(BonemealMode mode, boolean isRegisteredCrop, boolean alreadyCorrupted) {
        if (!isRegisteredCrop) {
            return BonemealAction.ALLOW;
        }
        if (mode == BonemealMode.CORRUPT && !alreadyCorrupted) {
            return BonemealAction.CORRUPT_TO_WITHERED;
        }
        return BonemealAction.CANCEL_ONLY;
    }

    public static AmethystBonemealResult evaluateAmethystBonemeal(boolean isRegisteredCrop, int currentStage) {
        if (!isRegisteredCrop) {
            return AmethystBonemealResult.NOT_REGISTERED;
        }
        if (currentStage >= MATURE_STAGE) {
            return AmethystBonemealResult.ALREADY_MATURE;
        }
        if (currentStage >= AMETHYST_BONEMEAL_MAX_TARGET_STAGE) {
            return AmethystBonemealResult.STAGE_LIMIT_REACHED;
        }
        return AmethystBonemealResult.APPLY_ADVANCE;
    }

    public static WateringCanResult evaluateWateringCan(
        boolean isRegisteredCrop,
        int currentStage,
        int charges,
        boolean canOccupyUpper
    ) {
        if (!isRegisteredCrop) {
            return WateringCanResult.NOT_REGISTERED;
        }
        if (currentStage >= MATURE_STAGE) {
            return WateringCanResult.ALREADY_MATURE;
        }
        if (currentStage < AMETHYST_BONEMEAL_MAX_TARGET_STAGE) {
            return WateringCanResult.TOO_YOUNG;
        }
        if (charges <= 0) {
            return WateringCanResult.EMPTY_CAN;
        }
        if (!canOccupyUpper) {
            return WateringCanResult.BLOCKED_ABOVE;
        }
        return WateringCanResult.APPLY_MATURE;
    }

    // ==================== COSECHA Y ROTURA DESTRUCTIVA ====================

    /**
     * Probabilidad de obtener una 2.ª semilla al cosechar una planta madura propia.
     * Base 25% + 15% por nivel de Fortuna + 5% si Agricultor Nv.5+ (todos los tiers).
     */
    public static double computeSecondSeedChance(int farmerLevel, int fortuneLevel, BotanyTier maxTier) {
        double chance = BASE_EXTRA_SEED_CHANCE
            + FORTUNE_EXTRA_SEED_CHANCE_PER_LEVEL * Math.max(0, fortuneLevel)
            + BotanyGeneticsMath.doubleSeedChanceForFarmerLevel(farmerLevel, maxTier);
        return Math.max(0.0, Math.min(1.0, chance));
    }

    /**
     * Probabilidad de obtener una 3.ª semilla al cosechar (solo con Fortuna >= 1).
     * Escala 15% por nivel de Fortuna (tope 75%).
     */
    public static double computeThirdSeedChance(int fortuneLevel) {
        if (fortuneLevel <= 0) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(0.75, FORTUNE_EXTRA_SEED_CHANCE_PER_LEVEL * fortuneLevel));
    }

    public static HarvestOutcome evaluateManualHarvest(
        BotanyGenome cropGenome,
        boolean cropCorrupted,
        int stage,
        UUID harvesterUuid,
        int harvesterFarmerLevel,
        double doubleSeedRoll
    ) {
        return evaluateManualHarvest(
            cropGenome,
            cropCorrupted,
            stage,
            harvesterUuid,
            harvesterFarmerLevel,
            0,
            doubleSeedRoll,
            1.0
        );
    }

    public static HarvestOutcome evaluateManualHarvest(
        BotanyGenome cropGenome,
        boolean cropCorrupted,
        int stage,
        UUID harvesterUuid,
        int harvesterFarmerLevel,
        int fortuneLevel,
        double secondSeedRoll,
        double thirdSeedRoll
    ) {
        if (cropGenome == null) {
            throw new IllegalArgumentException("cropGenome must not be null");
        }
        boolean foreign = isForeignBreeder(cropGenome, harvesterUuid);
        boolean compromised = cropCorrupted || foreign;

        if (stage < MATURE_STAGE) {
            boolean witheredSeed = compromised || cropGenome.isWithered();
            BotanyGenome seedOut = witheredSeed ? cropGenome.withWitheredCorruption() : cropGenome;
            return new HarvestOutcome(false, null, 1, seedOut, null, witheredSeed, foreign);
        }

        if (compromised) {
            BotanyGenome witheredBud = cropGenome.withWitheredCorruption();
            return new HarvestOutcome(true, witheredBud, 0, null, null, true, foreign);
        }

        int seedCount = 1;
        double secondChance = computeSecondSeedChance(harvesterFarmerLevel, fortuneLevel, cropGenome.maxTier());
        if (secondChance > 0.0 && Double.isFinite(secondSeedRoll) && secondSeedRoll >= 0.0 && secondSeedRoll < secondChance) {
            seedCount = 2;
            double thirdChance = computeThirdSeedChance(fortuneLevel);
            if (thirdChance > 0.0 && Double.isFinite(thirdSeedRoll) && thirdSeedRoll >= 0.0 && thirdSeedRoll < thirdChance) {
                seedCount = 3;
            }
        }
        seedCount = Math.min(MAX_HARVEST_SEEDS, seedCount);
        return new HarvestOutcome(
            true,
            cropGenome,
            seedCount,
            cropGenome,
            seedCount >= 2 ? cropGenome : null,
            cropGenome.isWithered(),
            false
        );
    }

    /**
     * Rotura destructiva (agua, pistón, caída del bloque soporte, explosión):
     * 0 cogollos y 1 semilla Marchita.
     */
    public static HarvestOutcome evaluateDestructiveBreak(BotanyGenome cropGenome) {
        if (cropGenome == null) {
            throw new IllegalArgumentException("cropGenome must not be null");
        }
        BotanyGenome witheredSeed = cropGenome.withWitheredCorruption();
        return new HarvestOutcome(false, null, 1, witheredSeed, null, true, false);
    }

    // ==================== WANDERING TRADER ====================

    public static int rollTraderOfferCount(int minOffers, int maxOffers, Random rng) {
        int min = Math.max(1, minOffers);
        int max = Math.max(min, maxOffers);
        if (min == max) {
            return min;
        }
        Random effective = rng != null ? rng : new Random();
        return min + effective.nextInt(max - min + 1);
    }

    public static int rollTraderEmeraldCost(int minCost, int maxCost, Random rng) {
        int min = Math.max(1, minCost);
        int max = Math.max(min, maxCost);
        if (min == max) {
            return min;
        }
        Random effective = rng != null ? rng : new Random();
        return min + effective.nextInt(max - min + 1);
    }
}
