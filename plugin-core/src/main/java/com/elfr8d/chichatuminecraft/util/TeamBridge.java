package com.elfr8d.chichatuminecraft.util;

import com.booksaw.betterTeams.PlayerRank;
import com.booksaw.betterTeams.Team;
import com.booksaw.betterTeams.TeamPlayer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Safe BetterTeams integration wrapper (clan membership & friendly-fire checks).
 */
public final class TeamBridge {

    public static final String RED_GLOW_TEAM = "ctm_glow_red";
    public static final String GOLD_GLOW_TEAM = "ctm_glow_gold";
    public static final String CLAN_NAMETAG_PREFIX = "ctm_cl_";
    private final Map<UUID, String> previousMainTeams = new ConcurrentHashMap<>();

    public record ClanMemberInfo(
        UUID uuid,
        String name,
        String rankName,
        String title,
        boolean online
    ) {}

    public record ClanSummary(
        UUID teamId,
        String name,
        String colorCode,
        String colorHex,
        int level,
        int score,
        int memberCount,
        int memberLimit,
        boolean open,
        boolean ally,
        boolean allyRequestedByUs,
        boolean allyRequestingUs
    ) {}

    public record ClanInfo(
        UUID teamId,
        String name,
        String description,
        String colorCode,
        String colorHex,
        int level,
        int score,
        int memberLimit,
        boolean open,
        boolean pvpEnabled,
        boolean hasHome,
        boolean anchored,
        boolean inTeamChat,
        boolean inAllyChat,
        String viewerRank,
        List<ClanMemberInfo> members,
        List<UUID> bannedUuids,
        List<UUID> allyTeamIds,
        Set<UUID> allyRequestIds
    ) {}

    public boolean isPluginEnabled() {
        return isAvailable();
    }

