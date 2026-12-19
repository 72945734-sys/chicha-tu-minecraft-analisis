package com.elfr8d.customframes.model;

import java.util.List;
import java.util.UUID;

/**
 * Persistent metadata of an active custom image or animated GIF screen.
 */
public record FrameRecord(
    String id,
    UUID ownerUuid,
    String ownerName,
    String name,
    String worldName,
    int originX,
    int originY,
    int originZ,
    String facing,
    int width,
    int height,
    MediaType type,
    String sourceUrl,
    double pricePaid,
    int frameCount,
    int[] frameDelaysMs,
    int[] mapIds,
    List<UUID> entityUuids,
    long createdAt
) {
    public enum MediaType {
        IMAGE,
        GIF
    }

    public int totalBlocks() {
        return width * height;
    }
}
