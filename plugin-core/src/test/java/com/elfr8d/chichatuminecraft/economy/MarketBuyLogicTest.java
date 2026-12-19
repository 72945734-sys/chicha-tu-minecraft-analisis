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
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MarketBuyLogicTest {

    // ------------------------------------------------------------------
    // Pago proporcional y cierre exacto sin fuga de centavos
    // ------------------------------------------------------------------

    @Test
    void proportionalPaymentClosesWithoutCentLeak() {
        double unit = 10.0;
        // entrega parcial no final: qty * unit
        assertEquals(300.0, MarketManager.computeGrossForDelivery(30, 100, 1000.0, unit), 0.0001);
        // entrega final: exactamente el escrow restante
        assertEquals(700.0, MarketManager.computeGrossForDelivery(70, 70, 700.0, unit), 0.0001);

        // caso con centavos: 3 unidades a 3.33 = 9.99
        double g1 = MarketManager.computeGrossForDelivery(1, 3, 9.99, 3.33);
        double g2 = MarketManager.computeGrossForDelivery(1, 2, 9.99 - g1, 3.33);
        double g3 = MarketManager.computeGrossForDelivery(1, 1, 9.99 - g1 - g2, 3.33);
        assertEquals(9.99, g1 + g2 + g3, 0.0001, "La suma de brutos parciales debe cerrar exactamente el escrow");
    }

    // ------------------------------------------------------------------
    // Pureza de ítems (pura, sin RegistryAccess)
    // ------------------------------------------------------------------

    @Test
    void pristineValidation() {
        // clave incorrecta
        assertFalse(MarketManager.isPristineData("IRON_INGOT", null, "minecraft:diamond", false, false, 0, false));
        // limpio
        assertTrue(MarketManager.isPristineData("DIAMOND", null, "minecraft:diamond", false, false, 0, false));
        // dañado
        assertFalse(MarketManager.isPristineData("DIAMOND_PICKAXE", null, "minecraft:diamond_pickaxe", false, false, 5, false));
        // renombrado
        assertFalse(MarketManager.isPristineData("DIAMOND", null, "minecraft:diamond", false, true, 0, false));
        // encantado
        assertFalse(MarketManager.isPristineData("DIAMOND", null, "minecraft:diamond", true, false, 0, false));
        // shulker con contenido
        assertFalse(MarketManager.isPristineData("SHULKER_BOX", null, "minecraft:shulker_box", false, false, 0, true));
        // shulker vacía
        assertTrue(MarketManager.isPristineData("SHULKER_BOX", null, "minecraft:shulker_box", false, false, 0, false));
        // aire
        assertFalse(MarketManager.isPristineData("AIR", null, "minecraft:air", false, false, 0, false));
        // key matching vanilla
        assertTrue(MarketManager.keyMatchesName("DIAMOND", null, "minecraft:diamond"));
        assertFalse(MarketManager.keyMatchesName("IRON_INGOT", null, "minecraft:diamond"));
    }

    @Test
    void rareItemGating() {
        assertTrue(MarketManager.isRareItem("minecraft:netherite_ingot"));
        assertTrue(MarketManager.isRareItem("minecraft:elytra"));
        assertTrue(MarketManager.isRareItem("minecraft:totem_of_undying"));
        assertFalse(MarketManager.isRareItem("minecraft:diamond"));
        assertFalse(MarketManager.isRareItem("minecraft:oak_log"));
    }

    // ------------------------------------------------------------------
    // Auto-entrega y tope combinado (puros)
    // ------------------------------------------------------------------

    @Test
    void autoDeliveryAndCombinedLimit() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        // auto-entrega: el entregador no puede ser el comprador
        assertTrue(MarketManager.isAutoBuy(a, a));
        assertFalse(MarketManager.isAutoBuy(a, b));
        // tope combinado de órdenes por rango (SELL + BUY comparten el mismo límite)
        assertEquals(2, MarketManager.maxOrdersForRank(0, 2, 1));
        assertEquals(7, MarketManager.maxOrdersForRank(5, 2, 1));
    }

    // ------------------------------------------------------------------
    // Persistencia y concurrencia anti-dupe (SQLite)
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
        DatabaseManager db = new DatabaseManager(tmp.resolve("buy-" + UUID.randomUUID() + ".db").toFile(), Logger.getLogger("test"));
        db.init();
        openDbs.add(db);
        return new MarketRepository(db, Logger.getLogger("test"));
    }

    @Test
    void cancelAfterPartialDeliveryRefundsOnlyRemaining(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID buyer = UUID.randomUUID();
        long id = repo.insertBuyOrder(buyer, "Comprador", "minecraft:diamond", "ORES", 100, 10.0, 0.08,
            System.currentTimeMillis() + 3_600_000L);
        assertTrue(id > 0);

        // entrega parcial de 30 (bruto 300)
        var delivery = repo.applyPartialDeliveryAtomic(id, 30, 300.0);
        assertTrue(delivery.applied());
        assertFalse(delivery.completed());

        // cancelar: reembolsa solo lo restante (700), no el escrow original (1000)
        double refund = repo.cancelOrExpireBuyOrderAtomic(id, MarketRepository.STATUS_CANCELLED);
        assertEquals(700.0, refund, 0.0001);
    }

    @Test
    void concurrentDeliveriesNeverExceedQuantity(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID buyer = UUID.randomUUID();
        long id = repo.insertBuyOrder(buyer, "Comprador", "minecraft:cobblestone", "BLOCKS", 100, 5.0, 0.08,
            System.currentTimeMillis() + 3_600_000L);

        int threads = 2;
        ExecutorService ex = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger applied = new AtomicInteger(0);
        // cada hilo intenta entregar 70 (70+70 = 140 > 100): solo uno puede aplicar
        for (int i = 0; i < threads; i++) {
            ex.submit(() -> {
                ready.countDown();
                await(go);
                var r = repo.applyPartialDeliveryAtomic(id, 70, 350.0);
                if (r.applied()) applied.incrementAndGet();
            });
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        ex.shutdown();
        assertTrue(ex.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(1, applied.get(), "Solo una entrega puede aplicar sin exceder la cantidad");
        var order = repo.getOrder(id).orElseThrow();
        assertTrue(order.qtyRemaining() >= 0);
        assertTrue(order.escrowSoles() >= 0.0);
    }

    @Test
    void deliveryVsCancelInvariantHolds(@TempDir Path tmp) throws Exception {
        MarketRepository repo = newRepo(tmp);
        UUID buyer = UUID.randomUUID();
        long id = repo.insertBuyOrder(buyer, "Comprador", "minecraft:iron_ingot", "ORES", 100, 10.0, 0.08,
            System.currentTimeMillis() + 3_600_000L);

        ExecutorService ex = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicReference<Double> deliveredGross = new AtomicReference<>(0.0);
        AtomicReference<Double> refunded = new AtomicReference<>(0.0);

        ex.submit(() -> {
            ready.countDown();
            await(go);
            var r = repo.applyPartialDeliveryAtomic(id, 40, 400.0);
            if (r.applied()) deliveredGross.set(400.0);
        });
        ex.submit(() -> {
            ready.countDown();
            await(go);
            double refund = repo.cancelOrExpireBuyOrderAtomic(id, MarketRepository.STATUS_CANCELLED);
            if (refund >= 0) refunded.set(refund);
        });

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        ex.shutdown();
        assertTrue(ex.awaitTermination(10, TimeUnit.SECONDS));

        // Invariante: lo pagado en entregas + lo reembolsado == escrow inicial (1000)
        assertEquals(1000.0, deliveredGross.get() + refunded.get(), 0.0001,
            "pagado_en_entregas + reembolsado == escrow_inicial");
    }

    @Test
    void unifiedActiveOrderCounterSumsSellAndBuyAgainstRankLimits(@TempDir Path tmp) throws Exception {
        // Verifica alineación 1:1 con RankManager.TIERS (N1=3 .. N5=7, Viajero N0=2)
        assertEquals(2, MarketManager.maxOrdersForRank(0, 2, 1));
        for (RankManager.RankTier tier : RankManager.TIERS) {
            assertEquals(tier.marketOrders(), MarketManager.maxOrdersForRank(tier.level(), 2, 1),
                "El límite de órdenes de rango N" + tier.level() + " debe coincidir con RankManager.marketOrders");
        }

        MarketRepository repo = newRepo(tmp);
        UUID player = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        long exp = System.currentTimeMillis() + 3_600_000L;

        assertEquals(0, repo.countTotalActiveOrders(player));

        // 1 venta SELL + 2 encargos BUY del mismo jugador = 3 activas totales (tope N1 Chasqui/Hidalgo)
        long sell1 = repo.insertSellOrder(player, "Jugador", "minecraft:diamond", "ORES", "B64", 10, 100.0, 0.08, exp);
        long buy1 = repo.insertBuyOrder(player, "Jugador", "minecraft:iron_ingot", "ORES", 64, 10.0, 0.08, exp);
        long buy2 = repo.insertBuyOrder(player, "Jugador", "ctm:cobalt_ingot", "CTM", 16, 50.0, 0.08, exp);
        // Orden de otro jugador no suma
        repo.insertBuyOrder(other, "Otro", "minecraft:coal", "ORES", 64, 5.0, 0.08, exp);

        assertEquals(1, repo.countActiveOrders(player));
        assertEquals(2, repo.countActiveBuyOrders(player));
        assertEquals(3, repo.countTotalActiveOrders(player));

        // Al cancelar 1 encargo y completar el otro, solo queda 1 activa (la venta SELL)
        assertTrue(repo.cancelOrExpireBuyOrderAtomic(buy1, MarketRepository.STATUS_CANCELLED) >= 0);
        assertEquals(2, repo.countTotalActiveOrders(player));

        var done = repo.applyPartialDeliveryAtomic(buy2, 16, 800.0);
        assertTrue(done.applied() && done.completed());
        assertEquals(1, repo.countTotalActiveOrders(player));

        // Al vender la orden SELL, baja a 0
        assertTrue(repo.markSold(sell1, other, "Otro"));
        assertEquals(0, repo.countTotalActiveOrders(player));
    }

    @Test
    void buyCatalogFilterAndTabCompletionRespectBlacklistAndSpanishSearch() {
        List<MarketCatalogIndex.CatalogEntry> entries = List.of(
            new MarketCatalogIndex.CatalogEntry("minecraft:diamond", Material.DIAMOND, "ORES"),
            new MarketCatalogIndex.CatalogEntry("minecraft:enchanted_book", Material.ENCHANTED_BOOK, "MISC"),
            new MarketCatalogIndex.CatalogEntry("minecraft:potion", Material.POTION, "MISC"),
            new MarketCatalogIndex.CatalogEntry("ctm:cobalt_ingot", null, "CTM"),
            new MarketCatalogIndex.CatalogEntry("ctm:celular", null, "CTM"),
            new MarketCatalogIndex.CatalogEntry("minecraft:bread", Material.BREAD, "FOOD")
        );
        Set<String> liveBl = Set.of("minecraft:bread");

        // Filtra ambiguos (enchanted_book, potion), internos (ctm:celular) y liveBlacklist (bread)
        var buyable = MarketCatalogIndex.filterBuyable(entries, null, null, liveBl);
        assertEquals(2, buyable.size());
        assertEquals("minecraft:diamond", buyable.get(0).itemId());
        assertEquals("ctm:cobalt_ingot", buyable.get(1).itemId());

        // Búsqueda en español ("diamante" -> minecraft:diamond, "cobalto" -> ctm:cobalt_ingot)
        assertEquals(1, MarketCatalogIndex.filterBuyable(entries, null, "diamante", liveBl).size());
        assertEquals(1, MarketCatalogIndex.filterBuyable(entries, "CTM", "cobalto", liveBl).size());

        // Tab-completion y normalización para /mercado encargar
        assertEquals("minecraft:diamond", MarketManager.normalizeCatalogKey("diamond"));
        assertEquals("ctm:cobalt_ingot", MarketManager.normalizeCatalogKey("CTM:cobalt_ingot"));
        List<String> tab = MarketCatalogIndex.suggestBuyableIds(entries, "dia", liveBl, 10);
        assertEquals(List.of("minecraft:diamond"), tab);
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
