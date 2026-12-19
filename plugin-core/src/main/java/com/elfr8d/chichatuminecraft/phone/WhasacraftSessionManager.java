package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages persistent real-time Whasacraft chat sessions.
 * When a player selects a contact in Whasacraft, the GUI closes and chat messages
 * are intercepted via AsyncChatEvent and routed privately to the contact until exit or disconnect.
 */
public final class WhasacraftSessionManager implements Listener {

    public static final String EXIT_KEYWORD = "salir";
    public static final String EXIT_COMMAND = "/whasachat salir";
    public static final String CHAT_WITH_COMMAND = "/whasachat con ";
    public static final int MAX_MESSAGE_LEN = 180;

    public enum ExitReason {
        KEYWORD,
        COMMAND,
        PARTNER_DISCONNECTED,
        OWNER_DISCONNECTED
    }

    public record ChatSession(UUID ownerUuid, UUID partnerUuid, String partnerName, long startedAtMs) {}

    /**
     * Pure in-memory registry for Whasacraft live sessions (zero Bukkit dependencies for JUnit 5).
     */
    public static final class SessionRegistry {

        private final Map<UUID, ChatSession> sessionsByOwner = new ConcurrentHashMap<>();

        public Optional<ChatSession> startSession(UUID ownerUuid, UUID partnerUuid, String partnerName, long nowMs) {
            if (ownerUuid == null || partnerUuid == null || ownerUuid.equals(partnerUuid)) {
                return Optional.empty();
            }
            String safeName = (partnerName == null || partnerName.isBlank()) ? "Jugador" : partnerName;
            ChatSession session = new ChatSession(ownerUuid, partnerUuid, safeName, nowMs);
            sessionsByOwner.put(ownerUuid, session);
            return Optional.of(session);
        }

        public Optional<ChatSession> getSession(UUID ownerUuid) {
            if (ownerUuid == null) return Optional.empty();
            return Optional.ofNullable(sessionsByOwner.get(ownerUuid));
        }

        public boolean isInSession(UUID ownerUuid) {
            return ownerUuid != null && sessionsByOwner.containsKey(ownerUuid);
        }

        public boolean isInSessionWith(UUID ownerUuid, UUID partnerUuid) {
            if (ownerUuid == null || partnerUuid == null) return false;
            ChatSession session = sessionsByOwner.get(ownerUuid);
            return session != null && partnerUuid.equals(session.partnerUuid());
        }

        public Optional<ChatSession> endSession(UUID ownerUuid) {
            if (ownerUuid == null) return Optional.empty();
            return Optional.ofNullable(sessionsByOwner.remove(ownerUuid));
        }

        public List<ChatSession> onDisconnect(UUID disconnectedUuid) {
            if (disconnectedUuid == null) return List.of();
            List<ChatSession> ended = new ArrayList<>();
            ChatSession own = sessionsByOwner.remove(disconnectedUuid);
            if (own != null) {
                ended.add(own);
            }
            var it = sessionsByOwner.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, ChatSession> entry = it.next();
                if (disconnectedUuid.equals(entry.getValue().partnerUuid())) {
                    ended.add(entry.getValue());
                    it.remove();
                }
            }
            return ended;
        }

