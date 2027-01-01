package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCatalyst;
import com.elfr8d.chichatuminecraft.botany.BotanyEffect;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantMath;
import com.elfr8d.chichatuminecraft.fishing.FishingMath;
import com.elfr8d.chichatuminecraft.phone.PhoneManager;
import com.elfr8d.chichatuminecraft.roulette.RouletteLogic;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Live economy configuration loader backed by plugins/ChichaTuMinecraftCore/economy.yml.
 * Reloadable at runtime via /ctm reload without recompiling Java or restarting Paper.
 */
public final class EconomyConfig {

    private final ChichaTuMinecraftCore plugin;
    private final File file;
    private final FileConfiguration fallbackConfig;
    private final Logger logger;

    private volatile double confirmThreshold = ShopManager.CONFIRM_THRESHOLD;
    private volatile double sellDailyCap = ShopManager.SELL_DAILY_CAP;
    private volatile int dynamicStepItems = ShopManager.DYNAMIC_STEP_ITEMS;
    private volatile double dynamicDropPerStep = ShopManager.DYNAMIC_DROP_PER_STEP;
    private volatile double dynamicFloor = ShopManager.DYNAMIC_FLOOR;
    private volatile double dynamicCeiling = ShopManager.DYNAMIC_CEILING;
    private volatile double dynamicRecoveryRate = ShopManager.DYNAMIC_RECOVERY_RATE;
    private volatile int dynamicRecoveryHours = ShopManager.DYNAMIC_RECOVERY_HOURS;
    private volatile int dynamicRecoveryMaxCatchupCycles = ShopManager.MAX_RECOVERY_CATCHUP_CYCLES;
    private volatile List<ShopManager.ShopEntry> decoratives = ShopManager.DECORATIVES;
    private volatile List<ShopManager.ShopEntry> construction = ShopManager.CONSTRUCTION;
    private volatile List<ShopManager.SellEntry> sellables = ShopManager.SELLABLES;

    private volatile double jobsBaseDailyCap = JobManager.BASE_DAILY_CAP;
    private volatile double jobsCapPerLevel = JobManager.CAP_PER_LEVEL;
    private volatile double jobsMaxDailyCap = JobManager.MAX_DAILY_CAP;
    private volatile double jobsLevelCostMultiplier = JobManager.LEVEL_COST_MULT;
    private volatile double jobsSpawnerPayRatio = JobManager.SPAWNER_PAY_RATIO;
    private volatile double jobsMoneyPctPerLevel = JobManager.DEFAULT_MONEY_PCT_PER_LEVEL;
    private final Map<String, Double> jobUnlockCosts = new ConcurrentHashMap<>();
    private final Map<String, Double> jobMoneyPctPerLevelOverrides = new ConcurrentHashMap<>();

    // Blacksmith Daily Commissions
    private volatile boolean blacksmithCommissionsEnabled = true;
    private volatile int blacksmithCommissionsDailyCount = 5;
    private volatile double blacksmithCommissionsMinReward = 1200.0;
    private volatile double blacksmithCommissionsMaxReward = 30000.0;
    private volatile double blacksmithCommissionsRewardMultiplier = 1.0;
    private volatile double blacksmithCommissionsXpPer1000Soles = 12.0;
    private volatile double blacksmithCommissionsMinDurabilityRatio = 0.05;
    private volatile boolean blacksmithCommissionsAllowEpicEffect = true;

    // Botany Joint
    private volatile int botanyJointMaxPuffs = 3;
    private volatile boolean botanyJointPassiveSmokeEnabled = true;

    // Jobs anti-exploit
    private volatile boolean jobsBlockSilkTouchOres = true;
    private volatile boolean jobsBlockBonemealedCrops = true;
    private volatile int hunterGrinderWindowSeconds = 60;
    private volatile double hunterGrinderRadius = 6.0;
    private volatile int hunterGrinderMaxKills = 12;
    private volatile int fisherAntiAfkMaxStatic = 10;
    private volatile long blacksmithCraftCooldownSeconds = 4L;
    private volatile int blacksmithMaxCraftsPerMinute = 12;

    // Jobs payouts (Opción 1: progresión equilibrada)
    private volatile double minerStoneCommonPay = 0.0;
    private volatile double minerNetherQuartzPay = 4.5;
    private volatile double minerCoalCopperPay = 5.5;
    private volatile double minerNetherGoldPay = 7.0;
    private volatile double minerIronRedstoneLapisPay = 9.5;
    private volatile double minerGoldPay = 14.0;
    private volatile double minerDiamondEmeraldPay = 28.0;
    private volatile double minerAncientDebrisPay = 45.0;
    private volatile double minerCobaltPay = 24.0;
    private volatile double minerTitaniumPay = 30.0;
    private volatile double minerTungstenPay = 36.0;
    private volatile double minerOsmiumPay = 46.0;
    private volatile double minerIridiumPay = 60.0;
    private volatile double woodcutterLogPay = 6.5;
    private volatile double farmerCropPay = 5.5;
    private volatile double farmerNetherWartPay = 3.0;
    private volatile double hunterCommonMobPay = 11.0;
    private volatile double hunterGrinderMobPay = 3.0;
    private volatile double hunterEliteMobPay = 20.0;
    private volatile double hunterRinconadaMobPay = 38.0;
    private volatile double hunterMiniBossPay = 80.0;
    private volatile double hunterMajorBossPay = 160.0;
    private volatile double fisherCatchPay = 35.0;
    private volatile double blacksmithVanillaCraftPay = 10.0;
    private volatile double blacksmithVanillaCraftXp = 10.0;

    private volatile double choroMinStealPct = 0.01;
    private volatile double choroMaxStealPct = 0.03;
    private volatile double choroMinStealSoles = 10.0;
    private volatile double choroMaxStealSoles = 500.0;
    private volatile long choroCooldownMinSeconds = 900L;
    private volatile long choroCooldownMaxSeconds = 1200L;
    private volatile double choroAlertBaseChance = ClandestineJobManager.CHORO_BASE_ALERT_CHANCE;
    private volatile double choroAlertMinChance = ClandestineJobManager.CHORO_MIN_ALERT_CHANCE;
    private volatile long choroAlertSlownessSeconds = ClandestineJobManager.CHORO_ALERT_SLOWNESS_SEC;
    private volatile long choroAlertBountySeconds = ClandestineJobManager.CHORO_ALERT_BOUNTY_SEC;
    private volatile double choroRepeatVictimDecay = ClandestineJobManager.CHORO_REPEAT_DECAY_FACTOR;
    private volatile double choroRepeatVictimMinMultiplier = ClandestineJobManager.CHORO_REPEAT_MIN_MULTIPLIER;
    private volatile double asesinoMinBountySoles = ClandestineJobManager.MIN_BOUNTY_SOLES;
    private volatile long asesinoVulnerabilitySeconds = ClandestineJobManager.ASSASSIN_VULNERABILITY_SEC;
    private volatile double abuseBountyMaxPerStrike = 25000.0;
    private volatile double abuseBountyMaxTotal = 100000.0;
    private volatile double lawIllagerPay = 28.0;
    private volatile double lawRaidWinPay = 650.0;
    private volatile double clandestineLevelCostMultiplier = 1200.0;
    private volatile double bountyExpireRefundRatio = 0.90;

    private volatile double[] rankCosts = {5000.0, 15000.0, 40000.0, 100000.0, 250000.0};
    private volatile double miningPassDiscountR2 = 0.10;

    private volatile double claim10Price = 3500.0;
    private volatile double claim25Price = 18000.0;
    private volatile double claim50Price = 75000.0;
    private volatile int claim50OsmiumCost = 4;

    private volatile double llamaPrice = 25000.0;
    private volatile int llamaMinRank = 3;
    private volatile double condorPrice = 45000.0;
    private volatile int condorMinRank = 3;

    private volatile Map<String, Double> cosmeticParticlePrices = Map.of();
    private volatile Map<String, Integer> cosmeticParticleMinRanks = Map.of();

    private volatile double enderDriveCucardasFirstVisit = 500.0;
    private volatile double enderDriveCucardasRepeat = 200.0;
    private volatile double enderDriveSameWorldBase = 15.0;
    private volatile double enderDriveSameWorldPerBlock = 0.12;
    private volatile double enderDriveSameWorldMax = 250.0;
    private volatile double enderDriveCrossWorld = 80.0;
    private volatile double enderChestFee = 250.0;
    private volatile int enderChestFreeRank = 4;

    private volatile double rinconadaMiningPass = 1500.0;
    private volatile double mateDeCocaPrice = 800.0;
    private volatile double cucardasServiceCost = 1000.0;
    private volatile double cucardasHeartChance = 0.10;
    private volatile double cucardasVenerealChance = 0.10;
    private volatile double graveTpCost = 20000.0;
    private volatile double graveTpMinCost = 15000.0;
    private volatile long graveTpCooldownMinutes = 30L;

    // Market P2P (/mercado)
    private volatile double marketBaseTaxRate = 0.08;
    private volatile double marketLuxuryTaxRate = 0.12;
    private volatile double marketLuxuryThresholdSoles = 25000.0;
    private volatile double marketMaxPriceSoles = 1500000.0;
    private volatile long marketExpireHours = 72L;
    private volatile boolean marketAllowPartialFulfill = true;
    private volatile int marketBaseMaxOrders = 2;
    private volatile int marketExtraOrdersPerRank = 1;
    private volatile int marketMinRankForRareOrders = 1;
    private volatile List<String> marketBlacklist = List.of();

    private volatile double rouletteMinBetSoles = RouletteLogic.DEFAULT_MIN_BET;
    private volatile double rouletteHouseFeeRate = RouletteLogic.DEFAULT_HOUSE_FEE_RATE;
    private volatile int rouletteMinParticipants = RouletteLogic.DEFAULT_MIN_PARTICIPANTS;
    private volatile List<RouletteLogic.PrizeSpec> rouletteBasePrizes = RouletteLogic.defaultBasePrizes();

