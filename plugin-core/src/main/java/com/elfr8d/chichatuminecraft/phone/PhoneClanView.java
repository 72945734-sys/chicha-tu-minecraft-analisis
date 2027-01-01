package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TeamBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Full visual Clans app inside the 5-column smartphone UI (BetterTeams integration).
 * Strictly respects columns 2..6 (rows 0..4) + persistent Dock (47, 49, 51)
 * and the zero-unnecessary-typing rule (clickable heads + Tab-autocomplete button).
 */
final class PhoneClanView {

    private static final int[] PAGE_CONTENT_SLOTS = {
        11, 12, 13, 14, 15,
        20, 21, 22, 23, 24,
        29, 30, 31, 32, 33
    };
    private static final int SLOT_PAGE_PREV = 38;
    private static final int SLOT_PAGE_INFO = 40;
    private static final int SLOT_PAGE_NEXT = 42;

    private record ColorChoice(String code, String label, String hex, Material icon) {}

    private static final List<ColorChoice> COLOR_CHOICES = List.of(
        new ColorChoice("b", "Celeste", "#38BDF8", Material.LIGHT_BLUE_WOOL),
        new ColorChoice("9", "Azul", "#60A5FA", Material.BLUE_WOOL),
        new ColorChoice("3", "Cian Oscuro", "#0891B2", Material.CYAN_WOOL),
        new ColorChoice("1", "Azul Marino", "#3B82F6", Material.LAPIS_BLOCK),
        new ColorChoice("a", "Verde Lima", "#4ADE80", Material.LIME_WOOL),
        new ColorChoice("2", "Verde", "#16A34A", Material.GREEN_WOOL),
        new ColorChoice("e", "Amarillo", "#FACC15", Material.YELLOW_WOOL),
        new ColorChoice("6", "Oro", "#F59E0B", Material.ORANGE_WOOL),
        new ColorChoice("c", "Rojo", "#F87171", Material.RED_WOOL),
        new ColorChoice("4", "Rojo Oscuro", "#DC2626", Material.RED_CONCRETE),
        new ColorChoice("d", "Rosa", "#E879F9", Material.PINK_WOOL),
        new ColorChoice("5", "Morado", "#9333EA", Material.PURPLE_WOOL),
        new ColorChoice("f", "Blanco", "#F8FAFC", Material.WHITE_WOOL),
        new ColorChoice("7", "Gris", "#94A3B8", Material.LIGHT_GRAY_WOOL),
        new ColorChoice("8", "Pizarra", "#64748B", Material.GRAY_WOOL)
    );

    private final PhoneGuiManager host;

    PhoneClanView(PhoneGuiManager host) {
        this.host = host;
    }

    private ChichaTuMinecraftCore plugin() {
        return host.plugin();
    }

    private static boolean isAdminOrOwner(String rank) {
        return "ADMIN".equalsIgnoreCase(rank) || "OWNER".equalsIgnoreCase(rank);
    }

    private static boolean isOwner(String rank) {
        return "OWNER".equalsIgnoreCase(rank);
    }

    private static String rankLabel(String rank) {
        if ("OWNER".equalsIgnoreCase(rank)) return "<#FACC15>★ Dueño (OWNER)";
        if ("ADMIN".equalsIgnoreCase(rank)) return "<#38BDF8>◆ Oficial (ADMIN)";
        return "<#CBD5E1>● Miembro";
    }

