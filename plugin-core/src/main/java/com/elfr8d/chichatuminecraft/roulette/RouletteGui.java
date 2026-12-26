package com.elfr8d.chichatuminecraft.roulette;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitTask;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Modular GUI & live 22:00 case-opening spin animation for the Daily Roulette app (Bloque 4B).
 * Kept completely decoupled from PhoneGuiManager to avoid inflating the phone monolith.
 */
public final class RouletteGui implements Listener {

    private static final DateTimeFormatter LIMA_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final int[] PARTICIPANT_SLOTS = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25
    };
    private static final int[] QUICK_BET_SLOTS = {37, 39, 41, 43};
    private static final Material[] QUICK_BET_ICONS = {
        Material.GOLD_NUGGET, Material.GOLD_INGOT, Material.GOLD_BLOCK, Material.DIAMOND
    };

    private final ChichaTuMinecraftCore plugin;
    private final Random rng = new Random();
    private volatile SpinSession activeSpin;

    public RouletteGui(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    private static final class RouletteMenuHolder implements InventoryHolder {
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }

        void set(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
            if (slot < 0 || slot >= inv.getSize()) return;
            inv.setItem(slot, item);
            if (handler != null) actions.put(slot, handler);
        }
    }

    private static final class RouletteSpinHolder implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final class SpinSession {
        final String roundId;
        final String basePrizeLabel;
        final List<RouletteLogic.ParticipantStake> reel;
        final RouletteLogic.ParticipantStake winner;
        final RouletteLogic.PayoutBreakdown breakdown;
        final Map<UUID, ItemStack> cachedHeads = new HashMap<>();
        final Inventory inv;
        final int stopOffset;
        int currentOffset = 0;
        BukkitTask nextStepTask;
        boolean finished = false;

        SpinSession(
            String roundId,
            String basePrizeLabel,
            List<RouletteLogic.ParticipantStake> stakes,
            RouletteLogic.ParticipantStake winner,
            RouletteLogic.PayoutBreakdown breakdown
        ) {
            this.roundId = roundId;
            this.basePrizeLabel = basePrizeLabel;
            this.winner = winner;
            this.breakdown = breakdown;
            int stopIndex = 38;
            this.stopOffset = stopIndex - 4; // center slot of 9-wide window (index 4 -> GUI slot 13)
            this.reel = RouletteLogic.buildSpinReel(stakes, winner, 46, stopIndex, rng);

            RouletteSpinHolder holder = new RouletteSpinHolder();
            this.inv = Bukkit.createInventory(
                holder, 27, TextUtil.mm("<#FACC15><bold>Ruleta Diaria · Giro en Vivo</bold>")
            );
            holder.inv = this.inv;

            double totalPot = breakdown.totalPot();
            for (RouletteLogic.ParticipantStake stake : stakes) {
                cachedHeads.put(stake.uuid(), buildParticipantHead(stake, totalPot));
            }
            if (winner != null && !cachedHeads.containsKey(winner.uuid())) {
                cachedHeads.put(winner.uuid(), buildParticipantHead(winner, totalPot));
            }

            paintBorder(Material.BLACK_STAINED_GLASS_PANE, false);
            renderWindow(0);
        }

        void paintBorder(Material pane, boolean won) {
            ItemStack filler = simplePane(pane, " ");
            for (int i = 0; i < 9; i++) {
                inv.setItem(i, filler);
                inv.setItem(18 + i, filler);
            }
            if (won) {
                inv.setItem(4, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                    "<#4ADE80><bold>★ ¡GANADOR: " + winner.name() + "! ★</bold>",
                    List.of(
                        "<#CBD5E1>Premio Pozo (95%): <#4ADE80>" + TextUtil.formatSoles(breakdown.winnerPayout()),
                        "<#CBD5E1>Premio Base: <#FACC15>" + basePrizeLabel
                    )));
                inv.setItem(22, ItemUtil.buildGuiIcon(null, Material.GOLD_BLOCK,
                    "<#4ADE80><bold>▲ " + winner.name() + " ▲</bold>",
                    List.of("<#94A3B8>Pozo total: " + TextUtil.formatSoles(breakdown.totalPot()))));
            } else {
                inv.setItem(4, ItemUtil.buildGuiIcon(null, Material.HOPPER,
                    "<#FACC15><bold>▼ GANADOR ▼</bold>",
                    List.of("<#CBD5E1>El jugador que quede en el centro gana el pozo")));
                inv.setItem(22, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
                    "<#FACC15><bold>▲ PUNTERO ▲</bold>",
                    List.of("<#94A3B8>Probabilidad proporcional al aporte")));
            }
            inv.setItem(20, ItemUtil.buildGuiIcon(null, Material.EMERALD_BLOCK,
                "<#4ADE80><bold>Pozo: " + TextUtil.formatSoles(breakdown.totalPot()) + "</bold>",
                List.of("<#CBD5E1>Ganador recibe 95%: <#4ADE80>" + TextUtil.formatSoles(breakdown.winnerPayout()),
                    "<#94A3B8>5% sumidero económico")));
            inv.setItem(24, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#FACC15><bold>Premio Base del Día</bold>",
                List.of("<#F8FAFC>" + basePrizeLabel)));
        }

        void renderWindow(int offset) {
            for (int i = 0; i < 9; i++) {
                int idx = Math.min(reel.size() - 1, offset + i);
                RouletteLogic.ParticipantStake stake = reel.get(idx);
                ItemStack head = stake != null ? cachedHeads.get(stake.uuid()) : null;
                inv.setItem(9 + i, head != null ? head.clone() : simplePane(Material.GRAY_STAINED_GLASS_PANE, "<#94A3B8>..."));
            }
        }

        void cancelTask() {
            if (nextStepTask != null) {
                nextStepTask.cancel();
                nextStepTask = null;
            }
        }
    }

    public boolean isSpinActive() {
        return activeSpin != null;
    }

    public void stopActiveSpin() {
        SpinSession session = this.activeSpin;
        this.activeSpin = null;
        if (session != null) {
            session.cancelTask();
        }
    }

    /**
     * Opens the live spin viewer if a 22:00 draw is currently animating; otherwise opens the main Roulette menu.
     */
    public void openRouletteMenu(Player player) {
        if (player == null || !player.isOnline()) return;
        SpinSession spin = this.activeSpin;
        if (spin != null) {
            player.openInventory(spin.inv);
            return;
        }

        ZonedDateTime now = plugin.roulette().nowLima();
        RouletteLogic.SchedulePhase phase = RouletteLogic.phaseAt(now);
        Optional<DatabaseManager.RouletteRoundRecord> todayOpt = plugin.roulette().getTodayRound();
        if (todayOpt.isEmpty() && phase == RouletteLogic.SchedulePhase.OPEN) {
            plugin.roulette().runCatchUpAndLifecycle(false);
            todayOpt = plugin.roulette().getTodayRound();
        }

        RouletteMenuHolder gui = new RouletteMenuHolder();
        gui.inv = Bukkit.createInventory(gui, 54, TextUtil.mm("<#FACC15><bold>Ruleta Diaria · Pozo Acumulado</bold>"));

        ItemStack border = simplePane(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) {
            gui.inv.setItem(i, border);
            gui.inv.setItem(45 + i, border);
        }
        ItemStack sep = simplePane(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 27; i < 36; i++) {
            gui.inv.setItem(i, sep);
        }

        String statusText;
        Material statusIcon;
        boolean bettingOpen = false;
        String basePrizeLabel = "Se sortea a las 12:00 PET";
        String basePrizeKey = "";
        double totalPot = 0.0;
        List<DatabaseManager.RouletteEntryRecord> entries = List.of();

        if (todayOpt.isPresent()) {
            DatabaseManager.RouletteRoundRecord r = todayOpt.get();
            basePrizeLabel = r.basePrizeLabel();
            basePrizeKey = r.basePrizeKey();
            entries = plugin.roulette().getEntries(r.roundId());
            totalPot = entries.stream().mapToDouble(DatabaseManager.RouletteEntryRecord::amount).sum();

            if ("OPEN".equals(r.status()) && phase == RouletteLogic.SchedulePhase.OPEN) {
                bettingOpen = true;
                statusText = "<#4ADE80><bold>APUESTAS ABIERTAS</bold>";
                statusIcon = Material.LIME_CONCRETE;
            } else if ("LOCKED".equals(r.status()) || phase == RouletteLogic.SchedulePhase.LOCKED) {
                statusText = "<#FACC15><bold>APUESTAS CERRADAS (Sorteo 22:00)</bold>";
                statusIcon = Material.ORANGE_CONCRETE;
            } else if ("DRAWN".equals(r.status())) {
                statusText = "<#38BDF8><bold>SORTEO COMPLETADO</bold>";
                statusIcon = Material.GOLD_BLOCK;
            } else {
                statusText = "<#F87171><bold>REEMBOLSADA (menos de " + plugin.economyConfig().rouletteMinParticipants() + " jugadores)</bold>";
                statusIcon = Material.RED_CONCRETE;
            }
        } else {
            statusText = phase == RouletteLogic.SchedulePhase.BEFORE_OPEN
                ? "<#38BDF8><bold>ABRE A LAS 12:00 PET</bold>"
                : "<#94A3B8><bold>SIN RONDA ACTIVA</bold>";
            statusIcon = Material.CLOCK;
        }

        double myStake = entries.stream()
            .filter(e -> e.playerUuid().equals(player.getUniqueId()))
            .mapToDouble(DatabaseManager.RouletteEntryRecord::amount)
            .findFirst().orElse(0.0);
        double myChance = RouletteLogic.computeWinChancePercent(myStake, totalPot);
        double myBalance = plugin.eco().getBalance(player);
        double feeRate = plugin.economyConfig().rouletteHouseFeeRate();
        int feePct = (int) Math.round(feeRate * 100.0);
        int payoutPct = 100 - feePct;
        RouletteLogic.PayoutBreakdown previewPayout = RouletteLogic.computePayout(totalPot, feeRate);

        // Row 0: Status/Schedule (slot 2), Daily Base Prize (slot 4), Pot & Your Chance (slot 6)
        gui.set(2, ItemUtil.buildGuiIcon(null, statusIcon,
            statusText,
            List.of(
                "<#CBD5E1>Hora Lima (PET): <#F8FAFC>" + now.format(LIMA_TIME_FMT),
                "<#CBD5E1>Ventana de apuestas: <#4ADE80>12:00 – 21:29",
                "<#CBD5E1>Cierre: <#FACC15>21:30 <#94A3B8>· <#CBD5E1>Sorteo: <#FACC15>22:00",
                "<#94A3B8>Mín. " + plugin.economyConfig().rouletteMinParticipants() + " jugadores (si no, 100% reembolso)",
                "<#94A3B8>Apuesta mínima: " + TextUtil.formatSoles(plugin.economyConfig().rouletteMinBetSoles())
            )), null);

        gui.set(4, buildBasePrizeCard(basePrizeKey, basePrizeLabel, previewPayout.winnerPayout(), payoutPct), null);

        gui.set(6, ItemUtil.buildGuiIcon(null, Material.EMERALD_BLOCK,
            "<#4ADE80><bold>Pozo: " + TextUtil.formatSoles(totalPot) + "</bold>",
            List.of(
                "<#CBD5E1>Premio al ganador (" + payoutPct + "%): <#4ADE80>" + TextUtil.formatSoles(previewPayout.winnerPayout()),
                "<#94A3B8>Comisión sumidero (" + feePct + "%): " + TextUtil.formatSoles(previewPayout.feeAmount()),
                "<#CBD5E1>Tu aporte: <#FACC15>" + TextUtil.formatSoles(myStake)
                    + " <#38BDF8>(" + String.format("%.1f%%", myChance) + ")",
                "<#CBD5E1>Tu saldo: <#4ADE80>" + TextUtil.formatSoles(myBalance)
            )), null);

        // Rows 1-2: Participants list OR empty/last-winner card
        if (entries.isEmpty()) {
            List<String> emptyLore = new ArrayList<>();
            emptyLore.add("<#CBD5E1>Aún no hay apuestas en la ronda de hoy.");
            emptyLore.add("<#94A3B8>Usa los botones inferiores para entrar al pozo.");
            Optional<DatabaseManager.RouletteRoundRecord> lastOpt = plugin.roulette().getLatestResolvedRound();
            if (lastOpt.isPresent() && "DRAWN".equals(lastOpt.get().status())) {
                DatabaseManager.RouletteRoundRecord last = lastOpt.get();
                emptyLore.add("");
                emptyLore.add("<#FACC15>Último ganador (" + last.roundId() + "): <#4ADE80>" + last.winnerName());
                emptyLore.add("<#CBD5E1>Premio: <#4ADE80>" + TextUtil.formatSoles(last.payoutAmount())
                    + " <#94A3B8>+ <#FACC15>" + last.basePrizeLabel());
            }
            gui.set(13, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#F8FAFC><bold>Sin participantes todavía</bold>", emptyLore), null);
        } else {
            int max = Math.min(entries.size(), PARTICIPANT_SLOTS.length);
            for (int i = 0; i < max; i++) {
                DatabaseManager.RouletteEntryRecord e = entries.get(i);
                RouletteLogic.ParticipantStake stake = new RouletteLogic.ParticipantStake(e.playerUuid(), e.playerName(), e.amount());
                gui.set(PARTICIPANT_SLOTS[i], buildParticipantHead(stake, totalPot), null);
            }
            if (entries.size() > PARTICIPANT_SLOTS.length) {
                gui.set(31, ItemUtil.buildGuiIcon(null, Material.BOOK,
                    "<#38BDF8>+" + (entries.size() - PARTICIPANT_SLOTS.length) + " participantes adicionales",
                    List.of("<#94A3B8>Total de participantes: " + entries.size())), null);
            }
        }

        // If today's round already resolved, display winner banner on separator row (slot 31)
        if (todayOpt.isPresent() && "DRAWN".equals(todayOpt.get().status())) {
            DatabaseManager.RouletteRoundRecord r = todayOpt.get();
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#4ADE80><bold>Ganador de Hoy: " + r.winnerName() + "</bold>",
                List.of(
                    "<#CBD5E1>Recibió: <#4ADE80>" + TextUtil.formatSoles(r.payoutAmount()),
                    "<#CBD5E1>Premio base: <#FACC15>" + r.basePrizeLabel()
                )), null);
        }

        // Row 4: Quick Bet Buttons (+500, +1,000, +5,000, +10,000 S/)
        double minBet = plugin.economyConfig().rouletteMinBetSoles();
        for (int i = 0; i < RouletteLogic.QUICK_BET_AMOUNTS.size() && i < QUICK_BET_SLOTS.length; i++) {
            double betAmt = RouletteLogic.QUICK_BET_AMOUNTS.get(i);
            boolean meetsMin = RouletteLogic.isValidBetAmount(betAmt, minBet);
            boolean canAfford = myBalance >= betAmt;
            boolean enabled = bettingOpen && meetsMin && canAfford;

            Material iconMat = enabled ? QUICK_BET_ICONS[i] : Material.GRAY_STAINED_GLASS_PANE;
            String title = (enabled ? "<#4ADE80>" : "<#94A3B8>") + "<bold>+" + TextUtil.formatSoles(betAmt) + "</bold>";
            List<String> lore = new ArrayList<>();
            if (!bettingOpen) {
                lore.add("<#F87171>Apuestas cerradas (ventana 12:00 – 21:29 PET)");
            } else if (!meetsMin) {
                lore.add("<#F87171>Por debajo del mínimo (" + TextUtil.formatSoles(minBet) + ")");
            } else if (!canAfford) {
                lore.add("<#F87171>Saldo insuficiente (tienes " + TextUtil.formatSoles(myBalance) + ")");
            } else {
                double nextPot = totalPot + betAmt;
                double nextStake = myStake + betAmt;
                double nextPct = RouletteLogic.computeWinChancePercent(nextStake, nextPot);
                lore.add("<#CBD5E1>Aporta <#FACC15>" + TextUtil.formatSoles(betAmt) + " <#CBD5E1>al pozo diario");
                lore.add("<#CBD5E1>Tu prob. subiría a: <#38BDF8>" + String.format("%.1f%%", nextPct));
                lore.add("<#4ADE80>▸ Clic para apostar");
            }

            final double amountFinal = betAmt;
            gui.set(QUICK_BET_SLOTS[i], ItemUtil.buildGuiIcon(null, iconMat, title, lore), e -> {
                if (plugin.roulette().placeBet(player, amountFinal)) {
                    openRouletteMenu(player);
                } else {
                    openRouletteMenu(player);
                }
            });
        }

        // Row 5: Navigation bar
        gui.set(47, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#8ED5FF><bold>◀ Volver al Celular</bold>", List.of("<#94A3B8>Regresar a la pantalla principal")),
            e -> {
                tapSound(player);
                plugin.phoneGui().openPhoneHome(player);
            });

        gui.set(49, ItemUtil.buildGuiIcon(null, Material.SUNFLOWER,
            "<#FACC15><bold>↻ Actualizar Pozo</bold>", List.of("<#94A3B8>Recargar participantes y probabilidades")),
            e -> {
                tapSound(player);
                openRouletteMenu(player);
            });

        gui.set(51, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of("<#94A3B8>Cerrar menú de Ruleta")),
            e -> {
                tapSound(player);
                player.closeInventory();
            });

        player.openInventory(gui.inv);
    }

    /**
     * Launches the synchronized 22:00 case-opening spin animation.
     * Any player already viewing the Roulette menu is smoothly switched into the live spin,
     * and anyone running /ruleta or opening the phone app during the spin joins live.
     */
    public void startLiveSpin(
        String roundId,
        String basePrizeLabel,
        List<RouletteLogic.ParticipantStake> stakes,
        RouletteLogic.ParticipantStake winner,
        RouletteLogic.PayoutBreakdown breakdown,
        Runnable onComplete
    ) {
        stopActiveSpin();
        SpinSession session = new SpinSession(roundId, basePrizeLabel, stakes, winner, breakdown);
        this.activeSpin = session;

        // Transition anyone currently viewing the Roulette menu into the live spin GUI
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof RouletteMenuHolder) {
                p.openInventory(session.inv);
            }
        }

        scheduleNextSpinStep(session, onComplete);
    }

    private void scheduleNextSpinStep(SpinSession session, Runnable onComplete) {
        if (this.activeSpin != session) return;

        int remaining = session.stopOffset - session.currentOffset;
        long delayTicks;
        if (remaining > 18) {
            delayTicks = 2L;
        } else if (remaining > 10) {
            delayTicks = 4L;
        } else if (remaining > 4) {
            delayTicks = 7L;
        } else {
            delayTicks = 12L;
        }

        session.nextStepTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (this.activeSpin != session) return;

            session.currentOffset++;
            session.renderWindow(session.currentOffset);

            float pitch = 0.85f + (0.65f * ((float) session.currentOffset / Math.max(1, session.stopOffset)));
            for (HumanEntity viewer : List.copyOf(session.inv.getViewers())) {
                if (viewer instanceof Player p) {
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, pitch);
                }
            }

            if (session.currentOffset >= session.stopOffset) {
                session.finished = true;
                session.paintBorder(Material.LIME_STAINED_GLASS_PANE, true);
                for (HumanEntity viewer : List.copyOf(session.inv.getViewers())) {
                    if (viewer instanceof Player p) {
                        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
                    }
                }
                if (onComplete != null) {
                    onComplete.run();
                }
                // Keep final winning frame visible for 4 seconds, then clear activeSpin
                session.nextStepTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (this.activeSpin == session) {
                        this.activeSpin = null;
                    }
                }, 20L * 4L);
            } else {
                scheduleNextSpinStep(session, onComplete);
            }
        }, delayTicks);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof RouletteSpinHolder) {
            event.setCancelled(true);
            return;
        }
        if (!(holder instanceof RouletteMenuHolder menu)) {
            return;
        }
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;
        Consumer<InventoryClickEvent> action = menu.actions.get(event.getRawSlot());
        if (action != null) {
            action.accept(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof RouletteMenuHolder || holder instanceof RouletteSpinHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== RENDERING HELPERS ====================

    private ItemStack buildBasePrizeCard(String prizeKey, String label, double winnerPotPayout, int payoutPct) {
        Optional<RouletteLogic.PrizeSpec> specOpt = plugin.roulette().findPrizeSpec(prizeKey);
        String customIcon = null;
        Material fallback = Material.NETHER_STAR;
        boolean glint = false;

        if (specOpt.isPresent()) {
            RouletteLogic.PrizeSpec spec = specOpt.get();
            switch (spec.type().toUpperCase()) {
                case RouletteLogic.PRIZE_TYPE_OVERCHARGED_BOOK -> {
                    fallback = Material.ENCHANTED_BOOK;
                    glint = true;
                }
                case RouletteLogic.PRIZE_TYPE_SOLES -> {
                    fallback = Material.GOLD_BLOCK;
                    glint = true;
                }
                case RouletteLogic.PRIZE_TYPE_ITEM -> {
                    if (spec.itemId().startsWith("ctm:")) {
                        customIcon = spec.itemId();
                    } else {
                        Material m = Material.matchMaterial(spec.itemId().toUpperCase());
                        if (m != null) fallback = m;
                    }
                }
                default -> {}
            }
        }

        ItemStack card = ItemUtil.buildGuiIcon(customIcon, fallback,
            "<#FACC15><bold>Premio Base del Día</bold>",
            List.of(
                "<#F8FAFC>" + label,
                "<#CBD5E1>Además del <#4ADE80>" + payoutPct + "% del pozo <#94A3B8>(" + TextUtil.formatSoles(winnerPotPayout) + ")",
                "<#94A3B8>Si ganas estando offline, el ítem va a /recompensas."
            ));
        if (glint) {
            ItemMeta meta = card.getItemMeta();
            if (meta != null) {
                meta.setEnchantmentGlintOverride(true);
                card.setItemMeta(meta);
            }
        }
        return card;
    }

    private ItemStack buildParticipantHead(RouletteLogic.ParticipantStake stake, double totalPot) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(Bukkit.getOfflinePlayer(stake.uuid()));
            double chance = RouletteLogic.computeWinChancePercent(stake.amount(), totalPot);
            sm.displayName(TextUtil.mm("<!i><#F8FAFC><bold>" + stake.name() + "</bold>"));
            sm.lore(TextUtil.lore(
                "<#CBD5E1>Aporte: <#4ADE80>" + TextUtil.formatSoles(stake.amount()),
                "<#CBD5E1>Probabilidad: <#FACC15>" + String.format("%.1f%%", chance)
            ));
            head.setItemMeta(sm);
        }
        return head;
    }

    private static ItemStack simplePane(Material mat, String nameMm) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + nameMm));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static void tapSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.25f);
    }
}