    private boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("BetterTeams");
    }

    public String getTeamName(OfflinePlayer player) {
        if (!isAvailable()) return "Sin clan";
        try {
            Team team = Team.getTeam(player);
            return team != null ? team.getName() : "Sin clan";
        } catch (Throwable ignored) {
            return "Sin clan";
        }
    }

    public boolean areTeammates(Player a, Player b) {
        if (a == null || b == null) return false;
        if (a.getUniqueId().equals(b.getUniqueId())) return true;
        if (!isAvailable()) return false;
        try {
            Team ta = Team.getTeam(a);
            Team tb = Team.getTeam(b);
            return ta != null && tb != null && ta.getID().equals(tb.getID());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean areTeammatesOrAllies(Player a, Player b) {
        if (a == null || b == null) return false;
        if (a.getUniqueId().equals(b.getUniqueId())) return true;
        if (!isAvailable()) return false;
        try {
            Team ta = Team.getTeam(a);
            Team tb = Team.getTeam(b);
            return ta != null && tb != null && (ta.getID().equals(tb.getID()) || ta.isAlly(tb));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public Set<UUID> getTeamMemberUuids(OfflinePlayer player) {
        if (!isAvailable() || player == null) return Collections.emptySet();
        try {
            Team team = Team.getTeam(player);
            if (team == null) return Collections.emptySet();
            Set<UUID> out = new HashSet<>();
            for (TeamPlayer tp : team.getMembers().get()) {
                out.add(tp.getPlayerUUID());
            }
            return out;
        } catch (Throwable ignored) {
            return Collections.emptySet();
        }
    }

    public Set<UUID> getTeamMemberUuids(UUID playerUuid) {
        if (!isAvailable() || playerUuid == null) return Collections.emptySet();
        return getTeamMemberUuids(Bukkit.getOfflinePlayer(playerUuid));
    }

    public Optional<ClanInfo> getClanInfo(Player viewer) {
        if (!isAvailable() || viewer == null) return Optional.empty();
        try {
            Team team = Team.getTeam(viewer);
            if (team == null) return Optional.empty();
            TeamPlayer selfTp = team.getTeamPlayer(viewer);
            String viewerRank = (selfTp != null && selfTp.getRank() != null)
                ? selfTp.getRank().name() : PlayerRank.DEFAULT.name();

            List<ClanMemberInfo> members = new ArrayList<>();
            for (TeamPlayer tp : team.getMembers().get()) {
                UUID uid = tp.getPlayerUUID();
                OfflinePlayer op = tp.getPlayer();
                Player onlinePl = Bukkit.getPlayer(uid);
                String name = onlinePl != null ? onlinePl.getName() : (op != null && op.getName() != null ? op.getName() : uid.toString().substring(0, 8));
                String rank = tp.getRank() != null ? tp.getRank().name() : PlayerRank.DEFAULT.name();
                String title = tp.getTitle() != null ? tp.getTitle() : "";
                members.add(new ClanMemberInfo(uid, name, rank, title, onlinePl != null && onlinePl.isOnline()));
            }
            members.sort(Comparator
                .comparingInt((ClanMemberInfo m) -> rankSortOrder(m.rankName()))
                .thenComparing((ClanMemberInfo m) -> !m.online())
                .thenComparing(m -> m.name().toLowerCase(java.util.Locale.ROOT)));

            List<UUID> banned = new ArrayList<>(team.getBannedPlayers().get());
            List<UUID> allies = new ArrayList<>(team.getAllies().get());
            Set<UUID> allyRequests = new LinkedHashSet<>(team.getAllyRequests());

            ChatColor col = team.getColor();
            String code = col != null ? String.valueOf(col.getChar()) : "b";
            String hex = resolveChatColorHex(col);
            String desc = team.getDescription() != null ? team.getDescription() : "";

            return Optional.of(new ClanInfo(
                team.getID(),
                team.getName(),
                desc,
                code,
                hex,
                team.getLevel(),
                team.getScore(),
                team.getTeamLimit(),
                team.isOpen(),
                team.isPvp(),
                team.getTeamHome() != null,
                team.isAnchored(),
                selfTp != null && selfTp.isInTeamChat(),
                selfTp != null && selfTp.isInAllyChat(),
                viewerRank,
                List.copyOf(members),
                List.copyOf(banned),
                List.copyOf(allies),
                Collections.unmodifiableSet(allyRequests)
            ));
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    public List<ClanSummary> getPendingInvitesFor(UUID playerUuid) {
        if (!isAvailable() || playerUuid == null) return List.of();
        try {
            var manager = Team.getTeamManager();
            if (manager == null) return List.of();
            List<ClanSummary> out = new ArrayList<>();
            for (Team team : manager.getLoadedTeamListClone().values()) {
                if (team != null && team.isInvited(playerUuid)) {
                    out.add(toSummary(team, null));
                }
            }
            out.sort(Comparator.comparing(ClanSummary::name, String.CASE_INSENSITIVE_ORDER));
            return out;
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    public List<ClanSummary> getAllClans(Player viewer) {
        if (!isAvailable()) return List.of();
        try {
            var manager = Team.getTeamManager();
            if (manager == null) return List.of();
            Team viewerTeam = viewer != null ? Team.getTeam(viewer) : null;
            List<ClanSummary> out = new ArrayList<>();
            for (Team team : manager.getLoadedTeamListClone().values()) {
                if (team != null) {
                    out.add(toSummary(team, viewerTeam));
                }
            }
            out.sort(Comparator
                .comparingInt(ClanSummary::score).reversed()
                .thenComparing(ClanSummary::name, String.CASE_INSENSITIVE_ORDER));
            return out;
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    private ClanSummary toSummary(Team team, Team viewerTeam) {
        ChatColor col = team.getColor();
        String code = col != null ? String.valueOf(col.getChar()) : "b";
        String hex = resolveChatColorHex(col);
        boolean isAlly = viewerTeam != null && !viewerTeam.getID().equals(team.getID()) && viewerTeam.isAlly(team);
        boolean requestedByUs = viewerTeam != null && !viewerTeam.getID().equals(team.getID()) && team.hasRequested(viewerTeam);
        boolean requestingUs = viewerTeam != null && !viewerTeam.getID().equals(team.getID()) && viewerTeam.hasRequested(team);
        return new ClanSummary(
            team.getID(),
            team.getName(),
            code,
            hex,
            team.getLevel(),
            team.getScore(),
            team.getMembers().get().size(),
            team.getTeamLimit(),
            team.isOpen(),
            isAlly,
            requestedByUs,
            requestingUs
        );
    }

    private static int rankSortOrder(String rankName) {
        if ("OWNER".equalsIgnoreCase(rankName)) return 0;
        if ("ADMIN".equalsIgnoreCase(rankName)) return 1;
        return 2;
    }

    public static String resolveChatColorHex(ChatColor color) {
        if (color == null) return "#38BDF8";
        return switch (color) {
            case BLACK -> "#334155";
            case DARK_BLUE -> "#3B82F6";
            case DARK_GREEN -> "#16A34A";
            case DARK_AQUA -> "#0891B2";
            case DARK_RED -> "#DC2626";
            case DARK_PURPLE -> "#9333EA";
            case GOLD -> "#F59E0B";
            case GRAY -> "#94A3B8";
            case DARK_GRAY -> "#64748B";
            case BLUE -> "#60A5FA";
            case GREEN -> "#4ADE80";
            case AQUA -> "#38BDF8";
            case RED -> "#F87171";
            case LIGHT_PURPLE -> "#E879F9";
            case YELLOW -> "#FACC15";
            case WHITE -> "#F8FAFC";
            default -> "#38BDF8";
        };
    }

    public static NamedTextColor resolveNamedTextColor(ChatColor color) {
        if (color == null) return NamedTextColor.AQUA;
        return switch (color) {
            case BLACK -> NamedTextColor.BLACK;
            case DARK_BLUE -> NamedTextColor.DARK_BLUE;
            case DARK_GREEN -> NamedTextColor.DARK_GREEN;
            case DARK_AQUA -> NamedTextColor.DARK_AQUA;
            case DARK_RED -> NamedTextColor.DARK_RED;
            case DARK_PURPLE -> NamedTextColor.DARK_PURPLE;
            case GOLD -> NamedTextColor.GOLD;
            case GRAY -> NamedTextColor.GRAY;
            case DARK_GRAY -> NamedTextColor.DARK_GRAY;
            case BLUE -> NamedTextColor.BLUE;
            case GREEN -> NamedTextColor.GREEN;
            case AQUA -> NamedTextColor.AQUA;
            case RED -> NamedTextColor.RED;
            case LIGHT_PURPLE -> NamedTextColor.LIGHT_PURPLE;
            case YELLOW -> NamedTextColor.YELLOW;
            case WHITE -> NamedTextColor.WHITE;
            default -> NamedTextColor.AQUA;
        };
    }

    public void syncClanNametagsOnScoreboard(Scoreboard sb) {
        if (sb == null || !isAvailable()) return;
        try {
            org.bukkit.scoreboard.Team redGlow = sb.getTeam(RED_GLOW_TEAM);
            for (Player online : Bukkit.getOnlinePlayers()) {
                String entry = online.getName();
                if (redGlow != null && redGlow.hasEntry(entry)) {
                    continue;
                }
                Team clan = Team.getTeam(online);
                if (clan != null) {
                    String tName = CLAN_NAMETAG_PREFIX + clan.getID().toString().substring(0, 8);
                    org.bukkit.scoreboard.Team st = sb.getTeam(tName);
                    if (st == null) {
                        st = sb.registerNewTeam(tName);
                    }
                    String hex = resolveChatColorHex(clan.getColor());
                    Component expectedPrefix = TextUtil.mm("<#64748B>[<" + hex + ">" + clan.getName() + "<#64748B>] ");
                    NamedTextColor expectedColor = resolveNamedTextColor(clan.getColor());
                    if (!Objects.equals(st.prefix(), expectedPrefix)) {
                        st.prefix(expectedPrefix);
                    }
                    if (!Objects.equals(st.color(), expectedColor)) {
                        st.color(expectedColor);
                    }
                    if (!st.hasEntry(entry)) {
                        st.addEntry(entry);
                    }
                } else {
                    org.bukkit.scoreboard.Team current = sb.getEntryTeam(entry);
                    if (current != null && current.getName().startsWith(CLAN_NAMETAG_PREFIX)) {
                        current.removeEntry(entry);
                    }
                }
            }
            for (org.bukkit.scoreboard.Team st : new ArrayList<>(sb.getTeams())) {
                if (st.getName().startsWith(CLAN_NAMETAG_PREFIX) && st.getEntries().isEmpty()) {
                    st.unregister();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public void refreshAllClanNametags() {
        if (!isAvailable()) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = viewer.getScoreboard();
                if (sb != mainSb) {
                    syncClanNametagsOnScoreboard(sb);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Pure helper for JUnit: decides whether it is safe to restore a player's previous Scoreboard team
     * after removing the temporary clandestine red-glow team.
     */
    public static boolean shouldRestorePreviousTeam(
        String prevTeamName,
        String currentTeamName,
        boolean betterTeamsAvailable,
        boolean stillInBetterTeam
    ) {
        if (prevTeamName == null || prevTeamName.isBlank() || RED_GLOW_TEAM.equals(prevTeamName)) {
            return false;
        }
        if (currentTeamName != null && !currentTeamName.isBlank() && !RED_GLOW_TEAM.equals(currentTeamName)) {
            return false;
        }
        return !betterTeamsAvailable || stillInBetterTeam;
    }

    /**
     * Applies red Glowing team color safely across MainScoreboard and per-player HUD scoreboards,
     * remembering any pre-existing BetterTeams scoreboard team so it can be restored intact.
     */
    public void applyRedGlow(Player target) {
        if (target == null) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            String entry = target.getName();

            org.bukkit.scoreboard.Team existing = mainSb.getEntryTeam(entry);
            if (existing != null && !RED_GLOW_TEAM.equals(existing.getName())) {
                previousMainTeams.putIfAbsent(target.getUniqueId(), existing.getName());
            }
            addEntryToRedGlowTeam(mainSb, entry);
            ensureRedGlowOnViewerScoreboards(target);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Ensures newly created per-player scoreboards (e.g. ScoreboardManager HUD) also see the red outline.
     */
    public void ensureRedGlowOnViewerScoreboards(Player target) {
        if (target == null) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            String entry = target.getName();

            org.bukkit.scoreboard.Team mainRed = mainSb.getTeam(RED_GLOW_TEAM);
            if (mainRed == null || !mainRed.hasEntry(entry)) {
                org.bukkit.scoreboard.Team existing = mainSb.getEntryTeam(entry);
                if (existing != null && !RED_GLOW_TEAM.equals(existing.getName())) {
                    previousMainTeams.putIfAbsent(target.getUniqueId(), existing.getName());
                }
                addEntryToRedGlowTeam(mainSb, entry);
            }

            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = viewer.getScoreboard();
                if (sb != mainSb) {
                    addEntryToRedGlowTeam(sb, entry);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Removes the clandestine red-glow Scoreboard team and safely restores the player's
     * previous BetterTeams scoreboard team if they are still in a clan.
     */
    public void clearRedGlow(Player target) {
        if (target == null) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            String entry = target.getName();

            removeEntryFromRedGlowTeam(mainSb, entry);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = viewer.getScoreboard();
                if (sb != mainSb) {
                    removeEntryFromRedGlowTeam(sb, entry);
                }
            }

            String prevName = previousMainTeams.remove(target.getUniqueId());
            org.bukkit.scoreboard.Team current = mainSb.getEntryTeam(entry);
            String currentName = current != null ? current.getName() : null;
            boolean btAvailable = isAvailable();
            boolean inBetterTeam = false;
            if (btAvailable) {
                try {
                    inBetterTeam = Team.getTeam(target) != null;
                } catch (Throwable ignored) {
                }
            }
            if (shouldRestorePreviousTeam(prevName, currentName, btAvailable, inBetterTeam)) {
                org.bukkit.scoreboard.Team prevTeam = mainSb.getTeam(prevName);
                if (prevTeam != null && !prevTeam.hasEntry(entry)) {
                    prevTeam.addEntry(entry);
                }
            }
            refreshAllClanNametags();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Pure helper for JUnit: validates whether an entity can safely receive mob gold glow
     * without interfering with player BetterTeams scoreboard memberships.
     */
    public static boolean isValidGoldGlowEntity(boolean hasEntity, boolean isPlayer) {
        return hasEntity && !isPlayer;
    }

    /**
     * Applies gold Glowing team color safely for non-player mob entities across MainScoreboard
     * and per-player HUD scoreboards, without touching BetterTeams player memberships.
     */
    public void applyGoldGlow(Entity entity) {
        if (entity == null || entity instanceof Player) return;
        applyGoldGlow(entity.getUniqueId());
    }

    public void applyGoldGlow(UUID entityUuid) {
        if (entityUuid == null) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            String entry = entityUuid.toString();
            addEntryToGlowTeam(mainSb, GOLD_GLOW_TEAM, NamedTextColor.GOLD, entry);
            ensureGoldGlowOnViewerScoreboards(entityUuid);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Ensures per-player HUD scoreboards also see the gold outline for the mob UUID.
     */
    public void ensureGoldGlowOnViewerScoreboards(Entity entity) {
        if (entity == null || entity instanceof Player) return;
        ensureGoldGlowOnViewerScoreboards(entity.getUniqueId());
    }

    public void ensureGoldGlowOnViewerScoreboards(UUID entityUuid) {
        if (entityUuid == null) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            String entry = entityUuid.toString();
            addEntryToGlowTeam(mainSb, GOLD_GLOW_TEAM, NamedTextColor.GOLD, entry);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = viewer.getScoreboard();
                if (sb != mainSb) {
                    addEntryToGlowTeam(sb, GOLD_GLOW_TEAM, NamedTextColor.GOLD, entry);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Removes a mob UUID from the gold-glow team on MainScoreboard and all per-player scoreboards.
     */
    public void clearGoldGlow(Entity entity) {
        if (entity == null || entity instanceof Player) return;
        clearGoldGlow(entity.getUniqueId());
    }

    public void clearGoldGlow(UUID entityUuid) {
        if (entityUuid == null) return;
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            String entry = entityUuid.toString();
            removeEntryFromGlowTeam(mainSb, GOLD_GLOW_TEAM, entry);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = viewer.getScoreboard();
                if (sb != mainSb) {
                    removeEntryFromGlowTeam(sb, GOLD_GLOW_TEAM, entry);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Cleans up all mob entries from the gold-glow team (e.g. on plugin disable/reload).
     */
    public void clearAllGoldGlow() {
        try {
            ScoreboardManager sm = Bukkit.getScoreboardManager();
            if (sm == null) return;
            Scoreboard mainSb = sm.getMainScoreboard();
            clearAllEntriesFromTeam(mainSb, GOLD_GLOW_TEAM);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = viewer.getScoreboard();
                if (sb != mainSb) {
                    clearAllEntriesFromTeam(sb, GOLD_GLOW_TEAM);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void addEntryToRedGlowTeam(Scoreboard sb, String entry) {
        addEntryToGlowTeam(sb, RED_GLOW_TEAM, NamedTextColor.RED, entry);
    }

    private void removeEntryFromRedGlowTeam(Scoreboard sb, String entry) {
        removeEntryFromGlowTeam(sb, RED_GLOW_TEAM, entry);
    }

    private void addEntryToGlowTeam(Scoreboard sb, String teamName, NamedTextColor color, String entry) {
        if (sb == null || teamName == null || entry == null || entry.isBlank()) return;
        org.bukkit.scoreboard.Team team = sb.getTeam(teamName);
        if (team == null) {
            team = sb.registerNewTeam(teamName);
        }
        team.color(color);
        if (!team.hasEntry(entry)) {
            team.addEntry(entry);
        }
    }

    private void removeEntryFromGlowTeam(Scoreboard sb, String teamName, String entry) {
        if (sb == null || teamName == null || entry == null || entry.isBlank()) return;
        org.bukkit.scoreboard.Team team = sb.getTeam(teamName);
        if (team != null && team.hasEntry(entry)) {
            team.removeEntry(entry);
        }
    }

    private void clearAllEntriesFromTeam(Scoreboard sb, String teamName) {
        if (sb == null || teamName == null) return;
        org.bukkit.scoreboard.Team team = sb.getTeam(teamName);
        if (team == null) return;
        for (String entry : new ArrayList<>(team.getEntries())) {
            team.removeEntry(entry);
        }
    }
}
