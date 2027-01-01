package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.momirealms.craftengine.core.font.BitmapImage;
import net.momirealms.craftengine.core.font.FontManager;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Enables the sleek narrow 5-column smartphone GUI (with transparent generic_54.png) while keeping
 * ALL normal survival chests, barrels, ender chests, and third-party GUIs 100% vanilla:
 * 1. Injects pixel-perfect ctm:vanilla_chest_<1..6> into any GENERIC_9x1..9x6 OPEN_WINDOW packet
 *    that does not already have a CraftEngine GUI background.
 * 2. Visually hides the player's bottom 36 inventory slots (54..89) in outbound packets ONLY while
 *    the narrow 5-column smartphone is open (server-side inventory is never touched; resynced on close).
 */
public final class PhonePacketMaskManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Long> pendingNarrowPhone = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> activeNarrowWindowId = new ConcurrentHashMap<>();
    private PacketListenerCommon packetListener;
    private boolean hooked;

    public PhonePacketMaskManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            plugin.getLogger().warning("PacketEvents no está activo: no se puede inyectar fondo vanilla de cofres ni ocultar slots del celular angosto.");
            return;
        }
        try {
            this.packetListener = PacketEvents.getAPI().getEventManager().registerListener(
                new PacketListenerAbstract(PacketListenerPriority.HIGH) {
                    @Override
                    public void onPacketSend(PacketSendEvent event) {
                        handleOutboundPacket(event);
                    }
                }
            );
            this.hooked = true;
            plugin.getLogger().info("PhonePacketMaskManager activado con PacketEvents (cofres vanilla + celular angosto 5 columnas).");
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "No se pudo registrar PhonePacketMaskManager en PacketEvents", t);
        }
    }

    public void stop() {
        if (hooked && packetListener != null) {
            try {
                PacketEvents.getAPI().getEventManager().unregisterListener(packetListener);
            } catch (Throwable ignored) {}
        }
        pendingNarrowPhone.clear();
        activeNarrowWindowId.clear();
        hooked = false;
    }

    public boolean isHooked() {
        return hooked;
    }

    /**
     * Must be invoked immediately before opening the narrow 5-column phone inventory.
     */
    public void markNextWindowAsNarrowPhone(UUID playerUuid) {
        pendingNarrowPhone.put(playerUuid, System.currentTimeMillis());
    }

    private void handleOutboundPacket(PacketSendEvent event) {
        var user = event.getUser();
        if (user == null || user.getUUID() == null) return;
        UUID uid = user.getUUID();

        if (event.getPacketType() == PacketType.Play.Server.OPEN_WINDOW) {
            WrapperPlayServerOpenWindow wrapper = new WrapperPlayServerOpenWindow(event);
            int type = wrapper.getType(); // 0..5 => GENERIC_9x1..GENERIC_9x6

            Long pendingTs = pendingNarrowPhone.remove(uid);
            if (pendingTs != null && (System.currentTimeMillis() - pendingTs) < 5000L && type == 5) {
                activeNarrowWindowId.put(uid, wrapper.getContainerId());
                return; // Narrow phone already supplies ctm:gui_cel_narrow_<theme>
            }

            // Any other window closes the narrow phone mask
            activeNarrowWindowId.remove(uid);

            if (type >= 0 && type <= 5) {
                Component title = wrapper.getTitle();
                if (!hasCustomGuiBackground(title)) {
                    Component wrapped = wrapWithVanillaChest(type + 1, title);
                    if (wrapped != null) {
                        wrapper.setTitle(wrapped);
                        event.markForReEncode(true);
                    }
                }
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
            Integer activeWid = activeNarrowWindowId.get(uid);
            if (activeWid == null) return;
            WrapperPlayServerWindowItems wrapper = new WrapperPlayServerWindowItems(event);
            if (wrapper.getWindowId() != activeWid) return;

            List<ItemStack> items = wrapper.getItems();
            if (items != null && items.size() > 54) {
                List<ItemStack> masked = new ArrayList<>(items);
                for (int i = 54; i < masked.size(); i++) {
                    masked.set(i, ItemStack.EMPTY);
                }
                wrapper.setItems(masked);
                event.markForReEncode(true);
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
            Integer activeWid = activeNarrowWindowId.get(uid);
            if (activeWid == null) return;
            WrapperPlayServerSetSlot wrapper = new WrapperPlayServerSetSlot(event);
            if (wrapper.getWindowId() == activeWid && wrapper.getSlot() >= 54) {
                wrapper.setItem(ItemStack.EMPTY);
                event.markForReEncode(true);
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Server.CLOSE_WINDOW) {
            activeNarrowWindowId.remove(uid);
        }
    }

    private boolean hasCustomGuiBackground(Component title) {
        if (title == null) return false;
        Set<Integer> customGuiCodepoints = collectCustomGuiCodepoints();
        return scanComponentForGui(title, customGuiCodepoints);
    }

    private boolean scanComponentForGui(Component comp, Set<Integer> customGuiCodepoints) {
        if (comp instanceof TextComponent tc) {
            String content = tc.content();
            if (!content.isEmpty()) {
                if (content.contains("<image:ctm:gui_") || content.contains("<image:ctm:vanilla_chest_")) {
                    return true;
                }
                if (!customGuiCodepoints.isEmpty()) {
                    for (int i = 0; i < content.length(); ) {
                        int cp = content.codePointAt(i);
                        if (customGuiCodepoints.contains(cp)) {
                            return true;
                        }
                        i += Character.charCount(cp);
                    }
                }
            }
        }
        for (Component child : comp.children()) {
            if (scanComponentForGui(child, customGuiCodepoints)) {
                return true;
            }
        }
        return false;
    }

    private Set<Integer> collectCustomGuiCodepoints() {
        Set<Integer> cps = new HashSet<>();
        try {
            FontManager fm = CraftEngine.instance().fontManager();
            if (fm == null) return cps;
            for (var entry : fm.loadedBitmapImages().entrySet()) {
                String val = entry.getKey().value();
                if (val.startsWith("gui_") || val.startsWith("vanilla_chest_")) {
                    BitmapImage bi = entry.getValue();
                    if (bi != null && bi.rows() > 0 && bi.columns() > 0) {
                        cps.add(bi.codepointAt(0, 0));
                    }
                }
            }
        } catch (Throwable ignored) {}
        return cps;
    }

    private Component wrapWithVanillaChest(int rows, Component originalTitle) {
        try {
            FontManager fm = CraftEngine.instance().fontManager();
            if (fm == null || fm.offsetFont() == null) return null;

            Optional<BitmapImage> imgOpt = fm.bitmapImageById(
                net.momirealms.craftengine.core.util.Key.of("ctm", "vanilla_chest_" + rows)
            );
            if (imgOpt.isEmpty()) return null;
            BitmapImage bi = imgOpt.get();

            String glyphStr = new String(Character.toChars(bi.codepointAt(0, 0)));
            Key imgFontKey = Key.key(bi.font().namespace(), bi.font().value());
            Key offsetFontKey = Key.key(fm.offsetFont().font().namespace(), fm.offsetFont().font().value());

            String shiftNeg8 = fm.createRawOffsets(-8);
            // Bitmap width 176px + 1px glyph spacing = 177px advance; shift -169 returns cursor to x=8 (titleLabelX)
            String shiftBack = fm.createRawOffsets(-169);

            Component safeOriginal = originalTitle != null ? originalTitle : Component.empty();
            return Component.empty()
                .append(Component.text(shiftNeg8).font(offsetFontKey))
                .append(Component.text(glyphStr).color(NamedTextColor.WHITE).font(imgFontKey))
                .append(Component.text(shiftBack).font(offsetFontKey))
                .append(safeOriginal);
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean shouldClearPendingOnClose(boolean isOpeningNewWindow) {
        return PhoneLayoutSpec.shouldClearPendingOnClose(isOpeningNewWindow);
    }

    static boolean shouldResyncInventoryAfterClose(boolean playerOnline, boolean hasActiveNarrowWindow) {
        return PhoneLayoutSpec.shouldResyncInventoryAfterClose(playerOnline, hasActiveNarrowWindow);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        UUID uid = p.getUniqueId();
        boolean openingNew = event.getReason() == InventoryCloseEvent.Reason.OPEN_NEW;
        if (shouldClearPendingOnClose(openingNew)) {
            pendingNarrowPhone.remove(uid);
        }
        if (activeNarrowWindowId.remove(uid) != null) {
            // Resync real player inventory & hotbar visually right after closing the masked narrow phone
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (shouldResyncInventoryAfterClose(p.isOnline(), activeNarrowWindowId.containsKey(uid))) {
                    p.updateInventory();
                }
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        pendingNarrowPhone.remove(uid);
        activeNarrowWindowId.remove(uid);
    }
}
