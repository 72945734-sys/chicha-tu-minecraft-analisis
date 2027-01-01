package com.elfr8d.chichatuminecraft.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PeruvianFaunaBlockTest {

    @Test
    void allSevenSpeciesMatchTheirExactVanillaBiomes() {
        assertTrue(PeruvianFaunaSpecies.PUMA_ANDINO.matchesBiome("minecraft:windswept_hills"));
        assertTrue(PeruvianFaunaSpecies.PUMA_ANDINO.matchesBiome("taiga"));
        assertTrue(PeruvianFaunaSpecies.PUMA_ANDINO.matchesBiome("grove"));
        assertFalse(PeruvianFaunaSpecies.PUMA_ANDINO.matchesBiome("minecraft:desert"));

        assertTrue(PeruvianFaunaSpecies.GALLITO_ROCAS.matchesBiome("jungle"));
        assertTrue(PeruvianFaunaSpecies.GALLITO_ROCAS.matchesBiome("minecraft:bamboo_jungle"));
        assertTrue(PeruvianFaunaSpecies.GALLITO_ROCAS.matchesBiome("lush_caves"));
        assertFalse(PeruvianFaunaSpecies.GALLITO_ROCAS.matchesBiome("plains"));

        assertTrue(PeruvianFaunaSpecies.OTORONGO.matchesBiome("jungle"));
        assertTrue(PeruvianFaunaSpecies.OTORONGO.matchesBiome("sparse_jungle"));
        assertFalse(PeruvianFaunaSpecies.OTORONGO.matchesBiome("snowy_plains"));

        assertTrue(PeruvianFaunaSpecies.DELFIN_ROSADO.matchesBiome("river"));
        assertTrue(PeruvianFaunaSpecies.DELFIN_ROSADO.matchesBiome("mangrove_swamp"));
        assertFalse(PeruvianFaunaSpecies.DELFIN_ROSADO.matchesBiome("ocean"));

        assertTrue(PeruvianFaunaSpecies.ANACONDA.matchesBiome("mangrove_swamp"));
        assertTrue(PeruvianFaunaSpecies.ANACONDA.matchesBiome("swamp"));
        assertTrue(PeruvianFaunaSpecies.ANACONDA.matchesBiome("jungle"));
        assertFalse(PeruvianFaunaSpecies.ANACONDA.matchesBiome("taiga"));

        assertTrue(PeruvianFaunaSpecies.PINGUINO_HUMBOLDT.matchesBiome("stony_shore"));
        assertTrue(PeruvianFaunaSpecies.PINGUINO_HUMBOLDT.matchesBiome("beach"));
        assertFalse(PeruvianFaunaSpecies.PINGUINO_HUMBOLDT.matchesBiome("desert"));

        assertTrue(PeruvianFaunaSpecies.LOBO_MARINO.matchesBiome("stony_shore"));
        assertTrue(PeruvianFaunaSpecies.LOBO_MARINO.matchesBiome("beach"));
        assertTrue(PeruvianFaunaSpecies.LOBO_MARINO.matchesBiome("ocean"));
        assertFalse(PeruvianFaunaSpecies.LOBO_MARINO.matchesBiome("forest"));

        assertEquals(PeruvianFaunaSpecies.OTORONGO, PeruvianFaunaSpecies.byId("OTORONGO"));
        assertNull(PeruvianFaunaSpecies.byId("inexistente"));
    }

    @Test
    void pumaAggroAndNightTimeLogic() {
        assertFalse(PeruvianFaunaManager.isNightTime(0L));
        assertFalse(PeruvianFaunaManager.isNightTime(6000L));
        assertFalse(PeruvianFaunaManager.isNightTime(12999L));
        assertTrue(PeruvianFaunaManager.isNightTime(13000L));
        assertTrue(PeruvianFaunaManager.isNightTime(18000L));
        assertTrue(PeruvianFaunaManager.isNightTime(22999L));
        assertFalse(PeruvianFaunaManager.isNightTime(23000L));
        assertTrue(PeruvianFaunaManager.isNightTime(24000L + 15000L));

        assertFalse(PeruvianFaunaManager.shouldPumaAggroPlayer(6000L, false));
        assertTrue(PeruvianFaunaManager.shouldPumaAggroPlayer(6000L, true));
        assertTrue(PeruvianFaunaManager.shouldPumaAggroPlayer(18000L, false));
    }

    @Test
    void otorongoAmbushDamageAddsBonusOnlyWhenReady() {
        assertEquals(9.5, PeruvianFaunaManager.computeOtorongoAmbushDamage(9.5, false), 1e-6);
        assertEquals(14.0, PeruvianFaunaManager.computeOtorongoAmbushDamage(9.5, true), 1e-6);
    }

    @Test
    void selectSpeciesForBiomeReachesAllSevenSpeciesInConfiguredBiomes() {
        assertEquals(PeruvianFaunaSpecies.PUMA_ANDINO,
            PeruvianFaunaManager.selectSpeciesForBiome("windswept_hills", false, false, false, 0.01));
        assertEquals(PeruvianFaunaSpecies.OTORONGO,
            PeruvianFaunaManager.selectSpeciesForBiome("jungle", false, true, false, 0.02));
        assertEquals(PeruvianFaunaSpecies.GALLITO_ROCAS,
            PeruvianFaunaManager.selectSpeciesForBiome("jungle", false, true, false, 0.08));
        assertEquals(PeruvianFaunaSpecies.GALLITO_ROCAS,
            PeruvianFaunaManager.selectSpeciesForBiome("lush_caves", false, false, false, 0.02));
        assertEquals(PeruvianFaunaSpecies.ANACONDA,
            PeruvianFaunaManager.selectSpeciesForBiome("jungle", true, true, false, 0.02));
        assertEquals(PeruvianFaunaSpecies.ANACONDA,
            PeruvianFaunaManager.selectSpeciesForBiome("swamp", true, true, false, 0.02));
        assertEquals(PeruvianFaunaSpecies.DELFIN_ROSADO,
            PeruvianFaunaManager.selectSpeciesForBiome("river", true, true, true, 0.10));
        assertNull(
            PeruvianFaunaManager.selectSpeciesForBiome("river", true, false, true, 0.10));
        assertEquals(PeruvianFaunaSpecies.DELFIN_ROSADO,
            PeruvianFaunaManager.selectSpeciesForBiome("mangrove_swamp", true, true, true, 0.05));
        assertEquals(PeruvianFaunaSpecies.ANACONDA,
            PeruvianFaunaManager.selectSpeciesForBiome("mangrove_swamp", true, true, true, 0.18));
        assertEquals(PeruvianFaunaSpecies.PINGUINO_HUMBOLDT,
            PeruvianFaunaManager.selectSpeciesForBiome("stony_shore", true, false, false, 0.05));
        assertEquals(PeruvianFaunaSpecies.LOBO_MARINO,
            PeruvianFaunaManager.selectSpeciesForBiome("beach", true, false, false, 0.14));
        assertEquals(PeruvianFaunaSpecies.LOBO_MARINO,
            PeruvianFaunaManager.selectSpeciesForBiome("ocean", true, false, true, 0.03));
        assertNull(
            PeruvianFaunaManager.selectSpeciesForBiome("desert", false, false, false, 0.0));
    }

    @Test
    void surfaceSpawnGuardPreventsUndergroundBeachOrJungleSpawnsExceptGallito() {
        assertFalse(PeruvianFaunaManager.isValidSurfaceSpawn(null, 70, 15));
        assertTrue(PeruvianFaunaManager.isValidSurfaceSpawn(PeruvianFaunaSpecies.GALLITO_ROCAS, 12, 0));
        assertTrue(PeruvianFaunaManager.isValidSurfaceSpawn(PeruvianFaunaSpecies.LOBO_MARINO, 63, 15));
        assertFalse(PeruvianFaunaManager.isValidSurfaceSpawn(PeruvianFaunaSpecies.LOBO_MARINO, -17, 0));
        assertFalse(PeruvianFaunaManager.isValidSurfaceSpawn(PeruvianFaunaSpecies.PINGUINO_HUMBOLDT, 34, 0));
        assertFalse(PeruvianFaunaManager.isValidSurfaceSpawn(PeruvianFaunaSpecies.PINGUINO_HUMBOLDT, 63, 0));
        assertFalse(PeruvianFaunaManager.isValidSurfaceSpawn(PeruvianFaunaSpecies.DELFIN_ROSADO, 40, 10));
    }
}
