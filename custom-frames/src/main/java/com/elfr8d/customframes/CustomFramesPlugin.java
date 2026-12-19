package com.elfr8d.customframes;

import com.elfr8d.customframes.command.CuadroCommand;
import com.elfr8d.customframes.config.ConfigManager;
import com.elfr8d.customframes.db.FrameDatabase;
import com.elfr8d.customframes.listener.FrameProtectionListener;
import com.elfr8d.customframes.service.FrameService;
import com.elfr8d.customframes.service.WorldGuardChecker;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/**
 * CustomFrames v1.0.0 — Paper 26.3 Plugin for custom image & animated GIF screens in Item Frames.
 * Exposes get() and frames() as a lightweight Java API for ChichaTuMinecraftCore's Smartphone app.
 */
public final class CustomFramesPlugin extends JavaPlugin {

    private static CustomFramesPlugin instance;

    private ConfigManager configManager;
    private FrameDatabase database;
    private Economy economy;
    private WorldGuardChecker worldGuardChecker;
    private FrameService frameService;

    public static CustomFramesPlugin get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        this.configManager = new ConfigManager(this);

        if (!setupVaultEconomy()) {
            getLogger().severe("Vault o un proveedor de economía (EssentialsX) no encontrado. Deshabilitando CustomFrames.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        try {
            this.database = new FrameDatabase(new File(getDataFolder(), "customframes.db"));
        } catch (Exception e) {
            getLogger().severe("Error abriendo SQLite customframes.db: " + e.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.worldGuardChecker = new WorldGuardChecker();
        this.frameService = new FrameService(this, database, economy, worldGuardChecker);
        this.frameService.loadAllFromDisk();

        Bukkit.getPluginManager().registerEvents(new FrameProtectionListener(this), this);

        PluginCommand cmd = getCommand("cuadro");
        if (cmd != null) {
            CuadroCommand executor = new CuadroCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getLogger().info("CustomFrames v" + getPluginMeta().getVersion()
            + " habilitado (Vault=" + economy.getName()
            + ", WorldGuard=" + worldGuardChecker.isAvailable()
            + ", PacketEvents=" + frameService.dispatcher().isPacketEventsAvailable() + ").");
    }

    @Override
    public void onDisable() {
        if (frameService != null) {
            frameService.shutdown();
        }
        if (database != null) {
            database.close();
        }
        instance = null;
        getLogger().info("CustomFrames deshabilitado limpiamente.");
    }

    private boolean setupVaultEconomy() {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return false;
        }
        this.economy = rsp.getProvider();
        return this.economy != null;
    }

    public ConfigManager cfg() {
        return configManager;
    }

    public FrameService frames() {
        return frameService;
    }

    public Economy economy() {
        return economy;
    }
}
