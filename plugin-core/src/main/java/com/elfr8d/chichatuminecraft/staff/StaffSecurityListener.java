package com.elfr8d.chichatuminecraft.staff;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Intercepts administrative AuthMe commands to prevent privilege escalation against
 * OPs, admins, staff accounts, or self-targeting by lower staff roles.
 * Never logs passwords or arguments beyond subcommand and target nick.
 */
public final class StaffSecurityListener implements Listener {

    private final ChichaTuMinecraftCore plugin;

    public StaffSecurityListener(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onAuthMeCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Optional<StaffPermissionRules.AuthMeAccountAction> parsed =
            StaffPermissionRules.parseAuthMeAccountMutation(event.getMessage());
        if (parsed.isEmpty()) {
            return;
        }
        Player actor = event.getPlayer();
        if (!AuthBridge.isAuthenticated(actor)) {
            return;
        }
        StaffPermissionRules.AuthMeAccountAction action = parsed.get();
        StaffRole actorRole = StaffRole.of(actor);
        String targetNick = action.targetNick();

        if (!actorRole.isAdminOrHigher() && actor.getName().equalsIgnoreCase(targetNick)) {
            event.setCancelled(true);
            actor.sendMessage(TextUtil.msg(
                "<#F87171>No puedes usar /authme " + action.subcommand()
                    + " sobre tu propia cuenta. Usa <#FACC15>/changepassword<#F87171>."
            ));
            plugin.getLogger().warning(
                "[StaffSecurity] BLOQUEADO: " + actor.getName()
                    + " intentó /authme " + action.subcommand() + " sobre su propia cuenta."
            );
            return;
        }

        TargetStatus target = resolveTargetStatus(targetNick);
        if (!StaffPermissionRules.canModifyAuthMeAccount(actorRole, target.role(), target.protectedAccount())) {
            event.setCancelled(true);
            actor.sendMessage(TextUtil.msg(
                "<#F87171>Acción bloqueada: la cuenta <#FACC15>" + targetNick
                    + "<#F87171> pertenece al equipo de Staff/Admin o está protegida."
            ));
            plugin.getLogger().warning(
                "[StaffSecurity] BLOQUEADO: " + actor.getName()
                    + " intentó /authme " + action.subcommand()
                    + " sobre cuenta protegida " + targetNick
            );
            return;
        }

        plugin.getLogger().info(
            "[StaffSecurity] AUDIT: " + actor.getName()
                + " ejecutó /authme " + action.subcommand()
                + " sobre " + targetNick
        );
    }

    private TargetStatus resolveTargetStatus(String targetNick) {
        boolean protectedAccount = isProtectedNickInConfig(targetNick) || isOfflineOperator(targetNick);
        StaffRole role = StaffRole.NONE;

        Player onlineTarget = Bukkit.getPlayerExact(targetNick);
        if (onlineTarget != null) {
            role = StaffRole.of(onlineTarget);
            if (onlineTarget.isOp() || onlineTarget.hasPermission(StaffPermissionRules.PERM_ADMIN)) {
                protectedAccount = true;
            }
            return new TargetStatus(role, protectedAccount);
        }

        if (!protectedAccount && Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            try {
                TargetStatus lpStatus = LuckPermsTargetResolver.resolve(targetNick, plugin.getLogger());
                if (lpStatus != null) {
                    role = lpStatus.role();
                    protectedAccount = lpStatus.protectedAccount();
                }
            } catch (Throwable t) {
                plugin.getLogger().warning(
                    "[StaffSecurity] No se pudo verificar permisos LuckPerms de " + targetNick + ": " + t.getMessage()
                );
            }
        }
        return new TargetStatus(role, protectedAccount);
    }

    private boolean isProtectedNickInConfig(String targetNick) {
        List<String> protectedNicks = plugin.getConfig().getStringList("staff.protected_nicks");
        for (String nick : protectedNicks) {
            if (nick != null && nick.equalsIgnoreCase(targetNick)) {
                return true;
            }
        }
        return false;
    }

    private boolean isOfflineOperator(String targetNick) {
        for (OfflinePlayer op : Bukkit.getOperators()) {
            if (op.getName() != null && op.getName().equalsIgnoreCase(targetNick)) {
                return true;
            }
        }
        return false;
    }

    private record TargetStatus(StaffRole role, boolean protectedAccount) {}

    /**
     * Isolated nested class so StaffSecurityListener loads safely when LuckPerms (softdepend) is absent.
     */
    private static final class LuckPermsTargetResolver {
        static TargetStatus resolve(String targetNick, Logger logger) {
            LuckPerms lp = LuckPermsProvider.get();
            User user = lp.getUserManager().getUser(targetNick);
            if (user == null) {
                OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(targetNick);
                if (cached != null) {
                    try {
                        user = lp.getUserManager().loadUser(cached.getUniqueId()).get(250, TimeUnit.MILLISECONDS);
                    } catch (Exception e) {
                        logger.warning(
                            "[StaffSecurity] Timeout/error cargando LuckPerms de " + targetNick + ": " + e.getMessage()
                        );
                        return null;
                    }
                }
            }
            if (user == null) {
                return null;
            }

            Set<String> perms = new HashSet<>();
            var cachedPerms = user.getCachedData().getPermissionData();
            boolean hasWildcard = cachedPerms.checkPermission("*").asBoolean();
            boolean hasCtmAdmin = hasWildcard || cachedPerms.checkPermission(StaffPermissionRules.PERM_ADMIN).asBoolean();
            boolean hasCtmStaff = cachedPerms.checkPermission(StaffPermissionRules.PERM_STAFF).asBoolean();
            boolean hasOwner = cachedPerms.checkPermission(StaffRole.OWNER.permissionNode()).asBoolean();
            boolean hasAdmin = cachedPerms.checkPermission(StaffRole.ADMIN.permissionNode()).asBoolean();
            boolean hasMod = cachedPerms.checkPermission(StaffRole.MOD.permissionNode()).asBoolean();
            boolean hasBuilder = cachedPerms.checkPermission(StaffRole.BUILDER.permissionNode()).asBoolean();
            boolean hasSoporte = cachedPerms.checkPermission(StaffRole.SOPORTE.permissionNode()).asBoolean();

            for (var node : user.getNodes(NodeType.INHERITANCE)) {
                if (!node.getValue()) continue;
                String group = node.getGroupName().toLowerCase(Locale.ROOT);
                perms.add(group);
                switch (group) {
                    case "owner" -> { hasOwner = true; hasCtmAdmin = true; }
                    case "admin" -> { hasAdmin = true; hasCtmAdmin = true; }
                    case "mod" -> hasMod = true;
                    case "builder" -> hasBuilder = true;
                    case "soporte" -> hasSoporte = true;
                    default -> {}
                }
            }

            StaffRole role = StaffRole.resolve(false, hasCtmAdmin, hasOwner, hasAdmin, hasMod, hasBuilder, hasSoporte);
            if (role == StaffRole.NONE && hasCtmStaff) {
                return new TargetStatus(StaffRole.NONE, true);
            }
            boolean isProtected = hasWildcard || hasCtmAdmin || hasCtmStaff || role.isStaff();
            return new TargetStatus(role, isProtected);
        }
    }
}
