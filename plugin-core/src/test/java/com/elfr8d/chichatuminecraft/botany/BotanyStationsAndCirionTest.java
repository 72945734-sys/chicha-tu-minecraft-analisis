package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.BotanyRepository.CirionTorchRecord;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.world.CirionTorchManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BotanyStationsAndCirionTest {

    @Test
    void composterAcceptsBotanyItemsAndCompletesAtFive() {
        assertTrue(BotanyStationManager.isCompostableBotanyItemId(BotanyCropRules.WEED_SEED_ID));
        assertTrue(BotanyStationManager.isCompostableBotanyItemId(BotanyCropRules.WEED_BUD_ID));
        assertTrue(BotanyStationManager.isCompostableBotanyItemId(BotanyCropRules.WEED_BUD_DRIED_ID));
        assertFalse(BotanyStationManager.isCompostableBotanyItemId(BotanyCropRules.AMETHYST_BONEMEAL_ID));
        assertFalse(BotanyStationManager.isCompostableBotanyItemId(BotanyCropRules.WEED_JOINT_ID));

        assertEquals(new BotanyStationManager.ComposterStepResult(1, false), BotanyStationManager.computeNextComposterStep(0, 5));
        assertEquals(new BotanyStationManager.ComposterStepResult(2, false), BotanyStationManager.computeNextComposterStep(1, 5));
        assertEquals(new BotanyStationManager.ComposterStepResult(3, false), BotanyStationManager.computeNextComposterStep(2, 5));
        assertEquals(new BotanyStationManager.ComposterStepResult(4, false), BotanyStationManager.computeNextComposterStep(3, 5));
        assertEquals(new BotanyStationManager.ComposterStepResult(0, true), BotanyStationManager.computeNextComposterStep(4, 5));
    }

    @Test
    void cirionComputes5x5GridCovering3x3ChunksWithNoDarkSpotsAndPersistsInSqlite(@TempDir Path tmp) throws Exception {
        // Chunk negativo en X: blockX = -1 -> chunkMinX = -16, 3x3 X in [-32, 16)
        // Chunk positivo en Z: blockZ = 17 -> chunkMinZ = 16, 3x3 Z in [0, 48)
        List<int[]> pts = CirionTorchManager.computeChunkLightGridOffsets(-1, 64, 17);
        assertEquals(25, pts.size());
        for (int[] p : pts) {
            assertTrue(p[0] >= -32 && p[0] < 16, "X must stay inside 3x3 chunks [-32,16): " + p[0]);
            assertTrue(p[2] >= 0 && p[2] < 48, "Z must stay inside 3x3 chunks [0,48): " + p[2]);
            assertEquals(65, p[1]);
        }

        // Verificar que todas las 2,304 columnas (48x48) quedan a distancia Manhattan <= 10 de algun foco
        // (luz nivel 15 - 10 = >= 5 en todo el plano, >= 4 en el suelo)
        int worstManhattan = 0;
        for (int x = -32; x < 16; x++) {
            for (int z = 0; z < 48; z++) {
                int best = Integer.MAX_VALUE;
                for (int[] p : pts) {
                    int dist = Math.abs(x - p[0]) + Math.abs(z - p[2]);
                    if (dist < best) best = dist;
                }
                if (best > worstManhattan) worstManhattan = best;
            }
        }
        assertTrue(worstManhattan <= 10, "Worst Manhattan distance in 3x3 chunks should be <= 10, got " + worstManhattan);

        String csv = CirionTorchManager.encodeLightCoords(pts);
        List<int[]> decoded = CirionTorchManager.decodeLightCoords(csv);
        assertEquals(25, decoded.size());
        assertArrayEquals(pts.get(0), decoded.get(0));
        assertArrayEquals(pts.get(24), decoded.get(24));

        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("test"));
        try {
            BotanyRepository repo = new BotanyRepository(db, Logger.getLogger("test"));
            assertTrue(repo.upsertCirion(new CirionTorchRecord("world", -1, 64, 17, csv)));
            var loaded = repo.findCirion("world", -1, 64, 17).orElseThrow();
            assertEquals(csv, loaded.lightsCsv());
            assertEquals(1, repo.listAllCirions().size());
            assertTrue(repo.deleteCirion("world", -1, 64, 17));
            assertTrue(repo.listAllCirions().isEmpty());
        } finally {
            db.close();
        }
    }

    @Test
    void cirionEnforcesOnePerChunkAndProtectsOverlappingLightsOnBreak() {
        Map<String, String> byChunk = new HashMap<>();
        String pos1 = CirionTorchManager.posKey("world", 4, 64, 4);
        byChunk.put(CirionTorchManager.chunkKeyFromBlock("world", 4, 4), pos1);

        // Mismo chunk, distinta posicion -> bloqueado
        assertTrue(CirionTorchManager.isChunkOccupiedByOtherCirion(byChunk, "world", 12, 70, 9));
        // Misma exacta posicion -> permitido (re-registro)
        assertFalse(CirionTorchManager.isChunkOccupiedByOtherCirion(byChunk, "world", 4, 64, 4));
        // Chunk vecino -> permitido (sin limite global por jugador)
        assertFalse(CirionTorchManager.isChunkOccupiedByOtherCirion(byChunk, "world", 20, 64, 4));

        // Ref-counting de luces compartidas entre 2 ciriones vecinos
        Map<String, Integer> refs = new HashMap<>();
        List<int[]> lightsA = List.of(new int[]{10, 65, 10}, new int[]{20, 65, 10});
        List<int[]> lightsB = List.of(new int[]{20, 65, 10}, new int[]{30, 65, 10});
        CirionTorchManager.addLightRefs(refs, "world", lightsA);
        CirionTorchManager.addLightRefs(refs, "world", lightsB);

        // Al romper A, (20,65,10) sigue protegido por B; solo (10,65,10) se libera
        List<int[]> removedA = CirionTorchManager.releaseLightRefsAndCollectUnreferenced(refs, "world", lightsA);
        assertEquals(1, removedA.size());
        assertArrayEquals(new int[]{10, 65, 10}, removedA.get(0));

        // Al romper B, ahora si se liberan (20,65,10) y (30,65,10)
        List<int[]> removedB = CirionTorchManager.releaseLightRefsAndCollectUnreferenced(refs, "world", lightsB);
        assertEquals(2, removedB.size());
        assertTrue(refs.isEmpty());
    }
}
