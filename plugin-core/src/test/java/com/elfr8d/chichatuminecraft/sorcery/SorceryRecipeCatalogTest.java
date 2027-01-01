package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SorceryRecipeCatalogTest {

    @Test
    void containsAllBaseRunesForT1T2T3AndImbuingWithPositiveCosts() {
        assertEquals(32, RuneType.values().length);
        assertEquals(32, SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.RUNES_T1).size());
        assertEquals(32, SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.RUNES_T2).size());
        assertEquals(32, SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.RUNES_T3).size());
        assertFalse(SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.REAGENTS).isEmpty());
        assertFalse(SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.POTIONS).isEmpty());
        assertFalse(SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.GEAR).isEmpty());
        assertFalse(SorceryRecipeCatalog.byCategory(SorceryRecipeCatalog.RecipeCategory.IMBUING).isEmpty());
        assertEquals(7, SorceryRecipeCatalog.RecipeCategory.values().length);

        for (var r : SorceryRecipeCatalog.all()) {
            assertTrue(r.resultAmount() >= 1, r.id());
            assertTrue(r.solesCost() >= 0.0, r.id());
            assertFalse(r.ingredients().isEmpty(), r.id());
            assertTrue(r.minSorcererLevel() >= 1 && r.minSorcererLevel() <= 10, r.id());
            for (var ing : r.ingredients()) {
                assertTrue(ing.amount() >= 1, r.id() + ":" + ing.itemId());
                if (r.resultId().equals(ing.itemId())) {
                    assertTrue(ing.requiredRuneTier() > 0 && ing.requiredRuneTier() < r.resultRuneTier(),
                        "Tier cycle detected in " + r.id());
                }
            }
        }
    }
}
