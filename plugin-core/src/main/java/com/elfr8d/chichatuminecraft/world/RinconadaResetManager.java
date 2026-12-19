package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.session.ClipboardHolder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.FileInputStream;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Manages the 2 manual WorldEdit 7.4.6+ schematics (spawn_overworld.schem, campamento_rinconada.schem),
 * the 05:30 -> 06:00 AM PET daily reset warnings/evacuation, startup grave purge + camp re-paste,
 * and Mining Pass teleportation into Cúpula Blanca (Spec 05 §3 & §4).
 */
public final class RinconadaResetManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final Set<String> sentAlertsToday = new HashSet<>();
    private String trackedDay = "";
    private BukkitTask scheduleTask;

    public RinconadaResetManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        // Delayed startup routine: ensure daily caps + campamento_rinconada.schem + WG safe zone
        Bukkit.getScheduler().runTaskLater(plugin, this::onServerStartupCheck, 80L);
        scheduleTask = Bukkit.getScheduler().runTaskTimer(plugin, this::checkClock, 200L, 200L); // every 10s
    }

    public void stop() {
        if (scheduleTask != null) {
            scheduleTask.cancel();
            scheduleTask = null;
        }
    }

    private void onServerStartupCheck() {
        runStartupPasteAttempt(false);
    }

    private void runStartupPasteAttempt(boolean retry) {
        String today = plugin.currentDayKey();
        String lastReset = plugin.db().getKv("last_rinconada_reset_day").orElse("");
        File purgeFlag = new File(plugin.getDataFolder(), ".rinconada_purged");
        boolean forceFromPurge = purgeFlag.exists();
        if (forceFromPurge || !today.equals(lastReset)) {
            int purged = plugin.graves().purgeRinconadaGraves();
            plugin.db().resetAllDailyCaps(today);
            boolean pasted = pasteRinconadaCamp();
            if (pasted) {
                if (forceFromPurge) {
                    purgeFlag.delete();
                }
                plugin.db().setKv("last_rinconada_reset_day", today);
                plugin.getLogger().info("[La Rinconada] Rutina de arranque diario (" + today
                    + ", purgedFlag=" + forceFromPurge + "): lápidas purgadas=" + purged + ", Cúpula Blanca pegada=true");
            } else if (!retry) {
                plugin.getLogger().warning("[La Rinconada] No se pudo pegar campamento_rinconada.schem al primer intento; reintentando en 10s...");
                Bukkit.getScheduler().runTaskLater(plugin, () -> runStartupPasteAttempt(true), 200L);
            } else {
                plugin.getLogger().severe("[La Rinconada] Falló el reintento de pegado de campamento_rinconada.schem. Ejecuta /ctm pastecamp manualmente.");
            }
        } else {
            ensureCampRegionOnly();
        }
    }

    private void checkClock() {
        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        String dayKey = now.toLocalDate().toString();
        if (!dayKey.equals(trackedDay)) {
            trackedDay = dayKey;
            sentAlertsToday.clear();
        }

        int h = now.getHour();
        int m = now.getMinute();
        int s = now.getSecond();

        if (h == 5 && m == 30 && sentAlertsToday.add("05:30")) {
            Bukkit.broadcast(TextUtil.msg("<#F87171>⚠ [La Rinconada] En <#FACC15>30 minutos (6:00 AM PET) <#F87171>colapsará y se reiniciará la mina. Recoge tus cosas y lápidas: todo lo que quede dentro se perderá permanentemente."));
            if (plugin.announcements() != null) plugin.announcements().notifyExternalBroadcast();
            notifyRinconadaPlayers(Sound.BLOCK_BELL_USE);
        } else if (h == 5 && m == 45 && sentAlertsToday.add("05:45")) {
            Bukkit.broadcast(TextUtil.msg("<#F87171>⚠ [La Rinconada] Faltan <#FACC15>15 minutos <#F87171>para el reinicio de las 6:00 AM. Las lápidas no recogidas se perderán definitivamente."));
            if (plugin.announcements() != null) plugin.announcements().notifyExternalBroadcast();
            notifyRinconadaPlayers(Sound.BLOCK_BELL_USE);
        } else if (h == 5 && m == 50 && sentAlertsToday.add("05:50")) {
            Bukkit.broadcast(TextUtil.msg("<#F87171>⚠ [La Rinconada] Faltan <#FACC15>10 minutos <#F87171>para el reinicio diario."));
            if (plugin.announcements() != null) plugin.announcements().notifyExternalBroadcast();
            notifyRinconadaPlayers(Sound.BLOCK_BELL_USE);
        } else if (h == 5 && m == 55 && sentAlertsToday.add("05:55")) {
            Bukkit.broadcast(TextUtil.msg("<#F87171>⚠ [La Rinconada] ¡5 minutos para el colapso de la mina! Regresa al Spawn seguro."));
            if (plugin.announcements() != null) plugin.announcements().notifyExternalBroadcast();
            notifyRinconadaPlayers(Sound.BLOCK_NOTE_BLOCK_PLING);
        } else if (h == 5 && m == 59 && s < 45 && sentAlertsToday.add("05:59")) {
            Bukkit.broadcast(TextUtil.msg("<#F87171>⚠ [La Rinconada] ¡1 MINUTO! Evacuación automática a las 05:59:50 AM."));
            if (plugin.announcements() != null) plugin.announcements().notifyExternalBroadcast();
            notifyRinconadaPlayers(Sound.BLOCK_NOTE_BLOCK_PLING);
        } else if (h == 5 && m == 59 && s >= 50 && sentAlertsToday.add("05:59:50")) {
            evacuateRinconadaPlayers();
            plugin.getLogger().info("[La Rinconada] Evacuación 05:59:50 completada. Ejecutando cierre limpio para purga 06:00 AM...");
            Bukkit.getScheduler().runTaskLater(plugin, Bukkit::shutdown, 40L);
        }
    }

    private void notifyRinconadaPlayers(Sound sound) {
        World r = plugin.getRinconadaWorld();
        if (r == null) return;
        for (Player p : r.getPlayers()) {
            p.playSound(p.getLocation(), sound, 1.0f, 0.9f);
        }
    }

    public void evacuateRinconadaPlayers() {
        World r = plugin.getRinconadaWorld();
        if (r == null) return;
        Location spawn = getOverworldSpawn();
        for (Player p : r.getPlayers()) {
            p.teleport(spawn);
            p.sendMessage(TextUtil.msg("<#FACC15>❄ Fuiste evacuado al Spawn seguro antes del reinicio diario de La Rinconada."));
        }
    }

    public Location getOverworldSpawn() {
        String wName = plugin.getConfig().getString("spawn.world", "world");
        World w = Bukkit.getWorld(wName);
        if (w == null && !Bukkit.getWorlds().isEmpty()) {
            w = Bukkit.getWorlds().get(0);
        }
        return new Location(
            w,
            plugin.getConfig().getDouble("spawn.x", 0.5),
            plugin.getConfig().getDouble("spawn.y", 70.0),
            plugin.getConfig().getDouble("spawn.z", 0.5),
            (float) plugin.getConfig().getDouble("spawn.yaw", 0.0),
            (float) plugin.getConfig().getDouble("spawn.pitch", 0.0)
        );
    }

    public Location getRinconadaCampSpawn() {
        World r = plugin.getRinconadaWorld();
        if (r == null) return null;
        double cx = plugin.getConfig().getDouble("rinconada.camp_x", 0.0) + 0.5;
        double cy = plugin.getConfig().getDouble("rinconada.camp_y", 72.0) + 2.0;
        double cz = plugin.getConfig().getDouble("rinconada.camp_z", 0.0) - 2.5;
        return new Location(r, cx, cy, cz, 0f, 0f);
    }

    public Location getRinconadaCampCenter() {
        World r = plugin.getRinconadaWorld();
        if (r == null) return null;
        double cx = plugin.getConfig().getDouble("rinconada.camp_x", 0.0) + 0.5;
        double cy = plugin.getConfig().getDouble("rinconada.camp_y", 72.0) + 2.0;
        double cz = plugin.getConfig().getDouble("rinconada.camp_z", 0.0) + 0.5;
        return new Location(r, cx, cy, cz, 180f, 0f);
    }

    public void setOverworldSpawn(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        World w = loc.getWorld();
        plugin.getConfig().set("spawn.world", w.getName());
        plugin.getConfig().set("spawn.x", Math.round(loc.getX() * 100.0) / 100.0);
        plugin.getConfig().set("spawn.y", Math.round(loc.getY() * 100.0) / 100.0);
        plugin.getConfig().set("spawn.z", Math.round(loc.getZ() * 100.0) / 100.0);
        plugin.getConfig().set("spawn.yaw", Math.round(loc.getYaw() * 10.0) / 10.0);
        plugin.getConfig().set("spawn.pitch", Math.round(loc.getPitch() * 10.0) / 10.0);
        plugin.saveConfig();

        w.setSpawnLocation(loc);
        if (plugin.wg().isAvailable()) {
            plugin.wg().createSafeZone(
                w,
                "ctm_spawn_overworld",
                BlockVector3.at(loc.getBlockX() - 40, w.getMinHeight(), loc.getBlockZ() - 40),
                BlockVector3.at(loc.getBlockX() + 40, w.getMaxHeight() - 1, loc.getBlockZ() + 40)
            );
        }
    }

    public boolean teleportToRinconada(Player p) {
        World r = plugin.getRinconadaWorld();
        if (r == null) {
            p.sendMessage(TextUtil.msg("<#F87171>La dimensión ctm:la_rinconada no está cargada aún."));
            return false;
        }
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        String today = plugin.currentDayKey();
        if (!today.equals(profile.miningPassDay()) && profile.rankLevel() < 5 && !p.hasPermission("ctm.admin")) {
            p.sendMessage(TextUtil.msg("<#F87171>Necesitas un <#38BDF8>Pase Minero <#F87171>activo hoy. Cómpralo en <#FACC15>/boss<#F87171>."));
            return false;
        }
        Location dest = getRinconadaCampSpawn();
        p.teleport(dest);
        p.playSound(dest, Sound.BLOCK_PORTAL_TRAVEL, 0.5f, 1.2f);
        p.getWorld().spawnParticle(Particle.END_ROD, dest.clone().add(0, 1.0, 0), 20, 0.5, 0.8, 0.5, 0.04);
        p.sendMessage(TextUtil.msg("<#38BDF8>❄ Bienvenido al Campamento Base <#F8FAFC>\"Cúpula Blanca\" <#38BDF8>en La Rinconada. Habla con <#FACC15>La Paisana Jacinta<#38BDF8>."));
        return true;
    }

    public String getCountdownTo6Am() {
        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        int resetH = plugin.getConfig().getInt("rinconada.reset_hour", 6);
        int resetM = plugin.getConfig().getInt("rinconada.reset_minute", 0);
        ZonedDateTime next = now.with(LocalTime.of(resetH, resetM, 0));
        if (!next.isAfter(now)) {
            next = next.plusDays(1);
        }
        long sec = Duration.between(now, next).getSeconds();
        return TextUtil.formatDuration(sec);
    }

    public boolean pasteRinconadaCamp() {
        World r = plugin.getRinconadaWorld();
        if (r == null) {
            plugin.getLogger().warning("[La Rinconada] Dimensión ctm:la_rinconada no encontrada al intentar pegar campamento_rinconada.schem");
            return false;
        }
        int cx = plugin.getConfig().getInt("rinconada.camp_x", 0);
        int cz = plugin.getConfig().getInt("rinconada.camp_z", 0);
        int surfaceY = Math.max(70, Math.min(130, r.getHighestBlockYAt(cx, cz) + 1));
        plugin.getConfig().set("rinconada.camp_y", surfaceY);
        plugin.saveConfig();

        File schem = new File(plugin.getDataFolder().getParentFile(), "WorldEdit/schematics/campamento_rinconada.schem");
        // campamento_rinconada.schem is 40x51x38 with WEOffset=(0,0,0), so paste at (cx-20, surfaceY, cz-19)
        // to place the exact interior center of the White Dome at (cx, surfaceY+2, cz)!
        boolean pasted = pasteSchematic(r, schem, cx - 20, surfaceY, cz - 19);
        // Stone plinth underneath so edges never float on mountain slopes
        for (int dx = -22; dx <= 22; dx++) {
            for (int dz = -22; dz <= 22; dz++) {
                if (dx * dx + dz * dz <= 484) {
                    for (int dy = 1; dy <= 5; dy++) {
                        var b = r.getBlockAt(cx + dx, surfaceY - dy, cz + dz);
                        if (b.getType().isAir() || b.isLiquid()) {
                            b.setType(Material.DEEPSLATE, false);
                        }
                    }
                }
            }
        }
        ensureCampRegionOnly();
        if (plugin.npcs() != null) {
            plugin.npcs().spawnOrUpdateJacinta();
        }
        return pasted;
    }

    public void ensureCampRegionOnly() {
        World r = plugin.getRinconadaWorld();
        if (r == null || !plugin.wg().isAvailable()) return;
        int cx = plugin.getConfig().getInt("rinconada.camp_x", 0);
        int cz = plugin.getConfig().getInt("rinconada.camp_z", 0);
        int rad = Math.max(22, plugin.getConfig().getInt("rinconada.safe_radius", 22));
        plugin.wg().createSafeZone(
            r,
            "ctm_rinconada_camp",
            BlockVector3.at(cx - rad, r.getMinHeight(), cz - rad),
            BlockVector3.at(cx + rad, r.getMaxHeight() - 1, cz + rad)
        );
    }

    public boolean pasteSpawnSchematic() {
        return pasteSpawnSchematicAt(getOverworldSpawn());
    }

    public boolean pasteSpawnSchematicAt(Location target) {
        if (target == null || target.getWorld() == null) return false;
        World w = target.getWorld();
        File schem = new File(plugin.getDataFolder().getParentFile(), "WorldEdit/schematics/spawn_overworld.schem");
        boolean ok = pasteSchematic(w, schem, target.getBlockX(), target.getBlockY(), target.getBlockZ());
        if (ok) {
            setOverworldSpawn(target.clone().add(0.5, 1.0, 0.5));
            if (plugin.npcs() != null) {
                plugin.npcs().spawnOrUpdatePedro();
            }
        }
        return ok;
    }

    public boolean pasteSchematic(World world, File file, int x, int y, int z) {
        if (!Bukkit.getPluginManager().isPluginEnabled("WorldEdit")) {
            plugin.getLogger().warning("WorldEdit no está disponible para pegar " + file.getName());
            return false;
        }
        if (!file.exists()) {
            plugin.getLogger().warning("Schematic no encontrado: " + file.getAbsolutePath());
            return false;
        }
        try {
            ClipboardFormat format = ClipboardFormats.findByFile(file);
            if (format == null) return false;
            Clipboard clipboard;
            try (ClipboardReader reader = format.getReader(new FileInputStream(file))) {
                clipboard = reader.read();
            }
            try (EditSession session = WorldEdit.getInstance().newEditSession(BukkitAdapter.adapt(world))) {
                Operation op = new ClipboardHolder(clipboard)
                    .createPaste(session)
                    .to(BlockVector3.at(x, y, z))
                    .ignoreAirBlocks(false)
                    .build();
                Operations.complete(op);
            }
            plugin.getLogger().info("[WorldEdit] Schematic pegado correctamente: " + file.getName() + " en " + world.getName() + " (" + x + "," + y + "," + z + ")");
            return true;
        } catch (Throwable t) {
            plugin.getLogger().warning("Error pegando schematic " + file.getName() + ": " + t.getMessage());
            return false;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaTeleportGuard(PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        if (p.hasPermission("ctm.admin")) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) return;

        boolean fromRinc = plugin.isRinconada(from.getWorld());
        boolean toRinc = plugin.isRinconada(to.getWorld());

        // Block sneaking INTO La Rinconada via /home, /tpa, /team home without active Mining Pass
        if (!fromRinc && toRinc) {
            var profile = plugin.db().getPlayerProfile(p.getUniqueId());
            String today = plugin.currentDayKey();
            if (!today.equals(profile.miningPassDay()) && profile.rankLevel() < 5) {
                event.setCancelled(true);
                p.sendMessage(TextUtil.msg("<#F87171>Necesitas un <#38BDF8>Pase Minero <#F87171>activo hoy para entrar a La Rinconada (/boss)."));
            }
            return;
        }

        // Block escaping La Rinconada from outside the safe White Dome via non-plugin teleports (/home, /spawn, /team home)
        if (fromRinc && !toRinc && event.getCause() == PlayerTeleportEvent.TeleportCause.COMMAND) {
            if (!plugin.soroche().isInSafeCamp(from)) {
                event.setCancelled(true);
                p.sendMessage(TextUtil.msg("<#F87171>No puedes teletransportarte fuera de La Rinconada desde la mina. Vuelve a la Cúpula Blanca o usa a La Paisana Jacinta."));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaCommandGuard(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (p.hasPermission("ctm.admin")) return;
        String msg = event.getMessage().trim().toLowerCase();
        String root = msg.split("\\s+")[0];

        if (plugin.isInRinconada(p)) {
            if (root.equals("/sethome") || root.equals("/esethome") || msg.startsWith("/team sethome") || msg.startsWith("/team setwarp")) {
                event.setCancelled(true);
                p.sendMessage(TextUtil.msg("<#F87171>No puedes fijar homes o warps dentro de La Rinconada (se reinicia cada día a las 6:00 AM)."));
                return;
            }
            if (!plugin.soroche().isInSafeCamp(p.getLocation())) {
                if (root.equals("/home") || root.equals("/ehome") || root.equals("/spawn") || root.equals("/tpa")
                        || root.equals("/etpa") || msg.startsWith("/team home") || msg.startsWith("/team warp")) {
                    event.setCancelled(true);
                    p.sendMessage(TextUtil.msg("<#F87171>No puedes usar teletransporte fuera de la Cúpula Blanca en La Rinconada."));
                }
            }
        } else if (plugin.phone() != null && plugin.phone().isInPvpCombat(p.getUniqueId())) {
            if (root.equals("/home") || root.equals("/ehome") || root.equals("/spawn") || root.equals("/tpa")
                    || root.equals("/etpa") || msg.startsWith("/team home") || msg.startsWith("/team warp")) {
                event.setCancelled(true);
                p.sendMessage(TextUtil.msg("<#F87171>No puedes usar teletransporte mientras estás en combate PvP."));
            }
        }
    }

    public void triggerTestReset(CommandSender sender) {
        evacuateRinconadaPlayers();
        int purged = plugin.graves().purgeRinconadaGraves();
        plugin.db().resetAllDailyCaps(plugin.currentDayKey());
        boolean pasted = pasteRinconadaCamp();
        plugin.db().setKv("last_rinconada_reset_day", plugin.currentDayKey());
        sender.sendMessage(TextUtil.msg("<#4ADE80>✔ Test reset de La Rinconada ejecutado: lápidas purgadas=" + purged
            + ", campamento_rinconada.schem pegado=" + pasted + ", región WorldGuard ctm_rinconada_camp activa."));
    }
}
