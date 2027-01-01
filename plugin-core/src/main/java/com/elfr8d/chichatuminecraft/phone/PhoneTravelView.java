package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.Optional;

/**
 * Travel & Map domain views for the smartphone: Ubícate P and Ender Drive.
 */
final class PhoneTravelView {

    private final PhoneGuiManager host;

    PhoneTravelView(PhoneGuiManager host) {
        this.host = host;
    }

    void openUbicatepe(Player p, String catFilter) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "ubicatepe");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.UBICATEPE);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_ubicatepe", Material.FILLED_MAP,
            "<#FACC15><bold>Ubícate P</bold> <#94A3B8>(" + catFilter + ")",
            List.of("<#CBD5E1>Tu ubicación: <#38BDF8>X:" + p.getLocation().getBlockX() + " Y:" + p.getLocation().getBlockY() + " Z:" + p.getLocation().getBlockZ())), null);
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.COMPASS,
            "<#4ADE80><bold>+ Nuevo Checkpoint</bold>",
            List.of("<#CBD5E1>Guarda tu ubicación actual o coords", "<#94A3B8>Abre formulario nativo 26.3")),
            e -> { host.tapSound(p); p.closeInventory(); host.dialogs().openUbicatepeAdd(p); });

        String[] cats = {"Todo", "Ciudad", "Minas", "Granjas"};
        int[] catSlots = PhoneLayoutSpec.UBICATEPE_CATEGORY_SLOTS;
        for (int i = 0; i < cats.length && i < catSlots.length; i++) {
            String c = cats[i];
            boolean active = c.equalsIgnoreCase(catFilter);
            gui.set(catSlots[i], ItemUtil.buildGuiIcon(null, active ? Material.YELLOW_CONCRETE : Material.GRAY_CONCRETE,
                (active ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + c, List.of("<#94A3B8>Filtrar checkpoints")),
                e -> { host.tapSound(p); openUbicatepe(p, c); });
        }

        int[] contentSlots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_2_TO_4;
        int idx = 0;

        Location spawn = plugin.rinconadaReset().getOverworldSpawn();
        gui.set(contentSlots[idx++], ItemUtil.buildGuiIcon(null, Material.BEACON,
            "<#38BDF8><bold>Spawn Central</bold> <#94A3B8>(Oficial)",
            List.of("<#CBD5E1>X:" + spawn.getBlockX() + " Y:" + spawn.getBlockY() + " Z:" + spawn.getBlockZ(),
                "<#4ADE80>Clic Izq.: Activar GPS · Clic Der.: Ender Drive")),
            e -> {
                host.tapSound(p);
                if (e.isRightClick()) {
                    plugin.phone().startWarpTeleport(p, "Spawn Central", spawn, 15.0);
                } else {
                    p.closeInventory();
                    plugin.phone().startGpsTracking(p, "Spawn Central", spawn.getWorld().getName(),
                        spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ());
                }
            });

        Optional<Location> cucOpt = plugin.cucardas().getCucardasLocation();
        if (cucOpt.isPresent() && idx < contentSlots.length) {
            Location cl = cucOpt.get();
            gui.set(contentSlots[idx++], ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
                "<#F472B6><bold>Las Cucardas</bold> <#94A3B8>(Oficial)",
                List.of("<#CBD5E1>X:" + cl.getBlockX() + " Y:" + cl.getBlockY() + " Z:" + cl.getBlockZ(),
                    "<#4ADE80>Clic Izq.: Activar GPS · Clic Der.: Ender Drive ("
                        + TextUtil.formatSoles(plugin.phone().getCucardasTpPrice(p.getUniqueId())) + ")")),
                e -> {
                    host.tapSound(p);
                    if (e.isRightClick()) {
                        plugin.phone().startWarpTeleport(p, "Las Cucardas", cl, plugin.phone().getCucardasTpPrice(p.getUniqueId()));
                    } else {
                        p.closeInventory();
                        plugin.phone().startGpsTracking(p, "Las Cucardas", cl.getWorld().getName(),
                            cl.getBlockX(), cl.getBlockY(), cl.getBlockZ());
                    }
                });
        }

        List<DatabaseManager.WaypointRecord> wps = plugin.db().getWaypoints(p.getUniqueId(), catFilter);
        for (DatabaseManager.WaypointRecord wp : wps) {
            if (idx >= contentSlots.length) break;
            String distStr = p.getWorld().getName().equals(wp.world())
                ? Math.round(Math.hypot(wp.x() - p.getLocation().getX(), wp.z() - p.getLocation().getZ())) + "m"
                : wp.world();
            boolean inRinc = plugin.phone().isRinconadaWorld(wp.world());
            String tpLine = inRinc
                ? "<#94A3B8>TP Ender Drive: deshabilitado en La Rinconada"
                : "<#FACC15>Clic Der.: Ender Drive TP · " + TextUtil.formatSoles(plugin.phone().computeWaypointFare(p, wp));
            Material iconMat = WaypointIconPalette.resolveMaterial(wp.safeIconMaterial());
            gui.set(contentSlots[idx++], ItemUtil.buildGuiIcon(null, iconMat,
                "<#FACC15>" + wp.name() + " <#94A3B8>(" + wp.category() + ")",
                List.of(
                    "<#CBD5E1>X:" + wp.x() + " Y:" + wp.y() + " Z:" + wp.z() + " · <#38BDF8>" + distStr,
                    "<#4ADE80>Clic Izq.: Activar GPS gratis (flechas)",
                    tpLine,
                    "<#38BDF8>Shift+Clic Izq.: Cambiar bloque/icono",
                    "<#F87171>Shift+Clic Der.: Eliminar"
                )), e -> {
                host.tapSound(p);
                if (e.isShiftClick() && e.isRightClick()) {
                    plugin.db().deleteWaypoint(wp.id(), p.getUniqueId());
                    openUbicatepe(p, catFilter);
                } else if (e.isShiftClick()) {
                    p.closeInventory();
                    host.dialogs().openUbicatepeIconEdit(p, wp, catFilter);
                } else if (e.isRightClick()) {
                    plugin.phone().startWaypointTeleport(p, wp);
                } else {
                    p.closeInventory();
                    plugin.phone().startGpsTracking(p, wp.name(), wp.world(), wp.x(), wp.y(), wp.z());
                }
            });
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.UBICATEPE);
    }

    void openEnderDrive(Player p, boolean playersTab) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "enderdrive");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.ENDER_DRIVE);
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_enderdrive", Material.ENDER_PEARL,
            "<#4ADE80><bold>Ender Drive</bold> <#94A3B8>· " + soles,
            List.of("<#CBD5E1>Warmup 5s quieto sin daño · Bloqueado en PvP", "<#94A3B8>Bloqueado en La Rinconada fuera de la Cúpula")), null);

        gui.set(PhoneLayoutSpec.ENDERDRIVE_TAB_WARPS, ItemUtil.buildGuiIcon(null, !playersTab ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
            (!playersTab ? "<#4ADE80><bold>▸ " : "<#CBD5E1>") + "Warps del Servidor",
            List.of("<#94A3B8>Spawn · La Rinconada · Las Cucardas")),
            e -> { host.tapSound(p); openEnderDrive(p, false); });

        gui.set(PhoneLayoutSpec.ENDERDRIVE_TAB_PLAYERS, ItemUtil.buildGuiIcon(null, playersTab ? Material.LIGHT_BLUE_CONCRETE : Material.GRAY_CONCRETE,
            (playersTab ? "<#38BDF8><bold>▸ " : "<#CBD5E1>") + "Jugadores Conectados (TPA)",
            List.of("<#94A3B8>TP hacia jugador o TP inverso (traer hacia ti)")),
            e -> { host.tapSound(p); openEnderDrive(p, true); });

        if (!playersTab) {
            Location spawn = plugin.rinconadaReset().getOverworldSpawn();
            gui.set(PhoneLayoutSpec.ENDERDRIVE_WARP_SLOTS[0], ItemUtil.buildGuiIcon(null, Material.BEACON,
                "<#38BDF8><bold>Spawn Central</bold> <#FACC15>· 15 S/",
                List.of("<#CBD5E1>Overworld · Zona Segura", "<#4ADE80>▸ Clic para iniciar TP (5s)")),
                e -> { host.tapSound(p); plugin.phone().startWarpTeleport(p, "Spawn Central", spawn, 15.0); });

            var prof = plugin.db().getPlayerProfile(p.getUniqueId());
            boolean hasPass = prof.rankLevel() >= 5 || plugin.currentDayKey().equals(prof.miningPassDay());
            Location camp = plugin.rinconadaReset().getRinconadaCampCenter();
            gui.set(PhoneLayoutSpec.ENDERDRIVE_WARP_SLOTS[1], ItemUtil.buildGuiIcon("ctm:pase_minero", Material.BLUE_ICE,
                "<#38BDF8><bold>La Rinconada (Cúpula Blanca)</bold> <#FACC15>· 50 S/",
                List.of(
                    hasPass ? "<#4ADE80>✔ Pase Minero activo hoy" : "<#F87171>Requiere Pase Minero activo (/boss)",
                    "<#94A3B8>Te deja frente a La Paisana Jacinta",
                    "<#4ADE80>▸ Clic para viajar (5s)"
                )), e -> {
                host.tapSound(p);
                if (!hasPass) {
                    p.sendMessage(TextUtil.msg("<#F87171>Compra o activa tu <#38BDF8>Pase Minero <#F87171>en <#FACC15>/boss <#F87171>primero."));
                    return;
                }
                Location arrival = camp != null ? camp.clone().add(0, 0, -2.5) : null;
                plugin.phone().startWarpTeleport(p, "La Rinconada (Cúpula Blanca)", arrival, 50.0);
            });

            Optional<Location> cucOpt = plugin.cucardas().getCucardasLocation();
            boolean discovered = plugin.db().isCucardasDiscovered(p.getUniqueId());
            double cucPrice = plugin.phone().getCucardasTpPrice(p.getUniqueId());
            gui.set(PhoneLayoutSpec.ENDERDRIVE_WARP_SLOTS[2], ItemUtil.buildGuiIcon("ctm:icon_cucardas", Material.PINK_PETALS,
                "<#F472B6><bold>Las Cucardas</bold> <#FACC15>· " + TextUtil.formatSoles(cucPrice),
                List.of(
                    discovered ? "<#4ADE80>✔ Lugar descubierto (tarifa estándar)" : "<#FACC15>Tarifa express (descúbrela para bajar a 200 S/)",
                    "<#CBD5E1>" + plugin.cucardas().formatCoordsAndDirection(p),
                    "<#4ADE80>▸ Clic para viajar (5s)"
                )), e -> {
                host.tapSound(p);
                if (cucOpt.isEmpty()) {
                    p.sendMessage(TextUtil.msg("<#F87171>Las Cucardas aún no está configurada en este mundo."));
                    return;
                }
                plugin.phone().startWarpTeleport(p, "Las Cucardas", cucOpt.get(), cucPrice);
            });
        } else {
            List<Player> peers = Bukkit.getOnlinePlayers().stream()
                .filter(pl -> !pl.getUniqueId().equals(p.getUniqueId()))
                .map(pl -> (Player) pl)
                .toList();
            if (peers.isEmpty()) {
                gui.set(31, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE, "<#94A3B8>No hay otros jugadores conectados", List.of()), null);
            } else {
                int[] playerSlots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_2_TO_4;
                int idx = 0;
                for (Player target : peers) {
                    if (idx >= playerSlots.length) break;
                    double fare = plugin.phone().computeDistanceFare(p.getLocation(), target.getLocation());
                    ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                    SkullMeta sm = (SkullMeta) skull.getItemMeta();
                    if (sm != null) {
                        sm.setOwningPlayer(target);
                        sm.displayName(TextUtil.mm("<!i><#F8FAFC>" + target.getName() + " <#FACC15>· " + TextUtil.formatSoles(fare)));
                        sm.lore(TextUtil.lore(
                            "<#CBD5E1>Mundo: " + target.getWorld().getName(),
                            "<#4ADE80>▸ Clic Izq.: Ir hacia " + target.getName(),
                            "<#C084FC>▸ Clic Der.: TP inverso (traer hacia ti)"
                        ));
                        skull.setItemMeta(sm);
                    }
                    gui.set(playerSlots[idx++], skull, e -> {
                        host.tapSound(p);
                        if (e.isRightClick()) {
                            plugin.phone().requestReverseTeleport(p, target);
                        } else {
                            plugin.phone().requestPlayerTeleport(p, target);
                        }
                    });
                }
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.ENDER_DRIVE);
    }
}