    private void runClanCmd(Player p, String args, Runnable reopen) {
        p.performCommand("team " + args);
        if (reopen != null) {
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                if (p.isOnline()) reopen.run();
            }, 2L);
        }
    }

    private ItemStack buildHead(UUID uuid, String name, String displayNameMm, List<String> loreMm) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        if (meta != null) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
            meta.setOwningPlayer(op);
            meta.displayName(TextUtil.mm(displayNameMm));
            if (loreMm != null && !loreMm.isEmpty()) {
                meta.lore(loreMm.stream().map(TextUtil::mm).toList());
            }
            skull.setItemMeta(meta);
        }
        return skull;
    }

    private void openConfirmAction(Player p, String titleMm, List<String> details, Runnable onConfirm, Runnable onCancel) {
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_confirm");
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#FACC15><bold>" + titleMm + "</bold>", details), null);
        gui.set(20, ItemUtil.buildGuiIcon("ctm:icon_close", Material.RED_CONCRETE,
            "<#F87171><bold>✖ Cancelar</bold>", List.of("<#CBD5E1>Volver sin cambios")), e -> {
            host.tapSound(p);
            if (onCancel != null) onCancel.run();
        });
        gui.set(24, ItemUtil.buildGuiIcon(null, Material.LIME_CONCRETE,
            "<#4ADE80><bold>✔ Confirmar</bold>", List.of("<#CBD5E1>Ejecutar acción ahora")), e -> {
            host.tapSound(p);
            if (onConfirm != null) onConfirm.run();
        });
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES);
    }

    // ==================== 1. MAIN CLAN SCREEN ====================
    void openMain(Player p) {
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES);

        if (plugin().teams() == null || !plugin().teams().isPluginEnabled()) {
            gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.BARRIER,
                "<#F87171><bold>Clanes no disponibles</bold>",
                List.of("<#CBD5E1>BetterTeams no está activo en este servidor.")), null);
            host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES);
            return;
        }

        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty()) {
            renderNoClan(p, gui);
        } else {
            renderWithClan(p, gui, infoOpt.get());
        }
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES);
    }

    private void renderNoClan(Player p, PhoneGuiManager.PhoneHolder gui) {
        List<TeamBridge.ClanSummary> invites = plugin().teams().getPendingInvitesFor(p.getUniqueId());
        int activeClaims = plugin().claims().getPlayerClaims(p.getUniqueId()).size();

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.SHIELD,
            "<#38BDF8><bold>Clanes · Sin Clan</bold>",
            List.of(
                "<#CBD5E1>Únete a un clan o crea el tuyo gratis.",
                "<#94A3B8>Invitaciones pendientes: <#FACC15>" + invites.size(),
                "<#94A3B8>Comando rápido: <#FACC15>/clan"
            )), null);

        gui.set(11, ItemUtil.buildGuiIcon(null, Material.EMERALD_BLOCK,
            "<#4ADE80><bold>+ Crear Clan</bold>",
            List.of(
                "<#CBD5E1>Funda tu propio clan (2–12 letras/números).",
                "<#CBD5E1>Sin fuego amigo y parcelas compartidas.",
                "<#4ADE80>▸ Clic para abrir formulario"
            )), e -> {
            host.tapSound(p);
            host.dialogs().openClanCreateDialog(p);
        });

        gui.set(13, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK,
            "<#FACC15><bold>Invitaciones (" + invites.size() + ")</bold>",
            invites.isEmpty()
                ? List.of("<#94A3B8>No tienes invitaciones pendientes.", "<#CBD5E1>Pide a un líder que te invite o explora clanes abiertos.")
                : List.of("<#4ADE80>● Tienes " + invites.size() + " invitación(es) activa(s).", "<#4ADE80>▸ Clic para aceptar en Explorar")),
            e -> {
                host.tapSound(p);
                openExplore(p, 0);
            });

        gui.set(15, ItemUtil.buildGuiIcon(null, Material.SPYGLASS,
            "<#38BDF8><bold>Explorar Clanes / Top</bold>",
            List.of(
                "<#CBD5E1>Mira el ranking y únete en 1 clic a",
                "<#CBD5E1>clanes abiertos o que te invitaron.",
                "<#4ADE80>▸ Clic para ver lista"
            )), e -> {
            host.tapSound(p);
            openExplore(p, 0);
        });

        gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Mis Parcelas (/parcelas)</bold>",
            List.of(
                "<#CBD5E1>Parcelas activas: <#FACC15>" + activeClaims,
                "<#94A3B8>Al unirte a un clan se sincronizan solas.",
                "<#4ADE80>▸ Clic para abrir /parcelas"
            )), e -> {
            host.tapSound(p);
            plugin().gui().openParcelas(p);
        });

        // Show up to 5 pending invites directly for 1-click acceptance
        int[] invSlots = PhoneLayoutSpec.NARROW_ROW_3;
        for (int i = 0; i < invites.size() && i < invSlots.length; i++) {
            TeamBridge.ClanSummary s = invites.get(i);
            gui.set(invSlots[i], ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#4ADE80><bold>Unirme a </bold><" + s.colorHex() + ">" + s.name(),
                List.of(
                    "<#CBD5E1>Miembros: <#FACC15>" + s.memberCount() + "/" + s.memberLimit(),
                    "<#CBD5E1>Nivel: <#38BDF8>" + s.level() + " <#94A3B8>· Score: <#FACC15>" + s.score(),
                    "<#4ADE80>▸ Clic para aceptar invitación"
                )), e -> {
                host.tapSound(p);
                runClanCmd(p, "join " + s.name(), () -> openMain(p));
            });
        }
    }

    private void renderWithClan(Player p, PhoneGuiManager.PhoneHolder gui, TeamBridge.ClanInfo info) {
        boolean admin = isAdminOrOwner(info.viewerRank());
        int activeClaims = plugin().claims().getPlayerClaims(p.getUniqueId()).size();
        String chatMode = info.inTeamChat() ? "<#4ADE80>Chat Clan"
            : (info.inAllyChat() ? "<#38BDF8>Chat Aliados" : "<#CBD5E1>Chat Global");

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_LEFT, ItemUtil.buildGuiIcon(null, Material.OAK_SIGN,
            "<#38BDF8><bold>Canal: </bold>" + chatMode,
            List.of(
                "<#CBD5E1>▸ Clic Izq.: Alternar Chat de Clan",
                "<#38BDF8>▸ Clic Der.: Alternar Chat de Aliados",
                "<#94A3B8>Atajos: <#FACC15>!hola <#94A3B8>(clan) · <#FACC15>?hola <#94A3B8>(aliados)"
            )), e -> {
            host.tapSound(p);
            if (e.isRightClick()) {
                runClanCmd(p, "allychat", () -> openMain(p));
            } else {
                runClanCmd(p, "chat", () -> openMain(p));
            }
        });

        List<String> headerLore = new ArrayList<>();
        headerLore.add("<#CBD5E1>Tu rango: " + rankLabel(info.viewerRank()));
        headerLore.add("<#CBD5E1>Miembros: <#FACC15>" + info.members().size() + "/" + info.memberLimit()
            + " <#94A3B8>· Nivel: <#38BDF8>" + info.level() + " <#94A3B8>· Score: <#FACC15>" + info.score());
        headerLore.add("<#CBD5E1>PvP interno: " + (info.pvpEnabled() ? "<#F87171>ON" : "<#4ADE80>OFF")
            + " <#94A3B8>· Ingreso: " + (info.open() ? "<#4ADE80>Abierto" : "<#FACC15>Invitación"));
        if (!info.description().isBlank()) {
            headerLore.add("<#94A3B8>\"" + info.description() + "\"");
        }
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.SHIELD,
            "<#64748B>[<" + info.colorHex() + "><bold>" + info.name() + "</bold><#64748B>]", headerLore), null);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Parcelas (" + activeClaims + ")</bold>",
            List.of(
                "<#4ADE80>✔ Sync automático en vivo activo",
                "<#CBD5E1>▸ Clic Izq.: Forzar sincronización",
                "<#38BDF8>▸ Clic Der.: Abrir /parcelas"
            )), e -> {
            host.tapSound(p);
            if (e.isRightClick()) {
                plugin().gui().openParcelas(p);
            } else {
                plugin().claims().syncClanClaims(p);
                p.sendMessage(TextUtil.msg("<#4ADE80>✔ Miembros del clan sincronizados en tus parcelas."));
            }
        });

        // Row 1 (11, 13, 15): Core actions
        gui.set(11, ItemUtil.buildGuiIcon(null, Material.PLAYER_HEAD,
            "<#4ADE80><bold>Miembros (" + info.members().size() + ")</bold>",
            List.of(
                "<#CBD5E1>Lista completa (online y offline).",
                admin ? "<#CBD5E1>Gestiona rangos, títulos, kick o ban." : "<#CBD5E1>Mira rangos, estado y títulos.",
                "<#4ADE80>▸ Clic para abrir"
            )), e -> {
            host.tapSound(p);
            openMembers(p, 0);
        });

        List<String> homeLore = new ArrayList<>();
        homeLore.add("<#CBD5E1>Estado: " + (info.hasHome() ? "<#4ADE80>Fijado" : "<#94A3B8>Sin fijar"));
        homeLore.add("<#4ADE80>▸ Clic Izq.: Ir al Home del clan");
        if (admin) {
            homeLore.add("<#38BDF8>▸ Clic Der.: Fijar Home aquí");
            homeLore.add("<#F87171>▸ Shift+Der.: Borrar Home");
        }
        gui.set(13, ItemUtil.buildGuiIcon(null, Material.ENDER_PEARL,
            "<#38BDF8><bold>Home del Clan</bold>", homeLore), e -> {
            host.tapSound(p);
            if (admin && e.isShiftClick() && e.isRightClick()) {
                runClanCmd(p, "delhome", () -> openMain(p));
            } else if (admin && e.isRightClick()) {
                runClanCmd(p, "sethome", () -> openMain(p));
            } else {
                p.closeInventory();
                runClanCmd(p, "home", null);
            }
        });

        List<String> anchorLore = new ArrayList<>();
        anchorLore.add("<#CBD5E1>Anchor del clan: " + (info.anchored() ? "<#4ADE80>ACTIVO" : "<#94A3B8>OFF"));
        anchorLore.add("<#4ADE80>▸ Clic Izq.: Alternar tu respawn en Home");
        if (admin) {
            anchorLore.add("<#38BDF8>▸ Clic Der.: Alternar anchor del clan");
        }
        gui.set(15, ItemUtil.buildGuiIcon(null, Material.RESPAWN_ANCHOR,
            "<#C084FC><bold>Anchor de Respawn</bold>", anchorLore), e -> {
            host.tapSound(p);
            if (admin && e.isRightClick()) {
                runClanCmd(p, "setanchor", () -> openMain(p));
            } else {
                runClanCmd(p, "anchor", () -> openMain(p));
            }
        });

        // Row 2 (20, 22, 24): Social & diplomacy
        if (admin) {
            gui.set(20, ItemUtil.buildGuiIcon(null, Material.EMERALD,
                "<#4ADE80><bold>Invitar Jugador</bold>",
                List.of(
                    "<#CBD5E1>Elige un conectado con 1 clic o",
                    "<#CBD5E1>usa el botón Tab en el chat.",
                    "<#4ADE80>▸ Clic para invitar"
                )), e -> {
                host.tapSound(p);
                openInvite(p, 0);
            });
        } else {
            gui.set(20, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Invitar Jugador",
                List.of("<#F87171>Requiere rango Oficial (ADMIN) o Dueño.")), null);
        }

        gui.set(22, ItemUtil.buildGuiIcon(null, Material.GOLDEN_APPLE,
            "<#FACC15><bold>Alianzas (" + info.allyTeamIds().size() + ")</bold>",
            List.of(
                "<#CBD5E1>Solicitudes entrantes: <#4ADE80>" + info.allyRequestIds().size(),
                "<#CBD5E1>Alianzas sin fuego amigo y chat propio.",
                "<#4ADE80>▸ Clic para gestionar"
            )), e -> {
            host.tapSound(p);
            openAllies(p, 0);
        });

        gui.set(24, ItemUtil.buildGuiIcon(null, Material.SPYGLASS,
            "<#38BDF8><bold>Explorar Clanes / Top</bold>",
            List.of(
                "<#CBD5E1>Ranking general de clanes del servidor.",
                "<#4ADE80>▸ Clic para ver lista"
            )), e -> {
            host.tapSound(p);
            openExplore(p, 0);
        });

        // Row 3 (29, 31, 33): Admin & exit
        if (admin) {
            gui.set(29, ItemUtil.buildGuiIcon(null, Material.IRON_BARS,
                "<#F87171><bold>Baneados (" + info.bannedUuids().size() + ")</bold>",
                List.of(
                    "<#CBD5E1>Desbanea jugadores con 1 clic.",
                    "<#4ADE80>▸ Clic para ver lista"
                )), e -> {
                host.tapSound(p);
                openBanned(p, 0);
            });

            gui.set(31, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
                "<#FACC15><bold>Ajustes del Clan</bold>",
                List.of(
                    "<#CBD5E1>Color, PvP, ingreso abierto, nombre,",
                    "<#CBD5E1>descripción, subir nivel y disolver.",
                    "<#4ADE80>▸ Clic para abrir ajustes"
                )), e -> {
                host.tapSound(p);
                openSettings(p);
            });
        } else {
            gui.set(29, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Baneados",
                List.of("<#F87171>Requiere rango Oficial (ADMIN) o Dueño.")), null);
            gui.set(31, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Ajustes del Clan",
                List.of("<#F87171>Requiere rango Oficial (ADMIN) o Dueño.")), null);
        }

        gui.set(33, ItemUtil.buildGuiIcon(null, Material.RED_DYE,
            "<#F87171><bold>Salir del Clan</bold>",
            List.of(
                "<#CBD5E1>Perderás acceso compartido a parcelas",
                "<#CBD5E1>del clan al instante.",
                "<#F87171>▸ Clic (pide confirmación)"
            )), e -> {
            host.tapSound(p);
            openConfirmAction(p, "¿Salir de " + info.name() + "?",
                List.of("<#CBD5E1>Dejarás de pertenecer al clan y se", "<#CBD5E1>actualizarán las parcelas al instante."),
                () -> runClanCmd(p, "leave", () -> openMain(p)),
                () -> openMain(p));
        });
    }

    // ==================== 2. MEMBERS & MEMBER ACTIONS ====================
    void openMembers(Player p, int page) {
        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty()) {
            openMain(p);
            return;
        }
        TeamBridge.ClanInfo info = infoOpt.get();
        boolean admin = isAdminOrOwner(info.viewerRank());
        List<TeamBridge.ClanMemberInfo> members = info.members();

        int pageSize = PAGE_CONTENT_SLOTS.length;
        int maxPages = Math.max(1, (members.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, maxPages - 1));

        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_miembros");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_MIEMBROS);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.PLAYER_HEAD,
            "<#4ADE80><bold>Miembros de " + info.name() + "</bold>",
            List.of(
                "<#CBD5E1>Total: <#FACC15>" + members.size() + "/" + info.memberLimit(),
                admin ? "<#4ADE80>Clic en un miembro para gestionarlo" : "<#94A3B8>Vista de solo lectura"
            )), null);

        int start = curPage * pageSize;
        for (int i = 0; i < pageSize && start + i < members.size(); i++) {
            TeamBridge.ClanMemberInfo m = members.get(start + i);
            List<String> lore = new ArrayList<>();
            lore.add(rankLabel(m.rankName()));
            lore.add(m.online() ? "<#4ADE80>● En línea" : "<#94A3B8>○ Desconectado");
            if (!m.title().isBlank()) {
                lore.add("<#CBD5E1>Título: <#FACC15>" + m.title());
            }
            boolean canManage = admin && !m.uuid().equals(p.getUniqueId());
            if (canManage) {
                lore.add("<#38BDF8>▸ Clic para gestionar miembro");
            }
            gui.set(PAGE_CONTENT_SLOTS[i], buildHead(m.uuid(), m.name(),
                (m.online() ? "<#F8FAFC>" : "<#94A3B8>") + "<bold>" + m.name() + "</bold>", lore),
                canManage ? e -> {
                    host.tapSound(p);
                    openMemberDetail(p, info, m);
                } : null);
        }

        mountPagination(gui, p, curPage, maxPages, () -> openMembers(p, curPage - 1), () -> openMembers(p, curPage + 1));
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_MIEMBROS);
    }

    private void openMemberDetail(Player p, TeamBridge.ClanInfo info, TeamBridge.ClanMemberInfo target) {
        boolean viewerOwner = isOwner(info.viewerRank());
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_miembro");

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, buildHead(target.uuid(), target.name(),
            "<#FACC15><bold>" + target.name() + "</bold>",
            List.of(
                rankLabel(target.rankName()),
                target.online() ? "<#4ADE80>● En línea" : "<#94A3B8>○ Desconectado",
                target.title().isBlank() ? "<#94A3B8>Sin título asignado" : "<#CBD5E1>Título: <#FACC15>" + target.title()
            )), null);

        if (viewerOwner) {
            gui.set(11, ItemUtil.buildGuiIcon(null, Material.LIME_DYE,
                "<#4ADE80><bold>↑ Promover</bold>",
                List.of("<#CBD5E1>DEFAULT → ADMIN → OWNER", "<#4ADE80>▸ Clic para promover")), e -> {
                host.tapSound(p);
                runClanCmd(p, "promote " + target.name(), () -> openMembers(p, 0));
            });

            gui.set(13, ItemUtil.buildGuiIcon(null, Material.ORANGE_DYE,
                "<#FACC15><bold>↓ Degradar</bold>",
                List.of("<#CBD5E1>OWNER → ADMIN → DEFAULT", "<#FACC15>▸ Clic para degradar")), e -> {
                host.tapSound(p);
                runClanCmd(p, "demote " + target.name(), () -> openMembers(p, 0));
            });

            gui.set(15, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
                "<#38BDF8><bold>Cambiar Título</bold>",
                List.of("<#CBD5E1>Apodo interno (máx. 10 letras).", "<#38BDF8>▸ Clic para editar")), e -> {
                host.tapSound(p);
                host.dialogs().openClanTitleDialog(p, target.name(), target.title());
            });
        }

        gui.set(20, ItemUtil.buildGuiIcon(null, Material.IRON_BOOTS,
            "<#FACC15><bold>Expulsar (Kick)</bold>",
            List.of("<#CBD5E1>Saca a " + target.name() + " del clan.", "<#F87171>▸ Clic (pide confirmación)")), e -> {
            host.tapSound(p);
            openConfirmAction(p, "¿Expulsar a " + target.name() + "?",
                List.of("<#CBD5E1>Perderá acceso a tus parcelas al instante."),
                () -> runClanCmd(p, "kick " + target.name(), () -> openMembers(p, 0)),
                () -> openMembers(p, 0));
        });

        gui.set(24, ItemUtil.buildGuiIcon(null, Material.BARRIER,
            "<#F87171><bold>Banear del Clan</bold>",
            List.of("<#CBD5E1>Impide que vuelva a unirse al clan.", "<#F87171>▸ Clic (pide confirmación)")), e -> {
            host.tapSound(p);
            openConfirmAction(p, "¿Banear a " + target.name() + "?",
                List.of("<#CBD5E1>Será expulsado y añadido a baneados."),
                () -> runClanCmd(p, "ban " + target.name(), () -> openMembers(p, 0)),
                () -> openMembers(p, 0));
        });

        gui.set(31, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#CBD5E1>← Volver a Miembros", List.of()), e -> {
            host.tapSound(p);
            openMembers(p, 0);
        });

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_MIEMBROS);
    }

    // ==================== 3. INVITE PLAYERS (HEADS + TAB BUTTON) ====================
    void openInvite(Player p, int page) {
        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty() || !isAdminOrOwner(infoOpt.get().viewerRank())) {
            openMain(p);
            return;
        }
        TeamBridge.ClanInfo info = infoOpt.get();
        List<Player> candidates = new ArrayList<>();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getUniqueId().equals(p.getUniqueId())) continue;
            String clan = plugin().teams().getTeamName(pl);
            if (clan == null || clan.isBlank() || "Sin clan".equalsIgnoreCase(clan)) {
                candidates.add(pl);
            }
        }
        candidates.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));

        int pageSize = PAGE_CONTENT_SLOTS.length;
        int maxPages = Math.max(1, (candidates.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, maxPages - 1));

        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_invitar");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_INVITAR);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#4ADE80><bold>Invitar a " + info.name() + "</bold>",
            List.of(
                "<#CBD5E1>Conectados sin clan: <#FACC15>" + candidates.size(),
                "<#94A3B8>1 clic envía invitación (dura 2 min)"
            )), null);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.OAK_SIGN,
            "<#38BDF8><bold>Buscar con Tab en chat</bold>",
            List.of(
                "<#CBD5E1>Abre el chat con <#FACC15>/clan invite",
                "<#CBD5E1>para autocompletar con la tecla Tab.",
                "<#4ADE80>▸ Clic para abrir chat"
            )), e -> {
            host.tapSound(p);
            p.closeInventory();
            p.sendMessage(TextUtil.msg("<#38BDF8>[Clanes] Haz clic aquí para escribir con Tab: ")
                .append(TextUtil.mm("<#FACC15><bold>[/clan invite ...]</bold>")
                    .clickEvent(ClickEvent.suggestCommand("/clan invite "))
                    .hoverEvent(HoverEvent.showText(TextUtil.mm("<#CBD5E1>Rellenar /clan invite en tu chat")))));
        });

        if (candidates.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Sin jugadores libres conectados",
                List.of("<#CBD5E1>Usa el botón superior derecho para", "<#CBD5E1>invitar por comando con Tab.")), null);
        } else {
            int start = curPage * pageSize;
            for (int i = 0; i < pageSize && start + i < candidates.size(); i++) {
                Player target = candidates.get(start + i);
                gui.set(PAGE_CONTENT_SLOTS[i], buildHead(target.getUniqueId(), target.getName(),
                    "<#F8FAFC><bold>" + target.getName() + "</bold>",
                    List.of("<#4ADE80>● En línea · Sin clan", "<#4ADE80>▸ Clic para invitar")),
                    e -> {
                        host.tapSound(p);
                        runClanCmd(p, "invite " + target.getName(), () -> openInvite(p, curPage));
                    });
            }
        }

        mountPagination(gui, p, curPage, maxPages, () -> openInvite(p, curPage - 1), () -> openInvite(p, curPage + 1));
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_INVITAR);
    }

    // ==================== 4. EXPLORE CLANS / TOP ====================
    void openExplore(Player p, int page) {
        List<TeamBridge.ClanSummary> all = plugin().teams().getAllClans(p);
        Optional<TeamBridge.ClanInfo> myClan = plugin().teams().getClanInfo(p);
        Set<UUID> invitedTo = new java.util.HashSet<>();
        if (myClan.isEmpty()) {
            for (TeamBridge.ClanSummary s : plugin().teams().getPendingInvitesFor(p.getUniqueId())) {
                invitedTo.add(s.teamId());
            }
        }

        int pageSize = PAGE_CONTENT_SLOTS.length;
        int maxPages = Math.max(1, (all.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, maxPages - 1));

        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_explorar");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_EXPLORAR);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.SPYGLASS,
            "<#38BDF8><bold>Explorar Clanes (" + all.size() + ")</bold>",
            List.of("<#CBD5E1>Ordenados por puntuación y nombre.")), null);

        if (all.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Aún no hay clanes creados",
                List.of("<#CBD5E1>¡Vuelve atrás y crea el primero gratis!")), null);
        } else {
            int start = curPage * pageSize;
            for (int i = 0; i < pageSize && start + i < all.size(); i++) {
                TeamBridge.ClanSummary s = all.get(start + i);
                boolean isInvited = invitedTo.contains(s.teamId());
                boolean canJoin = myClan.isEmpty() && (s.open() || isInvited);
                List<String> lore = new ArrayList<>();
                lore.add("<#CBD5E1>Puesto: <#FACC15>#" + (start + i + 1) + " <#94A3B8>· Score: <#FACC15>" + s.score());
                lore.add("<#CBD5E1>Miembros: <#FACC15>" + s.memberCount() + "/" + s.memberLimit() + " <#94A3B8>· Nv." + s.level());
                lore.add(s.open() ? "<#4ADE80>Ingreso abierto" : (isInvited ? "<#4ADE80>Tienes invitación" : "<#94A3B8>Solo por invitación"));
                if (canJoin) {
                    lore.add("<#4ADE80>▸ Clic para unirte");
                }
                gui.set(PAGE_CONTENT_SLOTS[i], ItemUtil.buildGuiIcon(null,
                    canJoin ? Material.LIME_BANNER : Material.WHITE_BANNER,
                    "<" + s.colorHex() + "><bold>" + s.name() + "</bold>", lore),
                    canJoin ? e -> {
                        host.tapSound(p);
                        runClanCmd(p, "join " + s.name(), () -> openMain(p));
                    } : null);
            }
        }

        mountPagination(gui, p, curPage, maxPages, () -> openExplore(p, curPage - 1), () -> openExplore(p, curPage + 1));
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_EXPLORAR);
    }

    // ==================== 5. ALLIES ====================
    void openAllies(Player p, int page) {
        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty()) {
            openMain(p);
            return;
        }
        TeamBridge.ClanInfo info = infoOpt.get();
        boolean owner = isOwner(info.viewerRank());
        List<TeamBridge.ClanSummary> others = plugin().teams().getAllClans(p).stream()
            .filter(s -> !s.teamId().equals(info.teamId()))
            .toList();

        int pageSize = PAGE_CONTENT_SLOTS.length;
        int maxPages = Math.max(1, (others.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, maxPages - 1));

        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_alianzas");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_ALIANZAS);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.GOLDEN_APPLE,
            "<#FACC15><bold>Alianzas de " + info.name() + "</bold>",
            List.of(
                "<#CBD5E1>Aliados actuales: <#4ADE80>" + info.allyTeamIds().size(),
                owner ? "<#4ADE80>Clic para aliar / aceptar / neutral" : "<#94A3B8>Solo el Dueño modifica alianzas"
            )), null);

        if (others.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>No hay otros clanes aún",
                List.of("<#CBD5E1>Cuando exista otro clan aparecerá aquí.")), null);
        } else {
            int start = curPage * pageSize;
            for (int i = 0; i < pageSize && start + i < others.size(); i++) {
                TeamBridge.ClanSummary s = others.get(start + i);
                Material icon;
                String status;
                String actionLore = "";
                if (s.ally()) {
                    icon = Material.EMERALD_BLOCK;
                    status = "<#4ADE80>✔ Aliado actual";
                    if (owner) actionLore = "<#F87171>▸ Clic para volver Neutral";
                } else if (s.allyRequestingUs()) {
                    icon = Material.LIME_CONCRETE;
                    status = "<#4ADE80>● Quiere ser tu aliado";
                    if (owner) actionLore = "<#4ADE80>▸ Clic para aceptar alianza";
                } else if (s.allyRequestedByUs()) {
                    icon = Material.YELLOW_CONCRETE;
                    status = "<#FACC15>⏳ Solicitud enviada";
                    if (owner) actionLore = "<#F87171>▸ Clic para cancelar";
                } else {
                    icon = Material.WHITE_BANNER;
                    status = "<#94A3B8>Neutral";
                    if (owner) actionLore = "<#38BDF8>▸ Clic para enviar solicitud";
                }
                List<String> lore = new ArrayList<>();
                lore.add(status);
                lore.add("<#CBD5E1>Miembros: <#FACC15>" + s.memberCount() + "/" + s.memberLimit());
                if (!actionLore.isEmpty()) lore.add(actionLore);

                gui.set(PAGE_CONTENT_SLOTS[i], ItemUtil.buildGuiIcon(null, icon,
                    "<" + s.colorHex() + "><bold>" + s.name() + "</bold>", lore),
                    owner ? e -> {
                        host.tapSound(p);
                        if (s.ally() || s.allyRequestedByUs()) {
                            openConfirmAction(p, "¿Pasar a neutral con " + s.name() + "?",
                                List.of("<#CBD5E1>Se quitará la alianza/solicitud."),
                                () -> runClanCmd(p, "neutral " + s.name(), () -> openAllies(p, curPage)),
                                () -> openAllies(p, curPage));
                        } else {
                            runClanCmd(p, "ally " + s.name(), () -> openAllies(p, curPage));
                        }
                    } : null);
            }
        }

        mountPagination(gui, p, curPage, maxPages, () -> openAllies(p, curPage - 1), () -> openAllies(p, curPage + 1));
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_ALIANZAS);
    }

    // ==================== 6. BANNED PLAYERS ====================
    void openBanned(Player p, int page) {
        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty() || !isAdminOrOwner(infoOpt.get().viewerRank())) {
            openMain(p);
            return;
        }
        TeamBridge.ClanInfo info = infoOpt.get();
        List<UUID> banned = info.bannedUuids();

        int pageSize = PAGE_CONTENT_SLOTS.length;
        int maxPages = Math.max(1, (banned.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, maxPages - 1));

        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_baneados");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_BANEADOS);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.IRON_BARS,
            "<#F87171><bold>Baneados (" + banned.size() + ")</bold>",
            List.of("<#CBD5E1>Haz clic para desbanear al instante.")), null);

        if (banned.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.LIME_DYE,
                "<#4ADE80>Sin jugadores baneados",
                List.of("<#CBD5E1>Tu clan no tiene bloqueos activos.")), null);
        } else {
            int start = curPage * pageSize;
            for (int i = 0; i < pageSize && start + i < banned.size(); i++) {
                UUID uid = banned.get(start + i);
                OfflinePlayer op = Bukkit.getOfflinePlayer(uid);
                String name = op.getName() != null ? op.getName() : uid.toString().substring(0, 8);
                gui.set(PAGE_CONTENT_SLOTS[i], buildHead(uid, name,
                    "<#F87171><bold>" + name + "</bold>",
                    List.of("<#94A3B8>Baneado del clan", "<#4ADE80>▸ Clic para desbanear")),
                    e -> {
                        host.tapSound(p);
                        runClanCmd(p, "unban " + name, () -> openBanned(p, curPage));
                    });
            }
        }

        mountPagination(gui, p, curPage, maxPages, () -> openBanned(p, curPage - 1), () -> openBanned(p, curPage + 1));
        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_BANEADOS);
    }

    // ==================== 7. SETTINGS & COLOR PICKER ====================
    void openSettings(Player p) {
        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty() || !isAdminOrOwner(infoOpt.get().viewerRank())) {
            openMain(p);
            return;
        }
        TeamBridge.ClanInfo info = infoOpt.get();
        boolean owner = isOwner(info.viewerRank());

        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_ajustes");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_AJUSTES);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
            "<#FACC15><bold>Ajustes de " + info.name() + "</bold>",
            List.of("<#CBD5E1>Tu rango: " + rankLabel(info.viewerRank()))), null);

        // PvP internal toggle (ADMIN+)
        gui.set(11, ItemUtil.buildGuiIcon(null, info.pvpEnabled() ? Material.IRON_SWORD : Material.SHIELD,
            "<#CBD5E1><bold>PvP Interno: </bold>" + (info.pvpEnabled() ? "<#F87171>ON" : "<#4ADE80>OFF"),
            List.of(
                "<#CBD5E1>Alterna el fuego amigo del clan.",
                "<#94A3B8>(Los /duelo 1v1 siempre funcionan fuera de parcela)",
                "<#4ADE80>▸ Clic para alternar"
            )), e -> {
            host.tapSound(p);
            runClanCmd(p, "pvp", () -> openSettings(p));
        });

        if (owner) {
            gui.set(13, ItemUtil.buildGuiIcon(null, Material.CYAN_DYE,
                "<#38BDF8><bold>Color del Clan</bold>",
                List.of("<#CBD5E1>Actual: <" + info.colorHex() + ">" + info.name(), "<#4ADE80>▸ Clic para elegir en paleta")),
                e -> {
                    host.tapSound(p);
                    openColorPicker(p);
                });

            gui.set(15, ItemUtil.buildGuiIcon(null, info.open() ? Material.OAK_DOOR : Material.IRON_DOOR,
                "<#CBD5E1><bold>Ingreso: </bold>" + (info.open() ? "<#4ADE80>Abierto" : "<#FACC15>Solo Invitación"),
                List.of("<#CBD5E1>Permite que entren sin invitación.", "<#4ADE80>▸ Clic para alternar")),
                e -> {
                    host.tapSound(p);
                    runClanCmd(p, "open", () -> openSettings(p));
                });

            gui.set(20, ItemUtil.buildGuiIcon(null, Material.NAME_TAG,
                "<#FACC15><bold>Cambiar Nombre</bold>",
                List.of("<#CBD5E1>Actual: <#F8FAFC>" + info.name(), "<#4ADE80>▸ Clic para editar")),
                e -> {
                    host.tapSound(p);
                    host.dialogs().openClanRenameDialog(p, info.name());
                });

            gui.set(22, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK,
                "<#38BDF8><bold>Cambiar Descripción</bold>",
                List.of("<#CBD5E1>Actual: <#94A3B8>" + (info.description().isBlank() ? "(vacía)" : info.description()),
                    "<#4ADE80>▸ Clic para editar")),
                e -> {
                    host.tapSound(p);
                    host.dialogs().openClanDescriptionDialog(p, info.description());
                });

            gui.set(24, ItemUtil.buildGuiIcon(null, Material.EXPERIENCE_BOTTLE,
                "<#4ADE80><bold>Subir Nivel del Clan</bold>",
                List.of("<#CBD5E1>Nivel actual: <#38BDF8>" + info.level() + " <#94A3B8>(Límite " + info.memberLimit() + ")",
                    "<#4ADE80>▸ Clic para mejorar (/clan rankup)")),
                e -> {
                    host.tapSound(p);
                    runClanCmd(p, "rankup", () -> openSettings(p));
                });

            gui.set(31, ItemUtil.buildGuiIcon(null, Material.TNT,
                "<#F87171><bold>Disolver Clan</bold>",
                List.of("<#F87171>Acción irreversible.", "<#CBD5E1>Actualiza parcelas de todos al instante.",
                    "<#F87171>▸ Clic (pide confirmación)")),
                e -> {
                    host.tapSound(p);
                    openConfirmAction(p, "¿Disolver " + info.name() + "?",
                        List.of("<#F87171>Se borrará el clan definitivamente.", "<#CBD5E1>Las parcelas volverán a ser solo del dueño."),
                        () -> runClanCmd(p, "disband", () -> openMain(p)),
                        () -> openSettings(p));
                });
        } else {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Opciones exclusivas del Dueño",
                List.of("<#CBD5E1>Color, nombre, descripción, ingreso,", "<#CBD5E1>nivel y disolver requieren OWNER.")), null);
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_AJUSTES);
    }

    void openColorPicker(Player p) {
        Optional<TeamBridge.ClanInfo> infoOpt = plugin().teams().getClanInfo(p);
        if (infoOpt.isEmpty() || !isOwner(infoOpt.get().viewerRank())) {
            openMain(p);
            return;
        }
        TeamBridge.ClanInfo info = infoOpt.get();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "clanes_color");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CLANES_COLOR);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.CYAN_DYE,
            "<#38BDF8><bold>Elige Color de " + info.name() + "</bold>",
            List.of("<#CBD5E1>Vista previa actual: <" + info.colorHex() + ">[" + info.name() + "]")), null);

        for (int i = 0; i < COLOR_CHOICES.size() && i < PAGE_CONTENT_SLOTS.length; i++) {
            ColorChoice cc = COLOR_CHOICES.get(i);
            boolean selected = cc.code().equalsIgnoreCase(info.colorCode());
            gui.set(PAGE_CONTENT_SLOTS[i], ItemUtil.buildGuiIcon(null, cc.icon(),
                "<" + cc.hex() + "><bold>" + cc.label() + "</bold>" + (selected ? " <#4ADE80>✔" : ""),
                List.of(
                    "<#CBD5E1>Vista: <#64748B>[<" + cc.hex() + ">" + info.name() + "<#64748B>]",
                    selected ? "<#4ADE80>Color activo" : "<#4ADE80>▸ Clic para aplicar"
                )), e -> {
                host.tapSound(p);
                runClanCmd(p, "color " + cc.code(), () -> openSettings(p));
            });
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CLANES_COLOR);
    }

    private void mountPagination(
        PhoneGuiManager.PhoneHolder gui,
        Player p,
        int curPage,
        int maxPages,
        Runnable onPrev,
        Runnable onNext
    ) {
        if (curPage > 0) {
            gui.set(SLOT_PAGE_PREV, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
                "<#FACC15>← Anterior", List.of()), e -> {
                host.tapSound(p);
                onPrev.run();
            });
        }
        gui.set(SLOT_PAGE_INFO, ItemUtil.buildGuiIcon(null, Material.PAPER,
            "<#F8FAFC>Página " + (curPage + 1) + " / " + maxPages,
            List.of("<#94A3B8>Usa las flechas para navegar")), null);
        if (curPage + 1 < maxPages) {
            gui.set(SLOT_PAGE_NEXT, ItemUtil.buildGuiIcon("ctm:icon_next", Material.ARROW,
                "<#FACC15>Siguiente →", List.of()), e -> {
                host.tapSound(p);
                onNext.run();
            });
        }
    }
}
