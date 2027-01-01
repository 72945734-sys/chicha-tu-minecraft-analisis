package com.elfr8d.chichatuminecraft.enchanting;

import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantMath.ExtractTier;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantMath.PricingConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class ArcaneDisenchantMathTest {

    private static final PricingConfig DEF = PricingConfig.defaults();

    @Test
    void removeCostHandlesNormalCursesAndJobDiscount() {
        // Efficiency V: 250 + 150*5 = 1000
        assertEquals(1000.0, ArcaneDisenchantMath.computeRemoveCost("efficiency", 5, 5, false, 0, 0, DEF));
        // With minecraft: prefix and Sorcerer Lv 10 (-10%) -> 900
        assertEquals(900.0, ArcaneDisenchantMath.computeRemoveCost("minecraft:efficiency", 5, 5, false, 10, 0, DEF));
        // Uses highest of sorcerer/blacksmith, capped at 15%
        assertEquals(850.0, ArcaneDisenchantMath.computeRemoveCost("efficiency", 5, 5, false, 5, 25, DEF));
        // Curse flat fee: 1300 (no discount -> 1300, 10% -> 1170)
        assertEquals(1300.0, ArcaneDisenchantMath.computeRemoveCost("binding_curse", 1, 1, true, 0, 0, DEF));
        assertEquals(1300.0, ArcaneDisenchantMath.computeRemoveCost("vanishing_curse", 1, 1, false, 0, 0, DEF));
        assertEquals(1170.0, ArcaneDisenchantMath.computeRemoveCost("binding_curse", 1, 1, true, 10, 2, DEF));
    }

    @Test
    void extractCostCoversThreeTiersTreasureAndOvercharged() {
        // SACRIFICE is always free regardless of enchant tier or level
        assertEquals(0.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SACRIFICE, "sharpness", 6, 5, false, 0, 0, DEF));
        assertEquals(0.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SACRIFICE, "mending", 1, 1, false, 0, 0, DEF));

        // STANDARD: 600 + 350*lvl
        assertEquals(1300.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.STANDARD, "unbreaking", 2, 3, false, 0, 0, DEF));
        assertEquals(1650.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.STANDARD, "fortune", 3, 3, false, 0, 0, DEF));

        // SURGICAL: 1100 + 600*lvl
        assertEquals(2300.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SURGICAL, "unbreaking", 2, 3, false, 0, 0, DEF));
        assertEquals(4100.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SURGICAL, "efficiency", 5, 5, false, 0, 0, DEF));

        // Treasure x1.25: Mending I -> STANDARD: 950*1.25=1187.5 -> 1188, SURGICAL: 1700*1.25=2125
        assertEquals(1188.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.STANDARD, "mending", 1, 1, false, 0, 0, DEF));
        assertEquals(2125.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SURGICAL, "mending", 1, 1, false, 0, 0, DEF));

        // Overcharged x1.65: Sharpness VI -> STANDARD: 2700*1.65=4455, SURGICAL: 4700*1.65=7755
        assertEquals(4455.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.STANDARD, "sharpness", 6, 5, false, 0, 0, DEF));
        assertEquals(7755.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SURGICAL, "sharpness", 6, 5, false, 0, 0, DEF));

        // Discount applied on overcharged surgical (15% off 7755 = 6591.75 -> 6592)
        assertEquals(6592.0, ArcaneDisenchantMath.computeExtractCost(ExtractTier.SURGICAL, "sharpness", 6, 5, false, 15, 0, DEF));
    }

    @Test
    void extractTierAvailabilityRules() {
        // Gear with 1 enchant: SACRIFICE & STANDARD allowed, SURGICAL requires 2+
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SACRIFICE, false, 1));
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.STANDARD, false, 1));
        assertFalse(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SURGICAL, false, 1));

        // Gear with 3 enchants: all 3 allowed
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SACRIFICE, false, 3));
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.STANDARD, false, 3));
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SURGICAL, false, 3));

        // Book with 1 enchant: only SACRIFICE
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SACRIFICE, true, 1));
        assertFalse(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.STANDARD, true, 1));
        assertFalse(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SURGICAL, true, 1));

        // Book with 2+ enchants: SACRIFICE & SURGICAL, never STANDARD
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SACRIFICE, true, 2));
        assertFalse(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.STANDARD, true, 2));
        assertTrue(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SURGICAL, true, 2));

        // 0 enchants: none allowed
        assertFalse(ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.SACRIFICE, false, 0));
    }

    @Test
    void arcaneAnvilXpStrippingAndFee() {
        assertEquals(0, ArcaneDisenchantMath.computeArcaneAnvilXpCost(0, 15, 7));
        assertEquals(5, ArcaneDisenchantMath.computeArcaneAnvilXpCost(27, 15, 7));
        assertEquals(12, ArcaneDisenchantMath.computeArcaneAnvilXpCost(12, 0, 0));
        // Clamps to minimum 1 level when penalty >= vanilla cost
        assertEquals(1, ArcaneDisenchantMath.computeArcaneAnvilXpCost(10, 15, 3));

        // Default fee is 0 (solo XP)
        assertEquals(0.0, ArcaneDisenchantMath.computeArcaneAnvilFee(0, 0, DEF));
        // Custom positive fee respects job discount
        PricingConfig paid = new PricingConfig(
            250, 150, 1300, 600, 350, 1100, 600, 1.25, 1.65, 0.01, 0.15, 250.0
        );
        assertEquals(225.0, ArcaneDisenchantMath.computeArcaneAnvilFee(10, 0, paid));
    }

    @Test
    void economyConfigLoadsArcaneDisenchantSection(@TempDir Path tmp) throws Exception {
        Path file = tmp.resolve("economy.yml");
        String yaml = """
            arcane_disenchant:
              remove_base_soles: 300.0
              remove_per_level_soles: 200.0
              remove_curse_soles: 1500.0
              extract_standard_base_soles: 700.0
              extract_standard_per_level_soles: 400.0
              extract_surgical_base_soles: 1200.0
              extract_surgical_per_level_soles: 650.0
              treasure_multiplier: 1.30
              overcharged_multiplier: 1.70
              job_discount_per_level: 0.02
              job_discount_max: 0.20
              arcane_anvil_fee_soles: 0.0
            """;
        Files.writeString(file, yaml, StandardCharsets.UTF_8);

        EconomyConfig cfg = new EconomyConfig(file.toFile(), new YamlConfiguration(), Logger.getLogger("test"));
        PricingConfig p = cfg.arcaneDisenchantPricing();

        assertEquals(300.0, p.removeBaseSoles());
        assertEquals(200.0, p.removePerLevelSoles());
        assertEquals(1500.0, p.removeCurseSoles());
        assertEquals(700.0, p.extractStandardBaseSoles());
        assertEquals(400.0, p.extractStandardPerLevelSoles());
        assertEquals(1200.0, p.extractSurgicalBaseSoles());
        assertEquals(650.0, p.extractSurgicalPerLevelSoles());
        assertEquals(1.30, p.treasureMultiplier());
        assertEquals(1.70, p.overchargedMultiplier());
        assertEquals(0.02, p.jobDiscountPerLevel());
        assertEquals(0.20, p.jobDiscountMax());
        assertEquals(0.0, p.arcaneAnvilFeeSoles());
    }

    @Test
    void craftEngineStationAssetsExistAndAreValid() throws Exception {
        Path root = Path.of("..").toAbsolutePath().normalize();
        Path blockCfg = root.resolve("server-local/plugins/CraftEngine/resources/ctm/configuration/blocks/enchanting_stations.yml");
        Path recipeCfg = root.resolve("server-local/plugins/CraftEngine/resources/ctm/configuration/recipes/consumables_and_special.yml");
        Path blockModel = root.resolve("server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/models/block/enchanting/arcane_disenchant_table.json");
        Path itemModel = root.resolve("server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/models/item/enchanting/arcane_disenchant_table.json");
        Path texture = root.resolve("server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/block/enchanting/arcane_disenchant_table.png");

        assertTrue(Files.exists(blockCfg), "Missing enchanting_stations.yml");
        assertTrue(Files.exists(recipeCfg), "Missing consumables_and_special.yml");
        assertTrue(Files.exists(blockModel), "Missing 3D block model JSON");
        assertTrue(Files.exists(itemModel), "Missing item model JSON");
        assertTrue(Files.exists(texture), "Missing block texture atlas PNG");

        String blockYaml = Files.readString(blockCfg, StandardCharsets.UTF_8);
        assertTrue(blockYaml.contains("ctm:arcane_disenchant_table"));
        String recipeYaml = Files.readString(recipeCfg, StandardCharsets.UTF_8);
        assertTrue(recipeYaml.contains("ctm:craft_arcane_disenchant_table"));
        assertTrue(recipeYaml.contains("minecraft:grindstone"));
        assertTrue(recipeYaml.contains("minecraft:anvil"));
        assertTrue(recipeYaml.contains("minecraft:enchanting_table"));

        String modelJson = Files.readString(blockModel, StandardCharsets.UTF_8);
        assertTrue(modelJson.contains("\"elements\""));
        assertTrue(modelJson.contains("\"display\""));
        assertTrue(modelJson.contains("ctm:block/enchanting/arcane_disenchant_table"));
        assertTrue(Files.size(texture) > 200);
    }
}
