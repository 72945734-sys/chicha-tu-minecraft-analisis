package com.elfr8d.customframes.render;

import com.elfr8d.customframes.CustomFramesPlugin;
import com.elfr8d.customframes.model.LoadedFrame;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMapData;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * High-performance async map packet dispatcher using PacketEvents (WrapperPlayServerMapData).
 * Sends map updates ONLY to players in the same world within radio_render_bloques (default 24).
 */
public final class MapPacketDispatcher {

    private final CustomFramesPlugin plugin;
    private final Supplier<Collection<LoadedFrame>> framesSupplier;
    private final boolean packetEventsAvailable;
    private final AtomicBoolean warnedPacketError = new AtomicBoolean(false);
    private ScheduledTask tickerTask;

    public MapPacketDispatcher(CustomFramesPlugin plugin, Supplier<Collection<LoadedFrame>> framesSupplier) {
        this.plugin = plugin;
        this.framesSupplier = framesSupplier;
        this.packetEventsAvailable = Bukkit.getPluginManager().isPluginEnabled("packetevents");
    }

    public boolean isPacketEventsAvailable() {
        return packetEventsAvailable;
    }

    public void start() {
        if (!packetEventsAvailable) {
            plugin.getLogger().warning("PacketEvents no detectado: usando respaldo Bukkit MapRenderer.");
            return;
        }
        // Tick every 50 ms (~20 Hz) completely off the main thread
        this.tickerTask = Bukkit.getAsyncScheduler().runAtFixedRate(
            plugin,
            task -> tick(),
            200L,
            50L,
            TimeUnit.MILLISECONDS
        );
    }

    public void stop() {
        if (tickerTask != null) {
            tickerTask.cancel();
            tickerTask = null;
        }
    }

    public void clearViewer(UUID playerUuid) {
        for (LoadedFrame frame : framesSupplier.get()) {
            frame.clearViewer(playerUuid);
        }
    }

    private void tick() {
        Collection<LoadedFrame> frames = framesSupplier.get();
        if (frames.isEmpty()) return;

        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) return;

        double radius = plugin.cfg().renderRadiusBlocks();
        double radiusSq = radius * radius;
        long now = System.currentTimeMillis();

        for (LoadedFrame frame : frames) {
            boolean frameAdvanced = frame.advanceIfDue(now);
            byte[][] tiles = frame.currentTiles();
            int[] mapIds = frame.record().mapIds();
            String worldName = frame.record().worldName();
            double cx = frame.centerX();
            double cy = frame.centerY();
            double cz = frame.centerZ();

            for (Player p : players) {
                if (!p.isOnline()) continue;
                World pw = p.getWorld();
                if (pw == null || !pw.getName().equals(worldName)) {
                    frame.clearViewer(p.getUniqueId());
                    continue;
                }
                Location loc = p.getLocation();
                double dx = loc.getX() - cx;
                double dy = loc.getY() - cy;
                double dz = loc.getZ() - cz;
                double distSq = dx * dx + dy * dy + dz * dz;

                if (distSq > radiusSq) {
                    // Reset static cache when player leaves radius so re-entering refreshes cleanly
                    frame.clearViewer(p.getUniqueId());
                    continue;
                }

                boolean firstEntry = frame.markStaticSent(p.getUniqueId());
                if (firstEntry || frameAdvanced) {
                    sendTilesToPlayer(p, mapIds, tiles);
                }
            }
        }
    }

    public void sendNowToNearby(LoadedFrame frame) {
        if (!packetEventsAvailable) return;
        double radius = plugin.cfg().renderRadiusBlocks();
        double radiusSq = radius * radius;
        byte[][] tiles = frame.currentTiles();
        int[] mapIds = frame.record().mapIds();
        String worldName = frame.record().worldName();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isOnline() || !p.getWorld().getName().equals(worldName)) continue;
            Location loc = p.getLocation();
            double dx = loc.getX() - frame.centerX();
            double dy = loc.getY() - frame.centerY();
            double dz = loc.getZ() - frame.centerZ();
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                frame.markStaticSent(p.getUniqueId());
                sendTilesToPlayer(p, mapIds, tiles);
            }
        }
    }

    private void sendTilesToPlayer(Player player, int[] mapIds, byte[][] tiles) {
        int count = Math.min(mapIds.length, tiles.length);
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (int i = 0; i < count; i++) {
            WrapperPlayServerMapData packet = new WrapperPlayServerMapData(
                mapIds[i],
                (byte) 0,
                false,
                true,
                null,
                128,
                128,
                0,
                0,
                tiles[i]
            );
            try {
                pm.sendPacket(player, packet);
            } catch (Throwable ex) {
                if (warnedPacketError.compareAndSet(false, true)) {
                    plugin.getLogger().warning("Error enviando WrapperPlayServerMapData vía PacketEvents (se mantiene respaldo nativo Bukkit): " + ex.getMessage());
                }
            }
        }
    }
}
