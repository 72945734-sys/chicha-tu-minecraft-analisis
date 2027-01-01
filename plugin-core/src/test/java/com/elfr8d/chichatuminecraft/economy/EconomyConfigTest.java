package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class EconomyConfigTest {

    @Test
    void loadsDefaultsWhenFileMissingAndParsesRealEconomyYaml(@TempDir Path tmp) throws Exception {
        File missing = tmp.resolve("missing.yml").toFile();
        EconomyConfig defCfg = new EconomyConfig(missing, new YamlConfiguration(), Logger.getLogger("test"));

        assertEquals(15000.0, defCfg.confirmThreshold(), 0.001);
        assertEquals(5000.0, defCfg.sellDailyCap(), 0.001);
        assertEquals(640, defCfg.dynamicStepItems());
        assertEquals(27, defCfg.decoratives().size());
        assertEquals(ShopManager.DECORATIVES.size(), defCfg.decoratives().size());
        assertTrue(defCfg.decoratives().stream().anyMatch(
            e -> ItemUtil.ANTI_BOSS_AMULET_ID.equals(e.itemId()) && Math.abs(e.priceSoles() - 3500.0) < 0.001));
        assertTrue(defCfg.decoratives().stream().anyMatch(
            e -> ItemUtil.CHORO_LOCKPICK_ID.equals(e.itemId()) && Math.abs(e.priceSoles() - 1500.0) < 0.001));
        assertEquals(0.50, defCfg.choroAlertBaseChance(), 0.0001);
        assertEquals(0.20, defCfg.choroAlertMinChance(), 0.0001);
        assertEquals(1200L, defCfg.asesinoVulnerabilitySeconds());
        assertEquals(ShopManager.CONSTRUCTION.size(), defCfg.construction().size());
        assertEquals(1.0, defCfg.dynamicCeiling(), 0.001);
        assertEquals(0.25, defCfg.dynamicRecoveryRate(), 0.001);
        assertEquals(24, defCfg.dynamicRecoveryHours());
        assertEquals(30, defCfg.dynamicRecoveryMaxCatchupCycles());
        assertEquals(20, defCfg.sellables().size());
        assertEquals(6000.0, defCfg.jobsBaseDailyCap(), 0.001);
        assertEquals(200.0, defCfg.jobsCapPerLevel(), 0.001);
        assertEquals(8000.0, defCfg.jobsMaxDailyCap(), 0.001);
        assertEquals(0.10, defCfg.jobsMoneyPctPerLevel(), 0.0001);
        assertEquals(5000.0, defCfg.rankCost(1), 0.001);
        assertEquals(250000.0, defCfg.rankCost(5), 0.001);
        assertEquals(3500.0, defCfg.claim10Price(), 0.001);
        assertEquals(25000.0, defCfg.mountPrice("llama", 0.0), 0.001);
        assertEquals(500.0, defCfg.enderDriveCucardasFirstVisit(), 0.001);
        assertEquals(1500.0, defCfg.rinconadaMiningPass(), 0.001);
        assertTrue(defCfg.jobsBlockSilkTouchOres());
        assertTrue(defCfg.jobsBlockBonemealedCrops());
        assertEquals(0.0, defCfg.minerStoneCommonPay(), 0.001);
        assertEquals(28.0, defCfg.minerDiamondEmeraldPay(), 0.001);
        assertEquals(6.5, defCfg.woodcutterLogPay(), 0.001);
        assertEquals(5.5, defCfg.farmerCropPay(), 0.001);
        assertEquals(11.0, defCfg.hunterCommonMobPay(), 0.001);
        assertEquals(160.0, defCfg.hunterMajorBossPay(), 0.001);
        assertEquals(35.0, defCfg.fisherCatchPay(), 0.001);
        assertEquals(10.0, defCfg.blacksmithVanillaCraftPay(), 0.001);
        assertEquals(10.0, defCfg.blacksmithVanillaCraftXp(), 0.001);
        assertTrue(defCfg.blacksmithCommissionsEnabled());
        assertEquals(5, defCfg.blacksmithCommissionsDailyCount());
        assertEquals(30000.0, defCfg.blacksmithCommissionsMaxReward(), 0.001);
        assertEquals(3, defCfg.botanyJointMaxPuffs());
        assertTrue(defCfg.botanyJointPassiveSmokeEnabled());
        assertEquals(1, defCfg.botanyTraderMinOffers());
        assertEquals(3, defCfg.botanyTraderMaxOffers());
        assertEquals(20, defCfg.botanyGrowthMinutesTier1());
        assertEquals(20, defCfg.botanyGrowthMinutesTier2());
        assertEquals(20, defCfg.botanyGrowthMinutesTier3());
        assertEquals(15, defCfg.botanyDryingSeconds());
        assertEquals(5, defCfg.botanyWateringCanMaxCharges());
        assertEquals(2, defCfg.botanySlotsPerLevel());
        assertEquals(5, defCfg.botanyLevel10BonusSlots());
        assertEquals(25, defCfg.botanyMaxActiveCropsCap());
        assertEquals(5, defCfg.botanyComposterItemsPerFill());
        assertEquals(2, defCfg.botanyComposterAmethystOutput());
        assertEquals(3, defCfg.botanyAddictionPuffsPerJoint());
        assertEquals(4, defCfg.botanyAddictionJointsThreshold());
        assertEquals(7, defCfg.botanyAddictionInstakillJointsThreshold());
        assertEquals(0.10, defCfg.botanyAddictionInstakillChance(), 1e-6);
        assertEquals(480, defCfg.botanyAddictionCureSeconds());
        assertEquals(60, defCfg.botanyAddictionWithdrawalGraceSeconds());
        assertEquals(15, defCfg.botanyAddictionWithdrawalIntervalSeconds());
        assertEquals(1.0, defCfg.botanyAddictionWithdrawalDamage(), 1e-6);
        assertEquals(0.40, defCfg.botanyAddictionDeathCureChance(), 1e-6);
        assertEquals(0.15, defCfg.botanyConsecutiveCrashPenaltyPerStack(), 1e-6);
        assertEquals(63, defCfg.botanyEffectDurationSeconds(com.elfr8d.chichatuminecraft.botany.BotanyEffect.FISHER_LUCK, 1));
        assertEquals(20, defCfg.botanyEffectDurationSeconds(com.elfr8d.chichatuminecraft.botany.BotanyEffect.UNTOUCHABLE, 3));
        assertEquals(4L, defCfg.blacksmithCraftCooldownSeconds());
        assertEquals(12, defCfg.blacksmithMaxCraftsPerMinute());
        // Market P2P defaults
        assertEquals(0.08, defCfg.marketBaseTaxRate(), 0.001);
        assertEquals(0.12, defCfg.marketLuxuryTaxRate(), 0.001);
        assertEquals(25000.0, defCfg.marketLuxuryThresholdSoles(), 0.001);
        assertEquals(1500000.0, defCfg.marketMaxPriceSoles(), 0.001);
        assertEquals(72L, defCfg.marketExpireHours());
        assertTrue(defCfg.marketAllowPartialFulfill());
        assertEquals(2, defCfg.marketBaseMaxOrders());
        assertEquals(1, defCfg.marketExtraOrdersPerRank());
        assertEquals(1, defCfg.marketMinRankForRareOrders());
        assertTrue(defCfg.marketBlacklist().isEmpty());
        // La Tinka Chicha defaults
        assertTrue(defCfg.tinkaEnabled());
        assertEquals("SATURDAY", defCfg.tinkaDrawDayOfWeek());
        assertEquals(21, defCfg.tinkaDrawHour());
        assertEquals(1500.0, defCfg.tinkaMinPoolToDraw(), 0.001);

        // Now write custom economy.yml and verify parsing + live reload + invalid type fallback
        Path ecoPath = tmp.resolve("economy.yml");
        Files.writeString(ecoPath, """
            shop:
              confirm_threshold: 22000.0
              sell_daily_cap: 7500.0
              dynamic_step_items: 320
              dynamic_drop_per_step: 0.10
              dynamic_floor: 0.50
              decoratives:
                - id: "ctm:miner_lantern"
                  name: "Farol VIP"
                  amount: 2
                  price: 999.0
              construction:
                - id: "minecraft:stone_bricks"
                  name: "Ladrillos de Piedra"
                  amount: 16
                  price: 130.0
                - id: "minecraft:hopper"
                  name: "Tolva Prohibida"
                  amount: 1
                  price: 500.0
                - id: "minecraft:piston"
                  name: "Pistón Prohibido"
                  amount: 1
                  price: 500.0
                - id: "minecraft:diamond"
                  name: "Diamante Arbitraje"
                  amount: 1
                  price: 10.0
              sellables:
                - material: "DIAMOND"
                  name: "Diamante"
                  price: 55.0
                - material: "NO_EXISTE_ESE_MATERIAL"
                  name: "Invalido"
                  price: 10.0
            jobs:
              base_daily_cap: "texto_invalido"
              level_cost_multiplier: 550.0
              unlock_costs:
                miner: 1500.0
              anti_exploit:
                block_silk_touch_ores: false
                hunter_grinder_max_kills: 20
              payouts:
                miner:
                  stone_common: 0.25
                  diamond_emerald: 25.0
                woodcutter:
                  log: 4.5
                hunter:
                  major_boss: 150.0
            ranks:
              costs:
                n1: 8000.0
            mounts:
              condor:
                price: 60000.0
                min_rank: 4
            market:
              base_tax_rate: 0.10
              min_price_soles: 500.0
              blacklist:
                - "minecraft:diamond"
            """);

        EconomyConfig live = new EconomyConfig(ecoPath.toFile(), new YamlConfiguration(), Logger.getLogger("test"));
        assertEquals(22000.0, live.confirmThreshold(), 0.001);
        assertEquals(7500.0, live.sellDailyCap(), 0.001);
        assertEquals(320, live.dynamicStepItems());
        assertEquals(1, live.decoratives().size());
        assertEquals(999.0, live.decoratives().get(0).priceSoles(), 0.001);
        assertEquals(1, live.construction().size());
        assertEquals("minecraft:stone_bricks", live.construction().get(0).itemId());
        assertEquals(1, live.sellables().size());
        assertEquals(Material.DIAMOND, live.sellables().get(0).material());
        // Invalid string falls back cleanly to default 6000.0
        assertEquals(6000.0, live.jobsBaseDailyCap(), 0.001);
        assertEquals(550.0, live.jobsLevelCostMultiplier(), 0.001);
        assertEquals(1500.0, live.jobUnlockCost("miner", 1000.0), 0.001);
        assertFalse(live.jobsBlockSilkTouchOres());
        assertEquals(20, live.hunterGrinderMaxKills());
        assertEquals(0.25, live.minerStoneCommonPay(), 0.001);
        assertEquals(25.0, live.minerDiamondEmeraldPay(), 0.001);
        assertEquals(4.5, live.woodcutterLogPay(), 0.001);
        assertEquals(150.0, live.hunterMajorBossPay(), 0.001);
        assertEquals(8000.0, live.rankCost(1), 0.001);
        assertEquals(60000.0, live.mountPrice("condor", 45000.0), 0.001);
        assertEquals(4, live.mountMinRank("condor", 3));
        assertEquals(0.10, live.marketBaseTaxRate(), 0.001);
        assertEquals(java.util.List.of("minecraft:diamond"), live.marketBlacklist());

        // Simulate hot edit on disk + /ctm reload
        Files.writeString(ecoPath, """
            shop:
              sell_daily_cap: 9000.0
            jobs:
              payouts:
                fisher:
                  catch: 22.0
            ranks:
              costs:
                n5: 300000.0
            """);
        live.reload();
        assertEquals(9000.0, live.sellDailyCap(), 0.001);
        assertEquals(22.0, live.fisherCatchPay(), 0.001);
        assertEquals(300000.0, live.rankCost(5), 0.001);
    }

    @Test
    void registersAll11New3DDecorativesInDefaultsAndRealEconomyYaml() {
        Map<String, Double> expectedNewDecoratives = Map.ofEntries(
            Map.entry("ctm:bandera_peru_xl", 2600.0),
            Map.entry("ctm:silla_algarrobo", 550.0),
            Map.entry("ctm:torito_pucara", 950.0),
            Map.entry("ctm:ekeko_abundancia", 1300.0),
            Map.entry("ctm:tumi_dorado", 1900.0),
            Map.entry("ctm:cajon_peruano", 800.0),
            Map.entry("ctm:parrilla_anticuchos", 1600.0),
            Map.entry("ctm:vasija_nazca", 900.0),
            Map.entry("ctm:barril_chicha", 1100.0),
            Map.entry("ctm:poste_colonial", 1250.0),
            Map.entry("ctm:alfombra_aguayo", 700.0),
            Map.entry("ctm:orbital_display_pedestal", 3500.0)
        );

        assertEquals(27, ShopManager.DECORATIVES.size());
        Map<String, ShopManager.ShopEntry> defaultById = ShopManager.DECORATIVES.stream()
            .collect(Collectors.toMap(ShopManager.ShopEntry::itemId, e -> e));

        File realEco = new File("src/main/resources/economy.yml");
        assertTrue(realEco.exists(), "src/main/resources/economy.yml should exist");
        EconomyConfig realCfg = new EconomyConfig(realEco, new YamlConfiguration(), Logger.getLogger("test"));
        assertEquals(27, realCfg.decoratives().size());
        Map<String, ShopManager.ShopEntry> yamlById = realCfg.decoratives().stream()
            .collect(Collectors.toMap(ShopManager.ShopEntry::itemId, e -> e));

        for (var expected : expectedNewDecoratives.entrySet()) {
            String id = expected.getKey();
            double price = expected.getValue();

            ShopManager.ShopEntry defEntry = defaultById.get(id);
            assertNotNull(defEntry, "Missing in ShopManager.DECORATIVES: " + id);
            assertEquals(ShopManager.Branch.DECORATIVOS, defEntry.branch());
            assertEquals(1, defEntry.unitAmount());
            assertEquals(price, defEntry.priceSoles(), 0.001, "Unexpected default price for " + id);

            ShopManager.ShopEntry yamlEntry = yamlById.get(id);
            assertNotNull(yamlEntry, "Missing in real economy.yml: " + id);
            assertEquals(ShopManager.Branch.DECORATIVOS, yamlEntry.branch());
            assertEquals(1, yamlEntry.unitAmount());
            assertEquals(price, yamlEntry.priceSoles(), 0.001, "Unexpected economy.yml price for " + id);
            assertEquals(defEntry.displayName(), yamlEntry.displayName(), "Display name mismatch for " + id);
        }
    }
}
