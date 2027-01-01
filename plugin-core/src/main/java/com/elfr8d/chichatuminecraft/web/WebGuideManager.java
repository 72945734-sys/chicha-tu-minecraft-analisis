package com.elfr8d.chichatuminecraft.web;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.staff.StaffPermissionRules;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.ServerLinks;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Coordinates the embedded Web Guide HTTP server, native Paper 26.3 Dialogs,
 * /pdf & /pdfstaff commands, AuthMe-aware first-join prompt, and ESC ServerLinks.
 */
@SuppressWarnings("UnstableApiUsage")
public final class WebGuideManager {

    private static final String RESOURCE_PREFIX = "web/";
    private static final int FIRST_JOIN_MAX_POLLS = 120; // 120 seconds max wait for AuthMe login

    private final ChichaTuMinecraftCore plugin;
    private final WebGuideServer server;
    private volatile WebGuideConfig config;

    public WebGuideManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.config = loadAndEnsureToken();
        this.server = new WebGuideServer(this::getConfig, this::loadWebResource, plugin.getLogger());
    }

    public WebGuideConfig getConfig() {
        return config;
    }

    public void start() {
        this.config = loadAndEnsureToken();
        if (!config.enabled()) {
            plugin.getLogger().info("[WebGuide] Deshabilitado en config.yml (web_guide.enabled=false).");
            return;
        }
        try {
            server.start();
        } catch (IOException e) {
            plugin.getLogger().warning("[WebGuide] No se pudo iniciar el servidor HTTP en "
                + config.bindHost() + ":" + config.port() + " — " + e.getMessage());
        }
    }

    public void stop() {
        server.stop();
    }

    public boolean isRunning() {
        return server.isRunning();
    }

    public String reload() {
        WebGuideConfig previous = this.config;
        WebGuideConfig next = loadAndEnsureToken();
        this.config = next;

        if (next.requiresRestartComparedTo(previous) || (next.enabled() && !server.isRunning())) {
            server.stop();
            if (next.enabled()) {
                try {
                    server.start();
                } catch (IOException e) {
                    plugin.getLogger().warning("[WebGuide] Error reiniciando HTTP tras reload: " + e.getMessage());
                    return "Error iniciando puerto " + next.port() + ": " + e.getMessage();
                }
            }
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            sendServerLinks(p);
        }
        if (!next.enabled()) {
            return "deshabilitada";
        }
        return server.isRunning() ? ("activa en puerto " + server.getBoundPort()) : "inactiva";
    }

    public void openPlayerGuide(CommandSender sender) {
        String url = config.playerGuideUrl();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.msg("<#38BDF8>Guía Web Interactiva (Jugadores): <#FACC15>" + url));
            return;
        }
        sendClickableChat(
            player,
            "<#38BDF8><bold>Guía Web Interactiva</bold> <#CBD5E1>— Explora por aplicación o mecánica (mobs, fauna, armas, forja, botánica, economía y más):",
            "<#4ADE80><bold>Abrir Guía Web</bold>",
            url,
            "<#94A3B8>También accesible desde tu <white>Celular (/cel)</white> o con <white>/guia</white>."
        );
        showGuideDialog(
            player,
            "<#FACC15><bold>Guía Interactiva — Chicha tu Minecraft</bold>",
            "<#E2E8F0>Explora en tu navegador la guía interactiva del servidor: "
                + "<#FACC15>simulador del celular, galería de menús con íconos, jefes, fauna peruana, minerales, forja RPG, botánica, economía y calculadoras</#FACC15>.\n\n"
                + "<#94A3B8>Vuelve cuando quieras desde <#4ADE80>/cel</#4ADE80> o <#4ADE80>/guia</#4ADE80>.",
            "<#4ADE80><bold>Abrir Guía Web</bold>",
            "<#94A3B8>Cerrar",
            url
        );
    }

    public void openStaffGuide(CommandSender sender) {
        if (!StaffPermissionRules.canAccessStaffGuide(
            sender.isOp(),
            sender.hasPermission(StaffPermissionRules.PERM_ADMIN),
            sender.hasPermission(StaffPermissionRules.PERM_STAFF)
        )) {
            sender.sendMessage(TextUtil.msg("<#F87171>No tienes permiso para acceder al Manual de Staff."));
            return;
        }
        String url = config.staffGuideUrl();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.msg("<#F87171>Manual Privado de Staff: <#FACC15>" + url));
            sender.sendMessage(TextUtil.msg("<#94A3B8>Token fijo configurado en web_guide.staff_token. No lo compartas fuera del staff."));
            return;
        }
        sendClickableChat(
            player,
            "<#F87171><bold>Manual Privado de Staff</bold> <#CBD5E1>— Comandos admin, spawn/despawn, diccionario de IDs, whitelist, tops y LuckPerms. <#F87171>(No compartir)</#F87171>",
            "<#FACC15><bold>Abrir Manual Staff</bold>",
            url,
            "<#94A3B8>Enlace privado con token fijo (solo accesible por <white>/guiastaff</white>)."
        );
        showGuideDialog(
            player,
            "<#F87171><bold>Manual Operativo de Staff (Privado)</bold>",
            "<#E2E8F0>Contiene todos los comandos administrativos, spawn/despawn seguro, "
                + "diccionario maestro de IDs, whitelist por nick, paneles flotantes, mensajes globales, LuckPerms y mantenimiento.\n\n"
                + "<#F87171>⚠ No compartas este enlace ni su token fuera del equipo de administración.",
            "<#FACC15><bold>Abrir Manual de Staff</bold>",
            "<#94A3B8>Cerrar",
            url
        );
    }

    public void scheduleFirstJoinPrompt(Player player) {
        if (player == null || !config.enabled()) {
            return;
        }
        AtomicInteger attempts = new AtomicInteger(0);
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                cancel(holder[0]);
                return;
            }
            if (AuthBridge.isAuthenticated(player)) {
                cancel(holder[0]);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        openPlayerGuide(player);
                    }
                }, 30L);
                return;
            }
            if (attempts.incrementAndGet() >= FIRST_JOIN_MAX_POLLS) {
                cancel(holder[0]);
            }
        }, 20L, 20L);
    }

    public void sendServerLinks(Player player) {
        if (player == null || !player.isOnline() || !config.enabled()) {
            return;
        }
        try {
            ServerLinks base = Bukkit.getServer().getServerLinks().copy();
            URI playerUri = URI.create(config.playerGuideUrl());
            base.addLink(TextUtil.mm("<#FACC15>Guía Web — Chicha tu Minecraft"), playerUri);
            player.sendLinks(base);
        } catch (Throwable t) {
            plugin.getLogger().warning("[WebGuide] No se pudo enviar ServerLinks a " + player.getName() + ": " + t.getMessage());
        }
    }

    private void sendClickableChat(Player player, String headerMm, String buttonMm, String url, String footerMm) {
        Component button = TextUtil.mm("  [" + buttonMm + "<reset>]")
            .clickEvent(ClickEvent.openUrl(url))
            .hoverEvent(HoverEvent.showText(TextUtil.mm("<#38BDF8>Abrir en navegador: <#FACC15>" + url)));
        player.sendMessage(TextUtil.msg(headerMm));
        player.sendMessage(button);
        player.sendMessage(TextUtil.mm("  " + footerMm));
    }

    private void showGuideDialog(
        Player player,
        String titleMm,
        String bodyMm,
        String openLabelMm,
        String closeLabelMm,
        String url
    ) {
        try {
            DialogAction openAction = resolveStaticOpenUrlAction(url);
            ActionButton openBtn = ActionButton.builder(TextUtil.mm(openLabelMm))
                .action(openAction)
                .width(180)
                .build();
            ActionButton closeBtn = ActionButton.builder(TextUtil.mm(closeLabelMm))
                .width(120)
                .build();
            Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(TextUtil.mm(titleMm))
                    .canCloseWithEscape(true)
                    .pause(false)
                    .body(List.of(DialogBody.plainMessage(TextUtil.mm(bodyMm), 320)))
                    .build())
                .type(DialogType.confirmation(openBtn, closeBtn)));
            player.showDialog(dialog);
        } catch (Throwable t) {
            plugin.getLogger().warning("[WebGuide] Dialog no disponible para " + player.getName() + ": " + t.getMessage());
        }
    }

    /**
     * Invokes Paper 26.3's {@code DialogAction.staticAction(ClickEvent<?>)} reflectively
     * because packetevents shades a non-generic ClickEvent on the compile classpath,
     * while both share the exact same erased JVM descriptor at runtime.
     */
    private static DialogAction resolveStaticOpenUrlAction(String url) throws Exception {
        var click = ClickEvent.openUrl(url);
        var method = DialogAction.class.getMethod("staticAction", ClickEvent.class);
        return (DialogAction) method.invoke(null, click);
    }

    private WebGuideConfig loadAndEnsureToken() {
        WebGuideConfig cfg = WebGuideConfig.fromConfig(plugin.getConfig());
        if (cfg.needsTokenGeneration()) {
            String generated = WebGuideConfig.generateSecureToken();
            plugin.getConfig().set("web_guide.staff_token", generated);
            plugin.saveConfig();
            plugin.getLogger().info("[WebGuide] Token fijo de Staff generado y guardado en config.yml (usa /pdfstaff para obtener el enlace).");
            cfg = WebGuideConfig.fromConfig(plugin.getConfig());
        }
        return cfg;
    }

    private byte[] loadWebResource(String relativePath) {
        try (InputStream is = plugin.getResource(RESOURCE_PREFIX + relativePath)) {
            if (is == null) {
                return null;
            }
            return is.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    private static void cancel(BukkitTask task) {
        if (task != null && !task.isCancelled()) {
            task.cancel();
        }
    }
}
