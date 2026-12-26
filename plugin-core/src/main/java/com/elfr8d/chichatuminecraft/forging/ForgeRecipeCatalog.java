package com.elfr8d.chichatuminecraft.forging;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Pure static catalog of all progressive custom equipment forge recipes (Block 5A).
 * Feeds both the Blacksmith Forge Station and the /recetas Recipe Viewer in Block 5B,
 * and defines the authoritative set of forge-exclusive custom equipment IDs blocked on vanilla tables.
 */
public final class ForgeRecipeCatalog {

    private static final List<ForgeRecipe> RECIPES;
    private static final Map<String, ForgeRecipe> BY_ID;
    private static final Map<String, ForgeRecipe> BY_RESULT_CUSTOM_ID;
    private static final Set<String> EXCLUSIVE_CUSTOM_IDS;

    static {
        List<ForgeRecipe> list = List.of(
            // ==================== EARLY: HIERRO -> TITANIO (Ligero / Movilidad) ====================
            new ForgeRecipe(
                "forge_titanium_helmet",
                "Casco Ligero de Titanio",
                "ctm:titanium_helmet",
                ForgeTier.EARLY,
                ForgeCategory.ARMOR,
                "Ligero · Movilidad",
                "IRON_HELMET",
                ordered("ctm:titanium_ingot", 5),
                450.0,
                1,
                "ctm:tunche_whistling_soul",
                0.10,
                22.0
            ),
            new ForgeRecipe(
                "forge_titanium_chestplate",
                "Pechera Ligera de Titanio",
                "ctm:titanium_chestplate",
                ForgeTier.EARLY,
                ForgeCategory.ARMOR,
                "Ligero · Movilidad",
                "IRON_CHESTPLATE",
                ordered("ctm:titanium_ingot", 8),
                650.0,
                2,
                "ctm:tunche_whistling_soul",
                0.12,
                32.0
            ),
            new ForgeRecipe(
                "forge_titanium_leggings",
                "Grebas Ligeras de Titanio",
                "ctm:titanium_leggings",
                ForgeTier.EARLY,
                ForgeCategory.ARMOR,
                "Ligero · Movilidad",
                "IRON_LEGGINGS",
                ordered("ctm:titanium_ingot", 7),
                600.0,
                1,
                "ctm:tunche_whistling_soul",
                0.10,
                28.0
            ),
            new ForgeRecipe(
                "forge_titanium_boots",
                "Botas Ligeras de Titanio",
                "ctm:titanium_boots",
                ForgeTier.EARLY,
                ForgeCategory.ARMOR,
                "Ligero · Movilidad",
                "IRON_BOOTS",
                ordered("ctm:titanium_ingot", 4),
                400.0,
                1,
                "ctm:tunche_whistling_soul",
                0.10,
                20.0
            ),
            new ForgeRecipe(
                "forge_titanium_scythe",
                "Guadaña de Titanio",
                "ctm:titanium_scythe",
                ForgeTier.EARLY,
                ForgeCategory.WEAPON,
                "Ligero · Sangrado",
                "IRON_SWORD",
                ordered("ctm:titanium_ingot", 4, "minecraft:stick", 2),
                750.0,
                2,
                "ctm:tunche_whistling_soul",
                0.12,
                35.0
            ),
            new ForgeRecipe(
                "forge_frost_blade",
                "Espada de Escarcha Glaciar",
                "ctm:frost_blade",
                ForgeTier.EARLY,
                ForgeCategory.WEAPON,
                "Titanio · Hielo",
                "IRON_SWORD",
                ordered("ctm:titanium_ingot", 4, "minecraft:blue_ice", 4),
                900.0,
                2,
                "ctm:tunche_whistling_soul",
                0.12,
                40.0
            ),

            // ==================== MID: DIAMANTE -> COBALTO (Movilidad / Ofensiva Arcana) ====================
            new ForgeRecipe(
                "forge_cobalt_helmet",
                "Capucha Mágica de Cobalto",
                "ctm:cobalt_helmet",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Cobalto · Movilidad/Arcano",
                "DIAMOND_HELMET",
                ordered("ctm:cobalt_ingot", 5, "minecraft:amethyst_shard", 2),
                1500.0,
                4,
                "ctm:osmium_ingot",
                0.10,
                55.0
            ),
            new ForgeRecipe(
                "forge_cobalt_chestplate",
                "Túnica Mágica de Cobalto",
                "ctm:cobalt_chestplate",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Cobalto · Movilidad/Arcano",
                "DIAMOND_CHESTPLATE",
                ordered("ctm:cobalt_ingot", 8, "minecraft:amethyst_shard", 4),
                2100.0,
                5,
                "ctm:osmium_ingot",
                0.12,
                75.0
            ),
            new ForgeRecipe(
                "forge_cobalt_leggings",
                "Grebas Mágicas de Cobalto",
                "ctm:cobalt_leggings",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Cobalto · Movilidad/Arcano",
                "DIAMOND_LEGGINGS",
                ordered("ctm:cobalt_ingot", 7, "minecraft:amethyst_shard", 3),
                1850.0,
                4,
                "ctm:osmium_ingot",
                0.10,
                68.0
            ),
            new ForgeRecipe(
                "forge_cobalt_boots",
                "Botas Mágicas de Cobalto",
                "ctm:cobalt_boots",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Cobalto · Movilidad/Arcano",
                "DIAMOND_BOOTS",
                ordered("ctm:cobalt_ingot", 4, "minecraft:amethyst_shard", 2),
                1350.0,
                4,
                "ctm:osmium_ingot",
                0.10,
                50.0
            ),
            new ForgeRecipe(
                "forge_cobalt_staff",
                "Bastón de Cobalto",
                "ctm:cobalt_staff",
                ForgeTier.MID,
                ForgeCategory.WEAPON,
                "Cobalto · Ofensiva Arcana",
                "DIAMOND_SWORD",
                ordered("ctm:cobalt_ingot", 4, "minecraft:amethyst_shard", 3, "minecraft:blaze_rod", 2),
                2300.0,
                5,
                "ctm:osmium_ingot",
                0.12,
                85.0
            ),

            // ==================== MID: DIAMANTE -> TUNGSTENO (Defensa / Tanque) ====================
            new ForgeRecipe(
                "forge_tungsten_helmet",
                "Yelmo Pesado de Tungsteno",
                "ctm:tungsten_helmet",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Tungsteno · Defensa/Tanque",
                "DIAMOND_HELMET",
                ordered("ctm:tungsten_ingot", 5),
                1600.0,
                4,
                "ctm:muki_osmium_heart",
                0.12,
                60.0
            ),
            new ForgeRecipe(
                "forge_tungsten_chestplate",
                "Coraza Pesada de Tungsteno",
                "ctm:tungsten_chestplate",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Tungsteno · Defensa/Tanque",
                "DIAMOND_CHESTPLATE",
                ordered("ctm:tungsten_ingot", 8, "ctm:muki_osmium_heart", 1),
                2400.0,
                5,
                "ctm:osmium_ingot",
                0.12,
                85.0
            ),
            new ForgeRecipe(
                "forge_tungsten_leggings",
                "Quijotes Pesados de Tungsteno",
                "ctm:tungsten_leggings",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Tungsteno · Defensa/Tanque",
                "DIAMOND_LEGGINGS",
                ordered("ctm:tungsten_ingot", 7),
                2050.0,
                4,
                "ctm:muki_osmium_heart",
                0.12,
                72.0
            ),
            new ForgeRecipe(
                "forge_tungsten_boots",
                "Escarpes Pesados de Tungsteno",
                "ctm:tungsten_boots",
                ForgeTier.MID,
                ForgeCategory.ARMOR,
                "Tungsteno · Defensa/Tanque",
                "DIAMOND_BOOTS",
                ordered("ctm:tungsten_ingot", 4),
                1500.0,
                4,
                "ctm:muki_osmium_heart",
                0.12,
                55.0
            ),
            new ForgeRecipe(
                "forge_solar_blade",
                "Espada de Fuego Andino",
                "ctm:solar_blade",
                ForgeTier.MID,
                ForgeCategory.WEAPON,
                "Tungsteno · Fuego",
                "DIAMOND_SWORD",
                ordered("ctm:tungsten_ingot", 4, "minecraft:blaze_powder", 4, "ctm:sulfur_catalyst", 1),
                2600.0,
                6,
                "ctm:osmium_ingot",
                0.12,
                95.0
            ),

            // ==================== LATE: NETHERITE -> OSMIO & IRIDIO/PLATINO (Endgame / La Rinconada) ====================
            new ForgeRecipe(
                "forge_muki_pickaxe",
                "Pico del Muki",
                "ctm:muki_pickaxe",
                ForgeTier.LATE,
                ForgeCategory.TOOL,
                "Osmio · Minería Endgame",
                "NETHERITE_PICKAXE",
                ordered("ctm:osmium_ingot", 4, "ctm:tungsten_ingot", 3, "ctm:muki_osmium_heart", 1),
                4500.0,
                7,
                "ctm:iridium_ingot",
                0.12,
                130.0
            ),
            new ForgeRecipe(
                "forge_iridium_helmet",
                "Corona Reliquia de Iridio",
                "ctm:iridium_helmet",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio/Platino · Reliquia",
                "NETHERITE_HELMET",
                ordered("ctm:iridium_ingot", 4, "ctm:osmium_ingot", 2, "ctm:smithing_template_andino", 1),
                5500.0,
                8,
                "ctm:amaru_scale",
                0.15,
                160.0
            ),
            new ForgeRecipe(
                "forge_iridium_chestplate",
                "Coraza Reliquia de Iridio",
                "ctm:iridium_chestplate",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio/Platino · Reliquia",
                "NETHERITE_CHESTPLATE",
                ordered("ctm:iridium_ingot", 6, "ctm:osmium_ingot", 3, "ctm:amaru_scale", 1, "ctm:smithing_template_andino", 1),
                7000.0,
                9,
                "ctm:sulfur_catalyst",
                0.15,
                220.0
            ),
            new ForgeRecipe(
                "forge_iridium_leggings",
                "Grebas Reliquia de Iridio",
                "ctm:iridium_leggings",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio/Platino · Reliquia",
                "NETHERITE_LEGGINGS",
                ordered("ctm:iridium_ingot", 5, "ctm:osmium_ingot", 3, "ctm:smithing_template_andino", 1),
                6200.0,
                8,
                "ctm:amaru_scale",
                0.15,
                190.0
            ),
            new ForgeRecipe(
                "forge_iridium_boots",
                "Botas Reliquia de Iridio",
                "ctm:iridium_boots",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio/Platino · Reliquia",
                "NETHERITE_BOOTS",
                ordered("ctm:iridium_ingot", 4, "ctm:osmium_ingot", 2, "ctm:smithing_template_andino", 1),
                5200.0,
                8,
                "ctm:amaru_scale",
                0.15,
                150.0
            ),
            // ==================== LATE: IRIDIO OSCURO (ECLIPSE) — Conversión de estilo (2,000 S/, sin materiales extra) ====================
            new ForgeRecipe(
                "forge_iridium_dark_helmet",
                "Yelmo de Iridio Oscuro",
                "ctm:iridium_dark_helmet",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio Oscuro · Eclipse (Estilo)",
                "NETHERITE_HELMET",
                Map.of(),
                2000.0,
                1,
                null,
                0.0,
                0.0,
                "ctm:iridium_helmet"
            ),
            new ForgeRecipe(
                "forge_iridium_dark_chestplate",
                "Coraza de Iridio Oscuro",
                "ctm:iridium_dark_chestplate",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio Oscuro · Eclipse (Estilo)",
                "NETHERITE_CHESTPLATE",
                Map.of(),
                2000.0,
                1,
                null,
                0.0,
                0.0,
                "ctm:iridium_chestplate"
            ),
            new ForgeRecipe(
                "forge_iridium_dark_leggings",
                "Grebas de Iridio Oscuro",
                "ctm:iridium_dark_leggings",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio Oscuro · Eclipse (Estilo)",
                "NETHERITE_LEGGINGS",
                Map.of(),
                2000.0,
                1,
                null,
                0.0,
                0.0,
                "ctm:iridium_leggings"
            ),
            new ForgeRecipe(
                "forge_iridium_dark_boots",
                "Botas de Iridio Oscuro",
                "ctm:iridium_dark_boots",
                ForgeTier.LATE,
                ForgeCategory.ARMOR,
                "Iridio Oscuro · Eclipse (Estilo)",
                "NETHERITE_BOOTS",
                Map.of(),
                2000.0,
                1,
                null,
                0.0,
                0.0,
                "ctm:iridium_boots"
            ),
            new ForgeRecipe(
                "forge_inti_relic_sword",
                "Hoja Reliquia de Inti",
                "ctm:inti_relic_sword",
                ForgeTier.LATE,
                ForgeCategory.WEAPON,
                "Iridio/Platino · Fuego/Rayo",
                "NETHERITE_SWORD",
                ordered("ctm:iridium_ingot", 5, "ctm:osmium_ingot", 3, "ctm:amaru_scale", 1, "ctm:smithing_template_andino", 1),
                7500.0,
                10,
                "ctm:sulfur_catalyst",
                0.15,
                260.0
            ),
            new ForgeRecipe(
                "forge_tunche_scythe",
                "Guadaña del Tunche",
                "ctm:tunche_scythe",
                ForgeTier.LATE,
                ForgeCategory.WEAPON,
                "Iridio/Platino · Espectro",
                "NETHERITE_SWORD",
                ordered("ctm:iridium_ingot", 5, "ctm:osmium_ingot", 3, "ctm:tunche_whistling_soul", 1, "ctm:smithing_template_andino", 1),
                7200.0,
                9,
                "ctm:amaru_scale",
                0.15,
                250.0
            ),
            new ForgeRecipe(
                "forge_amaru_staff",
                "Báculo de Amaru",
                "ctm:amaru_staff",
                ForgeTier.LATE,
                ForgeCategory.WEAPON,
                "Iridio/Platino · Tormenta",
                "NETHERITE_SWORD",
                ordered("ctm:iridium_ingot", 5, "ctm:osmium_ingot", 3, "ctm:amaru_scale", 1, "ctm:smithing_template_andino", 1),
                7500.0,
                10,
                "ctm:sulfur_catalyst",
                0.15,
                260.0
            )
        );

        Map<String, ForgeRecipe> byId = new LinkedHashMap<>();
        Map<String, ForgeRecipe> byResult = new LinkedHashMap<>();
        Set<String> exclusives = new LinkedHashSet<>();
        for (ForgeRecipe recipe : list) {
            if (byId.put(recipe.id(), recipe) != null) {
                throw new IllegalStateException("Duplicate ForgeRecipe id: " + recipe.id());
            }
            if (byResult.put(recipe.resultCustomId(), recipe) != null) {
                throw new IllegalStateException("Duplicate ForgeRecipe resultCustomId: " + recipe.resultCustomId());
            }
            exclusives.add(recipe.resultCustomId());
        }

        RECIPES = List.copyOf(list);
        BY_ID = Collections.unmodifiableMap(byId);
        BY_RESULT_CUSTOM_ID = Collections.unmodifiableMap(byResult);
        EXCLUSIVE_CUSTOM_IDS = Collections.unmodifiableSet(exclusives);
    }

