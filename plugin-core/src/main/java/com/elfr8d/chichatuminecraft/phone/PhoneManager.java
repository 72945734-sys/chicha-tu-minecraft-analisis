package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.RankManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.elfr8d.customframes.CustomFramesPlugin;
import com.elfr8d.customframes.model.FrameRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Core Smartphone backend for Chicha tu Minecraft:
 * - 5 selectable wallpapers (oscuro default + jenny, andino, chicha, nether)
 * - Whasacarft (persistent DMs + notifications)
 * - Crepy Bank / Yape (Vault S/ transfers + SQLite ledger)
 * - Habla Pe (server-wide feed)
 * - Ubicatepe (personal + public waypoints + live ActionBar directional GPS tracker)
 * - Cofre de Ender (250 S/ below Rank N4, FREE from Rank N4+)
 * - Ender Drive (5s standstill warmup, 15s PvP combat lock, blocked in La Rinconada outside White Dome,
 *   Las Cucardas discovery tracking, paid warps & player TPA)
 * - CustomFrames soft bridge
 */
public final class PhoneManager implements Listener {

    public static final List<String> VALID_WALLPAPERS = List.of("oscuro", "jenny", "andino", "chicha", "nether");
    public static final double ENDER_CHEST_FEE = 250.0;
    public static final int ENDER_CHEST_FREE_RANK = 4;
    public static final int WARMUP_SECONDS = 5;
    public static final long PVP_COMBAT_LOCK_MS = 15_000L;
    public static final long TPA_EXPIRE_MS = 45_000L;

    public record GpsTarget(String label, String world, int x, int y, int z, long expiresAtMs) {}
    private record WarmupState(UUID playerUuid, Location startLoc, Location destination, UUID tpaTargetUuid, UUID payerUuid, String destLabel, double price, int secondsLeft, Runnable onComplete) {}

    private final ChichaTuMinecraftCore plugin;
    private final EnderDriveTpaService tpaService = new EnderDriveTpaService();
    private final Map<UUID, Long> pvpTaggedUntil = new ConcurrentHashMap<>();
    private final Map<UUID, WarmupState> activeWarmups = new ConcurrentHashMap<>();
    private final Map<UUID, GpsTarget> activeGpsByPlayer = new ConcurrentHashMap<>();

    private BukkitTask tickTask;
    private BukkitTask warmupTask;

