package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ShopBlock3BTest {

    private static final long DAY_MS = 24L * 3_600_000L;

    @Test
    void recoveryMoves25PercentOfGapTowardBaseAndRespectsBounds() {
        // From 40% floor toward 100% base: gap = 0.60, +25% = 0.55
        double c1 = ShopManager.recoverValueStep(0.40, 1.0, 0.25, 0.40, 1.0);
        assertEquals(0.55, c1, 1e-6);

        // Cycle 2: 0.55 + (1.0 - 0.55) * 0.25 = 0.6625
        double c2 = ShopManager.recoverValueStep(c1, 1.0, 0.25, 0.40, 1.0);
        assertEquals(0.6625, c2, 1e-6);

        // Cycle 3: 0.6625 + (1.0 - 0.6625) * 0.25 = 0.746875
        double c3 = ShopManager.recoverValueStep(c2, 1.0, 0.25, 0.40, 1.0);
        assertEquals(0.746875, c3, 1e-6);

        // Multi-cycle helper matches step-by-step exact formula
        assertEquals(c3, ShopManager.recoverValueCycles(0.40, 1.0, 0.25, 0.40, 1.0, 3), 1e-6);

        // Long convergence snaps cleanly to base without exceeding ceiling
        double converged = ShopManager.recoverValueCycles(0.40, 1.0, 0.25, 0.40, 1.0, 40, 50);
        assertEquals(1.0, converged, 1e-6);

        // Clamps out-of-range inputs cleanly to [floor, ceiling]
        double clampedLow = ShopManager.recoverValueStep(0.10, 1.0, 0.25, 0.40, 1.0);
        assertEquals(0.55, clampedLow, 1e-6);
        double clampedHigh = ShopManager.recoverValueStep(1.50, 1.0, 0.25, 0.40, 1.0);
        assertEquals(1.0, clampedHigh, 1e-6);
    }

    @Test
    void pendingRecoveryCyclesAndTimestampAdvanceSurviveDowntime() {
        long t0 = 1_700_000_000_000L;

        // Less than 24h -> 0 cycles
        assertEquals(0, ShopManager.computePendingRecoveryCycles(t0, t0 + DAY_MS - 1, DAY_MS, 30));

        // 75 hours offline -> 3 full cycles, timestamp advances by exact 72h (preserves cadence)
        long t75h = t0 + (3 * DAY_MS) + (3 * 3_600_000L);
        int cycles3 = ShopManager.computePendingRecoveryCycles(t0, t75h, DAY_MS, 30);
        assertEquals(3, cycles3);
        assertEquals(t0 + (3 * DAY_MS), ShopManager.advanceRecoveryTimestamp(t0, t75h, DAY_MS, cycles3, 30));

        // 90 days offline -> capped at maxCycles=30 and timestamp snaps to nowMs
        long t90d = t0 + (90 * DAY_MS);
        int capped = ShopManager.computePendingRecoveryCycles(t0, t90d, DAY_MS, 30);
        assertEquals(30, capped);
        assertEquals(t90d, ShopManager.advanceRecoveryTimestamp(t0, t90d, DAY_MS, capped, 30));
    }

    @Test
    void saleAndSqliteRecoveryPersistPerPlayerAcrossServerRestart(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("shop_recovery.db").toFile();
        Logger logger = Logger.getLogger("test");
        long t0 = 1_750_000_000_000L;
        java.util.UUID playerA = java.util.UUID.randomUUID();
        java.util.UUID playerB = java.util.UUID.randomUUID();

        // 1. Server session 1: initialize recovery clock & playerA oversells copper down to 0.40 floor
        DatabaseManager db1 = new DatabaseManager(dbFile, logger);
        db1.init();
        assertEquals(0, ShopManager.applyPendingRecovery(db1, t0, 0.25, 0.40, 1.0, DAY_MS, 30));

        ShopManager.DynamicSaleResult sale = ShopManager.applySaleToDynamicState(1.0, 0, 5000, 320, 0.05, 0.40, 1.0);
        assertEquals(0.40, sale.newMultiplier(), 1e-6);
        assertEquals(0, sale.newPendingItems());
        db1.upsertPlayerDynamicPriceState(playerA, "COPPER_INGOT", sale.newMultiplier(), sale.newPendingItems(), t0);

        // Isolation check: playerB must remain completely unaffected (no row -> 100%)
        assertTrue(db1.getPlayerDynamicPriceState(playerB, "COPPER_INGOT").isEmpty());
        db1.close();

        // 2. Server restarts 50 hours later (2 full 24h cycles elapsed)
        DatabaseManager db2 = new DatabaseManager(dbFile, logger);
        db2.init();
        long t50h = t0 + (2 * DAY_MS) + (2 * 3_600_000L);
        int applied = ShopManager.applyPendingRecovery(db2, t50h, 0.25, 0.40, 1.0, DAY_MS, 30);
        assertEquals(2, applied);

        var recovered = db2.getPlayerDynamicPriceState(playerA, "COPPER_INGOT").orElseThrow();
        assertEquals(0.6625, recovered.multiplier(), 1e-4);
        assertEquals(0, recovered.pendingItems());
        assertTrue(db2.getPlayerDynamicPriceState(playerB, "COPPER_INGOT").isEmpty());

        // Calling again 1 hour later should not re-apply recovery
        assertEquals(0, ShopManager.applyPendingRecovery(db2, t50h + 3_600_000L, 0.25, 0.40, 1.0, DAY_MS, 30));
        db2.close();
    }

    @Test
    void constructionCatalogIsBuyOnlyArchitecturalAndExcludesRedstoneAndFarms() {
        List<ShopManager.ShopEntry> catalog = ShopManager.CONSTRUCTION;
        assertFalse(catalog.isEmpty());

        Set<String> ids = catalog.stream().map(ShopManager.ShopEntry::itemId).collect(Collectors.toSet());

        // Must include core architectural families
        assertTrue(ids.stream().anyMatch(id -> id.contains("concrete")), "Missing concretes");
        assertTrue(ids.stream().anyMatch(id -> id.contains("terracotta")), "Missing terracottas");
        assertTrue(ids.contains("minecraft:stone_bricks"), "Missing stone bricks");
        assertTrue(ids.contains("minecraft:deepslate_bricks"), "Missing deepslate bricks");
        assertTrue(ids.contains("minecraft:mud_bricks"), "Missing mud bricks");
        assertTrue(ids.contains("minecraft:nether_bricks"), "Missing nether bricks");
        assertTrue(ids.stream().anyMatch(id -> id.contains("quartz")), "Missing quartz");
        assertTrue(ids.contains("minecraft:calcite"), "Missing calcite");
        assertTrue(ids.stream().anyMatch(id -> id.contains("tuff")), "Missing tuff");
        assertTrue(ids.stream().anyMatch(id -> id.contains("glass")), "Missing glass");
        assertTrue(ids.stream().anyMatch(id -> id.endsWith("_log")), "Missing logs");
        assertTrue(ids.stream().anyMatch(id -> id.endsWith("_planks")), "Missing planks");

        for (ShopManager.ShopEntry entry : catalog) {
            assertEquals(ShopManager.Branch.CONSTRUCCION, entry.branch());
            assertTrue(entry.unitAmount() > 0);
            assertTrue(entry.priceSoles() > 0.0);
            assertTrue(ShopManager.isAllowedConstructionItem(entry.itemId()),
                "Forbidden item found in construction catalog: " + entry.itemId());
            assertFalse(ShopManager.isSellableItemId(entry.itemId(), ShopManager.SELLABLES),
                "Construction item must not be sellable in /vender (arbitrage risk): " + entry.itemId());
        }

        // Strict exclusion of redstone, automation, and farm items
        List<String> forbidden = List.of(
            "minecraft:redstone", "minecraft:redstone_block", "minecraft:redstone_torch",
            "minecraft:hopper", "minecraft:piston", "minecraft:sticky_piston",
            "minecraft:observer", "minecraft:dispenser", "minecraft:dropper",
            "minecraft:repeater", "minecraft:comparator", "minecraft:crafter",
            "minecraft:slime_block", "minecraft:honey_block", "minecraft:powered_rail",
            "minecraft:minecart", "minecraft:lever", "minecraft:oak_pressure_plate", "minecraft:stone_button"
        );
        for (String bad : forbidden) {
            assertFalse(ShopManager.isAllowedConstructionItem(bad), "Should reject forbidden item: " + bad);
        }

        // Verify live resource economy.yml loads cleanly with zero invalid/arbitrage entries
        File realEco = new File("src/main/resources/economy.yml");
        assertTrue(realEco.exists(), "src/main/resources/economy.yml should exist");
        EconomyConfig parsed = new EconomyConfig(realEco, new YamlConfiguration(), Logger.getLogger("test"));
        assertEquals(catalog.size(), parsed.construction().size());
        for (ShopManager.ShopEntry entry : parsed.construction()) {
            assertTrue(ShopManager.isAllowedConstructionItem(entry.itemId()));
            assertFalse(ShopManager.isSellableItemId(entry.itemId(), parsed.sellables()));
        }
    }
}
