package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.forging.ForgeRarity;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Passive attribute perks unlocked as players level up Jobs:
 * - Miner: +1.5% block break speed per level above 1 on ores/stones
 * - Woodcutter: +1.5% block break speed per level above 1 on logs/stems
 * - Fisher: +1/+2/+3 Luck at levels 4-6 / 7-9 / 10+
 * - Blacksmith (Herrero): scales forge rarity odds (COMUN/RARO/EPICO/UNICO) by level + optional catalyst
 */
public final class JobPerksManager implements Listener {

    private static final NamespacedKey KEY_MINING = new NamespacedKey("ctm", "job_mining_speed");
    private static final NamespacedKey KEY_AXE = new NamespacedKey("ctm", "job_axe_speed");
    /** Legacy Explorer modifier key — kept only to strip stale speed modifiers after Block 5A migration. */
    private static final NamespacedKey LEGACY_KEY_TRAVEL = new NamespacedKey("ctm", "job_travel_speed");
    private static final NamespacedKey KEY_LUCK = new NamespacedKey("ctm", "job_fishing_luck");

    public static final double MAX_CATALYST_BONUS = 0.30;
    public static final double MIN_COMMON_FLOOR = 0.05;

    private final ChichaTuMinecraftCore plugin;
    private BukkitTask task;
    private static final long BREAK_BONUS_TTL_MS = 3000L;
    private final Map<UUID, Long> lastDamage = new ConcurrentHashMap<>();

    public JobPerksManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    /**
     * Pure helper for Block 5B Forge Station: returns forge rarity probabilities
     * (COMUN, RARO, EPICO, UNICO) scaling smoothly with Blacksmith level (1..10).
     */
    public static Map<ForgeRarity, Double> computeBlacksmithRarityOdds(int blacksmithLevel) {
        return computeBlacksmithRarityOdds(blacksmithLevel, 0.0);
    }

    /**
     * Pure helper for Block 5B Forge Station: returns forge rarity probabilities
     * (COMUN, RARO, EPICO, UNICO) scaling with Blacksmith level (1..10) plus an
     * optional extra catalyst quality shift (clamped to [0.0, 0.30]).
     * Probabilities are always non-negative and sum strictly to 1.0.
     */
    public static Map<ForgeRarity, Double> computeBlacksmithRarityOdds(int blacksmithLevel, double catalystBonus) {
        EnumMap<ForgeRarity, Double> odds = new EnumMap<>(ForgeRarity.class);
        if (blacksmithLevel <= 0) {
            odds.put(ForgeRarity.COMUN, 1.0);
            odds.put(ForgeRarity.RARO, 0.0);
            odds.put(ForgeRarity.EPICO, 0.0);
            odds.put(ForgeRarity.UNICO, 0.0);
            return Collections.unmodifiableMap(odds);
        }

        int lvl = Math.min(JobManager.MAX_JOB_LEVEL, blacksmithLevel);
        int steps = lvl - 1; // 0..9

        double unico = 0.005 + 0.005 * steps;   // 0.5% -> 5.0%
        double epico = 0.035 + 0.015 * steps;   // 3.5% -> 17.0%
        double raro = 0.180 + 0.025 * steps;    // 18.0% -> 40.5%
        double comun = 1.0 - (raro + epico + unico); // 78.0% -> 37.5%

        double safeBonus = (Double.isFinite(catalystBonus) && catalystBonus > 0.0)
            ? Math.min(MAX_CATALYST_BONUS, catalystBonus)
            : 0.0;
        if (safeBonus > 0.0) {
            double shift = Math.min(safeBonus, Math.max(0.0, comun - MIN_COMMON_FLOOR));
            raro += shift * 0.50;
            epico += shift * 0.35;
            unico += shift * 0.15;
            comun = Math.max(0.0, 1.0 - (raro + epico + unico));
        }

        odds.put(ForgeRarity.COMUN, comun);
        odds.put(ForgeRarity.RARO, raro);
        odds.put(ForgeRarity.EPICO, epico);
        odds.put(ForgeRarity.UNICO, unico);
        return Collections.unmodifiableMap(odds);
    }

