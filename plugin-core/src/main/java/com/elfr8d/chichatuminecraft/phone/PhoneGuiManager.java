package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Modular Smartphone GUI Coordinator (54-slot CraftEngine 176x221 phone chassis, Block 7A/7B).
 *
 * <p>Delegates domain screens to:
 * <ul>
 *   <li>{@link PhoneHomeView} — Home screen (Top Bar, 12 Apps by functional block, Persistent Dock)</li>
 *   <li>{@link PhoneSocialView} — Whasacraft, Contactos, and Habla Pe</li>
 *   <li>{@link PhoneTravelView} — Ubícate P and Ender Drive</li>
 *   <li>{@link PhoneEconomyRpgView} — Crepy Bank, La Tinka, Cuadros, Monturas, Ajustes, Cosméticos, and Wiki</li>
 * </ul>
 */
public final class PhoneGuiManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final PhoneDialogFactory dialogs;
    private final PhoneLayoutSpec.NavHistory navHistory = new PhoneLayoutSpec.NavHistory();

    private final PhoneHomeView homeView;
    private final PhoneSocialView socialView;
    private final PhoneTravelView travelView;
    private final PhoneEconomyRpgView economyRpgView;
    private final PhoneClanView clanView;

    public PhoneGuiManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.dialogs = new PhoneDialogFactory(plugin);
        this.homeView = new PhoneHomeView(this);
        this.socialView = new PhoneSocialView(this);
        this.travelView = new PhoneTravelView(this);
        this.economyRpgView = new PhoneEconomyRpgView(this);
        this.clanView = new PhoneClanView(this);
    }

    static final class PhoneHolder implements InventoryHolder {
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
            if (handler != null) {
                actions.put(slot, handler);
            } else {
                actions.remove(slot);
            }
        }
    }

    ChichaTuMinecraftCore plugin() {
        return plugin;
    }

    PhoneDialogFactory dialogs() {
        return dialogs;
    }

    PhoneLayoutSpec.NavHistory navHistory() {
        return navHistory;
    }

    public static Inventory createPhoneInventory(InventoryHolder holder, String ceImageId) {
        String titleMm = "<white><shift:-8><image:" + ceImageId + "></white>";
        return Bukkit.createInventory(holder, PhoneLayoutSpec.INVENTORY_SIZE, TextUtil.mm(titleMm));
    }

    PhoneHolder createPhoneScreen(String appId, String ceImageId) {
        PhoneHolder holder = new PhoneHolder(appId);
        holder.inv = createPhoneInventory(holder, ceImageId);
        return holder;
    }

    PhoneHolder createSubAppScreen(Player p, String appId) {
        boolean narrow = plugin.phone().isNarrowLayout(p.getUniqueId());
        if (narrow) {
            String theme = plugin.phone().getWallpaper(p.getUniqueId());
            return createPhoneScreen(appId, "ctm:gui_cel_narrow_" + theme);
        }
        return createPhoneScreen(appId, "ctm:gui_cel_app");
    }

    void presentPhoneScreen(Player p, PhoneHolder gui, PhoneLayoutSpec.PhoneScreen screen) {
        mountNavBar(gui, p, screen);
        boolean narrow = plugin.phone().isNarrowLayout(p.getUniqueId());
        if (narrow && plugin.phoneMask() != null) {
            plugin.phoneMask().markNextWindowAsNarrowPhone(p.getUniqueId());
        }
        p.openInventory(gui.inv);
    }

    public void tapSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.25f);
    }

    public void pushScreenHistory(Player p, PhoneLayoutSpec.PhoneScreen screen) {
        if (p != null && screen != null) {
            navHistory.push(p.getUniqueId(), screen);
        }
    }

    public void mountExternalNavBar(
        Inventory inv,
        Map<Integer, Consumer<InventoryClickEvent>> actions,
        Player p,
        PhoneLayoutSpec.PhoneScreen currentScreen,
        Runnable beforeNavigate
    ) {
        boolean canGoBack = currentScreen != PhoneLayoutSpec.PhoneScreen.HOME && navHistory.canGoBack(p.getUniqueId());
        inv.setItem(PhoneLayoutSpec.SLOT_DOCK_BACK, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            canGoBack ? "<#8ED5FF><bold>◀ Atrás</bold>" : "<#64748B><bold>◀ Atrás</bold>",
            List.of(canGoBack ? "<#94A3B8>Volver a la pantalla anterior" : "<#64748B>Estás en la pantalla principal")));
        actions.put(PhoneLayoutSpec.SLOT_DOCK_BACK, e -> {
            tapSound(p);
            if (currentScreen == PhoneLayoutSpec.PhoneScreen.HOME) return;
            if (beforeNavigate != null) beforeNavigate.run();
            openScreen(p, navHistory.popBack(p.getUniqueId()));
        });

        inv.setItem(PhoneLayoutSpec.SLOT_DOCK_HOME, ItemUtil.buildGuiIcon("ctm:celular", Material.COMPASS,
            "<#38BDF8><bold>⌂ Inicio</bold>", List.of("<#94A3B8>Ir a la pantalla principal")));
        actions.put(PhoneLayoutSpec.SLOT_DOCK_HOME, e -> {
            tapSound(p);
            if (beforeNavigate != null) beforeNavigate.run();
            openPhoneHome(p);
        });

        inv.setItem(PhoneLayoutSpec.SLOT_DOCK_CLOSE, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✖ Cerrar</bold>", List.of("<#94A3B8>Guardar celular")));
        actions.put(PhoneLayoutSpec.SLOT_DOCK_CLOSE, e -> {
            tapSound(p);
            if (beforeNavigate != null) beforeNavigate.run();
            navHistory.clear(p.getUniqueId());
            p.closeInventory();
        });
    }

    void mountNavBar(PhoneHolder gui, Player p, PhoneLayoutSpec.PhoneScreen currentScreen) {
        boolean canGoBack = currentScreen != PhoneLayoutSpec.PhoneScreen.HOME && navHistory.canGoBack(p.getUniqueId());
        gui.set(PhoneLayoutSpec.SLOT_DOCK_BACK, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            canGoBack ? "<#8ED5FF><bold>◀ Atrás</bold>" : "<#64748B><bold>◀ Atrás</bold>",
            List.of(canGoBack ? "<#94A3B8>Volver a la pantalla anterior" : "<#64748B>Estás en la pantalla principal")),
            e -> {
                tapSound(p);
                if (currentScreen == PhoneLayoutSpec.PhoneScreen.HOME) {
                    return;
                }
                PhoneLayoutSpec.PhoneScreen prev = navHistory.popBack(p.getUniqueId());
                openScreen(p, prev);
            });

        gui.set(PhoneLayoutSpec.SLOT_DOCK_HOME, ItemUtil.buildGuiIcon("ctm:celular", Material.COMPASS,
            "<#38BDF8><bold>⌂ Inicio</bold>", List.of("<#94A3B8>Ir a la pantalla principal")),
            e -> {
                tapSound(p);
                openPhoneHome(p);
            });

        gui.set(PhoneLayoutSpec.SLOT_DOCK_CLOSE, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✖ Cerrar</bold>", List.of("<#94A3B8>Guardar celular")),
            e -> {
                tapSound(p);
                navHistory.clear(p.getUniqueId());
                p.closeInventory();
            });
    }

    void openScreen(Player p, PhoneLayoutSpec.PhoneScreen screen) {
        if (screen == null) {
            openPhoneHome(p);
            return;
        }
        switch (screen) {
            case HOME -> openPhoneHome(p);
            case WHASACRAFT -> openWhasacarft(p, null);
            case CONTACTOS -> openContactos(p);
            case HABLA_PE -> openHablaPe(p, "Todo");
            case UBICATEPE -> openUbicatepe(p, "Todo");
            case ENDER_DRIVE -> openEnderDrive(p, false);
            case CREPY_BANK -> openCrepyBank(p);
            case TINKA -> openTinkaApp(p);
            case CUADROS -> openCuadrosApp(p);
            case MONTURAS -> openMonturasApp(p);
            case AJUSTES -> openAjustes(p);
            case COSMETICOS -> openCosmeticos(p);
            case BOTANY_LAB -> openBotanyLab(p);
            case CLANES -> openClanes(p);
            case CLANES_MIEMBROS -> clanView.openMembers(p, 0);
            case CLANES_INVITAR -> clanView.openInvite(p, 0);
            case CLANES_EXPLORAR -> clanView.openExplore(p, 0);
            case CLANES_ALIANZAS -> clanView.openAllies(p, 0);
            case CLANES_AJUSTES -> clanView.openSettings(p);
            case CLANES_BANEADOS -> clanView.openBanned(p, 0);
            case CLANES_COLOR -> clanView.openColorPicker(p);
            case WIKI_INDEX -> openWikiIndex(p);
            case WIKI_PRIMEROS_PASOS -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.PRIMEROS_PASOS);
            case WIKI_ECONOMIA -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.ECONOMIA);
            case WIKI_MERCADO -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.MERCADO);
            case WIKI_JOBS -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.JOBS);
            case WIKI_FORJA -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.FORJA);
            case WIKI_RULETA -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.RULETA);
            case WIKI_RINCONADA -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.RINCONADA);
            case WIKI_SOCIAL -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.SOCIAL);
            case WIKI_BOTANY -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.BOTANY);
            case WIKI_CLANES -> openWikiTopic(p, PhoneLayoutSpec.WikiTopic.CLANES);
        }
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

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof PhoneHolder)) return;
        if (event.getReason() == InventoryCloseEvent.Reason.PLAYER) {
            navHistory.clear(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        navHistory.clear(event.getPlayer().getUniqueId());
    }

    // ==================== PUBLIC ENTRYPOINTS ====================

    public void openPhoneHome(Player p) {
        homeView.open(p);
    }

    public void openPhoneHomeNarrow(Player p) {
        homeView.open(p);
    }

    public void openPhoneHomeWide(Player p) {
        homeView.open(p);
    }

    public void openWhasacarft(Player p, UUID selectedPeer) {
        socialView.openWhasacarft(p, selectedPeer);
    }

    public void openContactos(Player p) {
        socialView.openContactos(p);
    }

    public void openHablaPe(Player p, String filter) {
        socialView.openHablaPe(p, filter);
    }

    public void openUbicatepe(Player p, String catFilter) {
        travelView.openUbicatepe(p, catFilter);
    }

    public void openEnderDrive(Player p, boolean playersTab) {
        travelView.openEnderDrive(p, playersTab);
    }

    public void openCrepyBank(Player p) {
        economyRpgView.openCrepyBank(p);
    }

    public void openTinkaApp(Player p) {
        economyRpgView.openTinkaApp(p);
    }

    public void openCuadrosApp(Player p) {
        economyRpgView.openCuadrosApp(p);
    }

    public void openMonturasApp(Player p) {
        economyRpgView.openMonturasApp(p);
    }

    public void openAjustes(Player p) {
        economyRpgView.openAjustes(p);
    }

    public void openCosmeticos(Player p) {
        economyRpgView.openCosmeticos(p);
    }

    public void openBotanyLab(Player p) {
        if (plugin.botanyGui() != null) {
            plugin.botanyGui().openLab(p);
        }
    }

    public void openClanes(Player p) { clanView.openMain(p); }
    public void openClanMembers(Player p, int page) { clanView.openMembers(p, page); }
    public void openClanSettings(Player p) { clanView.openSettings(p); }

    public void openWikiIndex(Player p) {
        economyRpgView.openWikiIndex(p);
    }

    public void openWikiTopic(Player p, PhoneLayoutSpec.WikiTopic topic) {
        economyRpgView.openWikiTopic(p, topic);
    }

    static List<String> wrapLines(String text, int maxChars, String colorPrefix) {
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
