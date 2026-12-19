package com.elfr8d.customframes.command;

import com.elfr8d.customframes.CustomFramesPlugin;
import com.elfr8d.customframes.config.ConfigManager;
import com.elfr8d.customframes.model.FrameRecord;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Command handler for /cuadro <crear|lista|eliminar|reload>.
 */
public final class CuadroCommand implements CommandExecutor, TabCompleter {

    private final CustomFramesPlugin plugin;

    public CuadroCommand(CustomFramesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        ConfigManager cfg = plugin.cfg();
        if (args.length == 0) {
            sender.sendMessage(cfg.msg("uso"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("customframes.admin")) {
                    sender.sendMessage(cfg.msg("sin_permiso"));
                    return true;
                }
                cfg.reload();
                sender.sendMessage(cfg.msg("recargado"));
                return true;
            }
            case "lista", "list" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(cfg.msg("solo_jugadores"));
                    return true;
                }
                if (!p.hasPermission("customframes.use")) {
                    p.sendMessage(cfg.msg("sin_permiso"));
                    return true;
                }
                List<FrameRecord> owned = plugin.frames().listPlayerFrames(p.getUniqueId());
                String maxLabel = p.hasPermission("customframes.bypass.limit") ? "∞" : String.valueOf(cfg.maxFramesPerPlayer());
                p.sendMessage(cfg.msg("lista_cabecera",
                    ConfigManager.tag("usados", String.valueOf(owned.size())),
                    ConfigManager.tag("max", maxLabel)));
                if (owned.isEmpty()) {
                    p.sendMessage(cfg.raw("lista_vacia"));
                } else {
                    for (FrameRecord r : owned) {
                        p.sendMessage(cfg.raw("lista_linea",
                            ConfigManager.tag("nombre", r.name()),
                            ConfigManager.tag("tipo", r.type() == FrameRecord.MediaType.GIF ? "GIF" : "IMG"),
                            ConfigManager.tag("ancho", String.valueOf(r.width())),
                            ConfigManager.tag("alto", String.valueOf(r.height())),
                            ConfigManager.tag("mundo", r.worldName()),
                            ConfigManager.tag("x", String.valueOf(r.originX())),
                            ConfigManager.tag("y", String.valueOf(r.originY())),
                            ConfigManager.tag("z", String.valueOf(r.originZ()))));
                    }
                }
                return true;
            }
            case "eliminar", "delete", "borrar" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(cfg.msg("solo_jugadores"));
                    return true;
                }
                if (!p.hasPermission("customframes.use")) {
                    p.sendMessage(cfg.msg("sin_permiso"));
                    return true;
                }
                if (args.length < 2) {
                    p.sendMessage(cfg.msg("uso"));
                    return true;
                }
                plugin.frames().deleteByOwnerAndName(p, args[1]);
                return true;
            }
            case "crear", "create" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(cfg.msg("solo_jugadores"));
                    return true;
                }
                if (!p.hasPermission("customframes.use")) {
                    p.sendMessage(cfg.msg("sin_permiso"));
                    return true;
                }
                if (args.length < 5) {
                    p.sendMessage(cfg.msg("uso"));
                    return true;
                }
                String name = args[1];
                String url = args[2];
                int width, height;
                try {
                    width = Integer.parseInt(args[3]);
                    height = Integer.parseInt(args[4]);
                } catch (NumberFormatException e) {
                    p.sendMessage(cfg.msg("dimensiones_invalidas",
                        ConfigManager.tag("max_w", String.valueOf(cfg.maxImageWidth())),
                        ConfigManager.tag("max_h", String.valueOf(cfg.maxImageHeight())),
                        ConfigManager.tag("tipo", "imágenes/GIFs")));
                    return true;
                }
                plugin.frames().createFrame(p, name, url, width, height);
                return true;
            }
            default -> {
                sender.sendMessage(cfg.msg("uso"));
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("crear", "lista", "eliminar"));
            if (sender.hasPermission("customframes.admin")) subs.add("reload");
            String pref = args[0].toLowerCase(Locale.ROOT);
            return subs.stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("eliminar") && sender instanceof Player p) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            return plugin.frames().listPlayerFrames(p.getUniqueId()).stream()
                .map(FrameRecord::name)
                .filter(n -> n.startsWith(pref))
                .toList();
        }
        if (args[0].equalsIgnoreCase("crear")) {
            if (args.length == 2) return List.of("<nombre>");
            if (args.length == 3) return List.of("https://");
            if (args.length == 4) return List.of("1", "2", "3", "4");
            if (args.length == 5) return List.of("1", "2", "3");
        }
        return List.of();
    }
}
