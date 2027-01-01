package com.elfr8d.chichatuminecraft.phone;

import java.text.NumberFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Pure layout, slot-mapping, navigation-history, and live-status formatting spec
 * for the 54-slot Chicha tu Minecraft smartphone UI (Block 7A).
 *
 * <p>Kept 100% free of Bukkit {@code ItemStack} / {@code Material.isItem()} calls
 * so all layout invariants and state formatters can be verified directly under JUnit 5.
 */
public final class PhoneLayoutSpec {

    public static final int INVENTORY_SIZE = 54;
    public static final int NARROW_MIN_COL = 2;
    public static final int NARROW_MAX_COL = 6;

    // ==================== HOME TOP BAR (ROW 0, COLS 2..6) ====================
    public static final int SLOT_TOP_PROFILE = 2;
    public static final int SLOT_TOP_BANK = 4;
    public static final int SLOT_TOP_MAILBOX = 6;

    // ==================== HOME 15 APPS + AJUSTES (ROWS 1..4, COLS 2..6) ====================
    // Social
    public static final int SLOT_APP_WHASACRAFT = 11;
    public static final int SLOT_APP_CONTACTOS = 12;
    public static final int SLOT_APP_CLANES = 13;
    // Viajes & Mapa
    public static final int SLOT_APP_UBICATEPE = 14;
    public static final int SLOT_APP_ENDERDRIVE = 15;
    // Economía & Azar
    public static final int SLOT_APP_MERCADO = 20;
    public static final int SLOT_APP_BOTANY = 21;
    public static final int SLOT_APP_TIENDA = 22;
    public static final int SLOT_APP_RULETA = 24;
    // Progresión RPG
    public static final int SLOT_APP_JOBS = 29;
    public static final int SLOT_APP_BOSSES = 30;
    public static final int SLOT_APP_FORJA = 31;
    public static final int SLOT_APP_PARCELAS = 32;
    public static final int SLOT_APP_COSMETICOS = 33;
    // Utilidades & Ajustes
    public static final int SLOT_APP_MESA_CRAFTEO = 38;
    public static final int SLOT_APP_COFRE_ENDER = 39;
    public static final int SLOT_APP_AJUSTES = 40;
    public static final int SLOT_APP_WIKI = 42;

    // ==================== PERSISTENT BOTTOM DOCK (ROW 5, COLS 2..6) ====================
    public static final int SLOT_DOCK_BACK = 47;
    public static final int SLOT_DOCK_HOME = 49;
    public static final int SLOT_DOCK_CLOSE = 51;

    // ==================== SUB-VIEW 5-COLUMN CONSTANTS (COLS 2..6) ====================
    public static final int SLOT_SUB_HEADER_LEFT = 2;
    public static final int SLOT_SUB_HEADER_CENTER = 4;
    public static final int SLOT_SUB_HEADER_RIGHT = 6;

    public static final int[] NARROW_ROW_1 = {11, 12, 13, 14, 15};
    public static final int[] NARROW_ROW_2 = {20, 21, 22, 23, 24};
    public static final int[] NARROW_ROW_3 = {29, 30, 31, 32, 33};
    public static final int[] NARROW_ROW_4 = {38, 39, 40, 41, 42};

    public static final int[] NARROW_CONTENT_ROWS_1_TO_4 = {
        11, 12, 13, 14, 15,
        20, 21, 22, 23, 24,
        29, 30, 31, 32, 33,
        38, 39, 40, 41, 42
    };
    public static final int[] NARROW_CONTENT_ROWS_2_TO_4 = {
        20, 21, 22, 23, 24,
        29, 30, 31, 32, 33,
        38, 39, 40, 41, 42
    };

    public static final int[] UBICATEPE_CATEGORY_SLOTS = {11, 12, 14, 15};

    public static final int ENDERDRIVE_TAB_WARPS = 11;
    public static final int ENDERDRIVE_TAB_PLAYERS = 15;
    public static final int[] ENDERDRIVE_WARP_SLOTS = {20, 22, 24};

    public static final int MONTURAS_LLAMA_SLOT = 21;
    public static final int MONTURAS_CONDOR_SLOT = 23;

    public static final int[] AJUSTES_THEME_SLOTS = {11, 12, 13, 14, 15};
    public static final int AJUSTES_HUD_SLOT = 29;
    public static final int AJUSTES_NOTIF_SLOT = 31;
    public static final int AJUSTES_LAYOUT_SLOT = 33;
    public static final int AJUSTES_CUADROS_SLOT = 38;
    public static final int AJUSTES_MONTURAS_SLOT = 40;
    public static final int AJUSTES_COSMETICOS_SLOT = 42;

    public static final int COSMETICOS_CLEAR_HAT_SLOT = 2;
    public static final int COSMETICOS_CLEAR_AURA_SLOT = 6;
    public static final int[] COSMETICOS_HAT_SLOTS = {11, 12, 13, 14, 15};
    public static final int[] COSMETICOS_AURA_SLOTS = {
        20, 21, 22, 23, 24,
        29, 30, 31, 32, 33,
        38, 39, 40
    };
    public static final int COSMETICOS_SELF_PREVIEW_SLOT = 41;
    public static final int COSMETICOS_HIDE_OTHERS_SLOT = 42;