    private ForgeRecipeCatalog() {}

    private static Map<String, Integer> ordered(Object... pairs) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return map;
    }

    public static List<ForgeRecipe> allRecipes() {
        return RECIPES;
    }

    public static Optional<ForgeRecipe> findById(String recipeId) {
        if (recipeId == null || recipeId.isBlank()) return Optional.empty();
        return Optional.ofNullable(BY_ID.get(recipeId));
    }

    public static Optional<ForgeRecipe> findByResultCustomId(String customId) {
        if (customId == null || customId.isBlank()) return Optional.empty();
        return Optional.ofNullable(BY_RESULT_CUSTOM_ID.get(customId));
    }

    public static List<ForgeRecipe> byTier(ForgeTier tier) {
        if (tier == null) return List.of();
        return RECIPES.stream().filter(r -> r.tier() == tier).toList();
    }

    public static List<ForgeRecipe> byCategory(ForgeCategory category) {
        if (category == null) return List.of();
        return RECIPES.stream().filter(r -> r.category() == category).toList();
    }

    public static List<ForgeRecipe> byTierAndCategory(ForgeTier tier, ForgeCategory category) {
        if (tier == null || category == null) return List.of();
        return RECIPES.stream().filter(r -> r.tier() == tier && r.category() == category).toList();
    }

    public static List<ForgeRecipe> availableForLevel(int blacksmithLevel) {
        if (blacksmithLevel <= 0) return List.of();
        return RECIPES.stream().filter(r -> r.canCraftAtLevel(blacksmithLevel)).toList();
    }

    public static boolean isForgeExclusiveItem(String customId) {
        return customId != null && EXCLUSIVE_CUSTOM_IDS.contains(customId);
    }

    public static Set<String> allExclusiveCustomIds() {
        return EXCLUSIVE_CUSTOM_IDS;
    }
}
