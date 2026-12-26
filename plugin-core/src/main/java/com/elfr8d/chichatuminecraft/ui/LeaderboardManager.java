package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 2 Floating Hologram Leaderboards (TextDisplay + per-player private "TU POSICIÓN" display):
 * - Categories: soles (Top Millonarios), jefes (Top Cazadores de Jefes), jobs (Top Chambas)
 * - Managed via /ctm settop <soles|jefes|jobs> and /ctm removetop <soles|jefes|jobs>
 * - Persisted in SQLite server_kv (top_loc_<category>) and auto-restored on chunk/entity load.
 */
public final class LeaderboardManager implements Listener {

    public static final List<String> CATEGORIES = List.of("soles", "jefes", "jobs");
    public static final double PERSONAL_FOOTER_RANGE = 80.0;
    public static final double PERSONAL_FOOTER_RANGE_SQ = PERSONAL_FOOTER_RANGE * PERSONAL_FOOTER_RANGE;
    public static final float BOARD_VIEW_RANGE = 2.0f;
    private static final double TELEPORT_REFRESH_DIST_SQ = 256.0;

    public record SavedBoardLocation(String worldName, double x, double y, double z) {
        public int chunkX() {
            return ((int) Math.floor(x)) >> 4;
        }

        public int chunkZ() {
            return ((int) Math.floor(z)) >> 4;
        }

        public boolean isInChunk(String world, int cx, int cz) {
            return world != null && worldName.equals(world) && chunkX() == cx && chunkZ() == cz;
        }

        public double distanceSquared(double px, double py, double pz) {
            double dx = x - px;
            double dy = y - py;
            double dz = z - pz;
            return dx * dx + dy * dy + dz * dz;
        }

        public boolean isWithinPersonalRange(String world, double px, double py, double pz) {
            return world != null && worldName.equals(world) && distanceSquared(px, py, pz) <= PERSONAL_FOOTER_RANGE_SQ;
        }

        public String serialize() {
            return worldName + "," + String.format(Locale.US, "%.2f,%.2f,%.2f", x, y, z);
        }

