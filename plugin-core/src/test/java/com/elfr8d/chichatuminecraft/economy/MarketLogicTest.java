package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.db.MarketRepository;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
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

    // ------------------------------------------------------------------
    // Bloque 3A — Ventas privadas, visibilidad, edición de precio y retiro atómico
    // ------------------------------------------------------------------

    @Test
    void privateSaleAuthorizationAndVisibilityPureRules() {
        UUID seller = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();

        // Auto-venta privada rechazada
        assertTrue(MarketManager.isSelfTarget(seller, seller));
        assertFalse(MarketManager.isSelfTarget(seller, target));
        assertFalse(MarketManager.isSelfTarget(seller, null));

        // Orden pública (targetUuid == null): cualquiera menos el vendedor puede comprar
        assertTrue(MarketManager.canBuyOrder(target, seller, null));
        assertTrue(MarketManager.canBuyOrder(intruder, seller, null));
        assertFalse(MarketManager.canBuyOrder(seller, seller, null));

        // Orden privada: solo destinatario puede comprar; intruso y vendedor rechazados
        assertTrue(MarketManager.canBuyOrder(target, seller, target));
        assertFalse(MarketManager.canBuyOrder(intruder, seller, target));
        assertFalse(MarketManager.canBuyOrder(seller, seller, target));

        // Visibilidad en catálogo: públicas visibles a todos; privadas solo vendedor + destinatario
        assertTrue(MarketManager.isOrderVisibleTo(intruder, seller, null));
        assertTrue(MarketManager.isOrderVisibleTo(seller, seller, target));
        assertTrue(MarketManager.isOrderVisibleTo(target, seller, target));
        assertFalse(MarketManager.isOrderVisibleTo(intruder, seller, target));
        assertFalse(MarketManager.isOrderVisibleTo(null, seller, target));

        // Destacado "Oferta privada para ti": solo para el destinatario
        assertTrue(MarketManager.isPrivateOfferForViewer(target, target));
        assertFalse(MarketManager.isPrivateOfferForViewer(seller, target));
        assertFalse(MarketManager.isPrivateOfferForViewer(intruder, target));
        assertFalse(MarketManager.isPrivateOfferForViewer(target, null));
    }

    @Test
    void priceEditValidationPureRules() {
        double max = 1_500_000.0;

        assertFalse(MarketManager.isPriceValid(Double.NaN, max));
        assertFalse(MarketManager.isPriceValid(Double.POSITIVE_INFINITY, max));
        assertFalse(MarketManager.isPriceEditValid(0.0, 500.0, max));
        assertFalse(MarketManager.isPriceEditValid(1_500_000.01, 500.0, max));
        assertFalse(MarketManager.isPriceEditValid(500.0, 500.0, max));
        assertTrue(MarketManager.isPriceEditValid(0.01, 500.0, max));
        assertTrue(MarketManager.isPriceEditValid(1_500_000.0, 500.0, max));
    }

    @Test
    void privateSaleAtomicEnforcementInSqlite(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID seller = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();

        // Auto-venta privada rechazada en repositorio
        assertEquals(-1L, repo.insertSellOrder(seller, "Vendedor", "minecraft:diamond", "ORES",
            "BASE64", 1, 500.0, 0.08, System.currentTimeMillis() + 3_600_000L, seller, "Vendedor"));

        // Publicación privada válida
        long id = repo.insertSellOrder(seller, "Vendedor", "minecraft:diamond", "ORES",
            "BASE64", 2, 500.0, 0.08, System.currentTimeMillis() + 3_600_000L, target, "Destino");
        assertTrue(id > 0);
        var created = repo.getOrder(id).orElseThrow();
        assertTrue(created.isPrivate());
        assertEquals(target, created.targetUuid());
        assertEquals("Destino", created.targetName());

        // Intruso y vendedor rechazados en WHERE atómico
        assertFalse(repo.markSold(id, intruder, "Intruso"));
        assertFalse(repo.markSold(id, seller, "Vendedor"));
        assertEquals(MarketRepository.STATUS_ACTIVE, repo.getOrder(id).orElseThrow().status());

        // Destinatario autorizado gana la compra y un segundo intento falla
        assertTrue(repo.markSold(id, target, "Destino"));
        assertEquals(MarketRepository.STATUS_SOLD, repo.getOrder(id).orElseThrow().status());
        assertFalse(repo.markSold(id, target, "Destino"));
    }

    @Test
    void editSellPriceAtomicOnlyModifiesPriceAndTax(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID seller = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        long id = repo.insertSellOrder(seller, "Vendedor", "ctm:espada_muki", "CTM",
            "ORIG_B64", 1, 1_000.0, 0.08, System.currentTimeMillis() + 3_600_000L);
        assertTrue(id > 0);

        // Intruso no puede editar precio
        assertFalse(repo.updateSellPriceAtomic(id, intruder, 2_000.0, 0.08));
        // Precio inválido rechazado
        assertFalse(repo.updateSellPriceAtomic(id, seller, 0.0, 0.08));
        assertFalse(repo.updateSellPriceAtomic(id, seller, Double.NaN, 0.08));

        // Edición válida a umbral de lujo (30,000 S/ -> 12%)
        double newTax = MarketManager.computeTaxRate(30_000.0, 0.08, 0.12, 25_000.0);
        assertTrue(repo.updateSellPriceAtomic(id, seller, 30_000.0, newTax));
        var updated = repo.getOrder(id).orElseThrow();
        assertEquals(30_000.0, updated.unitPrice(), 0.001);
        assertEquals(0.12, updated.taxRate(), 0.0001);
        assertEquals(1, updated.qtyTotal());
        assertEquals("ctm:espada_muki", updated.itemId());
        assertEquals("ORIG_B64", updated.itemBytesB64());

        // Tras retirar, ya no se puede editar el precio
        assertTrue(repo.markCancelledBySeller(id, seller));
        assertFalse(repo.updateSellPriceAtomic(id, seller, 500.0, 0.08));
    }

    @Test
    void buyVsWithdrawBySellerConcurrencyAndIdempotency(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        long id = repo.insertSellOrder(seller, "Vendedor", "minecraft:diamond", "ORES",
            "BASE64", 4, 400.0, 0.08, System.currentTimeMillis() + 3_600_000L);
        assertTrue(id > 0);

        // Un tercero jamás puede retirar la publicación
        assertFalse(repo.markCancelledBySeller(id, intruder));
        assertEquals(MarketRepository.STATUS_ACTIVE, repo.getOrder(id).orElseThrow().status());

        // Carrera: compra vs retiro simultáneos -> exactamente uno gana rowsAffected == 1
        ExecutorService ex = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger(0);
        ex.submit(() -> {
            ready.countDown();
            await(go);
            if (repo.markSold(id, buyer, "Comprador")) wins.incrementAndGet();
        });
        ex.submit(() -> {
            ready.countDown();
            await(go);
            if (repo.markCancelledBySeller(id, seller)) wins.incrementAndGet();
        });
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        ex.shutdown();
        assertTrue(ex.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(1, wins.get(), "Retiro y compra simultáneos: solo uno puede ganar rowsAffected == 1");

        // Idempotencia de doble retiro concurrente
        long id2 = repo.insertSellOrder(seller, "Vendedor", "minecraft:emerald", "ORES",
            "BASE64_2", 2, 300.0, 0.08, System.currentTimeMillis() + 3_600_000L);
        ExecutorService ex2 = Executors.newFixedThreadPool(2);
        CountDownLatch ready2 = new CountDownLatch(2);
        CountDownLatch go2 = new CountDownLatch(1);
        AtomicInteger withdrawWins = new AtomicInteger(0);
        for (int i = 0; i < 2; i++) {
            ex2.submit(() -> {
                ready2.countDown();
                await(go2);
                if (repo.markCancelledBySeller(id2, seller)) withdrawWins.incrementAndGet();
            });
        }
        assertTrue(ready2.await(5, TimeUnit.SECONDS));
        go2.countDown();
        ex2.shutdown();
        assertTrue(ex2.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(1, withdrawWins.get(), "Doble retiro concurrente: solo uno puede ganar rowsAffected == 1");
    }

    @Test
    void legacyMarketOrdersSchemaMigratesIdempotently(@TempDir Path tmp) throws Exception {
        var dbFile = tmp.resolve("legacy-ctm.db").toFile();
        UUID seller = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        // Simula ctm.db previo sin columnas target_uuid ni target_name
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());
             Statement st = c.createStatement()) {
            st.execute("""
                CREATE TABLE market_orders (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    order_type TEXT NOT NULL,
                    status TEXT NOT NULL DEFAULT 'ACTIVE',
                    seller_uuid TEXT NOT NULL,
                    seller_name TEXT NOT NULL,
                    buyer_uuid TEXT NOT NULL DEFAULT '',
                    buyer_name TEXT NOT NULL DEFAULT '',
                    item_id TEXT NOT NULL,
                    category TEXT NOT NULL DEFAULT 'MISC',
                    item_bytes_b64 TEXT NOT NULL DEFAULT '',
                    qty_total INTEGER NOT NULL DEFAULT 1,
                    qty_remaining INTEGER NOT NULL DEFAULT 1,
                    unit_price REAL NOT NULL,
                    tax_rate REAL NOT NULL DEFAULT 0.08,
                    escrow_soles REAL NOT NULL DEFAULT 0.0,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL
                );
                """);
            st.execute("INSERT INTO market_orders(order_type, status, seller_uuid, seller_name, item_id, unit_price, created_at, expires_at) "
                + "VALUES('SELL', 'ACTIVE', '" + seller + "', 'LegacySeller', 'minecraft:diamond', 500.0, 1000, 9999999999999);");
        }

        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();
        // Segunda inicialización debe ser 100% idempotente
        db.close();
        db.init();

        Set<String> cols = new HashSet<>();
        try (Statement st = db.getConnection().createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(market_orders);")) {
            while (rs.next()) cols.add(rs.getString("name"));
        }
        assertTrue(cols.contains("target_uuid"));
        assertTrue(cols.contains("target_name"));

        MarketRepository repo = new MarketRepository(db, Logger.getLogger("test"));
        var legacy = repo.getOrder(1L).orElseThrow();
        assertFalse(legacy.isPrivate());
        assertNull(legacy.targetUuid());
        assertNull(legacy.targetName());

        // Verificar resolución de jugador conocido por nombre en DatabaseManager
        db.ensurePlayer(target, "JugadorPeru");
        var found = db.findPlayerByName("jugadorperu").orElseThrow();
        assertEquals(target, found.uuid());
        assertEquals("JugadorPeru", found.name());
        db.close();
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
