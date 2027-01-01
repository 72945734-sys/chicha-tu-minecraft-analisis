package com.elfr8d.customframes.model;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory runtime state of an active picture/GIF including quantized map tile bytes
 * and playback cursor for zero-allocation async packet streaming.
 */
public final class LoadedFrame {

    private final FrameRecord record;
    // frames[frameIndex][tileIndex] = byte[16384] (128x128 Minecraft map color bytes)
    private final byte[][][] frames;
    private final double centerX;
    private final double centerY;
    private final double centerZ;
    private final Set<UUID> staticViewersSent = ConcurrentHashMap.newKeySet();

    private volatile int currentFrameIndex = 0;
    private volatile long nextFrameAtMs = 0L;

    public LoadedFrame(FrameRecord record, byte[][][] frames, double centerX, double centerY, double centerZ) {
        this.record = record;
        this.frames = frames;
        this.centerX = centerX;
        this.centerY = centerY;
        this.centerZ = centerZ;
        long initialDelay = record.frameDelaysMs().length > 0 ? record.frameDelaysMs()[0] : 100L;
        this.nextFrameAtMs = System.currentTimeMillis() + initialDelay;
    }

    public FrameRecord record() {
        return record;
    }

    public byte[][][] frames() {
        return frames;
    }

    public double centerX() {
        return centerX;
    }

    public double centerY() {
        return centerY;
    }

    public double centerZ() {
        return centerZ;
    }

    public boolean isAnimated() {
        return record.type() == FrameRecord.MediaType.GIF && frames.length > 1;
    }

    public int currentFrameIndex() {
        return currentFrameIndex;
    }

    public boolean advanceIfDue(long nowMs) {
        if (!isAnimated()) return false;
        if (nowMs < nextFrameAtMs) return false;
        int next = (currentFrameIndex + 1) % frames.length;
        currentFrameIndex = next;
        int[] delays = record.frameDelaysMs();
        int delay = (next < delays.length && delays[next] > 0) ? delays[next] : 100;
        nextFrameAtMs = nowMs + delay;
        return true;
    }

    public byte[][] currentTiles() {
        int idx = Math.min(currentFrameIndex, Math.max(0, frames.length - 1));
        return frames[idx];
    }

    public boolean markStaticSent(UUID playerUuid) {
        return staticViewersSent.add(playerUuid);
    }

    public void clearViewer(UUID playerUuid) {
        staticViewersSent.remove(playerUuid);
    }
}
