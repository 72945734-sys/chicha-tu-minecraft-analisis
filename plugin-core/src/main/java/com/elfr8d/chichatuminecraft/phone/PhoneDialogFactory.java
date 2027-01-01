package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Paper 26.3 Native Dialog API forms for 100% Vanilla clients:
 * - Whasacarft compose DM dialog
 * - Crepy Bank (Yape) transfer dialog
 * - Habla Pe global post dialog
 * - Ubicatepe add waypoint dialog
 * - Cuadros / GIFs create screen dialog
 */
@SuppressWarnings("UnstableApiUsage")
public final class PhoneDialogFactory {

    private final ChichaTuMinecraftCore plugin;

    public PhoneDialogFactory(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    private static ClickCallback.Options singleUse() {
        return ClickCallback.Options.builder().uses(1).build();
    }

    public void openWhasacarftCompose(Player sender, UUID targetUuid, String targetName) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#4ADE80><bold>Whasacarft</bold> <#94A3B8>· Mensaje a " + targetName))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm("<#CBD5E1>Escribe tu mensaje privado para <#FACC15>" + targetName + "<#CBD5E1>:"))))
                .inputs(List.of(
                    DialogInput.text("mensaje", TextUtil.mm("<#F8FAFC>Mensaje"))
                        .width(260)
                        .maxLength(180)
                        .build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Enviar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String text = view.getText("mensaje");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (sender.isOnline()) {
                                plugin.phone().sendWhasacarftMessage(sender, targetUuid, targetName, text);
                                plugin.phoneGui().openWhasacarft(sender, targetUuid);
                            }
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        sender.showDialog(dialog);
    }

    public void openCrepyBankTransfer(Player sender) {
        List<Player> others = Bukkit.getOnlinePlayers().stream()
            .filter(pl -> !pl.getUniqueId().equals(sender.getUniqueId()))
            .map(pl -> (Player) pl)
            .toList();
        if (others.isEmpty()) {
            sender.sendMessage(TextUtil.msg("<#F87171>[Crepy Bank] No hay otros jugadores conectados para yapear ahora mismo."));
            return;
        }
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            Player pl = others.get(i);
            entries.add(SingleOptionDialogInput.OptionEntry.create(
                pl.getUniqueId().toString(), TextUtil.mm("<#F8FAFC>" + pl.getName()), i == 0));
        }
        String balStr = TextUtil.formatSoles(plugin.eco().getBalance(sender));

        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#C084FC><bold>Crepy Bank (Yape)</bold>"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm("<#CBD5E1>Saldo disponible: <#4ADE80>" + balStr))))
                .inputs(List.of(
                    DialogInput.singleOption("destino", TextUtil.mm("<#FACC15>Destinatario"), entries).width(240).build(),
                    DialogInput.text("monto", TextUtil.mm("<#4ADE80>Monto en Soles (S/)")).width(180).initial("50").maxLength(12).build(),
                    DialogInput.text("motivo", TextUtil.mm("<#CBD5E1>Motivo (opcional)")).width(240).initial("Pago Chicha").maxLength(60).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#C084FC><bold>Yapear ahora</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String destUuidRaw = view.getText("destino");
                        String montoRaw = view.getText("monto");
                        String motivo = view.getText("motivo");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!sender.isOnline()) return;
                            try {
                                UUID destUuid = UUID.fromString(destUuidRaw);
                                double amount = Double.parseDouble(montoRaw == null ? "0" : montoRaw.trim().replace(",", "."));
                                plugin.phone().sendYapeTransfer(sender, Bukkit.getPlayer(destUuid), amount, motivo);
                                plugin.phoneGui().openCrepyBank(sender);
                            } catch (Exception ex) {
                                sender.sendMessage(TextUtil.msg("<#F87171>[Crepy Bank] Monto inválido. Ingresa solo números (ej. 50 o 125.5)."));
                            }
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        sender.showDialog(dialog);
    }

    public void openHablaPeCompose(Player p) {
        List<SingleOptionDialogInput.OptionEntry> tags = List.of(
            SingleOptionDialogInput.OptionEntry.create("#General", TextUtil.mm("<#38BDF8>#General"), true),
            SingleOptionDialogInput.OptionEntry.create("#Comercio", TextUtil.mm("<#FACC15>#Comercio"), false),
            SingleOptionDialogInput.OptionEntry.create("#Jefes", TextUtil.mm("<#F87171>#Jefes"), false),
            SingleOptionDialogInput.OptionEntry.create("#Construccion", TextUtil.mm("<#4ADE80>#Construcción"), false)
        );
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Habla Pe</bold> <#94A3B8>· Nueva Publicación"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm("<#CBD5E1>Publica en el muro global de <#FACC15>Chicha tu Minecraft<#CBD5E1>."))))
                .inputs(List.of(
                    DialogInput.singleOption("hashtag", TextUtil.mm("<#38BDF8>Categoría"), tags).width(220).build(),
                    DialogInput.text("texto", TextUtil.mm("<#F8FAFC>¿Qué pasa en el servidor?")).width(260).maxLength(160).build(),
                    DialogInput.bool("coords", TextUtil.mm("<#FACC15>Adjuntar mis coordenadas actuales")).initial(false).build(),
                    DialogInput.bool("item", TextUtil.mm("<#4ADE80>Mostrar ítem en mi mano")).initial(false).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#38BDF8><bold>Publicar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String tag = view.getText("hashtag");
                        String text = view.getText("texto");
                        boolean coords = Boolean.TRUE.equals(view.getBoolean("coords"));
                        boolean item = Boolean.TRUE.equals(view.getBoolean("item"));
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (p.isOnline()) {
                                plugin.phone().publishHablaPe(p, tag, text, coords, item);
                                plugin.phoneGui().openHablaPe(p, "Todo");
                            }
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    public void openUbicatepeAdd(Player p) {
        Location loc = p.getLocation();
        List<SingleOptionDialogInput.OptionEntry> cats = List.of(
            SingleOptionDialogInput.OptionEntry.create("Ciudad", TextUtil.mm("<#38BDF8>Ciudad / Base"), true),
            SingleOptionDialogInput.OptionEntry.create("Minas", TextUtil.mm("<#FACC15>Minas"), false),
            SingleOptionDialogInput.OptionEntry.create("Granjas", TextUtil.mm("<#4ADE80>Granjas"), false)
        );
        List<SingleOptionDialogInput.OptionEntry> iconEntries = buildIconOptions(WaypointIconPalette.DEFAULT_ICON);
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#FACC15><bold>Ubicatepe</bold> <#94A3B8>· Nuevo Checkpoint"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm("<#CBD5E1>Se pre-rellenaron tus coordenadas actuales en <#38BDF8>" + loc.getWorld().getName()))))
                .inputs(List.of(
                    DialogInput.text("nombre", TextUtil.mm("<#F8FAFC>Nombre del lugar")).width(240).maxLength(28).build(),
                    DialogInput.singleOption("cat", TextUtil.mm("<#FACC15>Categoría"), cats).width(220).build(),
                    DialogInput.singleOption("icono", TextUtil.mm("<#4ADE80>Bloque / Icono"), iconEntries).width(240).build(),
                    DialogInput.text("cx", TextUtil.mm("<#CBD5E1>Coordenada X")).width(140).initial(String.valueOf(loc.getBlockX())).maxLength(10).build(),
                    DialogInput.text("cz", TextUtil.mm("<#CBD5E1>Coordenada Z")).width(140).initial(String.valueOf(loc.getBlockZ())).maxLength(10).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Guardar Checkpoint</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String name = view.getText("nombre");
                        String cat = view.getText("cat");
                        String icon = view.getText("icono");
                        String xs = view.getText("cx");
                        String zs = view.getText("cz");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            try {
                                int x = Integer.parseInt(xs == null ? "0" : xs.trim());
                                int z = Integer.parseInt(zs == null ? "0" : zs.trim());
                                plugin.phone().addWaypoint(p, name, cat, x, z, icon);
                                plugin.phoneGui().openUbicatepe(p, "Todo");
                            } catch (NumberFormatException ex) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Ubicatepe] Coordenadas X/Z inválidas."));
                            }
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    public void openUbicatepeIconEdit(Player p, DatabaseManager.WaypointRecord wp, String catFilter) {
        List<SingleOptionDialogInput.OptionEntry> iconEntries = buildIconOptions(wp.safeIconMaterial());
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#FACC15><bold>Ubicatepe</bold> <#94A3B8>· Cambiar Icono"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Elige el bloque representativo para <#FACC15>" + wp.name() + "<#CBD5E1>:"))))
                .inputs(List.of(
                    DialogInput.singleOption("icono", TextUtil.mm("<#4ADE80>Bloque / Icono"), iconEntries).width(240).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Guardar Icono</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String icon = view.getText("icono");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            plugin.phone().updateWaypointIcon(p, wp.id(), wp.name(), icon);
                            plugin.phoneGui().openUbicatepe(p, catFilter);
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    private static List<SingleOptionDialogInput.OptionEntry> buildIconOptions(String selectedMaterial) {
        String current = WaypointIconPalette.normalizeOrDefault(selectedMaterial);
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        for (WaypointIconPalette.PaletteEntry entry : WaypointIconPalette.entries()) {
            entries.add(SingleOptionDialogInput.OptionEntry.create(
                entry.materialName(),
                TextUtil.mm("<#F8FAFC>" + entry.displayLabel()),
                entry.materialName().equals(current)
            ));
        }
        return entries;
    }

    public void openCuadroCreate(Player p) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#FACC15><bold>Cuadros y GIFs</bold> <#94A3B8>· Nuevo Mural"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Mira directamente tu pared de <#FACC15>Item Frames <#CBD5E1>antes de pulsar Crear.\n"
                    + "<#94A3B8>Máx. Imagen: 6×4 (250 S//bloque) · Máx. GIF: 4×3 (500 S//bloque)"))))
                .inputs(List.of(
                    DialogInput.text("nombre", TextUtil.mm("<#F8FAFC>Nombre del cuadro (sin espacios)")).width(220).initial("mi_cuadro").maxLength(24).build(),
                    DialogInput.text("url", TextUtil.mm("<#38BDF8>URL directa (PNG, JPG o GIF)")).width(280).initial("https://").maxLength(512).build(),
                    DialogInput.text("ancho", TextUtil.mm("<#FACC15>Ancho en bloques")).width(120).initial("2").maxLength(2).build(),
                    DialogInput.text("alto", TextUtil.mm("<#FACC15>Alto en bloques")).width(120).initial("2").maxLength(2).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Crear Cuadro</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String name = view.getText("nombre");
                        String url = view.getText("url");
                        String ws = view.getText("ancho");
                        String hs = view.getText("alto");
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            try {
                                int w = Integer.parseInt(ws == null ? "0" : ws.trim());
                                int h = Integer.parseInt(hs == null ? "0" : hs.trim());
                                plugin.phone().createCustomFrameFromPhone(p, name, url, w, h);
                            } catch (NumberFormatException ex) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Cuadros] Ancho y alto deben ser números enteros."));
                            }
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    // ==================== CLANES (TEXTO LIBRE OBLIGATORIO) ====================

    public static String sanitizeClanToken(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("[^A-Za-z0-9]", "").trim();
    }

    public static String sanitizeClanFreeText(String raw) {
        if (raw == null) return "";
        return raw.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
    }

    public void openClanCreateDialog(Player p) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Clanes</bold> <#94A3B8>· Crear Clan"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Elige un nombre único (2–12 caracteres, solo letras y números).\n"
                    + "<#94A3B8>Luego podrás invitar jugadores haciendo clic en sus cabezas."))))
                .inputs(List.of(
                    DialogInput.text("nombre", TextUtil.mm("<#FACC15>Nombre del clan")).width(220).maxLength(12).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Crear Clan</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String clean = sanitizeClanToken(view.getText("nombre"));
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            if (clean.length() < 2 || clean.length() > 12) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Clanes] El nombre debe tener entre 2 y 12 letras/números."));
                                return;
                            }
                            p.performCommand("team create " + clean);
                            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                if (p.isOnline()) plugin.phoneGui().openClanes(p);
                            }, 2L);
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    public void openClanRenameDialog(Player p, String currentName) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Clanes</bold> <#94A3B8>· Cambiar Nombre"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Nombre actual: <#FACC15>" + (currentName == null ? "" : currentName) + "\n"
                    + "<#94A3B8>2–12 letras o números, sin espacios."))))
                .inputs(List.of(
                    DialogInput.text("nombre", TextUtil.mm("<#FACC15>Nuevo nombre"))
                        .width(220).initial(currentName == null ? "" : currentName).maxLength(12).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Guardar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String clean = sanitizeClanToken(view.getText("nombre"));
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            if (clean.length() < 2 || clean.length() > 12) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Clanes] El nombre debe tener entre 2 y 12 letras/números."));
                                return;
                            }
                            p.performCommand("team name " + clean);
                            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                if (p.isOnline()) plugin.phoneGui().openClanSettings(p);
                            }, 2L);
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    public void openClanDescriptionDialog(Player p, String currentDesc) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Clanes</bold> <#94A3B8>· Descripción"))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Escribe una breve descripción o lema para tu clan:"))))
                .inputs(List.of(
                    DialogInput.text("desc", TextUtil.mm("<#F8FAFC>Descripción"))
                        .width(280).initial(currentDesc == null ? "" : currentDesc).maxLength(100).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Guardar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String clean = sanitizeClanFreeText(view.getText("desc"));
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            if (clean.isEmpty()) {
                                p.sendMessage(TextUtil.msg("<#F87171>[Clanes] La descripción no puede estar vacía."));
                                return;
                            }
                            p.performCommand("team description " + clean);
                            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                if (p.isOnline()) plugin.phoneGui().openClanSettings(p);
                            }, 2L);
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }

    public void openClanTitleDialog(Player p, String targetName, String currentTitle) {
        Dialog dialog = Dialog.create(b -> b.empty()
            .base(DialogBase.builder(TextUtil.mm("<#38BDF8><bold>Clanes</bold> <#94A3B8>· Título de " + targetName))
                .canCloseWithEscape(true)
                .pause(false)
                .body(List.of(DialogBody.plainMessage(TextUtil.mm(
                    "<#CBD5E1>Apodo interno para <#FACC15>" + targetName + "<#CBD5E1> (máx. 10 caracteres).\n"
                    + "<#94A3B8>Déjalo vacío para quitar el título."))))
                .inputs(List.of(
                    DialogInput.text("titulo", TextUtil.mm("<#F8FAFC>Título / Apodo"))
                        .width(220).initial(currentTitle == null ? "" : currentTitle).maxLength(10).build()
                ))
                .build())
            .type(DialogType.confirmation(
                ActionButton.builder(TextUtil.mm("<#4ADE80><bold>Guardar</bold>"))
                    .action(DialogAction.customClick((view, audience) -> {
                        String clean = sanitizeClanFreeText(view.getText("titulo"));
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!p.isOnline()) return;
                            if (clean.isEmpty()) {
                                p.performCommand("team title " + targetName);
                            } else {
                                p.performCommand("team title " + targetName + " " + clean);
                            }
                            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                if (p.isOnline()) plugin.phoneGui().openClanMembers(p, 0);
                            }, 2L);
                        });
                    }, singleUse()))
                    .build(),
                ActionButton.builder(TextUtil.mm("<#94A3B8>Cancelar")).build()
            )));
        p.showDialog(dialog);
    }
}
