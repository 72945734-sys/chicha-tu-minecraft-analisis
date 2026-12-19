package com.elfr8d.customframes.service;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Detects a contiguous W x H wall grid of ItemFrames / GlowItemFrames from the player's crosshair.
 * Automatically aligns left-to-right, top-to-bottom based on the ItemFrame's outward BlockFace.
 */
public final class WallScanner {

    public record ScannedWall(
        World world,
        BlockFace facing,
        int originX,
        int originY,
        int originZ,
        int width,
        int height,
        List<ItemFrame> framesRowMajor,
        double centerX,
        double centerY,
        double centerZ
    ) {}

    private WallScanner() {}

    public static Optional<ScannedWall> scanTargetWall(Player player, int width, int height) {
        ItemFrame anchor = findLookedAtFrame(player);
        if (anchor == null) {
            return Optional.empty();
        }
        BlockFace facing = anchor.getFacing();
        int[] rightVec = viewerRightVector(facing);
        if (rightVec == null) {
            return Optional.empty();
        }
        int rx = rightVec[0];
        int rz = rightVec[2];

        World world = anchor.getWorld();
        int ax = anchor.getLocation().getBlockX();
        int ay = anchor.getLocation().getBlockY();
        int az = anchor.getLocation().getBlockZ();

        int searchRadius = Math.max(width, height) + 2;
        Map<String, ItemFrame> nearby = new HashMap<>();
        for (Entity e : world.getNearbyEntities(anchor.getLocation(), searchRadius, searchRadius, searchRadius)) {
            if (e instanceof ItemFrame frame && frame.getFacing() == facing) {
                Location l = frame.getLocation();
                nearby.put(key(l.getBlockX(), l.getBlockY(), l.getBlockZ()), frame);
            }
        }

        // Strategy 1: try anchor directly as top-left corner (0, 0)
        Optional<ScannedWall> direct = tryExtractGrid(world, facing, ax, ay, az, rx, rz, width, height, nearby);
        if (direct.isPresent()) {
            return direct;
        }

        // Strategy 2: player may be looking at the center or any tile of their W x H wall;
        // try offsets (ox in [-(width-1)..0], oy in [0..height-1]) so top-left is found automatically.
        for (int oy = 0; oy < height; oy++) {
            for (int ox = 0; ox < width; ox++) {
                int candX = ax - ox * rx;
                int candY = ay + oy;
                int candZ = az - ox * rz;
                Optional<ScannedWall> found = tryExtractGrid(world, facing, candX, candY, candZ, rx, rz, width, height, nearby);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<ScannedWall> tryExtractGrid(
        World world, BlockFace facing, int ox, int oy, int oz, int rx, int rz,
        int width, int height, Map<String, ItemFrame> nearby
    ) {
        List<ItemFrame> grid = new ArrayList<>(width * height);
        double sumX = 0.0, sumY = 0.0, sumZ = 0.0;
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                int x = ox + col * rx;
                int y = oy - row;
                int z = oz + col * rz;
                ItemFrame f = nearby.get(key(x, y, z));
                if (f == null) {
                    return Optional.empty();
                }
                grid.add(f);
                sumX += x + 0.5;
                sumY += y + 0.5;
                sumZ += z + 0.5;
            }
        }
        int total = width * height;
        return Optional.of(new ScannedWall(
            world, facing, ox, oy, oz, width, height, grid,
            sumX / total, sumY / total, sumZ / total
        ));
    }

    private static ItemFrame findLookedAtFrame(Player player) {
        RayTraceResult entityHit = player.getWorld().rayTraceEntities(
            player.getEyeLocation(),
            player.getEyeLocation().getDirection(),
            8.0,
            0.35,
            e -> e instanceof ItemFrame
        );
        if (entityHit != null && entityHit.getHitEntity() instanceof ItemFrame frame) {
            return frame;
        }
        // Fallback: raytrace block and check if an ItemFrame sits on its hit face
        RayTraceResult blockHit = player.rayTraceBlocks(8.0, FluidCollisionMode.NEVER);
        if (blockHit != null && blockHit.getHitBlock() != null && blockHit.getHitBlockFace() != null) {
            Location front = blockHit.getHitBlock().getRelative(blockHit.getHitBlockFace()).getLocation().add(0.5, 0.5, 0.5);
            for (Entity e : player.getWorld().getNearbyEntities(front, 0.65, 0.65, 0.65)) {
                if (e instanceof ItemFrame frame && frame.getFacing() == blockHit.getHitBlockFace()) {
                    return frame;
                }
            }
        }
        return null;
    }

    /**
     * Returns the horizontal step moving to the viewer's RIGHT when looking directly at the frame.
     */
    private static int[] viewerRightVector(BlockFace frameFacing) {
        return switch (frameFacing) {
            case NORTH -> new int[]{-1, 0, 0}; // viewer faces South (+Z), right is West (-X)
            case SOUTH -> new int[]{1, 0, 0};  // viewer faces North (-Z), right is East (+X)
            case WEST -> new int[]{0, 0, 1};   // viewer faces East (+X), right is South (+Z)
            case EAST -> new int[]{0, 0, -1};  // viewer faces West (-X), right is North (-Z)
            default -> null;
        };
    }

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }
}
