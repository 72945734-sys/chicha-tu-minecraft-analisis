package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.BonemealAction;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.BonemealMode;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.CropBlockType;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.HarvestOutcome;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.PlantDecision;
import com.elfr8d.chichatuminecraft.botany.BotanyCropRules.PlantDenyReason;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias 100% puras (sin Bukkit) de reglas de cultivo, propiedad, cupos de Agricultor,
 * duración por etapa, anti-exploits y cosecha de Genética Botánica (Bloque B2).
 */
class BotanyCropRulesTest {

    private static final UUID OWNER_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER_UUID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static BotanyGenome wildT1() {
        return new BotanyGenome(
            Map.of(BotanyEffect.FLOATY, 1),
            Map.of(BotanyEffect.PARANOIA, 1),
            0,
            1,
            BotanyColorPalette.MINT_GREEN,
            null,
            ""
        );
    }

    private static BotanyGenome signedT2Premium() {
        return new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2, BotanyEffect.XP_SURGE, 1),
            Map.of(),
            1,
            2,
            BotanyColorPalette.ELECTRIC_CYAN,
            OWNER_UUID.toString(),
            "CultivadorUno"
        );
    }

    private static BotanyGenome signedT3Relic() {
        return new BotanyGenome(
            Map.of(BotanyEffect.UNTOUCHABLE, 2),
            Map.of(),
            2,
            3,
            BotanyColorPalette.PLATINUM_RGB,
            OWNER_UUID.toString(),
            "CultivadorUno"
        );
    }

    @Test
    void farmerQuotaAllowsWildSeedsFreelyAndEnforces1To10ForSignedSeeds() {
        BotanyGenome wild = wildT1();
        BotanyGenome signed = signedT2Premium();

        // Semilla silvestre: libre incluso sin oficio farmer (nv 0) y con cupo lleno
        PlantDecision wildAtZero = BotanyCropRules.evaluatePlanting(
            true, wild, OWNER_UUID, 0, 10, 0, 1, 10, true, true, true
        );
        assertTrue(wildAtZero.allowed());
        assertFalse(wildAtZero.corrupted());
        assertEquals(CropBlockType.COMMON, wildAtZero.blockType());

        // Semilla firmada: sin oficio farmer (nv 0) -> 0 cupo, rechazada
        PlantDecision signedAtZero = BotanyCropRules.evaluatePlanting(
            true, signed, OWNER_UUID, 0, 0, 0, 1, 10, true, true, true
        );
        assertFalse(signedAtZero.allowed());
        assertEquals(PlantDenyReason.FARMER_REQUIRED, signedAtZero.denyReason());

        // Nv. 1..9: 2 * lvl; Nv. 10: 25
        for (int lvl = 1; lvl <= 10; lvl++) {
            int expected = lvl >= 10 ? 25 : lvl * 2;
            PlantDecision ok = BotanyCropRules.evaluatePlanting(
                true, signed, OWNER_UUID, lvl, expected - 1, 0, 2, 5, 25, true, true, true
            );
            assertTrue(ok.allowed(), "Debe permitir plantar en farmer lvl " + lvl + " con " + (expected - 1) + " activos");
            assertEquals(expected, ok.maxSlots());
            assertEquals(CropBlockType.PREMIUM, ok.blockType());

            PlantDecision full = BotanyCropRules.evaluatePlanting(
                true, signed, OWNER_UUID, lvl, expected, 0, 2, 5, 25, true, true, true
            );
            assertFalse(full.allowed(), "Debe bloquear en farmer lvl " + lvl + " al llegar al cupo " + expected);
            assertEquals(PlantDenyReason.CROP_LIMIT_REACHED, full.denyReason());
        }

        // Nv. 15 sigue topado en 25
        PlantDecision capped = BotanyCropRules.evaluatePlanting(
            true, signed, OWNER_UUID, 15, 25, 0, 2, 5, 25, true, true, true
        );
        assertFalse(capped.allowed());
        assertEquals(PlantDenyReason.CROP_LIMIT_REACHED, capped.denyReason());
    }

    @Test
    void wateringCanRulesAndMetadataHelpersWorkCorrectly() {
        assertEquals(BotanyCropRules.WateringCanResult.NOT_REGISTERED,
            BotanyCropRules.evaluateWateringCan(false, 2, 5, true));
        assertEquals(BotanyCropRules.WateringCanResult.TOO_YOUNG,
            BotanyCropRules.evaluateWateringCan(true, 0, 5, true));
        assertEquals(BotanyCropRules.WateringCanResult.TOO_YOUNG,
            BotanyCropRules.evaluateWateringCan(true, 1, 5, true));
        assertEquals(BotanyCropRules.WateringCanResult.EMPTY_CAN,
            BotanyCropRules.evaluateWateringCan(true, 2, 0, true));
        assertEquals(BotanyCropRules.WateringCanResult.BLOCKED_ABOVE,
            BotanyCropRules.evaluateWateringCan(true, 2, 5, false));
        assertEquals(BotanyCropRules.WateringCanResult.APPLY_MATURE,
            BotanyCropRules.evaluateWateringCan(true, 2, 1, true));
        assertEquals(BotanyCropRules.WateringCanResult.ALREADY_MATURE,
            BotanyCropRules.evaluateWateringCan(true, 3, 5, true));

        assertEquals("empty", BotanyMetadata.wateringCanModelKey(0));
        assertEquals("filled", BotanyMetadata.wateringCanModelKey(5));
        assertTrue(BotanyMetadata.formatWateringCanTitleMm(3, 5).contains("(3/5)"));
        assertTrue(BotanyMetadata.renderWateringCanBar(3, 5).contains("(3/5)"));
    }

    @Test
    void foreignBreederSeedCorruptsOnPlantingAndOnHarvest() {
        BotanyGenome signed = new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2),
            Map.of(BotanyEffect.LEAD_BODY, 1),
            1,
            2,
            BotanyColorPalette.STEEL_BLUE,
            OWNER_UUID.toString(),
            "CultivadorUno"
        );

        // Otro jugador la planta -> permitido pero marcada corrupted = true y visual WITHERED sin positivos
        PlantDecision plantedByOther = BotanyCropRules.evaluatePlanting(
            true, signed, OTHER_UUID, 3, 0, 0, 1, 10, true, true, true
        );
        assertTrue(plantedByOther.allowed());
        assertTrue(plantedByOther.corrupted());
        assertEquals(CropBlockType.WITHERED, plantedByOther.blockType());
        assertTrue(plantedByOther.plantedGenome().positives().isEmpty());
        assertEquals(Map.of(BotanyEffect.LEAD_BODY, 1), plantedByOther.plantedGenome().negatives());
        assertEquals(BotanyColorPalette.WITHERED_RGB, plantedByOther.plantedGenome().tintRgb());

        // Cosecha madura por otro jugador aunque la planta no estuviera corrupta aún -> cogollo Marchito y 0 semillas
        HarvestOutcome stolenMature = BotanyCropRules.evaluateManualHarvest(
            signed, false, BotanyCropRules.MATURE_STAGE, OTHER_UUID, 6, 0.0
        );
        assertTrue(stolenMature.dropBud());
        assertTrue(stolenMature.corruptedOutcome());
        assertTrue(stolenMature.foreignHarvest());
        assertTrue(stolenMature.budGenome().isWithered());
        assertEquals(0, stolenMature.seedCount());
        assertNull(stolenMature.primarySeedGenome());

        // Cosecha madura de planta ya corrupta incluso por el dueño original -> cogollo Marchito y 0 semillas
        HarvestOutcome ownerHarvestsCorrupted = BotanyCropRules.evaluateManualHarvest(
            plantedByOther.plantedGenome(), true, BotanyCropRules.MATURE_STAGE, OWNER_UUID, 6, 0.0
        );
        assertTrue(ownerHarvestsCorrupted.dropBud());
        assertTrue(ownerHarvestsCorrupted.corruptedOutcome());
        assertTrue(ownerHarvestsCorrupted.budGenome().isWithered());
        assertEquals(0, ownerHarvestsCorrupted.seedCount());
    }

    @Test
    void stageDurationDividesGrowthTimeByThreeWithFarmerDiscounts() {
        BotanyGenome t1 = wildT1();
        BotanyGenome t2 = signedT2Premium();
        BotanyGenome t3 = signedT3Relic();

        // T1 (12 min = 720s -> 240s/etapa), sin descuento en Nv.1
        assertEquals(240_000L, BotanyCropRules.computeStageDurationMillis(t1, 1, 12, 25, 45));
        // Nv.2 (-5%): 720s * 0.95 / 3 = 228s
        assertEquals(228_000L, BotanyCropRules.computeStageDurationMillis(t1, 2, 12, 25, 45));
        // Nv.4 (-10%): 720s * 0.90 / 3 = 216s
        assertEquals(216_000L, BotanyCropRules.computeStageDurationMillis(t1, 4, 12, 25, 45));

        // T2 (25 min = 1500s -> 500s/etapa)
        assertEquals(500_000L, BotanyCropRules.computeStageDurationMillis(t2, 1, 12, 25, 45));
        assertEquals(450_000L, BotanyCropRules.computeStageDurationMillis(t2, 4, 12, 25, 45));

        // T3 (45 min = 2700s -> 900s/etapa, Nv.2 -> 855s, Nv.4 -> 810s)
        assertEquals(900_000L, BotanyCropRules.computeStageDurationMillis(t3, 1, 12, 25, 45));
        assertEquals(855_000L, BotanyCropRules.computeStageDurationMillis(t3, 2, 12, 25, 45));
        assertEquals(810_000L, BotanyCropRules.computeStageDurationMillis(t3, 4, 12, 25, 45));
    }

    @Test
    void secondAndThirdSeedDropsScaleWithBase25PercentFortuneAndFarmer5AcrossAllTiers() {
        BotanyGenome t1 = wildT1();
        BotanyGenome t2 = signedT2Premium();
        BotanyGenome t3 = signedT3Relic();

        // Base (sin Fortuna, Farmer Nv.1): 25% de 2.ª semilla
        assertEquals(0.25, BotanyCropRules.computeSecondSeedChance(1, 0, BotanyTier.T1), 1e-6);
        assertEquals(0.25, BotanyCropRules.computeSecondSeedChance(1, 0, BotanyTier.T3), 1e-6);
        assertEquals(0.0, BotanyCropRules.computeThirdSeedChance(0), 1e-6);

        // Con Fortuna III + Farmer Nv.1: 25% + 45% = 70% de 2.ª, 45% de 3.ª
        assertEquals(0.70, BotanyCropRules.computeSecondSeedChance(1, 3, BotanyTier.T2), 1e-6);
        assertEquals(0.45, BotanyCropRules.computeThirdSeedChance(3), 1e-6);

        // Con Farmer Nv.5+ (incluye T3): +5% adicional
        assertEquals(0.30, BotanyCropRules.computeSecondSeedChance(5, 0, BotanyTier.T3), 1e-6);
        assertEquals(0.75, BotanyCropRules.computeSecondSeedChance(5, 3, BotanyTier.T3), 1e-6);

        HarvestOutcome t1Bonus = BotanyCropRules.evaluateManualHarvest(
            t1, false, BotanyCropRules.MATURE_STAGE, OWNER_UUID, 1, 0.24
        );
        assertEquals(2, t1Bonus.seedCount());

        HarvestOutcome t1NoBonus = BotanyCropRules.evaluateManualHarvest(
            t1, false, BotanyCropRules.MATURE_STAGE, OWNER_UUID, 1, 0.26
        );
        assertEquals(1, t1NoBonus.seedCount());

        // Con Fortuna III y ambos rolls dentro de probabilidad -> 3 semillas (tope máximo)
        HarvestOutcome t3Triple = BotanyCropRules.evaluateManualHarvest(
            t3, false, BotanyCropRules.MATURE_STAGE, OWNER_UUID, 5, 3, 0.50, 0.40
        );
        assertTrue(t3Triple.dropBud());
        assertEquals(3, t3Triple.seedCount());
        assertEquals(t3, t3Triple.primarySeedGenome());
        assertEquals(t3, t3Triple.bonusSeedGenome());

        // T3 con Farmer Nv.5 y roll < 0.30 -> sí da 2.ª semilla
        HarvestOutcome t3Farmer5 = BotanyCropRules.evaluateManualHarvest(
            t3, false, BotanyCropRules.MATURE_STAGE, OWNER_UUID, 5, 0.29
        );
        assertEquals(2, t3Farmer5.seedCount());

        // Sin Fortuna nunca da 3.ª semilla aunque roll3 = 0.0
        HarvestOutcome noFortuneMax2 = BotanyCropRules.evaluateManualHarvest(
            t2, false, BotanyCropRules.MATURE_STAGE, OWNER_UUID, 5, 0, 0.01, 0.0
        );
        assertEquals(2, noFortuneMax2.seedCount());
    }

    @Test
    void amethystBonemealAdvancesOnlyUpToStageTwo() {
        assertEquals(BotanyCropRules.AmethystBonemealResult.NOT_REGISTERED, BotanyCropRules.evaluateAmethystBonemeal(false, 0));
        assertEquals(BotanyCropRules.AmethystBonemealResult.APPLY_ADVANCE, BotanyCropRules.evaluateAmethystBonemeal(true, 0));
        assertEquals(BotanyCropRules.AmethystBonemealResult.APPLY_ADVANCE, BotanyCropRules.evaluateAmethystBonemeal(true, 1));
        assertEquals(BotanyCropRules.AmethystBonemealResult.STAGE_LIMIT_REACHED, BotanyCropRules.evaluateAmethystBonemeal(true, 2));
        assertEquals(BotanyCropRules.AmethystBonemealResult.ALREADY_MATURE, BotanyCropRules.evaluateAmethystBonemeal(true, 3));
    }

    @Test
    void immatureMatureAndDestructiveBreakOutcomesAreConsistent() {
        BotanyGenome t2 = signedT2Premium();

        // Inmadura legítima (stage 1): 0 cogollos, 1 semilla original
        HarvestOutcome immatureLegit = BotanyCropRules.evaluateManualHarvest(
            t2, false, 1, OWNER_UUID, 5, 0.0
        );
        assertFalse(immatureLegit.dropBud());
        assertNull(immatureLegit.budGenome());
        assertEquals(1, immatureLegit.seedCount());
        assertEquals(t2, immatureLegit.primarySeedGenome());
        assertFalse(immatureLegit.corruptedOutcome());

        // Inmadura ajena o corrupta: 0 cogollos, 1 semilla Marchita
        HarvestOutcome immatureForeign = BotanyCropRules.evaluateManualHarvest(
            t2, false, 2, OTHER_UUID, 5, 0.0
        );
        assertFalse(immatureForeign.dropBud());
        assertEquals(1, immatureForeign.seedCount());
        assertTrue(immatureForeign.primarySeedGenome().isWithered());
        assertTrue(immatureForeign.corruptedOutcome());

        // Rotura destructiva (agua, pistón, caída de soporte, explosión): 0 cogollos, 1 semilla Marchita
        HarvestOutcome destructive = BotanyCropRules.evaluateDestructiveBreak(t2);
        assertFalse(destructive.dropBud());
        assertNull(destructive.budGenome());
        assertEquals(1, destructive.seedCount());
        assertTrue(destructive.primarySeedGenome().isWithered());
        assertEquals(BotanyColorPalette.WITHERED_RGB, destructive.primarySeedGenome().tintRgb());
        assertTrue(destructive.corruptedOutcome());
    }

    @Test
    void soilValidationBonemealModesTraderRollAndEconomyConfig(@TempDir Path tmp) throws Exception {
        assertTrue(BotanyCropRules.isValidSoilName("FARMLAND"));
        assertTrue(BotanyCropRules.isValidSoilName("DIRT"));
        assertTrue(BotanyCropRules.isValidSoilName("GRASS_BLOCK"));
        assertTrue(BotanyCropRules.isValidSoilName("PODZOL"));
        assertTrue(BotanyCropRules.isValidSoilName("MOSS_BLOCK"));
        assertFalse(BotanyCropRules.isValidSoilName("STONE"));
        assertFalse(BotanyCropRules.isValidSoilName("SAND"));

        assertEquals(BonemealAction.ALLOW, BotanyCropRules.evaluateBonemeal(BonemealMode.BLOCK, false, false));
        assertEquals(BonemealAction.CANCEL_ONLY, BotanyCropRules.evaluateBonemeal(BonemealMode.BLOCK, true, false));
        assertEquals(BonemealAction.CORRUPT_TO_WITHERED, BotanyCropRules.evaluateBonemeal(BonemealMode.CORRUPT, true, false));
        assertEquals(BonemealAction.CANCEL_ONLY, BotanyCropRules.evaluateBonemeal(BonemealMode.CORRUPT, true, true));

        Random rng = new Random(123L);
        for (int i = 0; i < 100; i++) {
            int emeralds = BotanyCropRules.rollTraderEmeraldCost(12, 16, rng);
            assertTrue(emeralds >= 12 && emeralds <= 16);
            int offers = BotanyCropRules.rollTraderOfferCount(1, 3, rng);
            assertTrue(offers >= 1 && offers <= 3);
        }

        Path sourceYml = Path.of("src/main/resources/economy.yml");
        File copied = tmp.resolve("economy.yml").toFile();
        Files.copy(sourceYml, copied.toPath());
        EconomyConfig eco = new EconomyConfig(copied, null, Logger.getLogger("test"));
        assertEquals(12, eco.botanyTraderEmeraldMin());
        assertEquals(16, eco.botanyTraderEmeraldMax());
        assertEquals(1, eco.botanyTraderMinOffers());
        assertEquals(3, eco.botanyTraderMaxOffers());
        assertEquals("BLOCK", eco.botanyBonemealMode());
    }
}
