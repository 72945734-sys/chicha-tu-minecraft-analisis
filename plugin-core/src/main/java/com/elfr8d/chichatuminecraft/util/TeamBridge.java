package com.elfr8d.chichatuminecraft.util;

import com.booksaw.betterTeams.Team;
import com.booksaw.betterTeams.TeamPlayer;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Safe BetterTeams integration wrapper (clan membership & friendly-fire checks).
 */
public final class TeamBridge {

    public static final String RED_GLOW_TEAM = "ctm_glow_red";
    public static final String GOLD_GLOW_TEAM = "ctm_glow_gold";
    private final Map<UUID, String> previousMainTeams = new ConcurrentHashMap<>();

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

    public Set<UUID> getTeamMemberUuids(OfflinePlayer player) {
        if (!isAvailable()) return Collections.emptySet();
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