    public PhoneManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // Every 10 ticks (0.5s): update Ubicatepe live GPS ActionBar & detect Las Cucardas discovery
        this.tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickGpsAndDiscovery, 20L, 10L);
        // Every 20 ticks (1s): advance Ender Drive 5s stand-still warmups
        this.warmupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickWarmups, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) tickTask.cancel();
        if (warmupTask != null) warmupTask.cancel();
        activeWarmups.clear();
        activeGpsByPlayer.clear();
        tpaService.clearAll();
    }

    // ==================== WALLPAPERS ====================

    public String getWallpaper(UUID uuid) {
        String raw = plugin.db().getPhoneWallpaper(uuid);
        return VALID_WALLPAPERS.contains(raw) ? raw : "oscuro";
    }

    public String getWallpaperDisplayName(String theme) {
        return switch (theme) {
            case "jenny" -> "Jenny Meme (Stitch)";
            case "andino" -> "Nevado Andino (La Rinconada)";
            case "chicha" -> "Chicha Neón Lima";
            case "nether" -> "Forja de Magma";
            default -> "Oscuro Pixel-Art (Por defecto)";
        };
    }

    public boolean setWallpaper(Player p, String rawTheme) {
        String theme = rawTheme == null ? "" : rawTheme.trim().toLowerCase(Locale.ROOT);
        if (!VALID_WALLPAPERS.contains(theme)) {
            p.sendMessage(TextUtil.msg("<#F87171>Fondo desconocido. Disponibles: <#FACC15>" + String.join(", ", VALID_WALLPAPERS)));
            return false;
        }
        plugin.db().updatePlayerColumn(p.getUniqueId(), "phone_wallpaper", theme);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.25f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Fondo del celular cambiado a <#FACC15>" + getWallpaperDisplayName(theme)
            + " <#94A3B8>(usa /cel o clic derecho en tu celular)."));
        return true;
    }

    public boolean isNarrowLayout(UUID playerUuid) {
        return !"wide".equalsIgnoreCase(plugin.db().getPhoneLayout(playerUuid));
    }

    public boolean setPhoneLayout(Player p, String rawMode) {
        String m = rawMode == null ? "" : rawMode.trim().toLowerCase(Locale.ROOT);
        String canonical = switch (m) {
            case "angosto", "narrow", "5", "compacto", "nuevo" -> "narrow";
            case "ancho", "wide", "clasico", "clásico", "original", "v1" -> "wide";
            default -> null;
        };
        if (canonical == null) {
            p.sendMessage(TextUtil.msg("<#F87171>Modo inválido. Usa <#FACC15>/cel modo angosto <#94A3B8>o <#FACC15>/cel modo ancho<#94A3B8>."));
            return false;
        }
        plugin.db().updatePlayerColumn(p.getUniqueId(), "phone_layout", canonical);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.25f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Interfaz del celular cambiada a <#FACC15>"
            + ("narrow".equals(canonical) ? "Angosta (5 columnas)" : "Clásica Ancha (v1 guardada)") + "<#4ADE80>."));
        return true;
    }

    // ==================== WHASACARFT ====================

    public void sendWhasacarftMessage(Player sender, UUID targetUuid, String targetName, String rawBody) {
        String body = sanitize(rawBody, 180);
        if (body.isBlank()) {
            sender.sendMessage(TextUtil.msg("<#F87171>No puedes enviar un mensaje vacío."));
            return;
        }
        plugin.db().savePhoneMessage(sender.getUniqueId(), sender.getName(), targetUuid, targetName, body);
        sender.playSound(sender.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.55f, 1.55f);
        sender.sendMessage(TextUtil.msg("<#4ADE80>[Whasacarft] <#94A3B8>Para <#FACC15>" + targetName + "<#94A3B8>: <#F8FAFC>" + body));

        Player onlineTarget = Bukkit.getPlayer(targetUuid);
        if (onlineTarget != null && onlineTarget.isOnline() && plugin.db().isPhoneNotificationsEnabled(targetUuid)) {
            onlineTarget.playSound(onlineTarget.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.7f);
            boolean inLiveChat = plugin.whasacraftSessions() != null
                && plugin.whasacraftSessions().isInSessionWith(targetUuid, sender.getUniqueId());
            onlineTarget.sendMessage(WhasacraftSessionManager.formatIncomingMessage(sender.getName(), body, inLiveChat));
        }
    }

    // ==================== CREPY BANK (YAPE) ====================

    public void sendYapeTransfer(Player sender, Player target, double amount, String rawNote) {
        if (target == null || !target.isOnline()) {
            sender.sendMessage(TextUtil.msg("<#F87171>El destinatario debe estar conectado."));
            return;
        }
        if (sender.getUniqueId().equals(target.getUniqueId())) {
            sender.sendMessage(TextUtil.msg("<#F87171>No puedes yapearte a ti mismo."));
            return;
        }
        double cleanAmount = Math.round(amount * 100.0) / 100.0;
        if (Double.isNaN(cleanAmount) || Double.isInfinite(cleanAmount) || cleanAmount < 1.0) {
            sender.sendMessage(TextUtil.msg("<#F87171>El monto mínimo para yapear es <#FACC15>1 S/<#F87171>."));
            return;
        }
        if (!plugin.eco().has(sender, cleanAmount)) {
            sender.sendMessage(TextUtil.msg("<#F87171>Saldo insuficiente en Crepy Bank (tienes <#FACC15>"
                + TextUtil.formatSoles(plugin.eco().getBalance(sender)) + "<#F87171>)."));
            return;
        }
        if (!plugin.eco().withdraw(sender, cleanAmount)) {
            sender.sendMessage(TextUtil.msg("<#F87171>Error procesando el retiro en Vault."));
            return;
        }
        plugin.eco().deposit(target, cleanAmount);
        String note = sanitize(rawNote, 60);
        if (note.isBlank()) note = "Yape";

        plugin.db().saveBankTransfer(sender.getUniqueId(), sender.getName(), target.getUniqueId(), target.getName(), cleanAmount, note);
        sender.playSound(sender.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.65f, 1.6f);
        sender.sendMessage(TextUtil.msg("<#C084FC>[Crepy Bank] <#4ADE80>✔ Yapeaste <#FACC15>" + TextUtil.formatSoles(cleanAmount)
            + " <#CBD5E1>a <#F8FAFC>" + target.getName() + " <#94A3B8>(" + note + ")"));

        target.playSound(target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.45f);
        target.sendMessage(TextUtil.msg("<#C084FC>[Crepy Bank] <#4ADE80>+ " + TextUtil.formatSoles(cleanAmount)
            + " <#CBD5E1>recibidos de <#FACC15>" + sender.getName() + " <#94A3B8>(" + note + ")"));
    }

    // ==================== HABLA PE (X / FEED) ====================

    public void publishHablaPe(Player author, String hashtag, String rawBody, boolean includeCoords, boolean includeHeldItem) {
        String body = sanitize(rawBody, 160);
        if (body.isBlank()) {
            author.sendMessage(TextUtil.msg("<#F87171>Escribe un mensaje antes de publicar en Habla Pe."));
            return;
        }
        String tag = (hashtag == null || hashtag.isBlank()) ? "#General" : (hashtag.startsWith("#") ? hashtag : "#" + hashtag);
        String coords = "";
        if (includeCoords) {
            Location l = author.getLocation();
            coords = l.getWorld().getName() + " [" + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ() + "]";
        }
        String itemLabel = "";
        if (includeHeldItem && !author.getInventory().getItemInMainHand().getType().isAir()) {
            var hand = author.getInventory().getItemInMainHand();
            itemLabel = hand.getAmount() + "x " + hand.getType().name().toLowerCase().replace('_', ' ');
        }

        plugin.db().savePhonePost(author.getUniqueId(), author.getName(), tag, body, coords, itemLabel);
        author.playSound(author.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.35f);

        String extra = (!coords.isBlank() ? " <#38BDF8>📍 " + coords : "")
            + (!itemLabel.isBlank() ? " <#FACC15>📦 " + itemLabel : "");
        var broadcast = TextUtil.msg("<#38BDF8>[Habla Pe] <#FACC15>" + author.getName()
            + " <#94A3B8>(" + tag + "): <#F8FAFC>" + body + extra);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(author) || plugin.db().isPhoneNotificationsEnabled(online.getUniqueId())) {
                online.sendMessage(broadcast);
            }
        }
    }

    // ==================== UBICATEPE (WAYPOINTS & LIVE GPS) ====================

    public void addWaypoint(Player p, String rawName, String category, int x, int z) {
        addWaypoint(p, rawName, category, x, z, WaypointIconPalette.DEFAULT_ICON);
    }

    public void addWaypoint(Player p, String rawName, String category, int x, int z, String rawIconMaterial) {
        String name = sanitize(rawName, 28);
        if (name.isBlank()) {
            p.sendMessage(TextUtil.msg("<#F87171>Ingresa un nombre válido para el checkpoint."));
            return;
        }
        String cat = (category == null || category.isBlank()) ? "Ciudad" : category;
        String icon = WaypointIconPalette.normalizeOrDefault(rawIconMaterial);
        plugin.db().addWaypoint(p.getUniqueId(), name, cat, p.getWorld().getName(), x, p.getLocation().getBlockY(), z, icon);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
        p.sendMessage(TextUtil.msg("<#FACC15>[Ubicatepe] <#4ADE80>✔ Checkpoint <#F8FAFC>" + name
            + " <#94A3B8>(" + cat + " · " + WaypointIconPalette.labelFor(icon) + " · X:" + x + " Z:" + z + ") <#4ADE80>guardado."));
    }

    public void updateWaypointIcon(Player p, int waypointId, String wpName, String rawIconMaterial) {
        if (!WaypointIconPalette.isValidIcon(rawIconMaterial)) {
            p.sendMessage(TextUtil.msg("<#F87171>[Ubicatepe] Bloque de icono no válido en la paleta."));
            return;
        }
        String icon = WaypointIconPalette.normalizeOrDefault(rawIconMaterial);
        if (plugin.db().updateWaypointIcon(waypointId, p.getUniqueId(), icon)) {
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.35f);
            p.sendMessage(TextUtil.msg("<#FACC15>[Ubicatepe] <#4ADE80>✔ Icono de <#F8FAFC>" + wpName
                + " <#4ADE80>actualizado a <#FACC15>" + WaypointIconPalette.labelFor(icon) + "<#4ADE80>."));
        }
    }

    public void startGpsTracking(Player p, String label, String world, int x, int y, int z) {
        activeGpsByPlayer.put(p.getUniqueId(), new GpsTarget(label, world, x, y, z, System.currentTimeMillis() + 90_000L));
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
        p.sendMessage(TextUtil.msg("<#FACC15>[Ubicatepe] <#38BDF8>🧭 Guiando hacia <#F8FAFC>" + label
            + " <#94A3B8>(X:" + x + " Y:" + y + " Z:" + z + ") <#38BDF8>en tu barra inferior por 90s."));
    }

    // ==================== MESA DE CRAFTEO PORTÁTIL (DESDE RANGO N2) ====================

    public void openPortableCraftingTable(Player p) {
        if (!plugin.ranks().hasPortableWorkbenchAccess(p)) {
            var prof = plugin.db().getPlayerProfile(p.getUniqueId());
            String requiredTitle = plugin.ranks().getTier(RankManager.CRAFTING_TABLE_MIN_RANK).nameForBranch(prof.rankBranch());
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[Celular] La Mesa de Crafteo portátil requiere al menos <#FACC15>Rango N"
                + RankManager.CRAFTING_TABLE_MIN_RANK + " (" + requiredTitle + ")<#F87171>. Sube de rango en <#38BDF8>/rangos<#F87171>."));
            return;
        }
        p.playSound(p.getLocation(), Sound.BLOCK_WOOD_PLACE, 0.7f, 1.15f);
        p.openWorkbench(null, true);
    }

    // ==================== COFRE DE ENDER (OPCIÓN B: 250 S/ o GRATIS N4+) ====================

    public void openRemoteEnderChest(Player p) {
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().denyIfServiceLocked(p)) {
            return;
        }
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        var eco = plugin.economyConfig();
        double fee = eco.enderChestFee();
        int freeRank = eco.enderChestFreeRank();
        boolean free = prof.rankLevel() >= freeRank;
        if (!free) {
            if (!plugin.eco().has(p, fee)) {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
                p.sendMessage(TextUtil.msg("<#F87171>Abrir el Cofre de Ender remoto cuesta <#FACC15>"
                    + TextUtil.formatSoles(fee) + " <#94A3B8>(GRATIS desde Rango N" + freeRank + " Apu/Duque)."));
                return;
            }
            if (!plugin.eco().withdraw(p, fee)) {
                return;
            }
            if (plugin.tinka() != null) plugin.tinka().recordServiceFee(p, fee);
            plugin.db().saveBankTransfer(p.getUniqueId(), p.getName(), new UUID(0L, 0L), "Cofre Ender", fee, "Acceso remoto");
            p.sendMessage(TextUtil.msg("<#A855F7>[Cofre Ender] <#CBD5E1>Acceso remoto abierto (<#FACC15>-"
                + TextUtil.formatSoles(fee) + "<#CBD5E1> · Gratis desde N" + freeRank + ")."));
        } else {
            p.sendMessage(TextUtil.msg("<#A855F7>[Cofre Ender] <#4ADE80>Acceso remoto GRATIS (Beneficio Rango N" + prof.rankLevel() + ")."));
        }
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.8f, 1.1f);
        p.openInventory(p.getEnderChest());
    }

    // ==================== ENDER DRIVE (PAID TP + 5s WARMUP + ANTI-PVP + RINCONADA LOCK) ====================

    public boolean isInPvpCombat(UUID uuid) {
        return pvpTaggedUntil.getOrDefault(uuid, 0L) > System.currentTimeMillis();
    }

    public String checkTeleportRestrictions(Player p) {
        long now = System.currentTimeMillis();
        long combatUntil = pvpTaggedUntil.getOrDefault(p.getUniqueId(), 0L);
        if (combatUntil > now) {
            long sec = Math.max(1L, (combatUntil - now + 999L) / 1000L);
            return "Estás en combate PvP. Espera " + sec + "s antes de usar Ender Drive.";
        }
        // Block teleporting OUT of La Rinconada if outside the safe White Dome!
        if (plugin.isInRinconada(p)) {
            Location camp = plugin.rinconadaReset().getRinconadaCampCenter();
            int safeRadius = plugin.getConfig().getInt("rinconada.safe_radius", 20);
            if (camp != null && camp.getWorld().equals(p.getWorld())
                && camp.distanceSquared(p.getLocation()) > (double) (safeRadius * safeRadius)) {
                return "No puedes usar Ender Drive en La Rinconada fuera de la Cúpula Blanca (vuelve al campamento base).";
            }
        }
        return null;
    }

    public double getCucardasTpPrice(UUID uuid) {
        var eco = plugin.economyConfig();
        return plugin.db().isCucardasDiscovered(uuid)
            ? eco.enderDriveCucardasRepeat()
            : eco.enderDriveCucardasFirstVisit();
    }

    public double computeDistanceFare(Location from, Location to) {
        if (from == null || to == null) return 50.0;
        var eco = plugin.economyConfig();
        if (!from.getWorld().equals(to.getWorld())) return eco.enderDriveCrossWorld();
        double dist = from.distance(to);
        double raw = eco.enderDriveSameWorldBase() + dist * eco.enderDriveSameWorldPerBlock();
        return Math.round(Math.max(eco.enderDriveSameWorldBase(), Math.min(eco.enderDriveSameWorldMax(), raw)));
    }

    public boolean isRinconadaWorld(String worldName) {
        if (worldName == null || worldName.isBlank()) return false;
        String rinc = plugin.getConfig().getString("worlds.rinconada", "world_ctm_la_rinconada");
        return rinc.equalsIgnoreCase(worldName);
    }

    public double computeWaypointFare(Player p, DatabaseManager.WaypointRecord wp) {
        if (p == null || wp == null) return plugin.economyConfig().enderDriveCrossWorld();
        org.bukkit.World w = Bukkit.getWorld(wp.world());
        if (w == null) return plugin.economyConfig().enderDriveCrossWorld();
        return computeDistanceFare(p.getLocation(), new Location(w, wp.x() + 0.5, wp.y(), wp.z() + 0.5));
    }

    public void startWaypointTeleport(Player p, DatabaseManager.WaypointRecord wp) {
        if (wp == null) return;
        if (isRinconadaWorld(wp.world())) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] No puedes hacer TP directo a marcadores dentro de La Rinconada. Usa <#38BDF8>Clic Izq. (GPS gratis)<#F87171>."));
            return;
        }
        org.bukkit.World w = Bukkit.getWorld(wp.world());
        if (w == null) {
            p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] El mundo <#FACC15>" + wp.world() + " <#F87171>no está disponible."));
            return;
        }
        Location safeDest = resolveSafeWaypointLocation(w, wp.x(), wp.y(), wp.z());
        double price = computeDistanceFare(p.getLocation(), safeDest);
        startWarpTeleport(p, wp.name(), safeDest, price);
    }

    private Location resolveSafeWaypointLocation(org.bukkit.World w, int x, int y, int z) {
        int minY = w.getMinHeight() + 1;
        int maxY = w.getMaxHeight() - 2;
        int clampedY = Math.max(minY, Math.min(maxY, y));
        for (int dy = 0; dy <= 5; dy++) {
            int[] offsets = (dy == 0) ? new int[]{0} : new int[]{dy, -dy};
            for (int off : offsets) {
                int cy = clampedY + off;
                if (cy < minY || cy > maxY) continue;
                var feet = w.getBlockAt(x, cy, z);
                var head = w.getBlockAt(x, cy + 1, z);
                var ground = w.getBlockAt(x, cy - 1, z);
                if (feet.isPassable() && !feet.isLiquid()
                        && head.isPassable() && !head.isLiquid()
                        && !ground.isLiquid()) {
                    return new Location(w, x + 0.5, cy, z + 0.5);
                }
            }
        }
        int highest = Math.max(minY, Math.min(maxY, w.getHighestBlockYAt(x, z) + 1));
        return new Location(w, x + 0.5, highest, z + 0.5);
    }

    public void startWarpTeleport(Player p, String destLabel, Location destination, double price) {
        if (destination == null || destination.getWorld() == null) {
            p.sendMessage(TextUtil.msg("<#F87171>Destino no disponible en este momento."));
            return;
        }
        String blockReason = checkTeleportRestrictions(p);
        if (blockReason != null) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + blockReason));
            return;
        }
        if (price > 0.0 && !plugin.eco().has(p, price)) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] Saldo insuficiente. Tarifa: <#FACC15>" + TextUtil.formatSoles(price)
                + " <#94A3B8>(usa <#38BDF8>Clic Izq. <#94A3B8>en Ubicatepe para guiarte gratis con GPS)."));
            return;
        }
        p.closeInventory();
        beginWarmup(p, destination, null, p.getUniqueId(), destLabel, price, null);
    }

    public void requestPlayerTeleport(Player requester, Player target) {
        submitPlayerTeleportRequest(requester, target, EnderDriveTpaService.TpaDirection.TO_TARGET);
    }

    public void requestReverseTeleport(Player requester, Player target) {
        submitPlayerTeleportRequest(requester, target, EnderDriveTpaService.TpaDirection.TO_REQUESTER);
    }

    private void submitPlayerTeleportRequest(Player requester, Player target, EnderDriveTpaService.TpaDirection direction) {
        long now = System.currentTimeMillis();
        boolean targetOnline = target != null && target.isOnline();
        boolean worldsValid = requester.getWorld() != null && targetOnline && target.getWorld() != null;
        var validation = tpaService.validateRequest(
            requester.getUniqueId(),
            targetOnline ? target.getUniqueId() : null,
            targetOnline,
            worldsValid,
            direction,
            now
        );
        if (!validation.allowed()) {
            requester.playSound(requester.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            requester.sendMessage(TextUtil.msg("<#F87171>" + validation.errorMessage()));
            return;
        }

        if (direction == EnderDriveTpaService.TpaDirection.TO_TARGET) {
            String blockReason = checkTeleportRestrictions(requester);
            if (blockReason != null) {
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + blockReason));
                return;
            }
            if (plugin.isInRinconada(target)) {
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] No puedes hacer TP a jugadores dentro de La Rinconada."));
                return;
            }
        } else {
            if (plugin.isInRinconada(requester)) {
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] No puedes pedir TP inverso mientras estás dentro de La Rinconada."));
                return;
            }
            if (isInPvpCombat(requester.getUniqueId())) {
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] Estás en combate PvP y no puedes invocar jugadores hacia ti."));
                return;
            }
            String targetBlock = checkTeleportRestrictions(target);
            if (targetBlock != null) {
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + target.getName() + " no puede viajar ahora: " + targetBlock));
                return;
            }
        }

        double fare = computeDistanceFare(requester.getLocation(), target.getLocation());
        if (!plugin.eco().has(requester, fare)) {
            requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] Necesitas <#FACC15>" + TextUtil.formatSoles(fare) + " <#F87171>para este viaje."));
            return;
        }

        tpaService.registerRequest(requester.getUniqueId(), requester.getName(), target.getUniqueId(), direction, fare, now);
        requester.closeInventory();
        requester.playSound(requester.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
        String dirLabel = direction == EnderDriveTpaService.TpaDirection.TO_REQUESTER ? "TP inverso" : "TP";
        requester.sendMessage(TextUtil.msg("<#4ADE80>[Ender Drive] Solicitud de " + dirLabel + " enviada a <#FACC15>" + target.getName()
            + " <#94A3B8>(Tarifa al aceptar: " + TextUtil.formatSoles(fare) + " · expira en 45s)."));

        target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
        Component prompt = direction == EnderDriveTpaService.TpaDirection.TO_REQUESTER
            ? TextUtil.msg("<#4ADE80>[Ender Drive] <#FACC15>" + requester.getName()
                + " <#CBD5E1>te pide teletransportarte <#C084FC>hacia su ubicación <#94A3B8>(TP inverso · sin costo para ti). ")
            : TextUtil.msg("<#4ADE80>[Ender Drive] <#FACC15>" + requester.getName()
                + " <#CBD5E1>quiere teletransportarse <#38BDF8>hacia ti<#CBD5E1>. ");
        Component acceptBtn = TextUtil.mm("<#4ADE80><bold>[✔ Aceptar]</bold>")
            .clickEvent(ClickEvent.runCommand("/tpaaceptar"))
            .hoverEvent(HoverEvent.showText(TextUtil.mm("<#CBD5E1>Ejecutar /tpaaceptar")));
        Component denyBtn = TextUtil.mm("<#F87171><bold>[✖ Rechazar]</bold>")
            .clickEvent(ClickEvent.runCommand("/tparechazar"))
            .hoverEvent(HoverEvent.showText(TextUtil.mm("<#CBD5E1>Ejecutar /tparechazar")));
        target.sendMessage(prompt.append(acceptBtn).append(TextUtil.mm(" ")).append(denyBtn)
            .append(TextUtil.mm(" <#94A3B8>(/tpaaceptar | /tparechazar)")));
    }

    public void acceptPendingTpa(Player target) {
        var reqOpt = tpaService.popValidPending(target.getUniqueId(), System.currentTimeMillis());
        if (reqOpt.isEmpty()) {
            target.sendMessage(TextUtil.msg("<#F87171>No tienes solicitudes de Ender Drive pendientes."));
            return;
        }
        var req = reqOpt.get();
        Player requester = Bukkit.getPlayer(req.requesterUuid());
        if (requester == null || !requester.isOnline() || requester.getWorld() == null) {
            target.sendMessage(TextUtil.msg("<#F87171>" + req.requesterName() + " ya se desconectó."));
            return;
        }

        if (req.isReverse()) {
            if (plugin.isInRinconada(requester)) {
                target.sendMessage(TextUtil.msg("<#F87171>No puedes aceptar el TP inverso porque " + requester.getName() + " está en La Rinconada."));
                return;
            }
            if (isInPvpCombat(requester.getUniqueId())) {
                target.sendMessage(TextUtil.msg("<#F87171>" + requester.getName() + " entró en combate PvP."));
                return;
            }
            String targetBlock = checkTeleportRestrictions(target);
            if (targetBlock != null) {
                target.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + targetBlock));
                requester.sendMessage(TextUtil.msg("<#F87171>El TP inverso de " + target.getName() + " fue cancelado: " + targetBlock));
                return;
            }
            if (req.price() > 0.0 && !plugin.eco().has(requester, req.price())) {
                target.sendMessage(TextUtil.msg("<#F87171>" + requester.getName() + " ya no tiene saldo suficiente para cubrir el viaje."));
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] Saldo insuficiente para cubrir el TP inverso."));
                return;
            }
            requester.sendMessage(TextUtil.msg("<#4ADE80>[Ender Drive] <#FACC15>" + target.getName() + " <#4ADE80>aceptó tu TP inverso (llega en 5s)."));
            beginWarmup(target, requester.getLocation().clone(), requester.getUniqueId(), requester.getUniqueId(),
                "Jugador " + requester.getName(), req.price(), null);
        } else {
            if (plugin.isInRinconada(target)) {
                target.sendMessage(TextUtil.msg("<#F87171>No puedes aceptar TP mientras estás dentro de La Rinconada."));
                return;
            }
            String block = checkTeleportRestrictions(requester);
            if (block != null) {
                requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + block));
                target.sendMessage(TextUtil.msg("<#F87171>El viaje de " + requester.getName() + " fue cancelado: " + block));
                return;
            }
            target.sendMessage(TextUtil.msg("<#4ADE80>[Ender Drive] Aceptaste el TP de <#FACC15>" + requester.getName() + "<#4ADE80> (llega en 5s)."));
            beginWarmup(requester, target.getLocation().clone(), target.getUniqueId(), requester.getUniqueId(),
                "Jugador " + target.getName(), req.price(), null);
        }
    }

    public void denyPendingTpa(Player target) {
        var reqOpt = tpaService.popValidPending(target.getUniqueId(), System.currentTimeMillis());
        if (reqOpt.isEmpty()) {
            target.sendMessage(TextUtil.msg("<#F87171>No tienes solicitudes de Ender Drive pendientes."));
            return;
        }
        var req = reqOpt.get();
        String kind = req.isReverse() ? "TP inverso" : "TP";
        target.sendMessage(TextUtil.msg("<#94A3B8>[Ender Drive] Solicitud de " + kind + " de " + req.requesterName() + " rechazada."));
        Player requester = Bukkit.getPlayer(req.requesterUuid());
        if (requester != null && requester.isOnline()) {
            requester.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + target.getName() + " rechazó tu solicitud de " + kind + "."));
        }
    }

    private void beginWarmup(Player p, Location dest, UUID tpaTargetUuid, UUID payerUuid, String label, double price, Runnable onComplete) {
        activeWarmups.put(p.getUniqueId(), new WarmupState(
            p.getUniqueId(), p.getLocation().clone(), dest, tpaTargetUuid, payerUuid, label, price, WARMUP_SECONDS, onComplete));
        p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.35f, 1.5f);
        String costInfo = p.getUniqueId().equals(payerUuid) ? TextUtil.formatSoles(price) : "Cubierto por invitación";
        p.sendMessage(TextUtil.msg("<#4ADE80>[Ender Drive] <#CBD5E1>Preparando TP a <#FACC15>" + label
            + " <#CBD5E1>(<#FACC15>" + costInfo + "<#CBD5E1>). Quédate quieto <#4ADE80>" + WARMUP_SECONDS + "s <#CBD5E1>sin recibir daño..."));
    }

    private void tickWarmups() {
        if (activeWarmups.isEmpty()) return;
        for (UUID uid : List.copyOf(activeWarmups.keySet())) {
            WarmupState st = activeWarmups.get(uid);
            if (st == null) continue;
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) {
                activeWarmups.remove(uid);
                continue;
            }
            if (!p.getWorld().equals(st.startLoc().getWorld())
                || p.getLocation().distanceSquared(st.startLoc()) > 0.45) {
                activeWarmups.remove(uid);
                p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] TP cancelado por movimiento (no se cobró nada)."));
                continue;
            }
            int nextSec = st.secondsLeft() - 1;
            if (nextSec > 0) {
                activeWarmups.put(uid, new WarmupState(
                    st.playerUuid(), st.startLoc(), st.destination(), st.tpaTargetUuid(), st.payerUuid(), st.destLabel(), st.price(), nextSec, st.onComplete()));
                p.sendActionBar(TextUtil.mm("<#4ADE80>⚡ Ender Drive → <#FACC15>" + st.destLabel()
                    + " <#CBD5E1>en <#38BDF8>" + nextSec + "s <#94A3B8>(no te muevas)"));
                p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1.0, 0), 14, 0.4, 0.6, 0.4, 0.1);
                continue;
            }

            // Warmup completed! Final restriction & Vault check
            activeWarmups.remove(uid);
            Location finalDest = st.destination();
            if (st.tpaTargetUuid() != null) {
                Player tpaTarget = Bukkit.getPlayer(st.tpaTargetUuid());
                if (tpaTarget == null || !tpaTarget.isOnline() || tpaTarget.getWorld() == null || plugin.isInRinconada(tpaTarget)) {
                    p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] El viaje fue cancelado porque el destino ya no está disponible."));
                    continue;
                }
                finalDest = tpaTarget.getLocation().clone();
            }
            String block = checkTeleportRestrictions(p);
            if (block != null) {
                p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] " + block));
                continue;
            }
            Player payer = st.payerUuid() != null ? Bukkit.getPlayer(st.payerUuid()) : p;
            if (st.price() > 0.0) {
                if (payer == null || !payer.isOnline() || !plugin.eco().has(payer, st.price()) || !plugin.eco().withdraw(payer, st.price())) {
                    p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] Saldo insuficiente al confirmar el viaje."));
                    if (payer != null && !payer.getUniqueId().equals(p.getUniqueId()) && payer.isOnline()) {
                        payer.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] Saldo insuficiente para cubrir el TP inverso."));
                    }
                    continue;
                }
                if (plugin.tinka() != null) plugin.tinka().recordEnderDriveFee(payer, st.price());
                plugin.db().saveBankTransfer(payer.getUniqueId(), payer.getName(), new UUID(0L, 0L), "Ender Drive", st.price(), "TP: " + st.destLabel());
                if (!payer.getUniqueId().equals(p.getUniqueId())) {
                    payer.sendMessage(TextUtil.msg("<#4ADE80>✔ [Ender Drive] <#FACC15>" + p.getName()
                        + " <#CBD5E1>llegó por TP inverso <#94A3B8>(-" + TextUtil.formatSoles(st.price()) + ")"));
                }
            }
            p.teleport(finalDest);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.1f);
            p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1.0, 0), 30, 0.5, 0.8, 0.5, 0.2);
            boolean selfPaid = payer != null && payer.getUniqueId().equals(p.getUniqueId()) && st.price() > 0.0;
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ [Ender Drive] Llegaste a <#FACC15>" + st.destLabel()
                + (selfPaid ? " <#94A3B8>(-" + TextUtil.formatSoles(st.price()) + ")" : "")));
            if (st.onComplete() != null) st.onComplete().run();
        }
    }

    private void tickGpsAndDiscovery() {
        long now = System.currentTimeMillis();
        Optional<Location> cucLocOpt = plugin.cucardas().getCucardasLocation();

        for (Player p : Bukkit.getOnlinePlayers()) {
            // Auto-discover Las Cucardas when player physically arrives within 80 blocks
            if (cucLocOpt.isPresent()) {
                Location cuc = cucLocOpt.get();
                if (cuc.getWorld().equals(p.getWorld())
                    && cuc.distanceSquared(p.getLocation()) <= 80.0 * 80.0
                    && !plugin.db().isCucardasDiscovered(p.getUniqueId())) {
                    plugin.db().updatePlayerColumn(p.getUniqueId(), "cucardas_discovered", 1);
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
                    p.sendMessage(TextUtil.msg("<#F472B6>♥ ¡Descubriste la Mega-Aldea \"Las Cucardas\"! <#CBD5E1>Tarifa reducida desbloqueada en <#4ADE80>Ender Drive<#CBD5E1>."));
                }
            }

            // Active Ubicatepe GPS tracker (do not overwrite Ender Drive warmup ActionBar)
            if (activeWarmups.containsKey(p.getUniqueId())) continue;
            GpsTarget gps = activeGpsByPlayer.get(p.getUniqueId());
            if (gps == null) continue;
            if (now > gps.expiresAtMs()) {
                activeGpsByPlayer.remove(p.getUniqueId());
                continue;
            }
            if (!p.getWorld().getName().equals(gps.world())) {
                p.sendActionBar(TextUtil.mm("<#FACC15>🧭 " + gps.label() + " <#94A3B8>está en el mundo <#38BDF8>" + gps.world()));
                continue;
            }
            double dx = gps.x() + 0.5 - p.getLocation().getX();
            double dz = gps.z() + 0.5 - p.getLocation().getZ();
            double dist = Math.hypot(dx, dz);
            if (dist <= 6.0) {
                activeGpsByPlayer.remove(p.getUniqueId());
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
                p.sendActionBar(TextUtil.mm("<#4ADE80>✔ ¡Llegaste a <#FACC15>" + gps.label() + "<#4ADE80>!"));
                continue;
            }
            String arrow = directionalArrow(p.getLocation().getYaw(), dx, dz);
            p.sendActionBar(TextUtil.mm("<#FACC15>🧭 " + gps.label() + " <#38BDF8>" + arrow + " " + Math.round(dist)
                + "m <#94A3B8>(X:" + gps.x() + " Z:" + gps.z() + ")"));
        }
    }

    private static String directionalArrow(float playerYaw, double dx, double dz) {
        double targetAngle = Math.toDegrees(Math.atan2(-dx, dz));
        double diff = ((targetAngle - playerYaw) % 360.0 + 540.0) % 360.0 - 180.0;
        if (diff >= -22.5 && diff < 22.5) return "⬆";
        if (diff >= 22.5 && diff < 67.5) return "↗";
        if (diff >= 67.5 && diff < 112.5) return "➡";
        if (diff >= 112.5 && diff < 157.5) return "↘";
        if (diff >= 157.5 || diff < -157.5) return "⬇";
        if (diff >= -157.5 && diff < -112.5) return "↙";
        if (diff >= -112.5 && diff < -67.5) return "⬅";
        return "↖";
    }

    // ==================== CUSTOMFRAMES SOFT BRIDGE ====================

    public boolean isCustomFramesReady() {
        return Bukkit.getPluginManager().isPluginEnabled("CustomFrames") && CustomFramesPlugin.get() != null;
    }

    public List<FrameRecord> listPlayerCustomFrames(UUID owner) {
        if (!isCustomFramesReady()) return List.of();
        return CustomFramesPlugin.get().frames().listPlayerFrames(owner);
    }

    public int getCustomFramesLimit(Player p) {
        if (!isCustomFramesReady()) return 2;
        return CustomFramesPlugin.get().frames().getLimitFor(p);
    }

    public void createCustomFrameFromPhone(Player p, String name, String url, int w, int h) {
        if (!isCustomFramesReady()) {
            p.sendMessage(TextUtil.msg("<#F87171>El plugin CustomFrames no está activo en este servidor."));
            return;
        }
        CustomFramesPlugin.get().frames().createFrame(p, name, url, w, h);
    }

    public void deleteCustomFrameFromPhone(Player p, String name) {
        if (!isCustomFramesReady()) return;
        CustomFramesPlugin.get().frames().deleteByOwnerAndName(p, name);
    }

    // ==================== LISTENERS (COMBAT TAG + WARMUP CANCEL) ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvpCombat(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker != null && !attacker.getUniqueId().equals(victim.getUniqueId())) {
            long until = System.currentTimeMillis() + PVP_COMBAT_LOCK_MS;
            pvpTaggedUntil.put(victim.getUniqueId(), until);
            pvpTaggedUntil.put(attacker.getUniqueId(), until);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageCancelsWarmup(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) {
            if (activeWarmups.remove(p.getUniqueId()) != null) {
                p.sendMessage(TextUtil.msg("<#F87171>[Ender Drive] TP cancelado al recibir daño (no se cobró nada)."));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMoveCancelsWarmup(PlayerMoveEvent event) {
        WarmupState st = activeWarmups.get(event.getPlayer().getUniqueId());
        if (st == null || event.getTo() == null) return;
        if (!event.getTo().getWorld().equals(st.startLoc().getWorld())
            || event.getTo().distanceSquared(st.startLoc()) > 0.45) {
            activeWarmups.remove(event.getPlayer().getUniqueId());
            event.getPlayer().sendMessage(TextUtil.msg("<#F87171>[Ender Drive] TP cancelado por movimiento (no se cobró nada)."));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID u = event.getPlayer().getUniqueId();
        activeWarmups.remove(u);
        activeGpsByPlayer.remove(u);
        tpaService.clearForPlayer(u);
        pvpTaggedUntil.remove(u);
    }

    private static String sanitize(String raw, int maxLen) {
        if (raw == null) return "";
        String clean = raw.replace('\n', ' ').replace('\r', ' ').replace("<", "").replace(">", "").trim();
        return clean.length() > maxLen ? clean.substring(0, maxLen) : clean;
    }
}