    // La Tinka Chicha (/tinka)
    private volatile boolean tinkaEnabled = true;
    private volatile String tinkaDrawDayOfWeek = "SATURDAY";
    private volatile int tinkaDrawHour = 21;
    private volatile int tinkaDrawMinute = 0;
    private volatile int tinkaTicketCloseMinutesBefore = 5;
    private volatile double tinkaMinPoolToDraw = 1500.0;
    private volatile int tinkaMinEligibleOnline = 1;
    private volatile int tinkaWinnersCount = 1;
    private volatile double tinkaWinnerShareRatio = 1.00;
    private volatile double tinkaMaxPayoutPerWinner = 100_000_000.0;
    private volatile double tinkaMinWeeklyContribution = 100.0;
    private volatile double tinkaExtraTicketPrice = 1500.0;
    private volatile double tinkaExtraTicketPoolRatio = 1.00;
    private volatile double tinkaExtraTicketWeight = 0.12;
    private volatile int tinkaMaxExtraTickets = 3;
    private volatile double tinkaEnderDrivePoolRatio = 1.00;
    private volatile double tinkaMarketTaxPoolRatio = 1.00;
    private volatile double tinkaServicesPoolRatio = 1.00;
    private volatile long tinkaClaimWindowHours = 72L;
    private volatile int tinkaMaxRolloverWeeks = 1;

    // Genética Botánica (Bloque B1)
    private volatile boolean botanyEnabled = true;
    private volatile int botanyTraderEmeraldCost = 14;
    private volatile int botanyTraderEmeraldMin = 12;
    private volatile int botanyTraderEmeraldMax = 16;
    private volatile int botanyTraderMaxUses = 2;
    private volatile int botanyTraderMinOffers = 1;
    private volatile int botanyTraderMaxOffers = 3;
    private volatile String botanyBonemealMode = "BLOCK";
    private volatile int botanyMaxSurgeriesPerSeed = 3;
    private volatile int botanySlotsBase = 0;
    private volatile int botanySlotsPerLevel = 2;
    private volatile int botanyLevel10BonusSlots = 5;
    private volatile int botanyMaxActiveCropsCap = 25;
    private volatile int botanyMinLevelForLab = 1;
    private volatile int botanyToleranceSeconds = 240;
    private volatile int botanyDryingSeconds = 15;
    private volatile int botanyWateringCanMaxCharges = 5;
    private volatile int botanyComposterItemsPerFill = 5;
    private volatile int botanyComposterAmethystOutput = 2;
    private volatile int botanyAddictionPuffsPerJoint = 3;
    private volatile int botanyAddictionJointsThreshold = 4;
    private volatile int botanyAddictionInstakillJointsThreshold = 7;
    private volatile double botanyAddictionInstakillChance = 0.10;
    private volatile int botanyAddictionCureSeconds = 480;
    private volatile int botanyAddictionWithdrawalGraceSeconds = 60;
    private volatile int botanyAddictionWithdrawalIntervalSeconds = 15;
    private volatile double botanyAddictionWithdrawalDamage = 1.0;
    private volatile double botanyAddictionDeathCureChance = 0.40;
    private volatile double botanyConsecutiveCrashPenaltyPerStack = 0.15;
    private volatile boolean botanyUntouchableAllowedInPvp = false;
    private volatile boolean botanyFastPoisonLethalWither = false;
    private volatile boolean botanyAcuteSorocheIgnoresCoca = true;
    private volatile double botanyPvpCritFuryMultiplier = 0.50;
    private volatile double botanyWildMutationChance = 0.05;
    private volatile int botanyGrowthMinutesTier1 = 20;
    private volatile int botanyGrowthMinutesTier2 = 20;
    private volatile int botanyGrowthMinutesTier3 = 20;
    private volatile Map<BotanyCatalyst.Surgery, Double> botanySurgeryCosts = defaultBotanySurgeryCosts();
    private volatile Map<BotanyCatalyst.Cross, Double> botanyCrossCosts = defaultBotanyCrossCosts();
    private volatile Map<BotanyEffect, int[]> botanyEffectDurationsSeconds = defaultBotanyEffectDurations();

    // Expansión de Pesca (Pescador Infernal · Pesos · Pescadería · La Rinconada)
    private volatile double fishingInfernalBaseCost = 40000.0;
    private volatile double fishingInfernalDiscountRare = 0.10;
    private volatile double fishingInfernalDiscountEpic = 0.15;
    private volatile double fishingInfernalDiscountLegendary = 0.25;
    private volatile double fishingCustomChanceOverworld = 0.38;
    private volatile double fishingCustomChanceNether = 0.38;
    private volatile double fishingCustomChanceRinconada = 0.36;
    private volatile double fishingNetherCookedChance = 0.22;
    private volatile double fishingNetherScrapBaseChance = 0.012;
    private volatile double fishingNetherScrapMaxChance = 0.022;
    private volatile double fishingRinconadaBookBaseChance = 0.10;
    private volatile double fishingRinconadaOverchargedBaseChance = 0.006;
    private volatile double fishingRinconadaOverchargedMaxChance = 0.015;
    private volatile double[] fishingShopDailyCaps = FishingMath.DEFAULT_FISH_SHOP_DAILY_CAPS.clone();
    private volatile int fishingLavaMinWaitTicks = 100;
    private volatile int fishingLavaMaxWaitTicks = 360;
    private volatile int fishingLavaBiteWindowTicks = 40;

    // Mesa de Desencanto Arcano
    private volatile double arcaneRemoveBaseSoles = 250.0;
    private volatile double arcaneRemovePerLevelSoles = 150.0;
    private volatile double arcaneRemoveCurseSoles = 1300.0;
    private volatile double arcaneExtractStandardBaseSoles = 600.0;
    private volatile double arcaneExtractStandardPerLevelSoles = 350.0;
    private volatile double arcaneExtractSurgicalBaseSoles = 1100.0;
    private volatile double arcaneExtractSurgicalPerLevelSoles = 600.0;
    private volatile double arcaneTreasureMultiplier = 1.25;
    private volatile double arcaneOverchargedMultiplier = 1.65;
    private volatile double arcaneJobDiscountPerLevel = 0.01;
    private volatile double arcaneJobDiscountMax = 0.15;
    private volatile double arcaneAnvilFeeSoles = 0.0;

