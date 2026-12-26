package com.elfr8d.customframes.service;

import com.elfr8d.customframes.CustomFramesPlugin;
import com.elfr8d.customframes.config.ConfigManager;
import com.elfr8d.customframes.db.FrameDatabase;
import com.elfr8d.customframes.media.MediaProcessor;
import com.elfr8d.customframes.media.SafeHttpFetcher;
import com.elfr8d.customframes.model.FrameRecord;
import com.elfr8d.customframes.model.LoadedFrame;
import com.elfr8d.customframes.render.MapPacketDispatcher;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Rotation;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Core business service for CustomFrames:
 * - Enforces per-player limit (default 2, bypass via customframes.bypass.limit)
 * - Transactional Vault balance check, charge on confirm, automatic refund on failure
 * - Async download + decode + quantize + compressed binary cache (.cfbin.gz)
 * - WorldGuard Flags.BUILD verification across entire W x H wall
 * - Public API callable by commands and by ChichaTuMinecraftCore's Smartphone app
 */
public final class FrameService {

    private static final Pattern SAFE_NAME = Pattern.compile("^[a-zA-Z0-9_-]{1,24}$");

    private final CustomFramesPlugin plugin;
    private final FrameDatabase db;
    private final Economy economy;
    private final WorldGuardChecker worldGuard;
    private final MapPacketDispatcher dispatcher;
    private final File cacheDir;
    private final NamespacedKey frameIdKey;

    private final Map<String, LoadedFrame> activeById = new ConcurrentHashMap<>();
    private final Map<UUID, String> frameIdByEntityUuid = new ConcurrentHashMap<>();
    private final Set<UUID> inProgressPlayers = ConcurrentHashMap.newKeySet();

