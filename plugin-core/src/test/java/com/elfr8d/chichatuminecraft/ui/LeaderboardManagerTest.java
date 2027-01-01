package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ui.LeaderboardManager.SavedBoardLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LeaderboardManagerTest {

    @Test
    void categoriesContainExpectedBoards() {
        assertEquals(List.of("soles", "jefes", "jobs"), LeaderboardManager.CATEGORIES);
    }

    @Test
    void parseAndSerializeRoundTripPositiveAndNegativeCoords() {
        SavedBoardLocation pos = SavedBoardLocation.parse("world,12.50,64.00,-33.75");
        assertNotNull(pos);
        assertEquals("world", pos.worldName());
        assertEquals(12.5, pos.x(), 1e-6);
        assertEquals(64.0, pos.y(), 1e-6);
        assertEquals(-33.75, pos.z(), 1e-6);
        assertEquals("world,12.50,64.00,-33.75", pos.serialize());

        SavedBoardLocation trimmed = SavedBoardLocation.parse(" world_nether , -0.5 , 70.25 , 16.0 ");
        assertNotNull(trimmed);
        assertEquals("world_nether", trimmed.worldName());
        assertEquals(-0.5, trimmed.x(), 1e-6);
        assertEquals(70.25, trimmed.y(), 1e-6);
        assertEquals(16.0, trimmed.z(), 1e-6);
    }

    @Test
    void parseRejectsInvalidInputs() {
        assertNull(SavedBoardLocation.parse(null));
        assertNull(SavedBoardLocation.parse(""));
        assertNull(SavedBoardLocation.parse("   "));
        assertNull(SavedBoardLocation.parse("world,10,64"));
        assertNull(SavedBoardLocation.parse(",10,64,20"));
        assertNull(SavedBoardLocation.parse("world,abc,64,20"));
        assertNull(SavedBoardLocation.parse("world,NaN,64,20"));
        assertNull(SavedBoardLocation.parse("world,Infinity,64,20"));
        assertNull(SavedBoardLocation.parse("world,10,-Infinity,20"));
    }

    @Test
    void chunkCoordinatesUseFloorSemanticsForNegatives() {
        SavedBoardLocation zeroNeg = new SavedBoardLocation("world", -0.5, 64.0, -16.0);
        assertEquals(-1, zeroNeg.chunkX());
        assertEquals(-1, zeroNeg.chunkZ());

        SavedBoardLocation negBoundary = new SavedBoardLocation("world", -16.1, 64.0, 15.99);
        assertEquals(-2, negBoundary.chunkX());
        assertEquals(0, negBoundary.chunkZ());

        SavedBoardLocation posBoundary = new SavedBoardLocation("world", 16.0, 64.0, 31.9);
        assertEquals(1, posBoundary.chunkX());
        assertEquals(1, posBoundary.chunkZ());
    }

    @Test
    void isInChunkMatchesWorldAndChunkOnly() {
        SavedBoardLocation loc = new SavedBoardLocation("world", -0.5, 64.0, 16.2);
        assertTrue(loc.isInChunk("world", -1, 1));
        assertFalse(loc.isInChunk("world_nether", -1, 1));
        assertFalse(loc.isInChunk("world", 0, 1));
        assertFalse(loc.isInChunk("world", -1, 0));
        assertFalse(loc.isInChunk(null, -1, 1));
    }

    @Test
    void personalRangeChecksDistanceAndWorld() {
        SavedBoardLocation loc = new SavedBoardLocation("world", 10.0, 64.0, 20.0);
        assertTrue(loc.isWithinPersonalRange("world", 10.0, 64.0, 20.0));
        assertTrue(loc.isWithinPersonalRange("world", 90.0, 64.0, 20.0)); // exact boundary (80m)
        assertFalse(loc.isWithinPersonalRange("world", 90.01, 64.0, 20.0));
        assertFalse(loc.isWithinPersonalRange("world_nether", 10.0, 64.0, 20.0));
        assertFalse(loc.isWithinPersonalRange(null, 10.0, 64.0, 20.0));
    }
}
