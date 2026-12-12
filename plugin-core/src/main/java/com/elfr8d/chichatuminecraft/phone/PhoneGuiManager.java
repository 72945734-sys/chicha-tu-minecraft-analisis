package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.ClaimManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.elfr8d.customframes.model.FrameRecord;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Complete Smartphone GUI Suite (54-slot CraftEngine 176x221 phone chassis):
 * - Home Screen with 5 selectable wallpapers (ctm:gui_cel_home_<theme>)
 * - Unifies all Stitch apps (Whasacarft, Crepy Bank, Habla Pe, Ubicatepe, Cofre Ender, Ender Drive)
 *   + CustomFrames app + all Chicha tu Minecraft core menus (Tienda, Jobs, Rangos, Parcelas, Bosses, Subastas, Glosario, Cucardas)
 * - Consistent physical phone nav bar (< Back at 47, O Home at 49, X Close at 51)
 */
public final class PhoneGuiManager implements Listener {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final ChichaTuMinecraftCore plugin;
    private final PhoneDialogFactory dialogs;

    public PhoneGuiManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.dialogs = new PhoneDialogFactory(plugin);
    }

    private static final class PhoneHolder implements InventoryHolder {
        final String appId;
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Inventory inv;

        PhoneHolder(String appId) {
            this.appId = appId;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }

        void set(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
            if (slot < 0 || slot >= inv.getSize()) return;
            inv.setItem(slot, item);
            if (handler != null) actions.put(slot, handler);
        }
    }

    private PhoneHolder createPhoneScreen(String appId, String ceImageId) {
        PhoneHolder holder = new PhoneHolder(appId);
        String titleMm = "<white><shift:-8><image:" + ceImageId + "></white>";
        holder.inv = Bukkit.createInventory(holder, 54, TextUtil.mm(titleMm));
        return holder;
    }

    private void tapSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.25f);
    }

    private void mountNavBar(PhoneHolder gui, Player p, Runnable backAction) {
        gui.set(47, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#8ED5FF><bold>◀ Atrás</bold>", List.of("<#94A3B8>Volver a la pantalla anterior")),
            e -> { tapSound(p); backAction.run(); });

        gui.set(49, ItemUtil.buildGuiIcon("ctm:celular", Material.COMPASS,
            "<#38BDF8><bold>◯ Inicio del Celular</bold>", List.of("<#94A3B8>Ir a la pantalla principal")),
            e -> { tapSound(p); openPhoneHome(p); });

        gui.set(51, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Guardar Celular</bold>", List.of("<#94A3B8>Cerrar pantalla")),
            e -> { tapSound(p); p.closeInventory(); });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof PhoneHolder holder)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;
        Consumer<InventoryClickEvent> action = holder.actions.get(event.getRawSlot());
        if (action != null) action.accept(event);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof PhoneHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== 0. PANTALLA PRINCIPAL DEL CELULAR (ANGOSTA 5 COLS + CLÁSICA v1 GUARDADA) ====================

    public void openPhoneHome(Player p) {
        if (plugin.phone().isNarrowLayout(p.getUniqueId())) {
            openPhoneHomeNarrow(p);
        } else {
            openPhoneHomeWide(p);
        }
    }

    public void openPhoneHomeNarrow(Player p) {
        String theme = plugin.phone().getWallpaper(p.getUniqueId());
        PhoneHolder gui = createPhoneScreen("home_narrow", "ctm:gui_cel_narrow_" + theme);

        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        String rank = plugin.ranks().getDisplayRank(prof);
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));
        String clan = plugin.teams().getTeamName(p);
        int maxMana = (int) Math.round(plugin.mana().getMaxMana(p.getUniqueId()));
        int unread = plugin.db().countUnreadMessages(p.getUniqueId());
        int pendingRewards = plugin.db().getPendingRewards(p.getUniqueId()).size();
        int framesUsed = plugin.phone().listPlayerCustomFrames(p.getUniqueId()).size();
        int framesLimit = plugin.phone().getCustomFramesLimit(p);
        String framesLimitTxt = framesLimit == Integer.MAX_VALUE ? "∞" : String.valueOf(framesLimit);
        var eco = plugin.economyConfig();
        boolean ecFree = prof.rankLevel() >= eco.enderChestFreeRank();
        double ecFee = eco.enderChestFee();

        // Row 0 (cols 2, 4, 6 -> slots 2, 4, 6)
        gui.set(2, ItemUtil.buildGuiIcon(null, unread > 0 ? Material.BELL : Material.CLOCK,
            unread > 0 ? "<#FACC15><bold>Notificaciones (" + unread + ")</bold>" : "<#8ED5FF>Estado del Celular",
            List.of(
                "<#CBD5E1>Mensajes sin leer: " + (unread > 0 ? "<#4ADE80>" + unread : "<#94A3B8>0"),
                "<#CBD5E1>Fondo activo: <#FACC15>" + theme,
                "<#94A3B8>En línea: <#4ADE80>" + Bukkit.getOnlinePlayers().size(),
                "<#38BDF8>▸ Clic para abrir Whasacarft"
            )), e -> { tapSound(p); openWhasacarft(p, null); });

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        if (sm != null) {
            sm.setOwningPlayer(p);
            sm.displayName(TextUtil.mm("<!i><#F8FAFC><bold>" + p.getName() + "</bold>"));
            sm.lore(TextUtil.lore(
                "<#CBD5E1>Rango: <#FACC15>" + rank + " <#94A3B8>(" + prof.rankBranch() + ")",
                "<#CBD5E1>Saldo: <#4ADE80>" + soles,
                "<#CBD5E1>Clan: <#38BDF8>" + clan,
                "<#CBD5E1>Maná Máx.: <#38BDF8>" + maxMana
            ));
            head.setItemMeta(sm);
        }
        gui.set(4, head, null);

        gui.set(6, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            "<#FACC15><bold>" + soles + "</bold>",
            List.of("<#CBD5E1>Tu cuenta en <#C084FC>Crepy Bank", "<#4ADE80>▸ Clic para Yapear o ver historial")),
            e -> { tapSound(p); openCrepyBank(p); });

        // Row 1 (cols 2..6 -> slots 11..15): Apps Stitch principales
        gui.set(11, ItemUtil.buildGuiIcon("ctm:app_whasacarft", Material.LIME_DYE,
            "<#4ADE80><bold>Whasacarft</bold>" + (unread > 0 ? " <#FACC15>(" + unread + ")" : ""),
            List.of("<#CBD5E1>Mensajería privada entre jugadores", "<#94A3B8>Historial SQLite + formulario nativo", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openWhasacarft(p, null); });

        gui.set(12, ItemUtil.buildGuiIcon("ctm:app_crepybank", Material.AMETHYST_SHARD,
            "<#C084FC><bold>Crepy Bank (Yape)</bold>",
            List.of("<#CBD5E1>Saldo: <#4ADE80>" + soles, "<#94A3B8>Yapea Soles y revisa movimientos", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openCrepyBank(p); });

        gui.set(13, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.LIGHT_BLUE_DYE,
            "<#38BDF8><bold>Habla Pe</bold>",
            List.of("<#CBD5E1>Muro social global del servidor", "<#94A3B8>Anuncios, comercio y coords", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openHablaPe(p, "Todo"); });

        gui.set(14, ItemUtil.buildGuiIcon("ctm:app_ubicatepe", Material.FILLED_MAP,
            "<#FACC15><bold>Ubicatepe (Mapa)</bold>",
            List.of("<#CBD5E1>Checkpoints y lugares clave", "<#94A3B8>Rastreador GPS en vivo", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openUbicatepe(p, "Todo"); });

        gui.set(15, ItemUtil.buildGuiIcon("ctm:app_cofreender", Material.ENDER_EYE,
            "<#A855F7><bold>Cofre de Ender</bold>",
            List.of(
                "<#CBD5E1>Abre tu Ender Chest desde cualquier lugar",
                ecFree ? "<#4ADE80>Costo: GRATIS (Rango N" + prof.rankLevel() + "+)"
                    : "<#FACC15>Costo: " + TextUtil.formatSoles(ecFee) + " <#94A3B8>(Gratis desde N" + eco.enderChestFreeRank() + ")",
                "<#4ADE80>▸ Clic para abrir"
            )), e -> { tapSound(p); plugin.phone().openRemoteEnderChest(p); });

        // Row 2 (cols 2..6 -> slots 20..24): Ender Drive, Cuadros, Tienda, Trabajos, Rangos
        gui.set(20, ItemUtil.buildGuiIcon("ctm:app_enderdrive", Material.ENDER_PEARL,
            "<#4ADE80><bold>Ender Drive (TP)</bold>",
            List.of("<#CBD5E1>TP pagado a Warps y Jugadores", "<#94A3B8>Warmup 5s quieto · Anti-PvP", "<#4ADE80>▸ Clic para pedir viaje")),
            e -> { tapSound(p); openEnderDrive(p, false); });

        gui.set(21, ItemUtil.buildGuiIcon("ctm:app_cuadros", Material.PAINTING,
            "<#FACC15><bold>Cuadros y GIFs</bold> <#94A3B8>(" + framesUsed + "/" + framesLimitTxt + ")",
            List.of("<#CBD5E1>Crea murales PNG/JPG/GIF en marcos", "<#94A3B8>Imagen 500 S//b · GIF 1,200 S//b", "<#4ADE80>▸ Clic para administrar")),
            e -> { tapSound(p); openCuadrosApp(p); });

        gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_tienda", Material.EMERALD,
            "<#FACC15><bold>Tienda Chicha</bold>",
            List.of("<#CBD5E1>Decorativos 3D, Construcción y /vender", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openTienda(p, 0, 0); });

        gui.set(23, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.IRON_PICKAXE,
            "<#4ADE80><bold>Trabajos (Chamba)</bold>",
            List.of("<#CBD5E1>Tope diario: <#FACC15>" + TextUtil.formatSoles(plugin.jobs().getPersonalDailyCap(p.getUniqueId())),
                "<#94A3B8>6 oficios + 2 clandestinos · Hasta 12,000 S/", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openJobs(p); });

        gui.set(24, ItemUtil.buildGuiIcon("ctm:icon_rangos", Material.GOLDEN_HELMET,
            "<#FACC15><bold>Rangos Nobiliarios</bold>",
            List.of("<#CBD5E1>Actual: <#FACC15>" + rank, "<#94A3B8>Andina ↔ Virreinal · N1–N5", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openRangos(p); });

        // Row 3 (cols 2..6 -> slots 29..33): Parcelas, Jefes, Subastas/Botín, Wiki, Las Cucardas
        gui.set(29, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Parcelas y Clanes</bold>",
            List.of("<#CBD5E1>Activas: " + plugin.claims().getPlayerClaims(p.getUniqueId()).size() + "/" + ClaimManager.maxClaimsForRank(prof.rankLevel()),
                "<#94A3B8>10×10 / 25×25 / 50×50 + bordes 3D", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openParcelas(p); });

        gui.set(30, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.NETHER_STAR,
            "<#F87171><bold>La Rinconada y Jefes</bold>",
            List.of("<#CBD5E1>Radar Jefes (3h CD) + Pase Minero", "<#38BDF8>Reset 6 AM en: " + plugin.rinconadaReset().getCountdownTo6Am(), "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openBosses(p); });

        String badge = pendingRewards > 0 ? " <#4ADE80>(" + pendingRewards + "!)" : "";
        gui.set(31, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            "<#FACC15><bold>Mercado y Botín</bold>" + badge,
            List.of("<#CBD5E1>Clic Izq.: Cofre de Botín (/recompensas)", "<#CBD5E1>Clic Der.: Mercado (/mercado)")),
            e -> {
                tapSound(p);
                if (e.isRightClick()) {
                    p.closeInventory();
                    plugin.marketGui().openMarket(p, null, 0, null);
                } else {
                    plugin.gui().openRecompensas(p);
                }
            });

        gui.set(32, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.BOOK,
            "<#38BDF8><bold>Wiki / Glosario</bold>",
            List.of("<#CBD5E1>8 capítulos con todas las mecánicas", "<#94A3B8>Minerales, armas, jefes y recetas", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openGlosario(p, 1); });

        String cucCoords = plugin.cucardas().formatCoordsAndDirection(p);
        String heartsProg = String.format("%.1f / 3.0 ♥", prof.cucardasExtraHp() / 2.0);
        gui.set(33, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
            "<#F472B6><bold>Mega-Aldea \"Las Cucardas\"</bold>",
            List.of("<#CBD5E1>Ubicación: " + cucCoords, "<#CBD5E1>Corazones extra: <#F472B6>" + heartsProg, "<#4ADE80>▸ Clic para imprimir coords")),
            e -> {
                tapSound(p);
                p.closeInventory();
                p.sendMessage(TextUtil.msg("<#F472B6>♥ Mega-Aldea \"Las Cucardas\": " + cucCoords + " <#94A3B8>· Corazones extra: <#F472B6>" + heartsProg));
            });

        // Row 4 (cols 2, 4, 6 -> slots 38, 40, 42): HUD, Ajustes/Fondos, Cambiar Vista (Angosto <-> Clásico v1)
        gui.set(38, ItemUtil.buildGuiIcon(null, prof.hudCardEnabled() ? Material.LIME_DYE : Material.GRAY_DYE,
            "<#38BDF8><bold>HUD en pantalla:</bold> " + (prof.hudCardEnabled() ? "<#4ADE80>ON" : "<#F87171>OFF"),
            List.of("<#CBD5E1>Scoreboard lateral, Maná y Soroche", "<#4ADE80>▸ Clic para mostrar/ocultar (/hud)")),
            e -> {
                tapSound(p);
                plugin.db().updatePlayerColumn(p.getUniqueId(), "hud_card_enabled", prof.hudCardEnabled() ? 0 : 1);
                if (plugin.scoreboard() != null) plugin.scoreboard().refreshPlayerNow(p);
                openPhoneHomeNarrow(p);
            });

        gui.set(40, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
            "<#4ADE80><bold>Ajustes y Fondos</bold>",
            List.of("<#CBD5E1>Fondo: <#FACC15>" + plugin.phone().getWallpaperDisplayName(theme),
                "<#94A3B8>5 fondos (/fondo) · Notificaciones · Ítem", "<#4ADE80>▸ Clic para personalizar")),
            e -> { tapSound(p); openAjustes(p); });

        gui.set(39, ItemUtil.buildGuiIcon(null, Material.SADDLE,
            "<#FACC15><bold>Monturas</bold>",
            List.of("<#CBD5E1>Llama de Guerra · Cóndor Andino", "<#94A3B8>Compra desde Rango 3 · Invoca/Guarda", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openMonturasApp(p); });

        double tinkaPoolNarrow = plugin.tinka() != null ? plugin.tinka().getPoolSoles() : 0.0;
        String tinkaCdNarrow = plugin.tinka() != null ? plugin.tinka().formatCountdownToNextDraw() : "-";
        gui.set(41, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            "<#FACC15><bold>🎰 La Tinka Chicha</bold>",
            List.of("<#CBD5E1>Pozo acumulado: <#4ADE80><bold>" + TextUtil.formatSoles(tinkaPoolNarrow) + "</bold>",
                "<#94A3B8>Sorteo en vivo en: <#38BDF8>" + tinkaCdNarrow,
                "<#4ADE80>▸ Clic para ver estado o boletos (/tinka)")),
            e -> { tapSound(p); openTinkaApp(p); });

        gui.set(42, ItemUtil.buildGuiIcon("ctm:celular", Material.PAPER,
            "<#C084FC><bold>Vista: Angosta (5 cols)</bold>",
            List.of(
                "<#CBD5E1>Tu interfaz original v1 está guardada.",
                "<#94A3B8>Comandos: /cel modo ancho · /cel modo angosto",
                "<#FACC15>▸ Clic para cambiar a Vista Clásica (v1)"
            )),
            e -> {
                plugin.phone().setPhoneLayout(p, "wide");
                openPhoneHomeWide(p);
            });

        mountNavBar(gui, p, () -> plugin.gui().openGlosario(p, 1));
        if (plugin.phoneMask() != null) {
            plugin.phoneMask().markNextWindowAsNarrowPhone(p.getUniqueId());
        }
        p.openInventory(gui.inv);
    }

    public void openPhoneHomeWide(Player p) {
        String theme = plugin.phone().getWallpaper(p.getUniqueId());
        PhoneHolder gui = createPhoneScreen("home_wide", "ctm:gui_cel_home_" + theme);

        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        String rank = plugin.ranks().getDisplayRank(prof);
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));
        String clan = plugin.teams().getTeamName(p);
        int maxMana = (int) Math.round(plugin.mana().getMaxMana(p.getUniqueId()));
        int unread = plugin.db().countUnreadMessages(p.getUniqueId());
        int pendingRewards = plugin.db().getPendingRewards(p.getUniqueId()).size();
        int framesUsed = plugin.phone().listPlayerCustomFrames(p.getUniqueId()).size();
        int framesLimit = plugin.phone().getCustomFramesLimit(p);
        String framesLimitTxt = framesLimit == Integer.MAX_VALUE ? "∞" : String.valueOf(framesLimit);

        // Row 0 Status Bar: Slot 0 Notificaciones, Slot 4 Perfil, Slot 8 Crepy Bank Saldo
        gui.set(0, ItemUtil.buildGuiIcon(null, unread > 0 ? Material.BELL : Material.CLOCK,
            unread > 0 ? "<#FACC15><bold>Notificaciones (" + unread + ")</bold>" : "<#8ED5FF>Estado del Celular",
            List.of(
                "<#CBD5E1>Mensajes sin leer: " + (unread > 0 ? "<#4ADE80>" + unread : "<#94A3B8>0"),
                "<#CBD5E1>Fondo activo: <#FACC15>" + theme,
                "<#94A3B8>Jugadores en línea: <#4ADE80>" + Bukkit.getOnlinePlayers().size(),
                "<#38BDF8>▸ Clic para abrir Whasacarft"
            )), e -> { tapSound(p); openWhasacarft(p, null); });

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        if (sm != null) {
            sm.setOwningPlayer(p);
            sm.displayName(TextUtil.mm("<!i><#F8FAFC><bold>" + p.getName() + "</bold>"));
            sm.lore(TextUtil.lore(
                "<#CBD5E1>Rango: <#FACC15>" + rank + " <#94A3B8>(" + prof.rankBranch() + ")",
                "<#CBD5E1>Saldo: <#4ADE80>" + soles,
                "<#CBD5E1>Clan: <#38BDF8>" + clan,
                "<#CBD5E1>Maná Máx.: <#38BDF8>" + maxMana
            ));
            head.setItemMeta(sm);
        }
        gui.set(4, head, null);

        gui.set(8, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            "<#FACC15><bold>" + soles + "</bold>",
            List.of("<#CBD5E1>Tu cuenta en <#C084FC>Crepy Bank", "<#4ADE80>▸ Clic para Yapear o ver historial")),
            e -> { tapSound(p); openCrepyBank(p); });

        // Row 1 (Slots 10..16): Apps del Diseño Stitch + Cuadros
        gui.set(10, ItemUtil.buildGuiIcon("ctm:app_whasacarft", Material.LIME_DYE,
            "<#4ADE80><bold>Whasacarft</bold>" + (unread > 0 ? " <#FACC15>(" + unread + ")" : ""),
            List.of("<#CBD5E1>Mensajería privada entre jugadores", "<#94A3B8>Historial SQLite + formulario nativo", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openWhasacarft(p, null); });

        gui.set(11, ItemUtil.buildGuiIcon("ctm:app_crepybank", Material.AMETHYST_SHARD,
            "<#C084FC><bold>Crepy Bank (Yape)</bold>",
            List.of("<#CBD5E1>Saldo: <#4ADE80>" + soles, "<#94A3B8>Yapea Soles a tus amigos y ve movimientos", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openCrepyBank(p); });

        gui.set(12, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.LIGHT_BLUE_DYE,
            "<#38BDF8><bold>Habla Pe</bold>",
            List.of("<#CBD5E1>Muro social global del servidor", "<#94A3B8>Publica anuncios, comercio o coords", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openHablaPe(p, "Todo"); });

        gui.set(13, ItemUtil.buildGuiIcon("ctm:app_ubicatepe", Material.FILLED_MAP,
            "<#FACC15><bold>Ubicatepe (Mapa)</bold>",
            List.of("<#CBD5E1>Tus checkpoints y lugares clave", "<#94A3B8>Incluye rastreador GPS en vivo", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openUbicatepe(p, "Todo"); });

        var eco = plugin.economyConfig();
        boolean ecFree = prof.rankLevel() >= eco.enderChestFreeRank();
        double ecFee = eco.enderChestFee();
        gui.set(14, ItemUtil.buildGuiIcon("ctm:app_cofreender", Material.ENDER_EYE,
            "<#A855F7><bold>Cofre de Ender</bold>",
            List.of(
                "<#CBD5E1>Abre tu Ender Chest desde cualquier lugar",
                ecFree ? "<#4ADE80>Costo: GRATIS (Rango N" + prof.rankLevel() + "+)"
                    : "<#FACC15>Costo: " + TextUtil.formatSoles(ecFee) + " por apertura <#94A3B8>(Gratis en N" + eco.enderChestFreeRank() + ")",
                "<#4ADE80>▸ Clic para abrir"
            )), e -> { tapSound(p); plugin.phone().openRemoteEnderChest(p); });

        gui.set(15, ItemUtil.buildGuiIcon("ctm:app_enderdrive", Material.ENDER_PEARL,
            "<#4ADE80><bold>Ender Drive (TP)</bold>",
            List.of("<#CBD5E1>Teletransporte pagado a Warps y Jugadores", "<#94A3B8>Warmup 5s quieto · Bloqueado en PvP", "<#4ADE80>▸ Clic para pedir viaje")),
            e -> { tapSound(p); openEnderDrive(p, false); });

        gui.set(16, ItemUtil.buildGuiIcon("ctm:app_cuadros", Material.PAINTING,
            "<#FACC15><bold>Cuadros y GIFs</bold> <#94A3B8>(" + framesUsed + "/" + framesLimitTxt + ")",
            List.of("<#CBD5E1>Crea murales PNG/JPG/GIF en marcos", "<#94A3B8>Imagen 500 S//b · GIF 1,200 S//b", "<#4ADE80>▸ Clic para administrar")),
            e -> { tapSound(p); openCuadrosApp(p); });

        // Row 2 (Slots 19..25): Apps Propias de Chicha tu Minecraft (Unificadas!)
        gui.set(19, ItemUtil.buildGuiIcon("ctm:icon_tienda", Material.EMERALD,
            "<#FACC15><bold>Tienda Chicha</bold>",
            List.of("<#CBD5E1>Decorativos 3D, Construcción y /vender", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openTienda(p, 0, 0); });

        gui.set(20, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.IRON_PICKAXE,
            "<#4ADE80><bold>Trabajos (Chamba)</bold>",
            List.of("<#CBD5E1>Tope diario: <#FACC15>" + TextUtil.formatSoles(plugin.jobs().getPersonalDailyCap(p.getUniqueId())),
                "<#94A3B8>6 oficios + 2 clandestinos · Hasta 12,000 S/", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openJobs(p); });

        gui.set(21, ItemUtil.buildGuiIcon("ctm:icon_rangos", Material.GOLDEN_HELMET,
            "<#FACC15><bold>Rangos Nobiliarios</bold>",
            List.of("<#CBD5E1>Actual: <#FACC15>" + rank, "<#94A3B8>Andina ↔ Virreinal · N1–N5", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openRangos(p); });

        gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Parcelas y Clanes</bold>",
            List.of("<#CBD5E1>Activas: " + plugin.claims().getPlayerClaims(p.getUniqueId()).size() + "/" + ClaimManager.maxClaimsForRank(prof.rankLevel()),
                "<#94A3B8>10×10 / 25×25 / 50×50 + bordes 3D", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openParcelas(p); });

        gui.set(23, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.NETHER_STAR,
            "<#F87171><bold>La Rinconada y Jefes</bold>",
            List.of("<#CBD5E1>Radar Jefes (3h CD) + Pase Minero", "<#38BDF8>Reset 6 AM en: " + plugin.rinconadaReset().getCountdownTo6Am(), "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openBosses(p); });

        String badge = pendingRewards > 0 ? " <#4ADE80>(" + pendingRewards + "!)" : "";
        gui.set(24, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            "<#FACC15><bold>Mercado y Botín</bold>" + badge,
            List.of("<#CBD5E1>Clic Izq.: Cofre de Botín (/recompensas)", "<#CBD5E1>Clic Der.: Mercado (/mercado)")),
            e -> {
                tapSound(p);
                if (e.isRightClick()) {
                    p.closeInventory();
                    plugin.marketGui().openMarket(p, null, 0, null);
                } else {
                    plugin.gui().openRecompensas(p);
                }
            });

        gui.set(25, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.BOOK,
            "<#38BDF8><bold>Wiki / Glosario</bold>",
            List.of("<#CBD5E1>8 capítulos con todas las mecánicas", "<#94A3B8>Minerales, armas, jefes y recetas", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); plugin.gui().openGlosario(p, 1); });

        // Row 3 (Slots 29, 31, 33): Las Cucardas, Ajustes y Fondos, Recuperar Celular
        String cucCoords = plugin.cucardas().formatCoordsAndDirection(p);
        String heartsProg = String.format("%.1f / 3.0 ♥", prof.cucardasExtraHp() / 2.0);
        gui.set(29, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
            "<#F472B6><bold>Mega-Aldea \"Las Cucardas\"</bold>",
            List.of("<#CBD5E1>Ubicación: " + cucCoords, "<#CBD5E1>Corazones extra: <#F472B6>" + heartsProg, "<#4ADE80>▸ Clic para imprimir coords")),
            e -> {
                tapSound(p);
                p.closeInventory();
                p.sendMessage(TextUtil.msg("<#F472B6>♥ Mega-Aldea \"Las Cucardas\": " + cucCoords + " <#94A3B8>· Corazones extra: <#F472B6>" + heartsProg));
            });

        gui.set(31, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
            "<#8ED5FF><bold>Ajustes y Fondos</bold>",
            List.of("<#CBD5E1>Fondo actual: <#FACC15>" + plugin.phone().getWallpaperDisplayName(theme),
                "<#94A3B8>5 fondos (/fondo) · HUD · Notificaciones", "<#4ADE80>▸ Clic para personalizar")),
            e -> { tapSound(p); openAjustes(p); });

        gui.set(30, ItemUtil.buildGuiIcon(null, Material.SADDLE,
            "<#FACC15><bold>Monturas</bold>",
            List.of("<#CBD5E1>Llama de Guerra · Cóndor Andino", "<#94A3B8>Compra desde Rango 3 · Invoca/Guarda", "<#4ADE80>▸ Clic para abrir")),
            e -> { tapSound(p); openMonturasApp(p); });

        double tinkaPoolWide = plugin.tinka() != null ? plugin.tinka().getPoolSoles() : 0.0;
        String tinkaCdWide = plugin.tinka() != null ? plugin.tinka().formatCountdownToNextDraw() : "-";
        gui.set(32, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            "<#FACC15><bold>🎰 La Tinka Chicha</bold>",
            List.of("<#CBD5E1>Pozo acumulado: <#4ADE80><bold>" + TextUtil.formatSoles(tinkaPoolWide) + "</bold>",
                "<#94A3B8>Sorteo en vivo en: <#38BDF8>" + tinkaCdWide,
                "<#4ADE80>▸ Clic para abrir (/tinka)")),
            e -> { tapSound(p); openTinkaApp(p); });

        gui.set(33, ItemUtil.buildGuiIcon("ctm:celular", Material.PAPER,
            "<#4ADE80><bold>Recuperar Celular 3D</bold>",
            List.of("<#CBD5E1>Te entrega una copia del ítem <#8ED5FF>Celular Chicha", "<#94A3B8>Clic derecho en la mano abre este menú")),
            e -> {
                tapSound(p);
                ItemUtil.giveOrDrop(p, ItemUtil.buildItem("ctm:celular", 1));
                p.sendMessage(TextUtil.msg("<#4ADE80>✔ Recibiste tu <#8ED5FF>Celular Chicha<#4ADE80>."));
            });

        mountNavBar(gui, p, () -> plugin.gui().openGlosario(p, 1));
        p.openInventory(gui.inv);
    }

    // ==================== 1. WHASACARFT ====================

    public void openWhasacarft(Player p, UUID selectedPeer) {
        PhoneHolder gui = createPhoneScreen("whasacarft", "ctm:gui_cel_app");

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_whasacarft", Material.LIME_DYE,
            "<#4ADE80><bold>Whasacarft</bold>",
            List.of("<#CBD5E1>Elige un jugador para ver el chat y escribir")), null);

        List<Player> onlinePeers = Bukkit.getOnlinePlayers().stream()
            .filter(pl -> !pl.getUniqueId().equals(p.getUniqueId()))
            .map(pl -> (Player) pl)
            .toList();

        UUID activePeer = selectedPeer;
        String activePeerName = null;
        if (activePeer == null && !onlinePeers.isEmpty()) {
            activePeer = onlinePeers.get(0).getUniqueId();
            activePeerName = onlinePeers.get(0).getName();
        } else if (activePeer != null) {
            Player op = Bukkit.getPlayer(activePeer);
            activePeerName = op != null ? op.getName() : Bukkit.getOfflinePlayer(activePeer).getName();
        }
        if (activePeerName == null) activePeerName = "Jugador";

        // Row 1 (Slots 9..17): Online player contacts
        if (onlinePeers.isEmpty()) {
            gui.set(13, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE, "<#94A3B8>No hay otros jugadores conectados",
                List.of("<#CBD5E1>Cuando entren tus amigos aparecerán aquí.")), null);
        } else {
            for (int i = 0; i < Math.min(9, onlinePeers.size()); i++) {
                Player peer = onlinePeers.get(i);
                boolean sel = peer.getUniqueId().equals(activePeer);
                ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta sm = (SkullMeta) skull.getItemMeta();
                if (sm != null) {
                    sm.setOwningPlayer(peer);
                    sm.displayName(TextUtil.mm("<!i>" + (sel ? "<#4ADE80><bold>▸ " : "<#F8FAFC>") + peer.getName()));
                    sm.lore(TextUtil.lore(
                        "<#94A3B8>X:" + peer.getLocation().getBlockX() + " Z:" + peer.getLocation().getBlockZ(),
                        "<#4ADE80>Clic Izq.: Ver chat · Clic Der.: Escribir"
                    ));
                    skull.setItemMeta(sm);
                }
                final UUID fUid = peer.getUniqueId();
                final String fName = peer.getName();
                gui.set(9 + i, skull, e -> {
                    tapSound(p);
                    if (e.isRightClick()) {
                        p.closeInventory();
                        dialogs.openWhasacarftCompose(p, fUid, fName);
                    } else {
                        openWhasacarft(p, fUid);
                    }
                });
            }
        }

        // Row 2-4 (Slots 18..44): Conversation messages with activePeer (or recent inbox)
        List<DatabaseManager.PhoneMessageRecord> msgs;
        if (activePeer != null) {
            plugin.db().markConversationRead(p.getUniqueId(), activePeer);
            msgs = plugin.db().getConversation(p.getUniqueId(), activePeer, 18);
            final UUID fPeer = activePeer;
            final String fPeerName = activePeerName;
            gui.set(8, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK,
                "<#4ADE80><bold>+ Escribir a " + fPeerName + "</bold>",
                List.of("<#CBD5E1>Abre formulario de texto nativo 26.3")),
                e -> { tapSound(p); p.closeInventory(); dialogs.openWhasacarftCompose(p, fPeer, fPeerName); });
        } else {
            msgs = plugin.db().getRecentInbox(p.getUniqueId(), 18);
        }

        if (msgs.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER, "<#94A3B8>Sin mensajes todavía",
                List.of("<#CBD5E1>Usa el botón verde arriba a la derecha para escribir.")), null);
        } else {
            int slot = 18;
            for (DatabaseManager.PhoneMessageRecord m : msgs) {
                if (slot >= 45) break;
                boolean mine = m.senderUuid().equals(p.getUniqueId());
                String hhmm = TIME_FMT.format(Instant.ofEpochMilli(m.createdAt()).atZone(ZoneId.of("America/Lima")));
                List<String> lore = wrapLines(m.body(), 34, mine ? "<#DCFCE7>" : "<#CBD5E1>");
                lore.add("<#94A3B8>" + hhmm + (mine ? " · Enviado" : " · Recibido"));
                gui.set(slot++, ItemUtil.buildGuiIcon(null, mine ? Material.LIME_CONCRETE : Material.LIGHT_GRAY_CONCRETE,
                    (mine ? "<#4ADE80>Tú → " + m.recipientName() : "<#FACC15>" + m.senderName()), lore), null);
            }
        }

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 2. CREPY BANK (YAPE) ====================

    public void openCrepyBank(Player p) {
        PhoneHolder gui = createPhoneScreen("crepybank", "ctm:gui_cel_app");
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_crepybank", Material.AMETHYST_SHARD,
            "<#C084FC><bold>Crepy Bank · " + soles + "</bold>",
            List.of("<#CBD5E1>Tu billetera de Soles en tiempo real")), null);
        double tinkaPoolBank = plugin.tinka() != null ? plugin.tinka().getPoolSoles() : 0.0;
        gui.set(7, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            "<#FACC15><bold>🎰 La Tinka Chicha</bold>",
            List.of("<#CBD5E1>Pozo actual: <#4ADE80>" + TextUtil.formatSoles(tinkaPoolBank),
                "<#94A3B8>Sorteo en vivo sábados 9:00 PM",
                "<#4ADE80>▸ Clic para ver tu clasificación")),
            e -> { tapSound(p); openTinkaApp(p); });
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#4ADE80><bold>💸 Yapear Soles</bold>",
            List.of("<#CBD5E1>Abre el formulario nativo para enviar S/", "<#94A3B8>Elige destinatario, monto y motivo")),
            e -> { tapSound(p); p.closeInventory(); dialogs.openCrepyBankTransfer(p); });

        List<DatabaseManager.BankTransferRecord> history = plugin.db().getBankHistory(p.getUniqueId(), 27);
        if (history.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER, "<#94A3B8>Sin movimientos recientes",
                List.of("<#CBD5E1>Pulsa <#4ADE80>Yapear Soles <#CBD5E1>arriba a la derecha.")), null);
        } else {
            int slot = 18;
            for (DatabaseManager.BankTransferRecord t : history) {
                if (slot >= 45) break;
                boolean incoming = t.recipientUuid().equals(p.getUniqueId());
                String hhmm = TIME_FMT.format(Instant.ofEpochMilli(t.createdAt()).atZone(ZoneId.of("America/Lima")));
                String amt = (incoming ? "<#4ADE80>+" : "<#FB923C>-") + TextUtil.formatSoles(t.amount());
                gui.set(slot++, ItemUtil.buildGuiIcon(null, incoming ? Material.LIME_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE,
                    amt + " <#94A3B8>· " + (incoming ? "de " + t.senderName() : "a " + t.recipientName()),
                    List.of("<#CBD5E1>Motivo: " + t.note(), "<#94A3B8>Hora: " + hhmm)), null);
            }
        }

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 3. HABLA PE (X / FEED GLOBAL) ====================

    public void openHablaPe(Player p, String filter) {
        PhoneHolder gui = createPhoneScreen("hablape", "ctm:gui_cel_app");

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.LIGHT_BLUE_DYE,
            "<#38BDF8><bold>Habla Pe</bold> <#94A3B8>(" + filter + ")",
            List.of("<#CBD5E1>Muro social en vivo de Chicha tu Minecraft")), null);
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.FEATHER,
            "<#38BDF8><bold>+ Publicar</bold>",
            List.of("<#CBD5E1>Abre formulario para publicar en el feed", "<#94A3B8>Opcional: adjuntar coords o ítem en mano")),
            e -> { tapSound(p); p.closeInventory(); dialogs.openHablaPeCompose(p); });

        // Row 1 filter chips (slots 10, 12, 14, 16, 17)
        String[] cats = {"Todo", "#General", "#Comercio", "#Jefes", "#Construccion"};
        int[] catSlots = {10, 11, 13, 15, 16};
        for (int i = 0; i < cats.length && i < catSlots.length; i++) {
            String c = cats[i];
            boolean active = c.equalsIgnoreCase(filter);
            gui.set(catSlots[i], ItemUtil.buildGuiIcon(null, active ? Material.LIGHT_BLUE_CONCRETE : Material.GRAY_CONCRETE,
                (active ? "<#38BDF8><bold>▸ " : "<#CBD5E1>") + c, List.of("<#94A3B8>Filtrar publicaciones")),
                e -> { tapSound(p); openHablaPe(p, c); });
        }

        List<DatabaseManager.PhonePostRecord> posts = plugin.db().getPhonePosts(filter, 27);
        if (posts.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER, "<#94A3B8>No hay publicaciones en " + filter,
                List.of("<#CBD5E1>Sé el primero usando <#38BDF8>+ Publicar<#CBD5E1>.")), null);
        } else {
            int slot = 18;
            for (DatabaseManager.PhonePostRecord post : posts) {
                if (slot >= 45) break;
                String hhmm = TIME_FMT.format(Instant.ofEpochMilli(post.createdAt()).atZone(ZoneId.of("America/Lima")));
                List<String> lore = wrapLines(post.body(), 34, "<#F8FAFC>");
                if (!post.coords().isBlank()) lore.add("<#38BDF8>📍 " + post.coords());
                if (!post.itemLabel().isBlank()) lore.add("<#FACC15>📦 " + post.itemLabel());
                lore.add("<#94A3B8>" + post.hashtag() + " · " + hhmm);
                gui.set(slot++, ItemUtil.buildGuiIcon(null, Material.PAPER,
                    "<#FACC15>" + post.authorName() + " <#38BDF8>" + post.hashtag(), lore), null);
            }
        }

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 4. UBICATEPE (WAYPOINTS & LIVE GPS) ====================

    public void openUbicatepe(Player p, String catFilter) {
        PhoneHolder gui = createPhoneScreen("ubicatepe", "ctm:gui_cel_app");

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_ubicatepe", Material.FILLED_MAP,
            "<#FACC15><bold>Ubicatepe</bold> <#94A3B8>(" + catFilter + ")",
            List.of("<#CBD5E1>Tu ubicación: <#38BDF8>X:" + p.getLocation().getBlockX() + " Y:" + p.getLocation().getBlockY() + " Z:" + p.getLocation().getBlockZ())), null);
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.COMPASS,
            "<#4ADE80><bold>+ Nuevo Checkpoint</bold>",
            List.of("<#CBD5E1>Guarda tu ubicación actual o coords", "<#94A3B8>Abre formulario nativo 26.3")),
            e -> { tapSound(p); p.closeInventory(); dialogs.openUbicatepeAdd(p); });

        // Row 1 Category chips
        String[] cats = {"Todo", "Ciudad", "Minas", "Granjas"};
        int[] catSlots = {10, 12, 14, 16};
        for (int i = 0; i < cats.length && i < catSlots.length; i++) {
            String c = cats[i];
            boolean active = c.equalsIgnoreCase(catFilter);
            gui.set(catSlots[i], ItemUtil.buildGuiIcon(null, active ? Material.YELLOW_CONCRETE : Material.GRAY_CONCRETE,
                (active ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + c, List.of("<#94A3B8>Filtrar checkpoints")),
                e -> { tapSound(p); openUbicatepe(p, c); });
        }

        // Row 2 (Slots 18..20): Server Public POIs
        Location spawn = plugin.rinconadaReset().getOverworldSpawn();
        gui.set(18, ItemUtil.buildGuiIcon(null, Material.BEACON,
            "<#38BDF8><bold>Spawn Central</bold> <#94A3B8>(Oficial)",
            List.of("<#CBD5E1>X:" + spawn.getBlockX() + " Y:" + spawn.getBlockY() + " Z:" + spawn.getBlockZ(),
                "<#4ADE80>Clic Izq.: Activar GPS · Clic Der.: Ender Drive")),
            e -> {
                tapSound(p);
                if (e.isRightClick()) {
                    plugin.phone().startWarpTeleport(p, "Spawn Central", spawn, 15.0);
                } else {
                    p.closeInventory();
                    plugin.phone().startGpsTracking(p, "Spawn Central", spawn.getWorld().getName(),
                        spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ());
                }
            });

        Optional<Location> cucOpt = plugin.cucardas().getCucardasLocation();
        if (cucOpt.isPresent()) {
            Location cl = cucOpt.get();
            gui.set(19, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
                "<#F472B6><bold>Las Cucardas</bold> <#94A3B8>(Oficial)",
                List.of("<#CBD5E1>X:" + cl.getBlockX() + " Y:" + cl.getBlockY() + " Z:" + cl.getBlockZ(),
                    "<#4ADE80>Clic Izq.: Activar GPS · Clic Der.: Ender Drive ("
                        + TextUtil.formatSoles(plugin.phone().getCucardasTpPrice(p.getUniqueId())) + ")")),
                e -> {
                    tapSound(p);
                    if (e.isRightClick()) {
                        plugin.phone().startWarpTeleport(p, "Las Cucardas", cl, plugin.phone().getCucardasTpPrice(p.getUniqueId()));
                    } else {
                        p.closeInventory();
                        plugin.phone().startGpsTracking(p, "Las Cucardas", cl.getWorld().getName(),
                            cl.getBlockX(), cl.getBlockY(), cl.getBlockZ());
                    }
                });
        }

        // Personal waypoints (slots 21..44)
        List<DatabaseManager.WaypointRecord> wps = plugin.db().getWaypoints(p.getUniqueId(), catFilter);
        int slot = 21;
        for (DatabaseManager.WaypointRecord wp : wps) {
            if (slot >= 45) break;
            String distStr = p.getWorld().getName().equals(wp.world())
                ? Math.round(Math.hypot(wp.x() - p.getLocation().getX(), wp.z() - p.getLocation().getZ())) + "m"
                : wp.world();
            boolean inRinc = plugin.phone().isRinconadaWorld(wp.world());
            String tpLine = inRinc
                ? "<#94A3B8>TP Ender Drive: deshabilitado en La Rinconada"
                : "<#FACC15>Clic Der.: Ender Drive TP · " + TextUtil.formatSoles(plugin.phone().computeWaypointFare(p, wp));
            gui.set(slot++, ItemUtil.buildGuiIcon(null, Material.LODESTONE,
                "<#FACC15>" + wp.name() + " <#94A3B8>(" + wp.category() + ")",
                List.of(
                    "<#CBD5E1>X:" + wp.x() + " Y:" + wp.y() + " Z:" + wp.z() + " · <#38BDF8>" + distStr,
                    "<#4ADE80>Clic Izq.: Activar GPS gratis (flechas)",
                    tpLine,
                    "<#F87171>Shift+Clic Der.: Eliminar"
                )), e -> {
                tapSound(p);
                if (e.isShiftClick() && e.isRightClick()) {
                    plugin.db().deleteWaypoint(wp.id(), p.getUniqueId());
                    openUbicatepe(p, catFilter);
                } else if (e.isRightClick()) {
                    plugin.phone().startWaypointTeleport(p, wp);
                } else {
                    p.closeInventory();
                    plugin.phone().startGpsTracking(p, wp.name(), wp.world(), wp.x(), wp.y(), wp.z());
                }
            });
        }

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 5. ENDER DRIVE (PAID TP) ====================

    public void openEnderDrive(Player p, boolean playersTab) {
        openEnderDrive(p, playersTab ? 1 : 0);
    }

    public void openEnderDrive(Player p, int tab) {
        PhoneHolder gui = createPhoneScreen("enderdrive", "ctm:gui_cel_app");
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_enderdrive", Material.ENDER_PEARL,
            "<#4ADE80><bold>Ender Drive</bold> <#94A3B8>· " + soles,
            List.of("<#CBD5E1>Warmup 5s quieto sin daño · Bloqueado en PvP", "<#94A3B8>Bloqueado en La Rinconada fuera de la Cúpula")), null);

        // Tabs in Row 1 (slots 10, 13, 16)
        gui.set(10, ItemUtil.buildGuiIcon(null, tab == 0 ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
            (tab == 0 ? "<#4ADE80><bold>▸ " : "<#CBD5E1>") + "Warps del Servidor",
            List.of("<#94A3B8>Spawn · La Rinconada · Las Cucardas")),
            e -> { tapSound(p); openEnderDrive(p, 0); });

        gui.set(13, ItemUtil.buildGuiIcon(null, tab == 2 ? Material.YELLOW_CONCRETE : Material.GRAY_CONCRETE,
            (tab == 2 ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + "Mis Marcadores",
            List.of("<#94A3B8>TP directo a tus puntos de Ubicatepe")),
            e -> { tapSound(p); openEnderDrive(p, 2); });

        gui.set(16, ItemUtil.buildGuiIcon(null, tab == 1 ? Material.LIGHT_BLUE_CONCRETE : Material.GRAY_CONCRETE,
            (tab == 1 ? "<#38BDF8><bold>▸ " : "<#CBD5E1>") + "Jugadores (TPA)",
            List.of("<#94A3B8>Envía solicitud de viaje a un amigo")),
            e -> { tapSound(p); openEnderDrive(p, 1); });

        if (tab == 0) {
            // Warp 1: Spawn Central (15 S/)
            Location spawn = plugin.rinconadaReset().getOverworldSpawn();
            gui.set(20, ItemUtil.buildGuiIcon(null, Material.BEACON,
                "<#38BDF8><bold>Spawn Central</bold> <#FACC15>· 15 S/",
                List.of("<#CBD5E1>Overworld · Zona Segura", "<#4ADE80>▸ Clic para iniciar TP (5s)")),
                e -> { tapSound(p); plugin.phone().startWarpTeleport(p, "Spawn Central", spawn, 15.0); });

            // Warp 2: La Rinconada Cúpula Blanca (50 S/ + Pase Minero)
            var prof = plugin.db().getPlayerProfile(p.getUniqueId());
            boolean hasPass = prof.rankLevel() >= 5 || plugin.currentDayKey().equals(prof.miningPassDay());
            Location camp = plugin.rinconadaReset().getRinconadaCampCenter();
            gui.set(22, ItemUtil.buildGuiIcon("ctm:pase_minero", Material.BLUE_ICE,
                "<#38BDF8><bold>La Rinconada (Cúpula Blanca)</bold> <#FACC15>· 50 S/",
                List.of(
                    hasPass ? "<#4ADE80>✔ Pase Minero activo hoy" : "<#F87171>Requiere Pase Minero activo (/boss)",
                    "<#94A3B8>Te deja frente a La Paisana Jacinta",
                    "<#4ADE80>▸ Clic para viajar (5s)"
                )), e -> {
                tapSound(p);
                if (!hasPass) {
                    p.sendMessage(TextUtil.msg("<#F87171>Compra o activa tu <#38BDF8>Pase Minero <#F87171>en <#FACC15>/boss <#F87171>primero."));
                    return;
                }
                Location arrival = camp != null ? camp.clone().add(0, 0, -2.5) : null;
                plugin.phone().startWarpTeleport(p, "La Rinconada (Cúpula Blanca)", arrival, 50.0);
            });

            // Warp 3: Las Cucardas (200 S/ discovered, 500 S/ express)
            Optional<Location> cucOpt = plugin.cucardas().getCucardasLocation();
            boolean discovered = plugin.db().isCucardasDiscovered(p.getUniqueId());
            double cucPrice = plugin.phone().getCucardasTpPrice(p.getUniqueId());
            gui.set(24, ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
                "<#F472B6><bold>Las Cucardas</bold> <#FACC15>· " + TextUtil.formatSoles(cucPrice),
                List.of(
                    discovered ? "<#4ADE80>✔ Lugar descubierto (tarifa estándar)" : "<#FACC15>Tarifa express (descúbrela para bajar a 200 S/)",
                    "<#CBD5E1>" + plugin.cucardas().formatCoordsAndDirection(p),
                    "<#4ADE80>▸ Clic para viajar (5s)"
                )), e -> {
                tapSound(p);
                if (cucOpt.isEmpty()) {
                    p.sendMessage(TextUtil.msg("<#F87171>Las Cucardas aún no está configurada en este mundo."));
                    return;
                }
                plugin.phone().startWarpTeleport(p, "Las Cucardas", cucOpt.get(), cucPrice);
            });
        } else if (tab == 2) {
            List<DatabaseManager.WaypointRecord> wps = plugin.db().getWaypoints(p.getUniqueId(), "Todo");
            if (wps.isEmpty()) {
                gui.set(31, ItemUtil.buildGuiIcon("ctm:app_ubicatepe", Material.FILLED_MAP,
                    "<#94A3B8>No tienes marcadores en Ubicatepe",
                    List.of("<#CBD5E1>Abre Ubicatepe para guardar tu base o minas",
                        "<#4ADE80>▸ Clic para abrir Ubicatepe")),
                    e -> { tapSound(p); openUbicatepe(p, "Todo"); });
            } else {
                int slot = 18;
                for (DatabaseManager.WaypointRecord wp : wps) {
                    if (slot >= 45) break;
                    String distStr = p.getWorld().getName().equals(wp.world())
                        ? Math.round(Math.hypot(wp.x() - p.getLocation().getX(), wp.z() - p.getLocation().getZ())) + "m"
                        : wp.world();
                    boolean inRinc = plugin.phone().isRinconadaWorld(wp.world());
                    String tpLore = inRinc
                        ? "<#F87171>TP bloqueado dentro de La Rinconada"
                        : "<#4ADE80>▸ Clic Izq.: Ender Drive TP (" + TextUtil.formatSoles(plugin.phone().computeWaypointFare(p, wp)) + ")";
                    gui.set(slot++, ItemUtil.buildGuiIcon(null, Material.LODESTONE,
                        "<#FACC15>" + wp.name() + " <#94A3B8>(" + wp.category() + ")",
                        List.of(
                            "<#CBD5E1>X:" + wp.x() + " Y:" + wp.y() + " Z:" + wp.z() + " · <#38BDF8>" + distStr,
                            tpLore,
                            "<#38BDF8>▸ Clic Der.: Solo guiar con GPS gratis"
                        )), e -> {
                        tapSound(p);
                        if (e.isRightClick()) {
                            p.closeInventory();
                            plugin.phone().startGpsTracking(p, wp.name(), wp.world(), wp.x(), wp.y(), wp.z());
                        } else {
                            plugin.phone().startWaypointTeleport(p, wp);
                        }
                    });
                }
            }
        } else {
            List<Player> peers = Bukkit.getOnlinePlayers().stream()
                .filter(pl -> !pl.getUniqueId().equals(p.getUniqueId()))
                .map(pl -> (Player) pl)
                .toList();
            if (peers.isEmpty()) {
                gui.set(31, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE, "<#94A3B8>No hay otros jugadores conectados", List.of()), null);
            } else {
                int slot = 18;
                for (Player target : peers) {
                    if (slot >= 45) break;
                    double fare = plugin.phone().computeDistanceFare(p.getLocation(), target.getLocation());
                    ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                    SkullMeta sm = (SkullMeta) skull.getItemMeta();
                    if (sm != null) {
                        sm.setOwningPlayer(target);
                        sm.displayName(TextUtil.mm("<!i><#F8FAFC>" + target.getName() + " <#FACC15>· " + TextUtil.formatSoles(fare)));
                        sm.lore(TextUtil.lore(
                            "<#CBD5E1>Mundo: " + target.getWorld().getName(),
                            "<#4ADE80>▸ Clic para enviar solicitud de TP"
                        ));
                        skull.setItemMeta(sm);
                    }
                    gui.set(slot++, skull, e -> {
                        tapSound(p);
                        plugin.phone().requestPlayerTeleport(p, target);
                    });
                }
            }
        }

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 6. CUADROS Y GIFS (INTEGRADO CON CUSTOMFRAMES) ====================

    public void openCuadrosApp(Player p) {
        PhoneHolder gui = createPhoneScreen("cuadros", "ctm:gui_cel_app");
        List<FrameRecord> frames = plugin.phone().listPlayerCustomFrames(p.getUniqueId());
        int limit = plugin.phone().getCustomFramesLimit(p);
        String limitStr = limit == Integer.MAX_VALUE ? "∞" : String.valueOf(limit);

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_cuadros", Material.PAINTING,
            "<#FACC15><bold>Cuadros y GIFs</bold> <#94A3B8>(" + frames.size() + "/" + limitStr + ")",
            List.of("<#CBD5E1>Imágenes 500 S//bloque · GIFs 1,200 S//bloque")), null);
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.LIME_DYE,
            "<#4ADE80><bold>+ Crear Cuadro (Dialog)</bold>",
            List.of("<#CBD5E1>Mira tu pared de Item Frames primero", "<#94A3B8>Abre formulario nativo para pegar URL")),
            e -> { tapSound(p); p.closeInventory(); dialogs.openCuadroCreate(p); });

        if (!plugin.phone().isCustomFramesReady()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.BARRIER, "<#F87171>Plugin CustomFrames no cargado", List.of()), null);
        } else if (frames.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.ITEM_FRAME, "<#94A3B8>No tienes cuadros activos (0/" + limitStr + ")",
                List.of("<#CBD5E1>Coloca una pared de Item Frames, mírala", "<#CBD5E1>y pulsa <#4ADE80>+ Crear Cuadro <#CBD5E1>o usa <#FACC15>/cuadro crear")), null);
        } else {
            int slot = 20;
            for (FrameRecord r : frames) {
                if (slot >= 44) break;
                gui.set(slot, ItemUtil.buildGuiIcon(null, r.type() == FrameRecord.MediaType.GIF ? Material.GLOW_ITEM_FRAME : Material.PAINTING,
                    "<#FACC15><bold>" + r.name() + "</bold> <#38BDF8>[" + r.type() + " " + r.width() + "×" + r.height() + "]",
                    List.of(
                        "<#CBD5E1>Ubicación: " + r.worldName() + " (" + r.originX() + ", " + r.originY() + ", " + r.originZ() + ")",
                        "<#94A3B8>Pagado: " + TextUtil.formatSoles(r.pricePaid()),
                        "<#F87171>▸ Shift+Clic para eliminar y liberar cupo"
                    )), e -> {
                    tapSound(p);
                    if (e.isShiftClick()) {
                        plugin.phone().deleteCustomFrameFromPhone(p, r.name());
                        openCuadrosApp(p);
                    }
                });
                slot += 2;
            }
        }

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 6B. APP MONTURAS (RANGO 3+, TIENDA E INVOCACIÓN) ====================

    public void openMonturasApp(Player p) {
        PhoneHolder gui = createPhoneScreen("monturas", "ctm:gui_cel_app");
        int rank = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon(null, Material.SADDLE,
            "<#FACC15><bold>Monturas Especiales</bold> <#94A3B8>(Rango 3+)",
            List.of("<#CBD5E1>Compra e invoca monturas desde tu Celular", "<#94A3B8>Tu rango actual: N" + rank)), null);

        var llama = plugin.mounts().getMount("llama");
        boolean ownsLlama = plugin.mounts().ownsMount(p.getUniqueId(), "llama");
        gui.set(21, ItemUtil.buildGuiIcon(null, Material.LEATHER_HORSE_ARMOR,
            "<#FACC15><bold>" + llama.displayName() + "</bold>",
            ownsLlama
                ? List.of("<#4ADE80>✔ En tu propiedad", "<#CBD5E1>Montura rápida de montaña", "<#38BDF8>▸ Clic para Invocar / Guardar")
                : List.of("<#CBD5E1>Montura rápida de montaña", "<#94A3B8>Requisito: <#FACC15>Rango " + llama.minRank() + "+", "<#FACC15>Precio: " + TextUtil.formatSoles(llama.priceSoles()), "<#4ADE80>▸ Clic para Comprar")),
            e -> {
                tapSound(p);
                if (ownsLlama) {
                    p.closeInventory();
                    plugin.mounts().summonOrDismiss(p, "llama");
                } else if (plugin.mounts().buyMount(p, "llama")) {
                    openMonturasApp(p);
                }
            });

        var condor = plugin.mounts().getMount("condor");
        boolean ownsCondor = plugin.mounts().ownsMount(p.getUniqueId(), "condor");
        gui.set(23, ItemUtil.buildGuiIcon(null, Material.FEATHER,
            "<#38BDF8><bold>" + condor.displayName() + "</bold>",
            ownsCondor
                ? List.of("<#4ADE80>✔ En tu propiedad", "<#CBD5E1>Salto alto + Planeo andino", "<#38BDF8>▸ Clic para Invocar / Guardar")
                : List.of("<#CBD5E1>Salto alto + Planeo andino", "<#94A3B8>Requisito: <#FACC15>Rango " + condor.minRank() + "+", "<#FACC15>Precio: " + TextUtil.formatSoles(condor.priceSoles()), "<#4ADE80>▸ Clic para Comprar")),
            e -> {
                tapSound(p);
                if (ownsCondor) {
                    p.closeInventory();
                    plugin.mounts().summonOrDismiss(p, "condor");
                } else if (plugin.mounts().buyMount(p, "condor")) {
                    openMonturasApp(p);
                }
            });

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 7. AJUSTES Y SELECTOR DE 5 FONDOS (/fondo) ====================

    public void openAjustes(Player p) {
        PhoneHolder gui = createPhoneScreen("ajustes", "ctm:gui_cel_app");
        String currentTheme = plugin.phone().getWallpaper(p.getUniqueId());
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        boolean notif = plugin.db().isPhoneNotificationsEnabled(p.getUniqueId());

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
            "<#8ED5FF><bold>Ajustes y Fondos del Celular</bold>",
            List.of("<#CBD5E1>También puedes usar <#FACC15>/fondo <tema>")), null);

        // 5 Wallpapers in Row 2 (slots 19, 20, 22, 24, 25)
        record ThemeCard(String id, Material mat, String color, String desc) {}
        List<ThemeCard> cards = List.of(
            new ThemeCard("oscuro", Material.BLACK_CONCRETE, "<#8ED5FF>", "Sobrio pixel-art oscuro (Por defecto)"),
            new ThemeCard("jenny", Material.EMERALD, "<#F472B6>", "Wallpaper meme Jenny del prototipo Stitch"),
            new ThemeCard("andino", Material.BLUE_ICE, "<#38BDF8>", "Nevado Andino y Sol de La Rinconada"),
            new ThemeCard("chicha", Material.MAGENTA_GLAZED_TERRACOTTA, "<#FACC15>", "Cartel Chicha Neón nocturno de Lima"),
            new ThemeCard("nether", Material.MAGMA_BLOCK, "<#FB923C>", "Forja de Obsidiana y Magma")
        );
        int[] slots = {19, 20, 22, 24, 25};
        for (int i = 0; i < cards.size() && i < slots.length; i++) {
            ThemeCard tc = cards.get(i);
            boolean active = tc.id().equals(currentTheme);
            gui.set(slots[i], ItemUtil.buildGuiIcon(null, tc.mat(),
                tc.color() + "<bold>" + plugin.phone().getWallpaperDisplayName(tc.id()) + "</bold>"
                    + (active ? " <#4ADE80>✔" : ""),
                List.of(
                    "<#CBD5E1>" + tc.desc(),
                    "<#94A3B8>Comando rápido: /fondo " + tc.id(),
                    active ? "<#4ADE80>Fondo activo actualmente" : "<#FACC15>▸ Clic para aplicar fondo"
                )), e -> {
                tapSound(p);
                plugin.phone().setWallpaper(p, tc.id());
                openPhoneHome(p);
            });
        }

        // Row 4 Toggles: HUD (37), Notificaciones (39), Vista Angosto/Ancho (41), Recuperar Celular (43)
        boolean isNarrow = plugin.phone().isNarrowLayout(p.getUniqueId());
        gui.set(37, ItemUtil.buildGuiIcon(null, prof.hudCardEnabled() ? Material.LIME_DYE : Material.GRAY_DYE,
            "<#FACC15>HUD en pantalla: " + (prof.hudCardEnabled() ? "<#4ADE80>ACTIVADO" : "<#F87171>OCULTO"),
            List.of("<#CBD5E1>Scoreboard lateral, Maná y Soroche", "<#4ADE80>▸ Clic para mostrar/ocultar (/hud)")),
            e -> {
                tapSound(p);
                plugin.db().updatePlayerColumn(p.getUniqueId(), "hud_card_enabled", prof.hudCardEnabled() ? 0 : 1);
                if (plugin.scoreboard() != null) plugin.scoreboard().refreshPlayerNow(p);
                openAjustes(p);
            });

        gui.set(39, ItemUtil.buildGuiIcon(null, notif ? Material.BELL : Material.GRAY_DYE,
            "<#38BDF8>Notificaciones del Celular: " + (notif ? "<#4ADE80>ACTIVAS" : "<#F87171>SILENCIADAS"),
            List.of("<#CBD5E1>Alertas de Whasacarft y Habla Pe", "<#4ADE80>▸ Clic para alternar")),
            e -> {
                tapSound(p);
                plugin.db().updatePlayerColumn(p.getUniqueId(), "phone_notifications", notif ? 0 : 1);
                openAjustes(p);
            });

        gui.set(41, ItemUtil.buildGuiIcon(null, isNarrow ? Material.ENDER_EYE : Material.CHEST,
            "<#C084FC>Interfaz: " + (isNarrow ? "<#4ADE80>Angosta (5 cols)" : "<#FACC15>Clásica Ancha (v1)"),
            List.of(
                "<#CBD5E1>Alterna en vivo entre la versión angosta",
                "<#CBD5E1>y la versión clásica v1 guardada.",
                "<#94A3B8>Comandos: /cel modo angosto | /cel modo ancho",
                "<#4ADE80>▸ Clic para cambiar de vista"
            )),
            e -> {
                plugin.phone().setPhoneLayout(p, isNarrow ? "wide" : "narrow");
                openPhoneHome(p);
            });

        gui.set(43, ItemUtil.buildGuiIcon("ctm:hat_chullo", Material.LEATHER_HELMET,
            "<#F472B6><bold>Armario / Cosméticos 3D</bold>",
            List.of("<#CBD5E1>Sombreros 3D peruanos y Auras/Estelas", "<#94A3B8>Comando rápido: <#FACC15>/cosmeticos", "<#4ADE80>▸ Clic para abrir Armario")),
            e -> {
                tapSound(p);
                openCosmeticos(p);
            });

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    // ==================== 8. ARMARIO DE COSMÉTICOS 3D (SOMBREROS Y AURAS) ====================

    public void openCosmeticos(Player p) {
        PhoneHolder gui = createPhoneScreen("cosmeticos", "ctm:gui_cel_app");
        String curHat = plugin.cosmetics().getEquippedHat(p.getUniqueId());
        String curAura = plugin.cosmetics().getEquippedAura(p.getUniqueId());

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Ajustes", List.of()),
            e -> { tapSound(p); openAjustes(p); });
        gui.set(4, ItemUtil.buildGuiIcon("ctm:hat_corona_inti", Material.GOLDEN_HELMET,
            "<#FACC15><bold>Armario / Cosméticos 3D</bold>",
            List.of("<#CBD5E1>Personaliza tu personaje sin perder armadura", "<#94A3B8>Si quitas tu sombrero, tus cascos T2/T3 muestran su cresta 3D")), null);

        // Row 1 (slots 11..15): 5 Sombreros 3D + slot 16 Quitar sombrero
        int[] hatSlots = {11, 12, 13, 14, 15};
        for (int i = 0; i < com.elfr8d.chichatuminecraft.ui.CosmeticManager.HATS.size() && i < hatSlots.length; i++) {
            var h = com.elfr8d.chichatuminecraft.ui.CosmeticManager.HATS.get(i);
            boolean active = h.id().equals(curHat);
            boolean unlocked = plugin.cosmetics().canUseHat(p, h);
            gui.set(hatSlots[i], ItemUtil.buildGuiIcon(h.itemId(), Material.PAPER,
                h.displayName() + (active ? " <#4ADE80>✔" : ""),
                List.of(
                    "<#CBD5E1>" + h.desc(),
                    unlocked ? (active ? "<#4ADE80>Equipado actualmente" : "<#FACC15>▸ Clic para equipar")
                        : "<#F87171>🔒 Requiere Rango N" + h.requiredRank()
                )), e -> {
                tapSound(p);
                plugin.cosmetics().equipHat(p, active ? "" : h.id());
                openCosmeticos(p);
            });
        }
        gui.set(16, ItemUtil.buildGuiIcon(null, Material.BARRIER,
            "<#94A3B8>Quitar Sombrero",
            List.of("<#CBD5E1>Muestra tu casco / cresta 3D de armadura")),
            e -> {
                tapSound(p);
                plugin.cosmetics().equipHat(p, "");
                openCosmeticos(p);
            });

        // Row 3 (slots 29..32): 4 Auras/Estelas + slot 33 Quitar aura
        Material[] auraMats = {Material.MAGENTA_DYE, Material.SNOWBALL, Material.BLAZE_POWDER, Material.SUNFLOWER};
        int[] auraSlots = {29, 30, 31, 32};
        for (int i = 0; i < com.elfr8d.chichatuminecraft.ui.CosmeticManager.AURAS.size() && i < auraSlots.length; i++) {
            var a = com.elfr8d.chichatuminecraft.ui.CosmeticManager.AURAS.get(i);
            boolean active = a.id().equals(curAura);
            boolean unlocked = plugin.cosmetics().canUseAura(p, a);
            String lockTxt = a.requiresBossKill() ? "🔒 Requiere matar 1 Jefe" : "🔒 Requiere Rango N" + a.requiredRank();
            gui.set(auraSlots[i], ItemUtil.buildGuiIcon(null, auraMats[i],
                a.displayName() + (active ? " <#4ADE80>✔" : ""),
                List.of(
                    "<#CBD5E1>" + a.desc(),
                    unlocked ? (active ? "<#4ADE80>Aura activa" : "<#FACC15>▸ Clic para activar") : "<#F87171>" + lockTxt
                )), e -> {
                tapSound(p);
                plugin.cosmetics().equipAura(p, active ? "" : a.id());
                openCosmeticos(p);
            });
        }
        gui.set(33, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
            "<#94A3B8>Desactivar Aura",
            List.of("<#CBD5E1>Quita las partículas alrededor tuyo")),
            e -> {
                tapSound(p);
                plugin.cosmetics().equipAura(p, "");
                openCosmeticos(p);
            });

        // Slot 40: Toggle opcional para mostrar/ocultar tu sombrero cosmético en tu propio slot 5
        boolean selfVis = plugin.cosmetics().isSelfPreviewEnabled(p.getUniqueId());
        gui.set(40, ItemUtil.buildGuiIcon(null, selfVis ? Material.ENDER_EYE : Material.ENDER_PEARL,
            "<#8ED5FF>Ver mi cosmético propio: " + (selfVis ? "<#4ADE80>VISIBLE (0ms lag)" : "<#FACC15>OCULTO (ver casco real)"),
            List.of(
                "<#CBD5E1>Usa CustomHeadLayer nativo: 0ms lag y nunca tapa 1ra persona.",
                "<#CBD5E1>Desactívalo si quieres ver tu casco real en el slot de armadura.",
                "<#94A3B8>Comando rápido: <#FACC15>/cosmeticos ver"
            )),
            e -> {
                plugin.cosmetics().toggleSelfPreview(p);
                openCosmeticos(p);
            });

        mountNavBar(gui, p, () -> openAjustes(p));
        p.openInventory(gui.inv);
    }

    // ==================== 10. LA TINKA CHICHA (SORTEO SEMANAL EN VIVO) ====================

    public void openTinkaApp(Player p) {
        PhoneHolder gui = createPhoneScreen("tinka", "ctm:gui_cel_app");
        var eco = plugin.economyConfig();
        var tinka = plugin.tinka();
        double pool = tinka != null ? tinka.getPoolSoles() : 0.0;
        String countdown = tinka != null ? tinka.formatCountdownToNextDraw() : "-";
        String lastWinners = tinka != null ? tinka.getLastWinnersSummary() : "Aún sin sorteos realizados";
        DatabaseManager.TinkaEntryRecord entry = plugin.db().getTinkaEntry(p.getUniqueId(), p.getName());

        double minContrib = eco.tinkaMinWeeklyContribution();
        boolean qualified = entry.weeklyContrib() + 1e-6 >= minContrib;
        int maxTickets = eco.tinkaMaxExtraTickets();
        double ticketPrice = eco.tinkaExtraTicketPrice();
        double weight = com.elfr8d.chichatuminecraft.economy.TinkaManager.computePlayerWeight(
            entry.extraTickets(), eco.tinkaExtraTicketWeight());
        double estPrize = com.elfr8d.chichatuminecraft.economy.TinkaManager.computePrizePerWinner(
            pool, eco.tinkaWinnerShareRatio(), eco.tinkaMaxPayoutPerWinner());
        int liveEligibleNow = tinka != null ? tinka.collectLiveEligibleCandidates().size() : 0;

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW, "<#8ED5FF>◀ Inicio", List.of()),
            e -> { tapSound(p); openPhoneHome(p); });
        gui.set(4, ItemUtil.buildGuiIcon(null, Material.GOLD_BLOCK,
            "<#FACC15><bold>🎰 La Tinka Chicha · " + TextUtil.formatSoles(pool) + "</bold>",
            List.of(
                "<#CBD5E1>Sorteo EN VIVO: <#38BDF8>Sábados 9:00 PM (hora Perú)",
                "<#CBD5E1>Faltan: <#4ADE80>" + countdown + " <#94A3B8>· Clasificados online ahora: <#FACC15>" + liveEligibleNow
            )), null);

        gui.set(20, ItemUtil.buildGuiIcon(null, Material.CHEST,
            "<#FACC15><bold>💰 Bóveda y Premios</bold>",
            List.of(
                "<#CBD5E1>Pozo acumulado: <#4ADE80><bold>" + TextUtil.formatSoles(pool) + "</bold>",
                "<#CBD5E1>Pozo mínimo para reventar: <#FACC15>" + TextUtil.formatSoles(eco.tinkaMinPoolToDraw()),
                "<#CBD5E1>Premio estimado c/u (" + eco.tinkaWinnersCount() + " bolillas): <#4ADE80>"
                    + TextUtil.formatSoles(estPrize) + " <#94A3B8>(tope " + TextUtil.formatSoles(eco.tinkaMaxPayoutPerWinner()) + ")",
                "<#94A3B8>El 25% restante queda como Pozo Semilla",
                "<#38BDF8>Último sorteo: <#CBD5E1>" + lastWinners
            )), null);

        gui.set(22, ItemUtil.buildGuiIcon(null, qualified ? Material.LIME_CONCRETE : Material.YELLOW_CONCRETE,
            qualified ? "<#4ADE80><bold>✔ Estás Clasificado esta semana</bold>" : "<#FACC15><bold>⏳ Clasificación en progreso</bold>",
            List.of(
                "<#CBD5E1>Tu aporte semanal al pozo: <#38BDF8>" + TextUtil.formatSoles(entry.weeklyContrib())
                    + " <#94A3B8>/ " + TextUtil.formatSoles(minContrib),
                qualified
                    ? "<#4ADE80>¡Listo! Conéctate el sábado a las 9:00 PM para participar en vivo."
                    : "<#CBD5E1>Usa Ender Drive, /mercado o servicios para completar tu aporte.",
                "<#94A3B8>Requisito del sorteo: estar conectado en vivo a las 9:00 PM"
            )), null);

        int pctBonus = (int) Math.round(entry.extraTickets() * eco.tinkaExtraTicketWeight() * 100.0);
        int perTicketPct = (int) Math.round(eco.tinkaExtraTicketWeight() * 100.0);
        List<String> ticketLore = new ArrayList<>();
        ticketLore.add("<#CBD5E1>Tus boletos esta semana: <#FACC15>" + entry.extraTickets() + "/" + maxTickets);
        ticketLore.add("<#CBD5E1>Tu peso de suerte: <#38BDF8>×" + String.format(java.util.Locale.US, "%.2f", weight)
            + " <#94A3B8>(+" + pctBonus + "% sobre la base)");
        ticketLore.add("<#94A3B8>Cada boleto cuesta <#FACC15>" + TextUtil.formatSoles(ticketPrice)
            + " <#94A3B8>(+" + perTicketPct + "% suerte · 50% va al pozo)");
        if (!qualified) {
            ticketLore.add("<#F87171>🔒 Clasifica primero (" + TextUtil.formatSoles(minContrib) + " de aporte) para comprar");
        } else if (entry.extraTickets() >= maxTickets) {
            ticketLore.add("<#4ADE80>✔ Tope semanal de boletos alcanzado");
        } else {
            ticketLore.add("<#4ADE80>▸ Clic para comprar 1 boleto extra (" + TextUtil.formatSoles(ticketPrice) + ")");
        }
        gui.set(24, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#FACC15><bold>🎟 Boletos Extra (" + entry.extraTickets() + "/" + maxTickets + ")</bold>",
            ticketLore), e -> {
            tapSound(p);
            if (tinka != null && tinka.buyExtraTicket(p)) {
                openTinkaApp(p);
            }
        });

        gui.set(31, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8><bold>ℹ ¿Cómo se llena La Tinka?</bold>",
            List.of(
                "<#CBD5E1>• <#4ADE80>100% <#CBD5E1>de tus viajes en Ender Drive",
                "<#CBD5E1>• <#4ADE80>50% <#CBD5E1>del impuesto retenido en /mercado",
                "<#CBD5E1>• <#4ADE80>25% <#CBD5E1>de Pase Minero, Cucardas y Cofre Ender",
                "<#CBD5E1>• <#4ADE80>50% <#CBD5E1>de cada Boleto Extra comprado",
                "<#94A3B8>Si no hay mín. 2 conectados o pozo mínimo, ¡todo se acumula!"
            )), null);

        mountNavBar(gui, p, () -> openPhoneHome(p));
        p.openInventory(gui.inv);
    }

    private static List<String> wrapLines(String text, int maxChars, String colorPrefix) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) return lines;
        String[] words = text.split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            if (cur.length() + w.length() + 1 > maxChars && !cur.isEmpty()) {
                lines.add(colorPrefix + cur);
                cur.setLength(0);
            }
            if (!cur.isEmpty()) cur.append(' ');
            cur.append(w);
        }
        if (!cur.isEmpty()) lines.add(colorPrefix + cur);
        return lines;
    }
}
