package com.elfr8d.chichatuminecraft.economy;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class EconomyConfigTest {

    @Test
    void loadsDefaultsWhenFileMissingAndParsesRealEconomyYaml(@TempDir Path tmp) throws Exception {
        File missing = tmp.resolve("missing.yml").toFile();
        EconomyConfig defCfg = new EconomyConfig(missing, new YamlConfiguration(), Logger.getLogger("test"));

        assertEquals(15000.0, defCfg.confirmThreshold(), 0.001);
        assertEquals(5000.0, defCfg.sellDailyCap(), 0.001);
        assertEquals(640, defCfg.dynamicStepItems());
        assertEquals(10, defCfg.decoratives().size());
        assertEquals(15, defCfg.construction().size());
        assertEquals(20, defCfg.sellables().size());
        assertEquals(6000.0, defCfg.jobsBaseDailyCap(), 0.001);
        assertEquals(5000.0, defCfg.rankCost(1), 0.001);
        assertEquals(250000.0, defCfg.rankCost(5), 0.001);
        assertEquals(3500.0, defCfg.claim10Price(), 0.001);
        assertEquals(25000.0, defCfg.mountPrice("llama", 0.0), 0.001);
        assertEquals(500.0, defCfg.enderDriveCucardasFirstVisit(), 0.001);
        assertEquals(1500.0, defCfg.rinconadaMiningPass(), 0.001);
        assertTrue(defCfg.jobsBlockSilkTouchOres());
        assertTrue(defCfg.jobsBlockBonemealedCrops());
        assertEquals(0.0, defCfg.minerStoneCommonPay(), 0.001);
        assertEquals(20.0, defCfg.minerDiamondEmeraldPay(), 0.001);
        assertEquals(3.0, defCfg.woodcutterLogPay(), 0.001);
        assertEquals(2.5, defCfg.farmerCropPay(), 0.001);
        assertEquals(8.0, defCfg.hunterCommonMobPay(), 0.001);
        assertEquals(120.0, defCfg.hunterMajorBossPay(), 0.001);
        assertEquals(18.0, defCfg.fisherCatchPay(), 0.001);
        assertEquals(65.0, defCfg.explorerLootChestPay(), 0.001);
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
}
