package com.elfr8d.chichatuminecraft.botany;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BotanyJointTest {

    @Test
    void validatesCraftingMatrixStrictlyRequiresOneVanillaPaperAndOneValidDriedWeedBud() {
        var paper = new BotanyJointManager.CraftSlotSnapshot("PAPER", null, false);
        var validDriedBud = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_BUD_DRIED_ID, true);
        var invalidDriedBud = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_BUD_DRIED_ID, false);
        var freshBud = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_BUD_ID, true);
        var seed = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_SEED_ID, true);
        var stick = new BotanyJointManager.CraftSlotSnapshot("STICK", null, false);

        assertTrue(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, validDriedBud)));
        assertTrue(BotanyJointManager.isValidJointCraftingMatrix(List.of(validDriedBud, paper)));

        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, freshBud)));
        assertTrue(BotanyJointManager.isFreshBudAttemptMatrix(List.of(paper, freshBud)));
        assertFalse(BotanyJointManager.isFreshBudAttemptMatrix(List.of(paper, validDriedBud)));

        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, paper)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(validDriedBud, validDriedBud)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, invalidDriedBud)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, seed)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, validDriedBud, stick)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(validDriedBud)));
    }

    @Test
    void dryingStandHelpersAndDriedBudMetadataWorkCleanly() {
        assertTrue(BotanyDryingManager.isFreshBudId(BotanyCropRules.WEED_BUD_ID));
        assertFalse(BotanyDryingManager.isFreshBudId(BotanyCropRules.WEED_BUD_DRIED_ID));
        assertTrue(BotanyDryingManager.isDriedBudId(BotanyCropRules.WEED_BUD_DRIED_ID));
        assertFalse(BotanyDryingManager.isDriedBudId(BotanyCropRules.WEED_BUD_ID));

        assertEquals(3, BotanyDryingManager.INPUT_SLOT);
        assertEquals(0, BotanyDryingManager.firstAvailableOutputSlot(new boolean[]{false, false, false}));
        assertEquals(1, BotanyDryingManager.firstAvailableOutputSlot(new boolean[]{true, false, false}));
        assertEquals(2, BotanyDryingManager.firstAvailableOutputSlot(new boolean[]{true, true, false}));
        assertEquals(-1, BotanyDryingManager.firstAvailableOutputSlot(new boolean[]{true, true, true}));

        assertEquals(400, BotanyDryingManager.computeVisualBrewingTimeTicks(300, 300));
        assertEquals(200, BotanyDryingManager.computeVisualBrewingTimeTicks(150, 300));
        assertEquals(0, BotanyDryingManager.computeVisualBrewingTimeTicks(0, 300));

        BotanyGenome genome = new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2),
            Map.of(BotanyEffect.CLASSIC_MUNCHIES, 1),
            0, 1, BotanyColorPalette.MINT_GREEN, "uuid-1", "Cultivador"
        );
        String driedTitle = BotanyMetadata.formatTitlePlain(genome, BotanyMetadata.BotanyItemKind.DRIED_BUD);
        assertTrue(driedTitle.contains("Cogollo Seco"), "Unexpected dried title: " + driedTitle);
        List<String> driedLore = BotanyMetadata.buildLoreBlockMm(genome, BotanyMetadata.BotanyItemKind.DRIED_BUD);
        assertTrue(driedLore.stream().anyMatch(l -> l.contains("Secado") && l.contains("Porro")));
    }

    @Test
    void jointPuffsProgressionAndVisualStagesWorkForThreeTakes() {
        assertEquals("full", BotanyMetadata.jointStageKey(3, 3));
        assertEquals("half", BotanyMetadata.jointStageKey(2, 3));
        assertEquals("stub", BotanyMetadata.jointStageKey(1, 3));

        assertEquals(2, BotanyMetadata.nextJointPuffsAfterConsume(3));
        assertEquals(1, BotanyMetadata.nextJointPuffsAfterConsume(2));
        assertEquals(0, BotanyMetadata.nextJointPuffsAfterConsume(1));
        assertEquals(0, BotanyMetadata.nextJointPuffsAfterConsume(0));

        BotanyGenome genome = new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2, BotanyEffect.XP_SURGE, 1),
            Map.of(BotanyEffect.CLASSIC_MUNCHIES, 1),
            1, 2, BotanyColorPalette.MINT_GREEN, "uuid-1", "Cultivador"
        );
        String title = BotanyMetadata.formatJointTitlePlain(genome, 2, 3);
        assertTrue(title.contains("Porro") && title.contains("(2/3)"), "Unexpected joint title: " + title);

        List<String> lore = BotanyMetadata.buildJointLoreBlockMm(genome, 2, 3);
        assertTrue(lore.stream().anyMatch(l -> l.contains("Caladas restantes") && l.contains("(2/3)")));
        assertTrue(lore.stream().anyMatch(l -> l.contains(BotanyEffect.MEGA_FORTUNE.displayName() + " II")));
        assertTrue(lore.stream().anyMatch(l -> l.contains(BotanyEffect.CLASSIC_MUNCHIES.displayName() + " I")));
    }
}
