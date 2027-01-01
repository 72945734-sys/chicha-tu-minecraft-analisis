package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Catálogo puro de recetas de la Mesa de Transmutación para Fase 1 (SPEC_SORCERY §5.1).
 * Incluye reactivos, pociones/incienso, varitas/estaciones y las 30 runas T1 y T2.
 */
public final class SorceryRecipeCatalog {

    public enum RecipeCategory {
        REAGENTS("Reactivos"),
        RUNES_T1("Runas T1"),
        RUNES_T2("Runas T2"),
        RUNES_T3("Runas T3"),
        POTIONS("Pociones & Tintas"),
        GEAR("Varitas & Estaciones"),
        IMBUING("Esencias & Sellos");

        private final String label;

        RecipeCategory(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Ingredient(String itemId, int amount, int requiredRuneTier) {
        public Ingredient(String itemId, int amount) {
            this(itemId, amount, 0);
        }
    }

    public record TransmuteRecipe(
        String id,
        String displayName,
        RecipeCategory category,
        String resultId,
        int resultAmount,
        int resultRuneTier,
        int minSorcererLevel,
        double solesCost,
        double xpReward,
        double solesReward,
        List<Ingredient> ingredients
    ) {
        public TransmuteRecipe {
            ingredients = List.copyOf(ingredients);
        }
    }

    public static final String BLANK_RUNE_STONE = "ctm:blank_rune_stone";
    public static final String CHARGED_AMETHYST = "ctm:charged_amethyst";
    public static final String ARCANE_INK = "ctm:arcane_ink";
    public static final String VOID_INK = "ctm:void_ink";
    public static final String GOLDEN_NETHER_WART = "ctm:golden_nether_wart";
    public static final String RECHARGED_DIAMOND = "ctm:recharged_diamond";
    public static final String ENERGIZED_REDSTONE = "ctm:energized_redstone";
    public static final String ARCANE_QUARTZ_CLOCK = "ctm:arcane_quartz_clock";
    public static final String MEMORY_PRISM = "ctm:memory_prism";
    public static final String CRYSTALLINE_BLAZE_ASH = "ctm:crystalline_blaze_ash";
    public static final String ETERNAL_ANDEAN_ICE = "ctm:eternal_andean_ice";
    public static final String RESONANT_LIGHTNING_ROD = "ctm:resonant_lightning_rod";
    public static final String CORRUPTED_SOUL_DUST = "ctm:corrupted_soul_dust";
    public static final String BLANK_SCROLL = "ctm:blank_scroll";
    public static final String SPELL_SCROLL = "ctm:spell_scroll";

    public static final String MANA_POTION_MINOR = "ctm:mana_potion_minor";
    public static final String MANA_ELIXIR_REFINED = "ctm:mana_elixir_refined";
    public static final String ARCANE_OVERLOAD_NECTAR = "ctm:arcane_overload_nectar";
    public static final String MEDITATION_INCENSE = "ctm:meditation_incense";
    public static final String MANA_CRYSTAL_CORE = "ctm:mana_crystal_core";

    public static final String RESONANT_ECHO_CORE = "ctm:resonant_echo_core";
    public static final String OSMIUM_RUNE_PLATE = "ctm:osmium_rune_plate";
    public static final String IRIDIUM_RUNE_PLATE = "ctm:iridium_rune_plate";
    public static final String CHULLACHAQUI_ROOT = "ctm:chullachaqui_ancestral_root";
    public static final String VOID_SENTINEL_SHARD = "ctm:void_sentinel_shard";
    public static final String MANA_SEAL = "ctm:mana_seal";

    public static final String RUNIC_LOOM_BLOCK = "ctm:runic_loom";
    public static final String TRANSMUTATION_TABLE_BLOCK = "ctm:transmutation_table";
    public static final String ARCANE_ALTAR_BLOCK = "ctm:arcane_altar";

    private static final List<TransmuteRecipe> ALL_RECIPES = buildAll();
    private static final Map<String, TransmuteRecipe> BY_ID = ALL_RECIPES.stream()
        .collect(Collectors.toUnmodifiableMap(TransmuteRecipe::id, r -> r));

    private SorceryRecipeCatalog() {}

    public static List<TransmuteRecipe> all() {
        return ALL_RECIPES;
    }

    public static TransmuteRecipe byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static List<TransmuteRecipe> byCategory(RecipeCategory cat) {
        return ALL_RECIPES.stream().filter(r -> r.category() == cat).toList();
    }

    private static List<TransmuteRecipe> buildAll() {
        List<TransmuteRecipe> list = new ArrayList<>();

        // --- Reactivos (14 recetas GUI) ---
        list.add(new TransmuteRecipe("reag_charged_amethyst", "Amatista Cargada", RecipeCategory.REAGENTS,
            CHARGED_AMETHYST, 1, 0, 1, 15.0, 2.0, 15.0, List.of(
                new Ingredient("minecraft:amethyst_shard", 1),
                new Ingredient("minecraft:experience_bottle", 1)
            )));
        list.add(new TransmuteRecipe("reag_arcane_ink", "Tinta Arcana", RecipeCategory.REAGENTS,
            ARCANE_INK, 1, 0, 1, 20.0, 3.0, 18.0, List.of(
                new Ingredient("minecraft:glow_ink_sac", 1),
                new Ingredient("minecraft:lapis_lazuli", 2),
                new Ingredient("minecraft:glowstone_dust", 1)
            )));
        list.add(new TransmuteRecipe("reag_void_ink", "Tinta del Vacío", RecipeCategory.REAGENTS,
            VOID_INK, 1, 0, 3, 85.0, 6.0, 45.0, List.of(
                new Ingredient(ARCANE_INK, 1),
                new Ingredient("minecraft:chorus_fruit", 2),
                new Ingredient("minecraft:ender_pearl", 1)
            )));
        list.add(new TransmuteRecipe("reag_golden_nether_wart", "Verruga del Nether Dorada", RecipeCategory.REAGENTS,
            GOLDEN_NETHER_WART, 1, 0, 1, 25.0, 3.0, 20.0, List.of(
                new Ingredient("minecraft:nether_wart", 1),
                new Ingredient("minecraft:gold_nugget", 4),
                new Ingredient("minecraft:experience_bottle", 1)
            )));
        list.add(new TransmuteRecipe("reag_recharged_diamond", "Diamante Recargado", RecipeCategory.REAGENTS,
            RECHARGED_DIAMOND, 1, 0, 2, 120.0, 6.0, 40.0, List.of(
                new Ingredient("minecraft:diamond", 1),
                new Ingredient("minecraft:experience_bottle", 3),
                new Ingredient("ctm:cobalt_ingot", 1)
            )));
        list.add(new TransmuteRecipe("reag_energized_redstone", "Polvo de Redstone Energizado", RecipeCategory.REAGENTS,
            ENERGIZED_REDSTONE, 1, 0, 1, 20.0, 3.0, 18.0, List.of(
                new Ingredient("minecraft:redstone", 4),
                new Ingredient(CHARGED_AMETHYST, 1)
            )));
        list.add(new TransmuteRecipe("reag_arcane_quartz_clock", "Reloj de Cuarzo Arcano", RecipeCategory.REAGENTS,
            ARCANE_QUARTZ_CLOCK, 1, 0, 2, 45.0, 4.0, 28.0, List.of(
                new Ingredient("minecraft:quartz", 2),
                new Ingredient(ENERGIZED_REDSTONE, 2),
                new Ingredient("minecraft:copper_ingot", 1)
            )));
        list.add(new TransmuteRecipe("reag_memory_prism", "Prisma de Memoria", RecipeCategory.REAGENTS,
            MEMORY_PRISM, 1, 0, 3, 110.0, 6.0, 45.0, List.of(
                new Ingredient("minecraft:comparator", 1),
                new Ingredient(RECHARGED_DIAMOND, 1),
                new Ingredient("ctm:cobalt_ingot", 1)
            )));
        list.add(new TransmuteRecipe("reag_crystalline_blaze_ash", "Ceniza de Blaze Cristalina", RecipeCategory.REAGENTS,
            CRYSTALLINE_BLAZE_ASH, 1, 0, 1, 35.0, 4.0, 24.0, List.of(
                new Ingredient("minecraft:blaze_powder", 2),
                new Ingredient("minecraft:magma_cream", 1),
                new Ingredient("minecraft:charcoal", 1)
            )));
        list.add(new TransmuteRecipe("reag_eternal_andean_ice", "Hielo Eterno Andino", RecipeCategory.REAGENTS,
            ETERNAL_ANDEAN_ICE, 1, 0, 1, 35.0, 4.0, 24.0, List.of(
                new Ingredient("minecraft:blue_ice", 2),
                new Ingredient("minecraft:snowball", 2),
                new Ingredient("minecraft:lapis_lazuli", 1)
            )));
        list.add(new TransmuteRecipe("reag_resonant_lightning_rod", "Pararrayos Resonante", RecipeCategory.REAGENTS,
            RESONANT_LIGHTNING_ROD, 1, 0, 1, 40.0, 4.0, 26.0, List.of(
                new Ingredient("minecraft:lightning_rod", 1),
                new Ingredient(ENERGIZED_REDSTONE, 2),
                new Ingredient("minecraft:prismarine_shard", 1)
            )));
        list.add(new TransmuteRecipe("reag_corrupted_soul_dust", "Polvo de Alma Corrompida", RecipeCategory.REAGENTS,
            CORRUPTED_SOUL_DUST, 1, 0, 2, 45.0, 5.0, 30.0, List.of(
                new Ingredient("minecraft:soul_sand", 2),
                new Ingredient("minecraft:fermented_spider_eye", 1),
                new Ingredient(GOLDEN_NETHER_WART, 1)
            )));
        list.add(new TransmuteRecipe("reag_blank_rune_stone", "Piedra Rúnica Virgen ×2", RecipeCategory.REAGENTS,
            BLANK_RUNE_STONE, 2, 0, 1, 15.0, 2.0, 15.0, List.of(
                new Ingredient("minecraft:smooth_stone", 2),
                new Ingredient(CHARGED_AMETHYST, 1)
            )));
        list.add(new TransmuteRecipe("reag_blank_scroll", "Pergamino Arcano Virgen", RecipeCategory.REAGENTS,
            BLANK_SCROLL, 1, 0, 1, 20.0, 2.5, 16.0, List.of(
                new Ingredient("minecraft:paper", 2),
                new Ingredient(ARCANE_INK, 1),
                new Ingredient("minecraft:string", 1)
            )));

        // --- Pociones e Incienso ---
        list.add(new TransmuteRecipe("pot_mana_minor", "Poción de Maná Menor", RecipeCategory.POTIONS,
            MANA_POTION_MINOR, 1, 0, 1, 25.0, 3.0, 20.0, List.of(
                new Ingredient("minecraft:glass_bottle", 1),
                new Ingredient(CHARGED_AMETHYST, 1),
                new Ingredient("minecraft:lapis_lazuli", 2)
            )));
        list.add(new TransmuteRecipe("pot_mana_elixir", "Elixir de Maná Refinado", RecipeCategory.POTIONS,
            MANA_ELIXIR_REFINED, 1, 0, 4, 95.0, 6.0, 40.0, List.of(
                new Ingredient(MANA_POTION_MINOR, 1),
                new Ingredient(GOLDEN_NETHER_WART, 1),
                new Ingredient(ENERGIZED_REDSTONE, 2),
                new Ingredient("ctm:cobalt_ingot", 1)
            )));
        list.add(new TransmuteRecipe("pot_meditation_incense", "Incienso de Meditación", RecipeCategory.POTIONS,
            MEDITATION_INCENSE, 1, 0, 2, 50.0, 4.0, 28.0, List.of(
                new Ingredient(GOLDEN_NETHER_WART, 1),
                new Ingredient(ARCANE_INK, 2),
                new Ingredient("minecraft:amethyst_shard", 1),
                new Ingredient("minecraft:charcoal", 1)
            )));
        list.add(new TransmuteRecipe("pot_arcane_overload_nectar", "Néctar de Sobrecarga Arcana", RecipeCategory.POTIONS,
            ARCANE_OVERLOAD_NECTAR, 1, 0, 7, 280.0, 14.0, 90.0, List.of(
                new Ingredient(MANA_ELIXIR_REFINED, 1),
                new Ingredient(RECHARGED_DIAMOND, 1),
                new Ingredient("ctm:osmium_ingot", 1),
                new Ingredient("minecraft:ghast_tear", 1),
                new Ingredient(SorceryElement.LIFE.essenceItemId(), 1, 2)
            )));
        list.add(new TransmuteRecipe("pot_mana_crystal_core", "Cristal de Maná Concentrado (+20M/+0.5s)", RecipeCategory.POTIONS,
            MANA_CRYSTAL_CORE, 1, 0, 5, 650.0, 30.0, 120.0, List.of(
                new Ingredient(CHARGED_AMETHYST, 4),
                new Ingredient(RECHARGED_DIAMOND, 2),
                new Ingredient("ctm:osmium_ingot", 1),
                new Ingredient(MEMORY_PRISM, 1)
            )));

        // --- Varitas, Grimorios y Estaciones ---
        list.add(new TransmuteRecipe("gear_algarrobo_wand", "Varita de Algarrobo (T1)", RecipeCategory.GEAR,
            "ctm:algarrobo_wand", 1, 0, 1, 80.0, 8.0, 40.0, List.of(
                new Ingredient("minecraft:stick", 2),
                new Ingredient(CHARGED_AMETHYST, 2),
                new Ingredient("minecraft:copper_ingot", 1)
            )));
        list.add(new TransmuteRecipe("gear_copper_amethyst_wand", "Varita de Cobre y Amatista (T2)", RecipeCategory.GEAR,
            "ctm:copper_amethyst_wand", 1, 0, 2, 260.0, 15.0, 80.0, List.of(
                new Ingredient("ctm:algarrobo_wand", 1),
                new Ingredient("minecraft:copper_ingot", 4),
                new Ingredient(RECHARGED_DIAMOND, 1),
                new Ingredient(ENERGIZED_REDSTONE, 2)
            )));
        list.add(new TransmuteRecipe("gear_grimoire_apprentice", "Grimorio de Aprendiz (T1)", RecipeCategory.GEAR,
            "ctm:grimoire_apprentice", 1, 0, 1, 140.0, 10.0, 50.0, List.of(
                new Ingredient("minecraft:book", 1),
                new Ingredient(ARCANE_INK, 2),
                new Ingredient(BLANK_SCROLL, 1),
                new Ingredient("minecraft:leather", 2)
            )));
        list.add(new TransmuteRecipe("gear_grimoire_cobalt", "Grimorio de Cobalto (T2)", RecipeCategory.GEAR,
            "ctm:grimoire_cobalt", 1, 0, 3, 380.0, 18.0, 110.0, List.of(
                new Ingredient("ctm:grimoire_apprentice", 1),
                new Ingredient("ctm:cobalt_ingot", 3),
                new Ingredient(RECHARGED_DIAMOND, 1),
                new Ingredient(VOID_INK, 1)
            )));
        list.add(new TransmuteRecipe("gear_runic_loom", "Mesa de Tejido Rúnico", RecipeCategory.GEAR,
            RUNIC_LOOM_BLOCK, 1, 0, 1, 150.0, 10.0, 50.0, List.of(
                new Ingredient("minecraft:crafting_table", 1),
                new Ingredient(CHARGED_AMETHYST, 2),
                new Ingredient("minecraft:lapis_block", 1),
                new Ingredient(ARCANE_INK, 1)
            )));
        list.add(new TransmuteRecipe("gear_transmutation_table", "Mesa de Transmutación", RecipeCategory.GEAR,
            TRANSMUTATION_TABLE_BLOCK, 1, 0, 1, 150.0, 10.0, 50.0, List.of(
                new Ingredient("minecraft:brewing_stand", 1),
                new Ingredient(CHARGED_AMETHYST, 2),
                new Ingredient("minecraft:copper_block", 1),
                new Ingredient("minecraft:amethyst_block", 1)
            )));
        list.add(new TransmuteRecipe("gear_arcane_altar", "Altar Arcano (Rituales T4–T5)", RecipeCategory.GEAR,
            ARCANE_ALTAR_BLOCK, 1, 0, 6, 650.0, 25.0, 160.0, List.of(
                new Ingredient("minecraft:obsidian", 4),
                new Ingredient("ctm:cobalt_ingot", 2),
                new Ingredient(RECHARGED_DIAMOND, 2),
                new Ingredient(MEMORY_PRISM, 1)
            )));

        // --- Esencias Elementales T1–T3 y Sello de Maná T1–T3 ---
        for (SorceryElement elem : SorceryElement.values()) {
            String ek = elem.name().toLowerCase(java.util.Locale.ROOT);
            String baseReag = switch (elem) {
                case FIRE -> CRYSTALLINE_BLAZE_ASH;
                case ICE -> ETERNAL_ANDEAN_ICE;
                case LIGHTNING -> RESONANT_LIGHTNING_ROD;
                case LIFE -> GOLDEN_NETHER_WART;
                case GRAVITY -> CHULLACHAQUI_ROOT;
                case UMBRA -> CORRUPTED_SOUL_DUST;
            };
            list.add(new TransmuteRecipe("ess_t1_" + ek, "Esencia de " + elem.displayName() + " I", RecipeCategory.IMBUING,
                elem.essenceItemId(), 1, 1, 2, 70.0, 6.0, 35.0, List.of(
                    new Ingredient(CHARGED_AMETHYST, 2),
                    new Ingredient(baseReag, 1)
                )));
            list.add(new TransmuteRecipe("ess_t2_" + ek, "Esencia de " + elem.displayName() + " II", RecipeCategory.IMBUING,
                elem.essenceItemId(), 1, 2, 4, 180.0, 12.0, 75.0, List.of(
                    new Ingredient(elem.essenceItemId(), 1, 1),
                    new Ingredient(RECHARGED_DIAMOND, 1),
                    new Ingredient("ctm:cobalt_ingot", 1)
                )));
            list.add(new TransmuteRecipe("ess_t3_" + ek, "Esencia de " + elem.displayName() + " III", RecipeCategory.IMBUING,
                elem.essenceItemId(), 1, 3, 5, 360.0, 20.0, 130.0, List.of(
                    new Ingredient(elem.essenceItemId(), 1, 2),
                    new Ingredient("ctm:titanium_ingot", 1),
                    new Ingredient(elem == SorceryElement.FIRE ? "ctm:sulfur_catalyst" : VOID_SENTINEL_SHARD, 1)
                )));
        }
        list.add(new TransmuteRecipe("seal_mana_t1", "Sello de Maná I", RecipeCategory.IMBUING,
            MANA_SEAL, 1, 1, 2, 75.0, 6.0, 35.0, List.of(
                new Ingredient(BLANK_RUNE_STONE, 1),
                new Ingredient(CHARGED_AMETHYST, 2),
                new Ingredient("minecraft:lapis_lazuli", 4)
            )));
        list.add(new TransmuteRecipe("seal_mana_t2", "Sello de Maná II", RecipeCategory.IMBUING,
            MANA_SEAL, 1, 2, 4, 190.0, 12.0, 75.0, List.of(
                new Ingredient(MANA_SEAL, 1, 1),
                new Ingredient(RECHARGED_DIAMOND, 1),
                new Ingredient("ctm:cobalt_ingot", 1)
            )));
        list.add(new TransmuteRecipe("seal_mana_t3", "Sello de Maná III", RecipeCategory.IMBUING,
            MANA_SEAL, 1, 3, 5, 360.0, 20.0, 130.0, List.of(
                new Ingredient(MANA_SEAL, 1, 2),
                new Ingredient("ctm:titanium_ingot", 2),
                new Ingredient(MEMORY_PRISM, 1)
            )));

        // --- Las 30 Runas T1, T2 y T3 ---
        for (RuneType rt : RuneType.values()) {
            String t1Reagent = t1ReagentFor(rt);
            String rKey = rt.name().toLowerCase(java.util.Locale.ROOT);
            list.add(new TransmuteRecipe(
                "rune_t1_" + rKey,
                "Runa " + rt.displayName() + " I",
                RecipeCategory.RUNES_T1,
                rt.craftEngineId(),
                1,
                1,
                1,
                35.0,
                5.0,
                30.0,
                List.of(
                    new Ingredient(BLANK_RUNE_STONE, 1),
                    new Ingredient(t1Reagent, 1)
                )
            ));

            String t2Core = (rt.category() == RuneType.Category.FLOW || rt.category() == RuneType.Category.MODIFIER)
                ? ARCANE_QUARTZ_CLOCK
                : (rt.category() == RuneType.Category.MEMORY ? MEMORY_PRISM : RECHARGED_DIAMOND);
            list.add(new TransmuteRecipe(
                "rune_t2_" + rKey,
                "Runa " + rt.displayName() + " II",
                RecipeCategory.RUNES_T2,
                rt.craftEngineId(),
                1,
                2,
                3,
                120.0,
                10.0,
                60.0,
                List.of(
                    new Ingredient(rt.craftEngineId(), 1, 1),
                    new Ingredient(t2Core, 1),
                    new Ingredient("ctm:cobalt_ingot", 1)
                )
            ));

            String t3Metal = (rt.category() == RuneType.Category.ACTION || rt.category() == RuneType.Category.WORLD)
                ? "ctm:tungsten_ingot" : "ctm:titanium_ingot";
            String t3Boss = (rt == RuneType.DANO_FUEGO || rt == RuneType.EXPLOSION)
                ? "ctm:sulfur_catalyst"
                : ((rt == RuneType.APOYO || rt == RuneType.BLOQUE_TEMPORAL) ? CHULLACHAQUI_ROOT : VOID_SENTINEL_SHARD);
            list.add(new TransmuteRecipe(
                "rune_t3_" + rKey,
                "Runa " + rt.displayName() + " III",
                RecipeCategory.RUNES_T3,
                rt.craftEngineId(),
                1,
                3,
                5,
                290.0,
                18.0,
                110.0,
                List.of(
                    new Ingredient(rt.craftEngineId(), 1, 2),
                    new Ingredient(t3Metal, 1),
                    new Ingredient(t3Boss, 1)
                )
            ));
        }

        return List.copyOf(list);
    }

    private static String t1ReagentFor(RuneType rt) {
        return switch (rt) {
            case DANO_FUEGO, EXPLOSION -> CRYSTALLINE_BLAZE_ASH;
            case DANO_HIELO, DANO_AGUA -> ETERNAL_ANDEAN_ICE;
            case DANO_RAYO -> RESONANT_LIGHTNING_ROD;
            case DANO_ARCANO, ESTADO -> CORRUPTED_SOUL_DUST;
            case TAJO_ARCANO -> RECHARGED_DIAMOND;
            case APOYO -> GOLDEN_NETHER_WART;
            case GUARDAR_MEM, CARGAR_MEM -> MEMORY_PRISM;
            case REPETIR, ESPERAR -> ARCANE_QUARTZ_CLOCK;
            case SI, SINO, PARA_CADA, AL_IMPACTAR, BUSCAR_ENTIDADES -> ENERGIZED_REDSTONE;
            case TELETRANSPORTAR -> "minecraft:ender_pearl";
            default -> CHARGED_AMETHYST;
        };
    }
}
