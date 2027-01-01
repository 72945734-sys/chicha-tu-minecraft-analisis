package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Block 5B:
 * - Rarity -> Effect Tier mapping (COMUN=0..UNICO=3) & stable PDC keys
 * - ForgeEffect filtering & deterministic selection per ForgeCategory
 * - Full enchantment preservation including Block 4B overcharged (+1) levels
 * - Reforge cost/XP calculations, catalyst overlap merging, and eligibility guards
 * - Dynamic title formatting (incl. UNICO golden title) & idempotent lore replacement
 */
class ForgeStationBlock5BTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @Test
    void rarityMapsToExactEffectTiersAndStablePdcKeys() {
        assertEquals(0, ForgeMetadata.effectTierForRarity(ForgeRarity.COMUN));
        assertEquals(1, ForgeMetadata.effectTierForRarity(ForgeRarity.RARO));
        assertEquals(2, ForgeMetadata.effectTierForRarity(ForgeRarity.EPICO));
        assertEquals(3, ForgeMetadata.effectTierForRarity(ForgeRarity.UNICO));
        assertEquals(0, ForgeMetadata.effectTierForRarity(null));

        assertEquals("ctm:forge_rarity", ForgeMetadata.KEY_FORGE_RARITY.asString());
        assertEquals("ctm:forge_effect", ForgeMetadata.KEY_FORGE_EFFECT.asString());
        assertEquals("ctm:forge_effect_tier", ForgeMetadata.KEY_FORGE_EFFECT_TIER.asString());
        assertEquals("ctm:forge_base_name", ForgeMetadata.KEY_FORGE_BASE_NAME.asString());

        assertEquals(Optional.of(ForgeRarity.UNICO), ForgeMetadata.parseRarity("unico"));
        assertEquals(Optional.of(ForgeRarity.EPICO), ForgeMetadata.parseRarity("EPICO"));
        assertEquals(Optional.empty(), ForgeMetadata.parseRarity("unknown"));
    }

    @Test
    void forgeEffectsAreFilteredStrictlyByCategoryAndRespectComunNoEffect() {
        List<ForgeEffect> weapons = ForgeEffect.forCategory(ForgeCategory.WEAPON);
        List<ForgeEffect> armors = ForgeEffect.forCategory(ForgeCategory.ARMOR);
        List<ForgeEffect> tools = ForgeEffect.forCategory(ForgeCategory.TOOL);

        assertEquals(Set.of(
            ForgeEffect.SANGUINARIO,
            ForgeEffect.VERDUGO,
            ForgeEffect.MATAGIGANTES,
            ForgeEffect.FILO_CRITICO,
            ForgeEffect.PULSO_ARCANO,
            ForgeEffect.INQUEBRANTABLE
        ), Set.copyOf(weapons));

        assertEquals(Set.of(
            ForgeEffect.ALIENTO_ANDINO,
            ForgeEffect.BALUARTE,
            ForgeEffect.ESPINAS_APU,
            ForgeEffect.PASO_LIGERO,
            ForgeEffect.VIGOR
        ), Set.copyOf(armors));

        assertEquals(Set.of(
            ForgeEffect.VETA_FERTIL,
            ForgeEffect.TEMPLADO,
            ForgeEffect.IMPULSO
        ), Set.copyOf(tools));

        for (ForgeEffect e : weapons) {
            assertTrue(e.isCompatibleWith(ForgeCategory.WEAPON));
            assertFalse(e.isCompatibleWith(ForgeCategory.ARMOR));
            assertFalse(e.isCompatibleWith(ForgeCategory.TOOL));
        }

        // COMUN must NEVER roll a special effect
        for (ForgeCategory cat : ForgeCategory.values()) {
            assertTrue(ForgeEffect.rollForCategoryAndRarity(cat, ForgeRarity.COMUN, 0.5).isEmpty());
        }

        // RARO / EPICO / UNICO always roll a category-matching effect across [0.0, 1.0)
        for (ForgeCategory cat : ForgeCategory.values()) {
            for (ForgeRarity rarity : List.of(ForgeRarity.RARO, ForgeRarity.EPICO, ForgeRarity.UNICO)) {
                for (double roll : new double[]{0.0, 0.17, 0.49, 0.83, 0.99999}) {
                    Optional<ForgeEffect> rolled = ForgeEffect.rollForCategoryAndRarity(cat, rarity, roll);
                    assertTrue(rolled.isPresent());
                    assertEquals(cat, rolled.get().category());
                }
            }
        }

        assertEquals(Optional.of(ForgeEffect.MATAGIGANTES), ForgeEffect.fromKey("matagigantes"));
        assertEquals(Optional.of(ForgeEffect.ALIENTO_ANDINO), ForgeEffect.fromKey("ALIENTO_ANDINO"));
        assertEquals(Optional.empty(), ForgeEffect.fromKey(""));
    }

    @Test
    void enchantmentPreservationKeepsVanillaAndOverchargedPlusOneLevelsIntact() {
        Map<String, Integer> source = new LinkedHashMap<>();
        source.put("minecraft:sharpness", 6);     // Overcharged +1 (vanilla max 5)
        source.put("minecraft:unbreaking", 4);    // Overcharged +1 (vanilla max 3)
        source.put("minecraft:looting", 4);       // Overcharged +1 (vanilla max 3)
        source.put("minecraft:mending", 1);       // Vanilla
        source.put("minecraft:fire_aspect", 2);   // Vanilla

        Map<String, Integer> preserved = ForgeService.preserveAllEnchantments(source);
        assertEquals(5, preserved.size());
        assertEquals(6, preserved.get("minecraft:sharpness"));
        assertEquals(4, preserved.get("minecraft:unbreaking"));
        assertEquals(4, preserved.get("minecraft:looting"));
        assertEquals(1, preserved.get("minecraft:mending"));
        assertEquals(2, preserved.get("minecraft:fire_aspect"));

        // Armor & tool overcharged examples
        Map<String, Integer> toolSource = Map.of(
            "minecraft:efficiency", 6,
            "minecraft:fortune", 4,
            "minecraft:unbreaking", 4
        );
        Map<String, Integer> toolPreserved = ForgeService.preserveAllEnchantments(toolSource);
        assertEquals(toolSource, toolPreserved);
    }

    @Test
    void reforgeCostXpAndCatalystOverlapCalculationsAreAccurate() {
        ForgeRecipe chest = ForgeRecipeCatalog.findById("forge_iridium_chestplate").orElseThrow();
        // Base cost 7,000 S/ -> 40% = 2,800 S/; Base XP 220 -> 40% = 88.0 XP
        assertEquals(2800.0, ForgeService.computeReforgeCost(chest), 1e-6);
        assertEquals(88.0, ForgeService.computeReforgeBaseXp(chest), 1e-6);

        // Catalyst overlap merge safety check (pure synthetic fixture)
        ForgeRecipe overlappingFixture = new ForgeRecipe(
            "fixture_overlap",
            "Fixture",
            "ctm:iridium_chestplate",
            ForgeTier.LATE,
            ForgeCategory.ARMOR,
            "Test",
            "NETHERITE_CHESTPLATE",
            Map.of("ctm:amaru_scale", 1),
            1000.0,
            1,
            "ctm:amaru_scale",
            0.10,
            50.0
        );
        Map<String, Integer> noCat = ForgeService.totalRequiredIngredients(overlappingFixture, false);
        Map<String, Integer> withCat = ForgeService.totalRequiredIngredients(overlappingFixture, true);
        assertEquals(1, noCat.get("ctm:amaru_scale"));
        assertEquals(2, withCat.get("ctm:amaru_scale"));

        // Catalog invariant: NO recipe overlaps its optional catalyst with a mandatory base ingredient,
        // and every progression armor recipe succeeds with 0 catalyst in inventory when useCatalyst=false.
        for (ForgeRecipe recipe : ForgeRecipeCatalog.allRecipes()) {
            if (recipe.hasCatalyst()) {
                assertFalse(recipe.ingredients().containsKey(recipe.catalystId()),
                    "Optional catalyst must not collide with base ingredients for " + recipe.id());
            }
            if (recipe.category() == ForgeCategory.ARMOR && !recipe.isStyleConversion()) {
                assertTrue(
                    ForgeService.validateForgeEligibility(
                        recipe.minBlacksmithLevel(), recipe, true, recipe.ingredients(), false, recipe.costSoles()
                    ).isEmpty(),
                    "Armor recipe must be forgeable WITHOUT optional catalyst: " + recipe.id()
                );
            }
        }

        // Every catalog recipe produces positive reduced reforge cost and XP strictly below its progression basis
        for (ForgeRecipe recipe : ForgeRecipeCatalog.allRecipes()) {
            ForgeRecipe basis = ForgeService.resolveReforgeBasis(recipe);
            double rCost = ForgeService.computeReforgeCost(recipe);
            double rXp = ForgeService.computeReforgeBaseXp(recipe);
            assertTrue(rCost >= ForgeService.MIN_REFORGE_COST && rCost < basis.costSoles(),
                "Reforge cost out of range for " + recipe.id());
            assertTrue(rXp >= ForgeService.MIN_REFORGE_BASE_XP && rXp < basis.forgeXpReward(),
                "Reforge XP out of range for " + recipe.id());
        }

        // Eligibility validation checks
        ForgeRecipe earlySword = ForgeRecipeCatalog.findById("forge_titanium_scythe").orElseThrow();
        assertTrue(ForgeService.validateForgeEligibility(0, earlySword, true, earlySword.ingredients(), false, 5000.0).isPresent());
        assertTrue(ForgeService.validateForgeEligibility(1, earlySword, true, earlySword.ingredients(), false, 5000.0).isPresent());
        assertTrue(ForgeService.validateForgeEligibility(2, earlySword, false, earlySword.ingredients(), false, 5000.0).isPresent());
        assertTrue(ForgeService.validateForgeEligibility(2, earlySword, true, Map.of("ctm:titanium_ingot", 3), false, 5000.0).isPresent());
        assertTrue(ForgeService.validateForgeEligibility(2, earlySword, true, earlySword.ingredients(), false, 500.0).isPresent());
        assertTrue(ForgeService.validateForgeEligibility(2, earlySword, true, earlySword.ingredients(), false, 1100.0).isEmpty());

        assertTrue(ForgeService.validateReforgeEligibility(0, earlySword, false, 0, 5000.0).isPresent());
        assertTrue(ForgeService.validateReforgeEligibility(2, earlySword, true, 0, 5000.0).isPresent());
        assertTrue(ForgeService.validateReforgeEligibility(2, earlySword, false, 0, 100.0).isPresent());
        assertTrue(ForgeService.validateReforgeEligibility(2, earlySword, true, 1, 500.0).isEmpty());

        // Anvil interaction detection
        assertTrue(ForgeGuiManager.isAnvilMaterialName("ANVIL"));
        assertTrue(ForgeGuiManager.isAnvilMaterialName("CHIPPED_ANVIL"));
        assertTrue(ForgeGuiManager.isAnvilMaterialName("DAMAGED_ANVIL"));
        assertFalse(ForgeGuiManager.isAnvilMaterialName("CRAFTING_TABLE"));
    }

    @Test
    void dynamicTitleAndIdempotentLoreReplacementDoNotDuplicateAcrossReforges() {
        // Dynamic title formatting
        assertEquals("Espada de Osmio",
            ForgeMetadata.formatDynamicTitlePlain("Espada de Osmio", ForgeRarity.COMUN, ForgeEffect.MATAGIGANTES));
        assertEquals("Espada de Osmio [Matagigantes]",
            ForgeMetadata.formatDynamicTitlePlain("Espada de Osmio", ForgeRarity.RARO, ForgeEffect.MATAGIGANTES));
        assertEquals("Espada de Osmio [Verdugo]",
            ForgeMetadata.formatDynamicTitlePlain("Espada de Osmio [Matagigantes]", ForgeRarity.EPICO, ForgeEffect.VERDUGO));

        String unicoMm = ForgeMetadata.formatDynamicTitleMm("Espada de Osmio", ForgeRarity.UNICO, ForgeEffect.MATAGIGANTES);
        assertTrue(unicoMm.contains("<#FACC15><bold>"), "UNICO must render with golden bold title");
        assertTrue(unicoMm.contains("Espada de Osmio [Matagigantes]"));

        // String-list idempotent lore replacement across multiple reforges
        List<String> baseLore = List.of(
            "<!i><#FACC15>Late · Reliquia Iridio/Platino",
            "<!i><#94A3B8>Pasiva: 30% descarga solar"
        );

        List<String> afterFirstForge = ForgeMetadata.replaceForgeLoreLines(baseLore, ForgeRarity.RARO, ForgeEffect.MATAGIGANTES);
        assertEquals(baseLore.size() + 5, afterFirstForge.size());
        assertTrue(afterFirstForge.stream().anyMatch(l -> l.contains("Matagigantes I")));

        // Reforge to UNICO + VERDUGO -> must replace the forge block cleanly, keeping baseLore intact
        List<String> afterReforgeUnico = ForgeMetadata.replaceForgeLoreLines(afterFirstForge, ForgeRarity.UNICO, ForgeEffect.VERDUGO);
        assertEquals(baseLore.size() + 5, afterReforgeUnico.size());
        assertEquals(baseLore.get(0), afterReforgeUnico.get(0));
        assertEquals(baseLore.get(1), afterReforgeUnico.get(1));
        assertTrue(afterReforgeUnico.stream().noneMatch(l -> l.contains("Matagigantes")));
        assertTrue(afterReforgeUnico.stream().anyMatch(l -> l.contains("Verdugo III")));
        assertEquals(1, afterReforgeUnico.stream().filter(l -> l.contains("Forja RPG")).count());

        // Reforge to COMUN -> clean 4-line block, no previous effect left behind
        List<String> afterReforgeComun = ForgeMetadata.replaceForgeLoreLines(afterReforgeUnico, ForgeRarity.COMUN, ForgeEffect.VERDUGO);
        assertEquals(baseLore.size() + 4, afterReforgeComun.size());
        assertTrue(afterReforgeComun.stream().noneMatch(l -> l.contains("Verdugo")));
        assertTrue(afterReforgeComun.stream().anyMatch(l -> l.contains("Stats base limpios")));

        // Adventure Component lore replacement idempotency check
        List<Component> compBase = baseLore.stream().map(TextUtil::mm).toList();
        List<Component> compPass1 = ForgeMetadata.replaceForgeLoreComponents(compBase, ForgeRarity.EPICO, ForgeEffect.FILO_CRITICO);
        List<Component> compPass2 = ForgeMetadata.replaceForgeLoreComponents(compPass1, ForgeRarity.UNICO, ForgeEffect.SANGUINARIO);
        assertEquals(compBase.size() + 5, compPass2.size());
        List<String> plainPass2 = compPass2.stream().map(PLAIN::serialize).toList();
        assertEquals(1, plainPass2.stream().filter(s -> s.contains("Forja RPG")).count());
        assertTrue(plainPass2.stream().noneMatch(s -> s.contains("Filo Crítico")));
        assertTrue(plainPass2.stream().anyMatch(s -> s.contains("Sanguinario III")));
    }
}
