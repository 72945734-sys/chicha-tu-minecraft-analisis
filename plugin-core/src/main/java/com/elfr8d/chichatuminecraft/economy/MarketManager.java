package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.MarketRepository;
import com.elfr8d.chichatuminecraft.db.MarketRepository.MarketOrder;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lógica de negocio del Mercado P2P (Fase 1: ventas SELL + Fase 2: encargos BUY con escrow).
 * Blindaje anti-dupe: lock fino en memoria + transición atómica en BD ({@code rowsAffected == 1}).
 */
public final class MarketManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final MarketRepository repo;
    private final MarketCatalogIndex catalog;
    private final Map<Long, Object> orderLocks = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCombatMs = new ConcurrentHashMap<>();
    private BukkitTask expireTask;

    public MarketManager(ChichaTuMinecraftCore plugin, MarketRepository repo, MarketCatalogIndex catalog) {
        this.plugin = plugin;
        this.repo = repo;
        this.catalog = catalog;
    }

    public void start() {
        if (expireTask == null) {
            expireTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::expireLoop, 1200L, 1200L);
        }
    }

    public void stop() {
        if (expireTask != null) {
            expireTask.cancel();
            expireTask = null;
        }
    }

    // ------------------------------------------------------------------
    // Helpers estáticos (testeables sin servidor)
    // ------------------------------------------------------------------

    public static double computeTaxRate(double totalSoles, double baseRate, double luxuryRate, double luxuryThreshold) {
        return totalSoles >= luxuryThreshold ? luxuryRate : baseRate;
    }

    public static double computeNetToSeller(double totalSoles, double taxRate) {
        return totalSoles * (1.0 - taxRate);
    }

    public static int maxOrdersForRank(int rankLevel, int baseMaxOrders, int extraPerRank) {
        return baseMaxOrders + Math.max(0, rankLevel) * extraPerRank;
    }

    /** Normaliza un id de catálogo recibido por comando o UI (ej. "diamond" -> "minecraft:diamond"). */
    public static String normalizeCatalogKey(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String k = raw.trim().toLowerCase(java.util.Locale.ROOT);
        return k.contains(":") ? k : "minecraft:" + k;
    }

    public static boolean isPriceValid(double price, double max) {
        return Double.isFinite(price) && price > 0.0 && round2(price) > 0.0 && price <= max;
    }

    public static boolean isAutoBuy(UUID buyer, UUID seller) {
        return buyer.equals(seller);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** Coincide la clave esperada con el material vanilla (por nombre) o el id custom. */
    public static boolean keyMatchesName(String materialName, String customId, String expectedKey) {
        if (expectedKey == null || expectedKey.isBlank()) return false;
        if (expectedKey.startsWith("minecraft:")) {
            return expectedKey.substring("minecraft:".length()).equalsIgnoreCase(materialName);
        }
        return expectedKey.equalsIgnoreCase(customId);
    }

    /** Coincide la clave del ítem entregado con la pedida (vanilla por material, ctm por id). */
    public static boolean keyMatches(ItemStack item, String expectedKey) {
        if (item == null) return false;
        return keyMatchesName(item.getType().name(), ItemUtil.getCustomId(item), expectedKey);
    }

    public static boolean isShulkerBox(Material m) {
        return m != null && m.name().endsWith("_SHULKER_BOX");
    }

    public static boolean isShulkerEmpty(ItemMeta meta) {
        if (!(meta instanceof BlockStateMeta bsm)) return true;
        BlockState state = bsm.getBlockState();
        if (state instanceof Container c) return c.getInventory().isEmpty();
        return true;
    }

    /**
     * Pureza pura y testeable (sin RegistryAccess): clave exacta, 100% durabilidad,
     * 0 encantamientos, sin renombre personalizado y Shulker Box totalmente vacía.
     */
    public static boolean isPristineData(String materialName, String customId, String expectedKey,
            boolean hasEnchants, boolean hasDisplayName, int damage, boolean shulkerHasContent) {
        if (materialName == null || "AIR".equals(materialName)
                || "CAVE_AIR".equals(materialName) || "VOID_AIR".equals(materialName)) return false;
        if (!keyMatchesName(materialName, customId, expectedKey)) return false;
        if (hasEnchants) return false;
        if (hasDisplayName) return false;
        if (damage > 0) return false;
        if (shulkerHasContent) return false;
        return true;
    }

    /** Pureza en entregas BUY (wrapper de producción sobre el ItemStack). */
    public static boolean isPristine(ItemStack item, String expectedKey) {
        if (item == null) return false;
        ItemMeta meta = item.getItemMeta();
        boolean hasEnchants = meta != null && meta.hasEnchants();
        boolean hasDisplayName = meta != null && meta.hasDisplayName();
        int damage = (meta instanceof Damageable d) ? d.getDamage() : 0;
        boolean shulkerContent = isShulkerBox(item.getType()) && !isShulkerEmpty(meta);
        return isPristineData(item.getType().name(), ItemUtil.getCustomId(item), expectedKey,
            hasEnchants, hasDisplayName, damage, shulkerContent);
    }

    /**
     * Bruto de una entrega parcial: si completa la orden, es exactamente el escrow restante
     * (evita fugas de centavos); si no, es proporcional a la cantidad entregada.
     */
    public static double computeGrossForDelivery(int qtyToDeliver, int qtyRemainingBefore, double escrowRemaining, double unitPrice) {
        if (qtyToDeliver >= qtyRemainingBefore) {
            return escrowRemaining;
        }
        return round2(qtyToDeliver * unitPrice);
    }

    private static final java.util.Set<String> RARE_HINTS = java.util.Set.of(
        "netherite", "elytra", "totem", "trident", "shulker", "beacon", "dragon");

    /** Ítems raros que exigen rango mínimo para encargar (N1+). */
    public static boolean isRareItem(String catalogKey) {
        if (catalogKey == null) return false;
        String k = catalogKey.toLowerCase(java.util.Locale.ROOT);
        for (String hint : RARE_HINTS) {
            if (k.contains(hint)) return true;
        }
        if (k.startsWith("ctm:") && (k.contains("_sword") || k.contains("_pickaxe") || k.contains("_axe")
                || k.contains("helmet") || k.contains("chestplate") || k.contains("leggings")
                || k.contains("boots") || k.contains("_scythe") || k.contains("_staff"))) {
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Fase 1 — Publicar venta (SELL)
    // ------------------------------------------------------------------

    public boolean createSellOrder(Player seller, ItemStack item, double totalPrice) {
        if (item == null || item.getType().isAir()) {
            seller.sendMessage(TextUtil.msg("<#F87171>No tienes un ítem válido para vender."));
            return false;
        }
        var eco = plugin.economyConfig();
        int qty = item.getAmount();
        if (qty <= 0) {
            seller.sendMessage(TextUtil.msg("<#F87171>No tienes un ítem válido para vender."));
            return false;
        }
        if (!isPriceValid(totalPrice, eco.marketMaxPriceSoles())) {
            seller.sendMessage(TextUtil.msg("<#F87171>Precio inválido. Debe ser mayor a <#FACC15>0 S/ <#F87171>(mín. 0.01 S/) y máximo <#FACC15>"
                + TextUtil.formatSoles(eco.marketMaxPriceSoles()) + "<#F87171>."));
            return false;
        }
        String itemId = resolveItemId(item);
        if (!MarketCatalogIndex.isAllowedForSell(itemId, item.getType(), liveBlacklist())) {
            seller.sendMessage(TextUtil.msg("<#F87171>Este ítem no se puede vender en el mercado."));
            return false;
        }
        if (isBlockedByContext(seller)) {
            return false;
        }

        int maxOrders = getMaxOrders(seller);
        if (countMyActive(seller) >= maxOrders) {
            seller.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu tope de <#FACC15>" + maxOrders + " <#F87171>órdenes activas (ventas + encargos)."));
            return false;
        }

        double total = round2(totalPrice);
        double taxRate = computeTaxRate(total, eco.marketBaseTaxRate(), eco.marketLuxuryTaxRate(), eco.marketLuxuryThresholdSoles());
        ItemStack snapshot = item.clone();
        String serialized = ItemUtil.serializeBase64(snapshot);
        long expiresAt = System.currentTimeMillis() + eco.marketExpireHours() * 3_600_000L;

        // 1) Remover el ítem exacto del inventario ANTES de persistir (usando snapshot para no mutar qty).
        if (!removeExactItem(seller, snapshot)) {
            seller.sendMessage(TextUtil.msg("<#F87171>No se pudo retirar el ítem de tu inventario."));
            return false;
        }

        // 2) Persistir el precio total del lote directamente (sin multiplicar por qty). Si falla, devolver por buzón.
        String category = MarketCatalogIndex.classifyCategory(itemId, snapshot.getType());
        long id = repo.insertSellOrder(seller.getUniqueId(), seller.getName(), itemId, category, serialized,
            qty, total, taxRate, expiresAt);
        if (id <= 0) {
            plugin.db().addPendingReward(seller.getUniqueId(), "Mercado (fallo de persistencia)", itemId, qty, serialized);
            seller.sendMessage(TextUtil.msg("<#F87171>Error guardando tu venta; el ítem se devolvió a tu buzón."));
            return false;
        }

        seller.playSound(seller.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        seller.sendMessage(TextUtil.msg("<#4ADE80>✔ Venta publicada por <#FACC15>" + TextUtil.formatSoles(total)
            + " <#CBD5E1>(neto <#4ADE80>" + TextUtil.formatSoles(computeNetToSeller(total, taxRate))
            + " <#CBD5E1>· impuesto <#FACC15>" + String.format("%.0f%%", taxRate * 100.0) + "<#CBD5E1>)."));
        return true;
    }

    // ------------------------------------------------------------------
    // Fase 1 — Comprar (SELL)
    // ------------------------------------------------------------------

    public boolean buySellOrder(Player buyer, long orderId) {
        Object lock = orderLocks.computeIfAbsent(orderId, k -> new Object());
        synchronized (lock) {
            try {
                return buySellOrderLocked(buyer, orderId);
            } finally {
                orderLocks.remove(orderId, lock);
            }
        }
    }

    private boolean buySellOrderLocked(Player buyer, long orderId) {
        var opt = repo.getOrder(orderId);
        if (opt.isEmpty() || !MarketRepository.STATUS_ACTIVE.equals(opt.get().status())) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Esa orden ya no está disponible."));
            return false;
        }
        MarketOrder order = opt.get();
        if (isAutoBuy(buyer.getUniqueId(), order.sellerUuid())) {
            buyer.sendMessage(TextUtil.msg("<#F87171>No puedes comprar tu propia orden."));
            return false;
        }
        if (order.qtyTotal() <= 0 || order.unitPrice() <= 0) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Esa orden tiene datos inválidos y no puede comprarse."));
            return false;
        }
        if (isBlockedByContext(buyer)) {
            return false;
        }

        double total = round2(order.unitPrice());
        double net = round2(computeNetToSeller(total, order.taxRate()));

        // 1) Cobrar al comprador antes de entregar.
        if (!plugin.eco().has(buyer, total) || !plugin.eco().withdraw(buyer, total)) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Saldo insuficiente (necesitas <#FACC15>" + TextUtil.formatSoles(total) + "<#F87171>)."));
            return false;
        }

        // 2) Transición atómica ACTIVE -> SOLD (anti-dupe).
        if (!repo.markSold(orderId, buyer.getUniqueId(), buyer.getName())) {
            plugin.eco().deposit(buyer, total); // rollback del cobro
            buyer.sendMessage(TextUtil.msg("<#F87171>La orden fue tomada por otro jugador en el mismo instante."));
            return false;
        }

        // 3) Acreditar el neto al vendedor (online directo, offline por buzón) y enviar parte del impuesto a La Tinka.
        creditSeller(order.sellerUuid(), net);
        double taxRetained = Math.max(0.0, round2(total - net));
        if (taxRetained > 0.0 && plugin.tinka() != null) {
            plugin.tinka().recordMarketTax(order.sellerUuid(), order.sellerName(), taxRetained);
        }

        // 4) Entregar el ítem deserializado al comprador (nunca al suelo).
        deliverItem(buyer, order.itemId(), order.itemBytesB64(), order.qtyTotal());

        buyer.playSound(buyer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
        buyer.sendMessage(TextUtil.msg("<#4ADE80>✔ Compraste <#FACC15>" + order.qtyTotal() + "× " + order.itemId()
            + " <#CBD5E1>por <#FACC15>" + TextUtil.formatSoles(total) + "<#CBD5E1>."));
        return true;
    }

    // ------------------------------------------------------------------
    // Fase 1 — Cancelar y expirar
    // ------------------------------------------------------------------

    public boolean cancelOrder(Player actor, long orderId) {
        Object lock = orderLocks.computeIfAbsent(orderId, k -> new Object());
        synchronized (lock) {
            try {
                var opt = repo.getOrder(orderId);
                if (opt.isEmpty() || !MarketRepository.STATUS_ACTIVE.equals(opt.get().status())) {
                    actor.sendMessage(TextUtil.msg("<#F87171>Esa orden ya no está activa."));
                    return false;
                }
                MarketOrder order = opt.get();
                if (MarketRepository.TYPE_BUY.equals(order.orderType())) {
                    if (order.buyerUuid() == null || !order.buyerUuid().equals(actor.getUniqueId())) {
                        actor.sendMessage(TextUtil.msg("<#F87171>Ese encargo no es tuyo."));
                        return false;
                    }
                    double refund = repo.cancelOrExpireBuyOrderAtomic(orderId, MarketRepository.STATUS_CANCELLED);
                    if (refund < 0) {
                        actor.sendMessage(TextUtil.msg("<#F87171>El encargo cambió de estado; inténtalo de nuevo."));
                        return false;
                    }
                    if (refund > 0) refundBuyer(order.buyerUuid(), refund);
                    actor.sendMessage(TextUtil.msg("<#4ADE80>✔ Encargo cancelado; se reembolsó <#FACC15>" + TextUtil.formatSoles(refund) + "<#4ADE80>."));
                    return true;
                }
                if (order.sellerUuid() == null || !order.sellerUuid().equals(actor.getUniqueId())) {
                    actor.sendMessage(TextUtil.msg("<#F87171>Esa orden no es tuya."));
                    return false;
                }
                if (!repo.markCancelled(orderId)) {
                    actor.sendMessage(TextUtil.msg("<#F87171>La orden cambió de estado; inténtalo de nuevo."));
                    return false;
                }
                plugin.db().addPendingReward(actor.getUniqueId(), "Mercado (venta cancelada)", order.itemId(), order.qtyTotal(), order.itemBytesB64());
                actor.sendMessage(TextUtil.msg("<#4ADE80>✔ Venta cancelada; el ítem se devolvió a tu buzón (/recompensas)."));
                return true;
            } finally {
                orderLocks.remove(orderId, lock);
            }
        }
    }

    /** Lista órdenes SELL activas, con filtro opcional por categoría y texto. */
    public List<MarketOrder> listActiveSellOrders(String category, String query) {
        return repo.listActiveSellOrders(500).stream()
            .filter(o -> category == null || category.isBlank() || o.category().equalsIgnoreCase(category))
            .filter(o -> query == null || query.isBlank() || MarketCatalogIndex.matchesQuery(o.itemId(), query))
            .toList();
    }

    public Optional<MarketOrder> getOrder(long id) {
        return repo.getOrder(id);
    }

    public MarketCatalogIndex catalog() {
        return catalog;
    }

    /** Total combinado de órdenes activas del jugador (SELL + BUY). */
    public int countMyActive(Player p) {
        return repo.countTotalActiveOrders(p.getUniqueId());
    }

    /** Límite máximo de órdenes activas (SELL + BUY) sincronizado con RankManager.marketOrders. */
    public int getMaxOrders(Player p) {
        int rank = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();
        if (rank >= 1 && plugin.ranks() != null) {
            return plugin.ranks().getTier(rank).marketOrders();
        }
        var eco = plugin.economyConfig();
        return maxOrdersForRank(rank, eco.marketBaseMaxOrders(), eco.marketExtraOrdersPerRank());
    }

    public List<MarketOrder> listMyActiveSellOrders(Player p) {
        return repo.listActiveSellOrdersBySeller(p.getUniqueId());
    }

    public List<MarketOrder> listMyActiveBuyOrders(Player p) {
        return repo.listActiveBuyOrdersByBuyer(p.getUniqueId());
    }

    /** Cuenta ítems puros compatibles con un encargo sin removerlos del inventario. */
    public int countPristineItems(Player p, String itemKey) {
        int count = 0;
        for (ItemStack slot : p.getInventory().getContents()) {
            if (slot != null && isPristine(slot, itemKey)) count += slot.getAmount();
        }
        return count;
    }

    public List<MarketOrder> listActiveBuyOrders(int limit) {
        return repo.listActiveBuyOrders(limit);
    }

    public List<MarketOrder> listActiveBuyOrders(String category, String query) {
        return repo.listActiveBuyOrders(500).stream()
            .filter(o -> category == null || category.isBlank() || o.category().equalsIgnoreCase(category))
            .filter(o -> query == null || query.isBlank() || MarketCatalogIndex.matchesQuery(o.itemId(), query))
            .toList();
    }

    public List<MarketOrder> listActiveBuyOrdersByBuyer(Player p) {
        return repo.listActiveBuyOrdersByBuyer(p.getUniqueId());
    }

    // ------------------------------------------------------------------
    // Fase 2 — Encargos (BUY)
    // ------------------------------------------------------------------

    public boolean createBuyOrder(Player buyer, String rawCatalogKey, int quantity, double totalPrice) {
        if (isBlockedByContext(buyer)) return false;
        var eco = plugin.economyConfig();
        if (!isPriceValid(totalPrice, eco.marketMaxPriceSoles())) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Precio inválido. Debe ser mayor a <#FACC15>0 S/ <#F87171>(mín. 0.01 S/) y máximo <#FACC15>"
                + TextUtil.formatSoles(eco.marketMaxPriceSoles()) + "<#F87171>."));
            return false;
        }
        String catalogKey = normalizeCatalogKey(rawCatalogKey);
        if (catalogKey.isBlank()) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Ítem inválido para encargar."));
            return false;
        }
        if (quantity < 1 || quantity > 1728) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Cantidad inválida (mín. 1, máx. 1,728)."));
            return false;
        }
        Set<String> blacklist = Set.copyOf(eco.marketBlacklist());
        if (!isAllowedCatalogKey(catalogKey, blacklist)) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Este ítem no se puede encargar."));
            return false;
        }
        int rank = plugin.db().getPlayerProfile(buyer.getUniqueId()).rankLevel();
        if (isRareItem(catalogKey) && rank < eco.marketMinRankForRareOrders()) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Requiere <#FACC15>Rango N" + eco.marketMinRankForRareOrders()
                + " <#F87171>para encargar ítems raros."));
            return false;
        }
        int maxOrders = getMaxOrders(buyer);
        int active = countMyActive(buyer);
        if (active >= maxOrders) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu tope de <#FACC15>" + maxOrders + " <#F87171>órdenes activas (ventas + encargos)."));
            return false;
        }

        double taxRate = computeTaxRate(totalPrice, eco.marketBaseTaxRate(), eco.marketLuxuryTaxRate(), eco.marketLuxuryThresholdSoles());
        double unitPrice = round2(totalPrice / quantity);
        String category = MarketCatalogIndex.classifyCategory(catalogKey, resolveMaterial(catalogKey));
        long expiresAt = System.currentTimeMillis() + eco.marketExpireHours() * 3_600_000L;

        // Cobro por adelantado (escrow) antes de persistir.
        if (!plugin.eco().has(buyer, totalPrice) || !plugin.eco().withdraw(buyer, totalPrice)) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Saldo insuficiente para congelar <#FACC15>" + TextUtil.formatSoles(totalPrice) + "<#F87171>."));
            return false;
        }
        long id = repo.insertBuyOrder(buyer.getUniqueId(), buyer.getName(), catalogKey, category, quantity, unitPrice, taxRate, expiresAt);
        if (id <= 0) {
            plugin.eco().deposit(buyer, totalPrice); // rollback del escrow
            buyer.sendMessage(TextUtil.msg("<#F87171>Error guardando tu encargo; se reembolsó el total."));
            return false;
        }
        buyer.playSound(buyer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        buyer.sendMessage(TextUtil.msg("<#4ADE80>✔ Encargo publicado: <#FACC15>" + quantity + "× " + catalogKey
            + " <#CBD5E1>por <#FACC15>" + TextUtil.formatSoles(totalPrice) + "<#CBD5E1>."));
        return true;
    }

    public boolean deliverToBuyOrder(Player deliverer, long orderId, int requestedQty) {
        Object lock = orderLocks.computeIfAbsent(orderId, k -> new Object());
        synchronized (lock) {
            try {
                return deliverToBuyOrderLocked(deliverer, orderId, requestedQty);
            } finally {
                orderLocks.remove(orderId, lock);
            }
        }
    }

    private boolean deliverToBuyOrderLocked(Player deliverer, long orderId, int requestedQty) {
        var opt = repo.getOrder(orderId);
        if (opt.isEmpty() || !MarketRepository.STATUS_ACTIVE.equals(opt.get().status())
                || !MarketRepository.TYPE_BUY.equals(opt.get().orderType())) {
            deliverer.sendMessage(TextUtil.msg("<#F87171>Ese encargo ya no está activo."));
            return false;
        }
        MarketOrder order = opt.get();
        if (order.buyerUuid() != null && order.buyerUuid().equals(deliverer.getUniqueId())) {
            deliverer.sendMessage(TextUtil.msg("<#F87171>No puedes entregar a tu propio encargo."));
            return false;
        }
        if (isBlockedByContext(deliverer)) return false;

        int remaining = order.qtyRemaining();
        int target = Math.min(Math.max(1, requestedQty), remaining);
        int collected = collectPristineItems(deliverer, order.itemId(), target);
        if (collected <= 0) {
            deliverer.sendMessage(TextUtil.msg("<#F87171>No tienes ítems puros de <#FACC15>" + order.itemId()
                + " <#F87171>(100% durabilidad, sin encantamientos ni renombre)."));
            return false;
        }

        double gross = computeGrossForDelivery(collected, remaining, order.escrowSoles(), order.unitPrice());
        double net = computeNetToSeller(gross, order.taxRate());

        var result = repo.applyPartialDeliveryAtomic(orderId, collected, gross);
        if (!result.applied()) {
            // Rollback: devolver los ítems recogidos al entregador (nunca al suelo).
            deliverItemsToRecompensa(deliverer.getUniqueId(), order.itemId(), collected);
            deliverer.sendMessage(TextUtil.msg("<#F87171>El encargo cambió de estado; tus ítems volvieron a tu buzón."));
            return false;
        }

        deliverItemsToRecompensa(order.buyerUuid(), order.itemId(), collected);
        creditSeller(deliverer.getUniqueId(), net);
        double taxRetained = Math.max(0.0, round2(gross - net));
        if (taxRetained > 0.0 && plugin.tinka() != null) {
            plugin.tinka().recordMarketTax(deliverer.getUniqueId(), deliverer.getName(), taxRetained);
        }
        deliverer.playSound(deliverer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
        deliverer.sendMessage(TextUtil.msg("<#4ADE80>✔ Entregaste <#FACC15>" + collected + "× " + order.itemId()
            + " <#CBD5E1>· cobraste <#FACC15>" + TextUtil.formatSoles(net) + "<#CBD5E1> (neto)."));
        return true;
    }

    public boolean isAllowedCatalogKey(String rawCatalogKey) {
        String catalogKey = normalizeCatalogKey(rawCatalogKey);
        return isAllowedCatalogKey(catalogKey, liveBlacklist());
    }

    private boolean isAllowedCatalogKey(String catalogKey, Set<String> blacklist) {
        if (catalogKey == null || catalogKey.isBlank()) return false;
        if (MarketCatalogIndex.isInternalCtm(catalogKey)) return false;
        if (blacklist.contains(catalogKey)) return false;
        if (catalogKey.startsWith("minecraft:")) {
            Material m = resolveMaterial(catalogKey);
            return MarketCatalogIndex.isAllowedForBuy(catalogKey, m, blacklist);
        }
        if (catalogKey.startsWith("ctm:")) {
            return catalog.containsBuyableCtm(catalogKey, blacklist) || ItemUtil.isRegisteredCustomItem(catalogKey);
        }
        return false;
    }

    private Material resolveMaterial(String catalogKey) {
        if (catalogKey != null && catalogKey.startsWith("minecraft:")) {
            return Material.matchMaterial(catalogKey.substring("minecraft:".length()));
        }
        return null;
    }

    /** Recoge hasta maxQty ítems puros que coincidan con itemKey, removiéndolos del inventario. */
    private int collectPristineItems(Player p, String itemKey, int maxQty) {
        int collected = 0;
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && collected < maxQty; i++) {
            ItemStack slot = contents[i];
            if (slot == null || !isPristine(slot, itemKey)) continue;
            int take = Math.min(maxQty - collected, slot.getAmount());
            slot.setAmount(slot.getAmount() - take);
            collected += take;
            if (slot.getAmount() <= 0) contents[i] = null;
        }
        p.getInventory().setContents(contents);
        return collected;
    }

    /** Entrega qty ítems al buzón del destinatario, dividiendo en lotes de tamaño legal. */
    private void deliverItemsToRecompensa(UUID recipient, String itemId, int qty) {
        int maxStack = maxStackOf(itemId);
        int remaining = qty;
        while (remaining > 0) {
            int batch = Math.min(remaining, maxStack);
            plugin.db().addPendingReward(recipient, "Mercado (encargo BUY)", itemId, batch);
            remaining -= batch;
        }
    }

    private int maxStackOf(String itemId) {
        if (itemId != null && itemId.startsWith("minecraft:")) {
            Material m = Material.matchMaterial(itemId.substring("minecraft:".length()));
            return (m != null) ? Math.max(1, m.getMaxStackSize()) : 64;
        }
        if (itemId != null && (itemId.startsWith("ctm:") || itemId.startsWith("default:"))) {
            ItemStack built = ItemUtil.buildItem(itemId, 1);
            return Math.max(1, built.getMaxStackSize());
        }
        return 64;
    }

    private void expireLoop() {
        long now = System.currentTimeMillis();
        for (MarketOrder order : repo.findExpiredActiveOrders(now)) {
            Object lock = orderLocks.computeIfAbsent(order.id(), k -> new Object());
            synchronized (lock) {
                try {
                    if (MarketRepository.TYPE_BUY.equals(order.orderType())) {
                        double refund = repo.cancelOrExpireBuyOrderAtomic(order.id(), MarketRepository.STATUS_EXPIRED);
                        if (refund > 0) refundBuyer(order.buyerUuid(), refund);
                        Player buyer = Bukkit.getPlayer(order.buyerUuid());
                        if (buyer != null) {
                            buyer.sendMessage(TextUtil.msg("<#FACC15>⏰ Tu encargo de <#4ADE80>" + order.itemId()
                                + " <#FACC15>expió; se reembolsó <#4ADE80>" + TextUtil.formatSoles(refund) + "<#FACC15>."));
                        }
                    } else {
                        if (repo.markExpired(order.id())) {
                            plugin.db().addPendingReward(order.sellerUuid(), "Mercado (venta expirada)", order.itemId(), order.qtyTotal(), order.itemBytesB64());
                            Player seller = Bukkit.getPlayer(order.sellerUuid());
                            if (seller != null) {
                                seller.sendMessage(TextUtil.msg("<#FACC15>⏰ Tu venta de <#4ADE80>" + order.itemId()
                                    + " <#FACC15>expió; el ítem volvió a tu buzón (/recompensas)."));
                            }
                        }
                    }
                } finally {
                    orderLocks.remove(order.id(), lock);
                }
            }
        }
    }

    private void refundBuyer(UUID buyerUuid, double amount) {
        if (amount <= 0) return;
        Player online = Bukkit.getPlayer(buyerUuid);
        if (online != null && online.isOnline()) {
            plugin.eco().deposit(online, amount);
        } else {
            plugin.db().addOfflinePayout(buyerUuid, amount, "Reembolso de encargo /mercado");
        }
    }

    // ------------------------------------------------------------------
    // Helpers internos
    // ------------------------------------------------------------------

    private void creditSeller(UUID sellerUuid, double net) {
        Player online = Bukkit.getPlayer(sellerUuid);
        if (online != null && online.isOnline()) {
            plugin.eco().deposit(online, net);
            online.sendMessage(TextUtil.msg("<#4ADE80>💰 Vendiste un ítem en el mercado: <#FACC15>+" + TextUtil.formatSoles(net) + "<#4ADE80>."));
        } else {
            plugin.db().addOfflinePayout(sellerUuid, net, "Venta en /mercado");
        }
    }

    private void deliverItem(Player buyer, String itemId, String itemBytesB64, int qty) {
        ItemStack stack = ItemUtil.deserializeBase64(itemBytesB64);
        if (stack == null) {
            stack = ItemUtil.buildItem(itemId, qty); // fallback: reconstruir (pierde NBT exótico)
        }
        Map<Integer, ItemStack> leftover = buyer.getInventory().addItem(stack);
        if (!leftover.isEmpty()) {
            for (ItemStack l : leftover.values()) {
                plugin.db().addPendingReward(buyer.getUniqueId(), "Mercado (inventario lleno)", itemId, l.getAmount(), ItemUtil.serializeBase64(l));
            }
            buyer.sendMessage(TextUtil.msg("<#FACC15>⚠ Tu inventario estaba lleno; parte de la compra quedó en tu buzón (/recompensas)."));
        }
    }

    private String resolveItemId(ItemStack item) {
        String custom = ItemUtil.getCustomId(item);
        if (custom != null) return custom;
        return "minecraft:" + item.getType().name().toLowerCase(java.util.Locale.ROOT);
    }

    private Set<String> liveBlacklist() {
        return Set.copyOf(plugin.economyConfig().marketBlacklist());
    }

    private boolean isBlockedByContext(Player p) {
        long now = System.currentTimeMillis();
        long combatUntil = lastCombatMs.getOrDefault(p.getUniqueId(), 0L) + 15_000L;
        if (now < combatUntil) {
            p.sendMessage(TextUtil.msg("<#F87171>No puedes usar el mercado en combate. Espera unos segundos."));
            return true;
        }
        if (plugin.isInRinconada(p)) {
            p.sendMessage(TextUtil.msg("<#F87171>El mercado está deshabilitado dentro de La Rinconada."));
            return true;
        }
        return false;
    }

    private boolean removeExactItem(Player p, ItemStack item) {
        int toRemove = item.getAmount();
        if (toRemove <= 0) return false;
        ItemStack[] contents = p.getInventory().getContents();
        int available = 0;
        for (ItemStack slot : contents) {
            if (slot != null && slot.isSimilar(item)) {
                available += slot.getAmount();
                if (available >= toRemove) break;
            }
        }
        if (available < toRemove) return false;

        int removed = 0;
        for (int i = 0; i < contents.length && removed < toRemove; i++) {
            ItemStack slot = contents[i];
            if (slot != null && slot.isSimilar(item)) {
                int take = Math.min(toRemove - removed, slot.getAmount());
                slot.setAmount(slot.getAmount() - take);
                removed += take;
                if (slot.getAmount() <= 0) contents[i] = null;
            }
        }
        p.getInventory().setContents(contents);
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvpDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null) return;
        long now = System.currentTimeMillis();
        lastCombatMs.put(victim.getUniqueId(), now);
        lastCombatMs.put(attacker.getUniqueId(), now);
    }

    private Player attackerOf(org.bukkit.entity.Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
