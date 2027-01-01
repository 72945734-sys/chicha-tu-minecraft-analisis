package com.elfr8d.chichatuminecraft.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Pure static permission, tab-completion, and AuthMe anti-escalation rules for staff roles.
 */
public final class StaffPermissionRules {

    public static final String PERM_ADMIN = "ctm.admin";
    public static final String PERM_STAFF = "ctm.staff";
    public static final String PERM_WHITELIST = "ctm.whitelist";
    public static final String PERM_WHITELIST_TOGGLE = "ctm.whitelist.toggle";

    public static final List<String> ALL_CTM_SUBCOMMANDS = List.of(
        "spawnboss", "spawnmob", "spawnfauna", "give", "setspawn", "pastespawn", "pastecamp",
        "setupnpcs", "movepedro", "movejacinta", "setupcucardas", "setcucardas", "cucardanpc",
        "settop", "removetop", "testreset", "tinka", "wl", "reload", "info"
    );

    private static final Set<String> WHITELIST_MANAGE_ACTIONS = Set.of("add", "remove", "rm", "del", "list");
    private static final Set<String> WHITELIST_TOGGLE_ACTIONS = Set.of("on", "off", "reload");

    private static final Set<String> AUTHME_BASE_COMMANDS = Set.of("authme", "am");
    private static final Set<String> AUTHME_ACCOUNT_MUTATIONS = Set.of(
        "changepassword", "cp", "password", "unregister", "unreg", "register", "reg", "forcelogin", "setemail"
    );

    public record AuthMeAccountAction(String subcommand, String targetNick) {}

    private StaffPermissionRules() {}

    public static boolean canAccessStaffGuide(boolean isOp, boolean hasAdmin, boolean hasStaff) {
        return isOp || hasAdmin || hasStaff;
    }

    public static boolean canManageWhitelist(boolean isOp, boolean hasAdmin, boolean hasWhitelist) {
        return isOp || hasAdmin || hasWhitelist;
    }

    public static boolean canToggleWhitelist(boolean isOp, boolean hasAdmin, boolean hasWhitelistToggle) {
        return isOp || hasAdmin || hasWhitelistToggle;
    }

    public static boolean canUseCtmCommand(
        boolean isOp,
        boolean hasAdmin,
        boolean hasStaff,
        boolean hasWhitelist,
        boolean hasWhitelistToggle
    ) {
        return isOp || hasAdmin || hasStaff || hasWhitelist || hasWhitelistToggle;
    }

    public static boolean canExecuteCtmSubcommand(
        String subcommand,
        String secondArg,
        boolean isOp,
        boolean hasAdmin,
        boolean hasStaff,
        boolean hasWhitelist,
        boolean hasWhitelistToggle
    ) {
        if (isOp || hasAdmin) {
            return true;
        }
        String sub = subcommand == null || subcommand.isBlank()
            ? "info"
            : subcommand.toLowerCase(Locale.ROOT);
        if ("info".equals(sub)) {
            return hasStaff || hasWhitelist || hasWhitelistToggle;
        }
        if ("wl".equals(sub)) {
            if (secondArg == null || secondArg.isBlank()) {
                return hasWhitelist || hasWhitelistToggle;
            }
            String action = secondArg.toLowerCase(Locale.ROOT);
            if (WHITELIST_TOGGLE_ACTIONS.contains(action)) {
                return hasWhitelistToggle;
            }
            if (WHITELIST_MANAGE_ACTIONS.contains(action)) {
                return hasWhitelist || hasWhitelistToggle;
            }
            return hasWhitelist || hasWhitelistToggle;
        }
        return false;
    }

    public static List<String> allowedCtmSubcommands(
        boolean isOp,
        boolean hasAdmin,
        boolean hasStaff,
        boolean hasWhitelist,
        boolean hasWhitelistToggle
    ) {
        if (isOp || hasAdmin) {
            return ALL_CTM_SUBCOMMANDS;
        }
        List<String> allowed = new ArrayList<>(2);
        if (hasWhitelist || hasWhitelistToggle) {
            allowed.add("wl");
        }
        if (hasStaff || hasWhitelist || hasWhitelistToggle) {
            allowed.add("info");
        }
        return allowed;
    }

    public static List<String> allowedWhitelistActions(
        boolean isOp,
        boolean hasAdmin,
        boolean hasWhitelist,
        boolean hasWhitelistToggle
    ) {
        if (isOp || hasAdmin || hasWhitelistToggle) {
            return List.of("on", "off", "add", "remove", "list", "reload");
        }
        if (hasWhitelist) {
            return List.of("add", "remove", "list");
        }
        return List.of();
    }

    /**
     * Parses administrative AuthMe commands that mutate a target player's account.
     * Read-only commands (accounts, lastlogin, getip, version) and self-service commands return empty.
     */
    public static Optional<AuthMeAccountAction> parseAuthMeAccountMutation(String rawCommand) {
        if (rawCommand == null) {
            return Optional.empty();
        }
        String trimmed = rawCommand.trim();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty()) {
            return Optional.empty();
        }
        String[] tokens = trimmed.split("\\s+");
        if (tokens.length < 3) {
            return Optional.empty();
        }
        String base = tokens[0].toLowerCase(Locale.ROOT);
        int colon = base.indexOf(':');
        if (colon >= 0 && colon + 1 < base.length()) {
            base = base.substring(colon + 1);
        }
        if (!AUTHME_BASE_COMMANDS.contains(base)) {
            return Optional.empty();
        }
        String sub = tokens[1].toLowerCase(Locale.ROOT);
        if (!AUTHME_ACCOUNT_MUTATIONS.contains(sub)) {
            return Optional.empty();
        }
        String target = tokens[2].trim();
        if (target.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new AuthMeAccountAction(sub, target));
    }

    /**
     * Prevents non-admin staff roles from mutating passwords/registration of admins, OPs, or other staff.
     */
    public static boolean canModifyAuthMeAccount(
        StaffRole actorRole,
        StaffRole targetRole,
        boolean targetIsProtectedAccount
    ) {
        if (actorRole != null && actorRole.isAdminOrHigher()) {
            return true;
        }
        if (targetIsProtectedAccount) {
            return false;
        }
        return targetRole == null || !targetRole.isStaff();
    }
}
