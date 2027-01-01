package com.elfr8d.chichatuminecraft.phone;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure state and validation service for Ender Drive player-to-player teleports
 * (both normal TPA and reverse TPA / tpahere). No Bukkit dependencies for JUnit 5 testability.
 */
public final class EnderDriveTpaService {

    public static final long TPA_EXPIRE_MS = 45_000L;
    public static final long TPA_COOLDOWN_MS = 10_000L;

    public enum TpaDirection {
        TO_TARGET,
        TO_REQUESTER
    }

    public record PendingTpa(
        UUID requesterUuid,
        String requesterName,
        UUID targetUuid,
        TpaDirection direction,
        double price,
        long createdAtMs,
        long expiresAtMs
    ) {
        public boolean isReverse() {
            return direction == TpaDirection.TO_REQUESTER;
        }

        public boolean isExpired(long nowMs) {
            return nowMs > expiresAtMs;
        }
    }

    public record RequestValidation(boolean allowed, String errorMessage) {
        public static RequestValidation ok() {
            return new RequestValidation(true, null);
        }

        public static RequestValidation fail(String message) {
            return new RequestValidation(false, message);
        }
    }

    private final Map<UUID, PendingTpa> pendingByTarget = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastRequestAtByRequester = new ConcurrentHashMap<>();

    public RequestValidation validateRequest(
        UUID requesterUuid,
        UUID targetUuid,
        boolean targetOnline,
        boolean worldValid,
        TpaDirection direction,
        long nowMs
    ) {
        if (requesterUuid == null || targetUuid == null || !targetOnline) {
            return RequestValidation.fail("Ese jugador ya no está conectado.");
        }
        if (requesterUuid.equals(targetUuid)) {
            return RequestValidation.fail(direction == TpaDirection.TO_REQUESTER
                ? "No puedes pedirte un TP inverso a ti mismo."
                : "No puedes pedirte TP a ti mismo.");
        }
        if (!worldValid) {
            return RequestValidation.fail("[Ender Drive] El mundo de origen o destino no permite teletransporte.");
        }
        long remainingSec = remainingCooldownSeconds(requesterUuid, nowMs);
        if (remainingSec > 0) {
            return RequestValidation.fail("[Ender Drive] Espera " + remainingSec + "s antes de enviar otra solicitud de TP.");
        }
        return RequestValidation.ok();
    }

    public long remainingCooldownSeconds(UUID requesterUuid, long nowMs) {
        if (requesterUuid == null) return 0L;
        Long last = lastRequestAtByRequester.get(requesterUuid);
        if (last == null) return 0L;
        long endsAt = last + TPA_COOLDOWN_MS;
        if (endsAt <= nowMs) return 0L;
        return Math.max(1L, (endsAt - nowMs + 999L) / 1000L);
    }

    public PendingTpa registerRequest(
        UUID requesterUuid,
        String requesterName,
        UUID targetUuid,
        TpaDirection direction,
        double price,
        long nowMs
    ) {
        PendingTpa req = new PendingTpa(
            requesterUuid,
            requesterName,
            targetUuid,
            direction,
            Math.max(0.0, price),
            nowMs,
            nowMs + TPA_EXPIRE_MS
        );
        pendingByTarget.put(targetUuid, req);
        lastRequestAtByRequester.put(requesterUuid, nowMs);
        return req;
    }

    public Optional<PendingTpa> popValidPending(UUID targetUuid, long nowMs) {
        if (targetUuid == null) return Optional.empty();
        PendingTpa req = pendingByTarget.remove(targetUuid);
        if (req == null || req.isExpired(nowMs)) {
            return Optional.empty();
        }
        return Optional.of(req);
    }

    public Optional<PendingTpa> peekPending(UUID targetUuid, long nowMs) {
        if (targetUuid == null) return Optional.empty();
        PendingTpa req = pendingByTarget.get(targetUuid);
        if (req == null || req.isExpired(nowMs)) {
            pendingByTarget.remove(targetUuid, req);
            return Optional.empty();
        }
        return Optional.of(req);
    }

    public void clearForPlayer(UUID playerUuid) {
        if (playerUuid == null) return;
        pendingByTarget.remove(playerUuid);
        pendingByTarget.entrySet().removeIf(e -> playerUuid.equals(e.getValue().requesterUuid()));
        lastRequestAtByRequester.remove(playerUuid);
    }

    public void clearAll() {
        pendingByTarget.clear();
        lastRequestAtByRequester.clear();
    }
}
