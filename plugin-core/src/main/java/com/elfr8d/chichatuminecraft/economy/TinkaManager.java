package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * La Tinka Chicha v2 — Lotería semanal de 1 único ganador (100% del pozo acumulado):
 * - 100% de Ender Drive, impuestos de /mercado, servicios y boletos extra (1,500 S/).
 * - Boletos únicos sorpresa: Símbolo Vanilla (10 íconos) + #1..30 (300 combinaciones).
 * - Clasificación: aportar >= 100 S/ y ACTIVAR manualmente el boleto gratis en /tinka.
 * - Semana 1: urna con boletos de jugadores + 1 boleto de La Casa por cada participante único.
 * - Semana 2 ("¡SÍ O SÍ!"): 0 boletos de La Casa -> revienta 100% garantizado.
 * - Reclamo obligatorio en 72h (3 días): si el ganador no reclama, el 100% regresa al pozo.
 */
public final class TinkaManager implements Listener {

    public static final String KV_POOL = "tinka_pool_soles";
    public static final String KV_LAST_DRAW_DAY = "tinka_last_draw_day";
    public static final String KV_LAST_WINNERS = "tinka_last_winners";
    public static final String KV_ROLLOVER_WEEKS = "tinka_rollover_weeks";
    public static final int MAX_TICKET_NUMBER = 30;
    private static final UUID SYSTEM_UUID = new UUID(0L, 0L);

    public record TinkaSymbol(String id, String displayName, String materialName) {}

    public static final List<TinkaSymbol> SYMBOLS = List.of(
        new TinkaSymbol("creeper", "Cabeza de Creeper", "CREEPER_HEAD"),
        new TinkaSymbol("warden", "Huevo de Warden", "WARDEN_SPAWN_EGG"),
        new TinkaSymbol("dragon", "Cabeza de Dragón", "DRAGON_HEAD"),
        new TinkaSymbol("nether_star", "Estrella del Nether", "NETHER_STAR"),
        new TinkaSymbol("totem", "Tótem", "TOTEM_OF_UNDYING"),
        new TinkaSymbol("emerald", "Esmeralda", "EMERALD"),
        new TinkaSymbol("heart_sea", "Corazón del Mar", "HEART_OF_THE_SEA"),
        new TinkaSymbol("trident", "Tridente", "TRIDENT"),
        new TinkaSymbol("ender_pearl", "Perla de Ender", "ENDER_PEARL"),
        new TinkaSymbol("golden_apple", "Manzana Dorada", "ENCHANTED_GOLDEN_APPLE")
    );

    public record Candidate(UUID uuid, String name, double weight, int extraTickets, double weeklyContrib) {}

    public record UrnTicket(UUID ownerUuid, String ownerName, String symbolId, int number, boolean isHouse) {}

    private final ChichaTuMinecraftCore plugin;
    private double poolSoles = 0.0;
    private int rolloverWeeks = 0;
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
        this.rolloverWeeks = plugin.db().getKv(KV_ROLLOVER_WEEKS)
            .map(s -> {
                try { return Math.max(0, Integer.parseInt(s)); }
                catch (NumberFormatException e) { return 0; }
            })
            .orElse(0);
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

    public static Optional<TinkaSymbol> findSymbol(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        for (TinkaSymbol s : SYMBOLS) {
            if (s.id().equalsIgnoreCase(id)) return Optional.of(s);
        }
        return Optional.empty();
    }

    public static String ticketKey(String symbolId, int number) {
        return (symbolId == null ? "" : symbolId.toLowerCase(Locale.ROOT)) + "#" + number;
    }

    public static String formatTicketLabel(String symbolId, int number) {
        String symName = findSymbol(symbolId).map(TinkaSymbol::displayName).orElse(symbolId == null ? "Bolilla" : symbolId);
        return symName + " #" + String.format("%02d", number);
    }

    public static boolean isSiOSiWeek(int rolloverWeeks, int maxRolloverWeeks) {
        return rolloverWeeks >= Math.max(1, maxRolloverWeeks);
    }

