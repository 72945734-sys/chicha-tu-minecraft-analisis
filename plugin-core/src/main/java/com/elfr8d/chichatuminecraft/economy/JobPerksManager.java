package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.scheduler.BukkitTask;

/**
 * Passive attribute perks unlocked as players level up base Jobs:
 * - Miner: +1.5% block break speed per level above 1 on ores/stones
 * - Woodcutter: +1.5% block break speed per level above 1 on logs/stems
 * - Explorer: +1.0% movement speed per level above 1
 * - Fisher: +1/+2/+3 Luck at levels 4-6 / 7-9 / 10+
 */
public final class JobPerksManager implements Listener {

    private static final NamespacedKey KEY_MINING = new NamespacedKey("ctm", "job_mining_speed");
    private static final NamespacedKey KEY_AXE = new NamespacedKey("ctm", "job_axe_speed");
    private static final NamespacedKey KEY_TRAVEL = new NamespacedKey("ctm", "job_travel_speed");
    private static final NamespacedKey KEY_LUCK = new NamespacedKey("ctm", "job_fishing_luck");

    private final ChichaTuMinecraftCore plugin;
    private BukkitTask task;
    private static final long BREAK_BONUS_TTL_MS = 3000L;
    private final Map<UUID, Long> lastDamage = new ConcurrentHashMap<>();

    public JobPerksManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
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
            applyScalar(p, Attribute.MOVEMENT_SPEED, KEY_TRAVEL, 0.0);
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
        applyScalar(p, Attribute.MOVEMENT_SPEED, KEY_TRAVEL, 0.0);
        applyLuck(p, 0.0);
    }

    private void tickGlobalPerks() {
        long now = System.currentTimeMillis();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            Long ld = lastDamage.get(p.getUniqueId());
            if (ld != null && now - ld > BREAK_BONUS_TTL_MS) {
                clearBreakBonus(p);
            }
            applyScalar(p, Attribute.MOVEMENT_SPEED, KEY_TRAVEL, explorerBonus(p));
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

    private double explorerBonus(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "explorer");
        return 0.01 * Math.max(0, lvl - 1);
    }

    private double fisherLuck(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "fisher");
        if (lvl <= 3) return 0.0;
        if (lvl <= 6) return 1.0;
        if (lvl <= 9) return 2.0;
        return 3.0;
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
