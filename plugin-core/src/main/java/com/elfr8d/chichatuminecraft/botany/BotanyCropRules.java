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
    public static final String WEED_JOINT_ID = "ctm:weed_joint";
    public static final int DEFAULT_JOINT_MAX_PUFFS = 3;
    public static final String CROP_BLOCK_COMMON = "ctm:weed_crop_common";
    public static final String CROP_BLOCK_PREMIUM = "ctm:weed_crop_premium";
    public static final String CROP_BLOCK_WITHERED = "ctm:weed_crop_withered";

    public static final int MATURE_STAGE = 3;
    public static final int GROWTH_TRANSITIONS = 3;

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

        int maxSlots = BotanyGeneticsMath.maxActiveCropsForFarmerLevel(farmerLevel, slotsBase, slotsPerLevel, maxCap);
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

    // ==================== COSECHA Y ROTURA DESTRUCTIVA ====================

    public static HarvestOutcome evaluateManualHarvest(
        BotanyGenome cropGenome,
        boolean cropCorrupted,
        int stage,
        UUID harvesterUuid,
        int harvesterFarmerLevel,
        double doubleSeedRoll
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

        double bonusChance = BotanyGeneticsMath.doubleSeedChanceForFarmerLevel(harvesterFarmerLevel, cropGenome.maxTier());
        boolean dropSecondSeed = bonusChance > 0.0 && Double.isFinite(doubleSeedRoll) && doubleSeedRoll >= 0.0 && doubleSeedRoll < bonusChance;
        int seedCount = dropSecondSeed ? 2 : 1;
        return new HarvestOutcome(
            true,
            cropGenome,
            seedCount,
            cropGenome,
            dropSecondSeed ? cropGenome : null,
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
