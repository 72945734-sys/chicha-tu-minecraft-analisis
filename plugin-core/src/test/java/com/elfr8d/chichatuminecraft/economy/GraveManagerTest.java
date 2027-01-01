package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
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

class GraveManagerTest {

    @Test
    void timerFreezesWhenChunkNotEntityTicking() {
        assertEquals(120_000L, GraveManager.advanceElapsedMs(120_000L, 1_000L, false));
        assertEquals(121_000L, GraveManager.advanceElapsedMs(120_000L, 1_000L, true));
        assertEquals(0L, GraveManager.advanceElapsedMs(-500L, 1_000L, false));
        assertEquals(1_000L, GraveManager.advanceElapsedMs(-500L, 1_000L, true));
        assertEquals(50_000L, GraveManager.advanceElapsedMs(50_000L, 0L, true));
        assertEquals(50_000L, GraveManager.advanceElapsedMs(50_000L, -200L, true));
    }

    @Test
    void tickStepClampsLagSpikesAndIgnoresBackwardsClock() {
        assertEquals(0L, GraveManager.computeTickStepMs(0L, 10_000L));
        assertEquals(0L, GraveManager.computeTickStepMs(-1L, 10_000L));
        assertEquals(0L, GraveManager.computeTickStepMs(10_000L, 10_000L));
        assertEquals(0L, GraveManager.computeTickStepMs(10_000L, 9_500L));
        assertEquals(1_000L, GraveManager.computeTickStepMs(10_000L, 11_000L));
        assertEquals(GraveManager.MAX_TICK_STEP_MS, GraveManager.computeTickStepMs(10_000L, 60_000L));
    }

    @Test
    void privatePublicAndExpiryTransitions() {
        long priv = 15L * 60_000L;
        long tot = 20L * 60_000L;

        assertFalse(GraveManager.isGravePublic(priv - 1_000L, priv));
        assertTrue(GraveManager.isGravePublic(priv, priv));
        assertFalse(GraveManager.isGraveExpired(tot - 1_000L, tot));
        assertTrue(GraveManager.isGraveExpired(tot, tot));

        String privText = GraveManager.formatHologramMiniMessage("Tester", priv - 1_000L, priv, tot);
        assertTrue(privText.contains("Lápida de Tester"));
        assertTrue(privText.contains("Solo dueño"));
        assertFalse(privText.contains("¡Pública!"));

        String pubText = GraveManager.formatHologramMiniMessage("Tester", priv, priv, tot);
        assertTrue(pubText.contains("Lápida de Tester"));
        assertTrue(pubText.contains("¡Pública!"));
        assertTrue(pubText.contains("Desaparece en"));

        String endText = GraveManager.formatHologramMiniMessage("Tester", tot + 5_000L, priv, tot);
        assertTrue(endText.contains("¡Pública!"));
        assertTrue(endText.contains("Desaparece en"));
    }

    @Test
    void persistenceThrottleAndForceFlush() {
        assertFalse(GraveManager.shouldPersistElapsed(5_000L, 5_000L, false));
        assertFalse(GraveManager.shouldPersistElapsed(5_000L, 5_000L, true));
        assertFalse(GraveManager.shouldPersistElapsed(5_000L + GraveManager.PERSIST_INTERVAL_MS - 1L, 5_000L, false));
        assertTrue(GraveManager.shouldPersistElapsed(5_000L + GraveManager.PERSIST_INTERVAL_MS, 5_000L, false));
        assertTrue(GraveManager.shouldPersistElapsed(5_500L, 5_000L, true));
    }

    @Test
    void graveElapsedMsPersistsAndUpdatesAcrossRestarts(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("test_graves.db").toFile();
        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();

        UUID owner = UUID.randomUUID();
        long created = 1_700_000_000_000L;
        DatabaseManager.GraveRecord rec = new DatabaseManager.GraveRecord(
            "grave_test_1", owner, "Minero", "world", 10, 64, -20, created, 2_500L, "AAAA"
        );
        db.saveGrave(rec);
        db.updateGraveElapsedMs("grave_test_1", 95_000L);
        db.close();

        DatabaseManager db2 = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db2.init();
        List<DatabaseManager.GraveRecord> loaded = db2.getAllGraves();
        assertEquals(1, loaded.size());
        DatabaseManager.GraveRecord got = loaded.get(0);
        assertEquals("grave_test_1", got.graveId());
        assertEquals(owner, got.ownerUuid());
        assertEquals("Minero", got.ownerName());
        assertEquals(created, got.createdAt());
        assertEquals(95_000L, got.elapsedMs());
        assertEquals("AAAA", got.itemsBase64());
        db2.close();
    }

    @Test
    void legacyGravesTableMigratesWithoutElapsedMsColumn(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("test_legacy_graves.db").toFile();
        UUID owner = UUID.randomUUID();
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
             Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE graves (
                    grave_id TEXT PRIMARY KEY,
                    owner_uuid TEXT NOT NULL,
                    owner_name TEXT NOT NULL,
                    world TEXT NOT NULL,
                    x INTEGER NOT NULL,
                    y INTEGER NOT NULL,
                    z INTEGER NOT NULL,
                    created_at INTEGER NOT NULL,
                    items_base64 TEXT NOT NULL
                );
                """);
            st.execute("INSERT INTO graves VALUES ('grave_old', '" + owner + "', 'Antiguo', 'world', 1, 70, 2, 1699999999000, 'BBBB');");
        }

        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();
        List<DatabaseManager.GraveRecord> loaded = db.getAllGraves();
        assertEquals(1, loaded.size());
        assertEquals("grave_old", loaded.get(0).graveId());
        assertEquals(0L, loaded.get(0).elapsedMs());

        db.updateGraveElapsedMs("grave_old", 12_345L);
        assertEquals(12_345L, db.getAllGraves().get(0).elapsedMs());
        db.close();
    }
}
