package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.AddictionState;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.DeathCureResult;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.SmokeAddictionResult;
import com.elfr8d.chichatuminecraft.botany.BotanyAddictionMath.WithdrawalTickResult;
import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.BotanyRepository.BotanyAddictionRecord;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BotanyAddictionTest {

    @Test
    void triggersAddictionAtFourJointsAndInstakillAtSevenJoints() {
        long t0 = 1_000_000L;
        AddictionState st = AddictionState.EMPTY;

        // 11 caladas (< 12 = 4 porros) -> NO adicto todavía
        for (int i = 1; i <= 11; i++) {
            SmokeAddictionResult r = BotanyAddictionMath.onSmoke(st, true, t0 + i * 1000L, 3, 4, 7, 0.10, 480, 0.01);
            assertFalse(r.newlyAddicted());
            assertFalse(r.nextState().addicted());
            assertFalse(r.fatalOverdose());
            st = r.nextState();
        }

        // Calada 12 (4.º porro entero) -> ¡Adicción!
        SmokeAddictionResult twelfth = BotanyAddictionMath.onSmoke(st, true, t0 + 12_000L, 3, 4, 7, 0.10, 480, 0.01);
        assertTrue(twelfth.newlyAddicted());
        assertTrue(twelfth.nextState().addicted());
        assertFalse(twelfth.fatalOverdose());
        assertEquals(4, twelfth.jointsCompleted());
        st = twelfth.nextState();

        // Subir hasta 20 caladas (6 porros + 2 caladas) -> todavía NO insta-kill aunque deathRoll = 0.0
        for (int i = 13; i <= 20; i++) {
            SmokeAddictionResult r = BotanyAddictionMath.onSmoke(st, true, t0 + i * 1000L, 3, 4, 7, 0.10, 480, 0.0);
            assertFalse(r.fatalOverdose());
            st = r.nextState();
        }

        // Calada 21 (7.º porro completo) con roll 0.09 < 0.10 -> insta-kill
        SmokeAddictionResult fatal = BotanyAddictionMath.onSmoke(st, true, t0 + 21_000L, 3, 4, 7, 0.10, 480, 0.09);
        assertTrue(fatal.fatalOverdose());
        assertEquals(7, fatal.jointsCompleted());

        // Con roll 0.11 >= 0.10 -> sobrevive
        SmokeAddictionResult survive = BotanyAddictionMath.onSmoke(st, true, t0 + 21_000L, 3, 4, 7, 0.10, 480, 0.11);
        assertFalse(survive.fatalOverdose());

        // Cogollo entero suma 3 unidades (= 1 porro) y sí dispara insta-kill si >= 21
        SmokeAddictionResult budFatal = BotanyAddictionMath.onSmoke(st, false, t0 + 21_000L, 3, 4, 7, 0.10, 480, 0.05);
        assertTrue(budFatal.fatalOverdose());
        assertEquals(23, budFatal.nextState().puffUnits());
    }

    @Test
    void withdrawalDamagesEvery15sWithFloorAndCuresAfter8MinOrDeath() {
        long t0 = 5_000_000L;
        AddictionState addicted = new AddictionState(12, true, t0, 0L);

        // Durante Viaje/Bajón está pausado
        WithdrawalTickResult paused = BotanyAddictionMath.tickWithdrawal(addicted, true, t0 + 10_000L, 20.0, 480, 60, 15, 1.0);
        assertFalse(paused.shouldDamage());

        // Termina Viaje/Bajón -> programa gracia de 60s
        WithdrawalTickResult sched = BotanyAddictionMath.tickWithdrawal(addicted, false, t0 + 20_000L, 20.0, 480, 60, 15, 1.0);
        assertFalse(sched.shouldDamage());
        assertEquals(t0 + 80_000L, sched.nextState().nextWithdrawalAtMs());

        // Al cumplirse la gracia -> -1.0 HP (medio corazón)
        WithdrawalTickResult hit1 = BotanyAddictionMath.tickWithdrawal(sched.nextState(), false, t0 + 80_000L, 20.0, 480, 60, 15, 1.0);
        assertTrue(hit1.shouldDamage());
        assertEquals(19.0, hit1.nextHealth(), 1e-6);
        assertEquals(t0 + 95_000L, hit1.nextState().nextWithdrawalAtMs());

        // Nunca baja de 2.0 HP (1 corazón)
        WithdrawalTickResult floored = BotanyAddictionMath.tickWithdrawal(hit1.nextState(), false, t0 + 95_000L, 2.5, 480, 60, 15, 1.0);
        assertTrue(floored.shouldDamage());
        assertEquals(2.0, floored.nextHealth(), 1e-6);

        // Tras 480s sin fumar -> cura completa
        WithdrawalTickResult cured = BotanyAddictionMath.tickWithdrawal(floored.nextState(), false, t0 + 480_000L, 10.0, 480, 60, 15, 1.0);
        assertTrue(cured.curedByAbstinence());
        assertTrue(cured.nextState().isEmpty());

        // Muerte normal: 40% cura; sobredosis fatal: 100% cura
        DeathCureResult keep = BotanyAddictionMath.onPlayerDeath(addicted, false, 0.45, 0.40);
        assertFalse(keep.cured());
        assertTrue(keep.nextState().addicted());
        DeathCureResult lucky = BotanyAddictionMath.onPlayerDeath(addicted, false, 0.39, 0.40);
        assertTrue(lucky.cured());
        assertTrue(lucky.nextState().isEmpty());
        DeathCureResult odCure = BotanyAddictionMath.onPlayerDeath(addicted, true, 0.99, 0.40);
        assertTrue(odCure.cured());
        assertTrue(odCure.nextState().isEmpty());
    }

    @Test
    void addictionPersistsInSqlite(@TempDir Path tmp) throws Exception {
        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("test"));
        try {
            BotanyRepository repo = new BotanyRepository(db, Logger.getLogger("test"));
            UUID u = UUID.randomUUID();
            assertTrue(repo.upsertAddiction(new BotanyAddictionRecord(u, 15, true, 123456L, 200000L)));
            var loaded = repo.findAddiction(u).orElseThrow();
            assertEquals(15, loaded.puffUnits());
            assertTrue(loaded.addicted());
            assertEquals(123456L, loaded.lastSmokeAt());
            assertEquals(200000L, loaded.nextWithdrawalAt());
            assertTrue(repo.deleteAddiction(u));
            assertTrue(repo.findAddiction(u).isEmpty());
        } finally {
            db.close();
        }
    }
}
