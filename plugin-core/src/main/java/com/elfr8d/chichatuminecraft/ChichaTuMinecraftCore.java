package com.elfr8d.chichatuminecraft;

import com.elfr8d.chichatuminecraft.boss.BossCombatManager;
import com.elfr8d.chichatuminecraft.boss.BossSpawnManager;
import com.elfr8d.chichatuminecraft.boss.HunterBossSummonManager;
import com.elfr8d.chichatuminecraft.boss.RinconadaMobManager;
import com.elfr8d.chichatuminecraft.botany.BotanyConsumeManager;
import com.elfr8d.chichatuminecraft.botany.BotanyCropManager;
import com.elfr8d.chichatuminecraft.botany.BotanyDryingManager;
import com.elfr8d.chichatuminecraft.botany.BotanyGuiManager;
import com.elfr8d.chichatuminecraft.botany.BotanyJointManager;
import com.elfr8d.chichatuminecraft.botany.BotanyService;
import com.elfr8d.chichatuminecraft.botany.BotanyStationManager;
import com.elfr8d.chichatuminecraft.botany.WanderingTraderListener;
import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.combat.ConsumableListener;
import com.elfr8d.chichatuminecraft.combat.ManaManager;
import com.elfr8d.chichatuminecraft.combat.MukiOreScannerManager;
import com.elfr8d.chichatuminecraft.combat.PvpAbuseManager;
import com.elfr8d.chichatuminecraft.combat.PvpDuelManager;
import com.elfr8d.chichatuminecraft.economy.LawEnforcementManager;
import com.elfr8d.chichatuminecraft.combat.WeaponAbilityListener;
import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository;
import com.elfr8d.chichatuminecraft.db.MarketRepository;
import com.elfr8d.chichatuminecraft.db.OrbitalDisplayRepository;
import com.elfr8d.chichatuminecraft.economy.ClaimManager;
import com.elfr8d.chichatuminecraft.economy.ClandestineJobManager;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import com.elfr8d.chichatuminecraft.economy.GraveManager;
import com.elfr8d.chichatuminecraft.economy.HumorEventsListener;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.JobPerksManager;
import com.elfr8d.chichatuminecraft.economy.MarketCatalogIndex;
import com.elfr8d.chichatuminecraft.economy.MarketManager;
import com.elfr8d.chichatuminecraft.economy.MinerTradeManager;
import com.elfr8d.chichatuminecraft.economy.RankManager;
import com.elfr8d.chichatuminecraft.economy.ShopManager;
import com.elfr8d.chichatuminecraft.economy.TinkaManager;
import com.elfr8d.chichatuminecraft.economy.WoodcutterCommissionManager;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantGuiManager;
import com.elfr8d.chichatuminecraft.enchanting.UnlimitedAnvilListener;
import com.elfr8d.chichatuminecraft.fishing.FishingManager;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimService;
import com.elfr8d.chichatuminecraft.forging.BlacksmithCommissionManager;
import com.elfr8d.chichatuminecraft.forging.ExpandedShulkerManager;
import com.elfr8d.chichatuminecraft.forging.ForgeCraftGuardListener;
import com.elfr8d.chichatuminecraft.forging.ForgeEffectListener;
import com.elfr8d.chichatuminecraft.forging.ForgeGuiManager;
import com.elfr8d.chichatuminecraft.forging.ForgeService;
import com.elfr8d.chichatuminecraft.forging.ForgeTier;
import com.elfr8d.chichatuminecraft.phone.PhoneGuiManager;
import com.elfr8d.chichatuminecraft.phone.PhoneManager;
import com.elfr8d.chichatuminecraft.phone.PhonePacketMaskManager;
import com.elfr8d.chichatuminecraft.phone.WhasacraftSessionManager;
import com.elfr8d.chichatuminecraft.roulette.OverchargedAnvilListener;
import com.elfr8d.chichatuminecraft.roulette.RouletteGui;
import com.elfr8d.chichatuminecraft.roulette.RouletteManager;
import com.elfr8d.chichatuminecraft.sorcery.runtime.SorceryService;
import com.elfr8d.chichatuminecraft.staff.StaffPermissionRules;
import com.elfr8d.chichatuminecraft.staff.StaffSecurityListener;
import com.elfr8d.chichatuminecraft.ui.AnnouncementManager;
import com.elfr8d.chichatuminecraft.ui.ChatAndTabManager;
import com.elfr8d.chichatuminecraft.ui.CosmeticManager;
import com.elfr8d.chichatuminecraft.ui.GuiManager;
import com.elfr8d.chichatuminecraft.ui.HudBridge;
import com.elfr8d.chichatuminecraft.ui.LeaderboardManager;
import com.elfr8d.chichatuminecraft.ui.MarketGuiManager;
import com.elfr8d.chichatuminecraft.ui.ScoreboardManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.EconomyBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TeamBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.elfr8d.chichatuminecraft.util.WorldGuardBridge;
import com.elfr8d.chichatuminecraft.web.WebGuideManager;
import com.elfr8d.chichatuminecraft.world.CirionTorchManager;
import com.elfr8d.chichatuminecraft.world.CucardasManager;
import com.elfr8d.chichatuminecraft.world.NeonSignManager;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayManager;
import com.elfr8d.chichatuminecraft.world.ExpansionMobManager;
import com.elfr8d.chichatuminecraft.world.MountManager;
import com.elfr8d.chichatuminecraft.world.PeruvianFaunaManager;
import com.elfr8d.chichatuminecraft.world.PeruvianFaunaSpecies;
import com.elfr8d.chichatuminecraft.world.NickWhitelistManager;
import com.elfr8d.chichatuminecraft.world.NpcGuideManager;
import com.elfr8d.chichatuminecraft.world.RinconadaResetManager;
import com.elfr8d.chichatuminecraft.world.SorocheManager;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Main entrypoint for ChichaTuMinecraftCore (Paper 26.3 · Java 25).
 */
public final class ChichaTuMinecraftCore extends JavaPlugin implements Listener {

    private static ChichaTuMinecraftCore instance;

    private DatabaseManager database;
    private EconomyConfig economyConfig;
    private NickWhitelistManager nickWhitelistManager;
    private EconomyBridge economy;
    private TeamBridge teams;
    private WorldGuardBridge worldGuard;
    private ManaManager manaManager;
    private ConsumableListener consumableListener;
    private ArmorSetManager armorSetManager;
    private MukiOreScannerManager mukiOreScannerManager;
    private WeaponAbilityListener weaponAbilityListener;
    private ClaimManager claimManager;
    private RankManager rankManager;
    private JobManager jobManager;
    private JobPerksManager jobPerksManager;
    private MarketRepository marketRepository;
    private MarketCatalogIndex marketCatalogIndex;
    private MarketManager marketManager;
    private MarketGuiManager marketGuiManager;
    private TinkaManager tinkaManager;
    private ClandestineJobManager clandestineJobManager;
    private ShopManager shopManager;
    private GraveManager graveManager;
    private HumorEventsListener humorListener;
    private SorocheManager sorocheManager;
    private RinconadaResetManager rinconadaResetManager;
    private NpcGuideManager npcGuideManager;
    private CucardasManager cucardasManager;
    private BossSpawnManager bossSpawnManager;
    private BossCombatManager bossCombatManager;
    private RinconadaMobManager rinconadaMobManager;
    private HudBridge hudBridge;
    private GuiManager guiManager;
    private AnnouncementManager announcementManager;
    private ChatAndTabManager chatAndTabManager;
    private ScoreboardManager scoreboardManager;
    private LeaderboardManager leaderboardManager;
    private CosmeticManager cosmeticManager;
    private PhoneManager phoneManager;
    private PhoneGuiManager phoneGuiManager;
    private PhonePacketMaskManager phonePacketMask;
    private WhasacraftSessionManager whasacraftSessionManager;
    private ExpansionMobManager expansionMobManager;
    private PeruvianFaunaManager peruvianFaunaManager;
    private MountManager mountManager;
    private RouletteManager rouletteManager;
    private RouletteGui rouletteGui;
    private ForgeCraftGuardListener forgeCraftGuardListener;
    private ForgeService forgeService;
    private BlacksmithCommissionManager blacksmithCommissionManager;
    private ForgeGuiManager forgeGuiManager;
    private ForgeEffectListener forgeEffectListener;
    private ExpandedShulkerRepository expandedShulkerRepository;
    private ExpandedShulkerManager expandedShulkerManager;
    private ArmorTrimService armorTrimService;
    private OverchargedAnvilListener overchargedAnvilListener;
    private UnlimitedAnvilListener unlimitedAnvilListener;
    private ArcaneDisenchantGuiManager arcaneDisenchantGuiManager;
    private BotanyRepository botanyRepository;
    private WanderingTraderListener wanderingTraderListener;
    private BotanyCropManager botanyCropManager;
    private BotanyConsumeManager botanyConsumeManager;
    private BotanyDryingManager botanyDryingManager;
    private BotanyJointManager botanyJointManager;
    private BotanyService botanyService;
    private BotanyGuiManager botanyGuiManager;
    private BotanyStationManager botanyStationManager;
    private CirionTorchManager cirionTorchManager;
    private NeonSignManager neonSignManager;
    private OrbitalDisplayRepository orbitalDisplayRepository;
    private OrbitalDisplayManager orbitalDisplayManager;
    private WebGuideManager webGuideManager;
    private FishingManager fishingManager;
    private SorceryService sorceryService;
    private PvpDuelManager pvpDuelManager;
    private PvpAbuseManager pvpAbuseManager;
    private LawEnforcementManager lawEnforcementManager;
    private HunterBossSummonManager hunterBossSummonManager;
    private WoodcutterCommissionManager woodcutterCommissionManager;
    private MinerTradeManager minerTradeManager;
    private ZoneId serverZone;

