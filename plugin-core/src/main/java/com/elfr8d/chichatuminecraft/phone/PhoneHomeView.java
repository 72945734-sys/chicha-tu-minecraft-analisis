package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.boss.BossSpawnManager;
import com.elfr8d.chichatuminecraft.botany.BotanyGeneticsMath;
import com.elfr8d.chichatuminecraft.botany.BotanyService;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.ClaimManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.MarketManager;
import com.elfr8d.chichatuminecraft.economy.RankManager;
import com.elfr8d.chichatuminecraft.roulette.RouletteLogic;
import com.elfr8d.chichatuminecraft.ui.CosmeticManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Home screen view for the 54-slot smartphone (Block 7A).
 * Organizes Top Status Bar, 12 Main Apps by functional block, and Persistent Dock
 * strictly inside the 5-column visible screen area of {@link PhonePacketMaskManager}.
 */
final class PhoneHomeView {

    private final PhoneGuiManager host;

    PhoneHomeView(PhoneGuiManager host) {
        this.host = host;
    }

    void open(Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        boolean narrow = plugin.phone().isNarrowLayout(p.getUniqueId());
        String theme = plugin.phone().getWallpaper(p.getUniqueId());
        String bgId = (narrow ? "ctm:gui_cel_narrow_" : "ctm:gui_cel_home_") + theme;
        PhoneGuiManager.PhoneHolder gui = host.createPhoneScreen(narrow ? "home_narrow" : "home_wide", bgId);

        host.navHistory().goHome(p.getUniqueId());

        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        String rank = plugin.ranks().getDisplayRank(prof);
        double balance = plugin.eco().getBalance(p);
        String soles = TextUtil.formatSoles(balance);

        // ==================== BARRA SUPERIOR (FILA 0) ====================
        mountProfileHeader(gui, p, prof, rank, soles);

        gui.set(PhoneLayoutSpec.SLOT_TOP_BANK, ItemUtil.buildGuiIcon("ctm:app_crepybank", Material.AMETHYST_SHARD,
            "<#C084FC><bold>Crepy Bank</bold> <#94A3B8>· <#4ADE80>" + soles,
            PhoneLayoutSpec.buildAppLore(
                "<#4ADE80>Saldo disponible: " + soles,
                "Tu billetera digital en Soles",
                "Yapear Soles o ver historial",
                null
            )), e -> {
            host.tapSound(p);
            host.openCrepyBank(p);
        });

        int pendingRewards = plugin.db().getPendingRewards(p.getUniqueId()).size();
        gui.set(PhoneLayoutSpec.SLOT_TOP_MAILBOX, ItemUtil.buildGuiIcon(null, Material.BELL,
            PhoneLayoutSpec.formatMailboxTitle(pendingRewards),
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatMailboxStatus(pendingRewards),
                "Entregas de Mercado, Ruleta y Eventos",
                "Abrir Buzón (/recompensas)",
                null
            )), e -> {
            host.tapSound(p);
            plugin.gui().openRecompensas(p);
        });

        // ==================== BLOQUE SOCIAL (FILA 1 IZQ) ====================
        int unread = plugin.db().countUnreadMessages(p.getUniqueId());
        var liveSession = plugin.whasacraftSessions().registry().getSession(p.getUniqueId());
        boolean liveActive = liveSession.isPresent();
        String livePartner = liveSession.map(WhasacraftSessionManager.ChatSession::partnerName).orElse("");
        UUID livePartnerId = liveSession.map(WhasacraftSessionManager.ChatSession::partnerUuid).orElse(null);

