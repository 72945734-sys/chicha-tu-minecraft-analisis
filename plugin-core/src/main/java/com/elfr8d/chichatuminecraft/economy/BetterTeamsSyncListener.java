package com.elfr8d.chichatuminecraft.economy;

import com.booksaw.betterTeams.Team;
import com.booksaw.betterTeams.TeamPlayer;
import com.booksaw.betterTeams.customEvents.post.PostDisbandTeamEvent;
import com.booksaw.betterTeams.customEvents.post.PostPlayerJoinTeamEvent;
import com.booksaw.betterTeams.customEvents.post.PostPlayerLeaveTeamEvent;
import com.booksaw.betterTeams.customEvents.post.PostTeamColorChangeEvent;
import com.booksaw.betterTeams.customEvents.post.PostTeamNameChangeEvent;
import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Live listener for BetterTeams 5.1.9 post-events.
 * Keeps WorldGuard plot members and per-player HUD clan nametags synchronized in real time.
 * Only registered when BetterTeams is enabled.
 */
public final class BetterTeamsSyncListener implements Listener {

    private final ChichaTuMinecraftCore plugin;

    public BetterTeamsSyncListener(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoinTeam(PostPlayerJoinTeamEvent event) {
        Set<UUID> affected = collectTeamUuids(event.getTeam());
        if (event.getTeamPlayer() != null && event.getTeamPlayer().getPlayerUUID() != null) {
            affected.add(event.getTeamPlayer().getPlayerUUID());
        }
        scheduleSync(affected);
    }

    @EventHandler
    public void onLeaveTeam(PostPlayerLeaveTeamEvent event) {
        Set<UUID> affected = collectTeamUuids(event.getTeam());
        if (event.getTeamPlayer() != null && event.getTeamPlayer().getPlayerUUID() != null) {
            affected.add(event.getTeamPlayer().getPlayerUUID());
        }
        scheduleSync(affected);
    }

    @EventHandler
    public void onDisbandTeam(PostDisbandTeamEvent event) {
        Set<UUID> affected = new HashSet<>();
        if (event.getPrevMembers() != null) {
            for (TeamPlayer tp : event.getPrevMembers()) {
                if (tp != null && tp.getPlayerUUID() != null) {
                    affected.add(tp.getPlayerUUID());
                }
            }
        }
        scheduleSync(affected);
    }

    @EventHandler
    public void onColorChange(PostTeamColorChangeEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (plugin.teams() != null) plugin.teams().refreshAllClanNametags();
        }, 1L);
    }

    @EventHandler
    public void onNameChange(PostTeamNameChangeEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (plugin.teams() != null) plugin.teams().refreshAllClanNametags();
        }, 1L);
    }

    private Set<UUID> collectTeamUuids(Team team) {
        Set<UUID> out = new HashSet<>();
        if (team == null) return out;
        try {
            for (TeamPlayer tp : team.getMembers().get()) {
                if (tp != null && tp.getPlayerUUID() != null) {
                    out.add(tp.getPlayerUUID());
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void scheduleSync(Set<UUID> affected) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (plugin.claims() != null && !affected.isEmpty()) {
                plugin.claims().syncClanClaimsForUuids(affected);
            }
            if (plugin.teams() != null) {
                plugin.teams().refreshAllClanNametags();
            }
        }, 1L);
    }
}
