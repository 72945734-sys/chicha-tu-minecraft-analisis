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
import java.util.Locale;

/**
 * 5-column La Tinka Chicha view inside the modular smartphone (Block 7A/7B + origin/main merge).
 * All items reside strictly inside columns 2..6 (slots 4, 20, 22, 24, 31) + persistent Dock (47/49/51).
 */
final class PhoneTinkaView {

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
        double pool = tinka != null ? tinka.getPoolSoles() : 0.0;
        String countdown = tinka != null ? tinka.formatCountdownToNextDraw() : "-";
        String lastWinners = tinka != null ? tinka.getLastWinnersSummary() : "Aún sin sorteos realizados";
        DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(p.getUniqueId(), p.getName());

        double minContrib = eco.tinkaMinWeeklyContribution();
        boolean qualified = entry.weeklyContrib() + 1e-6 >= minContrib;
        int maxTickets = eco.tinkaMaxExtraTickets();
        double ticketPrice = eco.tinkaExtraTicketPrice();
        double weight = TinkaManager.computePlayerWeight(entry.extraTickets(), eco.tinkaExtraTicketWeight());
        double estPrize = TinkaManager.computePrizePerWinner(pool, eco.tinkaWinnerShareRatio(), eco.tinkaMaxPayoutPerWinner());
        int liveEligibleNow = tinka != null ? tinka.collectLiveEligibleCandidates().size() : 0;

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.GOLD_BLOCK,
            "<#FACC15><bold>🎰 La Tinka Chicha · " + TextUtil.formatSoles(pool) + "</bold>",
            List.of(
                "<#CBD5E1>Sorteo EN VIVO: <#38BDF8>Sábados 9:00 PM (hora Perú)",
                "<#CBD5E1>Faltan: <#4ADE80>" + countdown + " <#94A3B8>· Clasificados online: <#FACC15>" + liveEligibleNow
            )), null);

        gui.set(20, ItemUtil.buildGuiIcon(null, Material.CHEST,
            "<#FACC15><bold>💰 Bóveda y Premios</bold>",
            List.of(
                "<#CBD5E1>Pozo acumulado: <#4ADE80><bold>" + TextUtil.formatSoles(pool) + "</bold>",
                "<#CBD5E1>Pozo mínimo para reventar: <#FACC15>" + TextUtil.formatSoles(eco.tinkaMinPoolToDraw()),
                "<#CBD5E1>Premio estimado c/u (" + eco.tinkaWinnersCount() + " bolillas): <#4ADE80>"
                    + TextUtil.formatSoles(estPrize) + " <#94A3B8>(tope " + TextUtil.formatSoles(eco.tinkaMaxPayoutPerWinner()) + ")",
                "<#94A3B8>El 25% restante queda como Pozo Semilla",
                "<#38BDF8>Último sorteo: <#CBD5E1>" + lastWinners
            )), null);

        gui.set(22, ItemUtil.buildGuiIcon(null, qualified ? Material.LIME_CONCRETE : Material.YELLOW_CONCRETE,
            qualified ? "<#4ADE80><bold>✔ Estás Clasificado esta semana</bold>" : "<#FACC15><bold>⏳ Clasificación en progreso</bold>",
            List.of(
                "<#CBD5E1>Tu aporte semanal al pozo: <#38BDF8>" + TextUtil.formatSoles(entry.weeklyContrib())
                    + " <#94A3B8>/ " + TextUtil.formatSoles(minContrib),
                qualified
                    ? "<#4ADE80>¡Listo! Conéctate el sábado a las 9:00 PM para participar en vivo."
                    : "<#CBD5E1>Usa Ender Drive, /mercado o servicios para completar tu aporte.",
                "<#94A3B8>Requisito del sorteo: estar conectado en vivo a las 9:00 PM"
            )), null);

        int pctBonus = (int) Math.round(entry.extraTickets() * eco.tinkaExtraTicketWeight() * 100.0);
        int perTicketPct = (int) Math.round(eco.tinkaExtraTicketWeight() * 100.0);
        List<String> ticketLore = new ArrayList<>();
        ticketLore.add("<#CBD5E1>Tus boletos esta semana: <#FACC15>" + entry.extraTickets() + "/" + maxTickets);
        ticketLore.add("<#CBD5E1>Tu peso de suerte: <#38BDF8>×" + String.format(Locale.US, "%.2f", weight)
            + " <#94A3B8>(+" + pctBonus + "% sobre la base)");
        ticketLore.add("<#94A3B8>Cada boleto cuesta <#FACC15>" + TextUtil.formatSoles(ticketPrice)
            + " <#94A3B8>(+" + perTicketPct + "% suerte · 50% va al pozo)");
        if (!qualified) {
            ticketLore.add("<#F87171>🔒 Clasifica primero (" + TextUtil.formatSoles(minContrib) + " de aporte) para comprar");
        } else if (entry.extraTickets() >= maxTickets) {
            ticketLore.add("<#4ADE80>✔ Tope semanal de boletos alcanzado");
        } else {
            ticketLore.add("<#4ADE80>▸ Clic para comprar 1 boleto extra (" + TextUtil.formatSoles(ticketPrice) + ")");
        }
        gui.set(24, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#FACC15><bold>🎟 Boletos Extra (" + entry.extraTickets() + "/" + maxTickets + ")</bold>",
            ticketLore), e -> {
            host.tapSound(p);
            if (tinka != null && tinka.buyExtraTicket(p)) {
                openTinkaApp(p);
            }
        });

        gui.set(31, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8><bold>ℹ ¿Cómo se llena La Tinka?</bold>",
            List.of(
                "<#CBD5E1>• <#4ADE80>100% <#CBD5E1>de tus viajes en Ender Drive",
                "<#CBD5E1>• <#4ADE80>50% <#CBD5E1>del impuesto retenido en /mercado",
                "<#CBD5E1>• <#4ADE80>25% <#CBD5E1>de Pase Minero, Cucardas y Cofre Ender",
                "<#CBD5E1>• <#4ADE80>50% <#CBD5E1>de cada Boleto Extra comprado",
                "<#94A3B8>Si no hay mín. 2 conectados o pozo mínimo, ¡todo se acumula!"
            )), null);

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.TINKA);
    }
}
