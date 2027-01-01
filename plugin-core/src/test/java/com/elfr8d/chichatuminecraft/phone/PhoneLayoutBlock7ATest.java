package com.elfr8d.chichatuminecraft.phone;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Block 7A unit tests for the modular smartphone layout, action-slot parity,
 * 5-column sub-views, navigation history, dynamic routing, packet-mask helpers,
 * live status formatters, and PhoneGuiManager modularization.
 */
class PhoneLayoutBlock7ATest {

    @Test
    void homeAndDockSlotsHaveNoCollisionsAndStayInsideNarrowScreen() {
        List<Integer> all = PhoneLayoutSpec.allHomeOccupiedSlots();
        Set<Integer> unique = new HashSet<>(all);

        assertEquals(all.size(), unique.size(), "Home + Dock slots must not collide");
        assertEquals(3, PhoneLayoutSpec.homeTopBarSlots().size(), "Top bar must have 3 slots");
        assertEquals(17, PhoneLayoutSpec.homeMainAppSlots().size(), "Home must have 17 main apps");
        assertEquals(3, PhoneLayoutSpec.dockSlots().size(), "Dock must have 3 slots");
        assertEquals(24, all.size(), "Home must expose 3 top bar + 17 apps + Ajustes + 3 dock slots");
        assertEquals(13, PhoneLayoutSpec.SLOT_APP_CLANES);
        assertEquals(21, PhoneLayoutSpec.SLOT_APP_BOTANY);

        for (int slot : all) {
            assertTrue(slot >= 0 && slot < PhoneLayoutSpec.INVENTORY_SIZE,
                "Slot " + slot + " must be within 54-slot inventory");
            assertTrue(PhoneLayoutSpec.isNarrowScreenSlot(slot),
                "Slot " + slot + " must be inside 5-column narrow screen (cols 2..6)");
        }
    }

    @Test
    void homeActionMappingCoversAllSlotsAndActionsBijectively() {
        Map<Integer, PhoneLayoutSpec.HomeAction> bySlot = PhoneLayoutSpec.homeActionBySlot();
        assertEquals(PhoneLayoutSpec.HomeAction.values().length, bySlot.size(),
            "Every HomeAction enum value must be mapped to a distinct slot");

        for (PhoneLayoutSpec.HomeAction action : PhoneLayoutSpec.HomeAction.values()) {
            int slot = PhoneLayoutSpec.slotForHomeAction(action);
            assertEquals(Optional.of(action), PhoneLayoutSpec.resolveHomeAction(slot));
            assertTrue(PhoneLayoutSpec.allHomeOccupiedSlots().contains(slot),
                "Mapped slot " + slot + " must be in allHomeOccupiedSlots");
        }

        for (int slot = 0; slot < PhoneLayoutSpec.INVENTORY_SIZE; slot++) {
            boolean expectedPresent = PhoneLayoutSpec.allHomeOccupiedSlots().contains(slot);
            assertEquals(expectedPresent, PhoneLayoutSpec.resolveHomeAction(slot).isPresent(),
                "Slot " + slot + " action presence must match occupied slots");
        }
        assertTrue(PhoneLayoutSpec.resolveHomeAction(-1).isEmpty());
        assertTrue(PhoneLayoutSpec.resolveHomeAction(99).isEmpty());
    }

    @Test
    void allPhoneScreensStayInsideNarrowColumnsAndMountPersistentDock() {
        for (PhoneLayoutSpec.PhoneScreen screen : PhoneLayoutSpec.PhoneScreen.values()) {
            List<Integer> slots = PhoneLayoutSpec.occupiedSlotsForScreen(screen);
            assertFalse(slots.isEmpty(), screen + " must declare occupied slots");

            Set<Integer> unique = new HashSet<>(slots);
            assertEquals(slots.size(), unique.size(), screen + " has duplicate slots");

            for (int slot : slots) {
                assertTrue(slot >= 0 && slot < PhoneLayoutSpec.INVENTORY_SIZE,
                    screen + " slot " + slot + " out of 54-slot bounds");
                assertTrue(PhoneLayoutSpec.isNarrowScreenSlot(slot),
                    screen + " slot " + slot + " escapes narrow 5-column screen (cols 2..6)");
            }

            assertTrue(slots.containsAll(PhoneLayoutSpec.dockSlots()),
                screen + " must mount persistent Dock (47, 49, 51)");
        }

        assertEquals(5, PhoneLayoutSpec.COSMETICOS_HAT_SLOTS.length);
        assertEquals(13, PhoneLayoutSpec.COSMETICOS_AURA_SLOTS.length);
    }

