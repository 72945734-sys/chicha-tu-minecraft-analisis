package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyCombatMath;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.staff.StaffRole;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

/**
 * Phase 1 Visual Identity:
 * - Renders pixel-art Rank Badges (<image:ctm:badge_*>) in Chat (AsyncChatEvent) and TabList.
 * - Sets AAA TabList Header (logo_ctm) and Footer (footer_ctm + live online/soles/ping).
 */
public final class ChatAndTabManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private BukkitTask tabTask;

    public ChatAndTabManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        this.tabTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAllTabs, 20L, 40L);
    }

    public void stop() {
        if (this.tabTask != null) {
            this.tabTask.cancel();
            this.tabTask = null;
        }
    }

    public String getBadgeImageId(Player p, DatabaseManager.PlayerProfile prof) {
        if (p != null && (p.isOp() || p.hasPermission("ctm.admin"))) {
            return "ctm:badge_admin";
        }
        int lvl = prof != null ? prof.rankLevel() : 0;
        boolean vir = prof != null && "VIRREINAL".equalsIgnoreCase(prof.rankBranch());
        return switch (lvl) {
            case 1 -> vir ? "ctm:badge_hidalgo" : "ctm:badge_chasqui";
            case 2 -> vir ? "ctm:badge_conde" : "ctm:badge_sinchi";
            case 3 -> vir ? "ctm:badge_conquistador" : "ctm:badge_curaca";
            case 4 -> vir ? "ctm:badge_duque" : "ctm:badge_apu";
            case 5 -> vir ? "ctm:badge_virrey" : "ctm:badge_inca";
            default -> "ctm:badge_viajero";
        };
    }

    public String getStaffTagPrefix(Player p) {
        return StaffRole.of(p).chatTagPrefix();
    }

    public String getNameColorTag(Player p, DatabaseManager.PlayerProfile prof) {
        if (p != null && (p.isOp() || p.hasPermission("ctm.admin"))) {
            return "<#F87171>";
        }
        int lvl = prof != null ? prof.rankLevel() : 0;
        return switch (lvl) {
            case 1 -> "<#4ADE80>";
            case 2 -> "<#38BDF8>";
            case 3 -> "<#FB923C>";
            case 4 -> "<#C084FC>";
            case 5 -> "<#FACC15>";
            default -> "<#E2E8F0>";
        };
    }

    public void refreshAllTabs() {
        int online = Bukkit.getOnlinePlayers().size();
        for (Player p : Bukkit.getOnlinePlayers()) {
            refreshPlayerTab(p, online);
        }
    }

    public void refreshPlayerTab(Player p, int online) {
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        String badgeId = getBadgeImageId(p, prof);
        String staffTag = getStaffTagPrefix(p);
        String nameColor = getNameColorTag(p, prof);
        double bal = plugin.eco().getBalance(p);
        double debt = plugin.eco().getDebt(p.getUniqueId());
        plugin.db().updatePlayerColumn(p.getUniqueId(), "cached_soles", bal);

        String choroTag = (plugin.clandestine() != null && plugin.clandestine().isChoroActive(p.getUniqueId()))
            ? " <#FACC15>[💰]" : "";
        String assassinTag = (plugin.clandestine() != null && plugin.clandestine().isAssassinActive(p.getUniqueId()))
            ? " <#F87171>[🗡]" : "";
        String lawTag = "";
        if (plugin.law() != null && plugin.law().isOnDuty(p.getUniqueId())) {
            boolean vir = prof != null && "VIRREINAL".equalsIgnoreCase(prof.rankBranch());
            lawTag = vir ? " <#38BDF8>[🛡 Policía]" : " <#38BDF8>[🛡 Rondero]";
        }
        double wantedBounty = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getWantedBounty(p.getUniqueId()) : 0.0;
        String wantedTag = wantedBounty > 0.009
            ? " <#F87171>[☠ " + TextUtil.formatSoles(wantedBounty) + "]"
            : "";
        p.playerListName(TextUtil.mm("<white><image:" + badgeId + "></white> " + staffTag + nameColor + p.getName() + choroTag + assassinTag + lawTag + wantedTag));

        int activeChoros = plugin.clandestine() != null ? plugin.clandestine().getActiveChoroCount() : 0;
        int activeAssassins = plugin.clandestine() != null ? plugin.clandestine().getActiveAssassinCount() : 0;
        int activeLaw = plugin.law() != null ? plugin.law().getActiveOfficerCount() : 0;
        String choroFooter = activeChoros > 0
            ? "  <#64748B>·  <#FACC15>💰 Choros: <#F8FAFC>" + activeChoros
            : "";
        String assassinFooter = activeAssassins > 0
            ? "  <#64748B>·  <#F87171>🗡 Asesinos: <#FACC15>" + activeAssassins
            : "";
        String lawFooter = activeLaw > 0
            ? "  <#64748B>·  <#38BDF8>🛡 Ley: <#F8FAFC>" + activeLaw
            : "";

        String saldoDisplay;
        if (debt > 0.009 && bal <= 0.009) {
            saldoDisplay = "<#F87171>-" + TextUtil.formatSoles(debt);
        } else if (debt > 0.009) {
            saldoDisplay = "<#FACC15>" + TextUtil.formatSoles(bal) + " <#F87171>(-" + TextUtil.formatSoles(debt) + ")";
        } else {
            saldoDisplay = "<#FACC15>" + TextUtil.formatSoles(bal);
        }

        Component header = TextUtil.mm(
            "\n<white><image:ctm:logo_ctm></white>\n"
        );
        Component footer = TextUtil.mm(
            "\n<white><image:ctm:mi_jugadores></white> <#CBD5E1>En línea: <#4ADE80>" + online
            + "  <#64748B>·  <white><image:ctm:mi_sol></white> <#CBD5E1>Saldo: " + saldoDisplay
            + "  <#64748B>·  <#CBD5E1>Ping: <#38BDF8>" + p.getPing() + "ms"
            + choroFooter + assassinFooter + lawFooter + "\n\n"
            + "<white><image:ctm:footer_ctm></white>\n"
        );
        p.sendPlayerListHeaderAndFooter(header, footer);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) refreshPlayerTab(p, Bukkit.getOnlinePlayers().size());
        }, 5L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player sender = event.getPlayer();
        var prof = plugin.db().getPlayerProfile(sender.getUniqueId());
        String badgeId = getBadgeImageId(sender, prof);
        String staffTag = getStaffTagPrefix(sender);
        String nameColor = getNameColorTag(sender, prof);
        String clan = plugin.teams().getTeamName(sender);
        String clanPrefix = (clan != null && !clan.isBlank() && !clan.equalsIgnoreCase("Sin clan"))
            ? "<#64748B>[<#38BDF8>" + clan + "<#64748B>] " : "";

        boolean floaty = plugin.botanyConsume() != null && plugin.botanyConsume().isFloatyActive(sender.getUniqueId());
        double roll = floaty ? java.util.concurrent.ThreadLocalRandom.current().nextDouble() : 0.0;

        event.renderer((source, sourceDisplayName, message, viewer) -> {
            Component renderedMessage = floaty
                ? Component.text(BotanyCombatMath.applyFloatyChatFlavor(
                    PlainTextComponentSerializer.plainText().serialize(message), roll
                ))
                : message;
            return Component.empty()
                .append(TextUtil.mm("<white><image:" + badgeId + "></white> " + staffTag + clanPrefix + nameColor + source.getName() + " <#64748B>▸ "))
                .append(renderedMessage.colorIfAbsent(net.kyori.adventure.text.format.TextColor.color(0xF8FAFC)));
        });
    }
}
