package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.phone.PhoneDialogFactory;
import com.elfr8d.chichatuminecraft.ui.MarketGuiManager;
import com.elfr8d.chichatuminecraft.util.ClanCommandGuardMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit tests for clan command namespace normalization, Rinconada/Wanted guards,
 * dialog input sanitization, and Market P2P player-selector resolution.
 */
class ClanIntegrationAndGuardTest {

    @Test
    void normalizesNamespacesAndWhitespace() {
        assertEquals("team home", ClanCommandGuardMath.normalizeCommand("/team home"));
        assertEquals("team home", ClanCommandGuardMath.normalizeCommand("/betterteams:team home"));
        assertEquals("clan home", ClanCommandGuardMath.normalizeCommand("  /BETTERTEAMS:CLAN   HOME  "));
        assertEquals("sethome base", ClanCommandGuardMath.normalizeCommand("/essentials:sethome base"));
        assertEquals("", ClanCommandGuardMath.normalizeCommand("   "));
        assertEquals("", ClanCommandGuardMath.normalizeCommand(null));
    }

    @Test
    void blocksNamespacedTeamTeleportsAndSetLocations() {
        assertTrue(ClanCommandGuardMath.isTeamTeleportCommand("/team home"));
        assertTrue(ClanCommandGuardMath.isTeamTeleportCommand("/betterteams:team home"));
        assertTrue(ClanCommandGuardMath.isTeamTeleportCommand("/betterteams:clan home"));
        assertTrue(ClanCommandGuardMath.isTeamTeleportCommand("/BETTERTEAMS:TEAM   HOME"));
        assertTrue(ClanCommandGuardMath.isTeamTeleportCommand("/clan h"));
        assertTrue(ClanCommandGuardMath.isTeamTeleportCommand("/team warp base"));

        assertTrue(ClanCommandGuardMath.isRinconadaSetHomeCommand("/betterteams:team sethome"));
        assertTrue(ClanCommandGuardMath.isRinconadaSetHomeCommand("/clan setwarp mina"));
        assertTrue(ClanCommandGuardMath.isRinconadaSetHomeCommand("/team setanchor"));
        assertTrue(ClanCommandGuardMath.isRinconadaSetHomeCommand("/betterteams:clan anchor"));
        assertTrue(ClanCommandGuardMath.isRinconadaSetHomeCommand("/essentials:sethome base"));

        assertTrue(ClanCommandGuardMath.isEscapeTeleportCommand("/essentials:home"));
        assertTrue(ClanCommandGuardMath.isEscapeTeleportCommand("/betterteams:clan home"));
        assertTrue(ClanCommandGuardMath.isWantedBlockedCommand("/betterteams:team home"));
        assertTrue(ClanCommandGuardMath.isWantedBlockedCommand("/essentials:ec"));
        assertTrue(ClanCommandGuardMath.isWantedBlockedCommand("/tienda"));
    }

    @Test
    void allowsNormalClanAndServerCommands() {
        assertFalse(ClanCommandGuardMath.isTeamTeleportCommand("/team info"));
        assertFalse(ClanCommandGuardMath.isTeamTeleportCommand("/clan chat hola mundo"));
        assertFalse(ClanCommandGuardMath.isTeamTeleportCommand("/team invite Pepito"));
        assertFalse(ClanCommandGuardMath.isRinconadaSetHomeCommand("/team info"));
        assertFalse(ClanCommandGuardMath.isEscapeTeleportCommand("/clan chat hola"));
        assertFalse(ClanCommandGuardMath.isWantedBlockedCommand("/help"));
        assertFalse(ClanCommandGuardMath.isWantedBlockedCommand("/betterteams:team info"));
    }

    @Test
    void resolvesMarketSellRecipientSelector() {
        assertEquals("", MarketGuiManager.resolveSellRecipientInput("__PUBLIC__", "Ignored"));
        assertEquals("", MarketGuiManager.resolveSellRecipientInput(null, "Ignored"));
        assertEquals("Eduardo", MarketGuiManager.resolveSellRecipientInput("online:Eduardo", ""));
        assertEquals("Carlos", MarketGuiManager.resolveSellRecipientInput("__OFFLINE__", "  Carlos  "));
        assertEquals("", MarketGuiManager.resolveSellRecipientInput("__OFFLINE__", "   "));
    }

    @Test
    void sanitizesClanDialogInputs() {
        assertEquals("LosIncas1", PhoneDialogFactory.sanitizeClanToken("Los Incas! #1"));
        assertEquals("hola mundo", PhoneDialogFactory.sanitizeClanFreeText("  hola\n\r  mundo  "));
    }
}
