package com.elfr8d.chichatuminecraft.botany;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BotanyJointTest {

    @Test
    void validatesCraftingMatrixStrictlyRequiresOneVanillaPaperAndOneValidWeedBud() {
        var paper = new BotanyJointManager.CraftSlotSnapshot("PAPER", null, false);
        var validBud = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_BUD_ID, true);
        var invalidBud = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_BUD_ID, false);
        var seed = new BotanyJointManager.CraftSlotSnapshot("PAPER", BotanyCropRules.WEED_SEED_ID, true);
        var stick = new BotanyJointManager.CraftSlotSnapshot("STICK", null, false);

        assertTrue(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, validBud)));
        assertTrue(BotanyJointManager.isValidJointCraftingMatrix(List.of(validBud, paper)));

        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, paper)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(validBud, validBud)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, invalidBud)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, seed)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(paper, validBud, stick)));
        assertFalse(BotanyJointManager.isValidJointCraftingMatrix(List.of(validBud)));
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
