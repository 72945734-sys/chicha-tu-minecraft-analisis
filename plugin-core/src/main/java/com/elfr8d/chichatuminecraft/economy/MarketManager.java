package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.MarketRepository;
import com.elfr8d.chichatuminecraft.db.MarketRepository.MarketOrder;
import com.elfr8d.chichatuminecraft.forging.ExpandedShulkerManager;
import com.elfr8d.chichatuminecraft.forging.ExpandedShulkerMath;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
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

import java.util.Comparator;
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

    public static boolean isPriceEditValid(double newPrice, double currentPrice, double max) {
        return isPriceValid(newPrice, max) && Math.abs(round2(newPrice) - round2(currentPrice)) >= 0.01;
    }

    public static boolean isAutoBuy(UUID buyer, UUID seller) {
        return buyer != null && buyer.equals(seller);
    }

    public static boolean isSelfTarget(UUID seller, UUID target) {
        return seller != null && target != null && seller.equals(target);
    }

    /** Autorización pura de compra: bloquea auto-compra y bloquea intrusos en ofertas privadas. */
    public static boolean canBuyOrder(UUID buyer, UUID seller, UUID targetUuid) {
        if (buyer == null || seller == null) return false;
        if (isAutoBuy(buyer, seller)) return false;
        return targetUuid == null || targetUuid.equals(buyer);
    }

    /** Visibilidad pura en catálogo: públicas para todos; privadas solo para vendedor y destinatario. */
    public static boolean isOrderVisibleTo(UUID viewer, UUID seller, UUID targetUuid) {
        if (targetUuid == null) return true;
        return viewer != null && (viewer.equals(seller) || viewer.equals(targetUuid));
    }

    /** True si la publicación es una oferta privada dirigida específicamente al jugador que la mira. */
    public static boolean isPrivateOfferForViewer(UUID viewer, UUID targetUuid) {
        return viewer != null && targetUuid != null && viewer.equals(targetUuid);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** Identidad resuelta de un jugador destinatario para ventas privadas. */
    public record PlayerTarget(UUID uuid, String name) {}

    /** Resuelve un jugador conectado o conocido en BD / caché de Paper sin consultas externas. */
    public Optional<PlayerTarget> resolveKnownPlayer(String rawName) {
        if (rawName == null || rawName.isBlank()) return Optional.empty();
        String name = rawName.trim();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return Optional.of(new PlayerTarget(online.getUniqueId(), online.getName()));
            }
        }
        var fromDb = plugin.db().findPlayerByName(name);
        if (fromDb.isPresent()) {
            return Optional.of(new PlayerTarget(fromDb.get().uuid(), fromDb.get().name()));
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null && cached.getName() != null && (cached.hasPlayedBefore() || cached.isOnline())) {
            return Optional.of(new PlayerTarget(cached.getUniqueId(), cached.getName()));
        }
        return Optional.empty();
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
        boolean sorceryDynamicNamed = customId != null && (
            customId.startsWith("ctm:rune_")
                || customId.startsWith("ctm:essence_")
                || "ctm:mana_seal".equals(customId)
                || "ctm:spell_scroll".equals(customId)
        );
        if (hasDisplayName && !sorceryDynamicNamed) return false;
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
        String cid = ItemUtil.getCustomId(item);
        boolean shulkerContent = (isShulkerBox(item.getType()) && !isShulkerEmpty(meta))
            || (ExpandedShulkerMath.isExpandedShulkerId(cid) && ExpandedShulkerManager.readStoredItemCount(item) > 0);
        return isPristineData(item.getType().name(), cid, expectedKey,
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
                || k.contains("boots") || k.contains("_scythe") || k.contains("_staff")
                || k.contains("_wand") || k.contains("grimoire_") || k.contains("frame_")
                || k.contains("rune_plate") || k.contains("muki_scepter") || k.contains("arcane_altar")
                || k.contains("resonant_echo_core"))) {
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Fase 1 — Publicar venta (SELL)
    // ------------------------------------------------------------------

    public boolean createSellOrder(Player seller, ItemStack item, double totalPrice) {
        return createSellOrder(seller, item, totalPrice, null, null);
    }

    public boolean createSellOrder(Player seller, ItemStack item, double totalPrice, UUID targetUuid, String targetName) {
        if (item == null || item.getType().isAir()) {
            seller.sendMessage(TextUtil.msg("<#F87171>No tienes un ítem válido para vender."));
            return false;
        }
        if (isSelfTarget(seller.getUniqueId(), targetUuid)) {
            seller.sendMessage(TextUtil.msg("<#F87171>No puedes crear una oferta privada para ti mismo."));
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
        if (ExpandedShulkerMath.isExpandedShulkerId(itemId)) {
            String sid = ExpandedShulkerManager.readShulkerUuid(item);
            if (ExpandedShulkerManager.readStoredItemCount(item) > 0
                || (plugin.expandedShulkers() != null && plugin.expandedShulkers().isShulkerLocked(sid))) {
                seller.sendMessage(TextUtil.msg("<#F87171>✖ Solo puedes vender Shulkers Expandidas completamente vacías y cerradas."));
                return false;
            }
        }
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
            qty, total, taxRate, expiresAt, targetUuid, targetName);
        if (id <= 0) {
            plugin.db().addPendingReward(seller.getUniqueId(), "Mercado (fallo de persistencia)", itemId, qty, serialized);
            seller.sendMessage(TextUtil.msg("<#F87171>Error guardando tu venta; el ítem se devolvió a tu buzón."));
            return false;
        }

        seller.playSound(seller.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        if (targetUuid != null) {
            String recipientLabel = (targetName != null && !targetName.isBlank()) ? targetName : targetUuid.toString();
            seller.sendMessage(TextUtil.msg("<#4ADE80>✔ Oferta privada publicada para <#38BDF8>" + recipientLabel
                + " <#4ADE80>por <#FACC15>" + TextUtil.formatSoles(total)
                + " <#CBD5E1>(neto <#4ADE80>" + TextUtil.formatSoles(computeNetToSeller(total, taxRate))
                + " <#CBD5E1>· impuesto <#FACC15>" + String.format("%.0f%%", taxRate * 100.0) + "<#CBD5E1>)."));
            Player targetOnline = Bukkit.getPlayer(targetUuid);
            if (targetOnline != null && targetOnline.isOnline()) {
                targetOnline.playSound(targetOnline.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
                targetOnline.sendMessage(TextUtil.msg("<#E879F9>★ <#38BDF8>" + seller.getName()
                    + " <#CBD5E1>te envió una oferta privada en <#FACC15>/mercado<#CBD5E1>: <#FACC15>"
                    + item.getAmount() + "× " + itemId + " <#CBD5E1>por <#4ADE80>" + TextUtil.formatSoles(total) + "<#CBD5E1>."));
            }
        } else {
            seller.sendMessage(TextUtil.msg("<#4ADE80>✔ Venta publicada por <#FACC15>" + TextUtil.formatSoles(total)
                + " <#CBD5E1>(neto <#4ADE80>" + TextUtil.formatSoles(computeNetToSeller(total, taxRate))
                + " <#CBD5E1>· impuesto <#FACC15>" + String.format("%.0f%%", taxRate * 100.0) + "<#CBD5E1>)."));
        }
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
        if (!MarketRepository.TYPE_SELL.equals(order.orderType())) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Esa orden no corresponde a una venta."));
            return false;
        }
        if (isAutoBuy(buyer.getUniqueId(), order.sellerUuid())) {
            buyer.sendMessage(TextUtil.msg("<#F87171>No puedes comprar tu propia orden."));
            return false;
        }
        if (!canBuyOrder(buyer.getUniqueId(), order.sellerUuid(), order.targetUuid())) {
            buyer.sendMessage(TextUtil.msg("<#F87171>Esta es una oferta privada reservada para otro jugador."));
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
    // Fase 1 / Bloque 3A — Retirar, editar precio, cancelar y expirar
    // ------------------------------------------------------------------

    /**
     * Retira una publicación SELL de forma atómica (exigiendo {@code rowsAffected == 1} en SQLite
     * antes de devolver el ítem). Si el inventario está lleno, el excedente va al buzón (/recompensas).
     */
    public boolean withdrawSellOrder(Player seller, long orderId) {
        Object lock = orderLocks.computeIfAbsent(orderId, k -> new Object());
        synchronized (lock) {
            try {
                if (isBlockedByContext(seller)) {
                    return false;
                }
                var opt = repo.getOrder(orderId);
                if (opt.isEmpty() || !MarketRepository.STATUS_ACTIVE.equals(opt.get().status())) {
                    seller.sendMessage(TextUtil.msg("<#F87171>Esa publicación ya no está activa."));
                    return false;
                }
                MarketOrder order = opt.get();
                if (!MarketRepository.TYPE_SELL.equals(order.orderType())) {
                    seller.sendMessage(TextUtil.msg("<#F87171>Esa orden no es una publicación de venta."));
                    return false;
                }
                return withdrawSellOrderLocked(seller, order);
            } finally {
                orderLocks.remove(orderId, lock);
            }
        }
    }

    private boolean withdrawSellOrderLocked(Player seller, MarketOrder order) {
        if (order.sellerUuid() == null || !order.sellerUuid().equals(seller.getUniqueId())) {
            seller.sendMessage(TextUtil.msg("<#F87171>Esa publicación no es tuya."));
            return false;
        }
        // Transición atómica ACTIVE -> CANCELLED ANTES de devolver el ítem (imposible duplicar si alguien compra en el mismo tick).
        if (!repo.markCancelledBySeller(order.id(), seller.getUniqueId())) {
            seller.sendMessage(TextUtil.msg("<#F87171>La publicación cambió de estado o fue comprada en el mismo instante."));
            return false;
        }
        boolean overflowed = deliverItem(
            seller,
            order.itemId(),
            order.itemBytesB64(),
            order.qtyTotal(),
            "Mercado (publicación retirada - inventario lleno)",
            "<#FACC15>⚠ Tu inventario estaba lleno; el excedente del retiro quedó seguro en tu buzón (/recompensas)."
        );
        seller.playSound(seller.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.1f);
        if (!overflowed) {
            seller.sendMessage(TextUtil.msg("<#4ADE80>✔ Publicación retirada; el ítem volvió a tu inventario."));
        } else {
            seller.sendMessage(TextUtil.msg("<#4ADE80>✔ Publicación retirada de forma segura."));
        }
        return true;
    }

    /**
     * Edita atómicamente solo el precio total del lote (en S/) de una publicación SELL activa del vendedor.
     * Nunca altera cantidad ni ítem. Recalcula la tasa de impuesto según el nuevo total.
     */
    public boolean editSellOrderPrice(Player seller, long orderId, double newTotalPrice) {
        var eco = plugin.economyConfig();
        if (!isPriceValid(newTotalPrice, eco.marketMaxPriceSoles())) {
            seller.sendMessage(TextUtil.msg("<#F87171>Precio inválido. Debe ser mayor a <#FACC15>0 S/ <#F87171>(mín. 0.01 S/) y máximo <#FACC15>"
                + TextUtil.formatSoles(eco.marketMaxPriceSoles()) + "<#F87171>."));
            return false;
        }
        if (isBlockedByContext(seller)) {
            return false;
        }
        Object lock = orderLocks.computeIfAbsent(orderId, k -> new Object());
        synchronized (lock) {
            try {
                var opt = repo.getOrder(orderId);
                if (opt.isEmpty() || !MarketRepository.STATUS_ACTIVE.equals(opt.get().status())) {
                    seller.sendMessage(TextUtil.msg("<#F87171>Esa publicación ya no está activa."));
                    return false;
                }
                MarketOrder order = opt.get();
                if (!MarketRepository.TYPE_SELL.equals(order.orderType())
                        || order.sellerUuid() == null
                        || !order.sellerUuid().equals(seller.getUniqueId())) {
                    seller.sendMessage(TextUtil.msg("<#F87171>No puedes editar esa publicación."));
                    return false;
                }
                double roundedPrice = round2(newTotalPrice);
                if (!isPriceEditValid(roundedPrice, order.unitPrice(), eco.marketMaxPriceSoles())) {
                    seller.sendMessage(TextUtil.msg("<#FACC15>El nuevo precio debe ser distinto al actual (<#F8FAFC>"
                        + TextUtil.formatSoles(order.unitPrice()) + "<#FACC15>)."));
                    return false;
                }
                double newTotal = roundedPrice;
                double newTaxRate = computeTaxRate(newTotal, eco.marketBaseTaxRate(), eco.marketLuxuryTaxRate(), eco.marketLuxuryThresholdSoles());
                if (!repo.updateSellPriceAtomic(orderId, seller.getUniqueId(), roundedPrice, newTaxRate)) {
                    seller.sendMessage(TextUtil.msg("<#F87171>La publicación cambió de estado o fue comprada en el mismo instante."));
                    return false;
                }
                seller.playSound(seller.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.25f);
                seller.sendMessage(TextUtil.msg("<#4ADE80>✔ Precio actualizado a <#FACC15>" + TextUtil.formatSoles(newTotal)
                    + " <#CBD5E1>(neto <#4ADE80>"
                    + TextUtil.formatSoles(computeNetToSeller(newTotal, newTaxRate))
                    + " <#CBD5E1>· impuesto <#FACC15>" + String.format("%.0f%%", newTaxRate * 100.0) + "<#CBD5E1>)."));
                return true;
            } finally {
                orderLocks.remove(orderId, lock);
            }
        }
    }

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
                if (isBlockedByContext(actor)) {
                    return false;
                }
                return withdrawSellOrderLocked(actor, order);
            } finally {
                orderLocks.remove(orderId, lock);
            }
        }
    }

    /** Lista órdenes SELL públicas activas, con filtro opcional por categoría y texto. */
    public List<MarketOrder> listActiveSellOrders(String category, String query) {
        return listVisibleSellOrders(null, category, query);
    }

    /**
     * Lista órdenes SELL visibles para {@code viewerUuid}:
     * públicas para todos; privadas únicamente si el espectador es el vendedor o el destinatario.
     * Prioriza arriba del listado las ofertas privadas dirigidas al espectador.
     */
    public List<MarketOrder> listVisibleSellOrders(UUID viewerUuid, String category, String query) {
        return repo.listActiveSellOrders(500).stream()
            .filter(o -> isOrderVisibleTo(viewerUuid, o.sellerUuid(), o.targetUuid()))
            .filter(o -> category == null || category.isBlank() || o.category().equalsIgnoreCase(category))
            .filter(o -> query == null || query.isBlank() || MarketCatalogIndex.matchesQuery(o.itemId(), query))
            .sorted(Comparator
                .comparing((MarketOrder o) -> !isPrivateOfferForViewer(viewerUuid, o.targetUuid()))
                .thenComparing(Comparator.comparingLong(MarketOrder::id).reversed()))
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
        deliverItem(buyer, itemId, itemBytesB64, qty, "Mercado (inventario lleno)",
            "<#FACC15>⚠ Tu inventario estaba lleno; parte de la compra quedó en tu buzón (/recompensas).");
    }

    private boolean deliverItem(Player recipient, String itemId, String itemBytesB64, int qty,
            String overflowSource, String overflowMsg) {
        ItemStack stack = ItemUtil.deserializeBase64(itemBytesB64);
        if (stack == null) {
            stack = ItemUtil.buildItem(itemId, qty); // fallback: reconstruir (pierde NBT exótico)
        }
        Map<Integer, ItemStack> leftover = recipient.getInventory().addItem(stack);
        if (!leftover.isEmpty()) {
            for (ItemStack l : leftover.values()) {
                plugin.db().addPendingReward(recipient.getUniqueId(), overflowSource, itemId, l.getAmount(), ItemUtil.serializeBase64(l));
            }
            recipient.sendMessage(TextUtil.msg(overflowMsg));
            return true;
        }
        return false;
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
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().denyIfServiceLocked(p)) {
            return true;
        }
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