        public void clearAll() {
            sessionsByOwner.clear();
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final SessionRegistry registry = new SessionRegistry();

    public WhasacraftSessionManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public SessionRegistry registry() {
        return registry;
    }

    public void stop() {
        registry.clearAll();
    }

    public boolean isInSessionWith(UUID ownerUuid, UUID partnerUuid) {
        return registry.isInSessionWith(ownerUuid, partnerUuid);
    }

    public void startSession(Player owner, UUID partnerUuid, String partnerName) {
        if (owner == null || partnerUuid == null) return;
        if (owner.getUniqueId().equals(partnerUuid)) {
            owner.sendMessage(TextUtil.msg("<#F87171>[Whasacarft] No puedes iniciar chat en vivo contigo mismo."));
            return;
        }
        Player partner = Bukkit.getPlayer(partnerUuid);
        if (partner == null || !partner.isOnline()) {
            owner.sendMessage(TextUtil.msg("<#F87171>[Whasacarft] <#FACC15>" + partnerName
                + " <#F87171>no está conectado en este momento."));
            return;
        }

        registry.startSession(owner.getUniqueId(), partnerUuid, partner.getName(), System.currentTimeMillis());
        plugin.db().markConversationRead(owner.getUniqueId(), partnerUuid);

        owner.playSound(owner.getLocation(), Sound.UI_BUTTON_CLICK, 0.75f, 1.25f);
        owner.sendMessage(TextUtil.msg("<#4ADE80><bold>[Whasacarft En Vivo]</bold> <#CBD5E1>Conectado con <#FACC15>"
            + partner.getName() + "<#CBD5E1>."));
        owner.sendMessage(TextUtil.mm("<#94A3B8>  ▸ Escribe en el chat para enviar mensajes directos sin publicar en global.")
            .append(Component.text(" "))
            .append(exitButton()));
        owner.sendMessage(TextUtil.mm("<#94A3B8>  ▸ También puedes escribir <#FACC15>" + EXIT_KEYWORD + " <#94A3B8>para salir."));
    }

    public void endSession(Player owner, ExitReason reason) {
        if (owner == null) return;
        var endedOpt = registry.endSession(owner.getUniqueId());
        if (endedOpt.isEmpty()) {
            if (reason == ExitReason.COMMAND) {
                owner.sendMessage(TextUtil.msg("<#94A3B8>[Whasacarft] No tienes ningún chat en vivo activo."));
            }
            return;
        }
        ChatSession session = endedOpt.get();
        owner.playSound(owner.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 0.9f);
        String msg = switch (reason) {
            case KEYWORD, COMMAND -> "<#94A3B8>[Whasacarft] Saliste del chat en vivo con <#FACC15>" + session.partnerName()
                + "<#94A3B8>. Tu chat vuelve al canal global.";
            case PARTNER_DISCONNECTED -> "<#94A3B8>[Whasacarft] <#FACC15>" + session.partnerName()
                + " <#94A3B8>se desconectó. Chat en vivo finalizado.";
            case OWNER_DISCONNECTED -> "";
        };
        if (!msg.isEmpty()) {
            owner.sendMessage(TextUtil.msg(msg));
        }
    }

    public boolean handleCommand(Player player, String[] args) {
        if (args.length == 0) {
            var activeOpt = registry.getSession(player.getUniqueId());
            if (activeOpt.isPresent()) {
                player.sendMessage(TextUtil.msg("<#4ADE80>[Whasacarft En Vivo] <#CBD5E1>Chat activo con <#FACC15>"
                    + activeOpt.get().partnerName() + " ").append(exitButton()));
            } else {
                plugin.phoneGui().openWhasacarft(player, null);
            }
            return true;
        }
        if (args[0].equalsIgnoreCase(EXIT_KEYWORD)) {
            endSession(player, ExitReason.COMMAND);
            return true;
        }
        if (args[0].equalsIgnoreCase("con") && args.length >= 2) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null || !target.isOnline()) {
                player.sendMessage(TextUtil.msg("<#F87171>[Whasacarft] El jugador <#FACC15>" + args[1] + " <#F87171>no está en línea."));
                return true;
            }
            startSession(player, target.getUniqueId(), target.getName());
            return true;
        }
        player.sendMessage(TextUtil.msg("<#CBD5E1>Uso: <#FACC15>/whasachat salir <#94A3B8>| <#FACC15>/whasachat con <jugador>"));
        return true;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        Player sender = event.getPlayer();
        if (!AuthBridge.isAuthenticated(sender)) return;
        var sessionOpt = registry.getSession(sender.getUniqueId());
        if (sessionOpt.isEmpty()) return;

