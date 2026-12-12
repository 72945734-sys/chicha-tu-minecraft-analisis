package com.elfr8d.customframes.service;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Optional WorldGuard integration verifying Flags.BUILD across all target ItemFrame locations.
 */
public final class WorldGuardChecker {

    private final boolean available;

    public WorldGuardChecker() {
        this.available = Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
    }

    public boolean isAvailable() {
        return available;
    }

    public boolean canBuildAll(Player player, List<Location> locations) {
        if (!available || player.hasPermission("customframes.admin")) {
            return true;
        }
        try {
            LocalPlayer lp = WorldGuardPlugin.inst().wrapPlayer(player);
            if (WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(lp, BukkitAdapter.adapt(player.getWorld()))) {
                return true;
            }
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            for (Location loc : locations) {
                if (!query.testBuild(BukkitAdapter.adapt(loc), lp, Flags.BUILD)) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }
}
