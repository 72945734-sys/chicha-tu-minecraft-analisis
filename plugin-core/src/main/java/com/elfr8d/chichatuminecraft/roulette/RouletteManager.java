package com.elfr8d.chichatuminecraft.roulette;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.security.SecureRandom;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Daily Roulette / Pooled Jackpot engine (Bloque 4B):
 * - America/Lima schedule: 12:00 OPEN -> 21:30 LOCKED -> 22:00 DRAWN/REFUNDED.
 * - Startup catch-up for any overdue OPEN/LOCKED round (atomic SQLite transition).
 * - Hourly coordinated announcements via AnnouncementManager.broadcastRouletteNotice.
 * - Live spin animation hook via RouletteGui + crash-safe payout flush on disable.
 */
public final class RouletteManager {

    private static final String KV_LAST_HOURLY_NOTICE = "roulette_last_hourly_notice";

    private final ChichaTuMinecraftCore plugin;
    private final Random rng = new SecureRandom();
    private BukkitTask schedulerTask;
    private volatile String lastAnnouncedHourKey = "";
    private volatile Runnable pendingSpinCompletion;

    public RouletteManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        this.lastAnnouncedHourKey = plugin.db().getKv(KV_LAST_HOURLY_NOTICE).orElse("");
        // Immediate startup catch-up (resolves overdue past/22:00+ rounds atomically without spin delay)
        runCatchUpAndLifecycle(false);
        // Poll every 15 seconds so 12:00 open, hourly notices, 21:30 lock, and 22:00 draw fire promptly
        this.schedulerTask = Bukkit.getScheduler().runTaskTimer(
            plugin, () -> runCatchUpAndLifecycle(true), 20L * 15L, 20L * 15L
        );
    }

    public void stop() {
        if (schedulerTask != null) {
            schedulerTask.cancel();
            schedulerTask = null;
        }
        // Flush any in-flight spin payout so a mid-spin /stop never drops a won jackpot
        Runnable pending = this.pendingSpinCompletion;
        if (pending != null) {
            this.pendingSpinCompletion = null;
            try {
                pending.run();
            } catch (Throwable t) {
                plugin.getLogger().warning("[Ruleta] Error al entregar premio pendiente al apagar: " + t.getMessage());
            }
        }
        if (plugin.rouletteGui() != null) {
            plugin.rouletteGui().stopActiveSpin();
        }
    }

    public ZonedDateTime nowLima() {
        return ZonedDateTime.now(RouletteLogic.LIMA_ZONE);
    }

    public synchronized void runCatchUpAndLifecycle(boolean allowLiveAnimation) {
        ZonedDateTime now = nowLima();
        String todayId = RouletteLogic.roundIdFor(now);

        // 1. Resolve any overdue unresolved round (past days or today >= 22:00)
        List<DatabaseManager.RouletteRoundRecord> unresolved = plugin.db().getUnresolvedRouletteRounds();
        for (DatabaseManager.RouletteRoundRecord round : unresolved) {
            if (RouletteLogic.isRoundDueForResolution(round.roundId(), now)) {
                boolean liveSpin = allowLiveAnimation && todayId.equals(round.roundId());
                resolveRound(round, liveSpin);
            } else if ("OPEN".equals(round.status()) && RouletteLogic.isRoundDueForLock(round.roundId(), now)) {
                if (plugin.db().lockRouletteRound(round.roundId())) {
                    announceLock(round.roundId());
                }
            }
        }

        // 2. Ensure today's round exists once inside the OPEN window (12:00..21:29)
        Optional<DatabaseManager.RouletteRoundRecord> todayOpt = plugin.db().getRouletteRound(todayId);
        if (todayOpt.isEmpty() && RouletteLogic.shouldOpenTodayRound(now)) {
            RouletteLogic.PrizeSpec basePrize = RouletteLogic.selectWeightedBasePrize(
                plugin.economyConfig().rouletteBasePrizes(), rng.nextDouble()
            );
            plugin.db().createRouletteRoundIfAbsent(
                todayId, basePrize.key(), basePrize.label(), System.currentTimeMillis()
            );
            todayOpt = plugin.db().getRouletteRound(todayId);
        }

        // 3. Hourly announcement within 12:00..22:00 while today's round is active (OPEN/LOCKED)
        if (todayOpt.isPresent()) {
            DatabaseManager.RouletteRoundRecord today = todayOpt.get();
            boolean resolved = "DRAWN".equals(today.status()) || "REFUNDED".equals(today.status());
            Optional<String> hourKeyOpt = RouletteLogic.hourlyNoticeKey(now, resolved);
            if (hourKeyOpt.isPresent() && !hourKeyOpt.get().equals(lastAnnouncedHourKey)) {
                String hourKey = hourKeyOpt.get();
                this.lastAnnouncedHourKey = hourKey;
                plugin.db().setKv(KV_LAST_HOURLY_NOTICE, hourKey);
                emitHourlySummary(today);
            }
        }
    }

    /**
     * Places an initial bet or adds an additional stake for the player in today's OPEN round.
     * Withdraws via EconomyBridge before writing SQLite, refunding immediately if SQLite rejects.
     */
    public boolean placeBet(Player player, double amount) {
        if (player == null || !player.isOnline()) return false;
        if (!AuthBridge.isAuthenticated(player)) {
            player.sendMessage(TextUtil.msg("<#F87171>Inicia sesión primero para apostar en la Ruleta."));
            return false;
        }

        ZonedDateTime now = nowLima();
        RouletteLogic.SchedulePhase phase = RouletteLogic.phaseAt(now);
        if (phase != RouletteLogic.SchedulePhase.OPEN) {
            String reason = switch (phase) {
                case BEFORE_OPEN -> "La Ruleta abre todos los días a las <#FACC15>12:00 PET<#F87171>.";
                case LOCKED -> "Las apuestas cerraron a las <#FACC15>21:30 PET<#F87171>. ¡El sorteo es a las 22:00!";
                case AFTER_DRAW -> "La ronda de hoy ya terminó. Vuelve mañana a las <#FACC15>12:00 PET<#F87171>.";
                default -> "La Ruleta no acepta apuestas en este momento.";
            };
            player.sendMessage(TextUtil.msg("<#F87171>" + reason));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        double minBet = plugin.economyConfig().rouletteMinBetSoles();
        if (!RouletteLogic.isValidBetAmount(amount, minBet)) {
            player.sendMessage(TextUtil.msg("<#F87171>La apuesta mínima es <#FACC15>" + TextUtil.formatSoles(minBet) + "<#F87171>."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        String todayId = RouletteLogic.roundIdFor(now);
        Optional<DatabaseManager.RouletteRoundRecord> roundOpt = plugin.db().getRouletteRound(todayId);
        if (roundOpt.isEmpty()) {
            runCatchUpAndLifecycle(false);
            roundOpt = plugin.db().getRouletteRound(todayId);
        }
        if (roundOpt.isEmpty() || !"OPEN".equals(roundOpt.get().status())) {
            player.sendMessage(TextUtil.msg("<#F87171>La ronda de hoy ya cerró apuestas."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        if (!plugin.eco().has(player, amount)) {
            player.sendMessage(TextUtil.msg("<#F87171>Saldo insuficiente. Necesitas <#FACC15>"
                + TextUtil.formatSoles(amount) + " <#94A3B8>(tu saldo: "
                + TextUtil.formatSoles(plugin.eco().getBalance(player)) + ")."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        if (!plugin.eco().withdraw(player, amount)) {
            player.sendMessage(TextUtil.msg("<#F87171>No se pudo descontar el saldo en este momento."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        boolean persisted = plugin.db().addRouletteContribution(
            todayId, player.getUniqueId(), player.getName(), amount, System.currentTimeMillis()
        );
        if (!persisted) {
            // Atomic rollback: return withdrawn Soles immediately
            depositOrQueueOffline(player.getUniqueId(), amount, "Reversión de apuesta Ruleta (" + todayId + ")");
            player.sendMessage(TextUtil.msg("<#F87171>No se pudo registrar tu apuesta (la ronda pudo haber cerrado). Tu saldo fue devuelto."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        List<DatabaseManager.RouletteEntryRecord> entries = plugin.db().getRouletteEntries(todayId);
        double totalPot = entries.stream().mapToDouble(DatabaseManager.RouletteEntryRecord::amount).sum();
        double myStake = entries.stream()
            .filter(e -> e.playerUuid().equals(player.getUniqueId()))
            .mapToDouble(DatabaseManager.RouletteEntryRecord::amount)
            .findFirst().orElse(amount);
        double pct = RouletteLogic.computeWinChancePercent(myStake, totalPot);

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.25f);
        player.sendMessage(TextUtil.msg(
            "<#4ADE80>✔ Apostaste <#FACC15>" + TextUtil.formatSoles(amount)
                + " <#CBD5E1>en la Ruleta Diaria! Tu aporte total: <#FACC15>" + TextUtil.formatSoles(myStake)
                + " <#94A3B8>(" + String.format("%.1f%%", pct) + " del pozo de " + TextUtil.formatSoles(totalPot) + ")."
        ));
        return true;
    }

    public Optional<DatabaseManager.RouletteRoundRecord> getTodayRound() {
        return plugin.db().getRouletteRound(RouletteLogic.roundIdFor(nowLima()));
    }

    public List<DatabaseManager.RouletteEntryRecord> getEntries(String roundId) {
        return plugin.db().getRouletteEntries(roundId);
    }

    public Optional<DatabaseManager.RouletteRoundRecord> getLatestResolvedRound() {
        return plugin.db().getLatestResolvedRouletteRound();
    }

    public Optional<RouletteLogic.PrizeSpec> findPrizeSpec(String prizeKey) {
        if (prizeKey == null || prizeKey.isBlank()) return Optional.empty();
        for (RouletteLogic.PrizeSpec spec : plugin.economyConfig().rouletteBasePrizes()) {
            if (prizeKey.equalsIgnoreCase(spec.key())) {
                return Optional.of(spec);
            }
        }
        for (RouletteLogic.PrizeSpec spec : RouletteLogic.defaultBasePrizes()) {
            if (prizeKey.equalsIgnoreCase(spec.key())) {
                return Optional.of(spec);
            }
        }
        return Optional.empty();
    }

    // ==================== RESOLUTION & PAYOUT ====================

    private void resolveRound(DatabaseManager.RouletteRoundRecord round, boolean withLiveSpinAnimation) {
        List<DatabaseManager.RouletteEntryRecord> dbEntries = plugin.db().getRouletteEntries(round.roundId());
        List<RouletteLogic.ParticipantStake> stakes = dbEntries.stream()
            .map(e -> new RouletteLogic.ParticipantStake(e.playerUuid(), e.playerName(), e.amount()))
            .toList();

        double feeRate = plugin.economyConfig().rouletteHouseFeeRate();
        int minParticipants = plugin.economyConfig().rouletteMinParticipants();
        RouletteLogic.ResolutionPlan plan = RouletteLogic.planResolution(stakes, feeRate, minParticipants, rng.nextDouble());

        String winnerUuidStr = plan.winner() != null ? plan.winner().uuid().toString() : "";
        String winnerName = plan.winner() != null ? plan.winner().name() : "";

        // Atomic transition guard: only proceeds if rowsAffected == 1
        boolean transitioned = plugin.db().resolveRouletteRoundAtomically(
            round.roundId(),
            plan.outcome().name(),
            winnerUuidStr,
            winnerName,
            plan.payout().totalPot(),
            plan.payout().winnerPayout(),
            System.currentTimeMillis()
        );
        if (!transitioned) {
            return;
        }

        if (plan.outcome() == RouletteLogic.RoundStatus.REFUNDED) {
            for (RouletteLogic.ParticipantStake refund : plan.refunds()) {
                depositOrQueueOffline(
                    refund.uuid(),
                    refund.amount(),
                    "Reembolso 100% Ruleta Diaria (" + round.roundId() + ", menos de " + minParticipants + " participantes)"
                );
                Player online = Bukkit.getPlayer(refund.uuid());
                if (online != null) {
                    online.sendMessage(TextUtil.msg(
                        "<#FACC15>La Ruleta del " + round.roundId() + " no alcanzó el mínimo de " + minParticipants
                            + " participantes. Se te devolvió el <#4ADE80>100% (" + TextUtil.formatSoles(refund.amount()) + ")<#FACC15>."
                    ));
                }
            }
            if (!plan.refunds().isEmpty() && !Bukkit.getOnlinePlayers().isEmpty() && plugin.announcements() != null) {
                plugin.announcements().broadcastRouletteNotice(
                    "<#FACC15><bold>Ruleta Diaria (" + round.roundId() + "):</bold> "
                        + "<#CBD5E1>Cancelada por falta de participantes (mín. " + minParticipants + "). "
                        + "<#4ADE80>Se reembolsó el 100% de los aportes."
                );
            }
            return;
        }

        // DRAWN outcome
        RouletteLogic.ParticipantStake winner = plan.winner();
        RouletteLogic.PayoutBreakdown breakdown = plan.payout();
        RouletteLogic.PrizeSpec prizeSpec = findPrizeSpec(round.basePrizeKey())
            .orElseGet(() -> RouletteLogic.selectWeightedBasePrize(plugin.economyConfig().rouletteBasePrizes(), rng.nextDouble()));

        Runnable deliverAndAnnounce = () -> {
            this.pendingSpinCompletion = null;
            deliverWinnerPrizes(round.roundId(), winner, breakdown, prizeSpec, round.basePrizeLabel());
        };

        boolean shouldAnimate = withLiveSpinAnimation
            && plugin.rouletteGui() != null
            && !Bukkit.getOnlinePlayers().isEmpty();

        if (shouldAnimate) {
            this.pendingSpinCompletion = deliverAndAnnounce;
            if (plugin.announcements() != null) {
                plugin.announcements().broadcastRouletteNotice(
                    "<#FACC15><bold>¡LA RULETA DIARIA ESTÁ GIRANDO!</bold> "
                        + "<#CBD5E1>Pozo: <#4ADE80>" + TextUtil.formatSoles(breakdown.totalPot())
                        + " <#94A3B8>| <#CBD5E1>Premio base: <#FACC15>" + round.basePrizeLabel()
                        + " <#38BDF8><click:run_command:'/ruleta'>[Ver giro en vivo]</click>"
                );
            }
            plugin.rouletteGui().startLiveSpin(
                round.roundId(), round.basePrizeLabel(), stakes, winner, breakdown, deliverAndAnnounce
            );
        } else {
            deliverAndAnnounce.run();
        }
    }

    private void deliverWinnerPrizes(
        String roundId,
        RouletteLogic.ParticipantStake winner,
        RouletteLogic.PayoutBreakdown breakdown,
        RouletteLogic.PrizeSpec prizeSpec,
        String storedPrizeLabel
    ) {
        UUID winnerUuid = winner.uuid();
        double potPayout = breakdown.winnerPayout();
        depositOrQueueOffline(winnerUuid, potPayout, "Premio Pozo Ruleta Diaria (" + roundId + ")");

        String finalPrizeLabel = (storedPrizeLabel != null && !storedPrizeLabel.isBlank())
            ? storedPrizeLabel : prizeSpec.label();
        boolean routedToMailbox = false;

        switch (prizeSpec.type().toUpperCase()) {
            case RouletteLogic.PRIZE_TYPE_SOLES -> {
                depositOrQueueOffline(winnerUuid, prizeSpec.solesBonus(), "Bono Base Ruleta Diaria (" + roundId + ")");
            }
            case RouletteLogic.PRIZE_TYPE_OVERCHARGED_BOOK -> {
                OverchargedBookFactory.CreatedBook created = OverchargedBookFactory.createRandomOverchargedBook(rng);
                finalPrizeLabel = created.friendlyLabel();
                routedToMailbox = deliverItemPrize(winnerUuid, roundId, OverchargedBookFactory.OVERCHARGED_BOOK_ID, created.item());
            }
            case RouletteLogic.PRIZE_TYPE_ITEM -> {
                ItemStack item = ItemUtil.buildItem(prizeSpec.itemId(), prizeSpec.amount());
                routedToMailbox = deliverItemPrize(winnerUuid, roundId, prizeSpec.itemId(), item);
            }
            default -> {}
        }

        Player onlineWinner = Bukkit.getPlayer(winnerUuid);
        if (onlineWinner != null) {
            onlineWinner.playSound(onlineWinner.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.1f);
            String extraMsg = routedToMailbox
                ? " <#38BDF8>Tu premio base quedó guardado en <#FACC15>/recompensas<#38BDF8>."
                : "";
            onlineWinner.sendMessage(TextUtil.msg(
                "<#4ADE80><bold>¡GANASTE LA RULETA DIARIA!</bold> <#CBD5E1>Recibiste <#4ADE80>"
                    + TextUtil.formatSoles(potPayout) + " <#94A3B8>(95% del pozo) <#CBD5E1>+ <#FACC15>"
                    + finalPrizeLabel + "<#CBD5E1>!" + extraMsg
            ));
        }

        String broadcast = "<#FACC15><bold>¡Ganador de la Ruleta Diaria (" + roundId + ")!</bold> "
            + "<#4ADE80><bold>" + winner.name() + "</bold> <#CBD5E1>se llevó <#4ADE80>"
            + TextUtil.formatSoles(potPayout) + " <#94A3B8>(95% de " + TextUtil.formatSoles(breakdown.totalPot())
            + ", 5% sumidero) <#CBD5E1>+ <#FACC15>" + finalPrizeLabel + "<#CBD5E1>!";

        if (plugin.announcements() != null && !Bukkit.getOnlinePlayers().isEmpty()) {
            plugin.announcements().broadcastRouletteNotice(broadcast);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.15f);
        }
    }

    /**
     * Delivers an item prize directly to an online player's inventory when space exists,
     * otherwise stores the exact serialized ItemStack (preserving NBT/PDC/enchantments) in /recompensas.
     *
     * @return true if any part was routed to /recompensas mailbox.
     */
    private boolean deliverItemPrize(UUID winnerUuid, String roundId, String itemId, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;
        String source = "Ruleta Diaria (" + roundId + ")";
        Player online = Bukkit.getPlayer(winnerUuid);
        if (online != null && online.isOnline()) {
            var leftovers = online.getInventory().addItem(stack.clone());
            if (leftovers.isEmpty()) {
                return false;
            }
            for (ItemStack left : leftovers.values()) {
                plugin.db().addPendingReward(winnerUuid, source, itemId, left.getAmount(), ItemUtil.serializeBase64(left));
            }
            return true;
        }
        // Offline winner -> exact item goes safely into /recompensas mailbox
        plugin.db().addPendingReward(winnerUuid, source, itemId, stack.getAmount(), ItemUtil.serializeBase64(stack));
        return true;
    }

    private void depositOrQueueOffline(UUID playerUuid, double amount, String reason) {
        if (playerUuid == null || !Double.isFinite(amount) || amount <= 0.0) return;
        OfflinePlayer offline = Bukkit.getOfflinePlayer(playerUuid);
        if (!plugin.eco().depositUncapped(offline, amount)) {
            plugin.db().addOfflinePayout(playerUuid, amount, reason);
        }
    }

    private void announceLock(String roundId) {
        if (plugin.announcements() == null || Bukkit.getOnlinePlayers().isEmpty()) return;
        Optional<DatabaseManager.RouletteRoundRecord> roundOpt = plugin.db().getRouletteRound(roundId);
        if (roundOpt.isEmpty()) return;
        DatabaseManager.RouletteRoundRecord r = roundOpt.get();
        List<RouletteLogic.ParticipantStake> stakes = plugin.db().getRouletteEntries(roundId).stream()
            .map(e -> new RouletteLogic.ParticipantStake(e.playerUuid(), e.playerName(), e.amount()))
            .toList();
        plugin.announcements().broadcastRouletteNotice(
            RouletteLogic.formatHourlyAnnouncement("LOCKED", r.basePrizeLabel(), r.totalPot(), stakes, 6)
        );
    }

    private void emitHourlySummary(DatabaseManager.RouletteRoundRecord round) {
        if (plugin.announcements() == null || Bukkit.getOnlinePlayers().isEmpty()) return;
        List<RouletteLogic.ParticipantStake> stakes = plugin.db().getRouletteEntries(round.roundId()).stream()
            .map(e -> new RouletteLogic.ParticipantStake(e.playerUuid(), e.playerName(), e.amount()))
            .toList();
        plugin.announcements().broadcastRouletteNotice(
            RouletteLogic.formatHourlyAnnouncement(round.status(), round.basePrizeLabel(), round.totalPot(), stakes, 6)
        );
    }
}
