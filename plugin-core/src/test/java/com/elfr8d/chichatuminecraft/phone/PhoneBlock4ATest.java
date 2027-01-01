package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class PhoneBlock4ATest {

    @Test
    void waypointIconPaletteValidatesAndNormalizesSafely() {
        assertTrue(WaypointIconPalette.isValidIcon("beacon"));
        assertTrue(WaypointIconPalette.isValidIcon(" DIAMOND_ORE "));
        assertFalse(WaypointIconPalette.isValidIcon("DIRT"));
        assertFalse(WaypointIconPalette.isValidIcon("DIAMOND_SWORD"));
        assertFalse(WaypointIconPalette.isValidIcon(""));
        assertFalse(WaypointIconPalette.isValidIcon(null));

        assertEquals("BEACON", WaypointIconPalette.normalizeOrDefault("beacon"));
        assertEquals("LODESTONE", WaypointIconPalette.normalizeOrDefault(null));
        assertEquals("LODESTONE", WaypointIconPalette.normalizeOrDefault("INVALID_BLOCK"));
    }

    @Test
    void waypointIconColumnMigratesIdempotentlyFromLegacySchema(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("legacy_waypoints.db").toFile();
        UUID owner = UUID.randomUUID();

        // Simulate legacy phone_waypoints table without icon_material column
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
             Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE phone_waypoints (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    owner_uuid TEXT NOT NULL,
                    name TEXT NOT NULL,
                    category TEXT NOT NULL,
                    world TEXT NOT NULL,
                    x INTEGER NOT NULL,
                    y INTEGER NOT NULL,
                    z INTEGER NOT NULL,
                    created_at INTEGER NOT NULL
                );
                """);
            st.execute("INSERT INTO phone_waypoints(owner_uuid, name, category, world, x, y, z, created_at) "
                + "VALUES('" + owner + "', 'Base Vieja', 'Ciudad', 'world', 10, 64, -20, 1000);");
        }

        // First init runs PRAGMA table_info + ALTER TABLE migration
        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();
        List<DatabaseManager.WaypointRecord> legacyList = db.getWaypoints(owner, "Todo");
        assertEquals(1, legacyList.size());
        assertEquals("LODESTONE", legacyList.get(0).safeIconMaterial());

        // Add custom-icon waypoint and update existing legacy icon
        db.addWaypoint(owner, "Mina Rica", "Minas", "world", -120, 12, 300, "diamond_ore");
        assertTrue(db.updateWaypointIcon(legacyList.get(0).id(), owner, "beacon"));

        List<DatabaseManager.WaypointRecord> updated = db.getWaypoints(owner, "Todo");
        assertEquals(2, updated.size());
        assertTrue(updated.stream().anyMatch(w -> w.name().equals("Mina Rica") && w.safeIconMaterial().equals("DIAMOND_ORE")));
        assertTrue(updated.stream().anyMatch(w -> w.name().equals("Base Vieja") && w.safeIconMaterial().equals("BEACON")));
        db.close();

        // Second init must stay idempotent without throwing
        DatabaseManager db2 = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db2.init();
        assertEquals(2, db2.getWaypoints(owner, "Todo").size());
        db2.close();
    }

    @Test
    void enderDriveReverseTpaSecurityCooldownAndExpiration() {
        EnderDriveTpaService service = new EnderDriveTpaService();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        long t0 = 1_000_000L;

        // Self-request rejected
        var selfCheck = service.validateRequest(alice, alice, true, true, EnderDriveTpaService.TpaDirection.TO_REQUESTER, t0);
        assertFalse(selfCheck.allowed());

        // Offline / invalid world rejected
        assertFalse(service.validateRequest(alice, bob, false, true, EnderDriveTpaService.TpaDirection.TO_REQUESTER, t0).allowed());
        assertFalse(service.validateRequest(alice, bob, true, false, EnderDriveTpaService.TpaDirection.TO_REQUESTER, t0).allowed());

        // Valid reverse TPA registration
        assertTrue(service.validateRequest(alice, bob, true, true, EnderDriveTpaService.TpaDirection.TO_REQUESTER, t0).allowed());
        var req = service.registerRequest(alice, "Alice", bob, EnderDriveTpaService.TpaDirection.TO_REQUESTER, 120.0, t0);
        assertTrue(req.isReverse());

        // Cooldown blocks immediate second request
        assertFalse(service.validateRequest(alice, bob, true, true, EnderDriveTpaService.TpaDirection.TO_REQUESTER, t0 + 2_000L).allowed());
        assertTrue(service.remainingCooldownSeconds(alice, t0 + 2_000L) > 0);
        assertTrue(service.validateRequest(alice, bob, true, true, EnderDriveTpaService.TpaDirection.TO_REQUESTER,
            t0 + EnderDriveTpaService.TPA_COOLDOWN_MS).allowed());

        // Expiration check
        assertTrue(service.popValidPending(bob, t0 + EnderDriveTpaService.TPA_EXPIRE_MS + 1).isEmpty());

        // Accept before expiration and consume once
        long t1 = t0 + EnderDriveTpaService.TPA_COOLDOWN_MS;
        service.registerRequest(alice, "Alice", bob, EnderDriveTpaService.TpaDirection.TO_REQUESTER, 90.0, t1);
        var popped = service.popValidPending(bob, t1 + 5_000L);
        assertTrue(popped.isPresent());
        assertTrue(popped.get().isReverse());
        assertEquals(90.0, popped.get().price(), 0.001);
        assertTrue(service.popValidPending(bob, t1 + 6_000L).isEmpty());
    }

    @Test
    void whasacraftSessionLifecycleExitAndDisconnectCleanup() {
        WhasacraftSessionManager.SessionRegistry registry = new WhasacraftSessionManager.SessionRegistry();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        long now = 50_000L;

        // Self-session blocked
        assertTrue(registry.startSession(alice, alice, "Alice", now).isEmpty());

        // Start session Alice -> Bob
        assertTrue(registry.startSession(alice, bob, "Bob", now).isPresent());
        assertTrue(registry.isInSession(alice));
        assertTrue(registry.isInSessionWith(alice, bob));
        assertFalse(registry.isInSession(bob));

        // Partner disconnect closes Alice's session and reports it
        var endedOnPartnerQuit = registry.onDisconnect(bob);
        assertEquals(1, endedOnPartnerQuit.size());
        assertEquals(alice, endedOnPartnerQuit.get(0).ownerUuid());
        assertFalse(registry.isInSession(alice));

        // Owner disconnect closes own session
        registry.startSession(alice, bob, "Bob", now + 1000L);
        assertEquals(1, registry.onDisconnect(alice).size());
        assertFalse(registry.isInSession(alice));

        // Exit keyword and command formatting
        assertTrue(WhasacraftSessionManager.isExitKeyword("salir"));
        assertTrue(WhasacraftSessionManager.isExitKeyword("  SALIR "));
        assertFalse(WhasacraftSessionManager.isExitKeyword("salir ahora"));
        assertFalse(WhasacraftSessionManager.isExitKeyword(null));

        assertEquals("hola mundo", WhasacraftSessionManager.sanitizeMessage("<hola>\nmundo "));

        Component exitBtn = WhasacraftSessionManager.exitButton();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(exitBtn).contains("Salir del chat"));
        assertNotNull(exitBtn.clickEvent());
        assertEquals(ClickEvent.Action.RUN_COMMAND, exitBtn.clickEvent().action());
        var payload = assertInstanceOf(ClickEvent.Payload.Text.class, exitBtn.clickEvent().payload());
        assertEquals(WhasacraftSessionManager.EXIT_COMMAND, payload.value());
    }
}