    public static boolean isPendingClaimExpired(long nowMs, long expiresAtMs) {
        return nowMs >= expiresAtMs;
    }

    public static Optional<String[]> pickUniqueCombination(Set<String> usedKeys, Random rng) {
        int totalCombos = SYMBOLS.size() * MAX_TICKET_NUMBER;
        if (usedKeys != null && usedKeys.size() >= totalCombos) {
            return Optional.empty();
        }
        List<String[]> available = new ArrayList<>(totalCombos);
        for (TinkaSymbol sym : SYMBOLS) {
            for (int n = 1; n <= MAX_TICKET_NUMBER; n++) {
                String k = ticketKey(sym.id(), n);
                if (usedKeys == null || !usedKeys.contains(k)) {
                    available.add(new String[]{sym.id(), String.valueOf(n)});
                }
            }
        }
        if (available.isEmpty()) return Optional.empty();
        return Optional.of(available.get(rng.nextInt(available.size())));
    }

    public static int countUniquePlayers(List<DatabaseManager.TinkaTicketRecord> tickets) {
        if (tickets == null || tickets.isEmpty()) return 0;
        Set<UUID> seen = new HashSet<>();
        for (DatabaseManager.TinkaTicketRecord t : tickets) {
            if (t != null && t.uuid() != null) {
                seen.add(t.uuid());
            }
        }
        return seen.size();
    }

    public static List<UrnTicket> buildDrawUrn(List<DatabaseManager.TinkaTicketRecord> playerTickets, boolean siOSi, Random rng) {
        List<UrnTicket> urn = new ArrayList<>();
        Set<String> used = new HashSet<>();
        if (playerTickets != null) {
            for (DatabaseManager.TinkaTicketRecord t : playerTickets) {
                urn.add(new UrnTicket(t.uuid(), t.name(), t.symbolId(), t.number(), false));
                used.add(ticketKey(t.symbolId(), t.number()));
            }
        }
        if (!siOSi) {
            int houseCount = countUniquePlayers(playerTickets);
            for (int i = 0; i < houseCount; i++) {
                Optional<String[]> combo = pickUniqueCombination(used, rng);
                if (combo.isEmpty()) break;
                String symId = combo.get()[0];
                int num = Integer.parseInt(combo.get()[1]);
                used.add(ticketKey(symId, num));
                urn.add(new UrnTicket(SYSTEM_UUID, "La Casa", symId, num, true));
            }
        }
        return urn;
    }

    public static Optional<UrnTicket> pickWinningTicket(List<UrnTicket> urn, Random rng) {
        if (urn == null || urn.isEmpty()) return Optional.empty();
        return Optional.of(urn.get(rng.nextInt(urn.size())));
    }

    // ------------------------------------------------------------------
    // Consultas de estado y horario
    // ------------------------------------------------------------------

    public synchronized double getPoolSoles() {
        return poolSoles;
    }

    public synchronized int getRolloverWeeks() {
        return rolloverWeeks;
    }

