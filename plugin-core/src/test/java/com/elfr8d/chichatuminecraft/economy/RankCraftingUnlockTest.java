package com.elfr8d.chichatuminecraft.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RankCraftingUnlockTest {

    @Test
    void portableCraftingTableRequiresAtLeastRankLevelTwo() {
        assertEquals(2, RankAccessRules.CRAFTING_TABLE_MIN_RANK);
        assertFalse(RankAccessRules.meetsRankLevel(0, RankAccessRules.CRAFTING_TABLE_MIN_RANK));
        assertFalse(RankAccessRules.meetsRankLevel(1, RankAccessRules.CRAFTING_TABLE_MIN_RANK));
        assertTrue(RankAccessRules.meetsRankLevel(2, RankAccessRules.CRAFTING_TABLE_MIN_RANK));
        assertTrue(RankAccessRules.meetsRankLevel(3, RankAccessRules.CRAFTING_TABLE_MIN_RANK));
        assertTrue(RankAccessRules.meetsRankLevel(5, RankAccessRules.CRAFTING_TABLE_MIN_RANK));
    }

    @Test
    void craftingUnlockRespectsDbRankOrLuckPermsPermission() {
        assertFalse(RankAccessRules.hasCraftingTableUnlock(0, false));
        assertFalse(RankAccessRules.hasCraftingTableUnlock(1, false));
        assertTrue(RankAccessRules.hasCraftingTableUnlock(2, false));
        assertTrue(RankAccessRules.hasCraftingTableUnlock(1, true));
        assertTrue(RankAccessRules.hasCraftingTableUnlock(0, true));
        assertEquals("ctm.rank.level.2", RankAccessRules.rankLevelPermissionNode(2));
    }
}
