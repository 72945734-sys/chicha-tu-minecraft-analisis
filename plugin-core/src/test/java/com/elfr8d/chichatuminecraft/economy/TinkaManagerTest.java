package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class TinkaManagerTest {

    @Test
    void weightAndPrizeFormulasMatchDesign() {
        assertEquals(1.00, TinkaManager.computePlayerWeight(0, 0.12), 0.0001);
        assertEquals(1.12, TinkaManager.computePlayerWeight(1, 0.12), 0.0001);
        assertEquals(1.24, TinkaManager.computePlayerWeight(2, 0.12), 0.0001);
        assertEquals(1.36, TinkaManager.computePlayerWeight(3, 0.12), 0.0001);

        // 10,000 S/ * 25% = 2,500 S/ c/u (3 premios = 7,500 S/, queda 2,500 S/ semilla)
        assertEquals(2_500.0, TinkaManager.computePrizePerWinner(10_000.0, 0.25, 5_000.0), 0.001);
        // Techo de seguridad de 5,000 S/ por ganador si el pozo sube a 40,000 S/
        assertEquals(5_000.0, TinkaManager.computePrizePerWinner(40_000.0, 0.25, 5_000.0), 0.001);
    }

    @Test
    void weightedDrawNeverRepeatsWinnersAndCapsToCandidateCount() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        UUID u3 = UUID.randomUUID();
        UUID u4 = UUID.randomUUID();
        List<TinkaManager.Candidate> four = List.of(
            new TinkaManager.Candidate(u1, "P1", 1.36, 3, 200.0),
            new TinkaManager.Candidate(u2, "P2", 1.12, 1, 150.0),
            new TinkaManager.Candidate(u3, "P3", 1.00, 0, 110.0),
            new TinkaManager.Candidate(u4, "P4", 1.00, 0, 100.0)
        );

        Random rng = new Random(42L);
        for (int trial = 0; trial < 50; trial++) {
            List<TinkaManager.Candidate> winners = TinkaManager.pickWeightedWinnersWithoutReplacement(four, 3, rng);
            assertEquals(3, winners.size());
            Set<UUID> distinct = new HashSet<>();
            for (TinkaManager.Candidate w : winners) {
                assertTrue(distinct.add(w.uuid()), "Un mismo jugador no puede ganar dos bolillas");
            }
        }

        // Si solo hay 2 clasificados conectados, solo salen 2 bolillas (la 3ra queda en la bóveda)
        List<TinkaManager.Candidate> two = four.subList(0, 2);
        List<TinkaManager.Candidate> twoWinners = TinkaManager.pickWeightedWinnersWithoutReplacement(two, 3, rng);
        assertEquals(2, twoWinners.size());
        assertNotEquals(twoWinners.get(0).uuid(), twoWinners.get(1).uuid());
    }

    @Test
    void databasePersistsContributionsAndEnforcesTicketCap(@TempDir Path tmp) throws Exception {
        DatabaseManager db = new DatabaseManager(tmp.resolve("tinka.db").toFile(), Logger.getLogger("test"));
        db.init();
        try {
            UUID player = UUID.randomUUID();
            db.addTinkaContribution(player, "XxsaulgamerxX", 60.0);
            db.addTinkaContribution(player, "XxsaulgamerxX", 55.5);
            var entry = db.getTinkaEntry(player, "XxsaulgamerxX");
            assertEquals(115.5, entry.weeklyContrib(), 0.001);
            assertEquals(0, entry.extraTickets());

            assertTrue(db.incrementTinkaExtraTicket(player, "XxsaulgamerxX", 3));
            assertTrue(db.incrementTinkaExtraTicket(player, "XxsaulgamerxX", 3));
            assertTrue(db.incrementTinkaExtraTicket(player, "XxsaulgamerxX", 3));
            assertFalse(db.incrementTinkaExtraTicket(player, "XxsaulgamerxX", 3), "No debe superar el tope de 3 boletos");

            assertEquals(3, db.getTinkaEntry(player, "XxsaulgamerxX").extraTickets());

            db.clearTinkaEntries();
            assertEquals(0.0, db.getTinkaEntry(player, "XxsaulgamerxX").weeklyContrib(), 0.001);
            assertEquals(0, db.getTinkaEntry(player, "XxsaulgamerxX").extraTickets());
        } finally {
            db.close();
        }
    }
}