    public static final int[] WIKI_INDEX_TOPIC_SLOTS = {11, 12, 14, 15, 20, 21, 23, 24, 29, 30};
    public static final int WIKI_INDEX_TIP_SLOT = 33;
    public static final int[] WIKI_PAGE_CONTENT_SLOTS = NARROW_CONTENT_ROWS_1_TO_4;

    public static final int BOTANY_TAB_SURGERY_SLOT = SLOT_SUB_HEADER_LEFT;
    public static final int BOTANY_STATUS_SLOT = SLOT_SUB_HEADER_CENTER;
    public static final int BOTANY_TAB_CROSS_SLOT = SLOT_SUB_HEADER_RIGHT;
    public static final int BOTANY_INPUT_LEFT_SLOT = 20;
    public static final int BOTANY_INPUT_CATALYST_SLOT = 22;
    public static final int BOTANY_INPUT_RIGHT_SLOT = 24;
    public static final int BOTANY_CROSS_PREVIEW_SLOT = 30;
    public static final int BOTANY_SURGERY_CTA_SLOT = 31;
    public static final int BOTANY_CROSS_CTA_SLOT = 32;

    private static final NumberFormat SOLES_FMT = NumberFormat.getIntegerInstance(Locale.US);
    private static final Pattern MINIMESSAGE_TAG_PATTERN = Pattern.compile("<[^>]+>");

    private PhoneLayoutSpec() {}

    public enum HomeAction {
        TOP_PROFILE,
        TOP_BANK,
        TOP_MAILBOX,
        APP_WHASACRAFT,
        APP_CONTACTOS,
        APP_CLANES,
        APP_UBICATEPE,
        APP_ENDERDRIVE,
        APP_MERCADO,
        APP_BOTANY,
        APP_TIENDA,
        APP_RULETA,
        APP_JOBS,
        APP_BOSSES,
        APP_FORJA,
        APP_PARCELAS,
        APP_COSMETICOS,
        APP_MESA_CRAFTEO,
        APP_COFRE_ENDER,
        APP_AJUSTES,
        APP_WIKI,
        DOCK_BACK,
        DOCK_HOME,
        DOCK_CLOSE
    }

    public record HomeIconSpec(String customId, String fallbackMaterialName) {}

    public enum ForjaRoute { FORGE_STATION, PUBLIC_RECIPES }

    public enum WorkbenchRoute { OPEN_WORKBENCH, OPEN_RANKS_PROMPT, DENY_LOCKED }

    public enum CosmeticosHomeRoute { OPEN_WARDROBE, TOGGLE_THIRD_PARTY_PARTICLES }

    public enum WhasacraftHomeRoute { OPEN_APP, EXIT_LIVE_SESSION }

    private static final Map<Integer, HomeAction> HOME_ACTION_BY_SLOT = buildHomeActionMap();
    private static final Map<HomeAction, Integer> SLOT_BY_HOME_ACTION = buildSlotByHomeAction(HOME_ACTION_BY_SLOT);
    private static final Map<HomeAction, HomeIconSpec> HOME_ICON_SPECS = buildHomeIconSpecs();

    private static Map<Integer, HomeAction> buildHomeActionMap() {
        Map<Integer, HomeAction> map = new LinkedHashMap<>();
        map.put(SLOT_TOP_PROFILE, HomeAction.TOP_PROFILE);
        map.put(SLOT_TOP_BANK, HomeAction.TOP_BANK);
        map.put(SLOT_TOP_MAILBOX, HomeAction.TOP_MAILBOX);
        map.put(SLOT_APP_WHASACRAFT, HomeAction.APP_WHASACRAFT);
        map.put(SLOT_APP_CONTACTOS, HomeAction.APP_CONTACTOS);
        map.put(SLOT_APP_CLANES, HomeAction.APP_CLANES);
        map.put(SLOT_APP_UBICATEPE, HomeAction.APP_UBICATEPE);
        map.put(SLOT_APP_ENDERDRIVE, HomeAction.APP_ENDERDRIVE);
        map.put(SLOT_APP_MERCADO, HomeAction.APP_MERCADO);
        map.put(SLOT_APP_BOTANY, HomeAction.APP_BOTANY);
        map.put(SLOT_APP_TIENDA, HomeAction.APP_TIENDA);
        map.put(SLOT_APP_RULETA, HomeAction.APP_RULETA);
        map.put(SLOT_APP_JOBS, HomeAction.APP_JOBS);
        map.put(SLOT_APP_BOSSES, HomeAction.APP_BOSSES);
        map.put(SLOT_APP_FORJA, HomeAction.APP_FORJA);
        map.put(SLOT_APP_PARCELAS, HomeAction.APP_PARCELAS);
        map.put(SLOT_APP_COSMETICOS, HomeAction.APP_COSMETICOS);
        map.put(SLOT_APP_MESA_CRAFTEO, HomeAction.APP_MESA_CRAFTEO);
        map.put(SLOT_APP_COFRE_ENDER, HomeAction.APP_COFRE_ENDER);
        map.put(SLOT_APP_AJUSTES, HomeAction.APP_AJUSTES);
        map.put(SLOT_APP_WIKI, HomeAction.APP_WIKI);
        map.put(SLOT_DOCK_BACK, HomeAction.DOCK_BACK);
        map.put(SLOT_DOCK_HOME, HomeAction.DOCK_HOME);
        map.put(SLOT_DOCK_CLOSE, HomeAction.DOCK_CLOSE);
        return Collections.unmodifiableMap(map);
    }

