package com.elfr8d.chichatuminecraft.staff;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaffPermissionRulesTest {

    @Test
    void staffRoleResolveRespectsPriorityAndInheritance() {
        assertEquals(StaffRole.NONE, StaffRole.resolve(false, false, false, false, false, false, false));
        assertEquals(StaffRole.SOPORTE, StaffRole.resolve(false, false, false, false, false, false, true));
        assertEquals(StaffRole.BUILDER, StaffRole.resolve(false, false, false, false, false, true, false));
        // Combined soporte + builder shows highest tag (builder)
        assertEquals(StaffRole.BUILDER, StaffRole.resolve(false, false, false, false, false, true, true));
        // Mod inherits soporte
        assertEquals(StaffRole.MOD, StaffRole.resolve(false, false, false, false, true, false, true));
        // Admin inherits mod + builder + ctm.admin
        assertEquals(StaffRole.ADMIN, StaffRole.resolve(false, true, false, true, true, true, true));
        // Plain OP without owner role resolves to ADMIN
        assertEquals(StaffRole.ADMIN, StaffRole.resolve(true, false, false, false, false, false, false));
        // Owner role requires OP or ctm.admin to avoid spoofing via loose role node
        assertEquals(StaffRole.NONE, StaffRole.resolve(false, false, true, false, false, false, false));
        assertEquals(StaffRole.OWNER, StaffRole.resolve(true, true, true, true, true, true, true));
        assertEquals(StaffRole.OWNER, StaffRole.resolve(false, true, true, false, false, false, false));

        // Chat tag prefixes preserve badge_admin behavior for admin/owner
        assertEquals("", StaffRole.OWNER.chatTagPrefix());
        assertEquals("", StaffRole.ADMIN.chatTagPrefix());
        assertEquals("", StaffRole.NONE.chatTagPrefix());
        assertEquals("<#60A5FA>[Mod] ", StaffRole.MOD.chatTagPrefix());
        assertEquals("<#2DD4BF>[Builder] ", StaffRole.BUILDER.chatTagPrefix());
        assertEquals("<#FBBF24>[Soporte] ", StaffRole.SOPORTE.chatTagPrefix());
    }

    @Test
    void staffGuideAndCtmSubcommandPermissionsMatchRoles() {
        // Default player
        assertFalse(StaffPermissionRules.canAccessStaffGuide(false, false, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("info", null, false, false, false, false, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("wl", "add", false, false, false, false, false));
        assertTrue(StaffPermissionRules.allowedCtmSubcommands(false, false, false, false, false).isEmpty());
        assertTrue(StaffPermissionRules.allowedWhitelistActions(false, false, false, false).isEmpty());

        // Soporte (ctm.staff + ctm.whitelist, no toggle, no admin)
        assertTrue(StaffPermissionRules.canAccessStaffGuide(false, false, true));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("info", null, false, false, true, true, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", null, false, false, true, true, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "add", false, false, true, true, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "remove", false, false, true, true, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "rm", false, false, true, true, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "del", false, false, true, true, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "list", false, false, true, true, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("wl", "on", false, false, true, true, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("wl", "off", false, false, true, true, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("wl", "reload", false, false, true, true, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("give", "ctm:celular", false, false, true, true, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("spawnboss", "el_muki", false, false, true, true, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("reload", null, false, false, true, true, false));
        assertEquals(List.of("wl", "info"), StaffPermissionRules.allowedCtmSubcommands(false, false, true, true, false));
        assertEquals(List.of("add", "remove", "list"), StaffPermissionRules.allowedWhitelistActions(false, false, true, false));

        // Builder (ctm.staff only, no whitelist)
        assertTrue(StaffPermissionRules.canAccessStaffGuide(false, false, true));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("info", null, false, false, true, false, false));
        assertFalse(StaffPermissionRules.canExecuteCtmSubcommand("wl", "add", false, false, true, false, false));
        assertEquals(List.of("info"), StaffPermissionRules.allowedCtmSubcommands(false, false, true, false, false));

        // Whitelist toggle holder
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "off", false, false, false, false, true));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "reload", false, false, false, false, true));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "add", false, false, false, false, true));
        assertEquals(
            List.of("on", "off", "add", "remove", "list", "reload"),
            StaffPermissionRules.allowedWhitelistActions(false, false, false, true)
        );

        // Admin / OP
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("give", "ctm:celular", false, true, false, false, false));
        assertTrue(StaffPermissionRules.canExecuteCtmSubcommand("wl", "off", true, false, false, false, false));
        assertEquals(
            StaffPermissionRules.ALL_CTM_SUBCOMMANDS,
            StaffPermissionRules.allowedCtmSubcommands(false, true, false, false, false)
        );
    }

    @Test
    void parseAuthMeAccountMutationHandlesAliasesNamespacesAndIgnoresReads() {
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("changepassword", "Juan123")),
            StaffPermissionRules.parseAuthMeAccountMutation("/authme changepassword Juan123 SuperClave123")
        );
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("cp", "Maria")),
            StaffPermissionRules.parseAuthMeAccountMutation("  /AUTHMERELOADED:AuthMe   CP   Maria  nuevaClave ")
        );
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("unreg", "Pedro")),
            StaffPermissionRules.parseAuthMeAccountMutation("/am unreg Pedro")
        );
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("unregister", "Luis")),
            StaffPermissionRules.parseAuthMeAccountMutation("/authme unregister Luis")
        );
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("forcelogin", "elfr8d")),
            StaffPermissionRules.parseAuthMeAccountMutation("/authme forcelogin elfr8d")
        );
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("register", "Nuevo")),
            StaffPermissionRules.parseAuthMeAccountMutation("/authme register Nuevo Clave1234")
        );
        assertEquals(
            Optional.of(new StaffPermissionRules.AuthMeAccountAction("setemail", "Ana")),
            StaffPermissionRules.parseAuthMeAccountMutation("/authme setemail Ana ana@example.test")
        );

        // Read-only AuthMe commands and self-service commands must be ignored
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/authme accounts Juan123").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/authme lastlogin Juan123").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/authme getip Juan123").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/authme version").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/login miClave").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/changepassword vieja nueva").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("/authme unregister").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation("").isEmpty());
        assertTrue(StaffPermissionRules.parseAuthMeAccountMutation(null).isEmpty());
    }

    @Test
    void canModifyAuthMeAccountBlocksStaffAndProtectedTargetsForNonAdmins() {
        // Soporte / Builder / Mod can modify normal unprotected players
        assertTrue(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.NONE, false));
        assertTrue(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.BUILDER, StaffRole.NONE, false));
        assertTrue(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.MOD, StaffRole.NONE, false));

        // Non-admins CANNOT modify protected accounts or any staff role
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.NONE, true));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.SOPORTE, false));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.BUILDER, false));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.MOD, false));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.ADMIN, false));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.SOPORTE, StaffRole.OWNER, false));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.MOD, StaffRole.ADMIN, true));
        assertFalse(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.MOD, StaffRole.SOPORTE, false));

        // Admin and Owner can manage any account
        assertTrue(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.ADMIN, StaffRole.SOPORTE, false));
        assertTrue(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.ADMIN, StaffRole.ADMIN, true));
        assertTrue(StaffPermissionRules.canModifyAuthMeAccount(StaffRole.OWNER, StaffRole.OWNER, true));
    }
}
