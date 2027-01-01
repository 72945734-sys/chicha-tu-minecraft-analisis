package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compact AAA Sidebar Scoreboard (6 sleek lines, zero flicker, NumberFormat.blank(), compact logo_ctm).
 * Fully controlled in real time by /hud and the Celular's "HUD en pantalla" toggle.
 */
public final class ScoreboardManager implements Listener {

    private static final String[] ENTRY_KEYS = {
        "ctm_l0", "ctm_l1", "ctm_l2", "ctm_l3", "ctm_l4", "ctm_l5"
    };

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private BukkitTask task;

    public ScoreboardManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 20L);
    }

    public void stop() {
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (boards.containsKey(p.getUniqueId())) {
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
        }
        boards.clear();
    }

    public void updateAll() {
        int online = Bukkit.getOnlinePlayers().size();
        for (Player p : Bukkit.getOnlinePlayers()) {
            updatePlayer(p, online);
        }
    }

    public void refreshPlayerNow(Player p) {
        if (p != null && p.isOnline()) {
            updatePlayer(p, Bukkit.getOnlinePlayers().size());
        }
    }

    public void updatePlayer(Player p, int online) {
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        if (!prof.hudCardEnabled()) {
            boards.remove(p.getUniqueId());
            if (p.getScoreboard() != Bukkit.getScoreboardManager().getMainScoreboard()) {
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            return;
        }

        Scoreboard sb = boards.computeIfAbsent(p.getUniqueId(), uid -> {
            Scoreboard created = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective obj = created.registerNewObjective("ctm_side", Criteria.DUMMY, TextUtil.mm("<white><image:ctm:logo_ctm></white>"));
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            obj.numberFormat(NumberFormat.blank());
            return created;
        });

        if (p.getScoreboard() != sb) {
            p.setScoreboard(sb);
        }

        Objective obj = sb.getObjective("ctm_side");
        if (obj == null) return;

        String badgeId = plugin.chatTab() != null
            ? plugin.chatTab().getBadgeImageId(p, prof)
            : "ctm:badge_viajero";
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));
        int mana = (int) Math.round(plugin.mana().getMana(p.getUniqueId()));
        int maxMana = (int) Math.round(plugin.mana().getMaxMana(p.getUniqueId()));
        double jobDaily = plugin.jobs().getTotalDailyEarned(p.getUniqueId());
        double jobCap = plugin.jobs().getPersonalDailyCap(p.getUniqueId());
        boolean inRinc = plugin.isInRinconada(p);

        String statLine = inRinc
            ? "<white><image:ctm:mi_soroche></white> <#38BDF8>" + (int) Math.round(plugin.soroche().getSorochePercent(p.getUniqueId())) + "% Soroche"
            : "<white><image:ctm:mi_mana></white> <#38BDF8>" + mana + "<#64748B>/" + maxMana + " Maná";

        String clandestineBadge = "";
        if (plugin.clandestine() != null) {
            boolean isChoro = plugin.clandestine().isChoroActive(p.getUniqueId());
            boolean isAssassin = plugin.clandestine().isAssassinActive(p.getUniqueId());
            if (isChoro && isAssassin) {
                clandestineBadge = " <#64748B>· <#FACC15>💰<#F87171>🗡";
            } else if (isChoro) {
                clandestineBadge = " <#64748B>· <#FACC15>💰 Choro";
            } else if (isAssassin) {
                clandestineBadge = " <#64748B>· <#F87171>🗡 Asesino";
            }
        }

        List<Component> lines = List.of(
            TextUtil.mm("<#CBD5E1>Rango: <white><image:" + badgeId + "></white>"),
            TextUtil.mm("<white><image:ctm:mi_sol></white> <#FACC15>" + soles),
            TextUtil.mm(statLine),
            TextUtil.mm("<white><image:ctm:mi_job></white> <#4ADE80>" + (int) Math.round(jobDaily) + "<#64748B>/" + (int) Math.round(jobCap)),
            TextUtil.mm("<white><image:ctm:mi_jugadores></white> <#CBD5E1>" + online + " en línea" + clandestineBadge),
            TextUtil.mm("<white><image:ctm:footer_ctm></white>")
        );

        int total = lines.size();
        for (int i = 0; i < total; i++) {
            Score sc = obj.getScore(ENTRY_KEYS[i]);
            sc.setScore(total - i);
            sc.customName(lines.get(i));
            sc.numberFormat(NumberFormat.blank());
        }
        if (plugin.teams() != null) {
            plugin.teams().syncClanNametagsOnScoreboard(sb);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPlayerNow(p), 6L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        boards.remove(event.getPlayer().getUniqueId());
    }
}
