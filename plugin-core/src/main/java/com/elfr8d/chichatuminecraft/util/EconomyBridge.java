package com.elfr8d.chichatuminecraft.util;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;

/**
 * VaultUnlocked / Vault economy bridge (Soles S/) con soporte de deuda negativa en SQLite
 * (embargo automático de ingresos futuros hasta volver a 0 S/).
 */
public final class EconomyBridge {

    public interface DebtHandler {
        double getDebt(UUID uuid);
        double addDebt(UUID uuid, double delta);
        double garnishDebt(UUID uuid, double amount);
    }

    private Economy economy;
    private DebtHandler debtHandler;

    public void setDebtHandler(DebtHandler debtHandler) {
        this.debtHandler = debtHandler;
    }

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
        if (!isAvailable() || player == null) return 0.0;
        return economy.getBalance(player);
    }

    public double getDebt(UUID uuid) {
        if (debtHandler == null || uuid == null) return 0.0;
        return Math.max(0.0, debtHandler.getDebt(uuid));
    }

    public double getNetBalance(OfflinePlayer player) {
        if (player == null) return 0.0;
        return getBalance(player) - getDebt(player.getUniqueId());
    }

    public boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0) return true;
        return isAvailable() && player != null && economy.has(player, amount);
    }

    public boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0) return true;
        if (!isAvailable() || player == null || !economy.has(player, amount)) return false;
        return economy.withdrawPlayer(player, amount).transactionSuccess();
    }

    /**
     * Cobra un monto tomando primero el saldo disponible y enviando el faltante a deuda negativa.
     * Retorna cuánto se cobró efectivamente entre Vault + deuda.
     */
    public double withdrawOrDebt(OfflinePlayer player, double amount) {
        if (player == null || amount <= 0.0) return 0.0;
        double safeAmt = Math.round(amount * 100.0) / 100.0;
        double bal = isAvailable() ? Math.max(0.0, economy.getBalance(player)) : 0.0;
        double takenCash = Math.min(bal, safeAmt);
        if (takenCash > 0.0 && isAvailable()) {
            economy.withdrawPlayer(player, takenCash);
        }
        double remainder = Math.round((safeAmt - takenCash) * 100.0) / 100.0;
        if (remainder > 0.0 && debtHandler != null) {
            double totalDebt = debtHandler.addDebt(player.getUniqueId(), remainder);
            if (player.isOnline()) {
                Player online = player.getPlayer();
                if (online != null) {
                    online.sendMessage(TextUtil.msg("<#F87171>⚠ Saldo insuficiente: quedaste con deuda negativa de <#F87171><bold>-"
                        + TextUtil.formatSoles(totalDebt) + "</bold><#CBD5E1>. Tus próximos ingresos se embargarán hasta llegar a 0 S/."));
                }
            }
        }
        return safeAmt;
    }

    public boolean deposit(OfflinePlayer player, double amount) {
        if (player == null) return false;
        if (amount <= 0) return true;
        if (!isAvailable()) return false;
        double toDeposit = amount;
        if (debtHandler != null) {
            double garnished = debtHandler.garnishDebt(player.getUniqueId(), toDeposit);
            if (garnished > 0.0) {
                toDeposit = Math.max(0.0, Math.round((toDeposit - garnished) * 100.0) / 100.0);
                double remDebt = debtHandler.getDebt(player.getUniqueId());
                if (player.isOnline()) {
                    Player online = player.getPlayer();
                    if (online != null) {
                        String tail = remDebt > 0.009
                            ? "<#F87171>Deuda restante: -" + TextUtil.formatSoles(remDebt)
                            : "<#4ADE80>¡Deuda saldada! Ya puedes volver a acumular Soles.";
                        online.sendMessage(TextUtil.msg("<#F87171>⚖ Embargo de deuda: <#FACC15>-"
                            + TextUtil.formatSoles(garnished) + " <#CBD5E1>· " + tail));
                    }
                }
            }
        }
        if (toDeposit <= 0.0) return true;
        return economy.depositPlayer(player, toDeposit).transactionSuccess();
    }

    /**
     * Direct Soles deposit bypassing any Job daily cap (e.g. Grand Reward mobs).
     */
    public boolean depositUncapped(OfflinePlayer player, double amount) {
        if (player == null || amount <= 0) return false;
        return deposit(player, amount);
    }
}
