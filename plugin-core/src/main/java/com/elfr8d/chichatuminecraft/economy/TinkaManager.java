package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * La Tinka Chicha — Bóveda comunitaria semanal alimentada por TPs, impuestos de /mercado y servicios,
 * con sorteo dramático EN VIVO los sábados a las 21:00 (America/Lima) y boletos extra de peso controlado.
 */
public final class TinkaManager {

    public static final String KV_POOL = "tinka_pool_soles";
    public static final String KV_LAST_DRAW_DAY = "tinka_last_draw_day";
    public static final String KV_LAST_WINNERS = "tinka_last_winners";
    private static final UUID SYSTEM_UUID = new UUID(0L, 0L);

    public record Candidate(UUID uuid, String name, double weight, int extraTickets, double weeklyContrib) {}

    private final ChichaTuMinecraftCore plugin;
    private double poolSoles = 0.0;
    private String lastScheduledDrawDay = "";
    private String lastWinnersSummary = "Aún sin sorteos realizados";
    private String lastReminderSentKey = "";
    private volatile boolean drawInProgress = false;
    private BukkitTask scheduleTask;

    public TinkaManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public synchronized void start() {
        this.poolSoles = plugin.db().getKv(KV_POOL)
            .map(s -> {
                try { return Math.max(0.0, Double.parseDouble(s)); }
                catch (NumberFormatException e) { return 0.0; }
            })
            .orElse(0.0);
        this.lastScheduledDrawDay = plugin.db().getKv(KV_LAST_DRAW_DAY).orElse("");
        this.lastWinnersSummary = plugin.db().getKv(KV_LAST_WINNERS).orElse("Aún sin sorteos realizados");
        if (this.scheduleTask == null) {
            this.scheduleTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickSchedule, 200L, 200L);
        }
    }

    public synchronized void stop() {
        if (this.scheduleTask != null) {
            this.scheduleTask.cancel();
            this.scheduleTask = null;
        }
    }

    // ------------------------------------------------------------------
    // Helpers estáticos puros (testeables sin servidor)
    // ------------------------------------------------------------------

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public static double computePlayerWeight(int extraTickets, double extraTicketWeight) {
        return round2(1.0 + Math.max(0, extraTickets) * Math.max(0.0, extraTicketWeight));
    }

    public static double computePrizePerWinner(double pool, double shareRatio, double maxPayout) {
        if (pool <= 0.0 || shareRatio <= 0.0 || maxPayout <= 0.0) return 0.0;
        return round2(Math.min(maxPayout, pool * shareRatio));
    }

    public static List<Candidate> pickWeightedWinnersWithoutReplacement(List<Candidate> pool, int maxWinners, Random rng) {
        List<Candidate> remaining = new ArrayList<>(pool);
        List<Candidate> winners = new ArrayList<>();
        int target = Math.min(Math.max(0, maxWinners), remaining.size());
        for (int pick = 0; pick < target; pick++) {
            double totalWeight = 0.0;
            for (Candidate c : remaining) {
                totalWeight += Math.max(0.0001, c.weight());
            }
            double r = rng.nextDouble() * totalWeight;
            double acc = 0.0;
            int chosenIdx = remaining.size() - 1;
            for (int i = 0; i < remaining.size(); i++) {
                acc += Math.max(0.0001, remaining.get(i).weight());
                if (r <= acc) {
                    chosenIdx = i;
                    break;
                }
            }
            winners.add(remaining.remove(chosenIdx));
        }
        return winners;
    }

    // ------------------------------------------------------------------
    // Consultas de estado y horario
    // ------------------------------------------------------------------

    public synchronized double getPoolSoles() {
        return poolSoles;
    }

    public synchronized String getLastWinnersSummary() {
        return lastWinnersSummary;
    }

    public boolean isDrawInProgress() {
        return drawInProgress;
    }

    public DayOfWeek resolveDrawDay() {
        try {
            return DayOfWeek.valueOf(plugin.economyConfig().tinkaDrawDayOfWeek().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return DayOfWeek.SATURDAY;
        }
    }

    public ZonedDateTime getNextDrawDateTime(ZonedDateTime now) {
        var eco = plugin.economyConfig();
        DayOfWeek targetDay = resolveDrawDay();
        ZonedDateTime candidate;
        if (now.getDayOfWeek() == targetDay) {
            candidate = now.withHour(eco.tinkaDrawHour()).withMinute(eco.tinkaDrawMinute()).withSecond(0).withNano(0);
            String todayKey = now.toLocalDate().toString();
            if (!now.isBefore(candidate) || todayKey.equals(lastScheduledDrawDay)) {
                candidate = candidate.with(TemporalAdjusters.next(targetDay));
            }
        } else {
            candidate = now.with(TemporalAdjusters.next(targetDay))
                .withHour(eco.tinkaDrawHour()).withMinute(eco.tinkaDrawMinute()).withSecond(0).withNano(0);
        }
        return candidate;
    }

    public String formatCountdownToNextDraw() {
        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        ZonedDateTime next = getNextDrawDateTime(now);
        long sec = Math.max(0L, Duration.between(now, next).getSeconds());
        return TextUtil.formatDuration(sec);
    }

    public boolean isTicketWindowClosed(ZonedDateTime now) {
        if (drawInProgress) return true;
        var eco = plugin.economyConfig();
        if (now.getDayOfWeek() != resolveDrawDay()) return false;
        String todayKey = now.toLocalDate().toString();
        if (todayKey.equals(lastScheduledDrawDay)) return false;
        ZonedDateTime todayDraw = now.withHour(eco.tinkaDrawHour()).withMinute(eco.tinkaDrawMinute()).withSecond(0).withNano(0);
        long secUntil = Duration.between(now, todayDraw).getSeconds();
        return secUntil >= 0 && secUntil < eco.tinkaTicketCloseMinutesBefore() * 60L;
    }

    // ------------------------------------------------------------------
    // Recaudación automática al Pozo + Aporte Semanal
    // ------------------------------------------------------------------

    public void recordEnderDriveFee(Player p, double fee) {
        if (p == null) return;
        recordPoolIncome(p.getUniqueId(), p.getName(), fee, plugin.economyConfig().tinkaEnderDrivePoolRatio());
    }

    public void recordServiceFee(Player p, double fee) {
        if (p == null) return;
        recordPoolIncome(p.getUniqueId(), p.getName(), fee, plugin.economyConfig().tinkaServicesPoolRatio());
    }

    public void recordMarketTax(UUID contributorUuid, String contributorName, double taxRetained) {
        recordPoolIncome(contributorUuid, contributorName, taxRetained, plugin.economyConfig().tinkaMarketTaxPoolRatio());
    }

    public synchronized void addAdminBonusToPool(double amount) {
        if (amount <= 0.0 || !Double.isFinite(amount)) return;
        this.poolSoles = round2(this.poolSoles + amount);
        plugin.db().setKv(KV_POOL, String.valueOf(this.poolSoles));
    }

    public void recordPoolIncome(UUID contributorUuid, String contributorName, double baseAmount, double ratio) {
        var eco = plugin.economyConfig();
        if (!eco.tinkaEnabled() || baseAmount <= 0.0 || ratio <= 0.0 || !Double.isFinite(baseAmount)) return;
        double added = round2(baseAmount * ratio);
        if (added <= 0.0) return;
        synchronized (this) {
            this.poolSoles = round2(this.poolSoles + added);
            plugin.db().setKv(KV_POOL, String.valueOf(this.poolSoles));
        }
        if (contributorUuid != null) {
            plugin.db().addTinkaContribution(contributorUuid, contributorName, added);
        }
    }

    // ------------------------------------------------------------------
    // Compra de Boletos Extra (400 S/, +12% peso, máx. 3/semana)
    // ------------------------------------------------------------------

    public boolean buyExtraTicket(Player p) {
        var eco = plugin.economyConfig();
        if (!eco.tinkaEnabled()) {
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] El sorteo semanal está deshabilitado temporalmente."));
            return false;
        }
        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        if (isTicketWindowClosed(now)) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] La ventanilla de boletos extra ya cerró para el sorteo de hoy."));
            return false;
        }
        DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(p.getUniqueId(), p.getName());
        double minContrib = eco.tinkaMinWeeklyContribution();
        if (entry.weeklyContrib() + 1e-6 < minContrib) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] Primero debes clasificar aportando al menos <#FACC15>"
                + TextUtil.formatSoles(minContrib) + " <#F87171>en la semana (llevas <#38BDF8>"
                + TextUtil.formatSoles(entry.weeklyContrib()) + "<#F87171> usando TPs, mercado o servicios)."));
            return false;
        }
        int maxTickets = eco.tinkaMaxExtraTickets();
        if (entry.extraTickets() >= maxTickets) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] Ya compraste el máximo de <#FACC15>" + maxTickets + " boletos extra <#F87171>esta semana."));
            return false;
        }
        double price = eco.tinkaExtraTicketPrice();
        if (!plugin.eco().has(p, price) || !plugin.eco().withdraw(p, price)) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] Saldo insuficiente. El boleto extra cuesta <#FACC15>" + TextUtil.formatSoles(price) + "<#F87171>."));
            return false;
        }
        if (!plugin.db().incrementTinkaExtraTicket(p.getUniqueId(), p.getName(), maxTickets)) {
            plugin.eco().deposit(p, price);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] No se pudo registrar el boleto; se reembolsó tu dinero."));
            return false;
        }
        double toPool = round2(price * eco.tinkaExtraTicketPoolRatio());
        if (toPool > 0.0) {
            synchronized (this) {
                this.poolSoles = round2(this.poolSoles + toPool);
                plugin.db().setKv(KV_POOL, String.valueOf(this.poolSoles));
            }
        }
        int newCount = entry.extraTickets() + 1;
        double newWeight = computePlayerWeight(newCount, eco.tinkaExtraTicketWeight());
        plugin.db().saveBankTransfer(p.getUniqueId(), p.getName(), SYSTEM_UUID, "La Tinka", price, "Boleto extra #" + newCount);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.25f);
        p.sendMessage(TextUtil.msg("<#FACC15>[La Tinka] <#4ADE80>✔ Compraste el boleto extra <#FACC15>#" + newCount + "/" + maxTickets
            + " <#CBD5E1>(peso actual: <#38BDF8>×" + String.format(Locale.US, "%.2f", newWeight)
            + " <#CBD5E1>· <#4ADE80>+" + TextUtil.formatSoles(toPool) + " <#CBD5E1>al pozo)."));
        return true;
    }

    // ------------------------------------------------------------------
    // Reloj semanal y Sorteo EN VIVO (Sábados 21:00 America/Lima)
    // ------------------------------------------------------------------

    private void tickSchedule() {
        var eco = plugin.economyConfig();
        if (!eco.tinkaEnabled() || drawInProgress) return;

        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        if (now.getDayOfWeek() != resolveDrawDay()) return;

        String todayKey = LocalDate.now(plugin.serverZone()).toString();
        if (todayKey.equals(lastScheduledDrawDay)) return;

        ZonedDateTime drawTime = now.withHour(eco.tinkaDrawHour()).withMinute(eco.tinkaDrawMinute()).withSecond(0).withNano(0);
        long secUntil = Duration.between(now, drawTime).getSeconds();

        // Avisos previos al sorteo en vivo (30m, cierre de boletos 5m, 1m)
        int closeMin = eco.tinkaTicketCloseMinutesBefore();
        if (secUntil <= 1800 && secUntil > 1770) {
            sendReminderOnce(todayKey + ":30m",
                "<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#CBD5E1>¡Faltan <#4ADE80>30 minutos <#CBD5E1>para el sorteo EN VIVO! Pozo actual: <#FACC15><bold>"
                    + TextUtil.formatSoles(getPoolSoles()) + "</bold> <#94A3B8>(revisa <#FACC15>/tinka<#94A3B8>).");
        } else if (closeMin > 1 && secUntil <= closeMin * 60L && secUntil > closeMin * 60L - 30L) {
            sendReminderOnce(todayKey + ":close",
                "<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#CBD5E1>¡Faltan <#FACC15>" + closeMin
                    + " minutos<#CBD5E1>! Se cerró la compra de boletos extra. Quédate conectado para participar en vivo (Pozo: <#4ADE80>"
                    + TextUtil.formatSoles(getPoolSoles()) + "<#CBD5E1>).");
        } else if (secUntil <= 60 && secUntil > 30) {
            sendReminderOnce(todayKey + ":1m",
                "<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#4ADE80>¡1 MINUTO para el sorteo EN VIVO! <#CBD5E1>Pozo acumulado: <#FACC15><bold>"
                    + TextUtil.formatSoles(getPoolSoles()) + "</bold><#CBD5E1>.");
        }

        // Ventana de disparo [drawTime, drawTime + 10 min]
        if (secUntil <= 0 && secUntil >= -600) {
            synchronized (this) {
                this.lastScheduledDrawDay = todayKey;
                plugin.db().setKv(KV_LAST_DRAW_DAY, todayKey);
            }
            runLiveDraw(false);
        }
    }

    private void sendReminderOnce(String key, String mmMsg) {
        if (key.equals(lastReminderSentKey)) return;
        lastReminderSentKey = key;
        Bukkit.broadcast(TextUtil.msg(mmMsg));
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.playSound(online.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
        }
    }

    public List<Candidate> collectLiveEligibleCandidates() {
        var eco = plugin.economyConfig();
        double minContrib = eco.tinkaMinWeeklyContribution();
        double ticketWeight = eco.tinkaExtraTicketWeight();
        List<Candidate> out = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.isOnline() || !AuthBridge.isAuthenticated(online)) continue;
            DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(online.getUniqueId(), online.getName());
            if (entry.weeklyContrib() + 1e-6 < minContrib) continue;
            double weight = computePlayerWeight(entry.extraTickets(), ticketWeight);
            out.add(new Candidate(online.getUniqueId(), online.getName(), weight, entry.extraTickets(), entry.weeklyContrib()));
        }
        return out;
    }

    public boolean runLiveDraw(boolean forcedByAdmin) {
        if (drawInProgress) return false;
        var eco = plugin.economyConfig();
        double currentPool = getPoolSoles();
        double minPool = eco.tinkaMinPoolToDraw();

        if (!forcedByAdmin && currentPool + 1e-6 < minPool) {
            Bukkit.broadcast(TextUtil.msg("<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#F87171>¡No reventó el pozo! <#CBD5E1>El fondo actual (<#FACC15>"
                + TextUtil.formatSoles(currentPool) + "<#CBD5E1>) no alcanzó el mínimo de <#FACC15>" + TextUtil.formatSoles(minPool)
                + "<#CBD5E1>. Todo el pozo, aportes y boletos se acumulan para el próximo sábado."));
            playGlobalSound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
            return false;
        }

        List<Candidate> eligible = collectLiveEligibleCandidates();
        int minOnline = forcedByAdmin ? 1 : eco.tinkaMinEligibleOnline();
        if (eligible.size() < minOnline || currentPool <= 0.0) {
            Bukkit.broadcast(TextUtil.msg("<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#F87171>¡No reventó el pozo! <#CBD5E1>Solo había <#FACC15>"
                + eligible.size() + " <#CBD5E1>jugador(es) clasificado(s) conectado(s) en vivo (mín. <#FACC15>" + minOnline
                + "<#CBD5E1>). El pozo de <#4ADE80>" + TextUtil.formatSoles(currentPool)
                + " <#CBD5E1>y tus boletos/aportes se conservan para el próximo sorteo."));
            playGlobalSound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
            return false;
        }

        int winnersCount = Math.min(eco.tinkaWinnersCount(), eligible.size());
        double prizeEach = computePrizePerWinner(currentPool, eco.tinkaWinnerShareRatio(), eco.tinkaMaxPayoutPerWinner());
        if (prizeEach <= 0.0) return false;

        List<Candidate> winners = pickWeightedWinnersWithoutReplacement(eligible, winnersCount, ThreadLocalRandom.current());
        double totalDistributed = round2(prizeEach * winners.size());
        double seedRemaining;
        String dateLabel = LocalDate.now(plugin.serverZone()).toString();
        List<String> summaryParts = new ArrayList<>();
        for (Candidate w : winners) {
            summaryParts.add(w.name() + " (+" + TextUtil.formatSoles(prizeEach) + ")");
        }
        String summaryStr = dateLabel + ": " + String.join(", ", summaryParts);

        synchronized (this) {
            this.poolSoles = Math.max(0.0, round2(this.poolSoles - totalDistributed));
            seedRemaining = this.poolSoles;
            this.lastWinnersSummary = summaryStr;
            plugin.db().setKv(KV_POOL, String.valueOf(this.poolSoles));
            plugin.db().setKv(KV_LAST_WINNERS, summaryStr);
        }
        plugin.db().clearTinkaEntries();

        drawInProgress = true;
        Bukkit.broadcast(TextUtil.msg("<#FACC15>🎰 <bold>¡ARRANCA EL SORTEO EN VIVO DE LA TINKA CHICHA!</bold>\n"
            + " <#CBD5E1>Pozo en juego: <#4ADE80><bold>" + TextUtil.formatSoles(currentPool) + "</bold> <#94A3B8>· Clasificados en vivo: <#38BDF8>"
            + eligible.size() + " <#94A3B8>· Bolillas a sortear: <#FACC15>" + winners.size()));
        playGlobalSound(Sound.BLOCK_BELL_USE, 1.0f, 1.1f);

        for (int i = 0; i < winners.size(); i++) {
            final int ballNum = i + 1;
            final Candidate winner = winners.get(i);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                payWinner(winner, prizeEach, ballNum);
                Bukkit.broadcast(TextUtil.msg("<#FACC15>🟡 <bold>" + ballNum + ".ª Bolilla Ganadora:</bold> <#4ADE80><bold>"
                    + winner.name() + "</bold> <#CBD5E1>se lleva <#FACC15><bold>+" + TextUtil.formatSoles(prizeEach) + "</bold><#CBD5E1>!"));
                playGlobalSound(Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
            }, ballNum * 100L);
        }

        long finishDelay = winners.size() * 100L + 30L;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            try {
                Bukkit.broadcast(TextUtil.msg("<#4ADE80>🌱 <bold>[La Tinka Chicha]</bold> <#CBD5E1>Sorteo finalizado. Quedan <#FACC15><bold>"
                    + TextUtil.formatSoles(seedRemaining) + "</bold> <#CBD5E1>de Pozo Semilla para el próximo sábado."));
                plugin.db().savePhonePost(SYSTEM_UUID, "La Tinka Chicha", "Evento",
                    "¡Reventó La Tinka! Ganadores en vivo: " + String.join(", ", summaryParts)
                        + " · Nuevo Pozo Semilla: " + TextUtil.formatSoles(seedRemaining),
                    "", "");
            } finally {
                drawInProgress = false;
            }
        }, finishDelay);
        return true;
    }

    private void payWinner(Candidate winner, double amount, int ballNum) {
        Player online = Bukkit.getPlayer(winner.uuid());
        if (online != null && online.isOnline()) {
            plugin.eco().deposit(online, amount);
            online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.0f);
        } else {
            plugin.db().addOfflinePayout(winner.uuid(), amount, "Premio La Tinka (" + ballNum + ".ª Bolilla)");
        }
        plugin.db().saveBankTransfer(SYSTEM_UUID, "La Tinka", winner.uuid(), winner.name(), amount, ballNum + ".ª Bolilla Ganadora");
    }

    private void playGlobalSound(Sound sound, float vol, float pitch) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), sound, vol, pitch);
        }
    }
}
