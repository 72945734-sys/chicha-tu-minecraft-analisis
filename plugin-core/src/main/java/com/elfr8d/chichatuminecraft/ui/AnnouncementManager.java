package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Centralized server announcement coordinator (Bloque 3B):
 * - Rotating chat tips every 30 minutes (configurable interval, prefix, and messages in config.yml).
 * - Enforces a global minimum breathing gap (default 5 minutes) between automated broadcasts so
 *   periodic tips, Tinka notices, hourly Roulette notices (Phase 4), and server alerts never overlap.
 */
public final class AnnouncementManager {

    public enum AnnouncementChannel {
        ROTATING_TIP,
        TINKA,
        ROULETTE,
        SYSTEM
    }

    public record DispatchDecision(boolean allowed, long deferDelayMs, int nextIndex, String message) {}

    public static final int DEFAULT_INTERVAL_MINUTES = 30;
    public static final int DEFAULT_MIN_GAP_MINUTES = 5;
    public static final int DEFAULT_MIN_ONLINE_PLAYERS = 1;
    public static final String DEFAULT_PREFIX = "<#EAB308><bold>[Aviso]</bold> <#CBD5E1>";
    private static final int MAX_DEFER_ATTEMPTS = 3;

    public static final List<String> DEFAULT_MESSAGES = List.of(
        "<#F8FAFC>¿Buscas aventura? <#CBD5E1>Visita <#FACC15>La Rinconada <#CBD5E1>para minar minerales custom y cazar mobs de <#4ADE80>Gran Recompensa<#CBD5E1>. ¡Recuerda el reinicio diario a las 6:00 AM PET!",
        "<#F8FAFC>Comercio entre jugadores: <#CBD5E1>Usa <#FACC15>/mercado <#CBD5E1>para comprar o vender ítems y crear <#38BDF8>ofertas privadas P2P <#CBD5E1>para otro jugador.",
        "<#F8FAFC>Tienda Chicha: <#CBD5E1>En <#FACC15>/tienda <#CBD5E1>tienes muebles 3D y bloques de <#38BDF8>Construcción <#CBD5E1>(solo compra); en <#FACC15>/vender <#CBD5E1>los precios dinámicos se recuperan cada 24h.",
        "<#F8FAFC>Gana soles (S/): <#CBD5E1>Abre <#FACC15>/jobs <#CBD5E1>para subir tus oficios legales o arriesga en trabajos <#F87171>Clandestinos <#CBD5E1>(Choro y Asesino).",
        "<#F8FAFC>Tu Celular Chicha: <#CBD5E1>Usa <#FACC15>/cel <#CBD5E1>o clic derecho con tu celular para abrir GPS, Habla Pe, Ender Drive y todas las apps del servidor.",
        "<#F8FAFC>Protección contra jefes: <#CBD5E1>El <#FACC15>Amuleto Apu Anti-Boss <#CBD5E1>(en /tienda) te protege del agro de jefes mientras exploras o farmeas.",
        "<#4ADE80><bold>Recompensa por Exploits:</bold> <#CBD5E1>¿Encontraste un exploit, dupe o mecánica rota? <#FACC15>Repórtalo al staff <#CBD5E1>y recibe una recompensa en <#4ADE80>S/ <#CBD5E1>según la gravedad."
    );

    private final ChichaTuMinecraftCore plugin;
    private final Coordinator coordinator;
    private volatile String prefix = DEFAULT_PREFIX;
    private volatile int minOnlinePlayers = DEFAULT_MIN_ONLINE_PLAYERS;
    private BukkitTask schedulerTask;
    private final List<BukkitTask> deferredTasks = Collections.synchronizedList(new ArrayList<>());

