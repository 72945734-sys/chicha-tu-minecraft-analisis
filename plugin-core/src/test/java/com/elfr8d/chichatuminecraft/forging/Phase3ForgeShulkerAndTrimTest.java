package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository.ExpandedShulkerRecord;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository.PlacedShulkerRecord;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath.ArmorSlotKind;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath.EvolutionRequirement;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath.TrimRarityTier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class Phase3ForgeShulkerAndTrimTest {

    @Test
    void expandedShulkerTiersPaginationAntiNestingAndSqliteWork(@TempDir Path tmp) throws Exception {
        assertEquals(1, ExpandedShulkerMath.tierForCustomId("ctm:expanded_shulker_t1"));
        assertEquals(2, ExpandedShulkerMath.tierForCustomId("ctm:expanded_shulker_t2"));
        assertEquals(3, ExpandedShulkerMath.tierForCustomId("ctm:expanded_shulker_t3"));
        assertEquals(0, ExpandedShulkerMath.tierForCustomId("ctm:iridium_chestplate"));

        assertEquals(36, ExpandedShulkerMath.capacityForTier(1));
        assertEquals(54, ExpandedShulkerMath.capacityForTier(2));
        assertEquals(81, ExpandedShulkerMath.capacityForTier(3));

        // Paginación T3: Pág 0 -> 0..44, Pág 1 -> 45..80, bloqueados 36..44 en Pág 1, barra nav 45..53
        assertEquals(0, ExpandedShulkerMath.toGlobalSlotIndex(3, 0, 0));
        assertEquals(44, ExpandedShulkerMath.toGlobalSlotIndex(3, 0, 44));
        assertEquals(-1, ExpandedShulkerMath.toGlobalSlotIndex(3, 0, 45));
        assertEquals(45, ExpandedShulkerMath.toGlobalSlotIndex(3, 1, 0));
        assertEquals(80, ExpandedShulkerMath.toGlobalSlotIndex(3, 1, 35));
        assertEquals(-1, ExpandedShulkerMath.toGlobalSlotIndex(3, 1, 36));
        assertEquals(-1, ExpandedShulkerMath.toGlobalSlotIndex(3, 1, 53));

        // Anti-anidación de Shulkers vanilla y expandidas
        assertTrue(ExpandedShulkerMath.isDisallowedNestedItem("SHULKER_BOX", null));
        assertTrue(ExpandedShulkerMath.isDisallowedNestedItem("PURPLE_SHULKER_BOX", null));
        assertTrue(ExpandedShulkerMath.isDisallowedNestedItem("PAPER", "ctm:expanded_shulker_t1"));
        assertFalse(ExpandedShulkerMath.isDisallowedNestedItem("DIAMOND", null));
        assertFalse(ExpandedShulkerMath.isDisallowedNestedItem("PAPER", "ctm:pase_minero"));

        // Serialización dispersa y upgrade de Tier en SQLite sin pérdida de datos
        List<String> slots = ExpandedShulkerMath.createEmptySlots(36);
        slots.set(0, "DIAMOND_B64==");
        slots.set(35, "IRIDIUM_B64==");
        String encoded = ExpandedShulkerMath.encodeContents(slots, 36);
        assertEquals(2, ExpandedShulkerMath.countOccupiedSlots(slots));

        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("test"));
        try {
            ExpandedShulkerRepository repo = new ExpandedShulkerRepository(db, Logger.getLogger("test"));
            assertTrue(repo.upsert(new ExpandedShulkerRecord("uuid-shulk-1", 1, "owner-1", encoded, 2, 1000L)));
            assertTrue(repo.upgradeTier("uuid-shulk-1", 3, 2000L));

            ExpandedShulkerRecord upgraded = repo.find("uuid-shulk-1").orElseThrow();
            assertEquals(3, upgraded.tier());
            assertEquals(2, upgraded.itemCount());

            List<String> expandedTo81 = ExpandedShulkerMath.decodeContents(upgraded.slotsData(), 81);
            assertEquals(81, expandedTo81.size());
            assertEquals("DIAMOND_B64==", expandedTo81.get(0));
            assertEquals("IRIDIUM_B64==", expandedTo81.get(35));
            assertEquals("", expandedTo81.get(80));
        } finally {
            db.close();
        }
    }

    @Test
    void placedShulkerHelpersDropRulesAndUniqueAntiDupeWork(@TempDir Path tmp) throws Exception {
        // Helpers puros de bloque colocable
        assertEquals("ctm:expanded_shulker_t1", ExpandedShulkerMath.customIdForTier(1));
        assertEquals("ctm:expanded_shulker_t2", ExpandedShulkerMath.customIdForTier(2));
        assertEquals("ctm:expanded_shulker_t3", ExpandedShulkerMath.customIdForTier(3));
        assertNull(ExpandedShulkerMath.customIdForTier(0));
        assertTrue(ExpandedShulkerMath.isShulkerBlockId("ctm:expanded_shulker_t1"));
        assertTrue(ExpandedShulkerMath.isShulkerBlockId("ctm:expanded_shulker_t3"));
        assertFalse(ExpandedShulkerMath.isShulkerBlockId("ctm:titanium_ore"));

        // Regla de drop Survival vs Creativo (idéntica a Shulker Box vanilla)
        assertTrue(ExpandedShulkerMath.shouldDropOnBreak(false, 0));
        assertTrue(ExpandedShulkerMath.shouldDropOnBreak(false, 12));
        assertFalse(ExpandedShulkerMath.shouldDropOnBreak(true, 0));
        assertTrue(ExpandedShulkerMath.shouldDropOnBreak(true, 1));

        // Deduplicación de rotura entre BlockBreakEvent y CustomBlockBreakEvent
        assertFalse(ExpandedShulkerMath.isDuplicateBreak(null, 1000L));
        assertTrue(ExpandedShulkerMath.isDuplicateBreak(1000L, 1000L));
        assertTrue(ExpandedShulkerMath.isDuplicateBreak(1000L, 1100L));
        assertTrue(ExpandedShulkerMath.isDuplicateBreak(1000L, 1499L));
        assertFalse(ExpandedShulkerMath.isDuplicateBreak(1000L, 1500L));
        assertFalse(ExpandedShulkerMath.isDuplicateBreak(1000L, 2000L));

        // Persistencia SQLite y bloqueo anti-dupe UNIQUE por shulker_uuid
        DatabaseManager db = new DatabaseManager(tmp.resolve("placed.db").toFile(), Logger.getLogger("test"));
        try {
            ExpandedShulkerRepository repo = new ExpandedShulkerRepository(db, Logger.getLogger("test"));
            assertTrue(repo.upsert(new ExpandedShulkerRecord("uuid-placed-1", 2, "owner-1", "0|ITEM==", 1, 1000L)));

            PlacedShulkerRecord first = new PlacedShulkerRecord("world", 10, 64, -20, "uuid-placed-1", 2, "owner-1", 1100L);
            assertTrue(repo.savePlaced(first));
            assertEquals(first, repo.findPlacedAt("world", 10, 64, -20).orElseThrow());
            assertEquals(first, repo.findPlacedByUuid("uuid-placed-1").orElseThrow());
            assertEquals(1, repo.loadAllPlaced().size());

            // Intentar colocar el mismo UUID en otra coordenada debe fallar (UNIQUE)
            PlacedShulkerRecord dupe = new PlacedShulkerRecord("world", 11, 64, -20, "uuid-placed-1", 2, "owner-1", 1200L);
            assertFalse(repo.savePlaced(dupe));
            assertTrue(repo.findPlacedAt("world", 11, 64, -20).isEmpty());

            // Al picar el bloque se elimina su posición pero NO su contenido en expanded_shulkers
            assertTrue(repo.deletePlacedAt("world", 10, 64, -20));
            assertTrue(repo.findPlacedAt("world", 10, 64, -20).isEmpty());
            assertTrue(repo.findPlacedByUuid("uuid-placed-1").isEmpty());
            ExpandedShulkerRecord preserved = repo.find("uuid-placed-1").orElseThrow();
            assertEquals(1, preserved.itemCount());
            assertEquals("0|ITEM==", preserved.slotsData());

            // Volver a colocarla en la nueva coordenada tras picarla debe funcionar
            assertTrue(repo.savePlaced(dupe));
            assertEquals(dupe, repo.findPlacedAt("world", 11, 64, -20).orElseThrow());
        } finally {
            db.close();
        }
    }

    @Test
    void armorTrimEvolutionScalingCapSlotMatchingAndSmithingGuardWork() {
        // Clasificación de rareza de Trims y Resistencia Mágica por pieza
        assertEquals(TrimRarityTier.COMMON, ArmorTrimEvolutionMath.classifyPattern("minecraft:coast"));
        assertEquals(TrimRarityTier.RARE, ArmorTrimEvolutionMath.classifyPattern("tide"));
        assertEquals(TrimRarityTier.EPIC, ArmorTrimEvolutionMath.classifyPattern("minecraft:silence"));
        assertEquals(TrimRarityTier.EPIC, ArmorTrimEvolutionMath.classifyPattern("ward"));

        assertEquals(0.03, ArmorTrimEvolutionMath.computePieceMagicResistance("coast", 1), 1e-6);
        assertEquals(0.05, ArmorTrimEvolutionMath.computePieceMagicResistance("coast", 2), 1e-6);
        assertEquals(0.08, ArmorTrimEvolutionMath.computePieceMagicResistance("tide", 2), 1e-6);
        assertEquals(0.12, ArmorTrimEvolutionMath.computePieceMagicResistance("silence", 2), 1e-6);

        // 4 piezas Épicas Nivel II -> 4 * 12% = 48% exacto (y techo duro en 48%)
        assertEquals(0.48, ArmorTrimEvolutionMath.computeTotalMagicResistance(List.of(0.12, 0.12, 0.12, 0.12)), 1e-6);
        assertEquals(0.48, ArmorTrimEvolutionMath.computeTotalMagicResistance(List.of(0.15, 0.15, 0.15, 0.15)), 1e-6);

        // Requisitos progresivos I -> II -> null (en máximo)
        EvolutionRequirement req1 = ArmorTrimEvolutionMath.requirementForNextLevel(TrimRarityTier.EPIC, 0);
        assertNotNull(req1);
        assertEquals(1, req1.targetEvoLevel());
        assertEquals(6, req1.minBlacksmithLevel());
        EvolutionRequirement req2 = ArmorTrimEvolutionMath.requirementForNextLevel(TrimRarityTier.EPIC, 1);
        assertNotNull(req2);
        assertEquals(2, req2.targetEvoLevel());
        assertEquals(9, req2.minBlacksmithLevel());
        assertNull(ArmorTrimEvolutionMath.requirementForNextLevel(TrimRarityTier.EPIC, 2));

        // Slot matching para traspaso Netherite -> Custom (incl. Pecheras Aladas)
        assertEquals(ArmorSlotKind.CHESTPLATE, ArmorSlotKind.classify("NETHERITE_CHESTPLATE", null));
        assertEquals(ArmorSlotKind.CHESTPLATE, ArmorSlotKind.classify("NETHERITE_CHESTPLATE", "ctm:iridium_elytra_chestplate"));
        assertEquals(ArmorSlotKind.HELMET, ArmorSlotKind.classify("PAPER", "ctm:iridium_helmet"));

        // Smithing Table guard: bloquea forjar equipo nuevo en mesa vanilla, pero PERMITE aplicar trims a armadura ya forjada
        assertTrue(ForgeCraftGuardListener.shouldBlockSmithingResult(null, "ctm:iridium_chestplate"));
        assertTrue(ForgeCraftGuardListener.shouldBlockSmithingResult("ctm:tungsten_chestplate", "ctm:iridium_chestplate"));
        assertFalse(ForgeCraftGuardListener.shouldBlockSmithingResult("ctm:iridium_chestplate", "ctm:iridium_chestplate"));
        assertFalse(ForgeCraftGuardListener.shouldBlockSmithingResult("ctm:iridium_elytra_chestplate", "ctm:iridium_elytra_chestplate"));
    }

    @Test
    void phase3WingedChestplatesAndShulkerRecipesAreRegisteredInForgeCatalog() {
        for (String id : List.of(
            "forge_expanded_shulker_t1",
            "forge_expanded_shulker_t2",
            "forge_expanded_shulker_t3",
            "forge_netherite_elytra_chestplate",
            "forge_tungsten_elytra_chestplate",
            "forge_cobalt_elytra_chestplate",
            "forge_iridium_elytra_chestplate",
            "forge_iridium_dark_elytra_chestplate"
        )) {
            assertTrue(ForgeRecipeCatalog.findById(id).isPresent(), "Missing recipe: " + id);
        }
        ForgeRecipe darkWinged = ForgeRecipeCatalog.findById("forge_iridium_dark_elytra_chestplate").orElseThrow();
        assertTrue(darkWinged.isCustomUpgrade());
        assertFalse(darkWinged.isStyleConversion());
        assertEquals("ctm:iridium_dark_chestplate", darkWinged.baseCustomId());
        assertEquals(45000.0, darkWinged.costSoles(), 1e-6);
        assertEquals(9, darkWinged.minBlacksmithLevel());
        assertFalse(darkWinged.hasCatalyst());

        for (String wingedCustomId : List.of(
            "forge_tungsten_elytra_chestplate",
            "forge_cobalt_elytra_chestplate",
            "forge_iridium_elytra_chestplate",
            "forge_iridium_dark_elytra_chestplate"
        )) {
            ForgeRecipe r = ForgeRecipeCatalog.findById(wingedCustomId).orElseThrow();
            assertTrue(r.isCustomUpgrade(), wingedCustomId + " must be a direct custom upgrade");
            assertFalse(r.isStyleConversion(), wingedCustomId + " must not be a style conversion");
            assertFalse(r.hasCatalyst(), wingedCustomId + " must not allow catalyst re-roll");
        }
    }
}