    public FrameService(
        CustomFramesPlugin plugin,
        FrameDatabase db,
        Economy economy,
        WorldGuardChecker worldGuard
    ) {
        this.plugin = plugin;
        this.db = db;
        this.economy = economy;
        this.worldGuard = worldGuard;
        this.cacheDir = new File(plugin.getDataFolder(), "cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        this.frameIdKey = new NamespacedKey(plugin, "frame_id");
        this.dispatcher = new MapPacketDispatcher(plugin, activeById::values);
    }

    public MapPacketDispatcher dispatcher() {
        return dispatcher;
    }

    public void loadAllFromDisk() {
        int loaded = 0;
        try {
            for (FrameRecord rec : db.loadAll()) {
                File bin = cacheFile(rec.id());
                if (!bin.exists()) {
                    plugin.getLogger().warning("Caché faltante para cuadro '" + rec.name() + "' (" + rec.id() + "), omitiendo.");
                    continue;
                }
                try {
                    byte[][][] frames = MediaProcessor.readCache(bin);
                    LoadedFrame lf = new LoadedFrame(
                        rec, frames,
                        rec.originX() + 0.5, rec.originY() + 0.5, rec.originZ() + 0.5
                    );
                    registerInMemory(lf);
                    attachMapRenderers(lf);
                    loaded++;
                } catch (IOException ex) {
                    plugin.getLogger().warning("Error cargando caché del cuadro " + rec.id() + ": " + ex.getMessage());
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Error cargando cuadros desde SQLite: " + e.getMessage());
        }
        dispatcher.start();
        plugin.getLogger().info("CustomFrames cargó " + loaded + " cuadro(s) persistentes desde disco.");
    }

    public void shutdown() {
        dispatcher.stop();
        activeById.clear();
        frameIdByEntityUuid.clear();
    }

    public int getActiveCount(UUID ownerUuid) {
        int count = 0;
        for (LoadedFrame lf : activeById.values()) {
            if (lf.record().ownerUuid().equals(ownerUuid)) count++;
        }
        return count;
    }

    public int getLimitFor(Player player) {
        if (player.hasPermission("customframes.bypass.limit")) {
            return Integer.MAX_VALUE;
        }
        int best = -1;
        for (var info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission();
            if (perm.startsWith("customframes.limit.")) {
                String suffix = perm.substring("customframes.limit.".length());
                try {
                    int parsed = Integer.parseInt(suffix);
                    if (parsed > best) {
                        best = parsed;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return best > 0 ? best : plugin.cfg().maxFramesPerPlayer();
    }

    public List<FrameRecord> listPlayerFrames(UUID ownerUuid) {
        return activeById.values().stream()
            .map(LoadedFrame::record)
            .filter(r -> r.ownerUuid().equals(ownerUuid))
            .sorted((a, b) -> Long.compare(a.createdAt(), b.createdAt()))
            .toList();
    }

    public Optional<LoadedFrame> findByEntity(UUID entityUuid) {
        String id = frameIdByEntityUuid.get(entityUuid);
        return id == null ? Optional.empty() : Optional.ofNullable(activeById.get(id));
    }

    public Collection<LoadedFrame> getAllLoaded() {
        return activeById.values();
    }

    /**
     * Validates preconditions on main thread, downloads & quantizes off-thread,
     * charges Vault on confirmation and automatically refunds if anything fails.
     */
    public void createFrame(Player player, String rawName, String url, int width, int height) {
        ConfigManager cfg = plugin.cfg();

        if (!SAFE_NAME.matcher(rawName == null ? "" : rawName).matches()) {
            player.sendMessage(cfg.msg("nombre_invalido"));
            return;
        }
        String name = rawName.toLowerCase();

        // Check duplicate name
        for (LoadedFrame lf : activeById.values()) {
            if (lf.record().ownerUuid().equals(player.getUniqueId()) && lf.record().name().equalsIgnoreCase(name)) {
                player.sendMessage(cfg.msg("nombre_duplicado", ConfigManager.tag("nombre", name)));
                return;
            }
        }

        // Strict player limit check (uses rank-scaled customframes.limit.<N>)
        int used = getActiveCount(player.getUniqueId());
        int max = getLimitFor(player);
        if (max != Integer.MAX_VALUE && used >= max) {
            player.sendMessage(cfg.msg("limite_alcanzado",
                ConfigManager.tag("usados", String.valueOf(used)),
                ConfigManager.tag("max", String.valueOf(max))));
            return;
        }

        // Max dimension preliminary check (against static max first; GIF cap checked after MIME detection)
        if (width < 1 || height < 1 || width > cfg.maxImageWidth() || height > cfg.maxImageHeight()) {
            player.sendMessage(cfg.msg("dimensiones_invalidas",
                ConfigManager.tag("max_w", String.valueOf(cfg.maxImageWidth())),
                ConfigManager.tag("max_h", String.valueOf(cfg.maxImageHeight())),
                ConfigManager.tag("tipo", "imágenes estáticas")));
            return;
        }

        // Scan target ItemFrame wall
        Optional<WallScanner.ScannedWall> wallOpt = WallScanner.scanTargetWall(player, width, height);
        if (wallOpt.isEmpty()) {
            player.sendMessage(cfg.msg("sin_pared_marcos",
                ConfigManager.tag("ancho", String.valueOf(width)),
                ConfigManager.tag("alto", String.valueOf(height))));
            return;
        }
        WallScanner.ScannedWall wall = wallOpt.get();

        // Ensure no target frame belongs to another screen
        List<Location> targetLocations = new ArrayList<>(wall.framesRowMajor().size());
        for (ItemFrame f : wall.framesRowMajor()) {
            if (frameIdByEntityUuid.containsKey(f.getUniqueId())) {
                player.sendMessage(cfg.msg("marco_ocupado"));
                return;
            }
            targetLocations.add(f.getLocation());
        }

        // WorldGuard build check across entire wall
        if (cfg.checkWorldGuard() && !worldGuard.canBuildAll(player, targetLocations)) {
            player.sendMessage(cfg.msg("sin_permiso_zona"));
            return;
        }

        // Pre-verify minimum required balance BEFORE downloading URL
        int blocks = width * height;
        double minCost = blocks * Math.min(cfg.pricePerImageBlock(), cfg.pricePerGifBlock());
        double currentBal = economy.getBalance(player);
        if (currentBal < minCost) {
            player.sendMessage(cfg.msg("saldo_insuficiente",
                ConfigManager.tag("costo", cfg.formatMoney(minCost)),
                ConfigManager.tag("saldo", cfg.formatMoney(currentBal))));
            return;
        }

        if (!inProgressPlayers.add(player.getUniqueId())) {
            player.sendMessage(cfg.msg("procesando",
                ConfigManager.tag("nombre", name),
                ConfigManager.tag("ancho", String.valueOf(width)),
                ConfigManager.tag("alto", String.valueOf(height))));
            return;
        }

        // Capture immutable entity UUID snapshot for async callback
        List<UUID> wallEntityUuids = wall.framesRowMajor().stream().map(Entity::getUniqueId).toList();
        UUID ownerUuid = player.getUniqueId();
        String ownerName = player.getName();

        player.sendMessage(cfg.msg("procesando",
            ConfigManager.tag("nombre", name),
            ConfigManager.tag("ancho", String.valueOf(width)),
            ConfigManager.tag("alto", String.valueOf(height))));

        // 100% Async Download -> MIME validation -> Resize -> Map Quantization
        Bukkit.getAsyncScheduler().runNow(plugin, task -> {
            try {
                SafeHttpFetcher.FetchedMedia fetched = SafeHttpFetcher.download(
                    url,
                    cfg.maxFileBytes(),
                    cfg.connectTimeoutSeconds(),
                    cfg.readTimeoutSeconds(),
                    cfg.blockPrivateIps()
                );

                // Validate GIF dimensions before heavy decoding
                boolean isGifCandidate = fetched.mime() == SafeHttpFetcher.DetectedMime.GIF;
                if (isGifCandidate && (width > cfg.maxGifWidth() || height > cfg.maxGifHeight())) {
                    runSync(player, () -> {
                        inProgressPlayers.remove(ownerUuid);
                        player.sendMessage(cfg.msg("dimensiones_invalidas",
                            ConfigManager.tag("max_w", String.valueOf(cfg.maxGifWidth())),
                            ConfigManager.tag("max_h", String.valueOf(cfg.maxGifHeight())),
                            ConfigManager.tag("tipo", "GIFs animados")));
                    });
                    return;
                }

                MediaProcessor.ProcessedMedia processed = MediaProcessor.process(
                    fetched.bytes(),
                    fetched.mime(),
                    width,
                    height,
                    cfg.maxSourceResolutionPx(),
                    cfg.maxGifFps(),
                    cfg.maxGifFrames(),
                    cfg.useDithering()
                );

                String frameId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
                File binCache = cacheFile(frameId);
                MediaProcessor.writeCache(binCache, processed.frames());

                // Switch back to main thread for Vault transaction, MapView creation & placing maps
                Bukkit.getScheduler().runTask(plugin, () -> {
                    boolean charged = false;
                    double cost = blocks * (processed.type() == FrameRecord.MediaType.GIF
                        ? cfg.pricePerGifBlock() : cfg.pricePerImageBlock());
                    try {
                        if (!player.isOnline()) {
                            binCache.delete();
                            return;
                        }
                        // Re-check limit right before committing
                        int nowUsed = getActiveCount(ownerUuid);
                        int maxLimit = getLimitFor(player);
                        if (maxLimit != Integer.MAX_VALUE && nowUsed >= maxLimit) {
                            binCache.delete();
                            player.sendMessage(cfg.msg("limite_alcanzado",
                                ConfigManager.tag("usados", String.valueOf(nowUsed)),
                                ConfigManager.tag("max", String.valueOf(maxLimit))));
                            return;
                        }

                        // Verify frames still exist & unoccupied
                        List<ItemFrame> resolvedFrames = new ArrayList<>(wallEntityUuids.size());
                        for (UUID eu : wallEntityUuids) {
                            Entity ent = Bukkit.getEntity(eu);
                            if (!(ent instanceof ItemFrame f) || !f.isValid() || frameIdByEntityUuid.containsKey(eu)) {
                                binCache.delete();
                                player.sendMessage(cfg.msg("sin_pared_marcos",
                                    ConfigManager.tag("ancho", String.valueOf(width)),
                                    ConfigManager.tag("alto", String.valueOf(height))));
                                return;
                            }
                            resolvedFrames.add(f);
                        }

                        // Exact Vault balance check & charge
                        double bal = economy.getBalance(player);
                        if (cost > 0.0) {
                            if (bal < cost) {
                                binCache.delete();
                                player.sendMessage(cfg.msg("saldo_insuficiente",
                                    ConfigManager.tag("costo", cfg.formatMoney(cost)),
                                    ConfigManager.tag("saldo", cfg.formatMoney(bal))));
                                return;
                            }
                            EconomyResponse withdraw = economy.withdrawPlayer(player, cost);
                            if (!withdraw.transactionSuccess()) {
                                binCache.delete();
                                player.sendMessage(cfg.msg("error_procesamiento",
                                    ConfigManager.tag("motivo", "Fallo en transacción Vault: " + withdraw.errorMessage)));
                                return;
                            }
                            charged = true;
                        }

                        // Create locked MapViews & place FILLED_MAP items in each ItemFrame
                        World w = wall.world();
                        int[] mapIds = new int[blocks];
                        for (int i = 0; i < blocks; i++) {
                            MapView view = Bukkit.createMap(w);
                            view.setScale(MapView.Scale.CLOSEST);
                            view.setTrackingPosition(false);
                            view.setUnlimitedTracking(false);
                            view.setLocked(true);
                            for (MapRenderer r : new ArrayList<>(view.getRenderers())) {
                                view.removeRenderer(r);
                            }
                            mapIds[i] = view.getId();

                            ItemStack mapItem = new ItemStack(Material.FILLED_MAP);
                            MapMeta meta = (MapMeta) mapItem.getItemMeta();
                            if (meta != null) {
                                meta.setMapView(view);
                                meta.displayName(ConfigManager.mm("<#FACC15>" + name + " <#94A3B8>(" + (i + 1) + "/" + blocks + ")"));
                                meta.getPersistentDataContainer().set(frameIdKey, PersistentDataType.STRING, frameId);
                                mapItem.setItemMeta(meta);
                            }
                            ItemFrame targetFrame = resolvedFrames.get(i);
                            targetFrame.setRotation(Rotation.NONE);
                            targetFrame.setItem(mapItem, false);
                        }

                        FrameRecord record = new FrameRecord(
                            frameId,
                            ownerUuid,
                            ownerName,
                            name,
                            w.getName(),
                            wall.originX(),
                            wall.originY(),
                            wall.originZ(),
                            wall.facing().name(),
                            width,
                            height,
                            processed.type(),
                            fetched.finalUrl(),
                            cost,
                            processed.frames().length,
                            processed.delaysMs(),
                            mapIds,
                            wallEntityUuids,
                            System.currentTimeMillis()
                        );
                        db.save(record);

                        LoadedFrame loaded = new LoadedFrame(
                            record, processed.frames(),
                            wall.centerX(), wall.centerY(), wall.centerZ()
                        );
                        registerInMemory(loaded);
                        attachMapRenderers(loaded);
                        sendNativeMapsToNearby(loaded);
                        // Send delayed refreshes AFTER Minecraft finishes syncing the newly placed ItemFrames & MapViews
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (!activeById.containsKey(frameId)) return;
                            sendNativeMapsToNearby(loaded);
                            dispatcher.sendNowToNearby(loaded);
                        }, 5L);
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (!activeById.containsKey(frameId)) return;
                            sendNativeMapsToNearby(loaded);
                        }, 20L);

                        int newUsed = getActiveCount(ownerUuid);
                        String maxLabel = player.hasPermission("customframes.bypass.limit") ? "∞" : String.valueOf(cfg.maxFramesPerPlayer());
                        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
                        player.sendMessage(cfg.msg("creado_exito",
                            ConfigManager.tag("nombre", name),
                            ConfigManager.tag("tipo", processed.type() == FrameRecord.MediaType.GIF ? "GIF" : "Imagen"),
                            ConfigManager.tag("ancho", String.valueOf(width)),
                            ConfigManager.tag("alto", String.valueOf(height)),
                            ConfigManager.tag("costo", cfg.formatMoney(cost)),
                            ConfigManager.tag("usados", String.valueOf(newUsed)),
                            ConfigManager.tag("max", maxLabel)));
                    } catch (Throwable ex) {
                        binCache.delete();
                        if (charged && cost > 0.0) {
                            economy.depositPlayer(player, cost);
                            player.sendMessage(cfg.msg("reembolso_automatico",
                                ConfigManager.tag("monto", cfg.formatMoney(cost))));
                        }
                        player.sendMessage(cfg.msg("error_procesamiento",
                            ConfigManager.tag("motivo", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())));
                    } finally {
                        inProgressPlayers.remove(ownerUuid);
                    }
                });
            } catch (IOException ex) {
                runSync(player, () -> {
                    inProgressPlayers.remove(ownerUuid);
                    player.sendMessage(cfg.msg("url_invalida", ConfigManager.tag("motivo", ex.getMessage())));
                });
            } catch (Throwable ex) {
                runSync(player, () -> {
                    inProgressPlayers.remove(ownerUuid);
                    player.sendMessage(cfg.msg("error_procesamiento",
                        ConfigManager.tag("motivo", ex.getMessage() == null ? "Error inesperado" : ex.getMessage())));
                });
            }
        });
    }

    public boolean deleteByOwnerAndName(Player actor, String name) {
        LoadedFrame target = null;
        for (LoadedFrame lf : activeById.values()) {
            if (lf.record().ownerUuid().equals(actor.getUniqueId()) && lf.record().name().equalsIgnoreCase(name)) {
                target = lf;
                break;
            }
        }
        // Admin fallback: allow deleting any frame matching name
        if (target == null && actor.hasPermission("customframes.admin")) {
            for (LoadedFrame lf : activeById.values()) {
                if (lf.record().name().equalsIgnoreCase(name)) {
                    target = lf;
                    break;
                }
            }
        }
        if (target == null) {
            actor.sendMessage(plugin.cfg().msg("no_encontrado", ConfigManager.tag("nombre", name)));
            return false;
        }
        deleteInternal(target, actor, false);
        return true;
    }

    public void handleFrameBrokenByOwner(LoadedFrame target, Player breaker) {
        deleteInternal(target, breaker, true);
    }

    private void deleteInternal(LoadedFrame target, Player actor, boolean brokenPhysically) {
        FrameRecord rec = target.record();
        activeById.remove(rec.id());
        for (UUID eu : rec.entityUuids()) {
            frameIdByEntityUuid.remove(eu);
            Entity ent = Bukkit.getEntity(eu);
            if (ent instanceof ItemFrame f && f.isValid()) {
                f.setItem(new ItemStack(Material.AIR), false);
            }
        }
        try {
            db.deleteById(rec.id());
        } catch (SQLException e) {
            plugin.getLogger().warning("Error eliminando cuadro de SQLite: " + e.getMessage());
        }
        File bin = cacheFile(rec.id());
        if (bin.exists()) {
            bin.delete();
        }

        double refundRate = plugin.cfg().deleteRefundRate();
        double refund = Math.round(rec.pricePaid() * refundRate * 100.0) / 100.0;
        if (refund > 0.0) {
            economy.depositPlayer(Bukkit.getOfflinePlayer(rec.ownerUuid()), refund);
        }

        if (actor != null && actor.isOnline()) {
            int used = getActiveCount(rec.ownerUuid());
            String maxLabel = actor.hasPermission("customframes.bypass.limit")
                ? "∞" : String.valueOf(plugin.cfg().maxFramesPerPlayer());
            actor.sendMessage(plugin.cfg().msg(brokenPhysically ? "roto_dueno" : "eliminado_exito",
                ConfigManager.tag("nombre", rec.name()),
                ConfigManager.tag("usados", String.valueOf(used)),
                ConfigManager.tag("max", maxLabel)));
            if (refund > 0.0) {
                actor.sendMessage(plugin.cfg().msg("eliminado_reembolso",
                    ConfigManager.tag("monto", plugin.cfg().formatMoney(refund))));
            }
        }
    }

    private void registerInMemory(LoadedFrame loaded) {
        activeById.put(loaded.record().id(), loaded);
        for (UUID eu : loaded.record().entityUuids()) {
            frameIdByEntityUuid.put(eu, loaded.record().id());
        }
    }

    private void attachMapRenderers(LoadedFrame loaded) {
        int[] mapIds = loaded.record().mapIds();
        boolean animateViaBukkit = !dispatcher.isPacketEventsAvailable();
        for (int tileIdx = 0; tileIdx < mapIds.length; tileIdx++) {
            final int idx = tileIdx;
            @SuppressWarnings("deprecation")
            MapView view = Bukkit.getMap(mapIds[tileIdx]);
            if (view == null) continue;
            view.setScale(MapView.Scale.CLOSEST);
            view.setTrackingPosition(false);
            view.setUnlimitedTracking(false);
            view.setLocked(true);
            for (MapRenderer existing : new ArrayList<>(view.getRenderers())) {
                view.removeRenderer(existing);
            }
            view.addRenderer(new MapRenderer(false) {
                private int lastRenderedFrame = -1;

                @Override
                public void render(MapView map, MapCanvas canvas, Player player) {
                    int fi = animateViaBukkit ? loaded.currentFrameIndex() : 0;
                    if (fi == lastRenderedFrame) return;
                    lastRenderedFrame = fi;
                    byte[][] frameTiles = loaded.frames()[fi];
                    if (idx >= frameTiles.length) return;
                    byte[] data = frameTiles[idx];
                    for (int y = 0; y < 128; y++) {
                        int off = y * 128;
                        for (int x = 0; x < 128; x++) {
                            setFallbackPixel(canvas, x, y, data[off + x]);
                        }
                    }
                }
            });
        }
    }

    public void sendNativeMapsToNearby(LoadedFrame loaded) {
        String worldName = loaded.record().worldName();
        double radius = plugin.cfg().renderRadiusBlocks() + 16.0;
        double radiusSq = radius * radius;
        int[] mapIds = loaded.record().mapIds();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isOnline() || !p.getWorld().getName().equals(worldName)) continue;
            Location loc = p.getLocation();
            double dx = loc.getX() - loaded.centerX();
            double dy = loc.getY() - loaded.centerY();
            double dz = loc.getZ() - loaded.centerZ();
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                sendNativeMapsToPlayer(p, mapIds);
            }
        }
    }

