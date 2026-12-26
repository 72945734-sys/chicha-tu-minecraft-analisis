package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class WorldPersistenceTest {

    @Test
    void cucardasLocationAndExtraHpPersistInSqlite(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("test_ctm.db").toFile();
        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();

        // Persist cucardas_location
        db.setKv(CucardasManager.KV_LOCATION, "world,512,68,-430");
        assertEquals("world,512,68,-430", db.getKv(CucardasManager.KV_LOCATION).orElse(""));

        // Persist cucardas_extra_hp up to +6.0 HP (+3 hearts) and reset on death
        UUID pid = UUID.randomUUID();
        db.ensurePlayer(pid, "Tester");
        db.updatePlayerColumn(pid, "cucardas_extra_hp", 4.0);
        assertEquals(4.0, db.getPlayerProfile(pid).cucardasExtraHp(), 0.001);

        // Persist boss cooldown
        long now = System.currentTimeMillis();
        db.setBossLastSpawnMs("el_muki", now);
        assertEquals(now, db.getBossLastSpawnMs("el_muki"));

        db.close();

        // Reopen database to verify true persistence across restarts
        DatabaseManager db2 = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db2.init();
        assertEquals("world,512,68,-430", db2.getKv(CucardasManager.KV_LOCATION).orElse(""));
        assertEquals(4.0, db2.getPlayerProfile(pid).cucardasExtraHp(), 0.001);
        assertEquals(now, db2.getBossLastSpawnMs("el_muki"));
        db2.close();
    }

    @Test
    void phoneTablesAndWallpapersPersistInSqlite(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("test_phone.db").toFile();
        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();

        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        db.ensurePlayer(u1, "Alcalde");
        db.ensurePlayer(u2, "Minero");

        // Default wallpaper is oscuro; switch to jenny
        assertEquals("oscuro", db.getPhoneWallpaper(u1));
        db.updatePlayerColumn(u1, "phone_wallpaper", "jenny");
        assertEquals("jenny", db.getPhoneWallpaper(u1));

        // Whasacarft messages + unread counter
        db.savePhoneMessage(u1, "Alcalde", u2, "Minero", "Hola causa!");
        assertEquals(1, db.countUnreadMessages(u2));
        db.markConversationRead(u2, u1);
        assertEquals(0, db.countUnreadMessages(u2));
        assertEquals(1, db.getConversation(u1, u2, 10).size());

        // Crepy Bank ledger
        db.saveBankTransfer(u1, "Alcalde", u2, "Minero", 150.0, "Hierro");
        assertEquals(1, db.getBankHistory(u2, 10).size());

        // Habla Pe posts & Ubicatepe waypoints
        db.savePhonePost(u1, "Alcalde", "#Comercio", "Vendo picos!", "world [10, 70, 20]", "1x diamond_pickaxe");
        assertEquals(1, db.getPhonePosts("#Comercio", 10).size());

        db.addWaypoint(u1, "Mi Mina", "Minas", "world", -140, 12, 410);
        assertEquals(1, db.getWaypoints(u1, "Minas").size());

        db.close();
    }
}
