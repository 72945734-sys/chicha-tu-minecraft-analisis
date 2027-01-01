package com.elfr8d.chichatuminecraft.forging;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Deterministic daily generator and Value-Driven Pricing Engine for Blacksmith Commissions.
 * Pure Java (no Bukkit runtime dependencies) so every rule is exhaustively testable in JUnit 5.
 *
 * Guarantees:
 * - Daily set of commissions (default 5) sorted strictly from highest payout (#0) to lowest (#4).
 * - Slot #0 (highest payout) is ALWAYS a custom Blacksmith item (ctm:) from MID or LATE tier
 *   and is the ONLY commission requiring a specific ForgeEffect RPG trait.
 * - Required vanilla enchantments NEVER exceed vanilla max level (no overcharged requirements)
 *   and NEVER contain mutually incompatible enchantments.
 * - Rewards are computed logically from material value + non-linear enchant values + RPG effect
 *   bonus + multi-enchant combo multiplier, including randomized "special rolls" on basic gear.
 */
public final class BlacksmithCommissionGenerator {

    public record GeneratorConfig(
        int dailyCount,
        double minRewardSoles,
        double maxRewardSoles,
        double rewardMultiplier,
        double xpPer1000Soles,
        boolean allowEpicEffectOnTopTier
    ) {
        public static GeneratorConfig defaults() {
            return new GeneratorConfig(5, 1200.0, 30000.0, 1.0, 12.0, true);
        }
    }

    public record PieceSpec(
        String itemId,
        String displayName,
        String fallbackMaterialName,
        boolean customItem,
        BlacksmithCommission.EquipmentKind kind,
        double baseValueSoles,
        boolean lateTierCustom
    ) {}

    public record EnchantSpec(
        String key,
        int vanillaMaxLevel,
        String exclusionGroup,
        double[] valuesByLevel,
        boolean treasureOnly
    ) {
        public double valueForLevel(int level) {
            int idx = Math.max(1, Math.min(vanillaMaxLevel, level)) - 1;
            if (idx >= valuesByLevel.length) {
                return valuesByLevel[valuesByLevel.length - 1];
            }
            return valuesByLevel[idx];
        }
    }

    private static final double[] VAL_COMMON = {300.0, 650.0, 1150.0, 1900.0, 2900.0};
    private static final double[] VAL_VALUABLE = {450.0, 950.0, 1850.0, 2600.0};
    private static final double[] VAL_TREASURE_SINGLE = {2200.0};
    private static final double[] VAL_TREASURE_MULTI = {800.0, 1500.0, 2400.0};

    private static final Map<String, EnchantSpec> ENCHANT_CATALOG;
    private static final Map<BlacksmithCommission.EquipmentKind, List<EnchantSpec>> ENCHANTS_BY_KIND;

    private static final List<PieceSpec> IRON_POOL;
    private static final List<PieceSpec> DIAMOND_POOL;
    private static final List<PieceSpec> NETHERITE_POOL;
    private static final List<PieceSpec> CUSTOM_EARLY_POOL;
    private static final List<PieceSpec> CUSTOM_MID_POOL;
    private static final List<PieceSpec> CUSTOM_LATE_POOL;

    static {
        Map<String, EnchantSpec> catalog = new LinkedHashMap<>();
        registerEnchant(catalog, new EnchantSpec("sharpness", 5, "weapon_dmg", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("smite", 5, "weapon_dmg", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("bane_of_arthropods", 5, "weapon_dmg", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("efficiency", 5, "tool_eff", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("unbreaking", 3, "durability", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("fortune", 3, "tool_drop", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("silk_touch", 1, "tool_drop", VAL_TREASURE_SINGLE, true));
        registerEnchant(catalog, new EnchantSpec("looting", 3, "sword_loot", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("fire_aspect", 2, "sword_fire", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("sweeping_edge", 3, "sword_sweep", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("knockback", 2, "sword_kb", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("protection", 4, "armor_prot", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("fire_protection", 4, "armor_prot", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("blast_protection", 4, "armor_prot", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("projectile_protection", 4, "armor_prot", VAL_COMMON, false));
        registerEnchant(catalog, new EnchantSpec("thorns", 3, "armor_thorns", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("feather_falling", 4, "boots_fall", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("respiration", 3, "helm_resp", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("aqua_affinity", 1, "helm_aqua", new double[]{900.0}, false));
        registerEnchant(catalog, new EnchantSpec("depth_strider", 3, "boots_move", VAL_VALUABLE, false));
        registerEnchant(catalog, new EnchantSpec("frost_walker", 2, "boots_move", VAL_TREASURE_MULTI, true));
        registerEnchant(catalog, new EnchantSpec("soul_speed", 3, "boots_soul", VAL_TREASURE_MULTI, true));
        registerEnchant(catalog, new EnchantSpec("swift_sneak", 3, "legs_sneak", VAL_TREASURE_MULTI, true));
        registerEnchant(catalog, new EnchantSpec("mending", 1, "mending", new double[]{2500.0}, true));
        ENCHANT_CATALOG = Map.copyOf(catalog);

        Map<BlacksmithCommission.EquipmentKind, List<EnchantSpec>> byKind = new LinkedHashMap<>();
        byKind.put(BlacksmithCommission.EquipmentKind.PICKAXE, enchants(catalog,
            "efficiency", "unbreaking", "fortune", "silk_touch", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.SHOVEL, enchants(catalog,
            "efficiency", "unbreaking", "fortune", "silk_touch", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.HOE, enchants(catalog,
            "efficiency", "unbreaking", "fortune", "silk_touch", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.AXE, enchants(catalog,
            "efficiency", "unbreaking", "sharpness", "smite", "fortune", "silk_touch", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.SWORD, enchants(catalog,
            "sharpness", "smite", "bane_of_arthropods", "unbreaking", "looting", "fire_aspect", "sweeping_edge", "knockback", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.CUSTOM_WEAPON, enchants(catalog,
            "sharpness", "smite", "unbreaking", "looting", "fire_aspect", "sweeping_edge", "knockback", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.HELMET, enchants(catalog,
            "protection", "fire_protection", "blast_protection", "projectile_protection", "unbreaking", "respiration", "aqua_affinity", "thorns", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.CHESTPLATE, enchants(catalog,
            "protection", "fire_protection", "blast_protection", "projectile_protection", "unbreaking", "thorns", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.LEGGINGS, enchants(catalog,
            "protection", "fire_protection", "blast_protection", "projectile_protection", "unbreaking", "thorns", "swift_sneak", "mending"));
        byKind.put(BlacksmithCommission.EquipmentKind.BOOTS, enchants(catalog,
            "protection", "fire_protection", "blast_protection", "projectile_protection", "unbreaking", "feather_falling", "depth_strider", "frost_walker", "thorns", "soul_speed", "mending"));
        ENCHANTS_BY_KIND = Map.copyOf(byKind);

        IRON_POOL = List.of(
            vanilla("IRON_PICKAXE", "Pico de Hierro", BlacksmithCommission.EquipmentKind.PICKAXE, 900.0),
            vanilla("IRON_AXE", "Hacha de Hierro", BlacksmithCommission.EquipmentKind.AXE, 850.0),
            vanilla("IRON_SHOVEL", "Pala de Hierro", BlacksmithCommission.EquipmentKind.SHOVEL, 750.0),
            vanilla("IRON_SWORD", "Espada de Hierro", BlacksmithCommission.EquipmentKind.SWORD, 850.0),
            vanilla("IRON_HELMET", "Casco de Hierro", BlacksmithCommission.EquipmentKind.HELMET, 800.0),
            vanilla("IRON_CHESTPLATE", "Pechera de Hierro", BlacksmithCommission.EquipmentKind.CHESTPLATE, 1000.0),
            vanilla("IRON_LEGGINGS", "Grebas de Hierro", BlacksmithCommission.EquipmentKind.LEGGINGS, 950.0),
            vanilla("IRON_BOOTS", "Botas de Hierro", BlacksmithCommission.EquipmentKind.BOOTS, 750.0)
        );

        DIAMOND_POOL = List.of(
            vanilla("DIAMOND_PICKAXE", "Pico de Diamante", BlacksmithCommission.EquipmentKind.PICKAXE, 2700.0),
            vanilla("DIAMOND_AXE", "Hacha de Diamante", BlacksmithCommission.EquipmentKind.AXE, 2600.0),
            vanilla("DIAMOND_SHOVEL", "Pala de Diamante", BlacksmithCommission.EquipmentKind.SHOVEL, 2200.0),
            vanilla("DIAMOND_SWORD", "Espada de Diamante", BlacksmithCommission.EquipmentKind.SWORD, 2500.0),
            vanilla("DIAMOND_HELMET", "Casco de Diamante", BlacksmithCommission.EquipmentKind.HELMET, 2600.0),
            vanilla("DIAMOND_CHESTPLATE", "Pechera de Diamante", BlacksmithCommission.EquipmentKind.CHESTPLATE, 3200.0),
            vanilla("DIAMOND_LEGGINGS", "Grebas de Diamante", BlacksmithCommission.EquipmentKind.LEGGINGS, 3000.0),
            vanilla("DIAMOND_BOOTS", "Botas de Diamante", BlacksmithCommission.EquipmentKind.BOOTS, 2400.0)
        );

        NETHERITE_POOL = List.of(
            vanilla("NETHERITE_PICKAXE", "Pico de Netherita", BlacksmithCommission.EquipmentKind.PICKAXE, 6600.0),
            vanilla("NETHERITE_AXE", "Hacha de Netherita", BlacksmithCommission.EquipmentKind.AXE, 6400.0),
            vanilla("NETHERITE_SHOVEL", "Pala de Netherita", BlacksmithCommission.EquipmentKind.SHOVEL, 5600.0),
            vanilla("NETHERITE_SWORD", "Espada de Netherita", BlacksmithCommission.EquipmentKind.SWORD, 6400.0),
            vanilla("NETHERITE_HELMET", "Casco de Netherita", BlacksmithCommission.EquipmentKind.HELMET, 6200.0),
            vanilla("NETHERITE_CHESTPLATE", "Pechera de Netherita", BlacksmithCommission.EquipmentKind.CHESTPLATE, 7400.0),
            vanilla("NETHERITE_LEGGINGS", "Grebas de Netherita", BlacksmithCommission.EquipmentKind.LEGGINGS, 7000.0),
            vanilla("NETHERITE_BOOTS", "Botas de Netherita", BlacksmithCommission.EquipmentKind.BOOTS, 6000.0)
        );

        CUSTOM_EARLY_POOL = buildCustomPool(ForgeTier.EARLY);
        CUSTOM_MID_POOL = buildCustomPool(ForgeTier.MID);
        CUSTOM_LATE_POOL = buildCustomPool(ForgeTier.LATE);
    }

    private BlacksmithCommissionGenerator() {}

    private static void registerEnchant(Map<String, EnchantSpec> map, EnchantSpec spec) {
        map.put(spec.key(), spec);
    }

    private static List<EnchantSpec> enchants(Map<String, EnchantSpec> catalog, String... keys) {
        List<EnchantSpec> out = new ArrayList<>(keys.length);
        for (String k : keys) {
            EnchantSpec s = catalog.get(k);
            if (s != null) out.add(s);
        }
        return List.copyOf(out);
    }

    private static PieceSpec vanilla(String matName, String label, BlacksmithCommission.EquipmentKind kind, double baseValue) {
        return new PieceSpec(
            "minecraft:" + matName.toLowerCase(Locale.ROOT),
            label,
            matName,
            false,
            kind,
            baseValue,
            false
        );
    }

    private static List<PieceSpec> buildCustomPool(ForgeTier tier) {
        List<PieceSpec> out = new ArrayList<>();
        for (ForgeRecipe recipe : ForgeRecipeCatalog.byTier(tier)) {
            if (recipe.hasCustomBase()
                || ExpandedShulkerMath.isExpandedShulkerId(recipe.resultCustomId())
                || recipe.resultCustomId().endsWith("_elytra_chestplate")) {
                continue;
            }
            BlacksmithCommission.EquipmentKind kind = inferEquipmentKind(recipe);
            double baseVal = computeCustomPieceBaseValue(recipe);
            out.add(new PieceSpec(
                recipe.resultCustomId(),
                recipe.displayName(),
                recipe.baseVanillaMaterialName(),
                true,
                kind,
                baseVal,
                tier == ForgeTier.LATE
            ));
        }
        return List.copyOf(out);
    }

    private static BlacksmithCommission.EquipmentKind inferEquipmentKind(ForgeRecipe recipe) {
        String base = recipe.baseVanillaMaterialName().toUpperCase(Locale.ROOT);
        if (base.endsWith("_PICKAXE")) return BlacksmithCommission.EquipmentKind.PICKAXE;
        if (base.endsWith("_AXE")) return BlacksmithCommission.EquipmentKind.AXE;
        if (base.endsWith("_SHOVEL")) return BlacksmithCommission.EquipmentKind.SHOVEL;
        if (base.endsWith("_HOE")) return BlacksmithCommission.EquipmentKind.HOE;
        if (base.endsWith("_HELMET")) return BlacksmithCommission.EquipmentKind.HELMET;
        if (base.endsWith("_CHESTPLATE")) return BlacksmithCommission.EquipmentKind.CHESTPLATE;
        if (base.endsWith("_LEGGINGS")) return BlacksmithCommission.EquipmentKind.LEGGINGS;
        if (base.endsWith("_BOOTS")) return BlacksmithCommission.EquipmentKind.BOOTS;
        return BlacksmithCommission.EquipmentKind.CUSTOM_WEAPON;
    }

    private static double computeCustomPieceBaseValue(ForgeRecipe recipe) {
        // Logical base value grounded in real forge S/ fee + materials + tier scarcity
        return switch (recipe.tier()) {
            case EARLY -> Math.round((3600.0 + recipe.costSoles() * 2.2) / 50.0) * 50.0; // ~4,450 - 5,600
            case MID -> Math.round((6600.0 + recipe.costSoles() * 1.9) / 50.0) * 50.0;   // ~9,150 - 11,550
            case LATE -> Math.round((10500.0 + recipe.costSoles() * 1.05) / 50.0) * 50.0; // ~15,200 - 18,400
        };
    }

    public static EnchantSpec getEnchantSpec(String rawKey) {
        return ENCHANT_CATALOG.get(BlacksmithCommission.normalizeEnchantKey(rawKey));
    }

    public static int vanillaMaxLevel(String rawKey) {
        EnchantSpec spec = getEnchantSpec(rawKey);
        return spec != null ? spec.vanillaMaxLevel() : 1;
    }

    public static long deterministicSeed(String dayKey) {
        String input = "ctm_blacksmith_commissions_v1:" + (dayKey != null ? dayKey.trim() : "");
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        long h = 0xcbf29ce484222325L;
        for (byte b : bytes) {
            h ^= (b & 0xffL);
            h *= 0x100000001b3L;
        }
        return h;
    }

    /**
     * Generates the daily set of Blacksmith Commissions deterministically for a given dayKey,
     * strictly ordered from highest reward (#0 Maestro) to lowest reward (#4 Básico).
     */
    public static List<BlacksmithCommission> generateForDay(String dayKey, GeneratorConfig cfg) {
        GeneratorConfig config = cfg != null ? cfg : GeneratorConfig.defaults();
        int count = Math.max(1, Math.min(7, config.dailyCount()));
        Random rng = new Random(deterministicSeed(dayKey));
        Set<String> usedItemIds = new HashSet<>();

        List<BlacksmithCommission> generated = new ArrayList<>(count);

        // Slot 0 (Maestro — guaranteed highest): ALWAYS custom MID or LATE + RPG ForgeEffect
        BlacksmithCommission top = generateTopTierCommission(dayKey, rng, usedItemIds, config);
        generated.add(top);

        // Remaining slots: Expert -> Difficult -> Intermediate -> Basic
        for (int i = 1; i < count; i++) {
            BlacksmithCommission next = switch (i) {
                case 1 -> generateExpertCommission(dayKey, rng, usedItemIds, config);
                case 2 -> generateDifficultCommission(dayKey, rng, usedItemIds, config);
                case 3 -> generateIntermediateCommission(dayKey, rng, usedItemIds, config);
                default -> generateBasicCommission(dayKey, rng, usedItemIds, config);
            };
            generated.add(next);
        }

        // Keep top custom+RPG commission guaranteed at index 0, sort the remaining slots strictly DESC by price
        List<BlacksmithCommission> rest = new ArrayList<>(generated.subList(1, generated.size()));
        rest.sort(Comparator.comparingDouble(BlacksmithCommission::fullRewardSoles).reversed()
            .thenComparing(BlacksmithCommission::itemId));

        // Ensure strict non-increasing order from slot 0 downward
        List<BlacksmithCommission> ordered = new ArrayList<>(count);
        double maxRest = rest.isEmpty() ? 0.0 : rest.get(0).fullRewardSoles();
        if (top.fullRewardSoles() < maxRest + 500.0) {
            double bumped = clampAndRound50(maxRest + 1500.0, config.minRewardSoles(), config.maxRewardSoles());
            double xp = computeCommissionXp(bumped, config.xpPer1000Soles());
            top = new BlacksmithCommission(
                0, top.commissionId(), dayKey, BlacksmithCommission.DifficultyTier.MAESTRO,
                top.itemId(), top.itemDisplayName(), top.fallbackMaterialName(), top.customItem(),
                top.equipmentKind(), top.requiredEnchantments(), top.requiredForgeEffect(),
                top.requiredForgeEffectMinTier(), bumped, xp, top.specialRoll()
            );
        }
        ordered.add(top.withAssignedSlot(0, BlacksmithCommission.DifficultyTier.MAESTRO));
        for (int i = 0; i < rest.size(); i++) {
            int slot = i + 1;
            ordered.add(rest.get(i).withAssignedSlot(slot, BlacksmithCommission.DifficultyTier.forSortedIndex(slot)));
        }
        return List.copyOf(ordered);
    }

    private static BlacksmithCommission generateTopTierCommission(
        String dayKey, Random rng, Set<String> usedItemIds, GeneratorConfig cfg
    ) {
        // 65% LATE custom, 35% MID custom -> always MID or LATE custom Blacksmith item
        boolean pickLate = rng.nextDouble() < 0.65;
        PieceSpec piece = pickUnused(pickLate ? CUSTOM_LATE_POOL : CUSTOM_MID_POOL, rng, usedItemIds);
        usedItemIds.add(piece.itemId());

        // 3 high-level vanilla enchantments (never overcharged)
        Map<String, Integer> enchants = rollEnchantments(piece.kind(), 3, 3, 5, true, rng);

        // Compatible RPG ForgeEffect (exclusive to top commission!)
        List<ForgeEffect> effectPool = ForgeEffect.forCategory(piece.kind().forgeCategory());
        ForgeEffect effect = effectPool.isEmpty() ? null : effectPool.get(rng.nextInt(effectPool.size()));
        int effectMinTier = 1;
        if (effect != null && cfg.allowEpicEffectOnTopTier() && piece.lateTierCustom() && rng.nextDouble() < 0.55) {
            effectMinTier = 2; // Épico+
        }

        double reward = computeLogicalReward(piece, enchants, effect, effectMinTier, cfg);
        // Ensure top commission feels meaningfully high (~18,000 - 30,000 S/)
        double minTop = Math.min(cfg.maxRewardSoles(), Math.max(17500.0 * cfg.rewardMultiplier(), cfg.minRewardSoles()));
        reward = clampAndRound50(Math.max(reward, minTop), cfg.minRewardSoles(), cfg.maxRewardSoles());
        double xp = computeCommissionXp(reward, cfg.xpPer1000Soles());

        return new BlacksmithCommission(
            0, dayKey + "#0:" + piece.itemId(), dayKey, BlacksmithCommission.DifficultyTier.MAESTRO,
            piece.itemId(), piece.displayName(), piece.fallbackMaterialName(), true,
            piece.kind(), enchants, effect, effectMinTier, reward, xp, false
        );
    }

    private static BlacksmithCommission generateExpertCommission(
        String dayKey, Random rng, Set<String> usedItemIds, GeneratorConfig cfg
    ) {
        double roll = rng.nextDouble();
        List<PieceSpec> pool = roll < 0.45 ? NETHERITE_POOL : (roll < 0.80 ? CUSTOM_MID_POOL : CUSTOM_EARLY_POOL);
        PieceSpec piece = pickUnused(pool, rng, usedItemIds);
        usedItemIds.add(piece.itemId());

        int enchantCount = piece.customItem() && pool == CUSTOM_MID_POOL ? 2 : (2 + rng.nextInt(2));
        Map<String, Integer> enchants = rollEnchantments(piece.kind(), enchantCount, 3, 5, true, rng);

        double maxCap = Math.min(cfg.maxRewardSoles() * 0.62, 17500.0 * cfg.rewardMultiplier());
        double reward = computeLogicalReward(piece, enchants, null, 0, cfg);
        reward = clampAndRound50(Math.min(reward, maxCap), cfg.minRewardSoles(), cfg.maxRewardSoles());
        return new BlacksmithCommission(
            1, dayKey + "#1:" + piece.itemId(), dayKey, BlacksmithCommission.DifficultyTier.EXPERTO,
            piece.itemId(), piece.displayName(), piece.fallbackMaterialName(), piece.customItem(),
            piece.kind(), enchants, null, 0, reward, computeCommissionXp(reward, cfg.xpPer1000Soles()), false
        );
    }

    private static BlacksmithCommission generateDifficultCommission(
        String dayKey, Random rng, Set<String> usedItemIds, GeneratorConfig cfg
    ) {
        boolean pickEarlyCustom = rng.nextDouble() < 0.45;
        PieceSpec piece = pickUnused(pickEarlyCustom ? CUSTOM_EARLY_POOL : DIAMOND_POOL, rng, usedItemIds);
        usedItemIds.add(piece.itemId());

        int enchantCount = pickEarlyCustom ? 2 : (2 + rng.nextInt(2));
        Map<String, Integer> enchants = rollEnchantments(piece.kind(), enchantCount, 2, 4, false, rng);

        double reward = computeLogicalReward(piece, enchants, null, 0, cfg);
        reward = clampAndRound50(Math.min(reward, 10500.0 * cfg.rewardMultiplier()), cfg.minRewardSoles(), cfg.maxRewardSoles());
        return new BlacksmithCommission(
            2, dayKey + "#2:" + piece.itemId(), dayKey, BlacksmithCommission.DifficultyTier.DIFICIL,
            piece.itemId(), piece.displayName(), piece.fallbackMaterialName(), piece.customItem(),
            piece.kind(), enchants, null, 0, reward, computeCommissionXp(reward, cfg.xpPer1000Soles()), false
        );
    }

    private static BlacksmithCommission generateIntermediateCommission(
        String dayKey, Random rng, Set<String> usedItemIds, GeneratorConfig cfg
    ) {
        // 25% special roll: Iron piece with 1 high-level vanilla enchant (e.g., Efficiency V / Sharpness IV-V)
        boolean specialIron = rng.nextDouble() < 0.25;
        PieceSpec piece = pickUnused(specialIron ? IRON_POOL : DIAMOND_POOL, rng, usedItemIds);
        usedItemIds.add(piece.itemId());

        Map<String, Integer> enchants;
        if (specialIron) {
            enchants = rollSpecialHighEnchant(piece.kind(), rng);
        } else {
            int count = 1 + rng.nextInt(2);
            enchants = rollEnchantments(piece.kind(), count, 1, 3, false, rng);
        }

        double reward = computeLogicalReward(piece, enchants, null, 0, cfg);
        reward = clampAndRound50(Math.min(reward, 6000.0 * cfg.rewardMultiplier()), cfg.minRewardSoles(), cfg.maxRewardSoles());
        return new BlacksmithCommission(
            3, dayKey + "#3:" + piece.itemId(), dayKey, BlacksmithCommission.DifficultyTier.INTERMEDIO,
            piece.itemId(), piece.displayName(), piece.fallbackMaterialName(), false,
            piece.kind(), enchants, null, 0, reward, computeCommissionXp(reward, cfg.xpPer1000Soles()), specialIron
        );
    }

    private static BlacksmithCommission generateBasicCommission(
        String dayKey, Random rng, Set<String> usedItemIds, GeneratorConfig cfg
    ) {
        PieceSpec piece = pickUnused(IRON_POOL, rng, usedItemIds);
        usedItemIds.add(piece.itemId());

        // 10% rare special roll on basic Iron piece (e.g. Efficiency V on Iron Pickaxe -> price jumps logically!)
        boolean specialRoll = rng.nextDouble() < 0.10;
        Map<String, Integer> enchants = specialRoll
            ? rollSpecialHighEnchant(piece.kind(), rng)
            : rollEnchantments(piece.kind(), 1 + rng.nextInt(2), 1, 2, false, rng);

        double reward = computeLogicalReward(piece, enchants, null, 0, cfg);
        reward = clampAndRound50(reward, cfg.minRewardSoles(), cfg.maxRewardSoles());
        return new BlacksmithCommission(
            4, dayKey + "#4:" + piece.itemId(), dayKey, BlacksmithCommission.DifficultyTier.BASICO,
            piece.itemId(), piece.displayName(), piece.fallbackMaterialName(), false,
            piece.kind(), enchants, null, 0, reward, computeCommissionXp(reward, cfg.xpPer1000Soles()), specialRoll
        );
    }

    private static PieceSpec pickUnused(List<PieceSpec> pool, Random rng, Set<String> usedIds) {
        List<PieceSpec> candidates = new ArrayList<>();
        for (PieceSpec p : pool) {
            if (!usedIds.contains(p.itemId())) {
                candidates.add(p);
            }
        }
        List<PieceSpec> effective = candidates.isEmpty() ? pool : candidates;
        return effective.get(rng.nextInt(effective.size()));
    }

    /**
     * Rolls mutually compatible vanilla enchantments for the given EquipmentKind,
     * strictly bounded by each enchantment's vanilla max level (never overcharged).
     */
    public static Map<String, Integer> rollEnchantments(
        BlacksmithCommission.EquipmentKind kind,
        int desiredCount,
        int minTierLevel,
        int maxTierLevel,
        boolean allowTreasure,
        Random rng
    ) {
        List<EnchantSpec> all = ENCHANTS_BY_KIND.getOrDefault(kind, List.of());
        List<EnchantSpec> pool = new ArrayList<>();
        for (EnchantSpec spec : all) {
            if (!allowTreasure && spec.treasureOnly()) continue;
            pool.add(spec);
        }
        if (pool.isEmpty()) pool.addAll(all);

        Map<String, Integer> chosen = new LinkedHashMap<>();
        Set<String> usedGroups = new HashSet<>();
        int guard = 0;
        while (chosen.size() < desiredCount && !pool.isEmpty() && guard++ < 40) {
            EnchantSpec pick = pool.get(rng.nextInt(pool.size()));
            if (chosen.containsKey(pick.key()) || usedGroups.contains(pick.exclusionGroup())) {
                continue;
            }
            int hi = Math.min(pick.vanillaMaxLevel(), Math.max(1, maxTierLevel));
            int lo = Math.min(hi, Math.max(1, minTierLevel));
            int level = (lo == hi) ? lo : (lo + rng.nextInt(hi - lo + 1));
            chosen.put(pick.key(), level);
            usedGroups.add(pick.exclusionGroup());
        }
        return chosen;
    }

    private static Map<String, Integer> rollSpecialHighEnchant(BlacksmithCommission.EquipmentKind kind, Random rng) {
        List<EnchantSpec> all = ENCHANTS_BY_KIND.getOrDefault(kind, List.of());
        List<EnchantSpec> highCandidates = new ArrayList<>();
        for (EnchantSpec spec : all) {
            if (!spec.treasureOnly() && spec.vanillaMaxLevel() >= 3) {
                highCandidates.add(spec);
            }
        }
        if (highCandidates.isEmpty()) {
            return rollEnchantments(kind, 1, 2, 3, false, rng);
        }
        EnchantSpec pick = highCandidates.get(rng.nextInt(highCandidates.size()));
        Map<String, Integer> out = new LinkedHashMap<>();
        out.put(pick.key(), pick.vanillaMaxLevel()); // Vanilla max (e.g. Efficiency V, Sharpness V, Protection IV, Unbreaking III)
        return out;
    }

    /**
     * Pure logical pricing formula:
     * (baseMaterialValue + sum(enchantValue) + rpgEffectBonus) * comboMultiplier * rewardMultiplier
     * rounded to clean multiples of 50 S/.
     */
    public static double computeLogicalReward(
        PieceSpec piece,
        Map<String, Integer> enchantments,
        ForgeEffect forgeEffect,
        int forgeEffectMinTier,
        GeneratorConfig cfg
    ) {
        double total = piece != null ? piece.baseValueSoles() : 800.0;
        int enchantCount = 0;
        if (enchantments != null) {
            for (Map.Entry<String, Integer> e : enchantments.entrySet()) {
                EnchantSpec spec = getEnchantSpec(e.getKey());
                if (spec != null) {
                    total += spec.valueForLevel(e.getValue());
                    enchantCount++;
                }
            }
        }
        if (forgeEffect != null && forgeEffectMinTier > 0) {
            boolean late = piece != null && piece.lateTierCustom();
            double effectBonus = switch (forgeEffectMinTier) {
                case 1 -> late ? 4500.0 : 3500.0;
                case 2 -> late ? 6500.0 : 5000.0;
                default -> 8500.0;
            };
            total += effectBonus;
        }
        double comboMult = switch (enchantCount) {
            case 0, 1 -> 1.00;
            case 2 -> 1.08;
            case 3 -> 1.16;
            default -> 1.24;
        };
        double mult = cfg != null ? cfg.rewardMultiplier() : 1.0;
        double minR = cfg != null ? cfg.minRewardSoles() : 1200.0;
        double maxR = cfg != null ? cfg.maxRewardSoles() : 30000.0;
        return clampAndRound50(total * comboMult * mult, minR, maxR);
    }

    public static double computeCommissionXp(double rewardSoles, double xpPer1000Soles) {
        if (rewardSoles <= 0.0 || xpPer1000Soles <= 0.0) return 0.0;
        return Math.round((rewardSoles / 1000.0) * xpPer1000Soles * 10.0) / 10.0;
    }

    public static double clampAndRound50(double raw, double min, double max) {
        double clamped = Math.max(min, Math.min(max, raw));
        double rounded = Math.round(clamped / 50.0) * 50.0;
        return Math.max(min, Math.min(max, rounded));
    }

    public static boolean areMutuallyIncompatible(String keyA, String keyB) {
        EnchantSpec a = getEnchantSpec(keyA);
        EnchantSpec b = getEnchantSpec(keyB);
        if (a == null || b == null) return false;
        return !a.key().equals(b.key()) && a.exclusionGroup().equals(b.exclusionGroup());
    }
}