        public static SavedBoardLocation parse(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String[] parts = raw.split(",");
            if (parts.length < 4) return null;
            String world = parts[0].trim();
            if (world.isEmpty()) return null;
            try {
                double x = Double.parseDouble(parts[1].trim());
                double y = Double.parseDouble(parts[2].trim());
                double z = Double.parseDouble(parts[3].trim());
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
                return new SavedBoardLocation(world, x, y, z);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey boardTagKey;
    private final Map<String, SavedBoardLocation> savedLocations = new ConcurrentHashMap<>();
    private final Map<String, TextDisplay> mainBoards = new ConcurrentHashMap<>();
    // category -> (playerUuid -> private personal rank TextDisplay)
    private final Map<String, Map<UUID, TextDisplay>> personalFooters = new ConcurrentHashMap<>();
    private BukkitTask refreshTask;

    public LeaderboardManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.boardTagKey = new NamespacedKey(plugin, "leaderboard_board");
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            reloadSavedLocations();
            respawnLoadedBoards();
            refreshAll();
        }, 40L);
        this.refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 200L, 600L);
    }

    public void stop() {
        if (this.refreshTask != null) {
            this.refreshTask.cancel();
            this.refreshTask = null;
        }
        for (TextDisplay td : mainBoards.values()) {
            if (td != null && td.isValid()) td.remove();
        }
        mainBoards.clear();
        for (var map : personalFooters.values()) {
            for (TextDisplay td : map.values()) {
                if (td != null && td.isValid()) td.remove();
            }
            map.clear();
        }
        personalFooters.clear();
    }

    public void reload() {
        reloadSavedLocations();
        for (String cat : CATEGORIES) {
            removeCategoryEntities(cat, savedLocations.get(cat));
        }
        respawnLoadedBoards();
        refreshAll();
    }

    public boolean setLeaderboardLocation(String rawCategory, Location loc) {
        String cat = rawCategory == null ? "" : rawCategory.toLowerCase(Locale.ROOT);
        if (!CATEGORIES.contains(cat) || loc == null || loc.getWorld() == null) return false;

        SavedBoardLocation previous = savedLocations.get(cat);
        SavedBoardLocation saved = new SavedBoardLocation(loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ());
        plugin.db().setKv("top_loc_" + cat, saved.serialize());
        savedLocations.put(cat, saved);

        removeCategoryEntities(cat, previous);
        if (loc.getWorld().isChunkLoaded(saved.chunkX(), saved.chunkZ())) {
            ensureMainBoardSpawned(cat, saved, loc.getWorld());
            refreshCategory(cat);
        }
        return true;
    }

    public boolean removeLeaderboard(String rawCategory) {
        String cat = rawCategory == null ? "" : rawCategory.toLowerCase(Locale.ROOT);
        if (!CATEGORIES.contains(cat)) return false;
        SavedBoardLocation previous = savedLocations.remove(cat);
        plugin.db().setKv("top_loc_" + cat, "");
        removeCategoryEntities(cat, previous);
        return true;
    }

    private void reloadSavedLocations() {
        savedLocations.clear();
        for (String cat : CATEGORIES) {
            String raw = plugin.db().getKv("top_loc_" + cat).orElse("");
            SavedBoardLocation parsed = SavedBoardLocation.parse(raw);
            if (parsed != null) {
                savedLocations.put(cat, parsed);
            }
        }
    }

    private void respawnLoadedBoards() {
        for (String cat : CATEGORIES) {
            SavedBoardLocation saved = savedLocations.get(cat);
            if (saved == null) continue;
            World w = Bukkit.getWorld(saved.worldName());
            if (w == null || !w.isChunkLoaded(saved.chunkX(), saved.chunkZ())) continue;
            ensureMainBoardSpawned(cat, saved, w);
        }
    }

    private void removeCategoryEntities(String cat, SavedBoardLocation locHint) {
        detachCategoryEntities(cat, true);
        if (locHint != null) {
            World w = Bukkit.getWorld(locHint.worldName());
            if (w != null && w.isChunkLoaded(locHint.chunkX(), locHint.chunkZ())) {
                purgeOrphansInChunk(w.getChunkAt(locHint.chunkX(), locHint.chunkZ()), cat, null, List.of());
            }
        }
    }

    private void detachCategoryEntities(String cat, boolean removeEntities) {
        TextDisplay main = mainBoards.remove(cat);
        if (removeEntities && main != null && main.isValid()) main.remove();
        Map<UUID, TextDisplay> pf = personalFooters.remove(cat);
        if (pf != null) {
            if (removeEntities) {
                for (TextDisplay td : pf.values()) {
                    if (td != null && td.isValid()) td.remove();
                }
            }
            pf.clear();
        }
    }

    private void purgeOrphansInChunk(Chunk chunk, String cat, TextDisplay keepMain, Collection<TextDisplay> keepPersonal) {
        String mainTag = "main:" + cat;
        String personalPrefix = "personal:" + cat + ":";
        for (Entity entity : chunk.getEntities()) {
            if (!(entity instanceof TextDisplay td)) continue;
            String tag = td.getPersistentDataContainer().get(boardTagKey, PersistentDataType.STRING);
            if (tag == null) continue;
            if (!tag.equals(mainTag) && !tag.startsWith(personalPrefix)) continue;
            if (keepMain != null && td.getUniqueId().equals(keepMain.getUniqueId())) continue;
            boolean keep = false;
            if (keepPersonal != null) {
                for (TextDisplay ptd : keepPersonal) {
                    if (ptd != null && td.getUniqueId().equals(ptd.getUniqueId())) {
                        keep = true;
                        break;
                    }
                }
            }
            if (!keep && td.isValid()) {
                td.remove();
            }
        }
    }

    private TextDisplay ensureMainBoardSpawned(String cat, SavedBoardLocation saved, World w) {
        TextDisplay existing = mainBoards.get(cat);
        if (existing != null && existing.isValid()) {
            return existing;
        }
        Map<UUID, TextDisplay> pfMap = personalFooters.get(cat);
        purgeOrphansInChunk(
            w.getChunkAt(saved.chunkX(), saved.chunkZ()),
            cat,
            null,
            pfMap != null ? pfMap.values() : List.of()
        );
        Location mainLoc = new Location(w, saved.x(), saved.y() + 1.45, saved.z());
        String tag = "main:" + cat;
        TextDisplay td = w.spawn(mainLoc, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setShadowed(true);
            d.setSeeThrough(false);
            d.setViewRange(BOARD_VIEW_RANGE);
            d.setLineWidth(240);
            d.setBackgroundColor(Color.fromARGB(185, 11, 14, 22));
            d.getPersistentDataContainer().set(boardTagKey, PersistentDataType.STRING, tag);
            d.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new AxisAngle4f(0f, 0f, 1f, 0f),
                new Vector3f(1.05f, 1.05f, 1.05f),
                new AxisAngle4f(0f, 0f, 1f, 0f)
            ));
        });
        mainBoards.put(cat, td);
        personalFooters.computeIfAbsent(cat, k -> new ConcurrentHashMap<>());
        return td;
    }

    public void refreshAll() {
        // Sync online balances into SQLite before computing Top Soles
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.db().updatePlayerColumn(p.getUniqueId(), "cached_soles", plugin.eco().getBalance(p));
        }
        for (String cat : CATEGORIES) {
            refreshCategory(cat);
        }
    }

    private void refreshForPlayer(UUID uid) {
        Player p = Bukkit.getPlayer(uid);
        if (p == null || !p.isOnline()) return;
        Location pLoc = p.getLocation();
        World pWorld = pLoc.getWorld();
        if (pWorld == null) return;

        plugin.db().updatePlayerColumn(uid, "cached_soles", plugin.eco().getBalance(p));
        String worldName = pWorld.getName();
        for (String cat : CATEGORIES) {
            SavedBoardLocation saved = savedLocations.get(cat);
            if (saved == null) continue;
            if (!saved.isWithinPersonalRange(worldName, pLoc.getX(), pLoc.getY(), pLoc.getZ())) continue;
            World boardWorld = Bukkit.getWorld(saved.worldName());
            if (boardWorld == null || !boardWorld.isChunkLoaded(saved.chunkX(), saved.chunkZ())) continue;
            refreshCategory(cat);
        }
    }

    private void refreshCategory(String cat) {
        SavedBoardLocation saved = savedLocations.get(cat);
        if (saved == null) return;
        World w = Bukkit.getWorld(saved.worldName());
        if (w == null || !w.isChunkLoaded(saved.chunkX(), saved.chunkZ())) {
            detachCategoryEntities(cat, false);
            return;
        }

        TextDisplay main = ensureMainBoardSpawned(cat, saved, w);
        if (main == null || !main.isValid()) return;

        List<DatabaseManager.LeaderboardEntry> all = switch (cat) {
            case "soles" -> plugin.db().getTopSoles(200);
            case "jefes" -> plugin.db().getTopBossKills(200);
            case "jobs" -> plugin.db().getTopJobLevels(200);
            default -> List.of();
        };

        String header = switch (cat) {
            case "soles" -> "<white><image:ctm:mi_trofeo_oro></white> <#FACC15><bold>TOP MILLONARIOS (S/)</bold> <white><image:ctm:mi_sol></white>\n<#94A3B8>CLASIFICACIÓN GLOBAL\n";
            case "jefes" -> "<white><image:ctm:mi_espada></white> <#F87171><bold>TOP CAZADORES DE JEFES</bold> <white><image:ctm:mi_jefe></white>\n<#94A3B8>CLASIFICACIÓN GLOBAL\n";
            default -> "<white><image:ctm:mi_job></white> <#4ADE80><bold>TOP CHAMBAS (NIVEL)</bold> <white><image:ctm:mi_trofeo_oro></white>\n<#94A3B8>CLASIFICACIÓN GLOBAL\n";
        };

        StringBuilder sb = new StringBuilder(header);
        sb.append("<#334155>────────────────────────\n");
        if (all.isEmpty()) {
            sb.append("<#94A3B8>Aún sin registros.\n");
        } else {
            int max = Math.min(10, all.size());
            for (int i = 0; i < max; i++) {
                var e = all.get(i);
                String rankPrefix = switch (i) {
                    case 0 -> "<#FACC15><bold>#1</bold> <white><image:ctm:mi_trofeo_oro></white> <#FEF08A>";
                    case 1 -> "<#E2E8F0><bold>#2</bold> <white><image:ctm:mi_trofeo_plata></white> <#E2E8F0>";
                    case 2 -> "<#FB923C><bold>#3</bold> <white><image:ctm:mi_trofeo_bronce></white> <#FDBA74>";
                    default -> "<#94A3B8>#" + (i + 1) + "  <#CBD5E1>";
                };
                sb.append(rankPrefix).append(e.name()).append("  ").append(formatValue(cat, e.value())).append("\n");
            }
        }
        main.text(TextUtil.mm(sb.toString().trim()));

        // Per-player private "TU POSICIÓN" display floating neatly below main board
        Location personalLoc = new Location(w, saved.x(), saved.y() + 0.72, saved.z());
        Map<UUID, TextDisplay> pfMap = personalFooters.computeIfAbsent(cat, k -> new ConcurrentHashMap<>());

        // Prune footers for players who went offline, changed world, or left range
        Iterator<Map.Entry<UUID, TextDisplay>> it = pfMap.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, TextDisplay> entry = it.next();
            Player online = Bukkit.getPlayer(entry.getKey());
            boolean keep = false;
            if (online != null && online.isOnline()) {
                Location pLoc = online.getLocation();
                World pWorld = pLoc.getWorld();
                keep = pWorld != null && saved.isWithinPersonalRange(pWorld.getName(), pLoc.getX(), pLoc.getY(), pLoc.getZ());
            }
            if (!keep) {
                TextDisplay old = entry.getValue();
                if (old != null && old.isValid()) old.remove();
                it.remove();
            }
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            Location pLoc = p.getLocation();
            World pWorld = pLoc.getWorld();
            if (pWorld == null || !saved.isWithinPersonalRange(pWorld.getName(), pLoc.getX(), pLoc.getY(), pLoc.getZ())) {
                TextDisplay old = pfMap.remove(p.getUniqueId());
                if (old != null && old.isValid()) old.remove();
                continue;
            }
            int pos = -1;
            double val = 0.0;
            String uidStr = p.getUniqueId().toString();
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).uuid().equals(uidStr)) {
                    pos = i + 1;
                    val = all.get(i).value();
                    break;
                }
            }
            Component personalText = TextUtil.mm(
                "<#F8FAFC><bold>TU POSICIÓN</bold>\n"
                + "<#FACC15>#" + (pos > 0 ? pos : "-") + " <#CBD5E1>" + p.getName() + "  " + formatValue(cat, val)
            );
            String personalTag = "personal:" + cat + ":" + uidStr;
            TextDisplay ptd = pfMap.get(p.getUniqueId());
            if (ptd == null || !ptd.isValid()) {
                ptd = w.spawn(personalLoc, TextDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setVisibleByDefault(false);
                    d.setBillboard(Display.Billboard.VERTICAL);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setShadowed(true);
                    d.setSeeThrough(false);
                    d.setViewRange(BOARD_VIEW_RANGE);
                    d.setBackgroundColor(Color.fromARGB(200, 18, 24, 38));
                    d.getPersistentDataContainer().set(boardTagKey, PersistentDataType.STRING, personalTag);
                    d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(1.0f, 1.0f, 1.0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                    ));
                });
                p.showEntity(plugin, ptd);
                pfMap.put(p.getUniqueId(), ptd);
            } else if (!p.canSee(ptd)) {
                p.showEntity(plugin, ptd);
            }
            ptd.text(personalText);
        }
    }

    private String formatValue(String cat, double val) {
        return switch (cat) {
            case "soles" -> "<#4ADE80>" + TextUtil.formatSoles(val) + " <white><image:ctm:mi_sol></white>";
            case "jefes" -> "<#F87171>" + (int) Math.round(val) + " <white><image:ctm:mi_espada></white>";
            default -> "<#38BDF8>Nv." + (int) Math.round(val) + " <white><image:ctm:mi_job></white>";
        };
    }

    private void scheduleChunkRestore(String worldName, int cx, int cz, long delayTicks) {
        for (String cat : CATEGORIES) {
            SavedBoardLocation saved = savedLocations.get(cat);
            if (saved == null || !saved.isInChunk(worldName, cx, cz)) continue;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                SavedBoardLocation current = savedLocations.get(cat);
                if (current == null || !current.isInChunk(worldName, cx, cz)) return;
                World w = Bukkit.getWorld(current.worldName());
                if (w == null || !w.isChunkLoaded(current.chunkX(), current.chunkZ())) return;
                ensureMainBoardSpawned(cat, current, w);
                refreshCategory(cat);
            }, delayTicks);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        scheduleChunkRestore(event.getWorld().getName(), event.getChunk().getX(), event.getChunk().getZ(), 2L);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        scheduleChunkRestore(event.getWorld().getName(), event.getChunk().getX(), event.getChunk().getZ(), 1L);
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        String worldName = event.getWorld().getName();
        int cx = event.getChunk().getX();
        int cz = event.getChunk().getZ();
        for (String cat : CATEGORIES) {
            SavedBoardLocation saved = savedLocations.get(cat);
            if (saved != null && saved.isInChunk(worldName, cx, cz)) {
                detachCategoryEntities(cat, false);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshForPlayer(uid), 20L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshForPlayer(uid), 80L);
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshForPlayer(uid), 10L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshForPlayer(uid), 10L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to == null || to.getWorld() == null) return;
        Location from = event.getFrom();
        boolean worldChanged = from.getWorld() == null || !from.getWorld().equals(to.getWorld());
        if (worldChanged || from.distanceSquared(to) >= TELEPORT_REFRESH_DIST_SQ) {
            UUID uid = event.getPlayer().getUniqueId();
            Bukkit.getScheduler().runTaskLater(plugin, () -> refreshForPlayer(uid), 10L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        for (var map : personalFooters.values()) {
            TextDisplay td = map.remove(uid);
            if (td != null && td.isValid()) td.remove();
        }
    }
}
