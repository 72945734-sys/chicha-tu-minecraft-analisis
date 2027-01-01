package com.elfr8d.chichatuminecraft.util;

import java.util.Locale;
import java.util.Set;

/**
 * Pure static command normalization and guard checks (zero Bukkit/BetterTeams dependencies).
 * Strips leading slashes and plugin namespaces (e.g. {@code /betterteams:team home} -> {@code team home}).
 */
public final class ClanCommandGuardMath {

    private static final Set<String> TEAM_ROOTS = Set.of("team", "teams", "t", "clan", "clanes");
    private static final Set<String> TEAM_TP_SUBS = Set.of("home", "h", "warp", "w");
    private static final Set<String> TEAM_SET_LOC_SUBS = Set.of("sethome", "setwarp", "setanchor", "anchor");
    private static final Set<String> SETHOME_ROOTS = Set.of("sethome", "esethome");
    private static final Set<String> ESCAPE_TP_ROOTS = Set.of(
        "home", "ehome", "spawn", "espawn", "tpa", "etpa", "tpaccept", "etpaccept", "tpahere", "etpahere"
    );
    private static final Set<String> WANTED_EXTRA_ROOTS = Set.of(
        "enderchest", "ec", "eenderchest", "mercado", "vender", "tienda"
    );

    private ClanCommandGuardMath() {}

    /**
     * Normalizes a raw chat command string: trims, lowercases, drops leading '/',
     * strips any {@code namespace:} prefix on the first token, and collapses whitespace.
     */
    public static String normalizeCommand(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("/")) {
            s = s.substring(1).trim();
        }
        if (s.isEmpty()) return "";
        String[] parts = s.toLowerCase(Locale.ROOT).split("\\s+");
        String root = parts[0];
        int colon = root.lastIndexOf(':');
        if (colon >= 0 && colon + 1 < root.length()) {
            root = root.substring(colon + 1);
        }
        if (parts.length == 1) return root;
        StringBuilder sb = new StringBuilder(root);
        for (int i = 1; i < parts.length; i++) {
            sb.append(' ').append(parts[i]);
        }
        return sb.toString();
    }

    private static String[] splitNormalized(String raw) {
        String norm = normalizeCommand(raw);
        if (norm.isEmpty()) return new String[0];
        return norm.split(" ");
    }

    public static boolean isTeamTeleportCommand(String raw) {
        String[] parts = splitNormalized(raw);
        return parts.length >= 2 && TEAM_ROOTS.contains(parts[0]) && TEAM_TP_SUBS.contains(parts[1]);
    }

    public static boolean isTeamSetLocationCommand(String raw) {
        String[] parts = splitNormalized(raw);
        return parts.length >= 2 && TEAM_ROOTS.contains(parts[0]) && TEAM_SET_LOC_SUBS.contains(parts[1]);
    }

    public static boolean isRinconadaSetHomeCommand(String raw) {
        String[] parts = splitNormalized(raw);
        if (parts.length == 0) return false;
        return SETHOME_ROOTS.contains(parts[0]) || isTeamSetLocationCommand(raw);
    }

    public static boolean isEscapeTeleportCommand(String raw) {
        String[] parts = splitNormalized(raw);
        if (parts.length == 0) return false;
        return ESCAPE_TP_ROOTS.contains(parts[0]) || isTeamTeleportCommand(raw);
    }

    public static boolean isWantedBlockedCommand(String raw) {
        String[] parts = splitNormalized(raw);
        if (parts.length == 0) return false;
        return isEscapeTeleportCommand(raw) || WANTED_EXTRA_ROOTS.contains(parts[0]);
    }
}
