package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Social domain views for the smartphone: Whasacraft, Contactos, and Habla Pe.
 */
final class PhoneSocialView {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final PhoneGuiManager host;

    PhoneSocialView(PhoneGuiManager host) {
        this.host = host;
    }

    void openWhasacarft(Player p, UUID selectedPeer) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "whasacarft");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.WHASACRAFT);

        var liveSession = plugin.whasacraftSessions().registry().getSession(p.getUniqueId());
        boolean liveActive = liveSession.isPresent();
        String livePartner = liveSession.map(WhasacraftSessionManager.ChatSession::partnerName).orElse("");
        int unread = plugin.db().countUnreadMessages(p.getUniqueId());

        if (liveActive) {
            gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_LEFT, ItemUtil.buildGuiIcon(null, Material.REDSTONE_BLOCK,
                "<#F87171><bold>✖ Salir del Chat</bold>",
                List.of("<#CBD5E1>En vivo con <#FACC15>" + livePartner, "<#94A3B8>▸ Clic para volver al chat global")),
                e -> {
                    host.tapSound(p);
                    plugin.whasacraftSessions().endSession(p, WhasacraftSessionManager.ExitReason.COMMAND);
                    openWhasacarft(p, selectedPeer);
                });
        }

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_whasacarft", Material.LIME_DYE,
            PhoneLayoutSpec.formatWhasacraftTitle(unread, liveActive),
            List.of(
                PhoneLayoutSpec.formatWhasacraftStatus(liveActive, livePartner, unread),
                "<#CBD5E1>Elige un jugador para ver el chat y escribir"
            )), null);

        List<Player> onlinePeers = Bukkit.getOnlinePlayers().stream()
            .filter(pl -> !pl.getUniqueId().equals(p.getUniqueId()))
            .map(pl -> (Player) pl)
            .toList();

        UUID activePeer = selectedPeer != null
            ? selectedPeer
            : liveSession.map(WhasacraftSessionManager.ChatSession::partnerUuid).orElse(null);
        String activePeerName = null;
        if (activePeer == null && !onlinePeers.isEmpty()) {
            activePeer = onlinePeers.get(0).getUniqueId();
            activePeerName = onlinePeers.get(0).getName();
        } else if (activePeer != null) {
            Player op = Bukkit.getPlayer(activePeer);
            activePeerName = op != null ? op.getName() : Bukkit.getOfflinePlayer(activePeer).getName();
        }
        if (activePeerName == null) activePeerName = "Jugador";

        if (onlinePeers.isEmpty()) {
            gui.set(PhoneLayoutSpec.NARROW_ROW_1[2], ItemUtil.buildGuiIcon(null, Material.GRAY_DYE, "<#94A3B8>No hay otros jugadores conectados",
                List.of("<#CBD5E1>Cuando entren tus amigos aparecerán aquí.")), null);
        } else {
            List<Player> visiblePeers = orderPeersForRow(onlinePeers, activePeer, PhoneLayoutSpec.NARROW_ROW_1.length);
            for (int i = 0; i < visiblePeers.size() && i < PhoneLayoutSpec.NARROW_ROW_1.length; i++) {
                Player peer = visiblePeers.get(i);
                boolean sel = peer.getUniqueId().equals(activePeer);
                ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta sm = (SkullMeta) skull.getItemMeta();
                if (sm != null) {
                    sm.setOwningPlayer(peer);
                    sm.displayName(TextUtil.mm("<!i>" + (sel ? "<#4ADE80><bold>▸ " : "<#F8FAFC>") + peer.getName()));
                    sm.lore(TextUtil.lore(
                        "<#94A3B8>X:" + peer.getLocation().getBlockX() + " Z:" + peer.getLocation().getBlockZ(),
                        "<#4ADE80>Clic Izq.: Iniciar chat en vivo",
                        "<#FACC15>Shift+Clic Izq.: Ver historial aquí",
                        "<#38BDF8>Clic Der.: Mensaje rápido (formulario)"
                    ));
                    skull.setItemMeta(sm);
                }
                final UUID fUid = peer.getUniqueId();
                final String fName = peer.getName();
                gui.set(PhoneLayoutSpec.NARROW_ROW_1[i], skull, e -> {
                    host.tapSound(p);
                    if (e.isShiftClick() && e.isLeftClick()) {
                        openWhasacarft(p, fUid);
                        return;
                    }
                    p.closeInventory();
                    if (e.isRightClick()) {
                        host.dialogs().openWhasacarftCompose(p, fUid, fName);
                    } else {
                        plugin.whasacraftSessions().startSession(p, fUid, fName);
                    }
                });
            }
        }

        List<DatabaseManager.PhoneMessageRecord> msgs;
        int[] msgSlots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_2_TO_4;
        if (activePeer != null) {
            plugin.db().markConversationRead(p.getUniqueId(), activePeer);
            msgs = plugin.db().getConversation(p.getUniqueId(), activePeer, msgSlots.length);
            final UUID fPeer = activePeer;
            final String fPeerName = activePeerName;
            gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK,
                "<#4ADE80><bold>+ Escribir a " + fPeerName + "</bold>",
                List.of("<#CBD5E1>Abre formulario de texto nativo 26.3")),
                e -> { host.tapSound(p); p.closeInventory(); host.dialogs().openWhasacarftCompose(p, fPeer, fPeerName); });
        } else {
            msgs = plugin.db().getRecentInbox(p.getUniqueId(), msgSlots.length);
        }

        if (msgs.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER, "<#94A3B8>Sin mensajes todavía",
                List.of("<#CBD5E1>Usa el botón verde arriba a la derecha para escribir.")), null);
        } else {
            int idx = 0;
            for (DatabaseManager.PhoneMessageRecord m : msgs) {
                if (idx >= msgSlots.length) break;
                boolean mine = m.senderUuid().equals(p.getUniqueId());
                String hhmm = TIME_FMT.format(Instant.ofEpochMilli(m.createdAt()).atZone(ZoneId.of("America/Lima")));
                List<String> lore = PhoneGuiManager.wrapLines(m.body(), 34, mine ? "<#DCFCE7>" : "<#CBD5E1>");
                lore.add("<#94A3B8>" + hhmm + (mine ? " · Enviado" : " · Recibido"));
                gui.set(msgSlots[idx++], ItemUtil.buildGuiIcon(null, mine ? Material.LIME_CONCRETE : Material.LIGHT_GRAY_CONCRETE,
                    (mine ? "<#4ADE80>Tú → " + m.recipientName() : "<#FACC15>" + m.senderName()), lore), null);
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.WHASACRAFT);
    }

    private static List<Player> orderPeersForRow(List<Player> onlinePeers, UUID activePeer, int maxCount) {
        List<Player> result = new ArrayList<>(Math.min(maxCount, onlinePeers.size()));
        if (activePeer != null) {
            for (Player pl : onlinePeers) {
                if (pl.getUniqueId().equals(activePeer)) {
                    result.add(pl);
                    break;
                }
            }
        }
        for (Player pl : onlinePeers) {
            if (result.size() >= maxCount) break;
            if (!result.contains(pl)) {
                result.add(pl);
            }
        }
        return result;
    }

    void openContactos(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "contactos");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CONTACTOS);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.NAME_TAG,
            "<#38BDF8><bold>Contactos</bold>",
            List.of("<#CBD5E1>Jugadores conectados para chatear o enviar TP")), null);
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.LIGHT_BLUE_DYE,
            "<#38BDF8><bold>Habla Pe (Muro)</bold>",
            List.of("<#CBD5E1>Ver feed social global del servidor", "<#4ADE80>▸ Clic para abrir")),
            e -> { host.tapSound(p); openHablaPe(p, "Todo"); });

        List<Player> peers = Bukkit.getOnlinePlayers().stream()
            .filter(pl -> !pl.getUniqueId().equals(p.getUniqueId()))
            .map(pl -> (Player) pl)
            .toList();

        if (peers.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>No hay otros jugadores conectados",
                List.of("<#CBD5E1>Cuando alguien se conecte aparecerá aquí.")), null);
        } else {
            int[] slots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_1_TO_4;
            int idx = 0;
            for (Player peer : peers) {
                if (idx >= slots.length) break;
                boolean liveWith = plugin.whasacraftSessions().isInSessionWith(p.getUniqueId(), peer.getUniqueId());
                ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                SkullMeta sm = (SkullMeta) skull.getItemMeta();
                if (sm != null) {
                    sm.setOwningPlayer(peer);
                    sm.displayName(TextUtil.mm("<!i><#F8FAFC><bold>" + peer.getName() + "</bold>"
                        + (liveWith ? " <#38BDF8>[EN VIVO]" : "")));
                    sm.lore(TextUtil.lore(
                        "<#94A3B8>Mundo: " + peer.getWorld().getName(),
                        "<#4ADE80>▸ Clic Izq.: Abrir chat en Whasacraft",
                        "<#38BDF8>▸ Clic Der.: Ir a Ender Drive (TP)"
                    ));
                    skull.setItemMeta(sm);
                }
                final UUID fUid = peer.getUniqueId();
                gui.set(slots[idx++], skull, e -> {
                    host.tapSound(p);
                    if (e.isRightClick()) {
                        host.openEnderDrive(p, true);
                    } else {
                        openWhasacarft(p, fUid);
                    }
                });
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CONTACTOS);
    }

    void openHablaPe(Player p, String filter) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "hablape");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.HABLA_PE);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.LIGHT_BLUE_DYE,
            "<#38BDF8><bold>Habla Pe</bold> <#94A3B8>(" + filter + ")",
            List.of("<#CBD5E1>Muro social en vivo de Chicha tu Minecraft")), null);
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.FEATHER,
            "<#38BDF8><bold>+ Publicar</bold>",
            List.of("<#CBD5E1>Abre formulario para publicar en el feed", "<#94A3B8>Opcional: adjuntar coords o ítem en mano")),
            e -> { host.tapSound(p); p.closeInventory(); host.dialogs().openHablaPeCompose(p); });

        String[] cats = {"Todo", "#General", "#Comercio", "#Jefes", "#Construccion"};
        int[] catSlots = PhoneLayoutSpec.NARROW_ROW_1;
        for (int i = 0; i < cats.length && i < catSlots.length; i++) {
            String c = cats[i];
            boolean active = c.equalsIgnoreCase(filter);
            gui.set(catSlots[i], ItemUtil.buildGuiIcon(null, active ? Material.LIGHT_BLUE_CONCRETE : Material.GRAY_CONCRETE,
                (active ? "<#38BDF8><bold>▸ " : "<#CBD5E1>") + c, List.of("<#94A3B8>Filtrar publicaciones")),
                e -> { host.tapSound(p); openHablaPe(p, c); });
        }

        int[] postSlots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_2_TO_4;
        List<DatabaseManager.PhonePostRecord> posts = plugin.db().getPhonePosts(filter, postSlots.length);
        if (posts.isEmpty()) {
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.PAPER, "<#94A3B8>No hay publicaciones en " + filter,
                List.of("<#CBD5E1>Sé el primero usando <#38BDF8>+ Publicar<#CBD5E1>.")), null);
        } else {
            int idx = 0;
            for (DatabaseManager.PhonePostRecord post : posts) {
                if (idx >= postSlots.length) break;
                String hhmm = TIME_FMT.format(Instant.ofEpochMilli(post.createdAt()).atZone(ZoneId.of("America/Lima")));
                List<String> lore = PhoneGuiManager.wrapLines(post.body(), 34, "<#F8FAFC>");
                if (!post.coords().isBlank()) lore.add("<#38BDF8>📍 " + post.coords());
                if (!post.itemLabel().isBlank()) lore.add("<#FACC15>📦 " + post.itemLabel());
                lore.add("<#94A3B8>" + post.hashtag() + " · " + hhmm);
                gui.set(postSlots[idx++], ItemUtil.buildGuiIcon(null, Material.PAPER,
                    "<#FACC15>" + post.authorName() + " <#38BDF8>" + post.hashtag(), lore), null);
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.HABLA_PE);
    }
}
