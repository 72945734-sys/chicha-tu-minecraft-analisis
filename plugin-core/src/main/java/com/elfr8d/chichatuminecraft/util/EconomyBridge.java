package com.elfr8d.chichatuminecraft.util;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * VaultUnlocked / Vault economy bridge (Soles S/).
 */
public final class EconomyBridge {

    private Economy economy;

    public boolean hook() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return false;
        }
        this.economy = rsp.getProvider();
        return this.economy != null;
    }

    public boolean isAvailable() {
        if (economy == null) {
            hook();
        }
        return economy != null;
    }

    public double getBalance(OfflinePlayer player) {
        if (!isAvailable()) return 0.0;
        return economy.getBalance(player);
    }

    public boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0) return true;
        return isAvailable() && economy.has(player, amount);
    }

    public boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0) return true;
        if (!isAvailable() || !economy.has(player, amount)) return false;
        return economy.withdrawPlayer(player, amount).transactionSuccess();
    }

    public boolean deposit(OfflinePlayer player, double amount) {
        if (player == null) return false;
        if (amount <= 0) return true;
        if (!isAvailable()) return false;
        return economy.depositPlayer(player, amount).transactionSuccess();
    }

    /**
     * Direct Soles deposit bypassing any Job daily cap (e.g. Grand Reward mobs).
     */
    public boolean depositUncapped(OfflinePlayer player, double amount) {
        if (player == null || amount <= 0) return false;
        return deposit(player, amount);
    }
}
