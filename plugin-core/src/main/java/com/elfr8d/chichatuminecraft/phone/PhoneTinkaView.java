package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.TinkaManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 5-column La Tinka Chicha v2 view inside the modular smartphone.
 * Slots strictly inside cols 2..6: 2, 4, 6, 20, 22, 24, 29, 30, 31, 32 + Dock (47/49/51).
 */
final class PhoneTinkaView {

    private static final int[] TICKET_DISPLAY_SLOTS = {29, 30, 31, 32};

    private final PhoneGuiManager host;

    PhoneTinkaView(PhoneGuiManager host) {
        this.host = host;
    }

    void openTinkaApp(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "tinka");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.TINKA);

        var eco = plugin.economyConfig();
        var tinka = plugin.tinka();
        if (tinka != null) {
            tinka.processExpiredClaims();
        }
        double pool = tinka != null ? tinka.getPoolSoles() : 0.0;
        boolean siOSi = tinka != null && tinka.isSiOSiActive();
        String countdown = tinka != null ? tinka.formatCountdownToNextDraw() : "-";
        String lastWinners = tinka != null ? tinka.getLastWinnersSummary() : "Aún sin sorteos realizados";

        DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(p.getUniqueId(), p.getName());
        List<DatabaseManager.TinkaTicketRecord> myTickets = plugin.db().listTinkaTicketsForPlayer(p.getUniqueId());
        List<DatabaseManager.TinkaTicketRecord> allTickets = plugin.db().listAllTinkaTickets();
        int uniquePlayers = TinkaManager.countUniquePlayers(allTickets);
        int houseTickets = siOSi ? 0 : uniquePlayers;
        int totalUrn = allTickets.size() + houseTickets;

        double minContrib = eco.tinkaMinWeeklyContribution();
        boolean qualified = entry.weeklyContrib() + 1e-6 >= minContrib;
        boolean hasFreeTicket = myTickets.stream().anyMatch(t -> !t.extra());
        long extraCount = myTickets.stream().filter(DatabaseManager.TinkaTicketRecord::extra).count();
        int maxExtra = eco.tinkaMaxExtraTickets();
        double ticketPrice = eco.tinkaExtraTicketPrice();

        // Slot 2: Pending prize claim button / status / last winner
        Optional<DatabaseManager.TinkaPendingClaimRecord> myClaimOpt = tinka != null
            ? tinka.getPendingClaimFor(p.getUniqueId()) : Optional.empty();
        List<DatabaseManager.TinkaPendingClaimRecord> allClaims = tinka != null
            ? tinka.getActivePendingClaims() : List.of();
        if (myClaimOpt.isPresent()) {
            DatabaseManager.TinkaPendingClaimRecord claim = myClaimOpt.get();
            long remSec = Math.max(0L, (claim.expiresAt() - System.currentTimeMillis()) / 1000L);
            gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_LEFT, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#4ADE80><bold>🏆 ¡RECLAMAR " + TextUtil.formatSoles(claim.amount()) + "!</bold>",
                List.of(
                    "<#CBD5E1>Boleto ganador: <#FACC15>" + claim.ticketLabel(),
                    "<#CBD5E1>Vence en: <#F87171>" + TextUtil.formatDuration(remSec),
                    "<#4ADE80>▸ ¡Clic para cobrar el 100% ahora!"
                )), e -> {
                host.tapSound(p);
                if (tinka.claimPendingPrize(p)) {
                    openTinkaApp(p);
                }
            });
        } else if (!allClaims.isEmpty()) {
            DatabaseManager.TinkaPendingClaimRecord other = allClaims.get(0);
            long remSec = Math.max(0L, (other.expiresAt() - System.currentTimeMillis()) / 1000L);
            gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_LEFT, ItemUtil.buildGuiIcon(null, Material.CLOCK,
                "<#FACC15><bold>⏰ Premio por reclamar</bold>",
                List.of(
                    "<#CBD5E1>Ganador: <#4ADE80>" + other.winnerName(),
                    "<#CBD5E1>Monto: <#FACC15>" + TextUtil.formatSoles(other.amount()),
                    "<#CBD5E1>Si no reclama en <#F87171>" + TextUtil.formatDuration(remSec),
                    "<#94A3B8>¡todo regresa al pozo activo!"
                )), null);
        } else {
            gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_LEFT, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#38BDF8><bold>Último Sorteo</bold>",
                List.of("<#CBD5E1>" + lastWinners)), null);
        }

        // Slot 4: Main header (pool + mode + countdown)
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null,
            siOSi ? Material.NETHERITE_BLOCK : Material.GOLD_BLOCK,
            "<#FACC15><bold>🎰 La Tinka · " + TextUtil.formatSoles(pool) + "</bold>",
            List.of(
                siOSi ? "<#F87171><bold>🔥 SEMANA 2: ¡SORTEO SÍ O SÍ!</bold>"
                      : "<#38BDF8>Semana 1: Jugadores vs La Casa",
                "<#CBD5E1>Sorteo: <#38BDF8>Sábados 9:00 PM PET",
                "<#CBD5E1>Faltan: <#4ADE80>" + countdown + " <#94A3B8>· 1 ganador (100%)"
            )), null);

        // Slot 6: Rules & 100% funding info
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8><bold>ℹ Reglas (100% al Pozo)</bold>",
            List.of(
                "<#CBD5E1>• <#4ADE80>100% <#CBD5E1>Ender Drive, /mercado y servicios",
                "<#CBD5E1>• <#4ADE80>100% <#CBD5E1>de boletos extra (" + TextUtil.formatSoles(ticketPrice) + ")",
                "<#CBD5E1>• <#FACC15>1 solo ganador <#CBD5E1>se lleva el 100%",
                "<#94A3B8>• 3 días (72h) para reclamar o vuelve al pozo"
            )), null);

        // Slot 20: Qualify & Activate free ticket
        List<String> freeLore = new ArrayList<>();
        freeLore.add("<#CBD5E1>Aporte semanal: <#38BDF8>" + TextUtil.formatSoles(entry.weeklyContrib())
            + " <#94A3B8>/ " + TextUtil.formatSoles(minContrib));
        if (hasFreeTicket) {
            freeLore.add("<#4ADE80>✔ ¡Boleto gratis ya activado!");
            freeLore.add("<#94A3B8>Mira tu combinación abajo.");
        } else if (qualified) {
            freeLore.add("<#4ADE80>● ¡Clasificaste! Aún no activas tu boleto.");
            freeLore.add("<#FACC15>▸ Clic para recibir tu boleto gratis al azar");
        } else {
            freeLore.add("<#CBD5E1>Usa Ender Drive, /mercado o servicios");
            freeLore.add("<#F87171>🔒 Te falta aportar para activar tu boleto");
        }
        gui.set(20, ItemUtil.buildGuiIcon(null,
            hasFreeTicket ? Material.LIME_CONCRETE : (qualified ? Material.EMERALD_BLOCK : Material.YELLOW_CONCRETE),
            hasFreeTicket ? "<#4ADE80><bold>✔ Boleto Gratis Activo</bold>"
                : (qualified ? "<#4ADE80><bold>🎟 Activar Boleto Gratis</bold>" : "<#FACC15><bold>⏳ Clasificación</bold>"),
            freeLore), (!hasFreeTicket && qualified) ? e -> {
            host.tapSound(p);
            if (tinka != null && tinka.claimFreeTicket(p)) {
                openTinkaApp(p);
            }
        } : null);

        // Slot 22: Buy extra ticket (1,500 S/, 100% to pool)
        List<String> extraLore = new ArrayList<>();
        extraLore.add("<#CBD5E1>Comprados: <#FACC15>" + extraCount + "/" + maxExtra);
        extraLore.add("<#CBD5E1>Precio: <#FACC15>" + TextUtil.formatSoles(ticketPrice) + " <#4ADE80>(100% al pozo)");
        extraLore.add("<#94A3B8>Cada boleto te da otro símbolo + #1..30");
        if (!hasFreeTicket) {
            extraLore.add("<#F87171>🔒 Activa primero tu boleto gratis");
        } else if (extraCount >= maxExtra) {
            extraLore.add("<#4ADE80>✔ Tope semanal alcanzado (máx. " + (maxExtra + 1) + " totales)");
        } else {
            extraLore.add("<#4ADE80>▸ Clic para comprar 1 boleto extra");
        }
        gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#FACC15><bold>🎟 Boleto Extra (" + extraCount + "/" + maxExtra + ")</bold>",
            extraLore), (hasFreeTicket && extraCount < maxExtra) ? e -> {
            host.tapSound(p);
            if (tinka != null && tinka.buyExtraTicket(p)) {
                openTinkaApp(p);
            }
        } : null);

        // Slot 24: Live Urn summary
        String myChance = totalUrn > 0 && !myTickets.isEmpty()
            ? String.format("%.1f%%", (myTickets.size() * 100.0) / totalUrn) : "0.0%";
        String burstChance = totalUrn > 0
            ? String.format("%.1f%%", (allTickets.size() * 100.0) / totalUrn) : "0.0%";
        gui.set(24, ItemUtil.buildGuiIcon(null, Material.HOPPER,
            "<#38BDF8><bold>📊 Urna en Vivo (" + totalUrn + " bolillas)</bold>",
            List.of(
                "<#CBD5E1>Participantes únicos: <#FACC15>" + uniquePlayers,
                "<#CBD5E1>Boletos jugadores: <#4ADE80>" + allTickets.size(),
                "<#CBD5E1>Boletos La Casa: " + (siOSi ? "<#4ADE80>0 (¡SÍ O SÍ!)" : "<#F87171>" + houseTickets),
                "<#CBD5E1>Chance de reventar: <#FACC15>" + burstChance + " <#94A3B8>· Tuyas: <#38BDF8>" + myChance
            )), null);

        // Slots 29..32: Player's active tickets with real Vanilla icons
        for (int i = 0; i < TICKET_DISPLAY_SLOTS.length; i++) {
            int slot = TICKET_DISPLAY_SLOTS[i];
            if (i < myTickets.size()) {
                DatabaseManager.TinkaTicketRecord t = myTickets.get(i);
                var symOpt = TinkaManager.findSymbol(t.symbolId());
                Material mat = symOpt.map(s -> Material.matchMaterial(s.materialName())).orElse(Material.PAPER);
                if (mat == null) mat = Material.PAPER;
                String label = TinkaManager.formatTicketLabel(t.symbolId(), t.number());
                gui.set(slot, ItemUtil.buildGuiIcon(null, mat,
                    "<#FACC15><bold>" + label + "</bold>",
                    List.of(
                        t.extra() ? "<#38BDF8>Boleto Extra (" + TextUtil.formatSoles(ticketPrice) + ")"
                                  : "<#4ADE80>Boleto Gratis Semanal",
                        "<#94A3B8>Combinación única en el sorteo"
                    )), null);
            } else {
                gui.set(slot, ItemUtil.buildGuiIcon(null, Material.GRAY_STAINED_GLASS_PANE,
                    "<#64748B>Ranura de boleto #" + (i + 1),
                    List.of(i == 0 ? "<#94A3B8>Activa tu boleto gratis arriba"
                                   : "<#94A3B8>Disponible para boleto extra")), null);
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.TINKA);
    }
}