    private static Map<HomeAction, Integer> buildSlotByHomeAction(Map<Integer, HomeAction> bySlot) {
        Map<HomeAction, Integer> rev = new EnumMap<>(HomeAction.class);
        for (var entry : bySlot.entrySet()) {
            rev.put(entry.getValue(), entry.getKey());
        }
        return Collections.unmodifiableMap(rev);
    }

    private static Map<HomeAction, HomeIconSpec> buildHomeIconSpecs() {
        Map<HomeAction, HomeIconSpec> map = new EnumMap<>(HomeAction.class);
        map.put(HomeAction.TOP_PROFILE, new HomeIconSpec(null, "PLAYER_HEAD"));
        map.put(HomeAction.TOP_BANK, new HomeIconSpec("ctm:app_crepybank", "AMETHYST_SHARD"));
        map.put(HomeAction.TOP_MAILBOX, new HomeIconSpec(null, "BELL"));
        map.put(HomeAction.APP_WHASACRAFT, new HomeIconSpec("ctm:app_whasacarft", "LIME_DYE"));
        map.put(HomeAction.APP_CONTACTOS, new HomeIconSpec("ctm:app_hablape", "NAME_TAG"));
        map.put(HomeAction.APP_CLANES, new HomeIconSpec(null, "SHIELD"));
        map.put(HomeAction.APP_UBICATEPE, new HomeIconSpec("ctm:app_ubicatepe", "FILLED_MAP"));
        map.put(HomeAction.APP_ENDERDRIVE, new HomeIconSpec("ctm:app_enderdrive", "ENDER_PEARL"));
        map.put(HomeAction.APP_MERCADO, new HomeIconSpec("ctm:icon_subastas", "CHEST"));
        map.put(HomeAction.APP_BOTANY, new HomeIconSpec("ctm:app_botany", "FERN"));
        map.put(HomeAction.APP_TIENDA, new HomeIconSpec("ctm:icon_tienda", "EMERALD"));
        map.put(HomeAction.APP_RULETA, new HomeIconSpec(null, "SUNFLOWER"));
        map.put(HomeAction.APP_JOBS, new HomeIconSpec("ctm:icon_jobs", "IRON_PICKAXE"));
        map.put(HomeAction.APP_BOSSES, new HomeIconSpec("ctm:icon_boss", "NETHER_STAR"));
        map.put(HomeAction.APP_FORJA, new HomeIconSpec(null, "ANVIL"));
        map.put(HomeAction.APP_PARCELAS, new HomeIconSpec("ctm:icon_parcelas", "LODESTONE"));
        map.put(HomeAction.APP_COSMETICOS, new HomeIconSpec("ctm:hat_chullo", "LEATHER_HELMET"));
        map.put(HomeAction.APP_MESA_CRAFTEO, new HomeIconSpec(null, "CRAFTING_TABLE"));
        map.put(HomeAction.APP_COFRE_ENDER, new HomeIconSpec("ctm:app_cofreender", "ENDER_EYE"));
        map.put(HomeAction.APP_AJUSTES, new HomeIconSpec("ctm:app_ajustes", "COMPARATOR"));
        map.put(HomeAction.APP_WIKI, new HomeIconSpec("ctm:icon_glosario", "BOOK"));
        map.put(HomeAction.DOCK_BACK, new HomeIconSpec("ctm:icon_prev", "ARROW"));
        map.put(HomeAction.DOCK_HOME, new HomeIconSpec("ctm:celular", "COMPASS"));
        map.put(HomeAction.DOCK_CLOSE, new HomeIconSpec("ctm:icon_close", "BARRIER"));
        return Collections.unmodifiableMap(map);
    }