    public AnnouncementManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.coordinator = new Coordinator(
            true,
            DEFAULT_INTERVAL_MINUTES * 60_000L,
            DEFAULT_MIN_GAP_MINUTES * 60_000L,
            DEFAULT_MESSAGES,
            System.currentTimeMillis()
        );
        reload();
    }

    public void start() {
        stop();
        // Poll every 30s so tips fire promptly once both interval and breathing gap are satisfied
        this.schedulerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickRotatingTips, 20L * 30L, 20L * 30L);
    }

    public void stop() {
        if (schedulerTask != null) {
            schedulerTask.cancel();
            schedulerTask = null;
        }
        synchronized (deferredTasks) {
            for (BukkitTask task : deferredTasks) {
                if (task != null) task.cancel();
            }
            deferredTasks.clear();
        }
    }

    public void reload() {
        FileConfiguration cfg = plugin.getConfig();
        boolean enabled = cfg.getBoolean("announcements.enabled", true);
        int intervalMin = Math.max(1, cfg.getInt("announcements.interval_minutes", DEFAULT_INTERVAL_MINUTES));
        int minGapMin = Math.max(0, cfg.getInt("announcements.min_gap_minutes", DEFAULT_MIN_GAP_MINUTES));
        this.minOnlinePlayers = Math.max(0, cfg.getInt("announcements.min_online_players", DEFAULT_MIN_ONLINE_PLAYERS));
        String configuredPrefix = cfg.getString("announcements.prefix", DEFAULT_PREFIX);
        this.prefix = (configuredPrefix == null || configuredPrefix.isBlank()) ? DEFAULT_PREFIX : configuredPrefix;

        List<String> raw = cfg.getStringList("announcements.messages");
        List<String> cleaned = new ArrayList<>();
        for (String line : raw) {
            if (line != null && !line.isBlank()) {
                cleaned.add(line.trim());
            }
        }
        List<String> finalMsgs = cleaned.isEmpty() ? DEFAULT_MESSAGES : cleaned;
        coordinator.configure(enabled, intervalMin * 60_000L, minGapMin * 60_000L, finalMsgs);
    }

    private void tickRotatingTips() {
        if (!coordinator.isEnabled()) return;
        if (Bukkit.getOnlinePlayers().size() < minOnlinePlayers) return;
        coordinator.pollRotatingTip(System.currentTimeMillis())
            .ifPresent(body -> Bukkit.broadcast(TextUtil.mm(prefix + body)));
    }

    /**
     * Attempts an immediate coordinated broadcast respecting the global minimum breathing gap.
     *
     * @return true if broadcast immediately, false if suppressed by the anti-overlap window.
     */
    public boolean broadcastScheduled(AnnouncementChannel channel, String miniMessageBody) {
        if (miniMessageBody == null || miniMessageBody.isBlank()) return false;
        DispatchDecision decision = coordinator.tryExternalBroadcast(channel, miniMessageBody, System.currentTimeMillis());
        if (!decision.allowed()) {
            return false;
        }
        Bukkit.broadcast(TextUtil.mm(formatChannelBody(channel, miniMessageBody)));
        return true;
    }

    /**
     * Broadcasts immediately if the breathing window is open; otherwise defers cleanly until the
     * minimum gap has elapsed so periodic notices never collide with tips or each other.
     *
     * @return true if sent immediately, false if queued for deferred delivery.
     */
    public boolean broadcastOrDefer(AnnouncementChannel channel, String miniMessageBody) {
        return broadcastOrDeferInternal(channel, miniMessageBody, 0);
    }

    private boolean broadcastOrDeferInternal(AnnouncementChannel channel, String miniMessageBody, int attempt) {
        if (miniMessageBody == null || miniMessageBody.isBlank()) return false;
        DispatchDecision decision = coordinator.tryExternalBroadcast(channel, miniMessageBody, System.currentTimeMillis());
        if (decision.allowed()) {
            Bukkit.broadcast(TextUtil.mm(formatChannelBody(channel, miniMessageBody)));
            return true;
        }
        if (attempt >= MAX_DEFER_ATTEMPTS) {
            return false;
        }
        long delayTicks = Math.max(20L, ((decision.deferDelayMs() + 1000L) * 20L) / 1000L);
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            deferredTasks.remove(holder[0]);
            if (Bukkit.getOnlinePlayers().size() < minOnlinePlayers) return;
            broadcastOrDeferInternal(channel, miniMessageBody, attempt + 1);
        }, delayTicks);
        deferredTasks.add(holder[0]);
        return false;
    }

    /**
     * Clean Phase 4 integration hook for hourly Roulette announcements without chat overlap.
     */
    public boolean broadcastRouletteNotice(String miniMessageBody) {
        return broadcastOrDefer(AnnouncementChannel.ROULETTE, miniMessageBody);
    }

    /**
     * Clean integration hook for periodic Tinka lottery notices without chat overlap.
     */
    public boolean broadcastTinkaNotice(String miniMessageBody) {
        return broadcastOrDefer(AnnouncementChannel.TINKA, miniMessageBody);
    }

    /**
     * Records an urgent external server broadcast (e.g. Rinconada reset warnings) so rotating tips
     * automatically hold back for the configured breathing window.
     */
    public void notifyExternalBroadcast() {
        coordinator.recordExternalBroadcast(System.currentTimeMillis());
    }

    public int messageCount() {
        return coordinator.messages().size();
    }

    public long intervalMs() {
        return coordinator.intervalMs();
    }

    public long minGapMs() {
        return coordinator.minGapMs();
    }

    private String formatChannelBody(AnnouncementChannel channel, String body) {
        if (channel == AnnouncementChannel.ROTATING_TIP) {
            return prefix + body;
        }
        return TextUtil.PREFIX + body;
    }

    // ==================== PURE STATIC HELPERS (JUnit 5 safe) ====================

    public static boolean canBroadcastNow(long lastBroadcastMs, long nowMs, long minGapMs) {
        if (lastBroadcastMs <= 0L || minGapMs <= 0L) return true;
        return (nowMs - lastBroadcastMs) >= minGapMs;
    }

    public static long remainingCooldownMs(long lastBroadcastMs, long nowMs, long minGapMs) {
        if (lastBroadcastMs <= 0L || minGapMs <= 0L) return 0L;
        return Math.max(0L, minGapMs - (nowMs - lastBroadcastMs));
    }

    public static int nextRotationIndex(int currentIndex, int messageCount) {
        if (messageCount <= 0) return -1;
        if (currentIndex < 0 || currentIndex >= messageCount) return 0;
        return (currentIndex + 1) % messageCount;
    }

    public static DispatchDecision evaluateRotatingTick(
        long lastBroadcastMs, long lastTipMs, long nowMs, long intervalMs, long minGapMs,
        int currentIndex, List<String> messages
    ) {
        if (messages == null || messages.isEmpty()) {
            return new DispatchDecision(false, 0L, -1, null);
        }
        long safeInterval = Math.max(1L, intervalMs);
        if (lastTipMs > 0L && (nowMs - lastTipMs) < safeInterval) {
            long waitInterval = safeInterval - (nowMs - lastTipMs);
            return new DispatchDecision(false, waitInterval, currentIndex, null);
        }
        if (!canBroadcastNow(lastBroadcastMs, nowMs, minGapMs)) {
            return new DispatchDecision(false, remainingCooldownMs(lastBroadcastMs, nowMs, minGapMs), currentIndex, null);
        }
        int safeIdx = (currentIndex < 0 || currentIndex >= messages.size()) ? 0 : currentIndex;
        String chosen = messages.get(safeIdx);
        int nextIdx = nextRotationIndex(safeIdx, messages.size());
        return new DispatchDecision(true, 0L, nextIdx, chosen);
    }

    /**
     * Pure, deterministic state machine for multi-channel broadcast coordination (Tips + Tinka + Roulette).
     */
    public static final class Coordinator {
        private boolean enabled;
        private long intervalMs;
        private long minGapMs;
        private List<String> messages;
        private int nextIndex;
        private long lastBroadcastMs;
        private long lastTipMs;

        public Coordinator(boolean enabled, long intervalMs, long minGapMs, List<String> messages, long startTimeMs) {
            this.enabled = enabled;
            this.intervalMs = Math.max(1000L, intervalMs);
            this.minGapMs = Math.max(0L, minGapMs);
            this.messages = messages == null ? List.of() : List.copyOf(messages);
            this.nextIndex = 0;
            this.lastBroadcastMs = 0L;
            this.lastTipMs = startTimeMs;
        }

        public synchronized void configure(boolean enabled, long intervalMs, long minGapMs, List<String> messages) {
            this.enabled = enabled;
            this.intervalMs = Math.max(1000L, intervalMs);
            this.minGapMs = Math.max(0L, minGapMs);
            this.messages = messages == null ? List.of() : List.copyOf(messages);
            if (this.messages.isEmpty()) {
                this.nextIndex = 0;
            } else if (this.nextIndex >= this.messages.size() || this.nextIndex < 0) {
                this.nextIndex = 0;
            }
        }

        public synchronized Optional<String> pollRotatingTip(long nowMs) {
            if (!enabled || messages.isEmpty()) return Optional.empty();
            DispatchDecision decision = evaluateRotatingTick(
                lastBroadcastMs, lastTipMs, nowMs, intervalMs, minGapMs, nextIndex, messages
            );
            if (!decision.allowed()) {
                return Optional.empty();
            }
            this.nextIndex = decision.nextIndex();
            this.lastBroadcastMs = nowMs;
            this.lastTipMs = nowMs;
            return Optional.ofNullable(decision.message());
        }

        public synchronized DispatchDecision tryExternalBroadcast(AnnouncementChannel channel, String message, long nowMs) {
            if (message == null || message.isBlank()) {
                return new DispatchDecision(false, 0L, nextIndex, null);
            }
            if (!canBroadcastNow(lastBroadcastMs, nowMs, minGapMs)) {
                return new DispatchDecision(false, remainingCooldownMs(lastBroadcastMs, nowMs, minGapMs), nextIndex, message);
            }
            this.lastBroadcastMs = nowMs;
            return new DispatchDecision(true, 0L, nextIndex, message);
        }

        public synchronized void recordExternalBroadcast(long nowMs) {
            if (nowMs > this.lastBroadcastMs) {
                this.lastBroadcastMs = nowMs;
            }
        }

        public synchronized boolean isEnabled() { return enabled; }
        public synchronized long intervalMs() { return intervalMs; }
        public synchronized long minGapMs() { return minGapMs; }
        public synchronized List<String> messages() { return messages; }
        public synchronized int nextIndex() { return nextIndex; }
        public synchronized long lastBroadcastMs() { return lastBroadcastMs; }
        public synchronized long lastTipMs() { return lastTipMs; }
    }
}
