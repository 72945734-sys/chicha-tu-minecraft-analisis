package com.elfr8d.chichatuminecraft.util;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;

/**
 * Safe WorldGuard API wrapper for PvP checks, mob/boss spawn protection,
 * native protection blocks (ClaimManager), and safe zone setup.
 */
public final class WorldGuardBridge {

    public boolean isAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("WorldGuard");
    }

    /**
     * Verifica si el jugador puede construir/romper en {@code loc} según WorldGuard (respetando bypass).
     */
    public boolean canBuild(Player player, Location loc) {
        if (!isAvailable() || player == null || loc == null || loc.getWorld() == null) {
            return true;
        }
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            RegionQuery query = container.createQuery();
            LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            if (WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(localPlayer, BukkitAdapter.adapt(loc.getWorld()))) {
                return true;
            }
            return query.testBuild(BukkitAdapter.adapt(loc), localPlayer);
        } catch (Throwable ignored) {
            return true;
        }
    }

    /**
     * Verifica si el jugador puede abrir contenedores (Shulkers/cofres) en {@code loc}
     * según WorldGuard (respetando bypass, miembros de claim y flag CHEST_ACCESS).
     */
    public boolean canAccessContainer(Player player, Location loc) {
        if (!isAvailable() || player == null || loc == null || loc.getWorld() == null) {
            return true;
        }
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            RegionQuery query = container.createQuery();
            LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            if (WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(localPlayer, BukkitAdapter.adapt(loc.getWorld()))) {
                return true;
            }
            return query.testBuild(BukkitAdapter.adapt(loc), localPlayer, Flags.CHEST_ACCESS);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public RegionManager getRegionManager(World world) {
        if (!isAvailable() || world == null) return null;
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            return container.get(BukkitAdapter.adapt(world));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public boolean isPvpDenied(Location loc) {
        if (!isAvailable() || loc == null || loc.getWorld() == null) return false;
        try {
            RegionManager rm = getRegionManager(loc.getWorld());
            if (rm == null) return false;
            ApplicableRegionSet set = rm.getApplicableRegions(
                BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
            return set.queryState(null, Flags.PVP) == StateFlag.State.DENY;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean isInAnyProtectedRegion(Location loc) {
        if (!isAvailable() || loc == null || loc.getWorld() == null) return false;
        try {
            RegionManager rm = getRegionManager(loc.getWorld());
            if (rm == null) return false;
            ApplicableRegionSet set = rm.getApplicableRegions(
                BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
            for (ProtectedRegion r : set) {
                if (!r.getId().equalsIgnoreCase("__global__")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public boolean isInRegion(Location loc, String regionId) {
        if (!isAvailable() || loc == null || loc.getWorld() == null || regionId == null || regionId.isBlank()) {
            return false;
        }
        try {
            RegionManager rm = getRegionManager(loc.getWorld());
            if (rm == null) return false;
            ApplicableRegionSet set = rm.getApplicableRegions(
                BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()));
            for (ProtectedRegion r : set) {
                if (r.getId().equalsIgnoreCase(regionId)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public boolean overlapsAnyRegion(World world, BlockVector3 min, BlockVector3 max, String ignoreId) {
        RegionManager rm = getRegionManager(world);
        if (rm == null) return false;
        ProtectedCuboidRegion probe = new ProtectedCuboidRegion("__ctm_probe__", min, max);
        for (ProtectedRegion r : rm.getApplicableRegions(probe)) {
            if (!r.getId().equalsIgnoreCase("__global__") && !r.getId().equalsIgnoreCase(ignoreId)) {
                return true;
            }
        }
        return false;
    }

    public boolean createClaimRegion(World world, String regionId, BlockVector3 min, BlockVector3 max,
                                     UUID owner, Set<UUID> members) {
        RegionManager rm = getRegionManager(world);
        if (rm == null) return false;
        ProtectedCuboidRegion region = new ProtectedCuboidRegion(regionId, min, max);
        region.setPriority(10);
        DefaultDomain owners = new DefaultDomain();
        owners.addPlayer(owner);
        region.setOwners(owners);

        DefaultDomain memberDomain = new DefaultDomain();
        for (UUID m : members) {
            if (!m.equals(owner)) {
                memberDomain.addPlayer(m);
            }
        }
        region.setMembers(memberDomain);

        region.setFlag(Flags.PVP, StateFlag.State.DENY);
        region.setFlag(Flags.CREEPER_EXPLOSION, StateFlag.State.DENY);
        region.setFlag(Flags.TNT, StateFlag.State.DENY);
        region.setFlag(Flags.OTHER_EXPLOSION, StateFlag.State.DENY);
        region.setFlag(Flags.FIRE_SPREAD, StateFlag.State.DENY);

        rm.addRegion(region);
        try {
            rm.saveChanges();
        } catch (Throwable ignored) {
        }
        return true;
    }

    public boolean createSafeZone(World world, String regionId, BlockVector3 min, BlockVector3 max) {
        RegionManager rm = getRegionManager(world);
        if (rm == null) return false;
        if (rm.hasRegion(regionId)) {
            rm.removeRegion(regionId);
        }
        ProtectedCuboidRegion region = new ProtectedCuboidRegion(regionId, min, max);
        region.setPriority(50);
        region.setFlag(Flags.PVP, StateFlag.State.DENY);
        region.setFlag(Flags.BUILD, StateFlag.State.DENY);
        region.setFlag(Flags.MOB_SPAWNING, StateFlag.State.DENY);
        region.setFlag(Flags.CREEPER_EXPLOSION, StateFlag.State.DENY);
        region.setFlag(Flags.TNT, StateFlag.State.DENY);
        region.setFlag(Flags.OTHER_EXPLOSION, StateFlag.State.DENY);
        region.setFlag(Flags.INVINCIBILITY, StateFlag.State.ALLOW);
        rm.addRegion(region);
        try {
            rm.saveChanges();
        } catch (Throwable ignored) {
        }
        return true;
    }

    public void syncMembers(World world, String regionId, UUID owner, Set<UUID> members) {
        RegionManager rm = getRegionManager(world);
        if (rm == null) return;
        ProtectedRegion region = rm.getRegion(regionId);
        if (region == null) return;
        DefaultDomain memberDomain = new DefaultDomain();
        for (UUID m : members) {
            if (!m.equals(owner)) {
                memberDomain.addPlayer(m);
            }
        }
        region.setMembers(memberDomain);
        try {
            rm.saveChanges();
        } catch (Throwable ignored) {
        }
    }

    public void removeRegion(World world, String regionId) {
        RegionManager rm = getRegionManager(world);
        if (rm == null) return;
        if (rm.hasRegion(regionId)) {
            rm.removeRegion(regionId);
            try {
                rm.saveChanges();
            } catch (Throwable ignored) {
            }
        }
    }
}