    public enum PhoneScreen {
        HOME,
        WHASACRAFT,
        CONTACTOS,
        HABLA_PE,
        UBICATEPE,
        ENDER_DRIVE,
        CREPY_BANK,
        TINKA,
        CUADROS,
        MONTURAS,
        AJUSTES,
        COSMETICOS,
        BOTANY_LAB,
        CLANES,
        CLANES_MIEMBROS,
        CLANES_INVITAR,
        CLANES_EXPLORAR,
        CLANES_ALIANZAS,
        CLANES_AJUSTES,
        CLANES_BANEADOS,
        CLANES_COLOR,
        WIKI_INDEX,
        WIKI_PRIMEROS_PASOS,
        WIKI_ECONOMIA,
        WIKI_MERCADO,
        WIKI_JOBS,
        WIKI_FORJA,
        WIKI_RULETA,
        WIKI_RINCONADA,
        WIKI_SOCIAL,
        WIKI_BOTANY,
        WIKI_CLANES
    }

    public enum WikiTopic {
        PRIMEROS_PASOS(PhoneScreen.WIKI_PRIMEROS_PASOS, "1. Primeros Pasos y Celular", "Uso del teléfono, barra superior y 4h de protección", "COMPASS", "ctm:celular"),
        ECONOMIA(PhoneScreen.WIKI_ECONOMIA, "2. Economía, Bank y Tienda", "Soles (S/), Yapeo, oferta/demanda 25% y Construcción", "EMERALD", "ctm:icon_tienda"),
        MERCADO(PhoneScreen.WIKI_MERCADO, "3. Mercado P2P (/mercado)", "Publicar, editar precio, retirar y ofertas privadas", "CHEST", "ctm:icon_subastas"),
        JOBS(PhoneScreen.WIKI_JOBS, "4. Jobs y Clandestinos", "Jobs base, Herrero, Choro/Asesino y ventana 20m", "IRON_PICKAXE", "ctm:icon_jobs"),
        FORJA(PhoneScreen.WIKI_FORJA, "5. Forja RPG, Rarezas y 14 Efectos", "Early/Mid/Late, Reforja 40%, /recetas y encantos +1", "ANVIL", null),
        RULETA(PhoneScreen.WIKI_RULETA, "6. Ruleta y Pozo (/ruleta)", "Horario Lima 12:00-22:00, comisión 5% y Libros +1", "SUNFLOWER", null),
        RINCONADA(PhoneScreen.WIKI_RINCONADA, "7. Rinconada y World Bosses", "Soroche, Gran Recompensa, Bosses y Amuleto Anti-Boss", "NETHER_STAR", null),
        SOCIAL(PhoneScreen.WIKI_SOCIAL, "8. Social, Viajes y Cosméticos", "Whasacraft, Ubícate P, Ender Drive, Mesa y Partículas", "FIREWORK_ROCKET", "ctm:hat_chullo"),
        BOTANY(PhoneScreen.WIKI_BOTANY, "9. Genética Botánica", "Semillas, Laboratorio en /cel, Viaje/Bajón y Firmas", "FERN", "ctm:app_botany"),
        CLANES(PhoneScreen.WIKI_CLANES, "10. Clanes y Parcelas", "App de Clanes, /clan, parcelas sync y /duelo", "SHIELD", null);

        private final PhoneScreen screen;
        private final String title;
        private final String subtitle;
        private final String iconMaterialName;
        private final String customIconId;

        WikiTopic(PhoneScreen screen, String title, String subtitle, String iconMaterialName, String customIconId) {
            this.screen = screen;
            this.title = title;
            this.subtitle = subtitle;
            this.iconMaterialName = iconMaterialName;
            this.customIconId = customIconId;
        }

        public PhoneScreen screen() { return screen; }
        public String title() { return title; }
        public String subtitle() { return subtitle; }
        public String iconMaterialName() { return iconMaterialName; }
        public String customIconId() { return customIconId; }
    }

    /**
     * Per-player navigation history stack for the persistent bottom dock ("◀ Atrás" / "⌂ Inicio").
     */
    public static final class NavHistory {
        public static final int MAX_HISTORY_DEPTH = 16;
        private final Map<UUID, Deque<PhoneScreen>> stacks = new ConcurrentHashMap<>();

        public void push(UUID playerId, PhoneScreen screen) {
            if (playerId == null || screen == null) return;
            if (screen == PhoneScreen.HOME) {
                goHome(playerId);
                return;
            }
            Deque<PhoneScreen> stack = stacks.computeIfAbsent(playerId, k -> new ArrayDeque<>());
            if (stack.isEmpty()) {
                stack.push(PhoneScreen.HOME);
            }
            if (stack.peek() == screen) {
                return;
            }
            if (stack.size() >= MAX_HISTORY_DEPTH) {
                trimOldestSubScreen(stack);
            }
            stack.push(screen);
        }

        private static void trimOldestSubScreen(Deque<PhoneScreen> stack) {
            if (stack.size() <= 1) return;
            Iterator<PhoneScreen> desc = stack.descendingIterator();
            if (!desc.hasNext()) return;
            PhoneScreen base = desc.next();
            if (base == PhoneScreen.HOME && desc.hasNext()) {
                desc.next();
                desc.remove();
            } else if (base != PhoneScreen.HOME) {
                desc.remove();
            }
        }