    public synchronized boolean isSiOSiActive() {
        return isSiOSiWeek(rolloverWeeks, plugin.economyConfig().tinkaMaxRolloverWeeks());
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

    public List<Candidate> collectLiveEligibleCandidates() {
        List<DatabaseManager.TinkaTicketRecord> tickets = plugin.db().listAllTinkaTickets();
        List<Candidate> out = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (DatabaseManager.TinkaTicketRecord t : tickets) {
            if (seen.add(t.uuid())) {
                out.add(new Candidate(t.uuid(), t.name(), 1.0, 0, 0.0));
            }
        }
        return out;
    }

    public List<DatabaseManager.TinkaPendingClaimRecord> getActivePendingClaims() {
        return plugin.db().listActiveTinkaPendingClaims();
    }

    public Optional<DatabaseManager.TinkaPendingClaimRecord> getPendingClaimFor(UUID uuid) {
        if (uuid == null) return Optional.empty();
        for (DatabaseManager.TinkaPendingClaimRecord c : plugin.db().listActiveTinkaPendingClaims()) {
            if (uuid.equals(c.winnerUuid())) return Optional.of(c);
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------
    // Recaudación automática al Pozo (100% fuentes actuales)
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
    // Activación Boleto Gratis + Boletos Extra (1,500 S/) + Reclamo 72h
    // ------------------------------------------------------------------

    private Optional<DatabaseManager.TinkaTicketRecord> allocateUniqueTicket(UUID uuid, String name, boolean isExtra) {
        List<DatabaseManager.TinkaTicketRecord> existing = plugin.db().listAllTinkaTickets();
        Set<String> used = new HashSet<>();
        for (DatabaseManager.TinkaTicketRecord t : existing) {
            used.add(ticketKey(t.symbolId(), t.number()));
        }
        for (int attempt = 0; attempt < 5; attempt++) {
            Optional<String[]> combo = pickUniqueCombination(used, ThreadLocalRandom.current());
            if (combo.isEmpty()) return Optional.empty();
            String symId = combo.get()[0];
            int num = Integer.parseInt(combo.get()[1]);
            if (plugin.db().insertTinkaTicket(uuid, name, symId, num, isExtra)) {
                return Optional.of(new DatabaseManager.TinkaTicketRecord(0L, uuid, name, symId, num, isExtra, System.currentTimeMillis()));
            }
            used.add(ticketKey(symId, num));
        }
        return Optional.empty();
    }

    public boolean claimFreeTicket(Player p) {
        var eco = plugin.economyConfig();
        if (!eco.tinkaEnabled()) {
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] El sorteo semanal está deshabilitado temporalmente."));
            return false;
        }
        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        if (isTicketWindowClosed(now)) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] La ventanilla de boletos ya cerró para el sorteo de hoy."));
            return false;
        }
        List<DatabaseManager.TinkaTicketRecord> mine = plugin.db().listTinkaTicketsForPlayer(p.getUniqueId());
        if (mine.stream().anyMatch(t -> !t.extra())) {
            p.sendMessage(TextUtil.msg("<#FACC15>[La Tinka] Ya activaste tu boleto gratis de esta semana."));
            return false;
        }
        DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(p.getUniqueId(), p.getName());
        double minContrib = eco.tinkaMinWeeklyContribution();
        if (entry.weeklyContrib() + 1e-6 < minContrib) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] Primero aporta al menos <#FACC15>"
                + TextUtil.formatSoles(minContrib) + " <#F87171>en la semana (llevas <#38BDF8>"
                + TextUtil.formatSoles(entry.weeklyContrib()) + "<#F87171> usando Ender Drive, /mercado o servicios)."));
            return false;
        }
        Optional<DatabaseManager.TinkaTicketRecord> created = allocateUniqueTicket(p.getUniqueId(), p.getName(), false);
        if (created.isEmpty()) {
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] No hay combinaciones disponibles ahora mismo. Avisa a un admin."));
            return false;
        }
        String label = formatTicketLabel(created.get().symbolId(), created.get().number());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.85f, 1.25f);
        p.sendMessage(TextUtil.msg("<#FACC15>🎟 [La Tinka] <#4ADE80>¡Boleto GRATIS activado! <#CBD5E1>Tu combinación es: <#FACC15><bold>"
            + label + "</bold> <#94A3B8>· ¡Ya participas en el sorteo del sábado 9:00 PM!"));
        return true;
    }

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
        List<DatabaseManager.TinkaTicketRecord> mine = plugin.db().listTinkaTicketsForPlayer(p.getUniqueId());
        boolean hasFree = mine.stream().anyMatch(t -> !t.extra());
        if (!hasFree) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] Primero activa tu <#4ADE80>Boleto Gratis <#F87171>en /tinka antes de comprar boletos extra."));
            return false;
        }
        long currentExtra = mine.stream().filter(DatabaseManager.TinkaTicketRecord::extra).count();
        int maxTickets = eco.tinkaMaxExtraTickets();
        if (currentExtra >= maxTickets) {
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
        Optional<DatabaseManager.TinkaTicketRecord> created = allocateUniqueTicket(p.getUniqueId(), p.getName(), true);
        if (created.isEmpty()) {
            plugin.eco().deposit(p, price);
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] No se pudo asignar el boleto; se reembolsó tu dinero."));
            return false;
        }
        plugin.db().incrementTinkaExtraTicket(p.getUniqueId(), p.getName(), maxTickets);
        double toPool = round2(price * eco.tinkaExtraTicketPoolRatio());
        if (toPool > 0.0) {
            synchronized (this) {
                this.poolSoles = round2(this.poolSoles + toPool);
                plugin.db().setKv(KV_POOL, String.valueOf(this.poolSoles));
            }
            plugin.db().addTinkaContribution(p.getUniqueId(), p.getName(), toPool);
        }
        String label = formatTicketLabel(created.get().symbolId(), created.get().number());
        int newCount = (int) currentExtra + 1;
        plugin.db().saveBankTransfer(p.getUniqueId(), p.getName(), SYSTEM_UUID, "La Tinka", price, "Boleto extra #" + newCount + " (" + label + ")");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.25f);
        p.sendMessage(TextUtil.msg("<#FACC15>🎟 [La Tinka] <#4ADE80>✔ Boleto extra #" + newCount + "/" + maxTickets
            + ": <#FACC15><bold>" + label + "</bold> <#CBD5E1>(<#4ADE80>+" + TextUtil.formatSoles(toPool) + " <#CBD5E1>al pozo)."));
        return true;
    }

    public boolean claimPendingPrize(Player p) {
        processExpiredClaims();
        Optional<DatabaseManager.TinkaPendingClaimRecord> opt = getPendingClaimFor(p.getUniqueId());
        if (opt.isEmpty()) {
            p.sendMessage(TextUtil.msg("<#94A3B8>[La Tinka] No tienes premios pendientes por reclamar."));
            return false;
        }
        DatabaseManager.TinkaPendingClaimRecord claim = opt.get();
        if (isPendingClaimExpired(System.currentTimeMillis(), claim.expiresAt())) {
            processExpiredClaims();
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] El plazo de 3 días (72h) venció. El premio regresó al pozo."));
            return false;
        }
        if (!plugin.db().markTinkaClaimClaimed(claim.id())) {
            p.sendMessage(TextUtil.msg("<#F87171>[La Tinka] Ese premio ya fue procesado."));
            return false;
        }
        plugin.eco().deposit(p, claim.amount());
        plugin.db().saveBankTransfer(SYSTEM_UUID, "La Tinka", p.getUniqueId(), p.getName(), claim.amount(), "Premio reclamado (" + claim.ticketLabel() + ")");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.05f);
        Bukkit.broadcast(TextUtil.msg("<#FACC15>🏆 <bold>[La Tinka Chicha]</bold> <#4ADE80><bold>" + p.getName()
            + "</bold> <#CBD5E1>reclamó su premio completo de <#FACC15><bold>" + TextUtil.formatSoles(claim.amount())
            + "</bold> <#CBD5E1>(boleto <#38BDF8>" + claim.ticketLabel() + "<#CBD5E1>)!"));
        plugin.db().savePhonePost(SYSTEM_UUID, "La Tinka Chicha", "Evento",
            "🏆 " + p.getName() + " reclamó " + TextUtil.formatSoles(claim.amount()) + " de La Tinka (" + claim.ticketLabel() + ")!",
            "", "");
        return true;
    }

    public synchronized void processExpiredClaims() {
        long now = System.currentTimeMillis();
        for (DatabaseManager.TinkaPendingClaimRecord claim : plugin.db().listActiveTinkaPendingClaims()) {
            if (!isPendingClaimExpired(now, claim.expiresAt())) continue;
            if (!plugin.db().markTinkaClaimExpired(claim.id())) continue;
            this.poolSoles = round2(this.poolSoles + claim.amount());
            plugin.db().setKv(KV_POOL, String.valueOf(this.poolSoles));
            Bukkit.broadcast(TextUtil.msg("<#FACC15>⏰ <bold>[La Tinka Chicha]</bold> <#F87171>" + claim.winnerName()
                + " <#CBD5E1>no reclamó su premio de <#FACC15>" + TextUtil.formatSoles(claim.amount())
                + " <#CBD5E1>en 3 días. <#4ADE80>¡El 100% regresó al pozo! <#CBD5E1>(Nuevo pozo: <#FACC15><bold>"
                + TextUtil.formatSoles(this.poolSoles) + "</bold><#CBD5E1>)."));
            plugin.db().savePhonePost(SYSTEM_UUID, "La Tinka Chicha", "Evento",
                "⏰ Premio no reclamado por " + claim.winnerName() + " (" + TextUtil.formatSoles(claim.amount())
                    + ") volvió al pozo. Nuevo total: " + TextUtil.formatSoles(this.poolSoles),
                "", "");
        }
    }

    // ------------------------------------------------------------------
    // Avisos al entrar
    // ------------------------------------------------------------------

    @EventHandler
    public void onJoinNotify(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            Optional<DatabaseManager.TinkaPendingClaimRecord> pending = getPendingClaimFor(p.getUniqueId());
            if (pending.isPresent()) {
                long remSec = Math.max(0L, (pending.get().expiresAt() - System.currentTimeMillis()) / 1000L);
                p.sendMessage(TextUtil.msg("<#FACC15>🏆 [La Tinka] <#4ADE80>¡GANASTE <#FACC15><bold>"
                    + TextUtil.formatSoles(pending.get().amount()) + "</bold><#4ADE80>! <#CBD5E1>Tienes <#38BDF8>"
                    + TextUtil.formatDuration(remSec) + " <#CBD5E1>para reclamarlo en <#FACC15>/tinka reclamar<#CBD5E1>."));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
                return;
            }
            DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(p.getUniqueId(), p.getName());
            if (entry.weeklyContrib() + 1e-6 >= plugin.economyConfig().tinkaMinWeeklyContribution()) {
                boolean hasFree = plugin.db().listTinkaTicketsForPlayer(p.getUniqueId()).stream().anyMatch(t -> !t.extra());
                if (!hasFree) {
                    p.sendMessage(TextUtil.msg("<#FACC15>🎟 [La Tinka] <#4ADE80>¡Ya clasificaste esta semana! <#CBD5E1>Abre <#FACC15>/tinka <#CBD5E1>para activar tu boleto gratis y entrar al sorteo."));
                }
            }
        }, 40L);
    }

    // ------------------------------------------------------------------
    // Reloj semanal y Sorteo EN VIVO (Sábados 21:00 America/Lima)
    // ------------------------------------------------------------------

    private void tickSchedule() {
        processExpiredClaims();
        var eco = plugin.economyConfig();
        if (!eco.tinkaEnabled() || drawInProgress) return;

        ZonedDateTime now = ZonedDateTime.now(plugin.serverZone());
        if (now.getDayOfWeek() != resolveDrawDay()) return;

        String todayKey = LocalDate.now(plugin.serverZone()).toString();
        if (todayKey.equals(lastScheduledDrawDay)) return;

        ZonedDateTime drawTime = now.withHour(eco.tinkaDrawHour()).withMinute(eco.tinkaDrawMinute()).withSecond(0).withNano(0);
        long secUntil = Duration.between(now, drawTime).getSeconds();

        String modeLabel = isSiOSiActive() ? "<#F87171><bold>¡SORTEO SÍ O SÍ!</bold>" : "<#38BDF8>Semana 1 (vs La Casa)";
        int closeMin = eco.tinkaTicketCloseMinutesBefore();
        if (secUntil <= 1800 && secUntil > 1770) {
            sendReminderOnce(todayKey + ":30m",
                "<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> " + modeLabel + " <#CBD5E1>en <#4ADE80>30 minutos<#CBD5E1>! Pozo: <#FACC15><bold>"
                    + TextUtil.formatSoles(getPoolSoles()) + "</bold> <#94A3B8>(activa tu boleto en <#FACC15>/tinka<#94A3B8>).");
        } else if (closeMin > 1 && secUntil <= closeMin * 60L && secUntil > closeMin * 60L - 30L) {
            sendReminderOnce(todayKey + ":close",
                "<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#CBD5E1>¡Se cerró la activación/compra de boletos! Pozo en juego: <#4ADE80><bold>"
                    + TextUtil.formatSoles(getPoolSoles()) + "</bold><#CBD5E1>.");
        } else if (secUntil <= 60 && secUntil > 30) {
            sendReminderOnce(todayKey + ":1m",
                "<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#4ADE80>¡1 MINUTO! " + modeLabel + " <#CBD5E1>Pozo: <#FACC15><bold>"
                    + TextUtil.formatSoles(getPoolSoles()) + "</bold><#CBD5E1>.");
        }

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

    public boolean runLiveDraw(boolean forcedByAdmin) {
        if (drawInProgress) return false;
        processExpiredClaims();
        var eco = plugin.economyConfig();
        double currentPool = getPoolSoles();
        double minPool = eco.tinkaMinPoolToDraw();

        if (!forcedByAdmin && currentPool + 1e-6 < minPool) {
            Bukkit.broadcast(TextUtil.msg("<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#F87171>¡No se realizó el sorteo! <#CBD5E1>El pozo (<#FACC15>"
                + TextUtil.formatSoles(currentPool) + "<#CBD5E1>) no alcanzó el mínimo de <#FACC15>" + TextUtil.formatSoles(minPool) + "<#CBD5E1>."));
            playGlobalSound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
            return false;
        }

        List<DatabaseManager.TinkaTicketRecord> tickets = plugin.db().listAllTinkaTickets();
        if (tickets.isEmpty() || currentPool <= 0.0) {
            Bukkit.broadcast(TextUtil.msg("<#FACC15>🎰 <bold>[La Tinka Chicha]</bold> <#F87171>¡Sin boletos activados! <#CBD5E1>Nadie reclamó su boleto esta semana. El pozo de <#4ADE80>"
                + TextUtil.formatSoles(currentPool) + " <#CBD5E1>se conserva intacto."));
            playGlobalSound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.8f);
            return false;
        }

        boolean siOSi = isSiOSiActive();
        int uniquePlayers = countUniquePlayers(tickets);
        Random rng = ThreadLocalRandom.current();
        List<UrnTicket> urn = buildDrawUrn(tickets, siOSi, rng);
        Optional<UrnTicket> winOpt = pickWinningTicket(urn, rng);
        if (winOpt.isEmpty()) return false;

        UrnTicket winner = winOpt.get();
        String winnerLabel = formatTicketLabel(winner.symbolId(), winner.number());
        String dateLabel = LocalDate.now(plugin.serverZone()).toString();
        long nowMs = System.currentTimeMillis();
        long claimWindowMs = eco.tinkaClaimWindowHours() * 3600_000L;
        long expiresAtMs = nowMs + claimWindowMs;

        // Atomic state transition before live animation
        plugin.db().clearTinkaTickets();
        plugin.db().clearTinkaEntries();
        synchronized (this) {
            if (winner.isHouse()) {
                this.rolloverWeeks = this.rolloverWeeks + 1;
                this.lastWinnersSummary = dateLabel + ": La Casa (" + winnerLabel + ") — Pozo acumulado " + TextUtil.formatSoles(currentPool);
                plugin.db().setKv(KV_ROLLOVER_WEEKS, String.valueOf(this.rolloverWeeks));
                plugin.db().setKv(KV_LAST_WINNERS, this.lastWinnersSummary);
            } else {
                this.poolSoles = 0.0;
                this.rolloverWeeks = 0;
                this.lastWinnersSummary = dateLabel + ": " + winner.ownerName() + " (" + winnerLabel + " · " + TextUtil.formatSoles(currentPool) + ")";
                plugin.db().setKv(KV_POOL, "0.0");
                plugin.db().setKv(KV_ROLLOVER_WEEKS, "0");
                plugin.db().setKv(KV_LAST_WINNERS, this.lastWinnersSummary);
                plugin.db().createTinkaPendingClaim(
                    winner.ownerUuid(), winner.ownerName(), winnerLabel,
                    winner.symbolId(), winner.number(), currentPool, nowMs, expiresAtMs
                );
            }
        }

        drawInProgress = true;
        int houseCount = siOSi ? 0 : uniquePlayers;
        Bukkit.broadcast(TextUtil.msg("<#FACC15>🎰 <bold>¡ARRANCA LA TINKA CHICHA EN VIVO!</bold> "
            + (siOSi ? "<#F87171><bold>[🔥 ¡SÍ O SÍ!]</bold>" : "<#38BDF8>[Semana 1 vs La Casa]") + "\n"
            + " <#CBD5E1>Pozo Único (100%): <#4ADE80><bold>" + TextUtil.formatSoles(currentPool)
            + "</bold> <#94A3B8>· Urna: <#FACC15>" + tickets.size() + " jug. <#94A3B8>+ <#F87171>" + houseCount + " Casa"));
        playGlobalSound(Sound.BLOCK_BELL_USE, 1.0f, 1.1f);

        // Suspense rolls
        for (int step = 1; step <= 3; step++) {
            final int s = step;
            UrnTicket preview = urn.get(rng.nextInt(urn.size()));
            String previewLabel = formatTicketLabel(preview.symbolId(), preview.number());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Bukkit.broadcast(TextUtil.msg("<#94A3B8>🎱 Girando bolillero (" + s + "/3)... <#CBD5E1>" + previewLabel));
                playGlobalSound(Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.0f + s * 0.15f);
            }, s * 40L);
        }

        // Final reveal
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            try {
                if (winner.isHouse()) {
                    Bukkit.broadcast(TextUtil.msg("<#FACC15>🏛 <bold>BOLILLA GANADORA: " + winnerLabel + " (LA CASA)</bold>\n"
                        + " <#CBD5E1>¡Pozo acumulado! Los <#4ADE80><bold>" + TextUtil.formatSoles(currentPool)
                        + "</bold> <#CBD5E1>pasan íntegros a la próxima semana.\n"
                        + " <#F87171><bold>🔥 ¡El próximo sábado será SORTEO SÍ O SÍ (0 boletos de La Casa)!</bold>"));
                    plugin.db().savePhonePost(SYSTEM_UUID, "La Tinka Chicha", "Evento",
                        "🏛 Ganó La Casa (" + winnerLabel + "). Pozo de " + TextUtil.formatSoles(currentPool)
                            + " acumulado. ¡El próximo sábado es SÍ O SÍ!", "", "");
                    playGlobalSound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.85f);
                } else {
                    Bukkit.broadcast(TextUtil.msg("<#FACC15>🏆 <bold>¡¡REVENTÓ LA TINKA!! BOLILLA: " + winnerLabel + "</bold>\n"
                        + " <#4ADE80><bold>" + winner.ownerName() + "</bold> <#CBD5E1>ganó el <#FACC15><bold>100% DEL POZO: "
                        + TextUtil.formatSoles(currentPool) + "</bold><#CBD5E1>!\n"
                        + " <#38BDF8>⏰ Tiene <#FACC15>" + eco.tinkaClaimWindowHours() + "h (3 días) <#38BDF8>para reclamarlo en <#FACC15>/tinka <#38BDF8>o volverá al pozo."));
                    plugin.db().savePhonePost(SYSTEM_UUID, "La Tinka Chicha", "Evento",
                        "🏆 ¡" + winner.ownerName() + " ganó " + TextUtil.formatSoles(currentPool)
                            + " con " + winnerLabel + "! Tiene 3 días para reclamar en /tinka.", "", "");
                    playGlobalSound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.1f);
                }
            } finally {
                drawInProgress = false;
            }
        }, 160L);
        return true;
    }

    private void playGlobalSound(Sound sound, float vol, float pitch) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), sound, vol, pitch);
        }
    }
}