        gui.set(PhoneLayoutSpec.SLOT_APP_WHASACRAFT, ItemUtil.buildGuiIcon("ctm:app_whasacarft", Material.LIME_DYE,
            PhoneLayoutSpec.formatWhasacraftTitle(unread, liveActive),
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatWhasacraftStatus(liveActive, livePartner, unread),
                "Mensajería privada entre jugadores",
                "Abrir Whasacraft",
                liveActive ? "Salir del chat en vivo" : null
            )), e -> {
            host.tapSound(p);
            switch (PhoneLayoutSpec.resolveWhasacraftHomeRoute(liveActive, e.isRightClick())) {
                case EXIT_LIVE_SESSION -> {
                    plugin.whasacraftSessions().endSession(p, WhasacraftSessionManager.ExitReason.COMMAND);
                    open(p);
                }
                case OPEN_APP -> host.openWhasacarft(p, livePartnerId);
            }
        });

        int onlineCount = Math.max(0, Bukkit.getOnlinePlayers().size() - 1);
        gui.set(PhoneLayoutSpec.SLOT_APP_CONTACTOS, ItemUtil.buildGuiIcon("ctm:app_hablape", Material.NAME_TAG,
            "<#38BDF8><bold>Contactos & Muro</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#4ADE80>● " + onlineCount + " jugador(es) conectado(s)",
                "Agenda de jugadores y feed Habla Pe",
                "Abrir Contactos",
                "Abrir Habla Pe (Muro Social)"
            )), e -> {
            host.tapSound(p);
            if (e.isRightClick()) {
                host.openHablaPe(p, "Todo");
            } else {
                host.openContactos(p);
            }
        });

        var clanInfoOpt = plugin.teams() != null ? plugin.teams().getClanInfo(p) : java.util.Optional.<com.elfr8d.chichatuminecraft.util.TeamBridge.ClanInfo>empty();
        int clanInvites = (clanInfoOpt.isEmpty() && plugin.teams() != null)
            ? plugin.teams().getPendingInvitesFor(p.getUniqueId()).size() : 0;
        String clanStatus = PhoneLayoutSpec.formatClanesStatus(
            clanInfoOpt.map(com.elfr8d.chichatuminecraft.util.TeamBridge.ClanInfo::name).orElse("Sin clan"),
            clanInfoOpt.map(i -> i.members().size()).orElse(0),
            clanInfoOpt.map(com.elfr8d.chichatuminecraft.util.TeamBridge.ClanInfo::memberLimit).orElse(0),
            clanInvites
        );
        gui.set(PhoneLayoutSpec.SLOT_APP_CLANES, ItemUtil.buildGuiIcon(null, Material.SHIELD,
            "<#38BDF8><bold>Clanes</bold>" + (clanInvites > 0 ? " <#4ADE80>(" + clanInvites + ")" : ""),
            PhoneLayoutSpec.buildAppLore(
                clanStatus,
                "Gestión visual de clan, alianzas y /clan",
                "Abrir App de Clanes",
                "Abrir Parcelas (/parcelas)"
            )), e -> {
            host.tapSound(p);
            if (e.isRightClick()) {
                plugin.gui().openParcelas(p);
            } else {
                host.openClanes(p);
            }
        });

        // ==================== BLOQUE VIAJES & MAPA (FILA 1 DER) ====================
        int wpCount = plugin.db().getWaypoints(p.getUniqueId(), "Todo").size();
        gui.set(PhoneLayoutSpec.SLOT_APP_UBICATEPE, ItemUtil.buildGuiIcon("ctm:app_ubicatepe", Material.FILLED_MAP,
            "<#FACC15><bold>Ubícate P</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#38BDF8>📍 " + wpCount + " checkpoint(s) guardado(s)",
                "Checkpoints personalizados y GPS en vivo",
                "Abrir Ubícate P",
                null
            )), e -> {
            host.tapSound(p);
            host.openUbicatepe(p, "Todo");
        });

        gui.set(PhoneLayoutSpec.SLOT_APP_ENDERDRIVE, ItemUtil.buildGuiIcon("ctm:app_enderdrive", Material.ENDER_PEARL,
            "<#4ADE80><bold>Ender Drive</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#94A3B8>TP a Warps, TP Social y TP Inverso",
                "Warmup 5s quieto · Anti-PvP",
                "Warps del servidor",
                "Jugadores conectados (TPA)"
            )), e -> {
            host.tapSound(p);
            host.openEnderDrive(p, e.isRightClick());
        });

        // ==================== BLOQUE ECONOMÍA & AZAR (FILA 2) ====================
        int privateOffers = countPendingPrivateOffers(plugin, p);
        gui.set(PhoneLayoutSpec.SLOT_APP_MERCADO, ItemUtil.buildGuiIcon("ctm:icon_subastas", Material.CHEST,
            PhoneLayoutSpec.formatMercadoTitle(privateOffers),
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatMercadoStatus(privateOffers),
                "Mercado entre jugadores y ofertas privadas",
                "Abrir Mercado P2P",
                "Mis ventas y órdenes"
            )), e -> {
            host.tapSound(p);
            if (plugin.marketGui() == null) return;
            if (e.isRightClick()) {
                plugin.marketGui().openMySales(p);
            } else {
                plugin.marketGui().openMarket(p, null, 0, null);
            }
        });

        int farmerLevel = plugin.jobs().getJobLevel(p.getUniqueId(), BotanyService.FARMER_JOB_ID);
        var botanyEco = plugin.economyConfig();
        int minLabLevel = botanyEco != null ? botanyEco.botanyMinLevelForLab() : 1;
        boolean hasFarmer = BotanyService.hasLabAccess(farmerLevel, minLabLevel);
        int activeGeneticCrops = plugin.botanyRepo() != null ? plugin.botanyRepo().countActiveGeneticCrops(p.getUniqueId()) : 0;
        int maxGeneticCrops = botanyEco != null
            ? BotanyGeneticsMath.maxActiveCropsForFarmerLevel(
                farmerLevel, botanyEco.botanySlotsBase(), botanyEco.botanySlotsPerLevel(), botanyEco.botanyMaxActiveCropsCap()
            )
            : BotanyGeneticsMath.maxActiveCropsForFarmerLevel(farmerLevel);
        gui.set(PhoneLayoutSpec.SLOT_APP_BOTANY, ItemUtil.buildGuiIcon("ctm:app_botany", Material.FERN,
            "<#4ADE80><bold>Laboratorio Genético</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatBotanyStatus(hasFarmer, farmerLevel, activeGeneticCrops, maxGeneticCrops),
                "Cirugía y cruce genético de cepas",
                hasFarmer ? "Abrir Laboratorio Genético" : "Desbloquear Agricultor (/jobs)",
                null
            )), e -> {
            host.tapSound(p);
            if (!hasFarmer) {
                p.sendMessage(TextUtil.msg("<#F87171>🔒 Necesitas el oficio <#FACC15>Agricultor Nv." + minLabLevel
                    + " <#F87171>para usar el Laboratorio Genético."));
                plugin.gui().openJobs(p);
            } else {
                host.openBotanyLab(p);
            }
        });

        gui.set(PhoneLayoutSpec.SLOT_APP_TIENDA, ItemUtil.buildGuiIcon("ctm:icon_tienda", Material.EMERALD,
            "<#FACC15><bold>Tienda Chicha</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#4ADE80>● Catálogo oficial disponible",
                "Decorativos 3D, Construcción y /vender",
                "Abrir Tienda Chicha",
                "Vender ítems (/vender)"
            )), e -> {
            host.tapSound(p);
            plugin.gui().openTienda(p, e.isRightClick() ? 2 : 0, 0);
        });

        mountRouletteApp(gui, p);

        // ==================== BLOQUE PROGRESIÓN RPG (FILA 3) ====================
        String activeJobSummary = resolveActiveJobSummary(plugin, p);
        gui.set(PhoneLayoutSpec.SLOT_APP_JOBS, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.IRON_PICKAXE,
            "<#4ADE80><bold>Jobs, Herrero & Hechicero</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#FACC15>⚒ " + activeJobSummary,
                "Topes combinados: " + TextUtil.formatSoles(plugin.jobs().getPersonalDailyCap(p.getUniqueId())) + " (+200 S//nv.)",
                "Abrir Oficios (/jobs)",
                "Abrir Hechicero (/hechizo)"
            )), e -> {
            host.tapSound(p);
            if (e.isRightClick()) {
                plugin.gui().openSorcererJob(p);
            } else {
                plugin.gui().openJobs(p);
            }
        });

        boolean hasPass = prof.rankLevel() >= 5 || plugin.currentDayKey().equals(prof.miningPassDay());
        String resetCd = plugin.rinconadaReset() != null ? plugin.rinconadaReset().getCountdownTo6Am() : "-";
        gui.set(PhoneLayoutSpec.SLOT_APP_BOSSES, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.NETHER_STAR,
            "<#F87171><bold>La Rinconada y Jefes</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatBossesStatus(hasPass, resetCd),
                "Radar de Jefes (3h CD) y Pase Minero",
                "Abrir La Rinconada (/boss)",
                null
            )), e -> {
            host.tapSound(p);
            plugin.gui().openBosses(p);
        });

        int blacksmithLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        boolean hasBlacksmith = blacksmithLevel > 0;
        gui.set(PhoneLayoutSpec.SLOT_APP_FORJA, ItemUtil.buildGuiIcon(null, Material.ANVIL,
            "<#FB923C><bold>Forja & Recetas</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatForjaStatus(hasBlacksmith, blacksmithLevel),
                "Equipo RPG T1–T3, reforja y catálogo",
                hasBlacksmith ? "Abrir Estación de Forja (/forja)" : "Ver Catálogo Público (/recetas)",
                hasBlacksmith ? "Ver Catálogo Público (/recetas)" : null
            )), e -> {
            host.tapSound(p);
            if (plugin.forgeGui() == null) return;
            switch (PhoneLayoutSpec.resolveForjaRoute(hasBlacksmith, e.isRightClick())) {
                case PUBLIC_RECIPES -> plugin.forgeGui().openRecipeViewer(p, null, null, 0);
                case FORGE_STATION -> plugin.forgeGui().openForgeHome(p);
            }
        });

        int activeClaims = plugin.claims().getPlayerClaims(p.getUniqueId()).size();
        int maxClaims = ClaimManager.maxClaimsForRank(prof.rankLevel());
        gui.set(PhoneLayoutSpec.SLOT_APP_PARCELAS, ItemUtil.buildGuiIcon("ctm:icon_parcelas", Material.LODESTONE,
            "<#38BDF8><bold>Parcelas y Clanes</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatParcelasStatus(activeClaims, maxClaims),
                "Protección 10×10 / 25×25 / 50×50 + bordes 3D",
                "Abrir Parcelas (/parcelas)",
                null
            )), e -> {
            host.tapSound(p);
            plugin.gui().openParcelas(p);
        });

        String curHat = resolveHatDisplayName(plugin.cosmetics().getEquippedHat(p.getUniqueId()));
        String curAura = resolveAuraDisplayName(plugin.cosmetics().getEquippedAura(p.getUniqueId()));
        boolean hideOthers = plugin.cosmetics().isThirdPartyParticlesHidden(p.getUniqueId());
        gui.set(PhoneLayoutSpec.SLOT_APP_COSMETICOS, ItemUtil.buildGuiIcon("ctm:hat_chullo", Material.LEATHER_HELMET,
            "<#F472B6><bold>Cosméticos</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatCosmeticosStatus(curHat, curAura, hideOthers),
                "Sombreros 3D y auras de partículas",
                "Abrir catálogo de Cosméticos",
                "Alternar partículas de terceros"
            )), e -> {
            host.tapSound(p);
            switch (PhoneLayoutSpec.resolveCosmeticosHomeRoute(e.isRightClick())) {
                case TOGGLE_THIRD_PARTY_PARTICLES -> {
                    plugin.cosmetics().toggleThirdPartyParticles(p);
                    open(p);
                }
                case OPEN_WARDROBE -> host.openCosmeticos(p);
            }
        });

        // ==================== BLOQUE UTILIDADES & AJUSTES (FILA 4) ====================
        boolean canCraft = plugin.ranks().hasPortableWorkbenchAccess(p);
        String craftRankName = plugin.ranks().getTier(RankManager.CRAFTING_TABLE_MIN_RANK).nameForBranch(prof.rankBranch());
        gui.set(PhoneLayoutSpec.SLOT_APP_MESA_CRAFTEO, ItemUtil.buildGuiIcon(null, Material.CRAFTING_TABLE,
            canCraft ? "<#FACC15><bold>Mesa de Crafteo Portátil</bold>" : "<#94A3B8><bold>Mesa de Crafteo Portátil</bold> <#F87171>🔒",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatWorkbenchStatus(canCraft, RankManager.CRAFTING_TABLE_MIN_RANK, craftRankName),
                "Mesa de trabajo 3×3 desde tu celular",
                canCraft ? "Abrir Mesa Portátil" : "Requiere Rango Nv. " + RankManager.CRAFTING_TABLE_MIN_RANK,
                canCraft ? null : "Ver Rangos (/rangos)"
            )), e -> {
            host.tapSound(p);
            switch (PhoneLayoutSpec.resolveWorkbenchRoute(canCraft, e.isRightClick())) {
                case OPEN_RANKS_PROMPT -> plugin.gui().openRangos(p);
                case OPEN_WORKBENCH, DENY_LOCKED -> plugin.phone().openPortableCraftingTable(p);
            }
        });

        var eco = plugin.economyConfig();
        double ecFee = eco.enderChestFee();
        int ecFreeRank = eco.enderChestFreeRank();
        boolean ecFree = prof.rankLevel() >= ecFreeRank;
        gui.set(PhoneLayoutSpec.SLOT_APP_COFRE_ENDER, ItemUtil.buildGuiIcon("ctm:app_cofreender", Material.ENDER_EYE,
            "<#A855F7><bold>Cofre de Ender</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatEnderChestStatus(ecFree, prof.rankLevel(), ecFee, ecFreeRank),
                "Abre tu Ender Chest desde cualquier lugar",
                "Abrir Cofre de Ender",
                null
            )), e -> {
            host.tapSound(p);
            plugin.phone().openRemoteEnderChest(p);
        });

        gui.set(PhoneLayoutSpec.SLOT_APP_AJUSTES, ItemUtil.buildGuiIcon("ctm:app_ajustes", Material.COMPARATOR,
            "<#8ED5FF><bold>Ajustes & Extras</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#FACC15>Fondo: " + plugin.phone().getWallpaperDisplayName(theme),
                "Fondos, HUD, Cuadros, Monturas y Vista",
                "Abrir Ajustes",
                null
            )), e -> {
            host.tapSound(p);
            host.openAjustes(p);
        });

        gui.set(PhoneLayoutSpec.SLOT_APP_WIKI, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.BOOK,
            "<#38BDF8><bold>Guía Web & Wiki</bold>",
            PhoneLayoutSpec.buildAppLore(
                "<#4ADE80>● Guía interactiva + 9 capítulos",
                "Enciclopedia de mobs, armas, forja y más",
                "Abrir Guía Web Interactiva (/guia)",
                "Abrir Wiki del Celular (in-game)"
            )), e -> {
            host.tapSound(p);
            if (e.isRightClick() || plugin.webGuide() == null) {
                host.openWikiIndex(p);
            } else {
                p.closeInventory();
                plugin.webGuide().openPlayerGuide(p);
            }
        });

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.HOME);
    }

    private void mountProfileHeader(PhoneGuiManager.PhoneHolder gui, Player p,
                                    DatabaseManager.PlayerProfile prof, String rank, String soles) {
        ChichaTuMinecraftCore plugin = host.plugin();
        int ticks = p.getStatistic(Statistic.PLAY_ONE_MINUTE);
        String hours = PhoneLayoutSpec.formatPlaytimeHours(ticks);
        boolean amulet = BossSpawnManager.hasActiveAntiBossAmulet(p);
        String protStatus = PhoneLayoutSpec.formatProtectionStatus(ticks, amulet, BossSpawnManager.MIN_PLAYTIME_TICKS_FOR_BOSS);
        String activeJob = resolveActiveJobSummary(plugin, p);

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        if (sm != null) {
            sm.setOwningPlayer(p);
            sm.displayName(TextUtil.mm("<!i><#F8FAFC><bold>" + p.getName() + "</bold> <#FACC15>· " + rank));
            sm.lore(TextUtil.lore(
                "<#CBD5E1>Rango: <#FACC15>" + rank + " <#94A3B8>(" + prof.rankBranch() + ")",
                "<#CBD5E1>Saldo: <#4ADE80>" + soles,
                "<#CBD5E1>Tiempo jugado: <#38BDF8>" + hours,
                protStatus,
                "<#CBD5E1>Oficio: <#FACC15>" + activeJob,
                "<#4ADE80>▸ Clic Izq.: Ver Rangos Nobiliarios"
            ));
            head.setItemMeta(sm);
        }
        gui.set(PhoneLayoutSpec.SLOT_TOP_PROFILE, head, e -> {
            host.tapSound(p);
            plugin.gui().openRangos(p);
        });
    }

    private void mountRouletteApp(PhoneGuiManager.PhoneHolder gui, Player p) {
        ChichaTuMinecraftCore plugin = host.plugin();
        boolean live = plugin.rouletteGui() != null && plugin.rouletteGui().isSpinActive();
        boolean bettingOpen = plugin.roulette() != null
            && RouletteLogic.phaseAt(plugin.roulette().nowLima()) == RouletteLogic.SchedulePhase.OPEN;
        double pot = plugin.roulette() != null
            ? plugin.roulette().getTodayRound().map(DatabaseManager.RouletteRoundRecord::totalPot).orElse(0.0)
            : 0.0;

        gui.set(PhoneLayoutSpec.SLOT_APP_RULETA, ItemUtil.buildGuiIcon(null, live ? Material.NETHER_STAR : Material.SUNFLOWER,
            live ? "<#4ADE80><bold>Ruleta / Pozo (EN VIVO)</bold>" : "<#FACC15><bold>Ruleta / Pozo</bold>",
            PhoneLayoutSpec.buildAppLore(
                PhoneLayoutSpec.formatRouletteStatus(live, bettingOpen, pot),
                "Sorteo diario 22:00 PET · Pozo 95% + Premio Base",
                live ? "Ver giro en vivo" : "Abrir Ruleta (/ruleta)",
                null
            )), e -> {
            host.tapSound(p);
            if (plugin.rouletteGui() != null) {
                plugin.rouletteGui().openRouletteMenu(p);
            }
        });
    }

    private static int countPendingPrivateOffers(ChichaTuMinecraftCore plugin, Player p) {
        if (plugin.market() == null) return 0;
        var visible = plugin.market().listVisibleSellOrders(p.getUniqueId(), null, null);
        int count = 0;
        for (var order : visible) {
            if (MarketManager.isPrivateOfferForViewer(p.getUniqueId(), order.targetUuid())) {
                count++;
            }
        }
        return count;
    }

    private static String resolveHatDisplayName(String hatId) {
        if (hatId == null || hatId.isBlank()) return "";
        return CosmeticManager.HATS.stream()
            .filter(h -> h.id().equals(hatId))
            .findFirst()
            .map(h -> PhoneLayoutSpec.stripMiniMessageTags(h.displayName()))
            .orElse(hatId);
    }

    private static String resolveAuraDisplayName(String auraId) {
        if (auraId == null || auraId.isBlank()) return "";
        return CosmeticManager.AURAS.stream()
            .filter(a -> a.id().equals(auraId))
            .findFirst()
            .map(a -> PhoneLayoutSpec.stripMiniMessageTags(a.displayName()))
            .orElse(auraId);
    }

    private static String resolveActiveJobSummary(ChichaTuMinecraftCore plugin, Player p) {
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        if (jobs == null || jobs.isEmpty()) return "Sin oficio activo";
        return jobs.values().stream()
            .filter(j -> j.level() > 0)
            .max(Comparator.comparingInt(DatabaseManager.JobData::level))
            .map(j -> plugin.jobs().getJobs().stream()
                .filter(def -> def.id().equals(j.jobId()))
                .findFirst()
                .map(def -> def.displayName() + " Nv." + j.level())
                .orElse(j.jobId() + " Nv." + j.level()))
            .orElse("Sin oficio activo");
    }
}