        public PhoneScreen popBack(UUID playerId) {
            if (playerId == null) return PhoneScreen.HOME;
            Deque<PhoneScreen> stack = stacks.get(playerId);
            if (stack == null || stack.isEmpty()) {
                return PhoneScreen.HOME;
            }
            if (stack.size() > 1) {
                stack.pop();
            }
            PhoneScreen target = stack.peek();
            return target != null ? target : PhoneScreen.HOME;
        }

        public void goHome(UUID playerId) {
            if (playerId == null) return;
            Deque<PhoneScreen> stack = stacks.computeIfAbsent(playerId, k -> new ArrayDeque<>());
            stack.clear();
            stack.push(PhoneScreen.HOME);
        }

        public PhoneScreen peek(UUID playerId) {
            if (playerId == null) return PhoneScreen.HOME;
            Deque<PhoneScreen> stack = stacks.get(playerId);
            if (stack == null || stack.isEmpty()) return PhoneScreen.HOME;
            return stack.peek();
        }

        public boolean canGoBack(UUID playerId) {
            if (playerId == null) return false;
            Deque<PhoneScreen> stack = stacks.get(playerId);
            return stack != null && stack.size() > 1;
        }

        public int depth(UUID playerId) {
            if (playerId == null) return 0;
            Deque<PhoneScreen> stack = stacks.get(playerId);
            return stack == null ? 0 : stack.size();
        }

        public void clear(UUID playerId) {
            if (playerId != null) stacks.remove(playerId);
        }
    }

    public static boolean isNarrowScreenSlot(int slot) {
        if (slot < 0 || slot >= INVENTORY_SIZE) return false;
        int col = slot % 9;
        return col >= NARROW_MIN_COL && col <= NARROW_MAX_COL;
    }

    public static List<Integer> homeTopBarSlots() {
        return List.of(SLOT_TOP_PROFILE, SLOT_TOP_BANK, SLOT_TOP_MAILBOX);
    }

    public static List<Integer> homeMainAppSlots() {
        return List.of(
            SLOT_APP_WHASACRAFT, SLOT_APP_CONTACTOS, SLOT_APP_CLANES,
            SLOT_APP_UBICATEPE, SLOT_APP_ENDERDRIVE,
            SLOT_APP_MERCADO, SLOT_APP_BOTANY, SLOT_APP_TIENDA, SLOT_APP_RULETA,
            SLOT_APP_JOBS, SLOT_APP_BOSSES, SLOT_APP_FORJA, SLOT_APP_PARCELAS, SLOT_APP_COSMETICOS,
            SLOT_APP_MESA_CRAFTEO, SLOT_APP_COFRE_ENDER, SLOT_APP_WIKI
        );
    }

    public static List<Integer> dockSlots() {
        return List.of(SLOT_DOCK_BACK, SLOT_DOCK_HOME, SLOT_DOCK_CLOSE);
    }

    public static List<Integer> allHomeOccupiedSlots() {
        List<Integer> all = new ArrayList<>();
        all.addAll(homeTopBarSlots());
        all.addAll(homeMainAppSlots());
        all.add(SLOT_APP_AJUSTES);
        all.addAll(dockSlots());
        return List.copyOf(all);
    }

    public static Map<Integer, HomeAction> homeActionBySlot() {
        return HOME_ACTION_BY_SLOT;
    }

    public static Optional<HomeAction> resolveHomeAction(int slot) {
        return Optional.ofNullable(HOME_ACTION_BY_SLOT.get(slot));
    }

    public static int slotForHomeAction(HomeAction action) {
        Integer slot = SLOT_BY_HOME_ACTION.get(action);
        if (slot == null) {
            throw new IllegalArgumentException("Unmapped home action: " + action);
        }
        return slot;
    }

    public static Map<HomeAction, HomeIconSpec> homeIconSpecs() {
        return HOME_ICON_SPECS;
    }

    public static ForjaRoute resolveForjaRoute(boolean hasBlacksmithUnlocked, boolean isRightClick) {
        return (isRightClick || !hasBlacksmithUnlocked) ? ForjaRoute.PUBLIC_RECIPES : ForjaRoute.FORGE_STATION;
    }

    public static WorkbenchRoute resolveWorkbenchRoute(boolean hasAccess, boolean isRightClick) {
        if (hasAccess) {
            return WorkbenchRoute.OPEN_WORKBENCH;
        }
        return isRightClick ? WorkbenchRoute.OPEN_RANKS_PROMPT : WorkbenchRoute.DENY_LOCKED;
    }

    public static CosmeticosHomeRoute resolveCosmeticosHomeRoute(boolean isRightClick) {
        return isRightClick ? CosmeticosHomeRoute.TOGGLE_THIRD_PARTY_PARTICLES : CosmeticosHomeRoute.OPEN_WARDROBE;
    }

    public static WhasacraftHomeRoute resolveWhasacraftHomeRoute(boolean liveSessionActive, boolean isRightClick) {
        return (liveSessionActive && isRightClick) ? WhasacraftHomeRoute.EXIT_LIVE_SESSION : WhasacraftHomeRoute.OPEN_APP;
    }