    @Test
    void homeIconsAreAllDistinctByFallbackAndCustomId() {
        List<String> icons = PhoneLayoutSpec.homeDistinctIconKeys();
        Set<String> uniqueFallbacks = new HashSet<>(icons);
        assertEquals(PhoneLayoutSpec.HomeAction.values().length, icons.size());
        assertEquals(icons.size(), uniqueFallbacks.size(), "Home screen fallback icons must not repeat");

        List<String> customIds = PhoneLayoutSpec.homeIconSpecs().values().stream()
            .map(PhoneLayoutSpec.HomeIconSpec::customId)
            .filter(id -> id != null && !id.isBlank())
            .toList();
        assertEquals(customIds.size(), new HashSet<>(customIds).size(),
            "Home screen CraftEngine custom icon IDs must not repeat");
    }

    @Test
    void navigationHistorySupportsNestedPathsAndEdgeCases() {
        PhoneLayoutSpec.NavHistory nav = new PhoneLayoutSpec.NavHistory();
        UUID player = UUID.randomUUID();

        // Empty stack & null guards
        assertFalse(nav.canGoBack(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.peek(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.popBack(player));
        nav.push(null, PhoneLayoutSpec.PhoneScreen.AJUSTES);
        nav.push(player, null);
        assertFalse(nav.canGoBack(null));
        assertEquals(0, nav.depth(null));

        // Direct entry into a sub-screen (e.g. /cosmeticos) anchors HOME underneath
        nav.push(player, PhoneLayoutSpec.PhoneScreen.COSMETICOS);
        assertTrue(nav.canGoBack(player));
        assertEquals(2, nav.depth(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.popBack(player));
        assertFalse(nav.canGoBack(player));

        // Nested flow: HOME -> CONTACTOS -> WHASACRAFT
        nav.goHome(player);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.CONTACTOS);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.WHASACRAFT);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.WHASACRAFT); // duplicate refresh
        assertEquals(3, nav.depth(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.CONTACTOS, nav.popBack(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.popBack(player));

        // Nested flow: HOME -> CONTACTOS -> HABLA_PE
        nav.push(player, PhoneLayoutSpec.PhoneScreen.CONTACTOS);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.HABLA_PE);
        assertEquals(PhoneLayoutSpec.PhoneScreen.CONTACTOS, nav.popBack(player));
        nav.clear(player);
        assertEquals(0, nav.depth(player));
        assertFalse(nav.canGoBack(player));

        // Nested flow: HOME -> AJUSTES -> COSMETICOS and depth cap preserving HOME
        nav.goHome(player);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.AJUSTES);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.COSMETICOS);
        assertEquals(3, nav.depth(player));