    public EconomyConfig(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "economy.yml");
        this.fallbackConfig = plugin.getConfig();
        this.logger = plugin.getLogger();
        if (!file.exists()) {
            plugin.saveResource("economy.yml", false);
        }
        reload();
    }

    /**
     * Standalone constructor for JUnit tests without a running Bukkit server.
     */
    public EconomyConfig(File file, FileConfiguration fallbackConfig, Logger logger) {
        this.plugin = null;
        this.file = file;
        this.fallbackConfig = fallbackConfig;
        this.logger = logger != null ? logger : Logger.getLogger("EconomyConfig");
        reload();
    }

    public void reload() {
        if (plugin != null && !file.exists()) {
            plugin.saveResource("economy.yml", false);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        if (file.exists()) {
            try {
                yaml.load(file);
            } catch (Exception e) {
                logger.log(Level.WARNING, "[EconomyConfig] Error leyendo " + file.getName()
                    + " (se conservan valores por defecto/previos): " + e.getMessage());
                return;
            }
        }

        // Shop & /vender
        this.confirmThreshold = readPositiveDouble(yaml, "shop.confirm_threshold",
            fallbackDouble("economy.confirm_threshold", ShopManager.CONFIRM_THRESHOLD));
        this.sellDailyCap = readPositiveDouble(yaml, "shop.sell_daily_cap",
            fallbackDouble("economy.sell_daily_cap", ShopManager.SELL_DAILY_CAP));
        this.dynamicStepItems = Math.max(1, readInt(yaml, "shop.dynamic_step_items",
            fallbackInt("economy.sell_dynamic_step_stacks", 10) * 64));
        this.dynamicDropPerStep = readNonNegativeDouble(yaml, "shop.dynamic_drop_per_step",
            fallbackDouble("economy.sell_dynamic_drop_per_step", ShopManager.DYNAMIC_DROP_PER_STEP));
        this.dynamicFloor = clamp(readNonNegativeDouble(yaml, "shop.dynamic_floor",
            fallbackDouble("economy.sell_dynamic_floor", ShopManager.DYNAMIC_FLOOR)), 0.05, 1.0);
        this.dynamicCeiling = clamp(readNonNegativeDouble(yaml, "shop.dynamic_ceiling",
            ShopManager.DYNAMIC_CEILING), this.dynamicFloor, 2.0);
        this.dynamicRecoveryRate = clamp(readNonNegativeDouble(yaml, "shop.dynamic_recovery_rate",
            ShopManager.DYNAMIC_RECOVERY_RATE), 0.0, 1.0);
        this.dynamicRecoveryHours = Math.max(1, readInt(yaml, "shop.dynamic_recovery_hours",
            ShopManager.DYNAMIC_RECOVERY_HOURS));
        this.dynamicRecoveryMaxCatchupCycles = Math.max(1, readInt(yaml, "shop.dynamic_recovery_max_catchup_cycles",
            ShopManager.MAX_RECOVERY_CATCHUP_CYCLES));

        List<ShopManager.SellEntry> parsedSell = parseSellEntries(yaml, "shop.sellables");
        this.sellables = parsedSell.isEmpty() ? ShopManager.SELLABLES : Collections.unmodifiableList(parsedSell);

        List<ShopManager.ShopEntry> parsedDecor = parseShopEntries(yaml, "shop.decoratives", ShopManager.Branch.DECORATIVOS, this.sellables);
        this.decoratives = parsedDecor.isEmpty() ? ShopManager.DECORATIVES : Collections.unmodifiableList(parsedDecor);

        List<ShopManager.ShopEntry> parsedConstr = parseShopEntries(yaml, "shop.construction", ShopManager.Branch.CONSTRUCCION, this.sellables);
        this.construction = parsedConstr.isEmpty() ? ShopManager.CONSTRUCTION : Collections.unmodifiableList(parsedConstr);

        // Jobs
        this.jobsBaseDailyCap = readNonNegativeDouble(yaml, "jobs.base_daily_cap",
            fallbackDouble("economy.jobs_base_daily_cap", JobManager.BASE_DAILY_CAP));
        this.jobsCapPerLevel = readNonNegativeDouble(yaml, "jobs.cap_per_level",
            fallbackDouble("economy.jobs_per_level_cap_bonus", JobManager.CAP_PER_LEVEL));
        this.jobsMaxDailyCap = Math.max(this.jobsBaseDailyCap, readNonNegativeDouble(yaml, "jobs.max_daily_cap",
            fallbackDouble("economy.jobs_max_daily_cap", JobManager.MAX_DAILY_CAP)));
        this.jobsLevelCostMultiplier = readNonNegativeDouble(yaml, "jobs.level_cost_multiplier",
            fallbackDouble("economy.jobs_level_cost_multiplier", JobManager.LEVEL_COST_MULT));
        this.jobsSpawnerPayRatio = clamp(readNonNegativeDouble(yaml, "jobs.spawner_pay_ratio", JobManager.SPAWNER_PAY_RATIO), 0.0, 1.0);
        this.jobsMoneyPctPerLevel = clamp(readNonNegativeDouble(yaml, "jobs.money_pct_per_level", JobManager.DEFAULT_MONEY_PCT_PER_LEVEL), 0.0, 1.0);

        jobUnlockCosts.clear();
        jobMoneyPctPerLevelOverrides.clear();
        for (JobManager.JobDef def : JobManager.JOBS) {
            double cost = readNonNegativeDouble(yaml, "jobs.unlock_costs." + def.id(), def.unlockCost());
            jobUnlockCosts.put(def.id(), cost);
            String pctPath = "jobs.money_pct_per_level_by_job." + def.id();
            if (yaml.contains(pctPath)) {
                jobMoneyPctPerLevelOverrides.put(def.id(), clamp(readNonNegativeDouble(yaml, pctPath, this.jobsMoneyPctPerLevel), 0.0, 1.0));
            }
        }

        // Jobs anti-exploit
        this.jobsBlockSilkTouchOres = readBoolean(yaml, "jobs.anti_exploit.block_silk_touch_ores", true);
        this.jobsBlockBonemealedCrops = readBoolean(yaml, "jobs.anti_exploit.block_bonemealed_crops", true);
        this.hunterGrinderWindowSeconds = Math.max(5, readInt(yaml, "jobs.anti_exploit.hunter_grinder_window_seconds", 60));
        this.hunterGrinderRadius = readNonNegativeDouble(yaml, "jobs.anti_exploit.hunter_grinder_radius", 6.0);
        this.hunterGrinderMaxKills = Math.max(2, readInt(yaml, "jobs.anti_exploit.hunter_grinder_max_kills", 12));
        this.fisherAntiAfkMaxStatic = Math.max(2, readInt(yaml, "jobs.anti_exploit.fisher_anti_afk_max_static", 10));
        this.blacksmithCraftCooldownSeconds = Math.max(0L, readLong(yaml, "jobs.anti_exploit.blacksmith_craft_cooldown_seconds", 4L));
        this.blacksmithMaxCraftsPerMinute = Math.max(1, readInt(yaml, "jobs.anti_exploit.blacksmith_max_crafts_per_minute", 12));

        // Jobs payouts (Opción 1)
        this.minerStoneCommonPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.stone_common", 0.0);
        this.minerNetherQuartzPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.nether_quartz", 4.5);
        this.minerCoalCopperPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.coal_copper", 5.5);
        this.minerNetherGoldPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.nether_gold", 7.0);
        this.minerIronRedstoneLapisPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.iron_redstone_lapis", 9.5);
        this.minerGoldPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.gold", 14.0);
        this.minerDiamondEmeraldPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.diamond_emerald", 28.0);
        this.minerAncientDebrisPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.ancient_debris", 45.0);
        this.minerCobaltPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.cobalt", 24.0);
        this.minerTitaniumPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.titanium", 30.0);
        this.minerTungstenPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.tungsten", 36.0);
        this.minerOsmiumPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.osmium", 46.0);
        this.minerIridiumPay = readNonNegativeDouble(yaml, "jobs.payouts.miner.iridium", 60.0);
        this.woodcutterLogPay = readNonNegativeDouble(yaml, "jobs.payouts.woodcutter.log", 6.5);
        this.farmerCropPay = readNonNegativeDouble(yaml, "jobs.payouts.farmer.crop", 5.5);
        this.farmerNetherWartPay = readNonNegativeDouble(yaml, "jobs.payouts.farmer.nether_wart", 3.0);
        this.hunterCommonMobPay = readNonNegativeDouble(yaml, "jobs.payouts.hunter.common_mob", 11.0);
        this.hunterGrinderMobPay = readNonNegativeDouble(yaml, "jobs.payouts.hunter.grinder_mob", 3.0);
        this.hunterEliteMobPay = readNonNegativeDouble(yaml, "jobs.payouts.hunter.elite_mob", 20.0);
        this.hunterRinconadaMobPay = readNonNegativeDouble(yaml, "jobs.payouts.hunter.rinconada_mob", 38.0);
        this.hunterMiniBossPay = readNonNegativeDouble(yaml, "jobs.payouts.hunter.mini_boss", 80.0);
        this.hunterMajorBossPay = readNonNegativeDouble(yaml, "jobs.payouts.hunter.major_boss", 160.0);
        this.fisherCatchPay = readNonNegativeDouble(yaml, "jobs.payouts.fisher.catch", 35.0);
        this.blacksmithVanillaCraftPay = readNonNegativeDouble(yaml, "jobs.payouts.blacksmith.vanilla_craft_pay", 10.0);
        this.blacksmithVanillaCraftXp = readNonNegativeDouble(yaml, "jobs.payouts.blacksmith.vanilla_craft_xp", 10.0);

        // Blacksmith Daily Commissions
        this.blacksmithCommissionsEnabled = readBoolean(yaml, "blacksmith_commissions.enabled", true);
        this.blacksmithCommissionsDailyCount = Math.max(1, Math.min(7, readInt(yaml, "blacksmith_commissions.daily_count", 5)));
        this.blacksmithCommissionsMinReward = Math.max(100.0, readNonNegativeDouble(yaml, "blacksmith_commissions.min_reward_soles", 1200.0));
        this.blacksmithCommissionsMaxReward = Math.max(this.blacksmithCommissionsMinReward,
            readNonNegativeDouble(yaml, "blacksmith_commissions.max_reward_soles", 30000.0));
        this.blacksmithCommissionsRewardMultiplier = clamp(readNonNegativeDouble(yaml, "blacksmith_commissions.reward_multiplier", 1.0), 0.1, 5.0);
        this.blacksmithCommissionsXpPer1000Soles = clamp(readNonNegativeDouble(yaml, "blacksmith_commissions.xp_per_1000_soles", 12.0), 0.0, 200.0);
        this.blacksmithCommissionsMinDurabilityRatio = clamp(readNonNegativeDouble(yaml, "blacksmith_commissions.min_durability_ratio", 0.05), 0.0, 1.0);
        this.blacksmithCommissionsAllowEpicEffect = readBoolean(yaml, "blacksmith_commissions.allow_epic_effect_on_top_tier", true);

        // Clandestine
        double minPct = clamp(readNonNegativeDouble(yaml, "clandestine.choro.min_steal_pct", 0.01), 0.0, 1.0);
        double maxPct = clamp(readNonNegativeDouble(yaml, "clandestine.choro.max_steal_pct", 0.03), 0.0, 1.0);
        this.choroMinStealPct = Math.min(minPct, maxPct);
        this.choroMaxStealPct = Math.max(minPct, maxPct);

        double minSoles = readNonNegativeDouble(yaml, "clandestine.choro.min_steal_soles", 10.0);
        double maxSoles = readNonNegativeDouble(yaml, "clandestine.choro.max_steal_soles", 500.0);
        this.choroMinStealSoles = Math.min(minSoles, maxSoles);
        this.choroMaxStealSoles = Math.max(minSoles, maxSoles);

        long minCd = Math.max(1L, readLong(yaml, "clandestine.choro.cooldown_min_seconds", 900L));
        long maxCd = Math.max(1L, readLong(yaml, "clandestine.choro.cooldown_max_seconds", 1200L));
        this.choroCooldownMinSeconds = Math.min(minCd, maxCd);
        this.choroCooldownMaxSeconds = Math.max(minCd, maxCd);
        double alertBase = clamp(readNonNegativeDouble(yaml, "clandestine.choro.alert_base_chance",
            ClandestineJobManager.CHORO_BASE_ALERT_CHANCE), 0.0, 1.0);
        double alertMin = clamp(readNonNegativeDouble(yaml, "clandestine.choro.alert_min_chance",
            ClandestineJobManager.CHORO_MIN_ALERT_CHANCE), 0.0, 1.0);
        this.choroAlertBaseChance = Math.max(alertBase, alertMin);
        this.choroAlertMinChance = Math.min(alertBase, alertMin);
        this.choroAlertSlownessSeconds = Math.max(1L, readLong(yaml, "clandestine.choro.alert_slowness_seconds",
            ClandestineJobManager.CHORO_ALERT_SLOWNESS_SEC));
        this.choroAlertBountySeconds = Math.max(1L, readLong(yaml, "clandestine.choro.alert_bounty_seconds",
            ClandestineJobManager.CHORO_ALERT_BOUNTY_SEC));
        this.choroRepeatVictimDecay = clamp(readNonNegativeDouble(yaml, "clandestine.choro.repeat_victim_decay",
            ClandestineJobManager.CHORO_REPEAT_DECAY_FACTOR), 0.01, 1.0);
        this.choroRepeatVictimMinMultiplier = clamp(readNonNegativeDouble(yaml, "clandestine.choro.repeat_victim_min_multiplier",
            ClandestineJobManager.CHORO_REPEAT_MIN_MULTIPLIER), 0.01, 1.0);
        this.asesinoMinBountySoles = readNonNegativeDouble(yaml, "clandestine.asesino.min_bounty_soles",
            ClandestineJobManager.MIN_BOUNTY_SOLES);
        this.asesinoVulnerabilitySeconds = Math.max(1L, readLong(yaml, "clandestine.asesino.vulnerability_seconds",
            ClandestineJobManager.ASSASSIN_VULNERABILITY_SEC));
        this.clandestineLevelCostMultiplier = readNonNegativeDouble(yaml, "clandestine.level_cost_multiplier", 1200.0);
        this.bountyExpireRefundRatio = clamp(readNonNegativeDouble(yaml, "clandestine.asesino.bounty_expire_refund_ratio", 0.90), 0.0, 1.0);
        this.abuseBountyMaxPerStrike = readNonNegativeDouble(yaml, "pvp_abuse.max_bounty_per_strike", 25000.0);
        this.abuseBountyMaxTotal = readNonNegativeDouble(yaml, "pvp_abuse.max_bounty_total", 100000.0);
        this.lawIllagerPay = readNonNegativeDouble(yaml, "jobs.payouts.law.illager", 28.0);
        this.lawRaidWinPay = readNonNegativeDouble(yaml, "jobs.payouts.law.raid_win", 650.0);

        // Ranks
        this.rankCosts = new double[]{
            readNonNegativeDouble(yaml, "ranks.costs.n1", 5000.0),
            readNonNegativeDouble(yaml, "ranks.costs.n2", 15000.0),
            readNonNegativeDouble(yaml, "ranks.costs.n3", 40000.0),
            readNonNegativeDouble(yaml, "ranks.costs.n4", 100000.0),
            readNonNegativeDouble(yaml, "ranks.costs.n5", 250000.0)
        };
        this.miningPassDiscountR2 = clamp(readNonNegativeDouble(yaml, "ranks.mining_pass_discount_r2", 0.10), 0.0, 1.0);

        // Claims
        this.claim10Price = readNonNegativeDouble(yaml, "claims.claim_10", 3500.0);
        this.claim25Price = readNonNegativeDouble(yaml, "claims.claim_25", 18000.0);
        this.claim50Price = readNonNegativeDouble(yaml, "claims.claim_50", 75000.0);
        this.claim50OsmiumCost = Math.max(0, readInt(yaml, "claims.claim_50_osmium_cost", 4));

        // Mounts
        this.llamaPrice = readNonNegativeDouble(yaml, "mounts.llama.price", 25000.0);
        this.llamaMinRank = Math.max(0, readInt(yaml, "mounts.llama.min_rank", 3));
        this.condorPrice = readNonNegativeDouble(yaml, "mounts.condor.price", 45000.0);
        this.condorMinRank = Math.max(0, readInt(yaml, "mounts.condor.min_rank", 3));

        // Ender Drive & Cofre Ender
        this.enderDriveCucardasFirstVisit = readNonNegativeDouble(yaml, "ender_drive.cucardas_first_visit", 500.0);
        this.enderDriveCucardasRepeat = readNonNegativeDouble(yaml, "ender_drive.cucardas_repeat", 200.0);
        this.enderDriveSameWorldBase = readNonNegativeDouble(yaml, "ender_drive.same_world_base", 15.0);
        this.enderDriveSameWorldPerBlock = readNonNegativeDouble(yaml, "ender_drive.same_world_per_block", 0.12);
        this.enderDriveSameWorldMax = Math.max(this.enderDriveSameWorldBase,
            readNonNegativeDouble(yaml, "ender_drive.same_world_max", 250.0));
        this.enderDriveCrossWorld = readNonNegativeDouble(yaml, "ender_drive.cross_world", 80.0);
        this.enderChestFee = readNonNegativeDouble(yaml, "ender_drive.ender_chest_fee", PhoneManager.ENDER_CHEST_FEE);
        this.enderChestFreeRank = Math.max(0, readInt(yaml, "ender_drive.ender_chest_free_rank", PhoneManager.ENDER_CHEST_FREE_RANK));

        // Services (La Rinconada, Las Cucardas, Graves)
        this.rinconadaMiningPass = readNonNegativeDouble(yaml, "services.rinconada_mining_pass",
            fallbackDouble("rinconada.mining_pass_price", 1500.0));
        this.mateDeCocaPrice = readNonNegativeDouble(yaml, "services.mate_de_coca_price", 800.0);
        this.cucardasServiceCost = readNonNegativeDouble(yaml, "services.cucardas_service_cost",
            fallbackDouble("cucardas.service_cost", 1000.0));
        this.cucardasHeartChance = clamp(readNonNegativeDouble(yaml, "services.cucardas_heart_chance",
            fallbackDouble("cucardas.heart_chance", 0.10)), 0.0, 1.0);
        this.cucardasVenerealChance = clamp(readNonNegativeDouble(yaml, "services.cucardas_venereal_chance",
            fallbackDouble("cucardas.venereal_chance", 0.10)), 0.0, 1.0);
        this.graveTpMinCost = readNonNegativeDouble(yaml, "services.grave_tp_min_cost", 15000.0);
        this.graveTpCost = readNonNegativeDouble(yaml, "services.grave_tp_cost",
            fallbackDouble("graves.tp_cost_soles", 20000.0));
        this.graveTpCooldownMinutes = Math.max(1L, readLong(yaml, "services.grave_tp_cooldown_minutes",
            fallbackLong("graves.tp_cooldown_minutes", 30L)));

        // Market P2P (/mercado)
        this.marketBaseTaxRate = clamp(readNonNegativeDouble(yaml, "market.base_tax_rate", 0.08), 0.0, 1.0);
        this.marketLuxuryTaxRate = clamp(readNonNegativeDouble(yaml, "market.luxury_tax_rate", 0.12), 0.0, 1.0);
        this.marketLuxuryThresholdSoles = readNonNegativeDouble(yaml, "market.luxury_threshold_soles", 25000.0);
        this.marketMaxPriceSoles = readNonNegativeDouble(yaml, "market.max_price_soles", 1500000.0);
        this.marketExpireHours = Math.max(1L, readLong(yaml, "market.expire_hours", 72L));
        this.marketAllowPartialFulfill = readBoolean(yaml, "market.allow_partial_fulfill", true);
        this.marketBaseMaxOrders = Math.max(0, readInt(yaml, "market.base_max_orders", 2));
        this.marketExtraOrdersPerRank = Math.max(0, readInt(yaml, "market.extra_orders_per_rank", 1));
        this.marketMinRankForRareOrders = Math.max(0, readInt(yaml, "market.min_rank_for_rare_orders", 1));
        this.marketBlacklist = yaml.getStringList("market.blacklist").stream()
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();

        // Daily Roulette / Pozo Acumulado (Bloque 4B)
        this.rouletteMinBetSoles = readPositiveDouble(yaml, "roulette.min_bet_soles", RouletteLogic.DEFAULT_MIN_BET);
        this.rouletteHouseFeeRate = clamp(
            readNonNegativeDouble(yaml, "roulette.house_fee_rate", RouletteLogic.DEFAULT_HOUSE_FEE_RATE),
            0.0, 0.50
        );
        this.rouletteMinParticipants = Math.max(1, readInt(yaml, "roulette.min_participants", RouletteLogic.DEFAULT_MIN_PARTICIPANTS));
        List<RouletteLogic.PrizeSpec> parsedPrizes = parseRouletteBasePrizes(yaml, "roulette.base_prizes");
        this.rouletteBasePrizes = parsedPrizes.isEmpty() ? RouletteLogic.defaultBasePrizes() : List.copyOf(parsedPrizes);

        // Particle Cosmetics (Fase 6)
        Map<String, Double> nextCosmPrices = new HashMap<>();
        Map<String, Integer> nextCosmRanks = new HashMap<>();
        ConfigurationSection cosmSec = yaml.getConfigurationSection("cosmetics.particles");
        if (cosmSec != null) {
            for (String key : cosmSec.getKeys(false)) {
                ConfigurationSection entry = cosmSec.getConfigurationSection(key);
                if (entry == null) continue;
                String normKey = key.trim().toLowerCase(Locale.ROOT);
                if (entry.contains("price")) {
                    nextCosmPrices.put(normKey, readNonNegativeDouble(yaml, "cosmetics.particles." + key + ".price", 0.0));
                }
                if (entry.contains("min_rank")) {
                    nextCosmRanks.put(normKey, Math.max(0, readInt(yaml, "cosmetics.particles." + key + ".min_rank", 0)));
                }
            }
        }
        this.cosmeticParticlePrices = Map.copyOf(nextCosmPrices);
        this.cosmeticParticleMinRanks = Map.copyOf(nextCosmRanks);

        // La Tinka Chicha (/tinka)
        this.tinkaEnabled = readBoolean(yaml, "tinka.enabled", true);
        String rawDay = yaml.getString("tinka.draw_day_of_week", "SATURDAY");
        this.tinkaDrawDayOfWeek = (rawDay == null || rawDay.isBlank()) ? "SATURDAY" : rawDay.trim().toUpperCase(Locale.ROOT);
        this.tinkaDrawHour = Math.max(0, Math.min(23, readInt(yaml, "tinka.draw_hour", 21)));
        this.tinkaDrawMinute = Math.max(0, Math.min(59, readInt(yaml, "tinka.draw_minute", 0)));
        this.tinkaTicketCloseMinutesBefore = Math.max(0, Math.min(60, readInt(yaml, "tinka.ticket_close_minutes_before", 5)));
        this.tinkaMinPoolToDraw = readNonNegativeDouble(yaml, "tinka.min_pool_to_draw", 1500.0);
        this.tinkaMinEligibleOnline = Math.max(1, readInt(yaml, "tinka.min_eligible_online", 1));
        this.tinkaWinnersCount = Math.max(1, Math.min(10, readInt(yaml, "tinka.winners_count", 1)));
        this.tinkaWinnerShareRatio = clamp(readNonNegativeDouble(yaml, "tinka.winner_share_ratio", 1.00), 0.01, 1.0);
        this.tinkaMaxPayoutPerWinner = Math.max(1.0, readNonNegativeDouble(yaml, "tinka.max_payout_per_winner", 100_000_000.0));
        this.tinkaMinWeeklyContribution = readNonNegativeDouble(yaml, "tinka.min_weekly_contribution", 100.0);
        this.tinkaExtraTicketPrice = Math.max(1.0, readNonNegativeDouble(yaml, "tinka.extra_ticket_price", 1500.0));
        this.tinkaExtraTicketPoolRatio = clamp(readNonNegativeDouble(yaml, "tinka.extra_ticket_pool_ratio", 1.00), 0.0, 1.0);
        this.tinkaExtraTicketWeight = clamp(readNonNegativeDouble(yaml, "tinka.extra_ticket_weight", 0.12), 0.01, 1.0);
        this.tinkaMaxExtraTickets = Math.max(0, Math.min(20, readInt(yaml, "tinka.max_extra_tickets", 3)));
        this.tinkaEnderDrivePoolRatio = clamp(readNonNegativeDouble(yaml, "tinka.ender_drive_pool_ratio", 1.00), 0.0, 1.0);
        this.tinkaMarketTaxPoolRatio = clamp(readNonNegativeDouble(yaml, "tinka.market_tax_pool_ratio", 1.00), 0.0, 1.0);
        this.tinkaServicesPoolRatio = clamp(readNonNegativeDouble(yaml, "tinka.services_pool_ratio", 1.00), 0.0, 1.0);
        this.tinkaClaimWindowHours = Math.max(1L, readInt(yaml, "tinka.claim_window_hours", 72));
        this.tinkaMaxRolloverWeeks = Math.max(1, readInt(yaml, "tinka.max_rollover_weeks", 1));

        // Genética Botánica
        this.botanyEnabled = readBoolean(yaml, "botany.enabled", true);
        this.botanyTraderEmeraldCost = Math.max(1, readInt(yaml, "botany.trader_emerald_cost", 14));
        this.botanyTraderEmeraldMin = Math.max(1, readInt(yaml, "botany.trader_emerald_min", 12));
        this.botanyTraderEmeraldMax = Math.max(this.botanyTraderEmeraldMin, readInt(yaml, "botany.trader_emerald_max", 16));
        this.botanyTraderMaxUses = Math.max(1, readInt(yaml, "botany.trader_max_uses", 2));
        this.botanyTraderMinOffers = Math.max(1, readInt(yaml, "botany.trader_min_offers", 1));
        this.botanyTraderMaxOffers = Math.max(this.botanyTraderMinOffers, readInt(yaml, "botany.trader_max_offers", 3));
        String rawBonemealMode = yaml.getString("botany.bonemeal_mode", "BLOCK");
        this.botanyBonemealMode = "CORRUPT".equalsIgnoreCase(rawBonemealMode != null ? rawBonemealMode.trim() : "")
            ? "CORRUPT"
            : "BLOCK";
        this.botanyMaxSurgeriesPerSeed = Math.max(1, Math.min(3, readInt(yaml, "botany.max_surgeries_per_seed", 3)));
        this.botanySlotsBase = Math.max(0, readInt(yaml, "botany.slots_base", 0));
        this.botanySlotsPerLevel = Math.max(0, readInt(yaml, "botany.slots_per_level", 2));
        this.botanyLevel10BonusSlots = Math.max(0, readInt(yaml, "botany.level_10_bonus_slots", 5));
        this.botanyMaxActiveCropsCap = Math.max(1, readInt(yaml, "botany.max_active_crops_cap", 25));
        this.botanyMinLevelForLab = Math.max(1, readInt(yaml, "botany.min_level_for_lab", 1));
        this.botanyToleranceSeconds = Math.max(0, readInt(yaml, "botany.tolerance_seconds", 240));
        this.botanyDryingSeconds = Math.max(1, Math.min(600, readInt(yaml, "botany.drying_seconds", 15)));
        this.botanyWateringCanMaxCharges = Math.max(1, Math.min(50, readInt(yaml, "botany.watering_can_max_charges", 5)));
        this.botanyComposterItemsPerFill = Math.max(1, Math.min(32, readInt(yaml, "botany.composter_items_per_fill", 5)));
        this.botanyComposterAmethystOutput = Math.max(1, Math.min(16, readInt(yaml, "botany.composter_amethyst_output", 2)));
        this.botanyAddictionPuffsPerJoint = Math.max(1, Math.min(10, readInt(yaml, "botany.addiction_puffs_per_joint", 3)));
        this.botanyAddictionJointsThreshold = Math.max(1, Math.min(50, readInt(yaml, "botany.addiction_joints_threshold", 4)));
        this.botanyAddictionInstakillJointsThreshold = Math.max(
            this.botanyAddictionJointsThreshold,
            Math.min(100, readInt(yaml, "botany.addiction_instakill_joints_threshold", 7))
        );
        this.botanyAddictionInstakillChance = clamp(readNonNegativeDouble(yaml, "botany.addiction_instakill_chance", 0.10), 0.0, 1.0);
        this.botanyAddictionCureSeconds = Math.max(10, Math.min(7200, readInt(yaml, "botany.addiction_cure_seconds", 480)));
        this.botanyAddictionWithdrawalGraceSeconds = Math.max(0, Math.min(1800, readInt(yaml, "botany.addiction_withdrawal_grace_seconds", 60)));
        this.botanyAddictionWithdrawalIntervalSeconds = Math.max(1, Math.min(300, readInt(yaml, "botany.addiction_withdrawal_interval_seconds", 15)));
        this.botanyAddictionWithdrawalDamage = clamp(readNonNegativeDouble(yaml, "botany.addiction_withdrawal_damage", 1.0), 0.0, 10.0);
        this.botanyAddictionDeathCureChance = clamp(readNonNegativeDouble(yaml, "botany.addiction_death_cure_chance", 0.40), 0.0, 1.0);
        this.botanyConsecutiveCrashPenaltyPerStack = clamp(readNonNegativeDouble(yaml, "botany.consecutive_crash_penalty_per_stack", 0.15), 0.0, 2.0);
        this.botanyUntouchableAllowedInPvp = readBoolean(yaml, "botany.untouchable_allowed_in_pvp", false);
        this.botanyFastPoisonLethalWither = readBoolean(yaml, "botany.fast_poison_lethal_wither", false);
        this.botanyAcuteSorocheIgnoresCoca = readBoolean(yaml, "botany.acute_soroche_ignores_coca", true);
        this.botanyPvpCritFuryMultiplier = clamp(readNonNegativeDouble(yaml, "botany.pvp_crit_fury_multiplier", 0.50), 0.0, 1.0);
        this.botanyWildMutationChance = clamp(readNonNegativeDouble(yaml, "botany.wild_mutation_chance", 0.05), 0.0, 1.0);
        this.botanyGrowthMinutesTier1 = Math.max(1, readInt(yaml, "botany.growth_minutes.tier1", 20));
        this.botanyGrowthMinutesTier2 = Math.max(1, readInt(yaml, "botany.growth_minutes.tier2", 20));
        this.botanyGrowthMinutesTier3 = Math.max(1, readInt(yaml, "botany.growth_minutes.tier3", 20));
        this.botanyJointMaxPuffs = Math.max(1, Math.min(10, readInt(yaml, "botany.joint_max_puffs", 3)));
        this.botanyJointPassiveSmokeEnabled = readBoolean(yaml, "botany.joint_passive_smoke_enabled", true);

        EnumMap<BotanyCatalyst.Surgery, Double> nextSurgeryCosts = new EnumMap<>(defaultBotanySurgeryCosts());
        for (BotanyCatalyst.Surgery cat : BotanyCatalyst.Surgery.values()) {
            String key = "botany.surgery_costs_soles." + cat.name().toLowerCase(Locale.ROOT);
            nextSurgeryCosts.put(cat, readNonNegativeDouble(yaml, key, cat.defaultCostSoles()));
        }
        this.botanySurgeryCosts = Collections.unmodifiableMap(nextSurgeryCosts);

        EnumMap<BotanyCatalyst.Cross, Double> nextCrossCosts = new EnumMap<>(defaultBotanyCrossCosts());
        for (BotanyCatalyst.Cross cat : BotanyCatalyst.Cross.values()) {
            String key = "botany.cross_costs_soles." + cat.name().toLowerCase(Locale.ROOT);
            if (!yaml.contains(key) && cat == BotanyCatalyst.Cross.OSMIUM && yaml.contains("botany.cross_costs_soles.osmio")) {
                key = "botany.cross_costs_soles.osmio";
            }
            nextCrossCosts.put(cat, readNonNegativeDouble(yaml, key, cat.defaultCostSoles()));
        }
        this.botanyCrossCosts = Collections.unmodifiableMap(nextCrossCosts);

        EnumMap<BotanyEffect, int[]> defaults = new EnumMap<>(defaultBotanyEffectDurations());
        EnumMap<BotanyEffect, int[]> nextDurations = new EnumMap<>(BotanyEffect.class);
        for (BotanyEffect eff : BotanyEffect.values()) {
            String section = eff.isPositive() ? "botany.positive_durations_seconds." : "botany.negative_durations_seconds.";
            String path = section + eff.name().toLowerCase(Locale.ROOT);
            int[] defArr = defaults.get(eff);
            nextDurations.put(eff, readDurationTriple(yaml, path, defArr));
        }
        this.botanyEffectDurationsSeconds = Collections.unmodifiableMap(nextDurations);

        // ---- Expansión de Pesca ----
        this.fishingInfernalBaseCost = readPositiveDouble(yaml, "fishing.infernal_level_base_cost", 40000.0);
        this.fishingInfernalDiscountRare = Math.max(0.0, Math.min(0.50, readNonNegativeDouble(yaml, "fishing.infernal_discount_rare", 0.10)));
        this.fishingInfernalDiscountEpic = Math.max(0.0, Math.min(0.50, readNonNegativeDouble(yaml, "fishing.infernal_discount_epic", 0.15)));
        this.fishingInfernalDiscountLegendary = Math.max(0.0, Math.min(0.50, readNonNegativeDouble(yaml, "fishing.infernal_discount_legendary", 0.25)));
        this.fishingCustomChanceOverworld = Math.max(0.0, Math.min(1.0, readNonNegativeDouble(yaml, "fishing.custom_fish_chance_overworld", 0.38)));
        this.fishingCustomChanceNether = Math.max(0.0, Math.min(1.0, readNonNegativeDouble(yaml, "fishing.custom_fish_chance_nether", 0.38)));
        this.fishingCustomChanceRinconada = Math.max(0.0, Math.min(1.0, readNonNegativeDouble(yaml, "fishing.custom_fish_chance_rinconada", 0.36)));
        this.fishingNetherCookedChance = Math.max(0.0, Math.min(1.0, readNonNegativeDouble(yaml, "fishing.nether_cooked_fish_chance", 0.22)));
        this.fishingNetherScrapBaseChance = Math.max(0.0, Math.min(0.25, readNonNegativeDouble(yaml, "fishing.nether_scrap_base_chance", 0.012)));
        this.fishingNetherScrapMaxChance = Math.max(this.fishingNetherScrapBaseChance, Math.min(0.25, readNonNegativeDouble(yaml, "fishing.nether_scrap_max_chance", 0.022)));
        this.fishingRinconadaBookBaseChance = Math.max(0.0, Math.min(0.50, readNonNegativeDouble(yaml, "fishing.rinconada_book_base_chance", 0.10)));
        this.fishingRinconadaOverchargedBaseChance = Math.max(0.0, Math.min(0.10, readNonNegativeDouble(yaml, "fishing.rinconada_overcharged_base_chance", 0.006)));
        this.fishingRinconadaOverchargedMaxChance = Math.max(this.fishingRinconadaOverchargedBaseChance, Math.min(0.10, readNonNegativeDouble(yaml, "fishing.rinconada_overcharged_max_chance", 0.015)));
        this.fishingLavaMinWaitTicks = Math.max(20, readInt(yaml, "fishing.lava_min_wait_ticks", 100));
        this.fishingLavaMaxWaitTicks = Math.max(this.fishingLavaMinWaitTicks, readInt(yaml, "fishing.lava_max_wait_ticks", 360));
        this.fishingLavaBiteWindowTicks = Math.max(15, readInt(yaml, "fishing.lava_bite_window_ticks", 40));

        List<Double> fishCapsRaw = yaml.getDoubleList("fishing.fish_shop_daily_caps");
        if (fishCapsRaw.size() >= 12) {
            double[] caps = new double[12];
            for (int i = 0; i < 12; i++) {
                double v = fishCapsRaw.get(i);
                caps[i] = (Double.isFinite(v) && v > 0.0) ? v : FishingMath.DEFAULT_FISH_SHOP_DAILY_CAPS[i];
            }
            this.fishingShopDailyCaps = caps;
        } else {
            this.fishingShopDailyCaps = FishingMath.DEFAULT_FISH_SHOP_DAILY_CAPS.clone();
        }

        // ---- Mesa de Desencanto Arcano ----
        ArcaneDisenchantMath.PricingConfig adDef = ArcaneDisenchantMath.PricingConfig.defaults();
        this.arcaneRemoveBaseSoles = readNonNegativeDouble(yaml, "arcane_disenchant.remove_base_soles", adDef.removeBaseSoles());
        this.arcaneRemovePerLevelSoles = readNonNegativeDouble(yaml, "arcane_disenchant.remove_per_level_soles", adDef.removePerLevelSoles());
        this.arcaneRemoveCurseSoles = readNonNegativeDouble(yaml, "arcane_disenchant.remove_curse_soles", adDef.removeCurseSoles());
        this.arcaneExtractStandardBaseSoles = readNonNegativeDouble(yaml, "arcane_disenchant.extract_standard_base_soles", adDef.extractStandardBaseSoles());
        this.arcaneExtractStandardPerLevelSoles = readNonNegativeDouble(yaml, "arcane_disenchant.extract_standard_per_level_soles", adDef.extractStandardPerLevelSoles());
        this.arcaneExtractSurgicalBaseSoles = readNonNegativeDouble(yaml, "arcane_disenchant.extract_surgical_base_soles", adDef.extractSurgicalBaseSoles());
        this.arcaneExtractSurgicalPerLevelSoles = readNonNegativeDouble(yaml, "arcane_disenchant.extract_surgical_per_level_soles", adDef.extractSurgicalPerLevelSoles());
        this.arcaneTreasureMultiplier = readPositiveDouble(yaml, "arcane_disenchant.treasure_multiplier", adDef.treasureMultiplier());
        this.arcaneOverchargedMultiplier = readPositiveDouble(yaml, "arcane_disenchant.overcharged_multiplier", adDef.overchargedMultiplier());
        this.arcaneJobDiscountPerLevel = clamp(readNonNegativeDouble(yaml, "arcane_disenchant.job_discount_per_level", adDef.jobDiscountPerLevel()), 0.0, 0.25);
        this.arcaneJobDiscountMax = clamp(readNonNegativeDouble(yaml, "arcane_disenchant.job_discount_max", adDef.jobDiscountMax()), 0.0, 0.75);
        this.arcaneAnvilFeeSoles = readNonNegativeDouble(yaml, "arcane_disenchant.arcane_anvil_fee_soles", adDef.arcaneAnvilFeeSoles());
    }

    private int[] readDurationTriple(YamlConfiguration yaml, String path, int[] fallback) {
        if (!yaml.contains(path)) {
            return fallback.clone();
        }
        List<Integer> list = yaml.getIntegerList(path);
        if (list.size() < 3) {
            logger.warning("[EconomyConfig] Duraciones inválidas en '" + path + "', usando defaults");
            return fallback.clone();
        }
        return new int[]{
            Math.max(1, list.get(0)),
            Math.max(1, list.get(1)),
            Math.max(1, list.get(2))
        };
    }

    private static Map<BotanyCatalyst.Surgery, Double> defaultBotanySurgeryCosts() {
        EnumMap<BotanyCatalyst.Surgery, Double> map = new EnumMap<>(BotanyCatalyst.Surgery.class);
        for (BotanyCatalyst.Surgery cat : BotanyCatalyst.Surgery.values()) {
            map.put(cat, cat.defaultCostSoles());
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<BotanyCatalyst.Cross, Double> defaultBotanyCrossCosts() {
        EnumMap<BotanyCatalyst.Cross, Double> map = new EnumMap<>(BotanyCatalyst.Cross.class);
        for (BotanyCatalyst.Cross cat : BotanyCatalyst.Cross.values()) {
            map.put(cat, cat.defaultCostSoles());
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<BotanyEffect, int[]> defaultBotanyEffectDurations() {
        EnumMap<BotanyEffect, int[]> map = new EnumMap<>(BotanyEffect.class);
        map.put(BotanyEffect.FISHER_LUCK, new int[]{63, 75, 88});
        map.put(BotanyEffect.FLOATY, new int[]{50, 63, 75});
        map.put(BotanyEffect.HOT_HANDS, new int[]{45, 55, 63});
        map.put(BotanyEffect.XP_SURGE, new int[]{38, 45, 55});
        map.put(BotanyEffect.MEGA_FORTUNE, new int[]{38, 45, 50});
        map.put(BotanyEffect.MEGA_LOOTING, new int[]{38, 45, 50});
        map.put(BotanyEffect.BLOOD_THIRST, new int[]{30, 38, 45});
        map.put(BotanyEffect.MANA_OVERFLOW, new int[]{25, 30, 38});
        map.put(BotanyEffect.CRIT_FURY, new int[]{20, 25, 30});
        map.put(BotanyEffect.UNTOUCHABLE, new int[]{10, 15, 20});
        map.put(BotanyEffect.CLASSIC_MUNCHIES, new int[]{25, 30, 35});
        map.put(BotanyEffect.PARANOIA, new int[]{20, 25, 30});
        map.put(BotanyEffect.EMPTY_STOMACH, new int[]{20, 20, 20});
        map.put(BotanyEffect.LEAD_BODY, new int[]{20, 25, 30});
        map.put(BotanyEffect.MANA_BLACKOUT, new int[]{25, 30, 35});
        map.put(BotanyEffect.FAST_POISON, new int[]{12, 15, 18});
        map.put(BotanyEffect.GLASS_BONES, new int[]{15, 20, 25});
        map.put(BotanyEffect.ACUTE_SOROCHE, new int[]{15, 18, 20});
        return Collections.unmodifiableMap(map);
    }

    private List<RouletteLogic.PrizeSpec> parseRouletteBasePrizes(YamlConfiguration yaml, String path) {
        List<RouletteLogic.PrizeSpec> out = new ArrayList<>();
        List<Map<?, ?>> rawList = yaml.getMapList(path);
        for (Map<?, ?> row : rawList) {
            String key = asString(row.get("key"));
            String type = asString(row.get("type")).toUpperCase(Locale.ROOT);
            String itemId = asString(row.get("item_id"));
            int amount = asInt(row.get("amount"), 1);
            double solesBonus = asDouble(row.get("soles_bonus"), 0.0);
            double weight = asDouble(row.get("weight"), 0.0);
            String label = asString(row.get("label"));
            RouletteLogic.PrizeSpec spec = new RouletteLogic.PrizeSpec(key, type, itemId, amount, solesBonus, weight, label);
            if (!spec.isValid()) {
                logger.warning("[EconomyConfig] Premio base de ruleta inválido en " + path + ": " + row);
                continue;
            }
            out.add(spec);
        }
        return out;
    }

    private List<ShopManager.ShopEntry> parseShopEntries(
        YamlConfiguration yaml, String path, ShopManager.Branch branch, List<ShopManager.SellEntry> currentSellables
    ) {
        List<ShopManager.ShopEntry> out = new ArrayList<>();
        List<Map<?, ?>> rawList = yaml.getMapList(path);
        for (Map<?, ?> row : rawList) {
            String id = asString(row.get("id"));
            String name = asString(row.get("name"));
            int amount = asInt(row.get("amount"), 1);
            double price = asDouble(row.get("price"), -1.0);
            if (id.isBlank() || name.isBlank() || amount <= 0 || price < 0.0) {
                logger.warning("[EconomyConfig] Entrada inválida en " + path + ": " + row);
                continue;
            }
            if (branch == ShopManager.Branch.CONSTRUCCION) {
                if (!ShopManager.isAllowedConstructionItem(id)) {
                    logger.warning("[EconomyConfig] Bloque técnico/redstone prohibido en construcción (" + id + "), omitido.");
                    continue;
                }
                if (ShopManager.isSellableItemId(id, currentSellables)) {
                    logger.warning("[EconomyConfig] Ítem de construcción vendible en /vender (riesgo arbitraje: " + id + "), omitido.");
                    continue;
                }
            }
            out.add(new ShopManager.ShopEntry(id, name, branch, amount, price));
        }
        return out;
    }

    private List<ShopManager.SellEntry> parseSellEntries(YamlConfiguration yaml, String path) {
        List<ShopManager.SellEntry> out = new ArrayList<>();
        List<Map<?, ?>> rawList = yaml.getMapList(path);
        for (Map<?, ?> row : rawList) {
            String matRaw = asString(row.get("material"));
            String name = asString(row.get("name"));
            double price = asDouble(row.get("price"), -1.0);
            Material mat = matRaw.isBlank() ? null : Material.matchMaterial(matRaw.trim().toUpperCase(Locale.ROOT));
            if (mat == null || name.isBlank() || price < 0.0) {
                logger.warning("[EconomyConfig] Material o precio inválido en " + path + ": " + row);
                continue;
            }
            out.add(new ShopManager.SellEntry(mat, name, price));
        }
        return out;
    }

    private double fallbackDouble(String path, double def) {
        return fallbackConfig != null ? fallbackConfig.getDouble(path, def) : def;
    }

    private int fallbackInt(String path, int def) {
        return fallbackConfig != null ? fallbackConfig.getInt(path, def) : def;
    }

    private long fallbackLong(String path, long def) {
        return fallbackConfig != null ? fallbackConfig.getLong(path, def) : def;
    }

    private double readPositiveDouble(YamlConfiguration yaml, String path, double def) {
        if (!yaml.contains(path)) return def;
        Object raw = yaml.get(path);
        if (raw instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() > 0.0) {
            return n.doubleValue();
        }
        logger.warning("[EconomyConfig] Valor inválido en '" + path + "' (" + raw + "), usando " + def);
        return def;
    }

    private double readNonNegativeDouble(YamlConfiguration yaml, String path, double def) {
        if (!yaml.contains(path)) return def;
        Object raw = yaml.get(path);
        if (raw instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= 0.0) {
            return n.doubleValue();
        }
        logger.warning("[EconomyConfig] Valor inválido en '" + path + "' (" + raw + "), usando " + def);
        return def;
    }

    private int readInt(YamlConfiguration yaml, String path, int def) {
        if (!yaml.contains(path)) return def;
        Object raw = yaml.get(path);
        if (raw instanceof Number n) {
            return n.intValue();
        }
        logger.warning("[EconomyConfig] Entero inválido en '" + path + "' (" + raw + "), usando " + def);
        return def;
    }

    private long readLong(YamlConfiguration yaml, String path, long def) {
        if (!yaml.contains(path)) return def;
        Object raw = yaml.get(path);
        if (raw instanceof Number n) {
            return n.longValue();
        }
        logger.warning("[EconomyConfig] Entero largo inválido en '" + path + "' (" + raw + "), usando " + def);
        return def;
    }

    private boolean readBoolean(YamlConfiguration yaml, String path, boolean def) {
        if (!yaml.contains(path)) return def;
        Object raw = yaml.get(path);
        if (raw instanceof Boolean b) {
            return b;
        }
        logger.warning("[EconomyConfig] Booleano inválido en '" + path + "' (" + raw + "), usando " + def);
        return def;
    }

    private static String asString(Object obj) {
        return obj == null ? "" : String.valueOf(obj).trim();
    }

    private static int asInt(Object obj, int def) {
        if (obj instanceof Number n) return n.intValue();
        if (obj != null) {
            try {
                return Integer.parseInt(String.valueOf(obj).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private static double asDouble(Object obj, double def) {
        if (obj instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        if (obj != null) {
            try {
                double v = Double.parseDouble(String.valueOf(obj).trim());
                return Double.isFinite(v) ? v : def;
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    // ==================== GETTERS ====================

    public double confirmThreshold() { return confirmThreshold; }
    public double sellDailyCap() { return sellDailyCap; }
    public int dynamicStepItems() { return dynamicStepItems; }
    public double dynamicDropPerStep() { return dynamicDropPerStep; }
    public double dynamicFloor() { return dynamicFloor; }
    public double dynamicCeiling() { return dynamicCeiling; }
    public double dynamicRecoveryRate() { return dynamicRecoveryRate; }
    public int dynamicRecoveryHours() { return dynamicRecoveryHours; }
    public int dynamicRecoveryMaxCatchupCycles() { return dynamicRecoveryMaxCatchupCycles; }
    public List<ShopManager.ShopEntry> decoratives() { return decoratives; }
    public List<ShopManager.ShopEntry> construction() { return construction; }
    public List<ShopManager.SellEntry> sellables() { return sellables; }

    public double jobsBaseDailyCap() { return jobsBaseDailyCap; }
    public double jobsCapPerLevel() { return jobsCapPerLevel; }
    public double jobsMaxDailyCap() { return jobsMaxDailyCap; }
    public double jobsLevelCostMultiplier() { return jobsLevelCostMultiplier; }
    public double jobsSpawnerPayRatio() { return jobsSpawnerPayRatio; }
    public double jobsMoneyPctPerLevel() { return jobsMoneyPctPerLevel; }
    public double jobMoneyPctPerLevel(String jobId) {
        if (jobId == null) return jobsMoneyPctPerLevel;
        return jobMoneyPctPerLevelOverrides.getOrDefault(jobId, jobsMoneyPctPerLevel);
    }
    public double jobUnlockCost(String jobId, double def) {
        return jobUnlockCosts.getOrDefault(jobId, def);
    }

    public boolean blacksmithCommissionsEnabled() { return blacksmithCommissionsEnabled; }
    public int blacksmithCommissionsDailyCount() { return blacksmithCommissionsDailyCount; }
    public double blacksmithCommissionsMinReward() { return blacksmithCommissionsMinReward; }
    public double blacksmithCommissionsMaxReward() { return blacksmithCommissionsMaxReward; }
    public double blacksmithCommissionsRewardMultiplier() { return blacksmithCommissionsRewardMultiplier; }
    public double blacksmithCommissionsXpPer1000Soles() { return blacksmithCommissionsXpPer1000Soles; }
    public double blacksmithCommissionsMinDurabilityRatio() { return blacksmithCommissionsMinDurabilityRatio; }
    public boolean blacksmithCommissionsAllowEpicEffect() { return blacksmithCommissionsAllowEpicEffect; }

    public int botanyJointMaxPuffs() { return botanyJointMaxPuffs; }
    public boolean botanyJointPassiveSmokeEnabled() { return botanyJointPassiveSmokeEnabled; }

    public boolean jobsBlockSilkTouchOres() { return jobsBlockSilkTouchOres; }
    public boolean jobsBlockBonemealedCrops() { return jobsBlockBonemealedCrops; }
    public int hunterGrinderWindowSeconds() { return hunterGrinderWindowSeconds; }
    public double hunterGrinderRadius() { return hunterGrinderRadius; }
    public int hunterGrinderMaxKills() { return hunterGrinderMaxKills; }
    public int fisherAntiAfkMaxStatic() { return fisherAntiAfkMaxStatic; }
    public long blacksmithCraftCooldownSeconds() { return blacksmithCraftCooldownSeconds; }
    public int blacksmithMaxCraftsPerMinute() { return blacksmithMaxCraftsPerMinute; }

    public double minerStoneCommonPay() { return minerStoneCommonPay; }
    public double minerNetherQuartzPay() { return minerNetherQuartzPay; }
    public double minerCoalCopperPay() { return minerCoalCopperPay; }
    public double minerNetherGoldPay() { return minerNetherGoldPay; }
    public double minerIronRedstoneLapisPay() { return minerIronRedstoneLapisPay; }
    public double minerGoldPay() { return minerGoldPay; }
    public double minerDiamondEmeraldPay() { return minerDiamondEmeraldPay; }
    public double minerAncientDebrisPay() { return minerAncientDebrisPay; }
    public double minerCobaltPay() { return minerCobaltPay; }
    public double minerTitaniumPay() { return minerTitaniumPay; }
    public double minerTungstenPay() { return minerTungstenPay; }
    public double minerOsmiumPay() { return minerOsmiumPay; }
    public double minerIridiumPay() { return minerIridiumPay; }
    public double woodcutterLogPay() { return woodcutterLogPay; }
    public double farmerCropPay() { return farmerCropPay; }
    public double farmerNetherWartPay() { return farmerNetherWartPay; }
    public double hunterCommonMobPay() { return hunterCommonMobPay; }
    public double hunterGrinderMobPay() { return hunterGrinderMobPay; }
    public double hunterEliteMobPay() { return hunterEliteMobPay; }
    public double hunterRinconadaMobPay() { return hunterRinconadaMobPay; }
    public double hunterMiniBossPay() { return hunterMiniBossPay; }
    public double hunterMajorBossPay() { return hunterMajorBossPay; }
    public double fisherCatchPay() { return fisherCatchPay; }
    public double blacksmithVanillaCraftPay() { return blacksmithVanillaCraftPay; }
    public double blacksmithVanillaCraftXp() { return blacksmithVanillaCraftXp; }

    public double choroMinStealPct() { return choroMinStealPct; }
    public double choroMaxStealPct() { return choroMaxStealPct; }
    public double choroMinStealSoles() { return choroMinStealSoles; }
    public double choroMaxStealSoles() { return choroMaxStealSoles; }
    public long choroCooldownMinSeconds() { return choroCooldownMinSeconds; }
    public long choroCooldownMaxSeconds() { return choroCooldownMaxSeconds; }
    public double choroAlertBaseChance() { return choroAlertBaseChance; }
    public double choroAlertMinChance() { return choroAlertMinChance; }
    public long choroAlertSlownessSeconds() { return choroAlertSlownessSeconds; }
    public long choroAlertBountySeconds() { return choroAlertBountySeconds; }
    public double choroRepeatVictimDecay() { return choroRepeatVictimDecay; }
    public double choroRepeatVictimMinMultiplier() { return choroRepeatVictimMinMultiplier; }
    public double asesinoMinBountySoles() { return asesinoMinBountySoles; }
    public long asesinoVulnerabilitySeconds() { return asesinoVulnerabilitySeconds; }
    public double clandestineLevelCostMultiplier() { return clandestineLevelCostMultiplier; }
    public double bountyExpireRefundRatio() { return bountyExpireRefundRatio; }
    public double abuseBountyMaxPerStrike() { return abuseBountyMaxPerStrike; }
    public double abuseBountyMaxTotal() { return abuseBountyMaxTotal; }
    public double lawIllagerPay() { return lawIllagerPay; }
    public double lawRaidWinPay() { return lawRaidWinPay; }

    public double rankCost(int level) {
        if (level < 1 || level > rankCosts.length) return 0.0;
        return rankCosts[level - 1];
    }
    public double miningPassDiscountR2() { return miningPassDiscountR2; }

    public double claim10Price() { return claim10Price; }
    public double claim25Price() { return claim25Price; }
    public double claim50Price() { return claim50Price; }
    public int claim50OsmiumCost() { return claim50OsmiumCost; }

    public double mountPrice(String mountId, double def) {
        if ("llama".equals(mountId)) return llamaPrice;
        if ("condor".equals(mountId)) return condorPrice;
        return def;
    }

    public int mountMinRank(String mountId, int def) {
        if ("llama".equals(mountId)) return llamaMinRank;
        if ("condor".equals(mountId)) return condorMinRank;
        return def;
    }

    public double enderDriveCucardasFirstVisit() { return enderDriveCucardasFirstVisit; }
    public double enderDriveCucardasRepeat() { return enderDriveCucardasRepeat; }
    public double enderDriveSameWorldBase() { return enderDriveSameWorldBase; }
    public double enderDriveSameWorldPerBlock() { return enderDriveSameWorldPerBlock; }
    public double enderDriveSameWorldMax() { return enderDriveSameWorldMax; }
    public double enderDriveCrossWorld() { return enderDriveCrossWorld; }
    public double enderChestFee() { return enderChestFee; }
    public int enderChestFreeRank() { return enderChestFreeRank; }

    public double rinconadaMiningPass() { return rinconadaMiningPass; }
    public double mateDeCocaPrice() { return mateDeCocaPrice; }
    public double cucardasServiceCost() { return cucardasServiceCost; }
    public double cucardasHeartChance() { return cucardasHeartChance; }
    public double cucardasVenerealChance() { return cucardasVenerealChance; }
    public double graveTpCost() { return graveTpCost; }
    public double graveTpMinCost() { return graveTpMinCost; }
    public long graveTpCooldownMinutes() { return graveTpCooldownMinutes; }

    public double marketBaseTaxRate() { return marketBaseTaxRate; }
    public double marketLuxuryTaxRate() { return marketLuxuryTaxRate; }
    public double marketLuxuryThresholdSoles() { return marketLuxuryThresholdSoles; }
    public double marketMaxPriceSoles() { return marketMaxPriceSoles; }
    public long marketExpireHours() { return marketExpireHours; }
    public boolean marketAllowPartialFulfill() { return marketAllowPartialFulfill; }
    public int marketBaseMaxOrders() { return marketBaseMaxOrders; }
    public int marketExtraOrdersPerRank() { return marketExtraOrdersPerRank; }
    public int marketMinRankForRareOrders() { return marketMinRankForRareOrders; }
    public List<String> marketBlacklist() { return marketBlacklist; }

    public double rouletteMinBetSoles() { return rouletteMinBetSoles; }
    public double rouletteHouseFeeRate() { return rouletteHouseFeeRate; }
    public int rouletteMinParticipants() { return rouletteMinParticipants; }
    public List<RouletteLogic.PrizeSpec> rouletteBasePrizes() { return rouletteBasePrizes; }

    public double cosmeticParticlePrice(String id, double def) {
        if (id == null) return def;
        return cosmeticParticlePrices.getOrDefault(id.trim().toLowerCase(Locale.ROOT), def);
    }

    public int cosmeticParticleMinRank(String id, int def) {
        if (id == null) return def;
        return cosmeticParticleMinRanks.getOrDefault(id.trim().toLowerCase(Locale.ROOT), def);
    }

    public boolean tinkaEnabled() { return tinkaEnabled; }
    public String tinkaDrawDayOfWeek() { return tinkaDrawDayOfWeek; }
    public int tinkaDrawHour() { return tinkaDrawHour; }
    public int tinkaDrawMinute() { return tinkaDrawMinute; }
    public int tinkaTicketCloseMinutesBefore() { return tinkaTicketCloseMinutesBefore; }
    public double tinkaMinPoolToDraw() { return tinkaMinPoolToDraw; }
    public int tinkaMinEligibleOnline() { return tinkaMinEligibleOnline; }
    public int tinkaWinnersCount() { return tinkaWinnersCount; }
    public double tinkaWinnerShareRatio() { return tinkaWinnerShareRatio; }
    public double tinkaMaxPayoutPerWinner() { return tinkaMaxPayoutPerWinner; }
    public double tinkaMinWeeklyContribution() { return tinkaMinWeeklyContribution; }
    public double tinkaExtraTicketPrice() { return tinkaExtraTicketPrice; }
    public double tinkaExtraTicketPoolRatio() { return tinkaExtraTicketPoolRatio; }
    public double tinkaExtraTicketWeight() { return tinkaExtraTicketWeight; }
    public int tinkaMaxExtraTickets() { return tinkaMaxExtraTickets; }
    public double tinkaEnderDrivePoolRatio() { return tinkaEnderDrivePoolRatio; }
    public double tinkaMarketTaxPoolRatio() { return tinkaMarketTaxPoolRatio; }
    public double tinkaServicesPoolRatio() { return tinkaServicesPoolRatio; }
    public long tinkaClaimWindowHours() { return tinkaClaimWindowHours; }
    public int tinkaMaxRolloverWeeks() { return tinkaMaxRolloverWeeks; }

    public boolean botanyEnabled() { return botanyEnabled; }
    public int botanyTraderEmeraldCost() { return botanyTraderEmeraldCost; }
    public int botanyTraderEmeraldMin() { return botanyTraderEmeraldMin; }
    public int botanyTraderEmeraldMax() { return botanyTraderEmeraldMax; }
    public int botanyTraderMaxUses() { return botanyTraderMaxUses; }
    public int botanyTraderMinOffers() { return botanyTraderMinOffers; }
    public int botanyTraderMaxOffers() { return botanyTraderMaxOffers; }
    public String botanyBonemealMode() { return botanyBonemealMode; }
    public int botanyMaxSurgeriesPerSeed() { return botanyMaxSurgeriesPerSeed; }
    public int botanySlotsBase() { return botanySlotsBase; }
    public int botanySlotsPerLevel() { return botanySlotsPerLevel; }
    public int botanyLevel10BonusSlots() { return botanyLevel10BonusSlots; }
    public int botanyMaxActiveCropsCap() { return botanyMaxActiveCropsCap; }
    public int botanyMinLevelForLab() { return botanyMinLevelForLab; }
    public int botanyToleranceSeconds() { return botanyToleranceSeconds; }
    public int botanyDryingSeconds() { return botanyDryingSeconds; }
    public int botanyWateringCanMaxCharges() { return botanyWateringCanMaxCharges; }
    public int botanyComposterItemsPerFill() { return botanyComposterItemsPerFill; }
    public int botanyComposterAmethystOutput() { return botanyComposterAmethystOutput; }
    public int botanyAddictionPuffsPerJoint() { return botanyAddictionPuffsPerJoint; }
    public int botanyAddictionJointsThreshold() { return botanyAddictionJointsThreshold; }
    public int botanyAddictionInstakillJointsThreshold() { return botanyAddictionInstakillJointsThreshold; }
    public double botanyAddictionInstakillChance() { return botanyAddictionInstakillChance; }
    public int botanyAddictionCureSeconds() { return botanyAddictionCureSeconds; }
    public int botanyAddictionWithdrawalGraceSeconds() { return botanyAddictionWithdrawalGraceSeconds; }
    public int botanyAddictionWithdrawalIntervalSeconds() { return botanyAddictionWithdrawalIntervalSeconds; }
    public double botanyAddictionWithdrawalDamage() { return botanyAddictionWithdrawalDamage; }
    public double botanyAddictionDeathCureChance() { return botanyAddictionDeathCureChance; }
    public double botanyConsecutiveCrashPenaltyPerStack() { return botanyConsecutiveCrashPenaltyPerStack; }
    public boolean botanyUntouchableAllowedInPvp() { return botanyUntouchableAllowedInPvp; }
    public boolean botanyFastPoisonLethalWither() { return botanyFastPoisonLethalWither; }
    public boolean botanyAcuteSorocheIgnoresCoca() { return botanyAcuteSorocheIgnoresCoca; }
    public double botanyPvpCritFuryMultiplier() { return botanyPvpCritFuryMultiplier; }
    public double botanyWildMutationChance() { return botanyWildMutationChance; }
    public int botanyGrowthMinutesTier1() { return botanyGrowthMinutesTier1; }
    public int botanyGrowthMinutesTier2() { return botanyGrowthMinutesTier2; }
    public int botanyGrowthMinutesTier3() { return botanyGrowthMinutesTier3; }

    public double botanySurgeryCost(BotanyCatalyst.Surgery catalyst) {
        if (catalyst == null) return 0.0;
        return botanySurgeryCosts.getOrDefault(catalyst, catalyst.defaultCostSoles());
    }

    public double botanyCrossCost(BotanyCatalyst.Cross catalyst) {
        if (catalyst == null) return 0.0;
        return botanyCrossCosts.getOrDefault(catalyst, catalyst.defaultCostSoles());
    }

    public int botanyEffectDurationSeconds(BotanyEffect effect, int level) {
        if (effect == null) return 15;
        int[] arr = botanyEffectDurationsSeconds.get(effect);
        if (arr == null || arr.length < 3) return 15;
        int idx = Math.max(0, Math.min(2, level - 1));
        return arr[idx];
    }

    public double fishingInfernalBaseCost() { return fishingInfernalBaseCost; }
    public double fishingInfernalDiscountRare() { return fishingInfernalDiscountRare; }
    public double fishingInfernalDiscountEpic() { return fishingInfernalDiscountEpic; }
    public double fishingInfernalDiscountLegendary() { return fishingInfernalDiscountLegendary; }
    public double fishingCustomChanceOverworld() { return fishingCustomChanceOverworld; }
    public double fishingCustomChanceNether() { return fishingCustomChanceNether; }
    public double fishingCustomChanceRinconada() { return fishingCustomChanceRinconada; }
    public double fishingNetherCookedChance() { return fishingNetherCookedChance; }
    public double fishingNetherScrapBaseChance() { return fishingNetherScrapBaseChance; }
    public double fishingNetherScrapMaxChance() { return fishingNetherScrapMaxChance; }
    public double fishingRinconadaBookBaseChance() { return fishingRinconadaBookBaseChance; }
    public double fishingRinconadaOverchargedBaseChance() { return fishingRinconadaOverchargedBaseChance; }
    public double fishingRinconadaOverchargedMaxChance() { return fishingRinconadaOverchargedMaxChance; }
    public double[] fishingShopDailyCaps() { return fishingShopDailyCaps.clone(); }
    public int fishingLavaMinWaitTicks() { return fishingLavaMinWaitTicks; }
    public int fishingLavaMaxWaitTicks() { return fishingLavaMaxWaitTicks; }
    public int fishingLavaBiteWindowTicks() { return fishingLavaBiteWindowTicks; }

    public ArcaneDisenchantMath.PricingConfig arcaneDisenchantPricing() {
        return new ArcaneDisenchantMath.PricingConfig(
            arcaneRemoveBaseSoles,
            arcaneRemovePerLevelSoles,
            arcaneRemoveCurseSoles,
            arcaneExtractStandardBaseSoles,
            arcaneExtractStandardPerLevelSoles,
            arcaneExtractSurgicalBaseSoles,
            arcaneExtractSurgicalPerLevelSoles,
            arcaneTreasureMultiplier,
            arcaneOverchargedMultiplier,
            arcaneJobDiscountPerLevel,
            arcaneJobDiscountMax,
            arcaneAnvilFeeSoles
        );
    }
}
