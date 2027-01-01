package com.elfr8d.chichatuminecraft.ui;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.MarketRepository.MarketOrder;
import com.elfr8d.chichatuminecraft.economy.MarketCatalogIndex.CatalogEntry;
import com.elfr8d.chichatuminecraft.economy.MarketManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * App unificada del Mercado P2P (Fase 1: Ventas SELL + Fase 2: Encargos BUY con escrow)
 * dentro del Celular Chicha.
 * Replica exactamente el estilo visual de las apps del Celular (chasis ctm:gui_cel_app,
 * barra de navegación 47/49/51, chips de filtro, diálogos nativos y sonidos de clic).
 * Toda la UI del mercado vive aquí; PhoneGuiManager/GuiManager solo exponen el acceso.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MarketGuiManager implements Listener {

    private static final int PAGE_SIZE = 27;
    private static final String[] CATS = {"CTM", "BLOCKS", "ORES", "GEAR", "FOOD", "MISC"};
    private static final String[] CAT_LABELS = {"Custom CTM", "Bloques", "Minerales", "Equipo", "Comida", "Varios"};
    private static final DecimalFormat DEC_SOLES_FMT =
        new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private final ChichaTuMinecraftCore plugin;

    public MarketGuiManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Chasis (igual que PhoneGuiManager) y protección anti-robo
    // ------------------------------------------------------------------

    private static final class MarketHolder implements InventoryHolder {
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Inventory inv;

        @Override public Inventory getInventory() { return inv; }

        void set(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
            if (slot < 0 || slot >= inv.getSize()) return;
            inv.setItem(slot, item);
            if (handler != null) actions.put(slot, handler);
        }
    }

    private MarketHolder createScreen() {
        MarketHolder holder = new MarketHolder();
        holder.inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<white><shift:-8><image:ctm:gui_cel_app></white>"));
        return holder;
    }

    private void tapSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.25f);
    }

    private void denySound(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
    }

    private void mountNavBar(MarketHolder gui, Player p, Runnable backAction) {
        gui.set(47, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#8ED5FF><bold>◀ Atrás</bold>", List.of("<#94A3B8>Volver a la pantalla anterior")),
            e -> { tapSound(p); backAction.run(); });
        gui.set(49, ItemUtil.buildGuiIcon("ctm:celular", Material.COMPASS,
            "<#38BDF8><bold>◯ Inicio del Celular</bold>", List.of("<#94A3B8>Ir a la pantalla principal")),
            e -> { tapSound(p); plugin.phoneGui().openPhoneHome(p); });
        gui.set(51, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Guardar Celular</bold>", List.of("<#94A3B8>Cerrar pantalla")),
            e -> { tapSound(p); p.closeInventory(); });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MarketHolder holder)) return;
        event.setCancelled(true); // anti-robo: todo clic se cancela en todas las vistas
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;
        Consumer<InventoryClickEvent> action = holder.actions.get(event.getRawSlot());
        if (action != null) action.accept(event);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MarketHolder) event.setCancelled(true);
    }

    // ------------------------------------------------------------------
    // 1. Vista principal — Catálogo de Ventas (SELL)
    // ------------------------------------------------------------------

    public void openMarket(Player p, String category, int page, String query) {
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().denyIfServiceLocked(p)) {
            return;
        }
        MarketHolder gui = createScreen();
        String saldo = TextUtil.formatSoles(plugin.eco().getBalance(p));
        boolean hasQuery = query != null && !query.isBlank();

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); plugin.phoneGui().openPhoneHome(p); });
        List<String> headerLore = new ArrayList<>();
        headerLore.add("<#CBD5E1>Compra y vende entre jugadores");
        headerLore.add("<#94A3B8>Impuesto 8% · 12% en compras ≥ 25,000 S/");
        if (hasQuery) headerLore.add("<#38BDF8>Filtro activo: <#FACC15>\"" + query + "\"");
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            "<#FACC15><bold>Mercado Chicha · " + saldo + "</bold>", headerLore), null);
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
            "<#38BDF8><bold>🔍 Buscar</bold>",
            List.of("<#CBD5E1>Abre el buscador por texto (ES/EN)", "<#94A3B8>Limpia el filtro eligiendo 'Todo'")),
            e -> { tapSound(p); p.closeInventory(); openSearchDialog(p, category); });

        mountCategoryChips(gui, p, category, hasQuery, chosenCat -> openMarket(p, chosenCat, 0, chosenCat == null ? null : query));

        gui.set(17, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#4ADE80><bold>✋ Vender en mano</bold>",
            List.of("<#CBD5E1>Publica el lote que tienes en la mano", "<#94A3B8>O usa /mercado vender <precio_total> [jugador]")),
            e -> { tapSound(p); p.closeInventory(); openSellDialog(p); });

        // Lista de órdenes SELL visibles para el jugador (paginada)
        List<MarketOrder> orders = plugin.market().listVisibleSellOrders(p.getUniqueId(), category, query);
        int totalPages = Math.max(1, (orders.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageClamped = Math.max(0, Math.min(page, totalPages - 1));
        int from = pageClamped * PAGE_SIZE;
        int to = Math.min(orders.size(), from + PAGE_SIZE);
        boolean all = (category == null || category.isBlank());

        if (orders.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#94A3B8>No hay ventas" + (all && !hasQuery ? "" : " con este filtro"),
                List.of("<#CBD5E1>Sé el primero usando <#4ADE80>✋ Vender en mano<#CBD5E1>.")), null);
        } else {
            int slot = 18;
            for (int i = from; i < to && slot <= 44; i++) {
                final MarketOrder o = orders.get(i);
                ItemStack icon = ItemUtil.deserializeBase64(o.itemBytesB64());
                if (icon == null) icon = ItemUtil.buildItem(o.itemId(), 1);
                setOrderLore(icon, o, p.getUniqueId());
                boolean isOwn = o.sellerUuid() != null && o.sellerUuid().equals(p.getUniqueId());
                gui.set(slot++, icon, e -> {
                    tapSound(p);
                    if (isOwn) openManageMyOrder(p, o.id());
                    else openPurchaseConfirm(p, o.id());
                });
            }
        }

        if (pageClamped > 0) {
            gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Anterior", List.of()),
                e -> { tapSound(p); openMarket(p, category, pageClamped - 1, query); });
        }
        if (pageClamped < totalPages - 1) {
            gui.set(52, ItemUtil.buildGuiIcon("ctm:icon_next", Material.ARROW, "<#8ED5FF>Siguiente ▶", List.of()),
                e -> { tapSound(p); openMarket(p, category, pageClamped + 1, query); });
        }

        int activeTotal = plugin.market().countMyActive(p);
        int maxOrders = plugin.market().getMaxOrders(p);
        gui.set(46, ItemUtil.buildGuiIcon(null, Material.CHEST, "<#4ADE80><bold>📦 Mis Ventas</bold>",
            List.of("<#CBD5E1>Editar precio o retirar tus ventas activas",
                "<#94A3B8>Órdenes activas (SELL+BUY): <#FACC15>" + activeTotal + "/" + maxOrders)),
            e -> { tapSound(p); openMySales(p); });
        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.ENDER_CHEST, "<#FACC15><bold>📥 Recompensas</bold>",
            List.of("<#CBD5E1>Abrir tu buzón de ítems (/recompensas)")),
            e -> { tapSound(p); plugin.gui().openRecompensas(p); });
        gui.set(50, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK, "<#38BDF8><bold>🔮 Encargos (BUY)</bold>",
            List.of("<#CBD5E1>Ver encargos activos, entregar ítems o pedir",
                "<#94A3B8>Escrow seguro · entregas parciales al instante")),
            e -> { tapSound(p); openBuyOrders(p, null, 0, null); });

        mountNavBar(gui, p, () -> plugin.phoneGui().openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    private void setOrderLore(ItemStack icon, MarketOrder o, UUID viewerUuid) {
        var meta = icon.getItemMeta();
        if (meta == null) return;
        double total = o.unitPrice();
        String rem = formatRemaining(o.expiresAt());
        boolean forMe = MarketManager.isPrivateOfferForViewer(viewerUuid, o.targetUuid());
        boolean isOwn = o.sellerUuid() != null && o.sellerUuid().equals(viewerUuid);
        List<Component> lore = new ArrayList<>();
        if (forMe) {
            meta.displayName(TextUtil.mm("<#E879F9><bold>★ " + o.qtyTotal() + "× " + o.itemId() + "</bold>"));
            meta.setEnchantmentGlintOverride(true);
            lore.add(TextUtil.mm("<#E879F9><bold>★ Oferta privada para ti</bold>"));
            lore.add(TextUtil.mm("<#CBD5E1>Precio total del lote: <#4ADE80>" + formatPreciseSoles(total)));
            lore.add(TextUtil.mm("<#CBD5E1>Vendedor: <#38BDF8>" + o.sellerName()));
            lore.add(TextUtil.mm("<#CBD5E1>Tiempo restante: <#94A3B8>" + rem));
            lore.add(TextUtil.mm("<#4ADE80>▸ Clic para comprar todo el lote"));
        } else if (isOwn && o.isPrivate()) {
            meta.displayName(TextUtil.mm("<#E879F9>🔒 <#FACC15><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>"));
            lore.add(TextUtil.mm("<#E879F9>🔒 Oferta privada para: <#FACC15>" + recipientLabel(o)));
            lore.add(TextUtil.mm("<#CBD5E1>Precio total del lote: <#4ADE80>" + formatPreciseSoles(total)));
            lore.add(TextUtil.mm("<#CBD5E1>Tiempo restante: <#94A3B8>" + rem));
            lore.add(TextUtil.mm("<#FACC15>▸ Clic para gestionar (editar precio / retirar)"));
        } else {
            meta.displayName(TextUtil.mm("<#FACC15><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>"));
            lore.add(TextUtil.mm("<#CBD5E1>Precio total del lote: <#4ADE80>" + formatPreciseSoles(total)));
            lore.add(TextUtil.mm("<#CBD5E1>Vendedor: <#38BDF8>" + o.sellerName()));
            lore.add(TextUtil.mm("<#CBD5E1>Tiempo restante: <#94A3B8>" + rem));
            lore.add(TextUtil.mm(isOwn
                ? "<#FACC15>▸ Clic para gestionar (editar precio / retirar)"
                : "<#4ADE80>▸ Clic para comprar todo el lote"));
        }
        meta.lore(lore);
        icon.setItemMeta(meta);
    }

    // ------------------------------------------------------------------
    // Confirmación de compra (SELL)
    // ------------------------------------------------------------------

    private void openPurchaseConfirm(Player p, long orderId) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status())) {
            p.sendMessage(TextUtil.msg("<#F87171>Esa orden ya no está disponible."));
            openMarket(p, null, 0, null);
            return;
        }
        MarketOrder o = opt.get();
        if (!MarketManager.isOrderVisibleTo(p.getUniqueId(), o.sellerUuid(), o.targetUuid())) {
            p.sendMessage(TextUtil.msg("<#F87171>Esta es una oferta privada reservada para otro jugador."));
            openMarket(p, null, 0, null);
            return;
        }
        if (o.sellerUuid() != null && o.sellerUuid().equals(p.getUniqueId())) {
            openManageMyOrder(p, orderId);
            return;
        }
        MarketHolder gui = createScreen();
        double total = o.unitPrice();
        double taxRate = o.taxRate();
        double net = MarketManager.computeNetToSeller(total, taxRate);

        ItemStack icon = ItemUtil.deserializeBase64(o.itemBytesB64());
        if (icon == null) icon = ItemUtil.buildItem(o.itemId(), o.qtyTotal());

        List<String> infoLore = new ArrayList<>();
        if (MarketManager.isPrivateOfferForViewer(p.getUniqueId(), o.targetUuid())) {
            infoLore.add("<#E879F9><bold>★ Oferta privada para ti</bold>");
        }
        infoLore.add("<#CBD5E1>Vendedor: <#38BDF8>" + o.sellerName());
        infoLore.add("<#CBD5E1>Precio total: <#FACC15>" + TextUtil.formatSoles(total));
        infoLore.add("<#CBD5E1>El vendedor recibe: <#4ADE80>" + TextUtil.formatSoles(net) + " <#94A3B8>(impuesto " + String.format(Locale.US, "%.0f%%", taxRate * 100.0) + ")");

        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.CHEST,
            "<#FACC15><bold>Confirmar Compra</bold>",
            List.of("<#CBD5E1>Revisa el lote y el precio total antes de confirmar")), null);
        gui.set(13, icon, null);
        gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#F8FAFC><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>",
            infoLore), null);
        gui.set(30, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.EMERALD,
            "<#4ADE80><bold>✓ Confirmar compra</bold>",
            List.of("<#CBD5E1>Paga " + formatPreciseSoles(total) + " y recibe el lote")),
            e -> { tapSound(p); p.closeInventory(); plugin.market().buySellOrder(p, orderId); });
        gui.set(32, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cancelar</bold>", List.of("<#94A3B8>Volver al catálogo")),
            e -> { tapSound(p); openMarket(p, null, 0, null); });

        mountNavBar(gui, p, () -> openMarket(p, null, 0, null));
        p.openInventory(gui.inv);
    }

    // ------------------------------------------------------------------
    // ------------------------------------------------------------------
    // 2. Catálogo de Encargos Activos (BUY) + Entrega rápida
    // ------------------------------------------------------------------

    public void openBuyOrders(Player p, String category, int page, String query) {
        MarketHolder gui = createScreen();
        String saldo = TextUtil.formatSoles(plugin.eco().getBalance(p));
        boolean hasQuery = query != null && !query.isBlank();

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Ventas", List.of()),
            e -> { tapSound(p); openMarket(p, null, 0, null); });

        List<String> headerLore = new ArrayList<>();
        headerLore.add("<#CBD5E1>Entrega ítems puros y cobra S/ al instante");
        headerLore.add("<#94A3B8>Comisión 8% base · 12% en encargos ≥ 25,000 S/");
        if (hasQuery) headerLore.add("<#38BDF8>Filtro activo: <#FACC15>\"" + query + "\"");
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.WRITABLE_BOOK,
            "<#38BDF8><bold>Encargos (BUY) · " + saldo + "</bold>", headerLore), null);

        gui.set(8, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
            "<#38BDF8><bold>🔍 Buscar encargo</bold>",
            List.of("<#CBD5E1>Filtra encargos activos por texto (ES/EN)", "<#94A3B8>Limpia el filtro eligiendo 'Todo'")),
            e -> { tapSound(p); p.closeInventory(); openBuySearchDialog(p, category); });

        mountCategoryChips(gui, p, category, hasQuery,
            chosenCat -> openBuyOrders(p, chosenCat, 0, chosenCat == null ? null : query));

        gui.set(17, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#38BDF8><bold>➕ Nuevo Encargo</bold>",
            List.of("<#CBD5E1>Pide cualquier ítem de Survival con S/ en custodia",
                "<#94A3B8>O usa /mercado encargar <item> <cant> <total>")),
            e -> { tapSound(p); openCatalogSelector(p, null, 0, null); });

        List<MarketOrder> orders = plugin.market().listActiveBuyOrders(category, query);
        int totalPages = Math.max(1, (orders.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageClamped = Math.max(0, Math.min(page, totalPages - 1));
        int from = pageClamped * PAGE_SIZE;
        int to = Math.min(orders.size(), from + PAGE_SIZE);
        boolean all = (category == null || category.isBlank());

        if (orders.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#94A3B8>No hay encargos activos" + (all && !hasQuery ? "" : " con este filtro"),
                List.of("<#CBD5E1>Pulsa aquí o en <#38BDF8>➕ Nuevo Encargo <#CBD5E1>para crear uno.")),
                e -> { tapSound(p); openCatalogSelector(p, null, 0, null); });
        } else {
            int slot = 18;
            for (int i = from; i < to && slot <= 44; i++) {
                final MarketOrder o = orders.get(i);
                ItemStack icon = ItemUtil.buildItem(o.itemId(), 1);
                boolean isOwn = o.buyerUuid() != null && o.buyerUuid().equals(p.getUniqueId());
                setBuyOrderLore(icon, o, isOwn);
                final int curPage = pageClamped;
                gui.set(slot++, icon, e -> {
                    tapSound(p);
                    if (isOwn) {
                        openMyBuyOrders(p);
                    } else {
                        handleQuickDeliverClick(p, o.id(), category, curPage, query);
                    }
                });
            }
        }

        if (pageClamped > 0) {
            gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Anterior", List.of()),
                e -> { tapSound(p); openBuyOrders(p, category, pageClamped - 1, query); });
        }
        if (pageClamped < totalPages - 1) {
            gui.set(52, ItemUtil.buildGuiIcon("ctm:icon_next", Material.ARROW, "<#8ED5FF>Siguiente ▶", List.of()),
                e -> { tapSound(p); openBuyOrders(p, category, pageClamped + 1, query); });
        }

        int activeTotal = plugin.market().countMyActive(p);
        int maxOrders = plugin.market().getMaxOrders(p);
        gui.set(46, ItemUtil.buildGuiIcon(null, Material.BOOK, "<#38BDF8><bold>📋 Mis Encargos</bold>",
            List.of("<#CBD5E1>Ver progreso, escrow y cancelar encargos",
                "<#94A3B8>Órdenes activas (SELL+BUY): <#FACC15>" + activeTotal + "/" + maxOrders)),
            e -> { tapSound(p); openMyBuyOrders(p); });
        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.ENDER_CHEST, "<#FACC15><bold>📥 Recompensas</bold>",
            List.of("<#CBD5E1>Reclama aquí los ítems entregados a tus encargos")),
            e -> { tapSound(p); plugin.gui().openRecompensas(p); });
        gui.set(50, ItemUtil.buildGuiIcon(null, Material.CHEST, "<#4ADE80><bold>🛒 Ventas (SELL)</bold>",
            List.of("<#CBD5E1>Volver al catálogo de ventas directas")),
            e -> { tapSound(p); openMarket(p, null, 0, null); });

        mountNavBar(gui, p, () -> openMarket(p, null, 0, null));
        p.openInventory(gui.inv);
    }

    private void setBuyOrderLore(ItemStack icon, MarketOrder o, boolean isOwn) {
        var meta = icon.getItemMeta();
        if (meta == null) return;
        int delivered = Math.max(0, o.qtyTotal() - o.qtyRemaining());
        int pct = o.qtyTotal() > 0 ? (int) Math.round((delivered * 100.0) / o.qtyTotal()) : 0;
        String buyer = (o.buyerName() == null || o.buyerName().isBlank()) ? "Jugador" : o.buyerName();
        String rem = formatRemaining(o.expiresAt());

        meta.displayName(TextUtil.mm("<#38BDF8><bold>Encargo: " + o.qtyRemaining() + "× " + o.itemId() + "</bold>"));
        meta.lore(List.of(
            TextUtil.mm("<#CBD5E1>Progreso: <#4ADE80>" + delivered + "/" + o.qtyTotal()
                + " <#94A3B8>(" + pct + "%) · Faltan <#FACC15>" + o.qtyRemaining()),
            TextUtil.mm("<#CBD5E1>Precio unitario: <#4ADE80>" + formatPreciseSoles(o.unitPrice()) + " /u"),
            TextUtil.mm("<#CBD5E1>Escrow restante: <#FACC15>" + formatPreciseSoles(o.escrowSoles())
                + " <#94A3B8>(comisión " + formatPct(o.taxRate()) + ")"),
            TextUtil.mm("<#CBD5E1>Comprador: <#38BDF8>" + buyer),
            TextUtil.mm("<#CBD5E1>Tiempo restante: <#94A3B8>" + rem),
            TextUtil.mm(isOwn
                ? "<#FACC15>▸ Tu encargo (clic para gestionar)"
                : "<#4ADE80>▸ Clic para entregar ítems y cobrar")
        ));
        icon.setItemMeta(meta);
    }

    private void handleQuickDeliverClick(Player p, long orderId, String backCat, int backPage, String backQuery) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status()) || !"BUY".equals(opt.get().orderType())) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Ese encargo ya no está activo."));
            openBuyOrders(p, backCat, backPage, backQuery);
            return;
        }
        MarketOrder o = opt.get();
        if (o.buyerUuid() != null && o.buyerUuid().equals(p.getUniqueId())) {
            openMyBuyOrders(p);
            return;
        }
        int available = plugin.market().countPristineItems(p, o.itemId());
        if (available <= 0) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>No tienes unidades puras de <#FACC15>" + o.itemId()
                + " <#F87171>en tu inventario."));
            p.sendMessage(TextUtil.msg("<#94A3B8>Requisitos de pureza: <#CBD5E1>100% durabilidad, "
                + "0 encantamientos, sin renombre de yunque y Shulker Box totalmente vacía."));
            return;
        }
        openDeliverConfirm(p, orderId, backCat, backPage, backQuery);
    }

    private void openDeliverConfirm(Player p, long orderId, String backCat, int backPage, String backQuery) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status()) || !"BUY".equals(opt.get().orderType())) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Ese encargo ya no está activo."));
            openBuyOrders(p, backCat, backPage, backQuery);
            return;
        }
        MarketOrder o = opt.get();
        int available = plugin.market().countPristineItems(p, o.itemId());
        if (available <= 0) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Ya no tienes ítems puros compatibles en tu inventario."));
            openBuyOrders(p, backCat, backPage, backQuery);
            return;
        }

        int deliverAllQty = Math.min(available, o.qtyRemaining());
        double grossAll = MarketManager.computeGrossForDelivery(
            deliverAllQty, o.qtyRemaining(), o.escrowSoles(), o.unitPrice());
        double netAll = MarketManager.computeNetToSeller(grossAll, o.taxRate());
        double commissionAll = Math.max(0.0, grossAll - netAll);
        String taxPct = formatPct(o.taxRate());
        int deliveredSoFar = Math.max(0, o.qtyTotal() - o.qtyRemaining());

        MarketHolder gui = createScreen();
        ItemStack icon = ItemUtil.buildItem(o.itemId(), Math.min(64, deliverAllQty));

        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.WRITABLE_BOOK,
            "<#38BDF8><bold>Confirmar Entrega a Encargo</bold>",
            List.of("<#CBD5E1>Entrega todo de una vez o elige una cantidad personalizada")), null);
        gui.set(13, icon, null);
        gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#F8FAFC><bold>Pedido de " + o.buyerName() + " · " + o.itemId() + "</bold>",
            List.of(
                "<#CBD5E1>Progreso actual: <#4ADE80>" + deliveredSoFar + "/" + o.qtyTotal()
                    + " <#94A3B8>(faltan <#FACC15>" + o.qtyRemaining() + "<#94A3B8>)",
                "<#CBD5E1>Ítems puros en tu inventario: <#38BDF8>" + available,
                "<#CBD5E1>Bruto por <#FACC15>" + deliverAllQty + "×<#CBD5E1>: <#FACC15>" + formatPreciseSoles(grossAll),
                "<#CBD5E1>Comisión (" + taxPct + "): <#F87171>-" + formatPreciseSoles(commissionAll),
                "<#CBD5E1>Cobras neto: <#4ADE80><bold>" + formatPreciseSoles(netAll) + "</bold>"
            )), null);

        gui.set(29, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.EMERALD,
            "<#4ADE80><bold>✓ Entregar todo (" + deliverAllQty + "×)</bold>",
            List.of(
                "<#CBD5E1>Bruto: <#FACC15>" + formatPreciseSoles(grossAll),
                "<#CBD5E1>Comisión (" + taxPct + "): <#F87171>-" + formatPreciseSoles(commissionAll),
                "<#CBD5E1>Recibes neto: <#4ADE80>" + formatPreciseSoles(netAll)
            )),
            e -> {
                tapSound(p);
                p.closeInventory();
                plugin.market().deliverToBuyOrder(p, orderId, deliverAllQty);
            });

        gui.set(31, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
            "<#38BDF8><bold>✎ Cantidad personalizada…</bold>",
            List.of(
                "<#CBD5E1>Elige cuántas unidades entregar (1 – " + deliverAllQty + ")",
                "<#94A3B8>Muestra desglose bruto, comisión (" + taxPct + ") y neto"
            )),
            e -> {
                tapSound(p);
                p.closeInventory();
                openDeliverCustomQtyDialog(p, orderId, deliverAllQty);
            });

        gui.set(33, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cancelar</bold>", List.of("<#94A3B8>Volver a Encargos")),
            e -> { tapSound(p); openBuyOrders(p, backCat, backPage, backQuery); });

        mountNavBar(gui, p, () -> openBuyOrders(p, backCat, backPage, backQuery));
        p.openInventory(gui.inv);
    }

    private void openDeliverCustomQtyDialog(Player p, long orderId, int maxDeliverable) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status()) || !"BUY".equals(opt.get().orderType())) {
            p.sendMessage(TextUtil.msg("<#F87171>Ese encargo ya no está activo."));
            return;
        }
        MarketOrder o = opt.get();
        double unitGross = o.unitPrice();
        double unitNet = MarketManager.computeNetToSeller(unitGross, o.taxRate());
        double unitFee = Math.max(0.0, unitGross - unitNet);
        double maxGross = MarketManager.computeGrossForDelivery(
            maxDeliverable, o.qtyRemaining(), o.escrowSoles(), o.unitPrice());
        double maxNet = MarketManager.computeNetToSeller(maxGross, o.taxRate());
        double maxFee = Math.max(0.0, maxGross - maxNet);
        String taxPct = formatPct(o.taxRate());

        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Entregar a Encargo</bold> <#94A3B8>· " + o.itemId()))
                .canCloseWithEscape(true).pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Disponible para entregar: <#FACC15>1 – " + maxDeliverable + " u. <#94A3B8>(de " + o.qtyRemaining() + " restantes)\n"
                    + "<#CBD5E1>Por unidad: Bruto <#FACC15>" + formatPreciseSoles(unitGross)
                    + " <#94A3B8>· Comisión (" + taxPct + ") <#F87171>-" + formatPreciseSoles(unitFee)
                    + " <#94A3B8>· Neto <#4ADE80>" + formatPreciseSoles(unitNet) + "\n"
                    + "<#CBD5E1>Por " + maxDeliverable + " u.: Bruto <#FACC15>" + formatPreciseSoles(maxGross)
                    + " <#94A3B8>· Comisión <#F87171>-" + formatPreciseSoles(maxFee)
                    + " <#94A3B8>· Neto <#4ADE80>" + formatPreciseSoles(maxNet)))))
                .inputs(List.of(DialogInput.text("cantidad", TextUtil.mm("<#38BDF8>Cantidad a entregar (1 – " + maxDeliverable + ")"))
                    .width(200).initial(String.valueOf(maxDeliverable)).maxLength(6).build()))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Entregar y cobrar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String raw = view.getText("cantidad");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            try {
                                int qty = Integer.parseInt(raw == null ? "0" : raw.trim());
                                if (qty < 1 || qty > maxDeliverable) {
                                    p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Ingresa una cantidad entre 1 y " + maxDeliverable + "."));
                                    return;
                                }
                                plugin.market().deliverToBuyOrder(p, orderId, qty);
                            } catch (NumberFormatException ex) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Cantidad inválida. Ingresa un número entero."));
                            }
                        });
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build())));
        p.showDialog(dialog);
    }

    // ------------------------------------------------------------------
    // 3. Crear Encargo ("Nuevo Encargo") — Selector de catálogo + Dialog
    // ------------------------------------------------------------------

    public void openCatalogSelector(Player p, String category, int page, String query) {
        MarketHolder gui = createScreen();
        int rank = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();
        int minRareRank = plugin.economyConfig().marketMinRankForRareOrders();
        int activeTotal = plugin.market().countMyActive(p);
        int maxOrders = plugin.market().getMaxOrders(p);
        boolean hasQuery = query != null && !query.isBlank();

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Encargos", List.of()),
            e -> { tapSound(p); openBuyOrders(p, null, 0, null); });

        List<String> headerLore = new ArrayList<>();
        headerLore.add("<#CBD5E1>Elige qué ítem de Survival deseas encargar");
        headerLore.add("<#94A3B8>Órdenes activas (SELL+BUY): <#FACC15>" + activeTotal + "/" + maxOrders);
        if (hasQuery) headerLore.add("<#38BDF8>Búsqueda: <#FACC15>\"" + query + "\"");
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.COMPASS,
            "<#38BDF8><bold>Nuevo Encargo · Catálogo</bold>", headerLore), null);

        gui.set(8, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
            "<#38BDF8><bold>🔍 Buscar ítem</bold>",
            List.of("<#CBD5E1>Busca en Español o Inglés (ej. diamante, cobalto)",
                "<#94A3B8>Limpia el filtro eligiendo 'Todo'")),
            e -> { tapSound(p); p.closeInventory(); openCatalogSearchDialog(p, category); });

        mountCategoryChips(gui, p, category, hasQuery,
            chosenCat -> openCatalogSelector(p, chosenCat, 0, chosenCat == null ? null : query));

        gui.set(17, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#4ADE80><bold>✋ Encargar ítem en mano</bold>",
            List.of("<#CBD5E1>Pide más unidades del ítem que sostienes",
                "<#94A3B8>Respeta blacklist y requisitos de rango")),
            e -> {
                tapSound(p);
                handleOrderHandShortcut(p, rank, minRareRank, activeTotal, maxOrders);
            });

        Set<String> liveBl = Set.copyOf(plugin.economyConfig().marketBlacklist());
        List<CatalogEntry> entries = plugin.market().catalog().listBuyable(category, query, liveBl);
        int totalPages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int pageClamped = Math.max(0, Math.min(page, totalPages - 1));
        int from = pageClamped * PAGE_SIZE;
        int to = Math.min(entries.size(), from + PAGE_SIZE);

        if (entries.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#94A3B8>Sin coincidencias en el catálogo",
                List.of("<#CBD5E1>Prueba otro término o pulsa <#4ADE80>Todo<#CBD5E1>.")), null);
        } else {
            int slot = 18;
            for (int i = from; i < to && slot <= 44; i++) {
                final CatalogEntry entry = entries.get(i);
                final boolean rareLocked = MarketManager.isRareItem(entry.itemId()) && rank < minRareRank;
                ItemStack icon = ItemUtil.buildItem(entry.itemId(), 1);
                var meta = icon.getItemMeta();
                if (meta != null) {
                    if (rareLocked) {
                        meta.displayName(TextUtil.mm("<#F87171><bold>🔒 " + entry.itemId() + "</bold>"));
                        meta.lore(List.of(
                            TextUtil.mm("<#F87171>Requiere Rango N" + minRareRank + " (Chasqui / Hidalgo)"),
                            TextUtil.mm("<#94A3B8>Asciende en /rangos para encargar ítems raros")
                        ));
                    } else {
                        List<String> lore = new ArrayList<>();
                        lore.add("<#CBD5E1>Categoría: <#94A3B8>" + categoryLabel(entry.category()));
                        if (MarketManager.isRareItem(entry.itemId())) {
                            lore.add("<#FACC15>★ Ítem raro (Rango N" + minRareRank + "+ verificado)");
                        }
                        lore.add("<#4ADE80>▸ Clic para fijar cantidad y escrow");
                        meta.displayName(TextUtil.mm("<#38BDF8><bold>" + entry.itemId() + "</bold>"));
                        meta.lore(lore.stream().map(TextUtil::mm).toList());
                    }
                    icon.setItemMeta(meta);
                }
                gui.set(slot++, icon, e -> {
                    if (rareLocked) {
                        denySound(p);
                        p.sendMessage(TextUtil.msg("<#F87171>Requiere <#FACC15>Rango N" + minRareRank
                            + " <#F87171>para encargar ítems raros."));
                        return;
                    }
                    if (plugin.market().countMyActive(p) >= plugin.market().getMaxOrders(p)) {
                        denySound(p);
                        p.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu tope de <#FACC15>" + maxOrders
                            + " <#F87171>órdenes activas (ventas + encargos)."));
                        return;
                    }
                    tapSound(p);
                    p.closeInventory();
                    openCreateBuyOrderDialog(p, entry.itemId());
                });
            }
        }

        if (pageClamped > 0) {
            gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Anterior", List.of()),
                e -> { tapSound(p); openCatalogSelector(p, category, pageClamped - 1, query); });
        }
        if (pageClamped < totalPages - 1) {
            gui.set(52, ItemUtil.buildGuiIcon("ctm:icon_next", Material.ARROW, "<#8ED5FF>Siguiente ▶", List.of()),
                e -> { tapSound(p); openCatalogSelector(p, category, pageClamped + 1, query); });
        }

        gui.set(46, ItemUtil.buildGuiIcon(null, Material.BOOK, "<#38BDF8><bold>📋 Mis Encargos</bold>",
            List.of("<#CBD5E1>Ver tus encargos activos")),
            e -> { tapSound(p); openMyBuyOrders(p); });
        gui.set(50, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#CBD5E1>Página <#FACC15>" + (pageClamped + 1) + "/" + totalPages,
            List.of("<#94A3B8>" + entries.size() + " ítems disponibles para encargar")), null);

        mountNavBar(gui, p, () -> openBuyOrders(p, null, 0, null));
        p.openInventory(gui.inv);
    }

    private void handleOrderHandShortcut(Player p, int rank, int minRareRank, int activeTotal, int maxOrders) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Sostén un ítem en tu mano principal o elígelo del catálogo."));
            return;
        }
        String custom = ItemUtil.getCustomId(hand);
        String key = custom != null ? custom : "minecraft:" + hand.getType().name().toLowerCase(Locale.ROOT);
        if (!plugin.market().isAllowedCatalogKey(key)) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Ese ítem no está permitido para encargos (usa ventas directas si tiene variantes/encantamientos)."));
            return;
        }
        if (MarketManager.isRareItem(key) && rank < minRareRank) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Requiere <#FACC15>Rango N" + minRareRank + " <#F87171>para encargar ítems raros."));
            return;
        }
        if (activeTotal >= maxOrders) {
            denySound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu tope de <#FACC15>" + maxOrders
                + " <#F87171>órdenes activas (ventas + encargos)."));
            return;
        }
        p.closeInventory();
        openCreateBuyOrderDialog(p, key);
    }

    public void openCreateBuyOrderDialog(Player p, String catalogKey) {
        String saldo = TextUtil.formatSoles(plugin.eco().getBalance(p));
        double maxPrice = plugin.economyConfig().marketMaxPriceSoles();

        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Nuevo Encargo</bold> <#94A3B8>· " + catalogKey))
                .canCloseWithEscape(true).pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Ítem solicitado: <#38BDF8><bold>" + catalogKey + "</bold> <#94A3B8>· Tu saldo: <#4ADE80>" + saldo + "\n"
                    + "<#CBD5E1>Precio total permitido: <#FACC15>mayor a 0 S/ – " + TextUtil.formatSoles(maxPrice) + "\n"
                    + "<#FACC15>⚠ El monto total quedará congelado inmediatamente en custodia (escrow) por 72h.\n"
                    + "<#94A3B8>Los entregadores cobran al instante (menos 8% / 12% comisión) y recibes los ítems en /recompensas."))))
                .inputs(List.of(
                    DialogInput.text("cantidad", TextUtil.mm("<#38BDF8>Cantidad total (1 – 1,728)"))
                        .width(200).initial("64").maxLength(6).build(),
                    DialogInput.text("precio_total", TextUtil.mm("<#FACC15>Precio total a congelar en S/"))
                        .width(200).initial("500").maxLength(12).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Publicar y congelar S/</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String rawQty = view.getText("cantidad");
                        String rawTotal = view.getText("precio_total");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            try {
                                int qty = Integer.parseInt(rawQty == null ? "0" : rawQty.trim());
                                double total = Double.parseDouble(rawTotal == null ? "0" : rawTotal.trim().replace(",", "."));
                                plugin.market().createBuyOrder(p, catalogKey, qty, total);
                            } catch (NumberFormatException ex) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Cantidad o precio inválido. Usa solo números (ej. 64 y 500)."));
                            }
                        });
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build())));
        p.showDialog(dialog);
    }

    // ------------------------------------------------------------------
    // 4. Mis Ventas y Mis Encargos (contador unificado SELL + BUY)
    // ------------------------------------------------------------------

    public void openMySales(Player p) {
        MarketHolder gui = createScreen();
        int maxOrders = plugin.market().getMaxOrders(p);
        List<MarketOrder> mySales = plugin.market().listMyActiveSellOrders(p);
        List<MarketOrder> myBuys = plugin.market().listMyActiveBuyOrders(p);
        int activeTotal = mySales.size() + myBuys.size();

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Ventas", List.of()),
            e -> { tapSound(p); openMarket(p, null, 0, null); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            "<#FACC15><bold>Mis Ventas</bold> <#94A3B8>(" + activeTotal + "/" + maxOrders + " activas)",
            List.of(
                "<#CBD5E1>Ventas activas: <#4ADE80>" + mySales.size() + " <#94A3B8>· Encargos activos: <#38BDF8>" + myBuys.size(),
                "<#94A3B8>Edita el precio o retira tus publicaciones activas"
            )), null);

        if (mySales.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#94A3B8>No tienes publicaciones activas",
                List.of("<#CBD5E1>Publica con <#4ADE80>✋ Vender en mano<#CBD5E1> o <#FACC15>/mercado vender <precio> [jugador]<#CBD5E1>.")), null);
        } else {
            int slot = 18;
            for (MarketOrder o : mySales) {
                if (slot > 44) break;
                String rem = formatRemaining(o.expiresAt());
                ItemStack icon = ItemUtil.deserializeBase64(o.itemBytesB64());
                if (icon == null) icon = ItemUtil.buildItem(o.itemId(), 1);
                final long oid = o.id();
                var meta = icon.getItemMeta();
                if (meta != null) {
                    meta.displayName(TextUtil.mm((o.isPrivate() ? "<#E879F9>🔒 " : "") + "<#FACC15><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>"));
                    List<Component> lore = new ArrayList<>();
                    lore.add(TextUtil.mm("<#CBD5E1>Precio total del lote: <#4ADE80>" + formatPreciseSoles(o.unitPrice())));
                    if (o.isPrivate()) {
                        lore.add(TextUtil.mm("<#E879F9>🔒 Oferta privada para: <#FACC15>" + recipientLabel(o)));
                    } else {
                        lore.add(TextUtil.mm("<#94A3B8>Visibilidad: Pública"));
                    }
                    lore.add(TextUtil.mm("<#CBD5E1>Expira en: <#94A3B8>" + rem));
                    lore.add(TextUtil.mm("<#38BDF8>▸ Clic Izq.: Gestionar (editar precio / retirar)"));
                    lore.add(TextUtil.mm("<#FACC15>▸ Shift + Clic Izq.: Editar precio rápido"));
                    lore.add(TextUtil.mm("<#F87171>▸ Clic Der.: Retirar publicación"));
                    meta.lore(lore);
                    icon.setItemMeta(meta);
                }
                gui.set(slot++, icon, e -> {
                    tapSound(p);
                    if (e.isRightClick()) {
                        if (plugin.market().withdrawSellOrder(p, oid)) {
                            openMySales(p);
                        }
                    } else if (e.isShiftClick()) {
                        p.closeInventory();
                        openEditPriceDialog(p, oid);
                    } else {
                        openManageMyOrder(p, oid);
                    }
                });
            }
        }

        gui.set(46, ItemUtil.buildGuiIcon(null, Material.BOOK, "<#38BDF8><bold>📋 Ver Mis Encargos</bold>",
            List.of("<#CBD5E1>Tienes <#38BDF8>" + myBuys.size() + " <#CBD5E1>encargo(s) activo(s)")),
            e -> { tapSound(p); openMyBuyOrders(p); });
        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.ENDER_CHEST, "<#FACC15><bold>📥 Recompensas</bold>",
            List.of("<#CBD5E1>Abrir tu buzón de ítems (/recompensas)")),
            e -> { tapSound(p); plugin.gui().openRecompensas(p); });
        gui.set(50, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK, "<#38BDF8><bold>🔮 Ir a Encargos</bold>",
            List.of("<#CBD5E1>Abrir catálogo de encargos (BUY)")),
            e -> { tapSound(p); openBuyOrders(p, null, 0, null); });

        mountNavBar(gui, p, () -> openMarket(p, null, 0, null));
        p.openInventory(gui.inv);
    }

    private void openManageMyOrder(Player p, long orderId) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status())
                || opt.get().sellerUuid() == null
                || !opt.get().sellerUuid().equals(p.getUniqueId())) {
            p.sendMessage(TextUtil.msg("<#F87171>Esa publicación ya no está activa."));
            openMySales(p);
            return;
        }
        MarketOrder o = opt.get();
        MarketHolder gui = createScreen();
        double total = o.unitPrice();
        double taxRate = MarketManager.computeTaxRate(total, plugin.economyConfig().marketBaseTaxRate(),
            plugin.economyConfig().marketLuxuryTaxRate(), plugin.economyConfig().marketLuxuryThresholdSoles());
        double net = MarketManager.computeNetToSeller(total, taxRate);
        String rem = formatRemaining(o.expiresAt());

        ItemStack icon = ItemUtil.deserializeBase64(o.itemBytesB64());
        if (icon == null) icon = ItemUtil.buildItem(o.itemId(), o.qtyTotal());

        List<String> infoLore = new ArrayList<>();
        if (o.isPrivate()) {
            infoLore.add("<#E879F9>🔒 Oferta privada para: <#FACC15>" + recipientLabel(o));
        } else {
            infoLore.add("<#94A3B8>Visibilidad: Pública");
        }
        infoLore.add("<#CBD5E1>Precio total del lote: <#FACC15>" + formatPreciseSoles(total));
        infoLore.add("<#CBD5E1>Recibirás neto: <#4ADE80>" + formatPreciseSoles(net) + " <#94A3B8>(impuesto " + formatPct(taxRate) + ")");
        infoLore.add("<#CBD5E1>Expira en: <#94A3B8>" + rem);

        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            "<#FACC15><bold>Gestionar Publicación</bold>",
            List.of("<#CBD5E1>Edita el precio en S/ o retira el ítem sin riesgo")), null);
        gui.set(13, icon, null);
        gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#F8FAFC><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>",
            infoLore), null);
        gui.set(30, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
            "<#FACC15><bold>✏ Editar precio</bold>",
            List.of(
                "<#CBD5E1>Actual: <#4ADE80>" + formatPreciseSoles(o.unitPrice()),
                "<#94A3B8>Solo modifica el precio (nunca cantidad ni ítem)")),
            e -> { tapSound(p); p.closeInventory(); openEditPriceDialog(p, orderId); });
        gui.set(32, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>↩ Retirar publicación</bold>",
            List.of(
                "<#CBD5E1>Devuelve el ítem a tu inventario",
                "<#94A3B8>Si está lleno, va seguro a /recompensas")),
            e -> {
                tapSound(p);
                plugin.market().withdrawSellOrder(p, orderId);
                openMySales(p);
            });

        mountNavBar(gui, p, () -> openMySales(p));
        p.openInventory(gui.inv);
    }

    public void openMyBuyOrders(Player p) {
        MarketHolder gui = createScreen();
        int maxOrders = plugin.market().getMaxOrders(p);
        List<MarketOrder> mySales = plugin.market().listMyActiveSellOrders(p);
        List<MarketOrder> myBuys = plugin.market().listMyActiveBuyOrders(p);
        int activeTotal = mySales.size() + myBuys.size();

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Encargos", List.of()),
            e -> { tapSound(p); openBuyOrders(p, null, 0, null); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.BOOK,
            "<#38BDF8><bold>Mis Encargos</bold> <#94A3B8>(" + activeTotal + "/" + maxOrders + " activas)",
            List.of(
                "<#CBD5E1>Encargos activos: <#38BDF8>" + myBuys.size() + " <#94A3B8>· Ventas activas: <#4ADE80>" + mySales.size(),
                "<#94A3B8>El tope de tu rango suma ventas + encargos"
            )), null);
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#38BDF8><bold>➕ Nuevo Encargo</bold>",
            List.of("<#CBD5E1>Crear un nuevo encargo desde el catálogo")),
            e -> { tapSound(p); openCatalogSelector(p, null, 0, null); });

        if (myBuys.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#94A3B8>No tienes encargos activos",
                List.of("<#CBD5E1>Crea uno con <#38BDF8>➕ Nuevo Encargo <#CBD5E1>o <#FACC15>/mercado encargar<#CBD5E1>.")),
                e -> { tapSound(p); openCatalogSelector(p, null, 0, null); });
        } else {
            int slot = 18;
            for (MarketOrder o : myBuys) {
                if (slot > 44) break;
                int delivered = Math.max(0, o.qtyTotal() - o.qtyRemaining());
                int pct = o.qtyTotal() > 0 ? (int) Math.round((delivered * 100.0) / o.qtyTotal()) : 0;
                String rem = formatRemaining(o.expiresAt());
                ItemStack icon = ItemUtil.buildItem(o.itemId(), 1);
                final long oid = o.id();
                var meta = icon.getItemMeta();
                if (meta != null) {
                    meta.displayName(TextUtil.mm("<#38BDF8><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>"));
                    meta.lore(List.of(
                        TextUtil.mm("<#CBD5E1>Progreso: <#4ADE80>" + delivered + "/" + o.qtyTotal()
                            + " <#94A3B8>(" + pct + "%) · Faltan <#FACC15>" + o.qtyRemaining()),
                        TextUtil.mm("<#CBD5E1>Precio unitario: <#94A3B8>" + formatPreciseSoles(o.unitPrice()) + " /u"),
                        TextUtil.mm("<#CBD5E1>Escrow restante: <#FACC15>" + formatPreciseSoles(o.escrowSoles())),
                        TextUtil.mm("<#CBD5E1>Expira en: <#94A3B8>" + rem),
                        TextUtil.mm("<#F87171>▸ Clic para cancelar y reembolsar escrow no consumido")
                    ));
                    icon.setItemMeta(meta);
                }
                gui.set(slot++, icon, e -> { tapSound(p); openCancelBuyConfirm(p, oid); });
            }
        }

        gui.set(46, ItemUtil.buildGuiIcon(null, Material.CHEST, "<#4ADE80><bold>📦 Ver Mis Ventas</bold>",
            List.of("<#CBD5E1>Tienes <#4ADE80>" + mySales.size() + " <#CBD5E1>venta(s) activa(s)")),
            e -> { tapSound(p); openMySales(p); });
        gui.set(48, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.ENDER_CHEST, "<#FACC15><bold>📥 Recompensas</bold>",
            List.of("<#CBD5E1>Reclamar ítems ya entregados (/recompensas)")),
            e -> { tapSound(p); plugin.gui().openRecompensas(p); });
        gui.set(50, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK, "<#38BDF8><bold>🔮 Catálogo de Encargos</bold>",
            List.of("<#CBD5E1>Volver a todos los encargos activos")),
            e -> { tapSound(p); openBuyOrders(p, null, 0, null); });

        mountNavBar(gui, p, () -> openBuyOrders(p, null, 0, null));
        p.openInventory(gui.inv);
    }

    private void openCancelBuyConfirm(Player p, long orderId) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status()) || !"BUY".equals(opt.get().orderType())) {
            p.sendMessage(TextUtil.msg("<#F87171>Ese encargo ya no está activo."));
            openMyBuyOrders(p);
            return;
        }
        MarketOrder o = opt.get();
        int delivered = Math.max(0, o.qtyTotal() - o.qtyRemaining());
        int pct = o.qtyTotal() > 0 ? (int) Math.round((delivered * 100.0) / o.qtyTotal()) : 0;

        MarketHolder gui = createScreen();
        gui.set(4, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BOOK,
            "<#F87171><bold>Cancelar Encargo</bold>",
            List.of("<#CBD5E1>Solo se reembolsará el escrow aún no consumido")), null);
        gui.set(13, ItemUtil.buildItem(o.itemId(), 1), null);
        gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#F8FAFC><bold>" + o.qtyTotal() + "× " + o.itemId() + "</bold>",
            List.of(
                "<#CBD5E1>Entregado hasta ahora: <#4ADE80>" + delivered + "/" + o.qtyTotal() + " <#94A3B8>(" + pct + "%)",
                "<#CBD5E1>Escrow restante a reembolsar: <#FACC15><bold>" + formatPreciseSoles(o.escrowSoles()) + "</bold>",
                "<#94A3B8>Los ítems ya entregados permanecen en tu /recompensas"
            )), null);
        gui.set(30, ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.RED_CONCRETE,
            "<#F87171><bold>✓ Confirmar cancelación</bold>",
            List.of("<#CBD5E1>Recuperar <#FACC15>" + formatPreciseSoles(o.escrowSoles()) + " <#CBD5E1>no consumidos")),
            e -> {
                tapSound(p);
                plugin.market().cancelOrder(p, orderId);
                openMyBuyOrders(p);
            });
        gui.set(32, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#94A3B8><bold>◀ Conservar encargo</bold>", List.of("<#CBD5E1>Volver a Mis Encargos")),
            e -> { tapSound(p); openMyBuyOrders(p); });

        mountNavBar(gui, p, () -> openMyBuyOrders(p));
        p.openInventory(gui.inv);
    }

    // ------------------------------------------------------------------
    // Diálogos nativos (buscar + vender + editar precio)
    // ------------------------------------------------------------------

    private void openSearchDialog(Player p, String category) {
        openGenericSearchDialog(p, "<#38BDF8><bold>Mercado Chicha</bold> <#94A3B8>· Buscar Ventas",
            q -> openMarket(p, category, 0, q));
    }

    private void openBuySearchDialog(Player p, String category) {
        openGenericSearchDialog(p, "<#38BDF8><bold>Encargos (BUY)</bold> <#94A3B8>· Buscar",
            q -> openBuyOrders(p, category, 0, q));
    }

    private void openCatalogSearchDialog(Player p, String category) {
        openGenericSearchDialog(p, "<#38BDF8><bold>Nuevo Encargo</bold> <#94A3B8>· Buscar Ítem", q -> {
            Set<String> liveBl = Set.copyOf(plugin.economyConfig().marketBlacklist());
            List<CatalogEntry> matches = plugin.market().catalog().listBuyable(category, q, liveBl);
            int rank = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();
            int minRare = plugin.economyConfig().marketMinRankForRareOrders();
            if (matches.size() == 1) {
                CatalogEntry only = matches.get(0);
                boolean locked = MarketManager.isRareItem(only.itemId()) && rank < minRare;
                boolean full = plugin.market().countMyActive(p) >= plugin.market().getMaxOrders(p);
                if (!locked && !full) {
                    openCreateBuyOrderDialog(p, only.itemId());
                    return;
                }
            }
            openCatalogSelector(p, category, 0, q);
        });
    }

    private void openGenericSearchDialog(Player p, String titleMm, Consumer<String> onResult) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm(titleMm))
                .canCloseWithEscape(true).pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Escribe un término en Español o Inglés (ej. <#FACC15>diamante<#CBD5E1>, <#38BDF8>cobalto<#CBD5E1>)."))))
                .inputs(List.of(DialogInput.text("busqueda", TextUtil.mm("<#F8FAFC>Buscar ítem")).width(260).maxLength(40).build()))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#38BDF8><bold>Buscar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String q = view.getText("busqueda");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (p.isOnline()) onResult.accept(q == null ? "" : q.trim());
                        });
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build())));
        p.showDialog(dialog);
    }

    public static String resolveSellRecipientInput(String selectedOption, String offlineFallback) {
        String sel = selectedOption == null ? "__PUBLIC__" : selectedOption.trim();
        if (sel.isEmpty() || "__PUBLIC__".equals(sel)) {
            return "";
        }
        if (sel.startsWith("online:")) {
            return sel.substring("online:".length()).trim();
        }
        if ("__OFFLINE__".equals(sel)) {
            return offlineFallback == null ? "" : offlineFallback.trim();
        }
        return sel;
    }

    private void openSellDialog(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            p.sendMessage(TextUtil.msg("<#F87171>Sostén el ítem que quieres vender en la mano principal."));
            return;
        }
        double maxPrice = plugin.economyConfig().marketMaxPriceSoles();
        List<SingleOptionDialogInput.OptionEntry> recipientOptions = new ArrayList<>();
        recipientOptions.add(SingleOptionDialogInput.OptionEntry.create(
            "__PUBLIC__", TextUtil.mm("<#4ADE80>Público (todos)"), true));
        Bukkit.getOnlinePlayers().stream()
            .filter(pl -> !pl.getUniqueId().equals(p.getUniqueId()))
            .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
            .forEach(pl -> recipientOptions.add(SingleOptionDialogInput.OptionEntry.create(
                "online:" + pl.getName(), TextUtil.mm("<#38BDF8>" + pl.getName() + " <#94A3B8>(En línea)"), false)));
        recipientOptions.add(SingleOptionDialogInput.OptionEntry.create(
            "__OFFLINE__", TextUtil.mm("<#FACC15>Otro jugador offline (escribir abajo)"), false));

        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#4ADE80><bold>Mercado Chicha</bold> <#94A3B8>· Vender"))
                .canCloseWithEscape(true).pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Venderás el lote: <#FACC15>" + hand.getAmount() + "× " + displayName(hand) + "\n"
                    + "<#94A3B8>Ingresa el <#CBD5E1>precio total por todo el lote <#94A3B8>(Máx. <#FACC15>" + TextUtil.formatSoles(maxPrice) + "<#94A3B8>).\n"
                    + "<#94A3B8>Elige 'Público' o selecciona un jugador en el selector."))))
                .inputs(List.of(
                    DialogInput.text("precio", TextUtil.mm("<#4ADE80>Precio total del lote (S/)")).width(180).initial("100").maxLength(12).build(),
                    DialogInput.singleOption("destinatario_select", TextUtil.mm("<#38BDF8>Destinatario"), recipientOptions).width(240).build(),
                    DialogInput.text("destinatario_offline", TextUtil.mm("<#94A3B8>Nick offline (solo si elegiste 'Otro jugador')")).width(200).initial("").maxLength(24).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Publicar venta</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String raw = view.getText("precio");
                        String sel = view.getText("destinatario_select");
                        String off = view.getText("destinatario_offline");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            try {
                                double price = Double.parseDouble(raw == null ? "0" : raw.trim().replace(",", "."));
                                ItemStack current = p.getInventory().getItemInMainHand();
                                String targetInput = resolveSellRecipientInput(sel, off);
                                if (targetInput.isEmpty()) {
                                    plugin.market().createSellOrder(p, current, price);
                                } else {
                                    var resolved = plugin.market().resolveKnownPlayer(targetInput);
                                    if (resolved.isEmpty()) {
                                        p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Jugador no encontrado: <#FACC15>" + targetInput
                                            + "<#F87171> (debe estar conectado o haber jugado antes)."));
                                        return;
                                    }
                                    plugin.market().createSellOrder(p, current, price, resolved.get().uuid(), resolved.get().name());
                                }
                            } catch (NumberFormatException ex) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Precio inválido. Ingresa solo números mayores a 0 (ej. 100 o 125.5)."));
                            }
                        });
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build())));
        p.showDialog(dialog);
    }

    private void openEditPriceDialog(Player p, long orderId) {
        var opt = plugin.market().getOrder(orderId);
        if (opt.isEmpty() || !"ACTIVE".equals(opt.get().status())
                || opt.get().sellerUuid() == null
                || !opt.get().sellerUuid().equals(p.getUniqueId())) {
            p.sendMessage(TextUtil.msg("<#F87171>Esa publicación ya no está activa."));
            return;
        }
        MarketOrder o = opt.get();
        var eco = plugin.economyConfig();
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#FACC15><bold>Mercado Chicha</bold> <#94A3B8>· Editar Precio"))
                .canCloseWithEscape(true).pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Editando <#FACC15>" + o.qtyTotal() + "× " + o.itemId() + "\n"
                    + "<#CBD5E1>Precio actual del lote: <#4ADE80>" + formatPreciseSoles(o.unitPrice()) + "\n"
                    + "<#94A3B8>Mín. <#FACC15>0.01 S/ <#94A3B8>· Máx. <#FACC15>" + TextUtil.formatSoles(eco.marketMaxPriceSoles())))))
                .inputs(List.of(
                    DialogInput.text("precio", TextUtil.mm("<#FACC15>Nuevo precio total del lote (S/)"))
                        .width(180).initial(formatRawPrice(o.unitPrice())).maxLength(12).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Guardar precio</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String raw = view.getText("precio");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            try {
                                double newPrice = Double.parseDouble(raw == null ? "0" : raw.trim().replace(",", "."));
                                plugin.market().editSellOrderPrice(p, orderId, newPrice);
                                openMySales(p);
                            } catch (NumberFormatException ex) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Mercado] Precio inválido. Ingresa solo números (ej. 250 o 125.5)."));
                            }
                        });
                    }, ClickCallback.Options.builder().uses(1).build()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build())));
        p.showDialog(dialog);
    }

    private String recipientLabel(MarketOrder o) {
        if (o.targetName() != null && !o.targetName().isBlank()) return o.targetName();
        return o.targetUuid() != null ? o.targetUuid().toString() : "Desconocido";
    }

    private String formatRawPrice(double price) {
        if (Math.abs(price - Math.rint(price)) < 0.005) {
            return String.format(Locale.US, "%.0f", price);
        }
        return String.format(Locale.US, "%.2f", price);
    }

    // ------------------------------------------------------------------
    // Helpers de UI y formato
    // ------------------------------------------------------------------

    private void mountCategoryChips(MarketHolder gui, Player p, String category, boolean hasQuery, Consumer<String> onSelect) {
        int[] chipSlots = {10, 11, 12, 13, 14, 15, 16};
        boolean all = (category == null || category.isBlank()) && !hasQuery;
        gui.set(chipSlots[0], ItemUtil.buildGuiIcon(null, all ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
            (all ? "<#4ADE80><bold>▸ Todo" : "<#CBD5E1>Todo"),
            List.of("<#94A3B8>Mostrar todas las categorías y limpiar búsqueda")),
            e -> { tapSound(p); onSelect.accept(null); });
        for (int i = 0; i < CATS.length; i++) {
            final String c = CATS[i];
            boolean active = c.equalsIgnoreCase(category);
            gui.set(chipSlots[i + 1], ItemUtil.buildGuiIcon(null, active ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
                (active ? "<#4ADE80><bold>▸ " : "<#CBD5E1>") + CAT_LABELS[i],
                List.of("<#94A3B8>Filtrar por " + CAT_LABELS[i])),
                e -> { tapSound(p); onSelect.accept(c); });
        }
    }

    private static String categoryLabel(String cat) {
        if (cat == null) return "Varios";
        for (int i = 0; i < CATS.length; i++) {
            if (CATS[i].equalsIgnoreCase(cat)) return CAT_LABELS[i];
        }
        return cat;
    }

    private static String formatRemaining(long expiresAt) {
        long remMs = expiresAt - System.currentTimeMillis();
        return remMs <= 0 ? "por expirar" : TextUtil.formatDuration(remMs / 1000);
    }

    private static String formatPct(double rate) {
        return String.format(Locale.US, "%.0f%%", rate * 100.0);
    }

    private static String formatPreciseSoles(double amount) {
        if (Math.abs(amount - Math.round(amount)) < 0.005) {
            return TextUtil.formatSoles(amount);
        }
        return DEC_SOLES_FMT.format(amount) + " S/";
    }

    private String displayName(ItemStack item) {
        String custom = ItemUtil.getCustomId(item);
        if (custom != null) return custom;
        return item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
