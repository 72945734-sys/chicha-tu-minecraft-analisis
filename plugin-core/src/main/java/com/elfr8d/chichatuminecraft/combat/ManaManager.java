package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages per-player Mana pool (100 base, +40 Cobalt/Magic T2/T3, +10 Rank N4/N5)
 * and passive regeneration (+4/s base, +2/s Cobalt/Magic full set).
 */
public final class ManaManager {

    public static final double BASE_MAX_MANA = 100.0;
    public static final double BASE_REGEN_PER_SEC = 4.0;

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Double> currentMana = new ConcurrentHashMap<>();
    private final Map<UUID, Double> maxManaBonusArmor = new ConcurrentHashMap<>();
    private final Map<UUID, Double> regenBonusArmor = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> rankManaBonus = new ConcurrentHashMap<>();
    private BukkitTask regenTask;

    public ManaManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        regenTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            var botany = plugin.botanyConsume();
            for (Player p : Bukkit.getOnlinePlayers()) {
                UUID uuid = p.getUniqueId();
                if (botany != null && botany.isManaBlackoutActive(uuid)) {
                    currentMana.put(uuid, 0.0);
                    continue;
                }
                double max = getMaxMana(uuid);
                double cur = currentMana.getOrDefault(uuid, max);
                double extraRegen = botany != null
                    ? BotanyCombatMath.manaOverflowBonusRegenPerSec(botany.getManaOverflowLevel(uuid))
                    : 0.0;
                double regenPerTick = (BASE_REGEN_PER_SEC + regenBonusArmor.getOrDefault(uuid, 0.0) + extraRegen) / 2.0; // every 10 ticks = 0.5s
                currentMana.put(uuid, Math.min(max, cur + regenPerTick));
            }
        }, 10L, 10L);
    }

    public void stop() {
        if (regenTask != null) {
            regenTask.cancel();
            regenTask = null;
        }
    }

    public void initPlayer(UUID uuid, int rankLevel) {
        rankManaBonus.put(uuid, rankLevel >= 4 ? 10 : 0);
        currentMana.putIfAbsent(uuid, getMaxMana(uuid));
    }

    public void removePlayer(UUID uuid) {
        currentMana.remove(uuid);
        maxManaBonusArmor.remove(uuid);
        regenBonusArmor.remove(uuid);
        rankManaBonus.remove(uuid);
    }

    public void setArmorManaStats(UUID uuid, double extraMax, double extraRegenPerSec) {
        maxManaBonusArmor.put(uuid, extraMax);
        regenBonusArmor.put(uuid, extraRegenPerSec);
        double max = getMaxMana(uuid);
        currentMana.compute(uuid, (k, v) -> v == null ? max : Math.min(v, max));
    }

    public void setRankLevel(UUID uuid, int rankLevel) {
        rankManaBonus.put(uuid, rankLevel >= 4 ? 10 : 0);
    }

    public double getMaxMana(UUID uuid) {
        return computeMaxMana(
            maxManaBonusArmor.getOrDefault(uuid, 0.0),
            rankManaBonus.getOrDefault(uuid, 0)
        );
    }

    public static double computeMaxMana(double armorBonus, int rankBonus) {
        return BASE_MAX_MANA + Math.max(0.0, armorBonus) + Math.max(0, rankBonus);
    }

    public double getMana(UUID uuid) {
        double max = getMaxMana(uuid);
        return currentMana.getOrDefault(uuid, max);
    }

    public double getManaRatio(UUID uuid) {
        double max = getMaxMana(uuid);
        if (max <= 0) return 0.0;
        return Math.max(0.0, Math.min(1.0, getMana(uuid) / max));
    }

    public void setMana(UUID uuid, double amount) {
        if (uuid == null) return;
        double max = getMaxMana(uuid);
        currentMana.put(uuid, Math.max(0.0, Math.min(max, amount)));
    }

    public void addMana(UUID uuid, double amount) {
        double max = getMaxMana(uuid);
        double next = Math.min(max, getMana(uuid) + amount);
        currentMana.put(uuid, Math.max(0.0, next));
    }

    public boolean consumeMana(UUID uuid, double cost) {
        double cur = getMana(uuid);
        if (cur < cost) return false;
        currentMana.put(uuid, Math.max(0.0, cur - cost));
        return true;
    }

    public static double applyCostReduction(double baseCost, double reductionRatio) {
        double clamped = Math.max(0.0, Math.min(0.5, reductionRatio));
        return Math.max(1.0, Math.round(baseCost * (1.0 - clamped) * 10.0) / 10.0);
    }
}
