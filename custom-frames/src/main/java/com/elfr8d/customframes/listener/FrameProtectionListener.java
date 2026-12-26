package com.elfr8d.customframes.listener;

import com.elfr8d.customframes.CustomFramesPlugin;
import com.elfr8d.customframes.config.ConfigManager;
import com.elfr8d.customframes.model.LoadedFrame;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Optional;

/**
 * Protects active custom frames from griefing/rotation and frees the player's slot
 * automatically when the owner or an admin breaks any frame belonging to the mural.
 */
public final class FrameProtectionListener implements Listener {

    private final CustomFramesPlugin plugin;

    public FrameProtectionListener(CustomFramesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractFrame(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof ItemFrame frame)) return;
        Optional<LoadedFrame> opt = plugin.frames().findByEntity(frame.getUniqueId());
        if (opt.isEmpty()) return;
        // Prevent rotating map tiles inside an active custom screen
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageFrame(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof ItemFrame frame)) return;
        Optional<LoadedFrame> opt = plugin.frames().findByEntity(frame.getUniqueId());
        if (opt.isEmpty()) return;

        LoadedFrame loaded = opt.get();
        Entity damager = event.getDamager();
        if (!(damager instanceof Player p)) {
            event.setCancelled(true);
            return;
        }
        if (!canModify(p, loaded)) {
            event.setCancelled(true);
            p.sendMessage(plugin.cfg().msg("protegido_ajeno", ConfigManager.tag("dueno", loaded.record().ownerName())));
            return;
        }
        // Owner or admin punched the map out of the frame -> delete full mural & free slot cleanly
        event.setCancelled(true);
        plugin.frames().handleFrameBrokenByOwner(loaded, p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (!(event.getEntity() instanceof ItemFrame frame)) return;
        Optional<LoadedFrame> opt = plugin.frames().findByEntity(frame.getUniqueId());
        if (opt.isEmpty()) return;

        LoadedFrame loaded = opt.get();
        if (event instanceof HangingBreakByEntityEvent byEntity && byEntity.getRemover() instanceof Player p) {
            if (!canModify(p, loaded)) {
                event.setCancelled(true);
                p.sendMessage(plugin.cfg().msg("protegido_ajeno", ConfigManager.tag("dueno", loaded.record().ownerName())));
                return;
            }
            plugin.frames().handleFrameBrokenByOwner(loaded, p);
            return;
        }
        // Protect murals against TNT/water/physics explosions
        if (event.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION
            || event.getCause() == HangingBreakEvent.RemoveCause.ENTITY) {
            event.setCancelled(true);
        } else {
            // Backing wall was broken -> clean mural and release slot
            plugin.frames().handleFrameBrokenByOwner(loaded, null);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        scheduleMapRefresh(p, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.frames().dispatcher().clearViewer(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        scheduleMapRefresh(p, 10L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null) return;
        if (!event.getFrom().getWorld().equals(event.getTo().getWorld())
            || event.getFrom().distanceSquared(event.getTo()) > 256.0) {
            scheduleMapRefresh(event.getPlayer(), 10L);
        }
    }

    @EventHandler
    public void onResourcePackReload(PlayerResourcePackStatusEvent event) {
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            scheduleMapRefresh(event.getPlayer(), 10L);
        }
    }

    private void scheduleMapRefresh(Player p, long delayTicks) {
        plugin.frames().dispatcher().clearViewer(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.frames().dispatcher().clearViewer(p.getUniqueId());
            plugin.frames().refreshNativeMapsForPlayer(p);
        }, delayTicks);
    }

    private static boolean canModify(Player p, LoadedFrame loaded) {
        return loaded.record().ownerUuid().equals(p.getUniqueId())
            || p.hasPermission("customframes.admin");
    }
}
