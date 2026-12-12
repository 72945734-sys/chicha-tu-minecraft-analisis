package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.db.MarketRepository;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MarketLogicTest {

    // ------------------------------------------------------------------
    // Impuestos
    // ------------------------------------------------------------------

    @Test
    void taxRatesAndSellerDiscount() {
        // 8% por debajo del umbral de lujo (25,000)
        assertEquals(0.08, MarketManager.computeTaxRate(24_999.99, 0.08, 0.12, 25_000.0), 0.0001);
        // 12% exacto en el umbral y por encima
        assertEquals(0.12, MarketManager.computeTaxRate(25_000.0, 0.08, 0.12, 25_000.0), 0.0001);
        assertEquals(0.12, MarketManager.computeTaxRate(1_000_000.0, 0.08, 0.12, 25_000.0), 0.0001);

        // Descuento al vendedor: neto = total * (1 - tax)
        assertEquals(920.0, MarketManager.computeNetToSeller(1_000.0, 0.08), 0.001);
        assertEquals(22_000.0, MarketManager.computeNetToSeller(25_000.0, 0.12), 0.001);
    }

    // ------------------------------------------------------------------
    // Límites de precio y tope de órdenes por rango
    // ------------------------------------------------------------------

    @Test
    void priceBounds() {
        assertFalse(MarketManager.isPriceValid(0.0, 1_500_000.0));
        assertFalse(MarketManager.isPriceValid(0.004, 1_500_000.0)); // se redondea a 0.00
        assertFalse(MarketManager.isPriceValid(-10.0, 1_500_000.0));
        assertTrue(MarketManager.isPriceValid(0.01, 1_500_000.0));
        assertTrue(MarketManager.isPriceValid(10.0, 1_500_000.0));
        assertTrue(MarketManager.isPriceValid(1_500_000.0, 1_500_000.0));
        assertFalse(MarketManager.isPriceValid(1_500_000.01, 1_500_000.0));
    }

    @Test
    void orderLimitByRank() {
        // base 2 + 1 por rango: Viajero(0)=2, N1=3 ... N5=7
        assertEquals(2, MarketManager.maxOrdersForRank(0, 2, 1));
        assertEquals(3, MarketManager.maxOrdersForRank(1, 2, 1));
        assertEquals(4, MarketManager.maxOrdersForRank(2, 2, 1));
        assertEquals(7, MarketManager.maxOrdersForRank(5, 2, 1));
    }

    // ------------------------------------------------------------------
    // Auto-compra
    // ------------------------------------------------------------------

    @Test
    void autoBuyIsBlocked() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertTrue(MarketManager.isAutoBuy(a, a));
        assertFalse(MarketManager.isAutoBuy(a, b));
    }

    // ------------------------------------------------------------------
    // Blacklist de 4 capas y búsqueda
    // ------------------------------------------------------------------

    @Test
    void blacklistLayers() {
        // Capa 1 — técnico
        assertFalse(MarketCatalogIndex.isAllowedForSell("minecraft:air", Material.AIR, Set.of()));
        // Capa 2 — creativo / inobtenible
        assertFalse(MarketCatalogIndex.isAllowedForSell("minecraft:bedrock", Material.BEDROCK, Set.of()));
        assertFalse(MarketCatalogIndex.isAllowedForSell("minecraft:spawner", Material.SPAWNER, Set.of()));
        // Capa 3 — interno ctm
        assertFalse(MarketCatalogIndex.isAllowedForSell("ctm:celular", Material.PAPER, Set.of()));
        assertFalse(MarketCatalogIndex.isAllowedForSell("ctm:icon_confirm", Material.PAPER, Set.of()));
        // Capa 4 — lista negra viva
        assertFalse(MarketCatalogIndex.isAllowedForSell("minecraft:diamond", Material.DIAMOND, Set.of("minecraft:diamond")));
        // Permitido en SELL
        assertTrue(MarketCatalogIndex.isAllowedForSell("minecraft:diamond", Material.DIAMOND, Set.of()));
        // Ítem ambiguo: permitido en SELL, excluido en BUY
        assertTrue(MarketCatalogIndex.isAllowedForSell("minecraft:enchanted_book", Material.ENCHANTED_BOOK, Set.of()));
        assertFalse(MarketCatalogIndex.isAllowedForBuy("minecraft:enchanted_book", Material.ENCHANTED_BOOK, Set.of()));
    }

    @Test
    void searchFiltersById() {
        List<MarketCatalogIndex.CatalogEntry> entries = List.of(
            new MarketCatalogIndex.CatalogEntry("minecraft:diamond", Material.DIAMOND, "ORES"),
            new MarketCatalogIndex.CatalogEntry("minecraft:diamond_sword", Material.DIAMOND_SWORD, "GEAR"),
            new MarketCatalogIndex.CatalogEntry("minecraft:iron_ingot", Material.IRON_INGOT, "ORES")
        );
        List<MarketCatalogIndex.CatalogEntry> hits = MarketCatalogIndex.search(entries, "diamond", 10);
        assertEquals(2, hits.size());
        assertEquals("minecraft:diamond", hits.get(0).itemId());
        assertEquals(0, MarketCatalogIndex.search(entries, "zzz_no_existe", 10).size());
    }

    // ------------------------------------------------------------------
    // Concurrencia / anti-dupe en SQLite
    // ------------------------------------------------------------------

    private final List<DatabaseManager> openDbs = new ArrayList<>();

    @AfterEach
    void closeDatabases() {
        for (DatabaseManager db : openDbs) {
            db.close();
        }
        openDbs.clear();
    }

    private MarketRepository newRepo(Path tmp) throws Exception {
        DatabaseManager db = new DatabaseManager(tmp.resolve("market-" + UUID.randomUUID() + ".db").toFile(), Logger.getLogger("test"));
        db.init();
        openDbs.add(db);
        return new MarketRepository(db, Logger.getLogger("test"));
    }

    @Test
    void twoBuyersCompetingExactlyOneWins(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID seller = UUID.randomUUID();
        long id = repo.insertSellOrder(seller, "Vendedor", "minecraft:diamond", "ORES",
            "BASE64", 1, 500.0, 0.08, System.currentTimeMillis() + 3_600_000L);
        assertTrue(id > 0);

        int threads = 2;
        ExecutorService ex = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger(0);
        for (int i = 0; i < threads; i++) {
            final int n = i;
            ex.submit(() -> {
                ready.countDown();
                await(go);
                if (repo.markSold(id, UUID.randomUUID(), "Comprador" + n)) wins.incrementAndGet();
            });
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        ex.shutdown();
        assertTrue(ex.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(1, wins.get(), "Exactamente un comprador debe ganar la orden");
    }

    @Test
    void buyVsCancelExactlyOneWins(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID seller = UUID.randomUUID();
        long id = repo.insertSellOrder(seller, "Vendedor", "minecraft:iron_ingot", "ORES",
            "BASE64", 64, 10.0, 0.08, System.currentTimeMillis() + 3_600_000L);
        assertTrue(id > 0);

        ExecutorService ex = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger(0);
        ex.submit(() -> {
            ready.countDown();
            await(go);
            if (repo.markSold(id, UUID.randomUUID(), "Comprador")) wins.incrementAndGet();
        });
        ex.submit(() -> {
            ready.countDown();
            await(go);
            if (repo.markCancelled(id)) wins.incrementAndGet();
        });
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        ex.shutdown();
        assertTrue(ex.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(1, wins.get(), "Compra y cancelación simultáneas: solo una debe ganar");
    }

    @Test
    void sellOrderStoresFixedLotTotalAndRejectsNonFinitePrices(@TempDir Path tmp) throws Exception {
        assertFalse(MarketManager.isPriceValid(Double.NaN, 1_500_000.0));
        assertFalse(MarketManager.isPriceValid(Double.POSITIVE_INFINITY, 1_500_000.0));
        assertFalse(MarketManager.isPriceValid(-250.0, 1_500_000.0));

        MarketRepository repo = newRepo(tmp);
        long id = repo.insertSellOrder(UUID.randomUUID(), "XxsaulgamerxX", "minecraft:iron_ingot", "ORES",
            "BASE64", 64, 250.0, 0.08, System.currentTimeMillis() + 3_600_000L);
        var loaded = repo.getOrder(id).orElseThrow();
        assertEquals(64, loaded.qtyTotal());
        assertEquals(64, loaded.qtyRemaining());
        assertEquals(250.0, loaded.unitPrice(), 0.001);
        assertEquals(230.0, MarketManager.computeNetToSeller(loaded.unitPrice(), loaded.taxRate()), 0.001);
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
