package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 2 Floating Hologram Leaderboards (TextDisplay + per-player private "TU POSICIÓN" display):
 * - Categories: soles (Top Millonarios), jefes (Top Cazadores de Jefes), jobs (Top Chambas)
 * - Managed via /ctm settop <soles|jefes|jobs> and /ctm removetop <soles|jefes|jobs>
 * - Persisted in SQLite server_kv (top_loc_<category>).
 */
public final class LeaderboardManager implements Listener {

    public static final List<String> CATEGORIES = List.of("soles", "jefes", "jobs");

    private final ChichaTuMinecraftCore plugin;
    private final Map<String, TextDisplay> mainBoards = new ConcurrentHashMap<>();
    // category -> (playerUuid -> private personal rank TextDisplay)
    private final Map<String, Map<UUID, TextDisplay>> personalFooters = new ConcurrentHashMap<>();
    private BukkitTask refreshTask;

    public LeaderboardManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            respawnAllSaved();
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

    public boolean setLeaderboardLocation(String rawCategory, Location loc) {
        String cat = rawCategory == null ? "" : rawCategory.toLowerCase(Locale.ROOT);
        if (!CATEGORIES.contains(cat) || loc == null || loc.getWorld() == null) return false;

        String serialized = loc.getWorld().getName() + ","
            + String.format(Locale.US, "%.2f,%.2f,%.2f", loc.getX(), loc.getY(), loc.getZ());
        plugin.db().setKv("top_loc_" + cat, serialized);
        removeCategoryEntities(cat);
        spawnCategoryBoard(cat, loc);
        refreshCategory(cat);
        return true;
    }

    public boolean removeLeaderboard(String rawCategory) {
        String cat = rawCategory == null ? "" : rawCategory.toLowerCase(Locale.ROOT);
        if (!CATEGORIES.contains(cat)) return false;
        plugin.db().setKv("top_loc_" + cat, "");
        removeCategoryEntities(cat);
        return true;
    }

    private void removeCategoryEntities(String cat) {
        TextDisplay main = mainBoards.remove(cat);
        if (main != null && main.isValid()) main.remove();
        Map<UUID, TextDisplay> pf = personalFooters.remove(cat);
        if (pf != null) {
            for (TextDisplay td : pf.values()) {
                if (td != null && td.isValid()) td.remove();
            }
        }
    }

    private void respawnAllSaved() {
        for (String cat : CATEGORIES) {
            Location loc = loadLocation(cat);
            if (loc != null) {
                removeCategoryEntities(cat);
                spawnCategoryBoard(cat, loc);
            }
        }
    }

    private Location loadLocation(String cat) {
        String raw = plugin.db().getKv("top_loc_" + cat).orElse("");
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(",");
        if (parts.length < 4) return null;
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return null;
        try {
            return new Location(w, Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void spawnCategoryBoard(String cat, Location baseLoc) {
        World w = baseLoc.getWorld();
        if (w == null) return;
        Location mainLoc = baseLoc.clone().add(0, 1.45, 0);
        TextDisplay td = w.spawn(mainLoc, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setShadowed(true);
            d.setLineWidth(240);
            d.setBackgroundColor(Color.fromARGB(185, 11, 14, 22));
            d.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new AxisAngle4f(0f, 0f, 1f, 0f),
                new Vector3f(1.05f, 1.05f, 1.05f),
                new AxisAngle4f(0f, 0f, 1f, 0f)
            ));
        });
        mainBoards.put(cat, td);
        personalFooters.put(cat, new ConcurrentHashMap<>());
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

    private void refreshCategory(String cat) {
        TextDisplay main = mainBoards.get(cat);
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
        Location baseLoc = loadLocation(cat);
        if (baseLoc == null || baseLoc.getWorld() == null) return;
        Location personalLoc = baseLoc.clone().add(0, 0.72, 0);
        Map<UUID, TextDisplay> pfMap = personalFooters.computeIfAbsent(cat, k -> new ConcurrentHashMap<>());

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(baseLoc.getWorld())) {
                TextDisplay old = pfMap.remove(p.getUniqueId());
                if (old != null && old.isValid()) old.remove();
                continue;
            }
            int pos = -1;
            double val = 0.0;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).uuid().equals(p.getUniqueId().toString())) {
                    pos = i + 1;
                    val = all.get(i).value();
                    break;
                }
            }
            Component personalText = TextUtil.mm(
                "<#F8FAFC><bold>TU POSICIÓN</bold>\n"
                + "<#FACC15>#" + (pos > 0 ? pos : "-") + " <#CBD5E1>" + p.getName() + "  " + formatValue(cat, val)
            );
            TextDisplay ptd = pfMap.get(p.getUniqueId());
            if (ptd == null || !ptd.isValid()) {
                ptd = baseLoc.getWorld().spawn(personalLoc, TextDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setVisibleByDefault(false);
                    d.setBillboard(Display.Billboard.VERTICAL);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setShadowed(true);
                    d.setBackgroundColor(Color.fromARGB(200, 18, 24, 38));
                    d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f),
                        new Vector3f(1.0f, 1.0f, 1.0f),
                        new AxisAngle4f(0f, 0f, 1f, 0f)
                    ));
                });
                p.showEntity(plugin, ptd);
                pfMap.put(p.getUniqueId(), ptd);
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

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, this::refreshAll, 20L);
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
