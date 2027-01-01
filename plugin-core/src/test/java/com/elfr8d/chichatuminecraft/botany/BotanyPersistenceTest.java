package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Suite JUnit 5 de persistencia SQLite en @TempDir para {@link BotanyRepository}
 * (tablas {@code botany_crops} y {@code botany_player_state} en {@code ctm.db}).
 */
class BotanyPersistenceTest {

    @Test
    void cropsAndPlayerStatePersistAcrossDatabaseReopen(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("botany-test.db").toFile();
        Logger logger = Logger.getLogger("BotanyPersistenceTest");

        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();

        BotanyGenome geneticGenome = new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2),
            Map.of(BotanyEffect.LEAD_BODY, 1),
            1, 2, BotanyColorPalette.STEEL_BLUE, player1.toString(), "Cultivador1"
        );
        BotanyGenome wildGenome = new BotanyGenome(
            Map.of(BotanyEffect.FLOATY, 1),
            Map.of(BotanyEffect.PARANOIA, 1),
            0, 1, BotanyColorPalette.MINT_GREEN, null, ""
        );

        DatabaseManager db1 = new DatabaseManager(dbFile, logger);
        db1.init();
        try {
            BotanyRepository repo1 = new BotanyRepository(db1, logger);

            // Cultivo genético etapa 0 pendiente
            BotanyRepository.BotanyCropRecord geneticCrop = new BotanyRepository.BotanyCropRecord(
                "world", 100, 64, -200,
                player1.toString(), player1.toString(), false,
                geneticGenome.toJson(), 0, 1_000L, 5_000L
            );
            assertTrue(repo1.upsertCrop(geneticCrop));

            // Cultivo silvestre del mismo jugador (NO debe contar en countActiveGeneticCrops)
            BotanyRepository.BotanyCropRecord wildCrop = new BotanyRepository.BotanyCropRecord(
                "world", 102, 64, -200,
                "", player1.toString(), false,
                wildGenome.toJson(), 1, 1_000L, 10_000L
            );
            assertTrue(repo1.upsertCrop(wildCrop));

            // Cultivo corrupto plantado por player2
            BotanyRepository.BotanyCropRecord corruptedCrop = new BotanyRepository.BotanyCropRecord(
                "world", 110, 65, -210,
                player1.toString(), player2.toString(), true,
                geneticGenome.withWitheredCorruption().toJson(), 2, 1_000L, 4_000L
            );
            assertTrue(repo1.upsertCrop(corruptedCrop));

            assertEquals(1, repo1.countActiveGeneticCrops(player1));
            assertEquals(1, repo1.countActiveGeneticCrops(player2));

            List<BotanyRepository.BotanyCropRecord> dueAt5k = repo1.listDueCrops(5_000L);
            assertEquals(2, dueAt5k.size());
            assertEquals(110, dueAt5k.get(0).x());
            assertEquals(100, dueAt5k.get(1).x());

            // Avanzar cultivo genético a etapa madura (3)
            assertTrue(repo1.updateCropStage("world", 100, 64, -200, BotanyRepository.MATURE_STAGE, 0L));
            assertEquals(1, repo1.listMatureCrops().size());

            // Estado de consumo / bajón / tolerancia de jugador
            BotanyRepository.BotanyPlayerStateRecord state = new BotanyRepository.BotanyPlayerStateRecord(
                player1, 20_000L, 50_000L, 260_000L, "MEGA_FORTUNE:2", "LEAD_BODY:1"
            );
            assertTrue(repo1.upsertPlayerState(state));
        } finally {
            db1.close();
        }

        // Reabrir conexión SQLite y verificar integridad total
        DatabaseManager db2 = new DatabaseManager(dbFile, logger);
        db2.init();
        try {
            BotanyRepository repo2 = new BotanyRepository(db2, logger);

            Optional<BotanyRepository.BotanyCropRecord> foundCrop = repo2.findCrop("world", 100, 64, -200);
            assertTrue(foundCrop.isPresent());
            assertTrue(foundCrop.get().isMature());
            assertTrue(foundCrop.get().isGenetic());
            assertEquals(geneticGenome, BotanyGenome.fromJson(foundCrop.get().genomeJson()));

            Optional<BotanyRepository.BotanyCropRecord> foundCorrupted = repo2.findCrop("world", 110, 65, -210);
            assertTrue(foundCorrupted.isPresent());
            assertTrue(foundCorrupted.get().corrupted());

            Optional<BotanyRepository.BotanyPlayerStateRecord> foundState = repo2.findPlayerState(player1);
            assertTrue(foundState.isPresent());
            assertEquals(20_000L, foundState.get().activeUntil());
            assertEquals(50_000L, foundState.get().crashUntil());
            assertEquals(260_000L, foundState.get().toleranceUntil());
            assertEquals("MEGA_FORTUNE:2", foundState.get().activePayload());
            assertEquals("LEAD_BODY:1", foundState.get().crashPayload());

            assertTrue(repo2.deleteCrop("world", 100, 64, -200));
            assertEquals(0, repo2.countActiveGeneticCrops(player1));
            assertTrue(repo2.findCrop("world", 100, 64, -200).isEmpty());

            assertTrue(repo2.deletePlayerState(player1));
            assertTrue(repo2.findPlayerState(player1).isEmpty());
        } finally {
            db2.close();
        }
    }
}
