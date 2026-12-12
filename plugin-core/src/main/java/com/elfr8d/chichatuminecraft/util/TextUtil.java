package com.elfr8d.chichatuminecraft.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/**
 * WCAG AA compliant MiniMessage palette & currency formatting (Spec 06 + UI_UX_RULES.md).
 */
public final class TextUtil {

    public static final MiniMessage MM = MiniMessage.miniMessage();

    // Approved WCAG AA palette on #18141E / #2A2338 dark backgrounds
    public static final String C_TITLE = "#F8FAFC";
    public static final String C_BODY = "#CBD5E1";
    public static final String C_GOLD = "#FACC15";
    public static final String C_INFO = "#38BDF8";
    public static final String C_OK = "#4ADE80";
    public static final String C_ERR = "#F87171";

    public static final String PREFIX = "<#EAB308><bold>Chicha tu Minecraft</bold> <#94A3B8>» <#CBD5E1>";

    private static final DecimalFormat SOLES_FMT = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));

    private TextUtil() {}

    public static Component mm(String raw) {
        return MM.deserialize(raw).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component msg(String body) {
        return MM.deserialize(PREFIX + body);
    }

    public static List<Component> lore(String... lines) {
        return java.util.Arrays.stream(lines)
            .map(l -> MM.deserialize("<!i>" + l))
            .toList();
    }

    public static String formatSoles(double amount) {
        return SOLES_FMT.format(Math.round(amount)) + " S/";
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0) return "00:00";
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (h > 0) {
            return String.format("%dh %02dm", h, m);
        }
        return String.format("%02d:%02d", m, s);
    }
}
