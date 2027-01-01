package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.ui.CosmeticManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.elfr8d.customframes.model.FrameRecord;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Economy, Customization & RPG sub-views for the smartphone:
 * Crepy Bank, Cuadros, Monturas, Ajustes, and Cosméticos.
 */
final class PhoneEconomyRpgView {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final PhoneGuiManager host;
    private final PhoneWikiView wikiView;
    private final PhoneTinkaView tinkaView;

    PhoneEconomyRpgView(PhoneGuiManager host) {
        this.host = host;
        this.wikiView = new PhoneWikiView(host);
        this.tinkaView = new PhoneTinkaView(host);
    }

    void openTinkaApp(Player p) {
        tinkaView.openTinkaApp(p);
    }

    void openWikiIndex(Player p) {
        wikiView.openWikiIndex(p);
    }

    void openWikiTopic(Player p, PhoneLayoutSpec.WikiTopic topic) {
        wikiView.openWikiTopic(p, topic);
    }

    void openCrepyBank(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "crepybank");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CREPY_BANK);
        String soles = TextUtil.formatSoles(plugin.eco().getBalance(p));

        double tinkaPool = plugin.tinka() != null ? plugin.tinka().getPoolSoles() : 0.0;
        String tinkaCd = plugin.tinka() != null ? plugin.tinka().formatCountdownToNextDraw() : "-";
        boolean tinkaSiOSi = plugin.tinka() != null && plugin.tinka().isSiOSiActive();
        boolean hasTinkaClaim = plugin.tinka() != null && plugin.tinka().getPendingClaimFor(p.getUniqueId()).isPresent();
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_LEFT, ItemUtil.buildGuiIcon(null,
            hasTinkaClaim ? Material.NETHER_STAR : Material.GOLD_BLOCK,
            hasTinkaClaim ? "<#4ADE80><bold>🏆 La Tinka · ¡COBRAR PREMIO!</bold>" : "<#FACC15><bold>🎰 La Tinka Chicha</bold>",
            List.of(
                "<#CBD5E1>Pozo (100%): <#4ADE80><bold>" + TextUtil.formatSoles(tinkaPool) + "</bold>",
                tinkaSiOSi ? "<#F87171><bold>🔥 ¡ESTA SEMANA ES SÍ O SÍ!</bold>"
                           : "<#94A3B8>Sáb 21:00 PET · Falta: <#38BDF8>" + tinkaCd,
                "<#4ADE80>▸ Clic para abrir /tinka"
            )), e -> { host.tapSound(p); host.openTinkaApp(p); });
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_crepybank", Material.AMETHYST_SHARD,
            "<#C084FC><bold>Crepy Bank · " + soles + "</bold>",
            List.of("<#CBD5E1>Tu billetera de Soles en tiempo real")), null);
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.EMERALD,
            "<#4ADE80><bold>💸 Yapear Soles</bold>",
            List.of("<#CBD5E1>Abre el formulario nativo para enviar S/", "<#94A3B8>Elige destinatario, monto y motivo")),
            e -> { host.tapSound(p); p.closeInventory(); host.dialogs().openCrepyBankTransfer(p); });

        int[] historySlots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_1_TO_4;
        List<DatabaseManager.BankTransferRecord> history = plugin.db().getBankHistory(p.getUniqueId(), historySlots.length);
        if (history.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER, "<#94A3B8>Sin movimientos recientes",
                List.of("<#CBD5E1>Pulsa <#4ADE80>Yapear Soles <#CBD5E1>arriba a la derecha.")), null);
        } else {
            int idx = 0;
            for (DatabaseManager.BankTransferRecord t : history) {
                if (idx >= historySlots.length) break;
                boolean incoming = t.recipientUuid().equals(p.getUniqueId());
                String hhmm = TIME_FMT.format(Instant.ofEpochMilli(t.createdAt()).atZone(ZoneId.of("America/Lima")));
                String amt = (incoming ? "<#4ADE80>+" : "<#FB923C>-") + TextUtil.formatSoles(t.amount());
                gui.set(historySlots[idx++], ItemUtil.buildGuiIcon(null, incoming ? Material.LIME_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE,
                    amt + " <#94A3B8>· " + (incoming ? "de " + t.senderName() : "a " + t.recipientName()),
                    List.of("<#CBD5E1>Motivo: " + t.note(), "<#94A3B8>Hora: " + hhmm)), null);
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CREPY_BANK);
    }

    void openCuadrosApp(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "cuadros");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.CUADROS);
        List<FrameRecord> frames = plugin.phone().listPlayerCustomFrames(p.getUniqueId());
        int limit = plugin.phone().getCustomFramesLimit(p);
        String limitStr = limit == Integer.MAX_VALUE ? "∞" : String.valueOf(limit);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_cuadros", Material.PAINTING,
            "<#FACC15><bold>Cuadros y GIFs</bold> <#94A3B8>(" + frames.size() + "/" + limitStr + ")",
            List.of("<#CBD5E1>Imágenes 250 S//bloque · GIFs 500 S//bloque")), null);
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon(null, Material.LIME_DYE,
            "<#4ADE80><bold>+ Crear Cuadro (Dialog)</bold>",
            List.of("<#CBD5E1>Mira tu pared de Item Frames primero", "<#94A3B8>Abre formulario nativo para pegar URL")),
            e -> { host.tapSound(p); p.closeInventory(); host.dialogs().openCuadroCreate(p); });

        if (!plugin.phone().isCustomFramesReady()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.BARRIER, "<#F87171>Plugin CustomFrames no cargado", List.of()), null);
        } else if (frames.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.ITEM_FRAME, "<#94A3B8>No tienes cuadros activos (0/" + limitStr + ")",
                List.of("<#CBD5E1>Coloca una pared de Item Frames, mírala", "<#CBD5E1>y pulsa <#4ADE80>+ Crear Cuadro <#CBD5E1>o usa <#FACC15>/cuadro crear")), null);
        } else {
            int[] frameSlots = PhoneLayoutSpec.NARROW_CONTENT_ROWS_1_TO_4;
            int idx = 0;
            for (FrameRecord r : frames) {
                if (idx >= frameSlots.length) break;
                gui.set(frameSlots[idx++], ItemUtil.buildGuiIcon(null, r.type() == FrameRecord.MediaType.GIF ? Material.GLOW_ITEM_FRAME : Material.PAINTING,
                    "<#FACC15><bold>" + r.name() + "</bold> <#38BDF8>[" + r.type() + " " + r.width() + "×" + r.height() + "]",
                    List.of(
                        "<#CBD5E1>Ubicación: " + r.worldName() + " (" + r.originX() + ", " + r.originY() + ", " + r.originZ() + ")",
                        "<#94A3B8>Pagado: " + TextUtil.formatSoles(r.pricePaid()),
                        "<#F87171>▸ Shift+Clic para eliminar y liberar cupo"
                    )), e -> {
                    host.tapSound(p);
                    if (e.isShiftClick()) {
                        plugin.phone().deleteCustomFrameFromPhone(p, r.name());
                        openCuadrosApp(p);
                    }
                });
            }
        }

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.CUADROS);
    }

    void openMonturasApp(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "monturas");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.MONTURAS);
        int rank = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(null, Material.SADDLE,
            "<#FACC15><bold>Monturas Especiales</bold> <#94A3B8>(Rango 3+)",
            List.of("<#CBD5E1>Compra e invoca monturas desde tu Celular", "<#94A3B8>Tu rango actual: N" + rank)), null);

        var llama = plugin.mounts().getMount("llama");
        boolean ownsLlama = plugin.mounts().ownsMount(p.getUniqueId(), "llama");
        gui.set(PhoneLayoutSpec.MONTURAS_LLAMA_SLOT, ItemUtil.buildGuiIcon(null, Material.LEATHER_HORSE_ARMOR,
            "<#FACC15><bold>" + llama.displayName() + "</bold>",
            ownsLlama
                ? List.of("<#4ADE80>✔ En tu propiedad", "<#CBD5E1>Montura rápida de montaña", "<#38BDF8>▸ Clic para Invocar / Guardar")
                : List.of("<#CBD5E1>Montura rápida de montaña", "<#94A3B8>Requisito: <#FACC15>Rango " + llama.minRank() + "+", "<#FACC15>Precio: " + TextUtil.formatSoles(llama.priceSoles()), "<#4ADE80>▸ Clic para Comprar")),
            e -> {
                host.tapSound(p);
                if (ownsLlama) {
                    p.closeInventory();
                    plugin.mounts().summonOrDismiss(p, "llama");
                } else if (plugin.mounts().buyMount(p, "llama")) {
                    openMonturasApp(p);
                }
            });

        var condor = plugin.mounts().getMount("condor");
        boolean ownsCondor = plugin.mounts().ownsMount(p.getUniqueId(), "condor");
        gui.set(PhoneLayoutSpec.MONTURAS_CONDOR_SLOT, ItemUtil.buildGuiIcon(null, Material.FEATHER,
            "<#38BDF8><bold>" + condor.displayName() + "</bold>",
            ownsCondor
                ? List.of("<#4ADE80>✔ En tu propiedad", "<#CBD5E1>Salto alto + Planeo andino", "<#38BDF8>▸ Clic para Invocar / Guardar")
                : List.of("<#CBD5E1>Salto alto + Planeo andino", "<#94A3B8>Requisito: <#FACC15>Rango " + condor.minRank() + "+", "<#FACC15>Precio: " + TextUtil.formatSoles(condor.priceSoles()), "<#4ADE80>▸ Clic para Comprar")),
            e -> {
                host.tapSound(p);
                if (ownsCondor) {
                    p.closeInventory();
                    plugin.mounts().summonOrDismiss(p, "condor");
                } else if (plugin.mounts().buyMount(p, "condor")) {
                    openMonturasApp(p);
                }
            });

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.MONTURAS);
    }

    void openAjustes(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "ajustes");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.AJUSTES);
        String currentTheme = plugin.phone().getWallpaper(p.getUniqueId());
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        boolean notif = plugin.db().isPhoneNotificationsEnabled(p.getUniqueId());

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
            "<#8ED5FF><bold>Ajustes y Fondos del Celular</bold>",
            List.of("<#CBD5E1>También puedes usar <#FACC15>/fondo <tema>")), null);

        record ThemeCard(String id, Material mat, String color, String desc) {}
        List<ThemeCard> cards = List.of(
            new ThemeCard("oscuro", Material.BLACK_CONCRETE, "<#8ED5FF>", "Sobrio pixel-art oscuro (Por defecto)"),
            new ThemeCard("jenny", Material.EMERALD, "<#F472B6>", "Wallpaper meme Jenny del prototipo Stitch"),
            new ThemeCard("andino", Material.BLUE_ICE, "<#38BDF8>", "Nevado Andino y Sol de La Rinconada"),
            new ThemeCard("chicha", Material.MAGENTA_GLAZED_TERRACOTTA, "<#FACC15>", "Cartel Chicha Neón nocturno de Lima"),
            new ThemeCard("nether", Material.MAGMA_BLOCK, "<#FB923C>", "Forja de Obsidiana y Magma")
        );
        int[] slots = PhoneLayoutSpec.AJUSTES_THEME_SLOTS;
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
                host.tapSound(p);
                plugin.phone().setWallpaper(p, tc.id());
                host.openPhoneHome(p);
            });
        }

        boolean isNarrow = plugin.phone().isNarrowLayout(p.getUniqueId());
        gui.set(PhoneLayoutSpec.AJUSTES_HUD_SLOT, ItemUtil.buildGuiIcon(null, prof.hudCardEnabled() ? Material.LIME_DYE : Material.GRAY_DYE,
            "<#FACC15>HUD en pantalla: " + (prof.hudCardEnabled() ? "<#4ADE80>ACTIVADO" : "<#F87171>OCULTO"),
            List.of("<#CBD5E1>Scoreboard lateral, Maná y Soroche", "<#4ADE80>▸ Clic para mostrar/ocultar (/hud)")),
            e -> {
                host.tapSound(p);
                plugin.db().updatePlayerColumn(p.getUniqueId(), "hud_card_enabled", prof.hudCardEnabled() ? 0 : 1);
                if (plugin.scoreboard() != null) plugin.scoreboard().refreshPlayerNow(p);
                openAjustes(p);
            });

        gui.set(PhoneLayoutSpec.AJUSTES_NOTIF_SLOT, ItemUtil.buildGuiIcon(null, notif ? Material.BELL : Material.GRAY_DYE,
            "<#38BDF8>Notificaciones del Celular: " + (notif ? "<#4ADE80>ACTIVAS" : "<#F87171>SILENCIADAS"),
            List.of("<#CBD5E1>Alertas de Whasacraft y Habla Pe", "<#4ADE80>▸ Clic para alternar")),
            e -> {
                host.tapSound(p);
                plugin.db().updatePlayerColumn(p.getUniqueId(), "phone_notifications", notif ? 0 : 1);
                openAjustes(p);
            });

        gui.set(PhoneLayoutSpec.AJUSTES_LAYOUT_SLOT, ItemUtil.buildGuiIcon(null, isNarrow ? Material.ENDER_EYE : Material.CHEST,
            "<#C084FC>Interfaz: " + (isNarrow ? "<#4ADE80>Angosta (5 cols)" : "<#FACC15>Clásica Ancha (v1)"),
            List.of(
                "<#CBD5E1>Alterna en vivo entre vista angosta y ancha",
                "<#94A3B8>Comandos: /cel modo angosto | /cel modo ancho",
                "<#4ADE80>▸ Clic para cambiar de vista"
            )),
            e -> {
                host.tapSound(p);
                plugin.phone().setPhoneLayout(p, isNarrow ? "wide" : "narrow");
                host.openPhoneHome(p);
            });

        gui.set(PhoneLayoutSpec.AJUSTES_CUADROS_SLOT, ItemUtil.buildGuiIcon("ctm:app_cuadros", Material.PAINTING,
            "<#FACC15><bold>Cuadros y GIFs</bold>",
            List.of("<#CBD5E1>Crea murales PNG/JPG/GIF en marcos", "<#4ADE80>▸ Clic para abrir")),
            e -> { host.tapSound(p); openCuadrosApp(p); });

        gui.set(PhoneLayoutSpec.AJUSTES_MONTURAS_SLOT, ItemUtil.buildGuiIcon(null, Material.SADDLE,
            "<#FACC15><bold>Monturas Especiales</bold>",
            List.of("<#CBD5E1>Llama de Guerra · Cóndor Andino", "<#4ADE80>▸ Clic para abrir")),
            e -> { host.tapSound(p); openMonturasApp(p); });

        gui.set(PhoneLayoutSpec.AJUSTES_COSMETICOS_SLOT, ItemUtil.buildGuiIcon("ctm:hat_chullo", Material.LEATHER_HELMET,
            "<#F472B6><bold>Armario / Cosméticos 3D</bold>",
            List.of("<#CBD5E1>Sombreros 3D peruanos y Auras/Estelas", "<#4ADE80>▸ Clic para abrir Armario")),
            e -> { host.tapSound(p); openCosmeticos(p); });

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.AJUSTES);
    }

    void openCosmeticos(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "cosmeticos");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.COSMETICOS);
        String curHat = plugin.cosmetics().getEquippedHat(p.getUniqueId());
        String curAura = plugin.cosmetics().getEquippedAura(p.getUniqueId());

        gui.set(PhoneLayoutSpec.COSMETICOS_CLEAR_HAT_SLOT, ItemUtil.buildGuiIcon(null, Material.BARRIER,
            "<#94A3B8>Quitar Sombrero",
            List.of("<#CBD5E1>Muestra tu casco / cresta 3D de armadura")),
            e -> {
                host.tapSound(p);
                plugin.cosmetics().equipHat(p, "");
                openCosmeticos(p);
            });
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:hat_corona_inti", Material.GOLDEN_HELMET,
            "<#FACC15><bold>Armario / Cosméticos 3D</bold>",
            List.of("<#CBD5E1>Personaliza tu personaje sin perder armadura", "<#94A3B8>Si quitas tu sombrero, tus cascos T2/T3 muestran su cresta 3D")), null);
        gui.set(PhoneLayoutSpec.COSMETICOS_CLEAR_AURA_SLOT, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
            "<#94A3B8>Desactivar Partículas",
            List.of("<#CBD5E1>Quita tu cosmético de partículas activo")),
            e -> {
                host.tapSound(p);
                plugin.cosmetics().equipAura(p, "");
                openCosmeticos(p);
            });

        int[] hatSlots = PhoneLayoutSpec.COSMETICOS_HAT_SLOTS;
        for (int i = 0; i < CosmeticManager.HATS.size() && i < hatSlots.length; i++) {
            var h = CosmeticManager.HATS.get(i);
            boolean active = h.id().equals(curHat);
            boolean unlocked = plugin.cosmetics().canUseHat(p, h);
            gui.set(hatSlots[i], ItemUtil.buildGuiIcon(h.itemId(), Material.PAPER,
                h.displayName() + (active ? " <#4ADE80>✔" : ""),
                List.of(
                    "<#CBD5E1>" + h.desc(),
                    unlocked ? (active ? "<#4ADE80>Equipado actualmente" : "<#FACC15>▸ Clic para equipar")
                        : "<#F87171>🔒 Requiere Rango N" + h.requiredRank()
                )), e -> {
                host.tapSound(p);
                plugin.cosmetics().equipHat(p, active ? "" : h.id());
                openCosmeticos(p);
            });
        }

        Material[] auraMats = {
            Material.MAGENTA_DYE, Material.SNOWBALL, Material.BLAZE_POWDER, Material.SUNFLOWER,
            Material.FIRE_CHARGE, Material.PRISMARINE_CRYSTALS, Material.AMETHYST_SHARD, Material.NETHER_STAR,
            Material.WITHER_ROSE, Material.MAGMA_CREAM,
            Material.HEART_OF_THE_SEA, Material.REDSTONE, Material.GOLD_INGOT
        };
        int[] auraSlots = PhoneLayoutSpec.COSMETICOS_AURA_SLOTS;
        var effectiveAuras = plugin.cosmetics().getEffectiveAuras();
        boolean isAdmin = p.isOp() || p.hasPermission("ctm.admin");
        for (int i = 0; i < effectiveAuras.size() && i < auraSlots.length; i++) {
            var a = effectiveAuras.get(i);
            boolean active = a.id().equals(curAura);
            boolean owned = isAdmin || plugin.cosmetics().ownsAura(p.getUniqueId(), a.id());
            boolean meetsReqs = plugin.cosmetics().canUseAura(p, a);
            String rankLabel = plugin.ranks().getRankRequirementLabel(a.requiredRank())
                + (a.requiresBossKill() ? " + 1 Jefe" : "");
            List<String> lore = new ArrayList<>();
            lore.add("<#CBD5E1>" + a.desc());
            lore.add("<#94A3B8>Rango requerido: <#FACC15>" + rankLabel);
            lore.add("<#94A3B8>Precio: <#FACC15>" + TextUtil.formatSoles(a.priceSoles()));
            if (active) {
                lore.add("<#4ADE80>✔ Activo actualmente (clic para desactivar)");
            } else if (owned && meetsReqs) {
                lore.add("<#4ADE80>✔ Desbloqueado · <#FACC15>▸ Clic para equipar");
            } else if (meetsReqs) {
                lore.add("<#FACC15>▸ Clic para comprar (" + TextUtil.formatSoles(a.priceSoles()) + ")");
            } else {
                lore.add("<#F87171>🔒 Requiere Rango " + rankLabel);
            }
            Material auraMat = auraMats[i % auraMats.length];
            gui.set(auraSlots[i], ItemUtil.buildGuiIcon(null, auraMat,
                a.displayName() + (active ? " <#4ADE80>✔" : (owned ? " <#8ED5FF>★" : "")),
                lore), e -> {
                host.tapSound(p);
                if (active) {
                    plugin.cosmetics().equipAura(p, "");
                } else if (owned) {
                    plugin.cosmetics().equipAura(p, a.id());
                } else {
                    plugin.cosmetics().buyAura(p, a.id());
                }
                openCosmeticos(p);
            });
        }

        boolean selfVis = plugin.cosmetics().isSelfPreviewEnabled(p.getUniqueId());
        gui.set(PhoneLayoutSpec.COSMETICOS_SELF_PREVIEW_SLOT, ItemUtil.buildGuiIcon(null, selfVis ? Material.ENDER_EYE : Material.ENDER_PEARL,
            "<#8ED5FF>Ver mi sombrero propio: " + (selfVis ? "<#4ADE80>VISIBLE (0ms lag)" : "<#FACC15>OCULTO (ver casco real)"),
            List.of(
                "<#CBD5E1>Usa CustomHeadLayer nativo: 0ms lag y nunca tapa 1ra persona.",
                "<#94A3B8>Comando rápido: <#FACC15>/cosmeticos ver"
            )),
            e -> {
                host.tapSound(p);
                plugin.cosmetics().toggleSelfPreview(p);
                openCosmeticos(p);
            });

        boolean hideOthers = plugin.cosmetics().isThirdPartyParticlesHidden(p.getUniqueId());
        gui.set(PhoneLayoutSpec.COSMETICOS_HIDE_OTHERS_SLOT, ItemUtil.buildGuiIcon(null, hideOthers ? Material.REDSTONE_TORCH : Material.GLOWSTONE_DUST,
            "<#38BDF8>Partículas de terceros: " + (hideOthers ? "<#FACC15>OCULTAS (Anti-Lag)" : "<#4ADE80>VISIBLES"),
            List.of(
                "<#CBD5E1>Oculta en tu pantalla las partículas cosméticas",
                "<#94A3B8>Comando rápido: <#FACC15>/particulas"
            )),
            e -> {
                host.tapSound(p);
                plugin.cosmetics().toggleThirdPartyParticles(p);
                openCosmeticos(p);
            });

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.COSMETICOS);
    }
}
