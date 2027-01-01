package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.db.OrbitalDisplayRepository;
import com.elfr8d.chichatuminecraft.db.OrbitalDisplayRepository.OrbitalDisplayRecord;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitPlane;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitPreset;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitRadius;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitSpeed;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.SlotConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalDisplayTest {

    @Test
    void orbitPlanesPreserveRadiusAndSupportCombined3DPlanes() {
        double r = 0.88;
        for (OrbitPlane plane : List.of(OrbitPlane.VERTICAL_EW, OrbitPlane.VERTICAL_NS, OrbitPlane.DIAGONAL_A, OrbitPlane.DIAGONAL_B)) {
            for (int step = 0; step < 16; step++) {
                double theta = (Math.PI * 2.0 * step) / 16.0;
                double[] off = OrbitalDisplayMath.computeOffset(plane, r, theta, 0.0);
                double norm = Math.sqrt(off[0] * off[0] + off[1] * off[1] + off[2] * off[2]);
                assertEquals(r, norm, 1e-6, "3D radius invariant failed for " + plane);
            }
        }
        // Horizontal con bob=0 mantiene distancia exacta r en XZ y dy=0
        double[] horiz = OrbitalDisplayMath.computeOffset(OrbitPlane.HORIZONTAL, r, Math.PI / 3.0, 0.0);
        assertEquals(0.0, horiz[1], 1e-9);
        assertEquals(r, Math.hypot(horiz[0], horiz[2]), 1e-6);

        // Diagonal A y Diagonal B tienen componentes Y opuestas (cruce en X)
        double[] diagA = OrbitalDisplayMath.computeOffset(OrbitPlane.DIAGONAL_A, 1.0, Math.PI / 2.0, 0.0);
        double[] diagB = OrbitalDisplayMath.computeOffset(OrbitPlane.DIAGONAL_B, 1.0, Math.PI / 2.0, 0.0);
        assertEquals(-diagA[1], diagB[1], 1e-6);
        assertEquals(diagA[2], diagB[2], 1e-6);
    }

    @Test
    void groupPhaseOffsetsDistributeItemsPerPlaneAndCodecRoundTrips() {
        List<SlotConfig> mixed = List.of(
            new SlotConfig("AAA=", OrbitPlane.HORIZONTAL, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW),
            new SlotConfig("BBB=", OrbitPlane.DIAGONAL_A, OrbitRadius.WIDE, OrbitSpeed.FAST_CW),
            new SlotConfig("CCC=", OrbitPlane.HORIZONTAL, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW),
            SlotConfig.emptyDefault(),
            new SlotConfig("DDD=", OrbitPlane.HORIZONTAL, OrbitRadius.STANDARD, OrbitSpeed.NORMAL_CW),
            new SlotConfig("EEE=", OrbitPlane.DIAGONAL_A, OrbitRadius.WIDE, OrbitSpeed.FAST_CW)
        );

        // Los 3 horizontales quedan a 0, 120° y 240°
        assertEquals(0.0, OrbitalDisplayMath.computeGroupPhaseOffset(0, mixed), 1e-6);
        assertEquals(2.0 * Math.PI / 3.0, OrbitalDisplayMath.computeGroupPhaseOffset(2, mixed), 1e-6);
        assertEquals(4.0 * Math.PI / 3.0, OrbitalDisplayMath.computeGroupPhaseOffset(4, mixed), 1e-6);

        // Los 2 diagonales quedan a 0 y 180°
        assertEquals(0.0, OrbitalDisplayMath.computeGroupPhaseOffset(1, mixed), 1e-6);
        assertEquals(Math.PI, OrbitalDisplayMath.computeGroupPhaseOffset(5, mixed), 1e-6);

        String encoded = OrbitalDisplayMath.encodeSlots(mixed);
        List<SlotConfig> decoded = OrbitalDisplayMath.decodeSlots(encoded);
        assertEquals(mixed, decoded);

        // Presets conservan los items y reconfiguran planos
        List<SlotConfig> atom = OrbitalDisplayMath.applyPreset(mixed, OrbitPreset.ATOM_CROSS);
        assertEquals("AAA=", atom.get(0).itemBase64());
        assertEquals(OrbitPlane.DIAGONAL_A, atom.get(0).plane());
        assertEquals(OrbitPlane.DIAGONAL_B, atom.get(1).plane());
    }

    @Test
    void rankLimitsAntiNestingAndSqlitePersistenceWork(@TempDir Path tmp) throws Exception {
        assertEquals(4, OrbitalDisplayMath.maxDisplaysForRank(0));
        assertEquals(7, OrbitalDisplayMath.maxDisplaysForRank(3));
        assertEquals(9, OrbitalDisplayMath.maxDisplaysForRank(5));

        assertTrue(OrbitalDisplayMath.isDisallowedMaterialName("SHULKER_BOX"));
        assertTrue(OrbitalDisplayMath.isDisallowedMaterialName("CYAN_SHULKER_BOX"));
        assertTrue(OrbitalDisplayMath.isDisallowedMaterialName("AIR"));
        assertFalse(OrbitalDisplayMath.isDisallowedMaterialName("NETHERITE_PICKAXE"));
        assertFalse(OrbitalDisplayMath.isDisallowedMaterialName("DIAMOND_SWORD"));

        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("test"));
        try {
            OrbitalDisplayRepository repo = new OrbitalDisplayRepository(db, Logger.getLogger("test"));
            UUID owner = UUID.randomUUID();
            String encoded = OrbitalDisplayMath.encodeSlots(List.of(
                new SlotConfig("ITEM1==", OrbitPlane.VERTICAL_EW, OrbitRadius.COMPACT, OrbitSpeed.SLOW_CCW)
            ));
            OrbitalDisplayRecord rec = new OrbitalDisplayRecord("world", 100, 70, -40, owner, "ElFr8d", encoded, 123456L);
            assertTrue(repo.upsert(rec));
            assertEquals(1, repo.countByOwner(owner));

            OrbitalDisplayRecord loaded = repo.find("world", 100, 70, -40).orElseThrow();
            assertEquals(owner, loaded.ownerUuid());
            assertEquals("ElFr8d", loaded.ownerName());
            List<SlotConfig> slots = OrbitalDisplayMath.decodeSlots(loaded.slotsData());
            assertEquals("ITEM1==", slots.get(0).itemBase64());
            assertEquals(OrbitPlane.VERTICAL_EW, slots.get(0).plane());
            assertEquals(OrbitRadius.COMPACT, slots.get(0).radius());
            assertEquals(OrbitSpeed.SLOW_CCW, slots.get(0).speed());

            assertTrue(repo.delete("world", 100, 70, -40));
            assertEquals(0, repo.countByOwner(owner));
            assertTrue(repo.listAll().isEmpty());
        } finally {
            db.close();
        }
    }
}