    public void refreshNativeMapsForPlayer(Player player) {
        if (player == null || !player.isOnline()) return;
        String worldName = player.getWorld().getName();
        double radius = plugin.cfg().renderRadiusBlocks() + 16.0;
        double radiusSq = radius * radius;
        Location loc = player.getLocation();

        for (LoadedFrame loaded : activeById.values()) {
            if (!loaded.record().worldName().equals(worldName)) continue;
            double dx = loc.getX() - loaded.centerX();
            double dy = loc.getY() - loaded.centerY();
            double dz = loc.getZ() - loaded.centerZ();
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                sendNativeMapsToPlayer(player, loaded.record().mapIds());
            }
        }
    }

    private static void sendNativeMapsToPlayer(Player player, int[] mapIds) {
        for (int mapId : mapIds) {
            @SuppressWarnings("deprecation")
            MapView view = Bukkit.getMap(mapId);
            if (view != null) {
                player.sendMap(view);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static void setFallbackPixel(MapCanvas canvas, int x, int y, byte colorByte) {
        canvas.setPixel(x, y, colorByte);
    }

    private File cacheFile(String id) {
        return new File(cacheDir, id + ".cfbin.gz");
    }

    private void runSync(Player player, Runnable action) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                action.run();
            }
        });
    }
}