    public static List<Integer> occupiedSlotsForScreen(PhoneScreen screen) {
        if (screen == null) return List.of();
        List<Integer> slots = new ArrayList<>();
        switch (screen) {
            case HOME -> slots.addAll(allHomeOccupiedSlots());
            case WHASACRAFT -> {
                slots.add(SLOT_SUB_HEADER_LEFT);
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                for (int s : NARROW_CONTENT_ROWS_1_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case CONTACTOS, CUADROS -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                for (int s : NARROW_CONTENT_ROWS_1_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case CREPY_BANK -> {
                slots.add(SLOT_SUB_HEADER_LEFT);
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                for (int s : NARROW_CONTENT_ROWS_1_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case TINKA -> {
                slots.add(SLOT_SUB_HEADER_LEFT);
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                slots.add(20);
                slots.add(22);
                slots.add(24);
                slots.add(29);
                slots.add(30);
                slots.add(31);
                slots.add(32);
                slots.addAll(dockSlots());
            }
            case HABLA_PE -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                for (int s : NARROW_ROW_1) slots.add(s);
                for (int s : NARROW_CONTENT_ROWS_2_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case UBICATEPE -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                for (int s : UBICATEPE_CATEGORY_SLOTS) slots.add(s);
                for (int s : NARROW_CONTENT_ROWS_2_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case ENDER_DRIVE -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(ENDERDRIVE_TAB_WARPS);
                slots.add(ENDERDRIVE_TAB_PLAYERS);
                for (int s : NARROW_CONTENT_ROWS_2_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case MONTURAS -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(MONTURAS_LLAMA_SLOT);
                slots.add(MONTURAS_CONDOR_SLOT);
                slots.addAll(dockSlots());
            }
            case AJUSTES -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                for (int s : AJUSTES_THEME_SLOTS) slots.add(s);
                slots.add(AJUSTES_HUD_SLOT);
                slots.add(AJUSTES_NOTIF_SLOT);
                slots.add(AJUSTES_LAYOUT_SLOT);
                slots.add(AJUSTES_CUADROS_SLOT);
                slots.add(AJUSTES_MONTURAS_SLOT);
                slots.add(AJUSTES_COSMETICOS_SLOT);
                slots.addAll(dockSlots());
            }
            case COSMETICOS -> {
                slots.add(COSMETICOS_CLEAR_HAT_SLOT);
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(COSMETICOS_CLEAR_AURA_SLOT);
                for (int s : COSMETICOS_HAT_SLOTS) slots.add(s);
                for (int s : COSMETICOS_AURA_SLOTS) slots.add(s);
                slots.add(COSMETICOS_SELF_PREVIEW_SLOT);
                slots.add(COSMETICOS_HIDE_OTHERS_SLOT);
                slots.addAll(dockSlots());
            }
            case BOTANY_LAB -> {
                slots.add(BOTANY_TAB_SURGERY_SLOT);
                slots.add(BOTANY_STATUS_SLOT);
                slots.add(BOTANY_TAB_CROSS_SLOT);
                slots.add(BOTANY_INPUT_LEFT_SLOT);
                slots.add(BOTANY_INPUT_CATALYST_SLOT);
                slots.add(BOTANY_INPUT_RIGHT_SLOT);
                slots.add(BOTANY_CROSS_PREVIEW_SLOT);
                slots.add(BOTANY_SURGERY_CTA_SLOT);
                slots.add(BOTANY_CROSS_CTA_SLOT);
                slots.addAll(dockSlots());
            }
            case WIKI_INDEX -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                for (int s : WIKI_INDEX_TOPIC_SLOTS) slots.add(s);
                slots.add(WIKI_INDEX_TIP_SLOT);
                slots.addAll(dockSlots());
            }
            case CLANES, CLANES_MIEMBROS, CLANES_INVITAR, CLANES_EXPLORAR,
                 CLANES_ALIANZAS, CLANES_AJUSTES, CLANES_BANEADOS, CLANES_COLOR -> {
                slots.add(SLOT_SUB_HEADER_LEFT);
                slots.add(SLOT_SUB_HEADER_CENTER);
                slots.add(SLOT_SUB_HEADER_RIGHT);
                for (int s : NARROW_CONTENT_ROWS_1_TO_4) slots.add(s);
                slots.addAll(dockSlots());
            }
            case WIKI_PRIMEROS_PASOS, WIKI_ECONOMIA, WIKI_MERCADO, WIKI_JOBS,
                 WIKI_FORJA, WIKI_RULETA, WIKI_RINCONADA, WIKI_SOCIAL, WIKI_BOTANY, WIKI_CLANES -> {
                slots.add(SLOT_SUB_HEADER_CENTER);
                for (int s : WIKI_PAGE_CONTENT_SLOTS) slots.add(s);
                slots.addAll(dockSlots());
            }
        }
        return List.copyOf(slots);
    }

    /**
     * Distinct icon material names assigned on the Home screen (no repeated icons).
     */
    public static List<String> homeDistinctIconKeys() {
        return HOME_ICON_SPECS.values().stream()
            .map(HomeIconSpec::fallbackMaterialName)
            .toList();
    }

    public static String stripMiniMessageTags(String raw) {
        if (raw == null || raw.isBlank()) return "";
        return MINIMESSAGE_TAG_PATTERN.matcher(raw).replaceAll("").trim();
    }

    public static boolean shouldClearPendingOnClose(boolean isOpeningNewWindow) {
        return !isOpeningNewWindow;
    }

    public static boolean shouldResyncInventoryAfterClose(boolean playerOnline, boolean hasActiveNarrowWindow) {
        return playerOnline && !hasActiveNarrowWindow;
    }

    // ==================== PURE LIVE-STATUS & LORE FORMATTERS ====================

    public static String formatSolesPlain(double amount) {
        synchronized (SOLES_FMT) {
            return SOLES_FMT.format(Math.round(amount)) + " S/";
        }
    }

    public static String formatPlaytimeHours(int playOneMinuteTicks) {
        double hours = Math.max(0, playOneMinuteTicks) / (20.0 * 3600.0);
        return String.format(Locale.US, "%.1fh", hours);
    }

    public static String formatProtectionStatus(int playOneMinuteTicks, boolean hasActiveAntiBossAmulet, int minTicksForBoss) {
        if (playOneMinuteTicks < minTicksForBoss) {
            int remainingTicks = Math.max(0, minTicksForBoss - Math.max(0, playOneMinuteTicks));
            long remainingMins = Math.max(1L, Math.round(remainingTicks / (20.0 * 60.0)));
            long h = remainingMins / 60;
            long m = remainingMins % 60;
            String rem = h > 0 ? String.format("%dh %02dm", h, m) : (m + "m");
            return "<#4ADE80>🛡 Protección 4h activa (" + rem + " rest.)";
        }
        if (hasActiveAntiBossAmulet) {
            return "<#38BDF8>🧿 Amuleto Anti-Boss activo";
        }
        return "<#94A3B8>⚔ Sin protección anti-boss";
    }

    public static String formatMailboxTitle(int pendingCount) {
        return pendingCount > 0
            ? "<#FACC15><bold>Notificaciones / Buzón</bold> <#4ADE80>(" + pendingCount + ")"
            : "<#8ED5FF><bold>Notificaciones / Buzón</bold>";
    }

    public static String formatMailboxStatus(int pendingCount) {
        return pendingCount > 0
            ? "<#4ADE80>● " + pendingCount + " entrega(s) pendiente(s) en /recompensas"
            : "<#94A3B8>Sin entregas pendientes";
    }

    public static String formatWhasacraftTitle(int unreadCount, boolean liveSessionActive) {
        StringBuilder sb = new StringBuilder("<#4ADE80><bold>Whasacraft</bold>");
        if (liveSessionActive) {
            sb.append(" <#38BDF8>[EN VIVO]");
        }
        if (unreadCount > 0) {
            sb.append(" <#FACC15>(").append(unreadCount).append(")");
        }
        return sb.toString();
    }

    public static String formatWhasacraftStatus(boolean liveSessionActive, String livePartnerName, int unreadCount) {
        if (liveSessionActive) {
            String partner = (livePartnerName == null || livePartnerName.isBlank()) ? "jugador" : livePartnerName;
            return "<#38BDF8>● Chat en vivo activo con " + partner;
        }
        if (unreadCount > 0) {
            return "<#FACC15>● " + unreadCount + " mensaje(s) sin leer";
        }
        return "<#94A3B8>Mensajería privada en vivo";
    }

    public static String formatMercadoTitle(int pendingPrivateOffers) {
        return pendingPrivateOffers > 0
            ? "<#FACC15><bold>Mercado P2P</bold> <#4ADE80>(" + pendingPrivateOffers + " oferta" + (pendingPrivateOffers == 1 ? "" : "s") + ")"
            : "<#FACC15><bold>Mercado P2P</bold>";
    }

    public static String formatMercadoStatus(int pendingPrivateOffers) {
        return pendingPrivateOffers > 0
            ? "<#4ADE80>● Tienes " + pendingPrivateOffers + " oferta(s) privada(s) pendiente(s)"
            : "<#94A3B8>Compra, vende y crea órdenes P2P";
    }

    public static String formatRouletteStatus(boolean spinActive, boolean bettingOpen, double potSoles) {
        String potTxt = formatSolesPlain(potSoles);
        if (spinActive) {
            return "<#4ADE80>● EN VIVO · Pozo: <#FACC15>" + potTxt;
        }
        if (bettingOpen) {
            return "<#4ADE80>● ABIERTO <#94A3B8>(CIERRE 21:30) · Pozo: <#FACC15>" + potTxt;
        }
        return "<#FACC15>● CIERRE 21:30 <#94A3B8>· Pozo: <#FACC15>" + potTxt;
    }

    public static String formatForjaStatus(boolean hasBlacksmithUnlocked, int blacksmithLevel) {
        if (hasBlacksmithUnlocked) {
            return "<#4ADE80>⚒ Herrero Nv." + blacksmithLevel + " · Forja (/forja)";
        }
        return "<#38BDF8>📖 Catálogo público (/recetas) · Requiere Herrero";
    }

    public static String formatCosmeticosStatus(String equippedHat, String equippedAura, boolean hideThirdPartyParticles) {
        boolean hasHat = equippedHat != null && !equippedHat.isBlank();
        boolean hasAura = equippedAura != null && !equippedAura.isBlank();
        String active = (hasHat || hasAura)
            ? "<#4ADE80>Equipado: " + (hasHat ? equippedHat : "-") + " / " + (hasAura ? equippedAura : "-")
            : "<#94A3B8>Sin cosmético equipado";
        String particles = hideThirdPartyParticles ? "<#FACC15>Partículas 3ros: OCULTAS" : "<#4ADE80>Partículas 3ros: VISIBLES";
        return active + " <#94A3B8>· " + particles;
    }

    public static String formatWorkbenchStatus(boolean hasAccess, int requiredRankLevel, String requiredRankName) {
        if (hasAccess) {
            return "<#4ADE80>✔ Desbloqueado (Rango Nv. " + requiredRankLevel + "+)";
        }
        String rankLabel = (requiredRankName == null || requiredRankName.isBlank()) ? "" : " (" + requiredRankName + ")";
        return "<#F87171>🔒 Requiere Rango Nv. " + requiredRankLevel + rankLabel;
    }

    /** Formats the live Mining Pass and 6:00 AM reset status for the La Rinconada & Bosses Home app. */
    public static String formatBossesStatus(boolean hasMiningPass, String resetCountdown) {
        String cd = (resetCountdown == null || resetCountdown.isBlank()) ? "-" : resetCountdown;
        String passText = hasMiningPass
            ? "<#4ADE80>✔ Pase Minero activo"
            : "<#FACC15>Sin Pase Minero hoy";
        return passText + " <#94A3B8>· Reset 6 AM: <#38BDF8>" + cd;
    }

    /** Formats the live clan membership or pending invites for the Clanes Home app. */
    public static String formatClanesStatus(String clanName, int membersCount, int maxMembers, int pendingInvites) {
        if (clanName != null && !clanName.isBlank() && !"Sin clan".equalsIgnoreCase(clanName)) {
            return "<#38BDF8>🛡 " + clanName + " <#94A3B8>· <#FACC15>"
                + Math.max(0, membersCount) + "/" + Math.max(0, maxMembers);
        }
        if (pendingInvites > 0) {
            return "<#4ADE80>● " + pendingInvites + " invitación(es) pendiente(s)";
        }
        return "<#94A3B8>Sin clan · Crea o únete desde aquí";
    }

    /** Formats active vs. maximum claims for the Parcelas y Clanes Home app. */
    public static String formatParcelasStatus(int activeClaims, int maxClaims) {
        return "<#38BDF8>Activas: <#FACC15>" + Math.max(0, activeClaims) + "/" + Math.max(0, maxClaims);
    }

    /** Formats the remote Ender Chest fee or free-rank perk for the Home app. */
    public static String formatEnderChestStatus(boolean free, int playerRankLevel, double feeSoles, int freeRank) {
        if (free) {
            return "<#4ADE80>✔ GRATIS (Rango N" + playerRankLevel + "+)";
        }
        return "<#FACC15>Costo: " + formatSolesPlain(feeSoles) + " <#94A3B8>(Gratis desde N" + freeRank + ")";
    }

    /** Formats the Farmer job level and genetic crop slot usage for the Botany Lab Home app. */
    public static String formatBotanyStatus(boolean hasFarmer, int farmerLevel, int activeCrops, int maxCrops) {
        if (!hasFarmer) {
            return "<#F87171>🔒 Requiere Oficio Agricultor";
        }
        return "<#4ADE80>🌿 Agricultor Nv." + farmerLevel
            + " <#94A3B8>· Plantas: <#FACC15>" + Math.max(0, activeCrops) + "/" + Math.max(0, maxCrops);
    }

    public static List<String> buildAppLore(String statusLine, String descriptionLine, String leftAction, String rightAction) {
        List<String> lore = new ArrayList<>();
        if (statusLine != null && !statusLine.isBlank()) {
            lore.add(statusLine);
        }
        if (descriptionLine != null && !descriptionLine.isBlank()) {
            lore.add("<#CBD5E1>" + descriptionLine);
        }
        if (leftAction != null && !leftAction.isBlank()) {
            lore.add("<#4ADE80>▸ Clic Izq.: " + leftAction);
        }
        if (rightAction != null && !rightAction.isBlank()) {
            lore.add("<#38BDF8>▸ Clic Der.: " + rightAction);
        }
        return lore;
    }
}