        PhoneLayoutSpec.PhoneScreen[] cycle = {
            PhoneLayoutSpec.PhoneScreen.WHASACRAFT,
            PhoneLayoutSpec.PhoneScreen.CONTACTOS,
            PhoneLayoutSpec.PhoneScreen.HABLA_PE,
            PhoneLayoutSpec.PhoneScreen.UBICATEPE,
            PhoneLayoutSpec.PhoneScreen.ENDER_DRIVE,
            PhoneLayoutSpec.PhoneScreen.CREPY_BANK,
            PhoneLayoutSpec.PhoneScreen.CUADROS,
            PhoneLayoutSpec.PhoneScreen.MONTURAS,
            PhoneLayoutSpec.PhoneScreen.AJUSTES,
            PhoneLayoutSpec.PhoneScreen.COSMETICOS
        };
        for (int i = 0; i < 30; i++) {
            nav.push(player, cycle[i % cycle.length]);
        }
        assertTrue(nav.depth(player) <= PhoneLayoutSpec.NavHistory.MAX_HISTORY_DEPTH);
        while (nav.canGoBack(player)) {
            nav.popBack(player);
        }
        assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.peek(player));
    }

    @Test
    void dynamicRoutingAndStatusFormattersCoverAllStates() {
        // Mesa de Crafteo (Rank 2 gate + right click /rangos shortcut)
        assertEquals(PhoneLayoutSpec.WorkbenchRoute.OPEN_WORKBENCH,
            PhoneLayoutSpec.resolveWorkbenchRoute(true, false));
        assertEquals(PhoneLayoutSpec.WorkbenchRoute.OPEN_WORKBENCH,
            PhoneLayoutSpec.resolveWorkbenchRoute(true, true));
        assertEquals(PhoneLayoutSpec.WorkbenchRoute.DENY_LOCKED,
            PhoneLayoutSpec.resolveWorkbenchRoute(false, false));
        assertEquals(PhoneLayoutSpec.WorkbenchRoute.OPEN_RANKS_PROMPT,
            PhoneLayoutSpec.resolveWorkbenchRoute(false, true));

        String wbLocked = PhoneLayoutSpec.formatWorkbenchStatus(false, 2, "Poblador");
        assertTrue(wbLocked.contains("Requiere Rango Nv. 2"));
        assertTrue(wbLocked.contains("Poblador"));
        assertTrue(PhoneLayoutSpec.formatWorkbenchStatus(true, 2, "Poblador").contains("Desbloqueado"));

        // Forja & Recetas (/forja vs /recetas)
        assertEquals(PhoneLayoutSpec.ForjaRoute.PUBLIC_RECIPES,
            PhoneLayoutSpec.resolveForjaRoute(false, false));
        assertEquals(PhoneLayoutSpec.ForjaRoute.PUBLIC_RECIPES,
            PhoneLayoutSpec.resolveForjaRoute(false, true));
        assertEquals(PhoneLayoutSpec.ForjaRoute.FORGE_STATION,
            PhoneLayoutSpec.resolveForjaRoute(true, false));
        assertEquals(PhoneLayoutSpec.ForjaRoute.PUBLIC_RECIPES,
            PhoneLayoutSpec.resolveForjaRoute(true, true));
        assertTrue(PhoneLayoutSpec.formatForjaStatus(false, 0).contains("/recetas"));
        assertTrue(PhoneLayoutSpec.formatForjaStatus(true, 4).contains("Herrero Nv.4"));

        // Mercado P2P (0, 1, >1 offers)
        assertFalse(PhoneLayoutSpec.formatMercadoTitle(0).contains("oferta"));
        assertTrue(PhoneLayoutSpec.formatMercadoTitle(1).contains("1 oferta)"));
        assertTrue(PhoneLayoutSpec.formatMercadoTitle(3).contains("3 ofertas)"));
        assertTrue(PhoneLayoutSpec.formatMercadoStatus(3).contains("3 oferta(s) privada(s) pendiente(s)"));
        assertTrue(PhoneLayoutSpec.formatMercadoStatus(0).contains("Compra, vende"));

        // Whasacraft (live session + right click quick exit)
        assertEquals(PhoneLayoutSpec.WhasacraftHomeRoute.OPEN_APP,
            PhoneLayoutSpec.resolveWhasacraftHomeRoute(false, false));
        assertEquals(PhoneLayoutSpec.WhasacraftHomeRoute.OPEN_APP,
            PhoneLayoutSpec.resolveWhasacraftHomeRoute(false, true));
        assertEquals(PhoneLayoutSpec.WhasacraftHomeRoute.OPEN_APP,
            PhoneLayoutSpec.resolveWhasacraftHomeRoute(true, false));
        assertEquals(PhoneLayoutSpec.WhasacraftHomeRoute.EXIT_LIVE_SESSION,
            PhoneLayoutSpec.resolveWhasacraftHomeRoute(true, true));
        assertTrue(PhoneLayoutSpec.formatWhasacraftTitle(2, true).contains("[EN VIVO]"));
        assertTrue(PhoneLayoutSpec.formatWhasacraftTitle(2, true).contains("(2)"));
        assertTrue(PhoneLayoutSpec.formatWhasacraftStatus(true, "Pepito", 2).contains("Pepito"));
        assertTrue(PhoneLayoutSpec.formatWhasacraftStatus(true, "", 0).contains("jugador"));
        assertTrue(PhoneLayoutSpec.formatWhasacraftStatus(false, "", 4).contains("4 mensaje(s) sin leer"));

        // Cosméticos (home routing + status + MiniMessage stripping)
        assertEquals(PhoneLayoutSpec.CosmeticosHomeRoute.OPEN_WARDROBE,
            PhoneLayoutSpec.resolveCosmeticosHomeRoute(false));
        assertEquals(PhoneLayoutSpec.CosmeticosHomeRoute.TOGGLE_THIRD_PARTY_PARTICLES,
            PhoneLayoutSpec.resolveCosmeticosHomeRoute(true));
        assertEquals("Chullo Andino 3D",
            PhoneLayoutSpec.stripMiniMessageTags("<#F87171>Chullo Andino 3D"));
        String cosEmpty = PhoneLayoutSpec.formatCosmeticosStatus("", null, false);
        assertTrue(cosEmpty.contains("Sin cosmético equipado"));
        assertTrue(cosEmpty.contains("VISIBLES"));
        String cosFull = PhoneLayoutSpec.formatCosmeticosStatus("Chullo Andino 3D", "Alas de Fuego", true);
        assertTrue(cosFull.contains("Chullo Andino 3D / Alas de Fuego"));
        assertTrue(cosFull.contains("OCULTAS"));

        // Ruleta & Protección & Soles
        String rouletteOpen = PhoneLayoutSpec.formatRouletteStatus(false, true, 12500.0);
        assertTrue(rouletteOpen.contains("ABIERTO"));
        assertTrue(rouletteOpen.contains("CIERRE 21:30"));
        assertTrue(rouletteOpen.contains("12,500 S/"));

        String rouletteClosed = PhoneLayoutSpec.formatRouletteStatus(false, false, 5000.0);
        assertTrue(rouletteClosed.contains("CIERRE 21:30"));
        assertTrue(rouletteClosed.contains("5,000 S/"));

        String protNewbie = PhoneLayoutSpec.formatProtectionStatus(20 * 3600, false, 4 * 20 * 3600);
        assertTrue(protNewbie.contains("Protección 4h"));
        String protAmulet = PhoneLayoutSpec.formatProtectionStatus(5 * 20 * 3600, true, 4 * 20 * 3600);
        assertTrue(protAmulet.contains("Amuleto Anti-Boss"));

        // Restored Home apps: Cofre de Ender, Parcelas y Clanes, La Rinconada y Jefes
        String ecFree = PhoneLayoutSpec.formatEnderChestStatus(true, 4, 250.0, 4);
        assertTrue(ecFree.contains("GRATIS"));
        assertTrue(ecFree.contains("N4+"));
        String ecPaid = PhoneLayoutSpec.formatEnderChestStatus(false, 2, 250.0, 4);
        assertTrue(ecPaid.contains("250 S/"));
        assertTrue(ecPaid.contains("N4"));

        assertTrue(PhoneLayoutSpec.formatParcelasStatus(2, 5).contains("2/5"));
        assertTrue(PhoneLayoutSpec.formatClanesStatus("LosIncas", 4, 10, 0).contains("LosIncas"));
        assertTrue(PhoneLayoutSpec.formatClanesStatus("LosIncas", 4, 10, 0).contains("4/10"));
        assertTrue(PhoneLayoutSpec.formatClanesStatus("Sin clan", 0, 0, 2).contains("2 invitación"));
        assertTrue(PhoneLayoutSpec.formatClanesStatus(null, 0, 0, 0).contains("Sin clan"));
        assertTrue(PhoneLayoutSpec.formatBotanyStatus(false, 0, 0, 0).contains("Requiere Oficio Agricultor"));
        String botanyActive = PhoneLayoutSpec.formatBotanyStatus(true, 3, 2, 3);
        assertTrue(botanyActive.contains("Agricultor Nv.3"));
        assertTrue(botanyActive.contains("2/3"));

        String bossActive = PhoneLayoutSpec.formatBossesStatus(true, "02h 15m");
        assertTrue(bossActive.contains("Pase Minero activo"));
        assertTrue(bossActive.contains("02h 15m"));
        String bossNoPass = PhoneLayoutSpec.formatBossesStatus(false, "");
        assertTrue(bossNoPass.contains("Sin Pase Minero"));
        assertTrue(bossNoPass.contains("-"));

        List<String> lore = PhoneLayoutSpec.buildAppLore(
            "<#4ADE80>● Activo", "Descripción", "Abrir", "Alternar");
        assertEquals(4, lore.size());
        assertTrue(lore.get(2).contains("Clic Izq.: Abrir"));
        assertTrue(lore.get(3).contains("Clic Der.: Alternar"));
    }

    @Test
    void packetMaskCloseHelpersPreserveNarrowTransitions() {
        // Narrow -> Narrow (Reason.OPEN_NEW): keep pending marker and skip premature inventory resync
        assertFalse(PhoneLayoutSpec.shouldClearPendingOnClose(true));
        assertFalse(PhoneLayoutSpec.shouldResyncInventoryAfterClose(true, true));

        // Narrow -> Closed (ESC / Close button): clear pending marker and resync online player
        assertTrue(PhoneLayoutSpec.shouldClearPendingOnClose(false));
        assertTrue(PhoneLayoutSpec.shouldResyncInventoryAfterClose(true, false));

        // Offline player never resyncs
        assertFalse(PhoneLayoutSpec.shouldResyncInventoryAfterClose(false, false));
    }

    @Test
    void phoneGuiManagerIsModularizedUnder400Lines() throws Exception {
        Path phoneDir = Path.of("src/main/java/com/elfr8d/chichatuminecraft/phone");
        if (!Files.exists(phoneDir)) {
            phoneDir = Path.of("plugin-core/src/main/java/com/elfr8d/chichatuminecraft/phone");
        }
        Path guiManager = phoneDir.resolve("PhoneGuiManager.java");
        assertTrue(Files.exists(guiManager), "PhoneGuiManager.java must exist");

        long lines = Files.readAllLines(guiManager).size();
        assertTrue(lines < 400, "PhoneGuiManager.java must be < 400 lines, was " + lines);

        assertTrue(Files.exists(phoneDir.resolve("PhoneLayoutSpec.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneHomeView.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneSocialView.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneTravelView.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneEconomyRpgView.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneWikiView.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneTinkaView.java")));
        assertTrue(Files.exists(phoneDir.resolve("PhoneClanView.java")));
    }

    @Test
    void tinkaSubScreenNavigatesFromCrepyBankAndBack() {
        PhoneLayoutSpec.NavHistory nav = new PhoneLayoutSpec.NavHistory();
        UUID player = UUID.randomUUID();
        nav.goHome(player);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.CREPY_BANK);
        nav.push(player, PhoneLayoutSpec.PhoneScreen.TINKA);
        assertEquals(3, nav.depth(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.CREPY_BANK, nav.popBack(player));
        assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.popBack(player));
    }

    @Test
    void wikiIndexAndTopicsRespectNarrowLayoutAndNavHistory() {
        PhoneLayoutSpec.WikiTopic[] topics = PhoneLayoutSpec.WikiTopic.values();
        assertEquals(10, topics.length, "Wiki must have 10 chapters");
        assertEquals(10, PhoneLayoutSpec.WIKI_INDEX_TOPIC_SLOTS.length, "Wiki index must expose 10 topic slots");
        assertEquals(30, PhoneLayoutSpec.WIKI_INDEX_TOPIC_SLOTS[9]);
        assertTrue(PhoneLayoutSpec.isNarrowScreenSlot(30), "Wiki 10th topic slot 30 must be inside cols 2..6");

        Set<PhoneLayoutSpec.PhoneScreen> seenScreens = new HashSet<>();
        PhoneLayoutSpec.NavHistory nav = new PhoneLayoutSpec.NavHistory();
        UUID player = UUID.randomUUID();

        for (PhoneLayoutSpec.WikiTopic topic : topics) {
            assertNotNull(topic.screen());
            assertNotEquals(PhoneLayoutSpec.PhoneScreen.HOME, topic.screen());
            assertNotEquals(PhoneLayoutSpec.PhoneScreen.WIKI_INDEX, topic.screen());
            assertTrue(seenScreens.add(topic.screen()), "Duplicate Wiki screen: " + topic.screen());
            assertFalse(topic.title().isBlank());
            assertFalse(topic.subtitle().isBlank());

            nav.goHome(player);
            nav.push(player, PhoneLayoutSpec.PhoneScreen.WIKI_INDEX);
            nav.push(player, topic.screen());
            assertEquals(3, nav.depth(player));
            assertEquals(PhoneLayoutSpec.PhoneScreen.WIKI_INDEX, nav.popBack(player),
                "Back from " + topic.screen() + " must return to WIKI_INDEX");
            assertEquals(PhoneLayoutSpec.PhoneScreen.HOME, nav.popBack(player),
                "Back from WIKI_INDEX must return to HOME");
        }
    }
}
