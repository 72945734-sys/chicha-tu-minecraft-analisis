package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.botany.BotanyService.CrossPlan;
import com.elfr8d.chichatuminecraft.botany.BotanyService.LabDenyReason;
import com.elfr8d.chichatuminecraft.botany.BotanyService.SurgeryPlan;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BotanyLabFlowTest {

    @Test
    void farmerAccessAndSeedOwnershipRulesAreEnforced() {
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();

        assertFalse(BotanyService.hasLabAccess(0, 1));
        assertTrue(BotanyService.hasLabAccess(1, 1));
        assertFalse(BotanyService.hasLabAccess(1, 2));

        BotanyGenome wild = new BotanyGenome(
            Map.of(BotanyEffect.FISHER_LUCK, 1),
            Map.of(BotanyEffect.CLASSIC_MUNCHIES, 1),
            0, 1, BotanyColorPalette.MINT_GREEN, null, ""
        );
        BotanyGenome signed = wild.withBreeder(owner, "Elfr8d");

        assertTrue(BotanyService.isOwnedByOrWild(wild, owner));
        assertTrue(BotanyService.isOwnedByOrWild(wild, stranger));
        assertTrue(BotanyService.isOwnedByOrWild(signed, owner));
        assertFalse(BotanyService.isOwnedByOrWild(signed, stranger));

        // Bloqueo por farmer == 0
        SurgeryPlan noFarmer = BotanyService.evaluateSurgeryPlan(
            true, 0, 1, wild, owner, BotanyCatalyst.Surgery.DIAMOND, 1, 3, 150.0, 5000.0
        );
        assertFalse(noFarmer.valid());
        assertEquals(LabDenyReason.FARMER_LEVEL_TOO_LOW, noFarmer.denyReason());

        // Bloqueo por semilla ajena
        SurgeryPlan foreignSeed = BotanyService.evaluateSurgeryPlan(
            true, 2, 1, signed, stranger, BotanyCatalyst.Surgery.DIAMOND, 1, 3, 150.0, 5000.0
        );
        assertFalse(foreignSeed.valid());
        assertEquals(LabDenyReason.FOREIGN_SEED, foreignSeed.denyReason());

        CrossPlan foreignCross = BotanyService.evaluateCrossPlan(
            true, 2, 1, wild, signed, stranger, BotanyCatalyst.Cross.NONE, 0, 200.0, 0.05, 5000.0
        );
        assertFalse(foreignCross.valid());
        assertEquals(LabDenyReason.FOREIGN_SEED, foreignCross.denyReason());
    }

    @Test
    void surgeryMaxEditsAndCatalystResolutionWorkStrictly() {
        UUID owner = UUID.randomUUID();
        BotanyGenome maxed = new BotanyGenome(
            Map.of(BotanyEffect.HOT_HANDS, 2),
            Map.of(BotanyEffect.PARANOIA, 1),
            3, 2, BotanyColorPalette.STEEL_BLUE, owner.toString(), "Cultivador"
        );

        SurgeryPlan maxPlan = BotanyService.evaluateSurgeryPlan(
            true, 3, 1, maxed, owner, BotanyCatalyst.Surgery.IRIDIUM, 1, 3, 2500.0, 10000.0
        );
        assertFalse(maxPlan.valid());
        assertEquals(LabDenyReason.MAX_EDITS_REACHED, maxPlan.denyReason());

        // Catalizadores vanilla + ctm:*
        assertEquals(BotanyCatalyst.Surgery.DIAMOND,
            BotanyService.resolveSurgeryCatalyst(null, "DIAMOND").orElseThrow());
        assertEquals(BotanyCatalyst.Surgery.NETHERITE,
            BotanyService.resolveSurgeryCatalyst(null, "NETHERITE_INGOT").orElseThrow());
        assertEquals(BotanyCatalyst.Surgery.COBALT_TITANIUM,
            BotanyService.resolveSurgeryCatalyst("ctm:cobalt_ingot", "PAPER").orElseThrow());
        assertEquals(BotanyCatalyst.Surgery.COBALT_TITANIUM,
            BotanyService.resolveSurgeryCatalyst("ctm:titanium_ingot", "PAPER").orElseThrow());
        assertEquals(BotanyCatalyst.Surgery.TUNGSTEN_OSMIUM,
            BotanyService.resolveSurgeryCatalyst("ctm:tungsten_ingot", "PAPER").orElseThrow());
        assertEquals(BotanyCatalyst.Surgery.TUNGSTEN_OSMIUM,
            BotanyService.resolveSurgeryCatalyst("ctm:osmium_ingot", "PAPER").orElseThrow());
        assertEquals(BotanyCatalyst.Surgery.IRIDIUM,
            BotanyService.resolveSurgeryCatalyst("ctm:iridium_ingot", "PAPER").orElseThrow());

        // Un ítem custom con material DIAMOND NO puede hacerse pasar por diamante vanilla
        assertTrue(BotanyService.resolveSurgeryCatalyst("ctm:fake_gem", "DIAMOND").isEmpty());

        assertEquals(BotanyCatalyst.Cross.DIAMOND,
            BotanyService.resolveCrossCatalyst(null, "DIAMOND").orElseThrow());
        assertEquals(BotanyCatalyst.Cross.OSMIUM,
            BotanyService.resolveCrossCatalyst("ctm:osmium_ingot", "PAPER").orElseThrow());
        assertTrue(BotanyService.resolveCrossCatalyst("ctm:tungsten_ingot", "PAPER").isEmpty());
    }

    @Test
    void farmerDiscountAndProbabilityPreviewsSumTo100Percent() throws Exception {
        UUID owner = UUID.randomUUID();
        BotanyGenome seedA = new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2),
            Map.of(BotanyEffect.LEAD_BODY, 1),
            1, 1, BotanyColorPalette.MINT_GREEN, owner.toString(), "Cultivador"
        );
        BotanyGenome seedB = new BotanyGenome(
            Map.of(BotanyEffect.XP_SURGE, 1),
            Map.of(BotanyEffect.PARANOIA, 2),
            0, 2, BotanyColorPalette.PEACH, null, ""
        );

        // Nv.2 sin descuento -> 1000 S/; Nv.3 -5% -> 950 S/
        SurgeryPlan lv2Plan = BotanyService.evaluateSurgeryPlan(
            true, 2, 1, seedA, owner, BotanyCatalyst.Surgery.TUNGSTEN_OSMIUM, 1, 3, 1000.0, 960.0
        );
        assertFalse(lv2Plan.valid());
        assertEquals(LabDenyReason.INSUFFICIENT_SOLES, lv2Plan.denyReason());
        assertEquals(1000.0, lv2Plan.finalCostSoles(), 1e-6);

        SurgeryPlan lv3Plan = BotanyService.evaluateSurgeryPlan(
            true, 3, 1, seedA, owner, BotanyCatalyst.Surgery.TUNGSTEN_OSMIUM, 1, 3, 1000.0, 960.0
        );
        assertTrue(lv3Plan.valid());
        assertEquals(950.0, lv3Plan.finalCostSoles(), 1e-6);
        assertTrue(lv3Plan.previewLines().stream().anyMatch(l -> l.contains("950 S/")));

        CrossPlan crossDiamondMissingAmt = BotanyService.evaluateCrossPlan(
            true, 3, 1, seedA, seedB, owner, BotanyCatalyst.Cross.DIAMOND, 1, 300.0, 0.05, 5000.0
        );
        assertFalse(crossDiamondMissingAmt.valid());
        assertEquals(LabDenyReason.INSUFFICIENT_CATALYST_AMOUNT, crossDiamondMissingAmt.denyReason());

        CrossPlan crossDiamondOk = BotanyService.evaluateCrossPlan(
            true, 3, 1, seedA, seedB, owner, BotanyCatalyst.Cross.DIAMOND, 2, 300.0, 0.05, 5000.0
        );
        assertTrue(crossDiamondOk.valid());
        assertEquals(285.0, crossDiamondOk.finalCostSoles(), 1e-6);
        assertTrue(crossDiamondOk.previewLines().stream().anyMatch(l -> l.contains("Gen 3")));

        // Todas las distribuciones suman 100%
        for (BotanyCatalyst.Surgery cat : BotanyCatalyst.Surgery.values()) {
            double total = cat.negativeChance() + cat.positiveChance() + cat.specialChance();
            assertEquals(1.0, total, 1e-6, "Surgery probabilities must sum 100% for " + cat);
        }
        for (BotanyCatalyst.Cross cat : BotanyCatalyst.Cross.values()) {
            double total = cat.pureChance() + cat.hybridChance() + cat.dominantChance() + cat.cursedChance();
            assertEquals(1.0, total, 1e-6, "Cross probabilities must sum 100% for " + cat);
        }

        // Validar min_level_for_lab desde economy.yml real
        Path sourceYml = Path.of("src/main/resources/economy.yml");
        assertTrue(Files.exists(sourceYml));
        File tmpEco = Files.createTempFile("ctm-eco-b4", ".yml").toFile();
        tmpEco.deleteOnExit();
        Files.write(tmpEco.toPath(), Files.readAllBytes(sourceYml));
        EconomyConfig eco = new EconomyConfig(tmpEco, null, Logger.getLogger("test"));
        assertEquals(1, eco.botanyMinLevelForLab());

        // Permitir plan de cirugía para cepa Solo-Bajón (0 pos, >= 1 neg)
        BotanyGenome crashOnly = new BotanyGenome(
            Map.of(),
            Map.of(BotanyEffect.FAST_POISON, 1),
            0, 1, BotanyColorPalette.WITHERED_RGB, owner.toString(), "Cultivador"
        );
        SurgeryPlan crashOnlyPlan = BotanyService.evaluateSurgeryPlan(
            true, 2, 1, crashOnly, owner, BotanyCatalyst.Surgery.COBALT_TITANIUM, 1, 3, 300.0, 1000.0
        );
        assertTrue(crashOnlyPlan.valid());
        assertTrue(crashOnlyPlan.previewLines().stream().anyMatch(l -> l.contains("Solo Bajón")));
    }
}
