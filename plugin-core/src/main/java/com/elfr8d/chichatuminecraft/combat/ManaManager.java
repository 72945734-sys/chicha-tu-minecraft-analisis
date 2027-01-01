package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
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
    private static final int[] RANK_MAX_MANA_BONUS = {0, 10, 20, 35, 55, 80};
    private static final double[] RANK_REGEN_BONUS = {0.0, 0.3, 0.6, 1.0, 1.5, 2.2};

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Double> currentMana = new ConcurrentHashMap<>();
    private final Map<UUID, Double> maxManaBonusArmor = new ConcurrentHashMap<>();
    private final Map<UUID, Double> regenBonusArmor = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> rankManaBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> rankRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> crystalManaBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> crystalRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> jobManaBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> jobRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> grimoireManaBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> grimoireRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> staffManaBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> staffRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> armorImbueManaBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> armorImbueRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Double> tempOvermana = new ConcurrentHashMap<>();
    private final Map<UUID, Long> tempOvermanaUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, Double> potionRegenBonus = new ConcurrentHashMap<>();
    private final Map<UUID, Long> potionRegenUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, Double> meditationRegenBonus = new ConcurrentHashMap<>();
    private BukkitTask regenTask;

    public ManaManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        regenTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            var botany = plugin.botanyConsume();
            long now = System.currentTimeMillis();
            for (Player p : Bukkit.getOnlinePlayers()) {
                UUID uuid = p.getUniqueId();
                expireTemporaryBuffs(uuid, now);
                if (botany != null && botany.isManaBlackoutActive(uuid)) {
                    currentMana.put(uuid, 0.0);
                    continue;
                }
                double max = getMaxMana(uuid);
                double cur = currentMana.getOrDefault(uuid, max);
                double extraRegen = botany != null
                    ? BotanyCombatMath.manaOverflowBonusRegenPerSec(botany.getManaOverflowLevel(uuid))
                    : 0.0;
                double regenPerSec = computeRegenPerSec(
                    regenBonusArmor.getOrDefault(uuid, 0.0),
                    extraRegen,
                    jobRegenBonus.getOrDefault(uuid, 0.0),
                    grimoireRegenBonus.getOrDefault(uuid, 0.0),
                    staffRegenBonus.getOrDefault(uuid, 0.0),
                    armorImbueRegenBonus.getOrDefault(uuid, 0.0),
                    getActivePotionRegen(uuid, now),
                    meditationRegenBonus.getOrDefault(uuid, 0.0),
                    rankRegenBonus.getOrDefault(uuid, 0.0),
                    crystalRegenBonus.getOrDefault(uuid, 0.0)
                );
                double regenPerTick = regenPerSec / 2.0; // every 10 ticks = 0.5s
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
        rankManaBonus.put(uuid, rankMaxManaBonusForLevel(rankLevel));
        rankRegenBonus.put(uuid, rankRegenBonusForLevel(rankLevel));
        currentMana.putIfAbsent(uuid, getMaxMana(uuid));
    }

    public void removePlayer(UUID uuid) {
        currentMana.remove(uuid);
        maxManaBonusArmor.remove(uuid);
        regenBonusArmor.remove(uuid);
        rankManaBonus.remove(uuid);
        rankRegenBonus.remove(uuid);
        crystalManaBonus.remove(uuid);
        crystalRegenBonus.remove(uuid);
        jobManaBonus.remove(uuid);
        jobRegenBonus.remove(uuid);
        grimoireManaBonus.remove(uuid);
        grimoireRegenBonus.remove(uuid);
        staffManaBonus.remove(uuid);
        staffRegenBonus.remove(uuid);
        armorImbueManaBonus.remove(uuid);
        armorImbueRegenBonus.remove(uuid);
        tempOvermana.remove(uuid);
        tempOvermanaUntilMs.remove(uuid);
        potionRegenBonus.remove(uuid);
        potionRegenUntilMs.remove(uuid);
        meditationRegenBonus.remove(uuid);
    }

    public void setArmorManaStats(UUID uuid, double extraMax, double extraRegenPerSec) {
        maxManaBonusArmor.put(uuid, extraMax);
        regenBonusArmor.put(uuid, extraRegenPerSec);
        clampCurrentToMax(uuid);
    }

    public void setSorceryEquipmentStats(
        UUID uuid,
        double jobMana,
        double jobRegen,
        double grimoireMana,
        double grimoireRegen,
        double staffMana,
        double staffRegen,
        double imbueMana,
        double imbueRegen
    ) {
        if (uuid == null) return;
        jobManaBonus.put(uuid, Math.max(0.0, jobMana));
        jobRegenBonus.put(uuid, Math.max(0.0, jobRegen));
        grimoireManaBonus.put(uuid, Math.max(0.0, grimoireMana));
        grimoireRegenBonus.put(uuid, Math.max(0.0, grimoireRegen));
        staffManaBonus.put(uuid, Math.max(0.0, staffMana));
        staffRegenBonus.put(uuid, Math.max(0.0, staffRegen));
        armorImbueManaBonus.put(uuid, Math.max(0.0, imbueMana));
        armorImbueRegenBonus.put(uuid, Math.max(0.0, imbueRegen));
        clampCurrentToMax(uuid);
    }

    public void applyTemporaryOvermana(UUID uuid, double bonus, long durationMs) {
        if (uuid == null || bonus <= 0.0 || durationMs <= 0L) return;
        tempOvermana.put(uuid, Math.min(120.0, bonus));
        tempOvermanaUntilMs.put(uuid, System.currentTimeMillis() + durationMs);
        clampCurrentToMax(uuid);
    }

    public void applyTemporaryRegen(UUID uuid, double bonusPerSec, long durationMs) {
        if (uuid == null || bonusPerSec <= 0.0 || durationMs <= 0L) return;
        potionRegenBonus.put(uuid, bonusPerSec);
        potionRegenUntilMs.put(uuid, System.currentTimeMillis() + durationMs);
    }

    public void setMeditationRegen(UUID uuid, double bonusPerSec) {
        if (uuid == null) return;
        if (bonusPerSec <= 0.0) {
            meditationRegenBonus.remove(uuid);
        } else {
            meditationRegenBonus.put(uuid, bonusPerSec);
        }
    }

    public void drainToZero(UUID uuid) {
        if (uuid == null) return;
        currentMana.put(uuid, 0.0);
    }

    public String formatCurrentAndMax(UUID uuid) {
        return Math.round(getMana(uuid)) + "/" + Math.round(getMaxMana(uuid));
    }

    private void clampCurrentToMax(UUID uuid) {
        double max = getMaxMana(uuid);
        currentMana.compute(uuid, (k, v) -> v == null ? max : Math.min(v, max));
    }

    private void expireTemporaryBuffs(UUID uuid, long nowMs) {
        Long overUntil = tempOvermanaUntilMs.get(uuid);
        if (overUntil != null && nowMs >= overUntil) {
            tempOvermanaUntilMs.remove(uuid);
            tempOvermana.remove(uuid);
            clampCurrentToMax(uuid);
        }
        Long potUntil = potionRegenUntilMs.get(uuid);
        if (potUntil != null && nowMs >= potUntil) {
            potionRegenUntilMs.remove(uuid);
            potionRegenBonus.remove(uuid);
        }
    }

    private double getActiveTempOvermana(UUID uuid, long nowMs) {
        Long until = tempOvermanaUntilMs.get(uuid);
        if (until == null || nowMs >= until) return 0.0;
        return tempOvermana.getOrDefault(uuid, 0.0);
    }

    private double getActivePotionRegen(UUID uuid, long nowMs) {
        Long until = potionRegenUntilMs.get(uuid);
        if (until == null || nowMs >= until) return 0.0;
        return potionRegenBonus.getOrDefault(uuid, 0.0);
    }

    public void setRankLevel(UUID uuid, int rankLevel) {
        rankManaBonus.put(uuid, rankMaxManaBonusForLevel(rankLevel));
        rankRegenBonus.put(uuid, rankRegenBonusForLevel(rankLevel));
        clampCurrentToMax(uuid);
    }

    public void setCrystalManaCount(UUID uuid, int crystalCount) {
        if (uuid == null) return;
        crystalManaBonus.put(uuid, crystalMaxManaBonus(crystalCount));
        crystalRegenBonus.put(uuid, crystalRegenBonus(crystalCount));
        clampCurrentToMax(uuid);
    }

    public static int rankMaxManaBonusForLevel(int rankLevel) {
        int idx = Math.max(0, Math.min(RANK_MAX_MANA_BONUS.length - 1, rankLevel));
        return RANK_MAX_MANA_BONUS[idx];
    }

    public static double rankRegenBonusForLevel(int rankLevel) {
        int idx = Math.max(0, Math.min(RANK_REGEN_BONUS.length - 1, rankLevel));
        return RANK_REGEN_BONUS[idx];
    }

    public static double crystalMaxManaBonus(int crystals) {
        return Math.max(0, Math.min(SorceryMath.MAX_MANA_CRYSTAL_CORES, crystals)) * SorceryMath.MANA_PER_CRYSTAL_CORE;
    }

    public static double crystalRegenBonus(int crystals) {
        return Math.max(0, Math.min(SorceryMath.MAX_MANA_CRYSTAL_CORES, crystals)) * SorceryMath.REGEN_PER_CRYSTAL_CORE;
    }

    public double getMaxMana(UUID uuid) {
        return computeMaxMana(
            maxManaBonusArmor.getOrDefault(uuid, 0.0),
            rankManaBonus.getOrDefault(uuid, 0),
            jobManaBonus.getOrDefault(uuid, 0.0),
            grimoireManaBonus.getOrDefault(uuid, 0.0),
            staffManaBonus.getOrDefault(uuid, 0.0),
            armorImbueManaBonus.getOrDefault(uuid, 0.0),
            getActiveTempOvermana(uuid, System.currentTimeMillis()),
            crystalManaBonus.getOrDefault(uuid, 0.0)
        );
    }

    public static double computeMaxMana(double armorBonus, int rankBonus) {
        return BASE_MAX_MANA + Math.max(0.0, armorBonus) + Math.max(0, rankBonus);
    }

    public static double computeMaxMana(
        double armorBonus,
        int rankBonus,
        double jobBonus,
        double grimoireBonus,
        double staffBonus,
        double armorImbueBonus,
        double tempOvermanaBonus
    ) {
        return BASE_MAX_MANA
            + Math.max(0.0, armorBonus)
            + Math.max(0, rankBonus)
            + Math.max(0.0, jobBonus)
            + Math.max(0.0, grimoireBonus)
            + Math.max(0.0, staffBonus)
            + Math.max(0.0, armorImbueBonus)
            + Math.max(0.0, tempOvermanaBonus);
    }

    public static double computeMaxMana(
        double armorBonus,
        int rankBonus,
        double jobBonus,
        double grimoireBonus,
        double staffBonus,
        double armorImbueBonus,
        double tempOvermanaBonus,
        double crystalBonus
    ) {
        return computeMaxMana(armorBonus, rankBonus, jobBonus, grimoireBonus, staffBonus, armorImbueBonus, tempOvermanaBonus)
            + Math.max(0.0, crystalBonus);
    }

    public static double computeRegenPerSec(
        double armorRegen,
        double botanyOverflowRegen,
        double jobRegen,
        double grimoireRegen,
        double staffRegen,
        double armorImbueRegen,
        double potionRegen,
        double meditationRegen
    ) {
        return BASE_REGEN_PER_SEC
            + Math.max(0.0, armorRegen)
            + Math.max(0.0, botanyOverflowRegen)
            + Math.max(0.0, jobRegen)
            + Math.max(0.0, grimoireRegen)
            + Math.max(0.0, staffRegen)
            + Math.max(0.0, armorImbueRegen)
            + Math.max(0.0, potionRegen)
            + Math.max(0.0, meditationRegen);
    }

    public static double computeRegenPerSec(
        double armorRegen,
        double botanyOverflowRegen,
        double jobRegen,
        double grimoireRegen,
        double staffRegen,
        double armorImbueRegen,
        double potionRegen,
        double meditationRegen,
        double rankRegen,
        double crystalRegen
    ) {
        return computeRegenPerSec(armorRegen, botanyOverflowRegen, jobRegen, grimoireRegen, staffRegen, armorImbueRegen, potionRegen, meditationRegen)
            + Math.max(0.0, rankRegen)
            + Math.max(0.0, crystalRegen);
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