    public static ChichaTuMinecraftCore get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.serverZone = ZoneId.of(getConfig().getString("timezone", "America/Lima"));
        this.economyConfig = new EconomyConfig(this);
        this.nickWhitelistManager = new NickWhitelistManager(this);
        this.database = new DatabaseManager(new File(getDataFolder(), "ctm.db"), getLogger());
        try {
            this.database.init();
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "No se pudo inicializar SQLite ctm.db — deshabilitando plugin", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.economy = new EconomyBridge();
        if (!this.economy.hook()) {
            getLogger().warning("VaultUnlocked/EssentialsX Economy aún no registrado; se reintentará bajo demanda.");
        }
        this.economy.setDebtHandler(new EconomyBridge.DebtHandler() {
            @Override
            public double getDebt(UUID uuid) {
                return database.getPlayerDebt(uuid);
            }

            @Override
            public double addDebt(UUID uuid, double delta) {
                return database.addPlayerDebt(uuid, delta);
            }

            @Override
            public double garnishDebt(UUID uuid, double amount) {
                return database.reducePlayerDebt(uuid, amount);
            }
        });
        this.teams = new TeamBridge();
        this.worldGuard = new WorldGuardBridge();

        this.manaManager = new ManaManager(this);
        this.manaManager.start();
        this.consumableListener = new ConsumableListener(this, manaManager);
        this.consumableListener.start();
        this.armorSetManager = new ArmorSetManager(this, manaManager);
        this.armorSetManager.start();
        this.mukiOreScannerManager = new MukiOreScannerManager(this);
        this.weaponAbilityListener = new WeaponAbilityListener(this, manaManager, armorSetManager, consumableListener, mukiOreScannerManager);

        this.claimManager = new ClaimManager(this);
        this.rankManager = new RankManager(this);
        this.jobManager = new JobManager(this);
        this.jobPerksManager = new JobPerksManager(this);
        this.jobPerksManager.start();
        this.marketRepository = new MarketRepository(this.database, getLogger());
        this.marketCatalogIndex = new MarketCatalogIndex(this);
        this.marketManager = new MarketManager(this, marketRepository, marketCatalogIndex);
        this.marketManager.start();
        this.marketGuiManager = new MarketGuiManager(this);
        this.tinkaManager = new TinkaManager(this);
        this.tinkaManager.start();
        Bukkit.getScheduler().runTaskLater(this, () -> marketCatalogIndex.rebuild(), 40L);
        this.shopManager = new ShopManager(this);
        this.shopManager.start();
        this.graveManager = new GraveManager(this);
        this.graveManager.start();
        this.humorListener = new HumorEventsListener();

        this.sorocheManager = new SorocheManager(this, armorSetManager, consumableListener);
        this.sorocheManager.start();
        this.rinconadaResetManager = new RinconadaResetManager(this);
        this.rinconadaResetManager.start();
        this.npcGuideManager = new NpcGuideManager(this);
        this.cucardasManager = new CucardasManager(this);
        this.cucardasManager.start();
        this.bossSpawnManager = new BossSpawnManager(this);
        this.bossCombatManager = new BossCombatManager(this, bossSpawnManager);
        this.bossSpawnManager.setCombatManager(bossCombatManager);
        this.bossCombatManager.start();
        this.rinconadaMobManager = new RinconadaMobManager(this);
        this.rinconadaMobManager.start();
        this.hudBridge = new HudBridge(this);
        this.hudBridge.register();
        this.guiManager = new GuiManager(this);
        this.announcementManager = new AnnouncementManager(this);
        this.announcementManager.start();
        this.chatAndTabManager = new ChatAndTabManager(this);
        this.chatAndTabManager.start();
        this.scoreboardManager = new ScoreboardManager(this);
        this.scoreboardManager.start();
        this.leaderboardManager = new LeaderboardManager(this);
        this.leaderboardManager.start();
        this.cosmeticManager = new CosmeticManager(this);
        this.cosmeticManager.start();
        this.phoneManager = new PhoneManager(this);
        this.phoneManager.start();
        this.phonePacketMask = new PhonePacketMaskManager(this);
        this.phonePacketMask.start();
        this.whasacraftSessionManager = new WhasacraftSessionManager(this);
        this.phoneGuiManager = new PhoneGuiManager(this);
        this.clandestineJobManager = new ClandestineJobManager(this);
        this.clandestineJobManager.start();
        this.expansionMobManager = new ExpansionMobManager(this);
        this.peruvianFaunaManager = new PeruvianFaunaManager(this);
        this.peruvianFaunaManager.start();
        this.mountManager = new MountManager(this);
        this.mountManager.start();
        this.rouletteGui = new RouletteGui(this);
        this.rouletteManager = new RouletteManager(this);
        this.rouletteManager.start();
        this.overchargedAnvilListener = new OverchargedAnvilListener();
        this.unlimitedAnvilListener = new UnlimitedAnvilListener(this);
        this.arcaneDisenchantGuiManager = new ArcaneDisenchantGuiManager(this, this.unlimitedAnvilListener);
        this.forgeCraftGuardListener = new ForgeCraftGuardListener();
        this.forgeService = new ForgeService(this);
        this.blacksmithCommissionManager = new BlacksmithCommissionManager(this);
        this.forgeGuiManager = new ForgeGuiManager(this, forgeService);
        this.forgeEffectListener = new ForgeEffectListener(this);
        this.expandedShulkerRepository = new ExpandedShulkerRepository(this.database, getLogger());
        this.expandedShulkerManager = new ExpandedShulkerManager(this, this.expandedShulkerRepository);
        this.expandedShulkerManager.start();
        this.armorTrimService = new ArmorTrimService(this);
        this.botanyRepository = new BotanyRepository(this.database, getLogger());
        this.wanderingTraderListener = new WanderingTraderListener(this);
        this.botanyCropManager = new BotanyCropManager(this, this.botanyRepository);
        this.botanyCropManager.start();
        this.botanyConsumeManager = new BotanyConsumeManager(this, this.botanyRepository);
        this.botanyConsumeManager.start();
        this.botanyDryingManager = new BotanyDryingManager(this);
        this.botanyDryingManager.start();
        this.botanyJointManager = new BotanyJointManager(this);
        this.botanyJointManager.start();
        this.botanyService = new BotanyService(this);
        this.botanyGuiManager = new BotanyGuiManager(this, this.botanyService);
        this.botanyStationManager = new BotanyStationManager(this);
        this.cirionTorchManager = new CirionTorchManager(this, this.botanyRepository);
        this.cirionTorchManager.start();
        this.neonSignManager = new NeonSignManager(this);
        this.orbitalDisplayRepository = new OrbitalDisplayRepository(this.database, getLogger());
        this.orbitalDisplayManager = new OrbitalDisplayManager(this, this.orbitalDisplayRepository);
        this.orbitalDisplayManager.start();
        this.webGuideManager = new WebGuideManager(this);
        this.webGuideManager.start();
        this.fishingManager = new FishingManager(this);
        this.fishingManager.start();
        this.sorceryService = new SorceryService(this);
        this.sorceryService.start();
        var hechizoCmd = getCommand("hechizo");
        if (hechizoCmd != null) {
            hechizoCmd.setTabCompleter(this.sorceryService);
        }
        this.pvpDuelManager = new PvpDuelManager(this);
        this.pvpDuelManager.start();
        this.pvpAbuseManager = new PvpAbuseManager(this);
        this.pvpAbuseManager.start();
        this.lawEnforcementManager = new LawEnforcementManager(this);
        this.lawEnforcementManager.start();
        var dueloCmd = getCommand("duelo");
        if (dueloCmd != null) {
            dueloCmd.setExecutor(this.pvpDuelManager);
            dueloCmd.setTabCompleter(this.pvpDuelManager);
        }
        var leyCmd = getCommand("ley");
        if (leyCmd != null) {
            leyCmd.setExecutor(this.lawEnforcementManager);
            leyCmd.setTabCompleter(this.lawEnforcementManager);
        }
        this.hunterBossSummonManager = new HunterBossSummonManager(this);
        this.hunterBossSummonManager.start();
        var cazadorCmd = getCommand("cazador");
        if (cazadorCmd != null) {
            cazadorCmd.setExecutor(this.hunterBossSummonManager);
            cazadorCmd.setTabCompleter(this.hunterBossSummonManager);
        }
        this.woodcutterCommissionManager = new WoodcutterCommissionManager(this);
        var lenadorCmd = getCommand("lenador");
        if (lenadorCmd != null) {
            lenadorCmd.setExecutor(this.woodcutterCommissionManager);
        }
        this.minerTradeManager = new MinerTradeManager(this);
        var mineroCmd = getCommand("minero");
        if (mineroCmd != null) {
            mineroCmd.setExecutor(this.minerTradeManager);
        }

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(this, this);
        pm.registerEvents(new StaffSecurityListener(this), this);
        pm.registerEvents(nickWhitelistManager, this);
        pm.registerEvents(consumableListener, this);
        pm.registerEvents(armorSetManager, this);
        pm.registerEvents(mukiOreScannerManager, this);
        pm.registerEvents(weaponAbilityListener, this);
        pm.registerEvents(pvpDuelManager, this);
        pm.registerEvents(pvpAbuseManager, this);
        pm.registerEvents(lawEnforcementManager, this);
        pm.registerEvents(hunterBossSummonManager, this);
        pm.registerEvents(woodcutterCommissionManager, this);
        pm.registerEvents(minerTradeManager, this);
        pm.registerEvents(claimManager, this);
        if (pm.isPluginEnabled("BetterTeams")) {
            pm.registerEvents(new com.elfr8d.chichatuminecraft.economy.BetterTeamsSyncListener(this), this);
        }
        pm.registerEvents(jobManager, this);
        pm.registerEvents(jobPerksManager, this);
        pm.registerEvents(marketManager, this);
        pm.registerEvents(tinkaManager, this);
        pm.registerEvents(marketGuiManager, this);
        pm.registerEvents(graveManager, this);
        pm.registerEvents(humorListener, this);
        pm.registerEvents(cucardasManager, this);
        pm.registerEvents(rinconadaResetManager, this);
        pm.registerEvents(bossSpawnManager, this);
        pm.registerEvents(bossCombatManager, this);
        pm.registerEvents(rinconadaMobManager, this);
        pm.registerEvents(guiManager, this);
        pm.registerEvents(chatAndTabManager, this);
        pm.registerEvents(scoreboardManager, this);
        pm.registerEvents(leaderboardManager, this);
        pm.registerEvents(cosmeticManager, this);
        pm.registerEvents(phoneManager, this);
        pm.registerEvents(phonePacketMask, this);
        pm.registerEvents(whasacraftSessionManager, this);
        pm.registerEvents(phoneGuiManager, this);
        pm.registerEvents(clandestineJobManager, this);
        pm.registerEvents(expansionMobManager, this);
        pm.registerEvents(peruvianFaunaManager, this);
        pm.registerEvents(mountManager, this);
        pm.registerEvents(rouletteGui, this);
        pm.registerEvents(overchargedAnvilListener, this);
        pm.registerEvents(unlimitedAnvilListener, this);
        pm.registerEvents(arcaneDisenchantGuiManager, this);
        pm.registerEvents(forgeCraftGuardListener, this);
        pm.registerEvents(forgeGuiManager, this);
        pm.registerEvents(forgeEffectListener, this);
        pm.registerEvents(expandedShulkerManager, this);
        pm.registerEvents(armorTrimService, this);
        pm.registerEvents(wanderingTraderListener, this);
        pm.registerEvents(botanyCropManager, this);
        pm.registerEvents(botanyConsumeManager, this);
        pm.registerEvents(botanyDryingManager, this);
        pm.registerEvents(botanyJointManager, this);
        pm.registerEvents(botanyGuiManager, this);
        pm.registerEvents(botanyStationManager, this);
        pm.registerEvents(cirionTorchManager, this);
        pm.registerEvents(neonSignManager, this);
        pm.registerEvents(orbitalDisplayManager, this);
        pm.registerEvents(fishingManager, this);
        if (npcGuideManager.isFancyNpcsReady()) {
            pm.registerEvents(npcGuideManager, this);
        }
        getLogger().info("ChichaTuMinecraftCore v" + getPluginMeta().getVersion() + " habilitado correctamente (SQLite ctm.db + Celular activos).");
    }