        event.setCancelled(true);
        String raw = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> processLiveChatInput(sender, raw));
    }

    private void processLiveChatInput(Player sender, String rawInput) {
        if (!sender.isOnline()) return;
        var sessionOpt = registry.getSession(sender.getUniqueId());
        if (sessionOpt.isEmpty()) return;

        if (isExitKeyword(rawInput)) {
            endSession(sender, ExitReason.KEYWORD);
            return;
        }

        ChatSession session = sessionOpt.get();
        Player partner = Bukkit.getPlayer(session.partnerUuid());
        if (partner == null || !partner.isOnline()) {
            endSession(sender, ExitReason.PARTNER_DISCONNECTED);
            return;
        }

        String body = sanitizeMessage(rawInput);
        if (body.isBlank()) {
            sender.sendMessage(TextUtil.msg("<#F87171>[Whasacarft] No puedes enviar un mensaje vacío."));
            return;
        }

        plugin.db().savePhoneMessage(sender.getUniqueId(), sender.getName(), partner.getUniqueId(), partner.getName(), body);
        boolean partnerInSessionWithSender = registry.isInSessionWith(partner.getUniqueId(), sender.getUniqueId());
        if (partnerInSessionWithSender) {
            plugin.db().markConversationRead(partner.getUniqueId(), sender.getUniqueId());
        }

        sender.playSound(sender.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.55f);
        sender.sendMessage(formatOutgoingMessage(partner.getName(), body));

        if (partnerInSessionWithSender || plugin.db().isPhoneNotificationsEnabled(partner.getUniqueId())) {
            partner.playSound(partner.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.65f, 1.7f);
            partner.sendMessage(formatIncomingMessage(sender.getName(), body, partnerInSessionWithSender));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID quitting = event.getPlayer().getUniqueId();
        List<ChatSession> ended = registry.onDisconnect(quitting);
        for (ChatSession session : ended) {
            if (!session.ownerUuid().equals(quitting)) {
                Player owner = Bukkit.getPlayer(session.ownerUuid());
                if (owner != null && owner.isOnline()) {
                    owner.sendMessage(TextUtil.msg("<#94A3B8>[Whasacarft] <#FACC15>" + session.partnerName()
                        + " <#94A3B8>se desconectó. Chat en vivo finalizado."));
                }
            }
        }
    }

    public static boolean isExitKeyword(String rawMessage) {
        return rawMessage != null && EXIT_KEYWORD.equalsIgnoreCase(rawMessage.trim());
    }

    public static String sanitizeMessage(String raw) {
        if (raw == null) return "";
        String clean = raw.replace('\n', ' ').replace('\r', ' ').replace("<", "").replace(">", "").trim();
        return clean.length() > MAX_MESSAGE_LEN ? clean.substring(0, MAX_MESSAGE_LEN) : clean;
    }

    public static Component exitButton() {
        return TextUtil.mm("<#F87171><bold>[✖ Salir del chat]</bold>")
            .clickEvent(ClickEvent.runCommand(EXIT_COMMAND))
            .hoverEvent(HoverEvent.showText(TextUtil.mm("<#CBD5E1>Clic para salir del chat en vivo de Whasacraft")));
    }

    public static Component replyLiveButton(String senderName) {
        return TextUtil.mm("<#38BDF8><bold>[💬 Responder en vivo]</bold>")
            .clickEvent(ClickEvent.runCommand(CHAT_WITH_COMMAND + senderName))
            .hoverEvent(HoverEvent.showText(TextUtil.mm("<#CBD5E1>Iniciar chat en vivo con <#FACC15>" + senderName)));
    }

    public static Component formatOutgoingMessage(String targetName, String body) {
        return TextUtil.mm("<#4ADE80>[Whasacarft] <#94A3B8>Tú → <#FACC15>" + targetName
            + "<#94A3B8>: <#F8FAFC>" + body + " ").append(exitButton());
    }

    public static Component formatIncomingMessage(String senderName, String body, boolean receiverInLiveSessionWithSender) {
        Component base = TextUtil.mm("<#4ADE80>[Whasacarft] <#FACC15>" + senderName
            + "<#94A3B8>: <#F8FAFC>" + body + " ");
        return base.append(receiverInLiveSessionWithSender ? exitButton() : replyLiveButton(senderName));
    }
}
