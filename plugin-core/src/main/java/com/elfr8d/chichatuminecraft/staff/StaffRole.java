package com.elfr8d.chichatuminecraft.staff;

import org.bukkit.entity.Player;

/**
 * Staff role hierarchy for Chicha tu Minecraft mapped to LuckPerms groups.
 * Kept independent of Bukkit RegistryAccess so resolution rules can be unit-tested in JUnit 5.
 */
public enum StaffRole {
    OWNER("owner", 100, "ctm.role.owner", ""),
    ADMIN("admin", 80, "ctm.role.admin", ""),
    MOD("mod", 50, "ctm.role.mod", "<#60A5FA>[Mod] "),
    BUILDER("builder", 30, "ctm.role.builder", "<#2DD4BF>[Builder] "),
    SOPORTE("soporte", 20, "ctm.role.soporte", "<#FBBF24>[Soporte] "),
    NONE("default", 0, "", "");

    private final String groupName;
    private final int weight;
    private final String permissionNode;
    private final String chatTagPrefix;

    StaffRole(String groupName, int weight, String permissionNode, String chatTagPrefix) {
        this.groupName = groupName;
        this.weight = weight;
        this.permissionNode = permissionNode;
        this.chatTagPrefix = chatTagPrefix;
    }

    public String groupName() {
        return groupName;
    }

    public int weight() {
        return weight;
    }

    public String permissionNode() {
        return permissionNode;
    }

    public String chatTagPrefix() {
        return chatTagPrefix;
    }

    public boolean isAdminOrHigher() {
        return this == OWNER || this == ADMIN;
    }

    public boolean isStaff() {
        return this != NONE;
    }

    /**
     * Resolves the highest-priority staff role from permission flags.
     * Priority order prevents duplicate tags when roles inherit lower groups (e.g. mod inherits soporte).
     */
    public static StaffRole resolve(
        boolean isOp,
        boolean hasCtmAdmin,
        boolean hasOwnerRole,
        boolean hasAdminRole,
        boolean hasModRole,
        boolean hasBuilderRole,
        boolean hasSoporteRole
    ) {
        if (hasOwnerRole && (isOp || hasCtmAdmin)) {
            return OWNER;
        }
        if (isOp || hasCtmAdmin || hasAdminRole) {
            return ADMIN;
        }
        if (hasModRole) {
            return MOD;
        }
        if (hasBuilderRole) {
            return BUILDER;
        }
        if (hasSoporteRole) {
            return SOPORTE;
        }
        return NONE;
    }

    public static StaffRole of(Player player) {
        if (player == null) {
            return NONE;
        }
        return resolve(
            player.isOp(),
            player.hasPermission(StaffPermissionRules.PERM_ADMIN),
            player.hasPermission(OWNER.permissionNode),
            player.hasPermission(ADMIN.permissionNode),
            player.hasPermission(MOD.permissionNode),
            player.hasPermission(BUILDER.permissionNode),
            player.hasPermission(SOPORTE.permissionNode)
        );
    }
}