    @Override
    public void onDisable() {
        if (this.cosmeticManager != null) this.cosmeticManager.stop();
        if (this.announcementManager != null) this.announcementManager.stop();
        if (this.leaderboardManager != null) this.leaderboardManager.stop();
        if (this.scoreboardManager != null) this.scoreboardManager.stop();
        if (this.chatAndTabManager != null) this.chatAndTabManager.stop();
        if (this.phonePacketMask != null) this.phonePacketMask.stop();
        if (this.whasacraftSessionManager != null) this.whasacraftSessionManager.stop();
        if (this.phoneManager != null) this.phoneManager.stop();
        if (this.clandestineJobManager != null) this.clandestineJobManager.stop();
        if (this.peruvianFaunaManager != null) this.peruvianFaunaManager.stop();
        if (this.mountManager != null) this.mountManager.stop();
        if (this.rouletteManager != null) this.rouletteManager.stop();
        if (this.jobPerksManager != null) this.jobPerksManager.stop();
        if (this.tinkaManager != null) this.tinkaManager.stop();
        if (this.marketManager != null) this.marketManager.stop();
        if (this.shopManager != null) this.shopManager.stop();
        if (this.rinconadaMobManager != null) this.rinconadaMobManager.stop();
        if (this.bossCombatManager != null) this.bossCombatManager.stop();
        if (this.cucardasManager != null) this.cucardasManager.stop();
        if (this.rinconadaResetManager != null) this.rinconadaResetManager.stop();
        if (this.sorocheManager != null) this.sorocheManager.stop();
        if (this.graveManager != null) this.graveManager.stop();
        if (this.forgeEffectListener != null) this.forgeEffectListener.stop();
        if (this.expandedShulkerManager != null) this.expandedShulkerManager.stop();
        if (this.botanyGuiManager != null) this.botanyGuiManager.stop();
        if (this.arcaneDisenchantGuiManager != null) this.arcaneDisenchantGuiManager.shutdown();
        if (this.unlimitedAnvilListener != null) this.unlimitedAnvilListener.shutdown();
        if (this.cirionTorchManager != null) this.cirionTorchManager.stop();
        if (this.neonSignManager != null) this.neonSignManager.stop();
        if (this.orbitalDisplayManager != null) this.orbitalDisplayManager.stop();
        if (this.webGuideManager != null) this.webGuideManager.stop();
        if (this.fishingManager != null) this.fishingManager.stop();
        if (this.sorceryService != null) this.sorceryService.stop();
        if (this.pvpDuelManager != null) this.pvpDuelManager.stop();
        if (this.pvpAbuseManager != null) this.pvpAbuseManager.stop();
        if (this.lawEnforcementManager != null) this.lawEnforcementManager.stop();
        if (this.hunterBossSummonManager != null) this.hunterBossSummonManager.stop();
        if (this.botanyJointManager != null) this.botanyJointManager.stop();
        if (this.botanyDryingManager != null) this.botanyDryingManager.stop();
        if (this.botanyConsumeManager != null) this.botanyConsumeManager.stop();
        if (this.botanyCropManager != null) this.botanyCropManager.stop();
        if (this.mukiOreScannerManager != null) this.mukiOreScannerManager.stop();
        if (this.armorSetManager != null) this.armorSetManager.stop();
        if (this.consumableListener != null) this.consumableListener.stop();
        if (this.manaManager != null) this.manaManager.stop();
        if (this.database != null) {
            this.database.close();
        }
        getLogger().info("ChichaTuMinecraftCore deshabilitado limpiamente.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        database.ensurePlayer(p.getUniqueId(), p.getName());
        var prof = database.getPlayerProfile(p.getUniqueId());
        manaManager.initPlayer(p.getUniqueId(), prof.rankLevel());
        if (botanyConsumeManager != null) {
            botanyConsumeManager.onPlayerJoin(p);
        }
        for (DatabaseManager.OfflinePayoutRecord pay : database.claimOfflinePayouts(p.getUniqueId())) {
            economy.deposit(p, pay.amount());
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Reembolso pendiente acreditado: <#FACC15>"
                + TextUtil.formatSoles(pay.amount()) + " <#94A3B8>(" + pay.reason() + ")"));
        }
        if (!prof.guideReceived()) {
            ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:celular", 1));
            database.updatePlayerColumn(p.getUniqueId(), "guide_received", 1);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ ¡Bienvenido a <#FACC15>Chicha tu Minecraft<#4ADE80>! Recibiste tu <#8ED5FF>Celular Chicha<#4ADE80>. Haz clic derecho (o <#FACC15>/cel<#4ADE80>) para abrir todas las apps."));
            if (webGuideManager != null) {
                webGuideManager.scheduleFirstJoinPrompt(p);
            }
            // Send first-time joiners directly to the configured custom Overworld Spawn
            if (getConfig().getBoolean("spawn.custom_set", false)) {
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (p.isOnline()) p.teleport(rinconadaResetManager.getOverworldSpawn());
                }, 2L);
            }
        }
        if (webGuideManager != null) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (p.isOnline()) webGuideManager.sendServerLinks(p);
            }, 10L);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!event.isBedSpawn() && !event.isAnchorSpawn() && getConfig().getBoolean("spawn.custom_set", false)) {
            event.setRespawnLocation(rinconadaResetManager.getOverworldSpawn());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manaManager.removePlayer(event.getPlayer().getUniqueId());
        consumableListener.clearPlayer(event.getPlayer().getUniqueId());
        sorocheManager.clearPlayer(event.getPlayer().getUniqueId());
        if (botanyConsumeManager != null) {
            botanyConsumeManager.onPlayerQuit(event.getPlayer().getUniqueId());
        }
        if (botanyGuiManager != null) {
            botanyGuiManager.onPlayerQuit(event.getPlayer().getUniqueId());
        }
        if (neonSignManager != null) {
            neonSignManager.onPlayerQuit(event.getPlayer().getUniqueId());
        }
        database.evictPlayerCache(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player plCheck && !AuthBridge.isAuthenticated(plCheck)) {
            plCheck.sendMessage(TextUtil.msg("<#F87171>Debes iniciar sesión (/login) antes de usar comandos del servidor."));
            return true;
        }
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("guia")) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("item") && sender instanceof Player p) {
                ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:celular", 1));
                p.sendMessage(TextUtil.msg("<#4ADE80>✔ Recibiste tu <#8ED5FF>Celular Chicha<#4ADE80>. Haz clic derecho para abrir todas las apps y la Guía Web."));
                return true;
            }
            if (webGuideManager != null) {
                webGuideManager.openPlayerGuide(sender);
            }
            return true;
        }
        if (cmd.equals("guiastaff")) {
            if (!StaffPermissionRules.canAccessStaffGuide(
                sender.isOp(),
                sender.hasPermission(StaffPermissionRules.PERM_ADMIN),
                sender.hasPermission(StaffPermissionRules.PERM_STAFF)
            )) {
                sender.sendMessage(TextUtil.msg("<#F87171>No tienes permiso para acceder al Manual de Staff."));
                return true;
            }
            if (webGuideManager != null) {
                webGuideManager.openStaffGuide(sender);
            }
            return true;
        }
        if (cmd.equals("cel") && sender instanceof Player p) {
            if (args.length >= 2 && args[0].equalsIgnoreCase("fondo")) {
                phoneManager.setWallpaper(p, args[1]);
                return true;
            }
            if (args.length >= 2 && args[0].equalsIgnoreCase("modo")) {
                if (phoneManager.setPhoneLayout(p, args[1])) {
                    phoneGuiManager.openPhoneHome(p);
                }
                return true;
            }
            if (args.length >= 1 && args[0].equalsIgnoreCase("item")) {
                ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:celular", 1));
                p.sendMessage(TextUtil.msg("<#4ADE80>✔ Recibiste tu <#8ED5FF>Celular Chicha<#4ADE80>."));
                return true;
            }
            if (args.length >= 1 && args[0].equalsIgnoreCase("ajustes")) {
                phoneGuiManager.openAjustes(p);
                return true;
            }
            if (args.length >= 1 && args[0].equalsIgnoreCase("monturas")) {
                phoneGuiManager.openMonturasApp(p);
                return true;
            }
            if (ItemUtil.countCustomItem(p, "ctm:celular") == 0) {
                ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:celular", 1));
            }
            phoneGuiManager.openPhoneHome(p);
            return true;
        }
        if (cmd.equals("fondo") && sender instanceof Player p) {
            if (args.length == 0) {
                phoneGuiManager.openAjustes(p);
                p.sendMessage(TextUtil.msg("<#CBD5E1>Fondos disponibles: <#FACC15>" + String.join(", ", PhoneManager.VALID_WALLPAPERS)
                    + " <#94A3B8>· Uso rápido: <#38BDF8>/fondo jenny"));
                return true;
            }
            phoneManager.setWallpaper(p, args[0]);
            return true;
        }
        if (cmd.equals("tpaaceptar") && sender instanceof Player p) {
            phoneManager.acceptPendingTpa(p);
            return true;
        }
        if (cmd.equals("tparechazar") && sender instanceof Player p) {
            phoneManager.denyPendingTpa(p);
            return true;
        }
        if (cmd.equals("whasachat") && sender instanceof Player p) {
            return whasacraftSessionManager.handleCommand(p, args);
        }
        if (cmd.equals("tumba") && sender instanceof Player p) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("tp")) {
                boolean confirmed = args.length >= 2 && args[1].equalsIgnoreCase("confirmar");
                return graveManager.handleGraveTpCommand(p, confirmed);
            }
            p.sendMessage(TextUtil.msg("<#CBD5E1>Uso: <#FACC15>/tumba tp <#94A3B8>(Rango 5+, costo: " + TextUtil.formatSoles(graveManager.tpCostSoles()) + ")"));
            return true;
        }
        if (cmd.equals("choro") && sender instanceof Player p) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("lista")) {
                clandestineJobManager.showActiveChoros(p);
                return true;
            }
            clandestineJobManager.toggleChoro(p);
            return true;
        }
        if (cmd.equals("asesino") && sender instanceof Player p) {
            if (args.length >= 1) {
                if (args[0].equalsIgnoreCase("lista")) {
                    clandestineJobManager.showActiveAssassins(p);
                    return true;
                }
                if (args[0].equalsIgnoreCase("duelo")) {
                    clandestineJobManager.toggleAssassinDuelMode(p);
                    return true;
                }
                if (args[0].equalsIgnoreCase("tabloide")) {
                    clandestineJobManager.showAssassinTabloid(p);
                    return true;
                }
            }
            clandestineJobManager.toggleAssassin(p);
            return true;
        }
        if (cmd.equals("ley") && sender instanceof Player p) {
            return lawEnforcementManager.onCommand(p, command, label, args);
        }
        if (cmd.equals("bounty") && sender instanceof Player p) {
            return clandestineJobManager.handleBountyCommand(p, args);
        }
        if (cmd.equals("mercado") && sender instanceof Player p) {
            return handleMercadoCommand(p, args);
        }
        if (cmd.equals("ctm")) {
            String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "info";
            String secondArg = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null;
            boolean isOp = sender.isOp();
            boolean hasAdmin = sender.hasPermission(StaffPermissionRules.PERM_ADMIN);
            boolean hasStaff = sender.hasPermission(StaffPermissionRules.PERM_STAFF);
            boolean hasWhitelist = sender.hasPermission(StaffPermissionRules.PERM_WHITELIST);
            boolean hasWhitelistToggle = sender.hasPermission(StaffPermissionRules.PERM_WHITELIST_TOGGLE);
            if (!StaffPermissionRules.canExecuteCtmSubcommand(sub, secondArg, isOp, hasAdmin, hasStaff, hasWhitelist, hasWhitelistToggle)) {
                String missingPerm;
                if ("wl".equals(sub) && secondArg != null
                    && (secondArg.equals("on") || secondArg.equals("off") || secondArg.equals("reload"))) {
                    missingPerm = "ctm.whitelist.toggle / ctm.admin";
                } else if ("wl".equals(sub)) {
                    missingPerm = "ctm.whitelist / ctm.admin";
                } else if ("info".equals(sub)) {
                    missingPerm = "ctm.staff / ctm.admin";
                } else {
                    missingPerm = "ctm.admin";
                }
                sender.sendMessage(TextUtil.msg("<#F87171>Sin permisos (" + missingPerm + ")."));
                return true;
            }
            switch (sub) {
                case "testreset" -> rinconadaResetManager.triggerTestReset(sender);
                case "pastecamp" -> {
                    boolean ok = rinconadaResetManager.pasteRinconadaCamp();
                    sender.sendMessage(TextUtil.msg("Pegado campamento_rinconada.schem (centrado en Cúpula Blanca): " + ok));
                }
                case "setspawn" -> {
                    if (!(sender instanceof Player pl)) {
                        sender.sendMessage(TextUtil.msg("<#F87171>Ejecuta /ctm setspawn dentro del juego."));
                        return true;
                    }
                    rinconadaResetManager.setOverworldSpawn(pl.getLocation());
                    getConfig().set("spawn.custom_set", true);
                    saveConfig();
                    if (Bukkit.getPluginManager().isPluginEnabled("EssentialsSpawn")) {
                        pl.performCommand("setspawn");
                    }
                    var l = pl.getLocation();
                    pl.sendMessage(TextUtil.msg("<#4ADE80>✔ Spawn del servidor fijado en <#FACC15>["
                        + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ()
                        + "] <#CBD5E1>(región WorldGuard ctm_spawn_overworld y nuevos jugadores actualizados)."));
                }
                case "pastespawn" -> {
                    boolean here = args.length > 1 && args[1].equalsIgnoreCase("here") && sender instanceof Player;
                    boolean ok = here
                        ? rinconadaResetManager.pasteSpawnSchematicAt(((Player) sender).getLocation())
                        : rinconadaResetManager.pasteSpawnSchematic();
                    if (ok) {
                        getConfig().set("spawn.custom_set", true);
                        saveConfig();
                    }
                    sender.sendMessage(TextUtil.msg("Pegado spawn_overworld.schem" + (here ? " (en tu posición)" : "") + ": " + ok
                        + " <#94A3B8>· Usa /ctm setspawn para ajustar el punto exacto donde aparecen los jugadores."));
                }
                case "setupnpcs" -> {
                    npcGuideManager.setupCoreNpcs();
                    sender.sendMessage(TextUtil.msg("<#4ADE80>✔ NPCs Pedro Castillo y La Paisana Jacinta configurados (Jacinta en el centro de la Cúpula Blanca)."));
                }
                case "movepedro" -> {
                    if (sender instanceof Player pl) {
                        npcGuideManager.movePedroTo(pl.getLocation());
                        pl.sendMessage(TextUtil.msg("<#4ADE80>✔ Pedro Castillo movido exactamente a tu posición."));
                    }
                }
                case "movejacinta" -> {
                    if (sender instanceof Player pl) {
                        npcGuideManager.moveJacintaTo(pl.getLocation());
                        pl.sendMessage(TextUtil.msg("<#4ADE80>✔ La Paisana Jacinta movida exactamente a tu posición."));
                    }
                }
                case "setupcucardas" -> {
                    boolean here = args.length > 1 && args[1].equalsIgnoreCase("here");
                    cucardasManager.setupMegaVillage(sender, here);
                }
                case "setcucardas" -> {
                    if (sender instanceof Player pl) {
                        cucardasManager.setCucardasCenterManual(pl);
                    }
                }
                case "cucardanpc" -> {
                    if (!(sender instanceof Player pl) || args.length < 2) {
                        sender.sendMessage(TextUtil.msg("Uso: /ctm cucardanpc <1..15> (coloca/mueve esa NPC exactamente donde estás parado)"));
                        return true;
                    }
                    try {
                        int idx = Integer.parseInt(args[1]);
                        cucardasManager.placeSingleCucardaNpc(pl, idx);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(TextUtil.msg("<#F87171>Indica un número del 1 al 15: /ctm cucardanpc 1"));
                    }
                }
                case "spawnboss" -> {
                    if (args.length < 2) {
                        sender.sendMessage(TextUtil.msg("Uso: /ctm spawnboss <el_muki|el_tunche|amaru|chullachaqui|supay_azufre|centinela_vacio>"));
                        return true;
                    }
                    var specOpt = BossSpawnManager.findSpec(args[1]);
                    if (specOpt.isEmpty()) {
                        sender.sendMessage(TextUtil.msg("<#F87171>Jefe desconocido: " + args[1]));
                        return true;
                    }
                    org.bukkit.Location spawnLoc = (sender instanceof Player pl)
                        ? pl.getLocation()
                        : rinconadaResetManager.getOverworldSpawn();
                    var spawned = bossSpawnManager.spawnBoss(specOpt.get(), spawnLoc);
                    sender.sendMessage(TextUtil.msg(spawned != null
                        ? "<#4ADE80>✔ Jefe <#FACC15>" + specOpt.get().displayName() + " <#4ADE80>spawneado (Glowing + Cooldown SQLite registrado)."
                        : "<#F87171>Error spawneando jefe."));
                }
                case "spawnmob" -> {
                    if (args.length < 2) {
                        sender.sendMessage(TextUtil.msg("Uso: /ctm spawnmob <minero_congelado|golem_escarcha|espectro_altura|chamo_skeleton|gallinazo>"));
                        return true;
                    }
                    org.bukkit.Location spawnLoc = (sender instanceof Player pl)
                        ? pl.getLocation()
                        : rinconadaResetManager.getOverworldSpawn();
                    String mobId = args[1].toLowerCase(Locale.ROOT);
                    if ("chamo_skeleton".equals(mobId)) {
                        var spawned = expansionMobManager.spawnChamoSkeleton(spawnLoc);
                        sender.sendMessage(TextUtil.msg(spawned != null
                            ? "<#4ADE80>✔ Mob <#FB923C>Esqueleto Chamo <#4ADE80>spawneado con fierro y BetterModel."
                            : "<#F87171>Error spawneando chamo_skeleton."));
                    } else if ("gallinazo".equals(mobId)) {
                        var spawned = expansionMobManager.spawnGallinazo(spawnLoc);
                        sender.sendMessage(TextUtil.msg(spawned != null
                            ? "<#4ADE80>✔ Mob <#94A3B8>Gallinazo <#4ADE80>spawneado con BetterModel."
                            : "<#F87171>Error spawneando gallinazo."));
                    } else {
                        var spawned = rinconadaMobManager.spawnCustomMob(args[1], spawnLoc);
                        sender.sendMessage(TextUtil.msg(spawned != null
                            ? "<#4ADE80>✔ Mob de La Rinconada <#38BDF8>" + mobId + " <#4ADE80>spawneado con IA y BetterModel."
                            : "<#F87171>Mob desconocido: " + args[1] + ". Usa: minero_congelado, golem_escarcha, espectro_altura, chamo_skeleton o gallinazo."));
                    }
                }
                case "spawnfauna" -> {
                    if (args.length < 2) {
                        sender.sendMessage(TextUtil.msg("Uso: /ctm spawnfauna <puma_andino|gallito_rocas|otorongo|delfin_rosado|anaconda|pinguino_humboldt|lobo_marino|cuy|cuy_tricolor|cuy_blanco|cuy_negro|cuy_crema|cuy_manchado>"));
                        return true;
                    }
                    org.bukkit.Location spawnLoc = (sender instanceof Player pl)
                        ? pl.getLocation()
                        : rinconadaResetManager.getOverworldSpawn();
                    String targetId = args[1].toLowerCase(Locale.ROOT);
                    if (ExpansionMobManager.isCuyVariantId(targetId)) {
                        var spawned = expansionMobManager.spawnCuy(spawnLoc, targetId);
                        sender.sendMessage(TextUtil.msg(spawned != null
                            ? "<#4ADE80>✔ Cuy pacífico <#FACC15>" + targetId + " <#4ADE80>spawneado con BetterModel."
                            : "<#F87171>Error spawneando " + targetId + "."));
                        return true;
                    }
                    var species = PeruvianFaunaSpecies.byId(targetId);
                    if (species == null) {
                        sender.sendMessage(TextUtil.msg("<#F87171>Especie desconocida: " + args[1] + ". Usa: puma_andino, gallito_rocas, otorongo, delfin_rosado, anaconda, pinguino_humboldt, lobo_marino, cuy, cuy_tricolor, cuy_blanco, cuy_negro, cuy_crema o cuy_manchado."));
                        return true;
                    }
                    var spawned = peruvianFaunaManager.spawnFauna(species, spawnLoc);
                    sender.sendMessage(TextUtil.msg(spawned != null
                        ? "<#4ADE80>✔ Fauna peruana <#FACC15>" + species.displayName() + " <#4ADE80>spawneada con IA y BetterModel."
                        : "<#F87171>Error spawneando " + species.displayName() + "."));
                }
                case "give" -> {
                    if (sender instanceof Player pl && args.length >= 2) {
                        int qty = args.length >= 3 ? Integer.parseInt(args[2]) : 1;
                        ItemUtil.giveOrDrop(pl, ItemUtil.buildItem(args[1], qty));
                        pl.sendMessage(TextUtil.msg("<#4ADE80>✔ Entregado ×" + qty + " " + args[1]));
                    }
                }
                case "settop" -> {
                    if (!(sender instanceof Player pl) || args.length < 2) {
                        sender.sendMessage(TextUtil.msg("Uso: /ctm settop <soles|jefes|jobs>"));
                        return true;
                    }
                    boolean ok = leaderboardManager.setLeaderboardLocation(args[1], pl.getLocation());
                    sender.sendMessage(TextUtil.msg(ok
                        ? "<#4ADE80>✔ Clasificación flotante <#FACC15>" + args[1].toLowerCase() + " <#4ADE80>colocada en tu posición."
                        : "<#F87171>Categoría inválida. Usa: soles, jefes o jobs."));
                }
                case "removetop" -> {
                    if (args.length < 2) {
                        sender.sendMessage(TextUtil.msg("Uso: /ctm removetop <soles|jefes|jobs>"));
                        return true;
                    }
                    boolean ok = leaderboardManager.removeLeaderboard(args[1]);
                    sender.sendMessage(TextUtil.msg(ok
                        ? "<#4ADE80>✔ Clasificación flotante <#FACC15>" + args[1].toLowerCase() + " <#4ADE80>eliminada."
                        : "<#F87171>Categoría inválida. Usa: soles, jefes o jobs."));
                }
                case "wl" -> handleWhitelistCommand(sender, args);
                case "tinka" -> handleTinkaAdminCommand(sender, args);
                case "reload" -> {
                    reloadConfig();
                    economyConfig.reload();
                    if (blacksmithCommissionManager != null) blacksmithCommissionManager.invalidateCache();
                    if (announcementManager != null) announcementManager.reload();
                    if (marketCatalogIndex != null) marketCatalogIndex.rebuild();
                    if (leaderboardManager != null) leaderboardManager.reload();
                    nickWhitelistManager.reload();
                    String webStatus = webGuideManager != null ? webGuideManager.reload() : "n/a";
                    sender.sendMessage(TextUtil.msg("<#4ADE80>✔ Recargado: <#FACC15>economy.yml <#CBD5E1>("
                        + economyConfig.decoratives().size() + " dec., "
                        + economyConfig.construction().size() + " constr., "
                        + economyConfig.sellables().size() + " venta) · <#38BDF8>anuncios <#CBD5E1>("
                        + (announcementManager != null ? announcementManager.messageCount() : 0) + ") · <#38BDF8>whitelist.yml <#CBD5E1>("
                        + (nickWhitelistManager.isEnabled() ? "ON" : "OFF") + ", "
                        + nickWhitelistManager.list().size() + " nicks) · <#38BDF8>guía web <#CBD5E1>(" + webStatus + ")."));
                }
                default -> {
                    World rw = getRinconadaWorld();
                    sender.sendMessage(TextUtil.msg("ChichaTuMinecraftCore v" + getPluginMeta().getVersion()
                        + " · La Rinconada=" + (rw != null ? rw.getName() + " (" + rw.getKey() + ")" : "NO CARGADA")
                        + " · Las Cucardas=" + cucardasManager.formatCoordsAndDirection(sender instanceof Player p ? p : null)));
                }
            }
            return true;
        }
        if (sender instanceof Player p) {
            switch (cmd) {
                case "menu" -> guiManager.openMenu(p);
                case "glosario" -> guiManager.openGlosario(p, 1);
                case "tienda" -> guiManager.openTienda(p, 0, 0);
                case "vender" -> guiManager.openTienda(p, 2, 0);
                case "parcelas" -> guiManager.openParcelas(p);
                case "boss" -> guiManager.openBosses(p);
                case "jobs" -> guiManager.openJobs(p);
                case "rangos" -> guiManager.openRangos(p);
                case "recompensas" -> guiManager.openRecompensas(p);
                case "ruleta" -> {
                    if (rouletteGui != null) rouletteGui.openRouletteMenu(p);
                }
                case "forja" -> {
                    if (forgeGuiManager != null) {
                        if (args.length >= 1 && (args[0].equalsIgnoreCase("reforja") || args[0].equalsIgnoreCase("reforjar"))) {
                            forgeGuiManager.openForgeReforgeEntry(p);
                        } else if (args.length >= 1 && args[0].equalsIgnoreCase("recetas")) {
                            forgeGuiManager.openRecipeViewer(p, null, null, 0);
                        } else if (args.length >= 1 && (args[0].equalsIgnoreCase("encargos") || args[0].equalsIgnoreCase("pedidos"))) {
                            forgeGuiManager.openForgeCommissionsEntry(p);
                        } else {
                            forgeGuiManager.openForgeHome(p);
                        }
                    }
                }
                case "encargos" -> {
                    if (forgeGuiManager != null) {
                        forgeGuiManager.openForgeCommissionsEntry(p);
                    }
                }
                case "hechizo" -> {
                    if (sorceryService != null) {
                        sorceryService.onCommand(sender, command, label, args);
                    }
                }
                case "duelo" -> {
                    if (pvpDuelManager != null) {
                        pvpDuelManager.onCommand(sender, command, label, args);
                    }
                }
                case "cazador" -> {
                    if (hunterBossSummonManager != null) {
                        hunterBossSummonManager.onCommand(sender, command, label, args);
                    }
                }
                case "lenador" -> {
                    if (woodcutterCommissionManager != null) {
                        woodcutterCommissionManager.onCommand(sender, command, label, args);
                    }
                }
                case "minero" -> {
                    if (minerTradeManager != null) {
                        minerTradeManager.onCommand(sender, command, label, args);
                    }
                }
                case "recetas" -> {
                    if (forgeGuiManager != null) {
                        ForgeTier requestedTier = null;
                        if (args.length >= 1) {
                            String raw = args[0].toLowerCase();
                            if (raw.equals("early")) requestedTier = ForgeTier.EARLY;
                            else if (raw.equals("mid")) requestedTier = ForgeTier.MID;
                            else if (raw.equals("late")) requestedTier = ForgeTier.LATE;
                        }
                        forgeGuiManager.openRecipeViewer(p, requestedTier, null, 0);
                    }
                }
                case "tinka" -> {
                    if (args.length >= 1 && (args[0].equalsIgnoreCase("activar") || args[0].equalsIgnoreCase("gratis"))) {
                        tinkaManager.claimFreeTicket(p);
                    } else if (args.length >= 1 && (args[0].equalsIgnoreCase("boleto") || args[0].equalsIgnoreCase("comprar"))) {
                        tinkaManager.buyExtraTicket(p);
                    } else if (args.length >= 1 && (args[0].equalsIgnoreCase("reclamar") || args[0].equalsIgnoreCase("cobrar"))) {
                        tinkaManager.claimPendingPrize(p);
                    } else {
                        phoneGuiManager.openTinkaApp(p);
                    }
                }
                case "cosmeticos" -> {
                    if (args.length >= 1 && (args[0].equalsIgnoreCase("ver") || args[0].equalsIgnoreCase("f5") || args[0].equalsIgnoreCase("toggle"))) {
                        cosmeticManager.toggleSelfPreview(p);
                    } else if (args.length >= 1 && (args[0].equalsIgnoreCase("particulas") || args[0].equalsIgnoreCase("antilag") || args[0].equalsIgnoreCase("ocultar"))) {
                        cosmeticManager.toggleThirdPartyParticles(p);
                    } else {
                        phoneGuiManager.openCosmeticos(p);
                    }
                }
                case "particulas" -> cosmeticManager.toggleThirdPartyParticles(p);
                case "hud" -> {
                    var prof = database.getPlayerProfile(p.getUniqueId());
                    boolean next = !prof.hudCardEnabled();
                    database.updatePlayerColumn(p.getUniqueId(), "hud_card_enabled", next ? 1 : 0);
                    if (scoreboardManager != null) scoreboardManager.refreshPlayerNow(p);
                    p.sendMessage(TextUtil.msg("HUD y Scoreboard de Chicha tu Minecraft: " + (next ? "<#4ADE80>ACTIVADO" : "<#F87171>OCULTO")));
                }
            }
            return true;
        }
        return true;
    }

    private boolean handleMercadoCommand(Player p, String[] args) {
        if (args.length == 0) {
            marketGuiManager.openMarket(p, null, 0, null);
            return true;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "vender" -> {
                if (args.length < 2) {
                    p.sendMessage(TextUtil.msg("<#CBD5E1>Uso: <#FACC15>/mercado vender <precio_total> [jugador]"));
                    return true;
                }
                try {
                    double price = Double.parseDouble(args[1].replace(",", "."));
                    if (args.length >= 3) {
                        var resolved = marketManager.resolveKnownPlayer(args[2]);
                        if (resolved.isEmpty()) {
                            p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Jugador no encontrado: <#FACC15>" + args[2]
                                + "<#F87171> (debe estar conectado o haber jugado antes)."));
                            return true;
                        }
                        marketManager.createSellOrder(p, p.getInventory().getItemInMainHand(), price,
                            resolved.get().uuid(), resolved.get().name());
                    } else {
                        marketManager.createSellOrder(p, p.getInventory().getItemInMainHand(), price);
                    }
                } catch (NumberFormatException e) {
                    p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Precio inválido. Ingresa solo números."));
                }
                return true;
            }
            case "buscar" -> {
                String q = args.length >= 2
                    ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length))
                    : "";
                marketGuiManager.openMarket(p, null, 0, q);
                return true;
            }
            case "misventas" -> {
                marketGuiManager.openMySales(p);
                return true;
            }
            case "encargos" -> {
                String q = args.length >= 2
                    ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length))
                    : null;
                marketGuiManager.openBuyOrders(p, null, 0, q);
                return true;
            }
            case "misencargos" -> {
                marketGuiManager.openMyBuyOrders(p);
                return true;
            }
            case "encargar", "pedir" -> {
                if (args.length < 4) {
                    p.sendMessage(TextUtil.msg("<#CBD5E1>Uso: <#FACC15>/mercado encargar <item_id> <cantidad> <precio_total>"));
                    return true;
                }
                try {
                    int qty = Integer.parseInt(args[2].trim());
                    double totalPrice = Double.parseDouble(args[3].trim().replace(",", "."));
                    marketManager.createBuyOrder(p, args[1], qty, totalPrice);
                } catch (NumberFormatException e) {
                    p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Cantidad o precio total inválido. Uso: <#FACC15>/mercado encargar <item_id> <cantidad> <precio_total>"));
                }
                return true;
            }
            case "ayuda", "help" -> {
                p.sendMessage(TextUtil.msg("<#FACC15><bold>Comandos de /mercado:</bold>\n"
                    + " <#4ADE80>/mercado <#94A3B8>— Abre el catálogo de ventas\n"
                    + " <#4ADE80>/mercado vender <precio_total> <#94A3B8>— Vende el lote en tu mano por un precio total fijo\n"
                    + " <#4ADE80>/mercado buscar <texto> <#94A3B8>— Busca ventas activas\n"
                    + " <#4ADE80>/mercado misventas <#94A3B8>— Gestiona tus ventas activas\n"
                    + " <#38BDF8>/mercado encargos <#94A3B8>— Abre el catálogo de encargos (BUY)\n"
                    + " <#38BDF8>/mercado misencargos <#94A3B8>— Gestiona tus encargos activos\n"
                    + " <#38BDF8>/mercado encargar <item_id> <cantidad> <precio_total> <#94A3B8>— Crea un encargo con escrow"));
                return true;
            }
            default -> {
                marketGuiManager.openMarket(p, null, 0, null);
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("mercado")) {
            if (args.length == 1) {
                String pref = args[0].toLowerCase(java.util.Locale.ROOT);
                return List.of("vender", "buscar", "misventas", "encargos", "misencargos", "encargar")
                    .stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args[0].equalsIgnoreCase("encargar") || args[0].equalsIgnoreCase("pedir")) {
                if (args.length == 2 && marketCatalogIndex != null) {
                    java.util.Set<String> liveBl = economyConfig != null
                        ? java.util.Set.copyOf(economyConfig.marketBlacklist())
                        : java.util.Set.of();
                    return marketCatalogIndex.suggestBuyableIds(args[1], liveBl, 40);
                }
                if (args.length == 3) {
                    String pref = args[2];
                    return List.of("1", "16", "32", "64", "256", "576", "1728")
                        .stream().filter(s -> s.startsWith(pref)).toList();
                }
                if (args.length == 4) {
                    String pref = args[3];
                    return List.of("250", "500", "1000", "5000", "25000")
                        .stream().filter(s -> s.startsWith(pref)).toList();
                }
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("vender")) {
                String pref = args[1];
                return List.of("250", "500", "1000", "5000", "25000")
                    .stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("vender")) {
                String pref = args[2].toLowerCase();
                return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> !n.equalsIgnoreCase(sender.getName()))
                    .filter(n -> n.toLowerCase().startsWith(pref))
                    .toList();
            }
            return List.of();
        }
        if (cmd.equals("forja") && args.length == 1) {
            String pref = args[0].toLowerCase();
            return List.of("reforja", "recetas", "encargos").stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (cmd.equals("recetas") && args.length == 1) {
            String pref = args[0].toLowerCase();
            return List.of("early", "mid", "late").stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (cmd.equals("cosmeticos") && args.length == 1) {
            String pref = args[0].toLowerCase();
            return List.of("ver", "particulas").stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (cmd.equals("fondo") && args.length == 1) {
            String pref = args[0].toLowerCase();
            return PhoneManager.VALID_WALLPAPERS.stream().filter(w -> w.startsWith(pref)).toList();
        }
        if (cmd.equals("cel")) {
            if (args.length == 1) {
                String pref = args[0].toLowerCase();
                return List.of("fondo", "modo", "item", "ajustes").stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("fondo")) {
                String pref = args[1].toLowerCase();
                return PhoneManager.VALID_WALLPAPERS.stream().filter(w -> w.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("modo")) {
                String pref = args[1].toLowerCase();
                return List.of("angosto", "ancho").stream().filter(s -> s.startsWith(pref)).toList();
            }
        }
        if (cmd.equals("whasachat")) {
            if (args.length == 1) {
                String pref = args[0].toLowerCase();
                return List.of("salir", "con").stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("con")) {
                String pref = args[1].toLowerCase();
                return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> !n.equalsIgnoreCase(sender.getName()))
                    .filter(n -> n.toLowerCase().startsWith(pref))
                    .toList();
            }
        }
        if (cmd.equals("tinka")) {
            if (args.length == 1) {
                String pref = args[0].toLowerCase();
                return List.of("boleto").stream().filter(s -> s.startsWith(pref)).toList();
            }
        }
        if (cmd.equals("ctm")) {
            boolean isOp = sender.isOp();
            boolean hasAdmin = sender.hasPermission(StaffPermissionRules.PERM_ADMIN);
            boolean hasStaff = sender.hasPermission(StaffPermissionRules.PERM_STAFF);
            boolean hasWhitelist = sender.hasPermission(StaffPermissionRules.PERM_WHITELIST);
            boolean hasWhitelistToggle = sender.hasPermission(StaffPermissionRules.PERM_WHITELIST_TOGGLE);
            if (args.length == 1) {
                String pref = args[0].toLowerCase(Locale.ROOT);
                return StaffPermissionRules.allowedCtmSubcommands(isOp, hasAdmin, hasStaff, hasWhitelist, hasWhitelistToggle)
                    .stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("wl")) {
                String pref = args[1].toLowerCase(Locale.ROOT);
                return StaffPermissionRules.allowedWhitelistActions(isOp, hasAdmin, hasWhitelist, hasWhitelistToggle)
                    .stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("wl") && args[1].equalsIgnoreCase("remove")) {
                if (!StaffPermissionRules.canManageWhitelist(isOp, hasAdmin, hasWhitelist)
                    && !StaffPermissionRules.canToggleWhitelist(isOp, hasAdmin, hasWhitelistToggle)) {
                    return List.of();
                }
                String pref = args[2].toLowerCase(Locale.ROOT);
                return nickWhitelistManager.list().stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (!isOp && !hasAdmin) {
                return List.of();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("tinka")) {
                String pref = args[1].toLowerCase();
                return List.of("info", "bono", "sortear").stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("spawnboss")) {
                String pref = args[1].toLowerCase();
                return List.of("el_muki", "el_tunche", "amaru", "chullachaqui", "supay_azufre", "centinela_vacio")
                    .stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("spawnmob")) {
                String pref = args[1].toLowerCase(Locale.ROOT);
                return List.of("golem_escarcha", "espectro_altura", "minero_congelado", "chamo_skeleton", "gallinazo")
                    .stream().filter(s -> s.startsWith(pref)).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("spawnfauna")) {
                String pref = args[1].toLowerCase(Locale.ROOT);
                List<String> options = new ArrayList<>();
                for (PeruvianFaunaSpecies sp : PeruvianFaunaSpecies.values()) {
                    options.add(sp.id());
                }
                options.addAll(ExpansionMobManager.CUY_VARIANTS);
                return options.stream().filter(s -> s.startsWith(pref)).toList();
            }
        }
        return super.onTabComplete(sender, command, alias, args);
    }

    private void handleWhitelistCommand(CommandSender sender, String[] args) {
        boolean canToggle = StaffPermissionRules.canToggleWhitelist(
            sender.isOp(),
            sender.hasPermission(StaffPermissionRules.PERM_ADMIN),
            sender.hasPermission(StaffPermissionRules.PERM_WHITELIST_TOGGLE)
        );
        String usage = canToggle
            ? "Uso: <#FACC15>/ctm wl <on|off|add <nick>|remove <nick>|list|reload>"
            : "Uso: <#FACC15>/ctm wl <add <nick>|remove <nick>|list>";
        if (args.length < 2) {
            sender.sendMessage(TextUtil.msg(usage));
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "on" -> {
                nickWhitelistManager.setEnabled(true);
                getLogger().info("[NickWhitelist] " + sender.getName() + " ejecutó wl on");
                sender.sendMessage(TextUtil.msg("<#4ADE80>✔ Whitelist por nick ACTIVADA (" + nickWhitelistManager.list().size() + " nicks)."));
            }
            case "off" -> {
                nickWhitelistManager.setEnabled(false);
                getLogger().info("[NickWhitelist] " + sender.getName() + " ejecutó wl off");
                sender.sendMessage(TextUtil.msg("<#FACC15>⚠ Whitelist por nick DESACTIVADA."));
            }
            case "add" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.msg("Uso: <#FACC15>/ctm wl add <nick>"));
                    return;
                }
                String nick = args[2].trim();
                boolean added = nickWhitelistManager.add(nick);
                if (added) {
                    getLogger().info("[NickWhitelist] " + sender.getName() + " ejecutó wl add " + nick);
                }
                sender.sendMessage(TextUtil.msg(added
                    ? "<#4ADE80>✔ Agregado <#FACC15>" + nick + " <#4ADE80>a whitelist.yml."
                    : "<#FACC15>" + nick + " ya estaba en la whitelist (o es inválido)."));
            }
            case "remove", "rm", "del" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.msg("Uso: <#FACC15>/ctm wl remove <nick>"));
                    return;
                }
                String nick = args[2].trim();
                boolean removed = nickWhitelistManager.remove(nick);
                if (removed) {
                    getLogger().info("[NickWhitelist] " + sender.getName() + " ejecutó wl remove " + nick);
                }
                sender.sendMessage(TextUtil.msg(removed
                    ? "<#4ADE80>✔ Eliminado <#FACC15>" + nick + " <#4ADE80>de whitelist.yml."
                    : "<#F87171>" + nick + " no estaba en la whitelist."));
            }
            case "list" -> {
                List<String> nicks = nickWhitelistManager.list();
                sender.sendMessage(TextUtil.msg("Whitelist <#FACC15>" + (nickWhitelistManager.isEnabled() ? "ACTIVA" : "INACTIVA")
                    + " <#94A3B8>(" + nicks.size() + "): <#F8FAFC>" + (nicks.isEmpty() ? "(vacía)" : String.join(", ", nicks))));
            }
            case "reload" -> {
                nickWhitelistManager.reload();
                getLogger().info("[NickWhitelist] " + sender.getName() + " ejecutó wl reload");
                sender.sendMessage(TextUtil.msg("<#4ADE80>✔ whitelist.yml recargada ("
                    + (nickWhitelistManager.isEnabled() ? "ON" : "OFF") + ", "
                    + nickWhitelistManager.list().size() + " nicks)."));
            }
            default -> sender.sendMessage(TextUtil.msg(usage));
        }
    }

    private void handleTinkaAdminCommand(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("info")) {
            double pool = tinkaManager.getPoolSoles();
            var allTickets = database.listAllTinkaTickets();
            int uniquePlayers = TinkaManager.countUniquePlayers(allTickets);
            String mode = tinkaManager.isSiOSiActive() ? "<#F87171>SÍ O SÍ" : "<#38BDF8>Semana 1 vs La Casa";
            int pendingClaims = tinkaManager.getActivePendingClaims().size();
            sender.sendMessage(TextUtil.msg("<#FACC15>🎰 [La Tinka Admin] <#CBD5E1>Pozo: <#4ADE80>" + TextUtil.formatSoles(pool)
                + " <#CBD5E1>· Modo: " + mode
                + " <#CBD5E1>· Boletos: <#FACC15>" + allTickets.size() + " (" + uniquePlayers + " jug.)"
                + " <#CBD5E1>· Reclamos pend.: <#38BDF8>" + pendingClaims
                + " <#CBD5E1>· Próximo sorteo: <#38BDF8>" + tinkaManager.formatCountdownToNextDraw()
                + "\n <#94A3B8>Uso: /ctm tinka <info|bono <monto>|sortear>"));
            return;
        }
        switch (args[1].toLowerCase(java.util.Locale.ROOT)) {
            case "bono" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.msg("Uso: <#FACC15>/ctm tinka bono <monto>"));
                    return;
                }
                try {
                    double amt = Double.parseDouble(args[2].replace(",", "."));
                    if (amt <= 0 || !Double.isFinite(amt)) {
                        sender.sendMessage(TextUtil.msg("<#F87171>El monto debe ser mayor a 0."));
                        return;
                    }
                    tinkaManager.addAdminBonusToPool(amt);
                    sender.sendMessage(TextUtil.msg("<#4ADE80>✔ Se agregaron <#FACC15>" + TextUtil.formatSoles(amt)
                        + " <#4ADE80>al pozo de La Tinka (nuevo total: <#FACC15>"
                        + TextUtil.formatSoles(tinkaManager.getPoolSoles()) + "<#4ADE80>)."));
                } catch (NumberFormatException e) {
                    sender.sendMessage(TextUtil.msg("<#F87171>Monto inválido."));
                }
            }
            case "sortear" -> {
                boolean started = tinkaManager.runLiveDraw(true);
                if (!started) {
                    sender.sendMessage(TextUtil.msg("<#F87171>No se pudo iniciar el sorteo (verifica que haya pozo > 0, al menos 1 clasificado online y que no haya un sorteo en curso)."));
                }
            }
            default -> sender.sendMessage(TextUtil.msg("Uso: <#FACC15>/ctm tinka <info|bono <monto>|sortear>"));
        }
    }

    public DatabaseManager db() { return database; }
    public EconomyConfig economyConfig() { return economyConfig; }
    public NickWhitelistManager whitelist() { return nickWhitelistManager; }
    public EconomyBridge eco() { return economy; }
    public TeamBridge teams() { return teams; }
    public WorldGuardBridge wg() { return worldGuard; }
    public ManaManager mana() { return manaManager; }
    public ConsumableListener consumables() { return consumableListener; }
    public ArmorSetManager armorSets() { return armorSetManager; }
    public MukiOreScannerManager mukiOreScanner() { return mukiOreScannerManager; }
    public WeaponAbilityListener weapons() { return weaponAbilityListener; }
    public ClaimManager claims() { return claimManager; }
    public RankManager ranks() { return rankManager; }
    public JobManager jobs() { return jobManager; }
    public JobPerksManager jobPerks() { return jobPerksManager; }
    public MarketManager market() { return marketManager; }
    public MarketGuiManager marketGui() { return marketGuiManager; }
    public TinkaManager tinka() { return tinkaManager; }
    public ShopManager shop() { return shopManager; }
    public FishingManager fishing() { return fishingManager; }
    public SorceryService sorcery() { return sorceryService; }
    public PvpDuelManager duels() { return pvpDuelManager; }
    public PvpAbuseManager pvpAbuse() { return pvpAbuseManager; }
    public LawEnforcementManager law() { return lawEnforcementManager; }
    public HunterBossSummonManager hunterSummons() { return hunterBossSummonManager; }
    public WoodcutterCommissionManager woodcutterCommissions() { return woodcutterCommissionManager; }
    public MinerTradeManager minerTrades() { return minerTradeManager; }
    public GraveManager graves() { return graveManager; }
    public SorocheManager soroche() { return sorocheManager; }
    public RinconadaResetManager rinconadaReset() { return rinconadaResetManager; }
    public NpcGuideManager npcs() { return npcGuideManager; }
    public CucardasManager cucardas() { return cucardasManager; }
    public BossSpawnManager bossSpawns() { return bossSpawnManager; }
    public BossCombatManager bossCombat() { return bossCombatManager; }
    public HudBridge hud() { return hudBridge; }
    public GuiManager gui() { return guiManager; }
    public AnnouncementManager announcements() { return announcementManager; }
    public ChatAndTabManager chatTab() { return chatAndTabManager; }
    public ScoreboardManager scoreboard() { return scoreboardManager; }
    public LeaderboardManager leaderboards() { return leaderboardManager; }
    public CosmeticManager cosmetics() { return cosmeticManager; }
    public PhoneManager phone() { return phoneManager; }
    public PhoneGuiManager phoneGui() { return phoneGuiManager; }
    public PhonePacketMaskManager phoneMask() { return phonePacketMask; }
    public WhasacraftSessionManager whasacraftSessions() { return whasacraftSessionManager; }
    public ClandestineJobManager clandestine() { return clandestineJobManager; }
    public ExpansionMobManager expansionMobs() { return expansionMobManager; }
    public PeruvianFaunaManager fauna() { return peruvianFaunaManager; }
    public MountManager mounts() { return mountManager; }
    public RouletteManager roulette() { return rouletteManager; }
    public RouletteGui rouletteGui() { return rouletteGui; }
    public ForgeService forge() { return forgeService; }
    public BlacksmithCommissionManager blacksmithCommissions() { return blacksmithCommissionManager; }
    public ForgeGuiManager forgeGui() { return forgeGuiManager; }
    public ForgeEffectListener forgeEffects() { return forgeEffectListener; }
    public ExpandedShulkerManager expandedShulkers() { return expandedShulkerManager; }
    public ArmorTrimService armorTrims() { return armorTrimService; }
    public BotanyRepository botanyRepo() { return botanyRepository; }
    public BotanyCropManager botanyCrops() { return botanyCropManager; }
    public BotanyConsumeManager botanyConsume() { return botanyConsumeManager; }
    public BotanyDryingManager botanyDrying() { return botanyDryingManager; }
    public BotanyJointManager botanyJoints() { return botanyJointManager; }
    public BotanyService botanyService() { return botanyService; }
    public BotanyGuiManager botanyGui() { return botanyGuiManager; }
    public BotanyStationManager botanyStations() { return botanyStationManager; }
    public UnlimitedAnvilListener unlimitedAnvil() { return unlimitedAnvilListener; }
    public ArcaneDisenchantGuiManager arcaneDisenchantGui() { return arcaneDisenchantGuiManager; }
    public CirionTorchManager cirionTorches() { return cirionTorchManager; }
    public NeonSignManager neonSigns() { return neonSignManager; }
    public OrbitalDisplayManager orbitalDisplays() { return orbitalDisplayManager; }
    public WebGuideManager webGuide() { return webGuideManager; }
    public ZoneId serverZone() { return serverZone; }

    public World getRinconadaWorld() {
        for (World w : Bukkit.getWorlds()) {
            if (isRinconada(w)) return w;
        }
        return null;
    }

    public String currentDayKey() {
        return LocalDate.now(serverZone).toString();
    }

    public boolean isInRinconada(Player player) {
        return player != null && isRinconada(player.getWorld());
    }

    public boolean isRinconada(World world) {
        if (world == null) return false;
        String key = world.getKey().asString();
        String configuredKey = getConfig().getString("worlds.rinconada_key", "ctm:la_rinconada");
        String configuredName = getConfig().getString("worlds.rinconada", "world_ctm_la_rinconada");
        return key.equalsIgnoreCase(configuredKey)
            || world.getName().equalsIgnoreCase(configuredName)
            || world.getName().toLowerCase().contains("rinconada");
    }
}