    /**
     * Pure deterministic rarity selector given a uniform roll in [0.0, 1.0).
     */
    public static ForgeRarity rollBlacksmithRarity(int blacksmithLevel, double catalystBonus, double roll01) {
        Map<ForgeRarity, Double> odds = computeBlacksmithRarityOdds(blacksmithLevel, catalystBonus);
        double clamped = Double.isFinite(roll01) ? Math.max(0.0, Math.min(0.999999999, roll01)) : 0.0;
        double cursor = 0.0;
        for (ForgeRarity rarity : ForgeRarity.values()) {
            cursor += odds.getOrDefault(rarity, 0.0);
            if (clamped < cursor) {
                return rarity;
            }
        }
        return ForgeRarity.UNICO;
    }

    public Map<ForgeRarity, Double> getBlacksmithRarityOdds(UUID uuid, double catalystBonus) {
        int lvl = plugin.jobs().getJobLevel(uuid, JobManager.BLACKSMITH_JOB_ID);
        return computeBlacksmithRarityOdds(lvl, catalystBonus);
    }

    public void start() {
        if (this.task == null) {
            this.task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickGlobalPerks, 20L, 20L);
        }
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            clearBreakBonus(p);
            applyScalar(p, Attribute.MOVEMENT_SPEED, LEGACY_KEY_TRAVEL, 0.0);
            applyLuck(p, 0.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent event) {
        Player p = event.getPlayer();
        Material mat = event.getBlock().getType();
        lastDamage.put(p.getUniqueId(), System.currentTimeMillis());
        if (isMiningBlock(mat)) {
            applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_MINING, minerBonus(p));
            applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_AXE, 0.0);
        } else if (isLogBlock(mat)) {
            applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_AXE, woodcutterBonus(p));
            applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_MINING, 0.0);
        } else {
            applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_MINING, 0.0);
            applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_AXE, 0.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_MINING, 0.0);
        applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_AXE, 0.0);
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        clearBreakBonus(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        clearBreakBonus(event.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        clearBreakBonus(event.getPlayer());
    }

    private void clearBreakBonus(Player p) {
        lastDamage.remove(p.getUniqueId());
        applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_MINING, 0.0);
        applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_AXE, 0.0);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        lastDamage.remove(p.getUniqueId());
        applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_MINING, 0.0);
        applyScalar(p, Attribute.BLOCK_BREAK_SPEED, KEY_AXE, 0.0);
        applyScalar(p, Attribute.MOVEMENT_SPEED, LEGACY_KEY_TRAVEL, 0.0);
        applyLuck(p, 0.0);
    }

    private void tickGlobalPerks() {
        long now = System.currentTimeMillis();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            Long ld = lastDamage.get(p.getUniqueId());
            if (ld != null && now - ld > BREAK_BONUS_TTL_MS) {
                clearBreakBonus(p);
            }
            // Strip any lingering legacy Explorer movement speed modifier cleanly
            applyScalar(p, Attribute.MOVEMENT_SPEED, LEGACY_KEY_TRAVEL, 0.0);
            applyLuck(p, fisherLuck(p));
        }
    }

    private double minerBonus(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "miner");
        return 0.015 * Math.max(0, lvl - 1);
    }

    private double woodcutterBonus(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "woodcutter");
        return 0.015 * Math.max(0, lvl - 1);
    }

    private double fisherLuck(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "fisher");
        if (lvl <= 3) return 0.0;
        if (lvl <= 6) return 1.0;
        if (lvl <= 9) return 2.0;
        if (lvl == 10) return 3.0;
        return 4.0;
    }

    private void applyScalar(Player p, Attribute attr, NamespacedKey key, double value) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(key);
        if (Math.abs(value) > 1.0E-9) {
            inst.addModifier(new AttributeModifier(key, value, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
        }
    }

    private void applyLuck(Player p, double value) {
        AttributeInstance inst = p.getAttribute(Attribute.LUCK);
        if (inst == null) return;
        inst.removeModifier(KEY_LUCK);
        if (value > 0.0) {
            inst.addModifier(new AttributeModifier(KEY_LUCK, value, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
    }

    private static boolean isMiningBlock(Material m) {
        if (m.name().endsWith("_ORE")) return true;
        return switch (m) {
            case STONE, DEEPSLATE, GRANITE, DIORITE, ANDESITE, TUFF, NETHERRACK, BLACKSTONE, ANCIENT_DEBRIS -> true;
            default -> false;
        };
    }

    private static boolean isLogBlock(Material m) {
        String name = m.name();
        return (name.endsWith("_LOG") || name.endsWith("_STEM")) && !name.startsWith("STRIPPED_");
    }
}
