package com.elfr8d.chichatuminecraft.util;

import com.booksaw.betterTeams.Team;
import com.booksaw.betterTeams.TeamPlayer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Safe BetterTeams integration wrapper (clan membership & friendly-fire checks).
 */
public final class TeamBridge {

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
}
