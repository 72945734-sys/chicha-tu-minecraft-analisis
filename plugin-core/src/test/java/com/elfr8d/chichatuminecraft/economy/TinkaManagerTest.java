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
        assertEquals(1.36, TinkaManager.computePlayerWeight(3, 0.12), 0.0001);

        // 100% single winner payout
        assertEquals(72_275.66, TinkaManager.computePrizePerWinner(72_275.66, 1.0, 100_000_000.0), 0.001);
    }

    @Test
    void urnAddsOneHouseTicketPerUniquePlayerOnWeek1AndZeroOnSiOSi() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        UUID u3 = UUID.randomUUID();
        List<DatabaseManager.TinkaTicketRecord> playerTickets = List.of(
            new DatabaseManager.TinkaTicketRecord(1, u1, "A", "creeper", 15, false, 1L),
            new DatabaseManager.TinkaTicketRecord(2, u1, "A", "warden", 7, true, 2L),
            new DatabaseManager.TinkaTicketRecord(3, u2, "B", "dragon", 22, false, 3L),
            new DatabaseManager.TinkaTicketRecord(4, u3, "C", "totem", 3, false, 4L)
        );
        assertEquals(3, TinkaManager.countUniquePlayers(playerTickets));
        assertFalse(TinkaManager.isSiOSiWeek(0, 1));
        assertTrue(TinkaManager.isSiOSiWeek(1, 1));

        Random rng = new Random(123L);
        List<TinkaManager.UrnTicket> week1 = TinkaManager.buildDrawUrn(playerTickets, false, rng);
        assertEquals(4 + 3, week1.size(), "Week 1 must add 1 house ticket per unique player (3)");
        long houseCountW1 = week1.stream().filter(TinkaManager.UrnTicket::isHouse).count();
        assertEquals(3, houseCountW1);

        Set<String> uniqueKeys = new HashSet<>();
        for (TinkaManager.UrnTicket t : week1) {
            assertTrue(uniqueKeys.add(TinkaManager.ticketKey(t.symbolId(), t.number())), "No duplicate symbol+number allowed in urn");
        }

        List<TinkaManager.UrnTicket> week2 = TinkaManager.buildDrawUrn(playerTickets, true, rng);
        assertEquals(4, week2.size(), "Week 2 Si o Si must have 0 house tickets");
        assertEquals(0, week2.stream().filter(TinkaManager.UrnTicket::isHouse).count());
        assertTrue(TinkaManager.pickWinningTicket(week2, rng).isPresent());
        assertFalse(TinkaManager.pickWinningTicket(week2, rng).get().isHouse());
    }

    @Test
    void databasePersistsTicketsUniquenessAndPendingClaimLifecycle(@TempDir Path tmp) throws Exception {
        DatabaseManager db = new DatabaseManager(tmp.resolve("tinka_v2.db").toFile(), Logger.getLogger("test"));
        db.init();
        try {
            UUID player = UUID.randomUUID();
            db.addTinkaContribution(player, "elfr8d", 120.0);
            assertEquals(120.0, db.getTinkaEntry(player, "elfr8d").weeklyContrib(), 0.001);

            assertTrue(db.insertTinkaTicket(player, "elfr8d", "creeper", 15, false));
            assertFalse(db.insertTinkaTicket(player, "elfr8d", "creeper", 15, true), "Duplicate symbol+number must fail");
            assertTrue(db.insertTinkaTicket(player, "elfr8d", "warden", 7, true));
            assertEquals(2, db.listTinkaTicketsForPlayer(player).size());
            assertEquals(2, db.listAllTinkaTickets().size());

            long now = 1_000_000L;
            long claimId = db.createTinkaPendingClaim(player, "elfr8d", "Cabeza de Creeper #15", "creeper", 15, 72275.66, now, now + 72 * 3600_000L);
            assertTrue(claimId > 0);
            assertEquals(1, db.listActiveTinkaPendingClaims().size());
            assertFalse(TinkaManager.isPendingClaimExpired(now + 1000L, now + 72 * 3600_000L));
            assertTrue(TinkaManager.isPendingClaimExpired(now + 72 * 3600_000L, now + 72 * 3600_000L));

            assertTrue(db.markTinkaClaimClaimed(claimId));
            assertFalse(db.markTinkaClaimExpired(claimId), "Already claimed cannot expire");
            assertTrue(db.listActiveTinkaPendingClaims().isEmpty());

            long expiredId = db.createTinkaPendingClaim(player, "elfr8d", "Huevo de Warden #07", "warden", 7, 15000.0, now, now + 10L);
            assertTrue(db.markTinkaClaimExpired(expiredId));
            assertFalse(db.markTinkaClaimClaimed(expiredId), "Already expired cannot be claimed");

            db.clearTinkaTickets();
            db.clearTinkaEntries();
            assertTrue(db.listAllTinkaTickets().isEmpty());
        } finally {
            db.close();
        }
    }
}
