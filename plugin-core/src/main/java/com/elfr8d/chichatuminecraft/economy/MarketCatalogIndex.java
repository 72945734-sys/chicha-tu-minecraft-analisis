package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Índice de catálogo del Mercado P2P construido 1 sola vez en RAM (~580 KB) y
 * blacklist de 4 capas exactamente según {@code docs/PLAN_MERCADO_P2P.md}.
 * La lógica de blacklist es estática y testeable sin servidor.
 */
public final class MarketCatalogIndex {

    /** Entrada del catálogo (itemId vanilla "minecraft:*" o custom "ctm:*"). */
    public record CatalogEntry(String itemId, Material material, String category) {}

    // Capa 2 — Creativos / administrativos / inobtenibles (por nombre, robusto ante enum faltante).
    private static final Set<String> CREATIVE_OR_UNOBTAINABLE = Set.of(
        "BEDROCK", "BARRIER", "LIGHT",
        "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
        "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW",
        "DEBUG_STICK", "KNOWLEDGE_BOOK",
        "SPAWNER", "TRIAL_SPAWNER", "VAULT",
        "REINFORCED_DEEPSLATE", "BUDDING_AMETHYST", "END_PORTAL_FRAME",
        "CHORUS_PLANT", "FARMLAND", "DIRT_PATH",
        "PETRIFIED_OAK_SLAB", "FROGSPAWN", "PLAYER_HEAD"
    );

    // Capa 2c — Excluidos de BUY por ambigüedad (permitidos en SELL, serializados exactos).
    private static final Set<String> BUY_AMBIGUOUS = Set.of(
        "FILLED_MAP", "WRITTEN_BOOK", "ENCHANTED_BOOK",
        "POTION", "SPLASH_POTION", "LINGERING_POTION",
        "TIPPED_ARROW", "FIREWORK_ROCKET", "FIREWORK_STAR",
        "OMINOUS_BOTTLE", "SUSPICIOUS_STEW"
    );

    private final ChichaTuMinecraftCore plugin;
    private volatile List<CatalogEntry> entries = List.of();

    public MarketCatalogIndex(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Blacklist de 4 capas (estática y testeable sin servidor)
    // ------------------------------------------------------------------

    // Materiales "no ítem" (aire, fluidos y bloques técnicos) que nunca se comercian.
    private static final Set<String> NON_ITEM_MATERIALS = Set.of(
        "AIR", "CAVE_AIR", "VOID_AIR",
        "WATER", "LAVA", "BUBBLE_COLUMN",
        "PISTON_HEAD", "MOVING_PISTON", "FIRE", "SOUL_FIRE",
        "END_GATEWAY", "END_PORTAL", "NETHER_PORTAL",
        "REDSTONE_WIRE", "TRIPWIRE", "ATTACHED_MELON_STEM", "ATTACHED_PUMPKIN_STEM",
        "FROSTED_ICE", "POWDER_SNOW"
    );

    /** Capa 1 — Registro técnico: no ítem, aire, legacy o huevo de spawn. */
    public static boolean isTechnicalInvalid(Material m) {
        if (m == null) return true;
        String n = m.name();
        if (n.startsWith("LEGACY_")) return true;        // ítems pre-flattening
        if (NON_ITEM_MATERIALS.contains(n)) return true; // aire/fluidos/técnicos
        return n.endsWith("_SPAWN_EGG");
    }

    /** Capa 2 — Creativos / administrativos / inobtenibles. */
    public static boolean isCreativeOrUnobtainable(Material m) {
        if (m == null) return true;
        String n = m.name();
        if (n.startsWith("COMMAND_BLOCK") || n.startsWith("INFESTED_")) return true;
        return CREATIVE_OR_UNOBTAINABLE.contains(n);
    }

    /** Capa 3 — Ítems internos y cosméticos {@code ctm:}. */
    public static boolean isInternalCtm(String itemId) {
        if (itemId == null || !itemId.startsWith("ctm:")) return false;
        if (itemId.startsWith("ctm:icon_") || itemId.startsWith("ctm:app_")
                || itemId.startsWith("ctm:hat_") || itemId.startsWith("ctm:helm3d_")
                || itemId.startsWith("ctm:magic_circle_")) return true;
        return switch (itemId) {
            case "ctm:celular", "ctm:guia_del_servidor", "ctm:pase_minero" -> true;
            default -> false;
        };
    }

    /** Capa 2c — Ambigüedad excluida de BUY (permitida en SELL). */
    public static boolean isBuyAmbiguous(Material m) {
        return m != null && BUY_AMBIGUOUS.contains(m.name());
    }

    /** Fase 1 (SELL): capas 1 + 2 + 3 + 4. */
    public static boolean isAllowedForSell(String itemId, Material m, Set<String> liveBlacklist) {
        if (isTechnicalInvalid(m)) return false;
        if (isCreativeOrUnobtainable(m)) return false;
        if (isInternalCtm(itemId)) return false;
        return !(liveBlacklist != null && itemId != null && liveBlacklist.contains(itemId));
    }

    /** Fase 2 (BUY): añade la capa 2c de ambigüedad. */
    public static boolean isAllowedForBuy(String itemId, Material m, Set<String> liveBlacklist) {
        if (!isAllowedForSell(itemId, m, liveBlacklist)) return false;
        return !isBuyAmbiguous(m);
    }

    // Alias rápidos ES -> EN para buscador de /mercado (sin romper coincidencias por ID exacto).
    private static final Map<String, String> ES_TO_EN = Map.ofEntries(
        Map.entry("diamante", "diamond"), Map.entry("hierro", "iron"), Map.entry("oro", "gold"),
        Map.entry("carbon", "coal"), Map.entry("cobre", "copper"), Map.entry("esmeralda", "emerald"),
        Map.entry("netherita", "netherite"), Map.entry("piedra", "stone"), Map.entry("adoquin", "cobblestone"),
        Map.entry("madera", "log"), Map.entry("tronco", "log"), Map.entry("tablones", "planks"),
        Map.entry("tierra", "dirt"), Map.entry("arena", "sand"), Map.entry("grava", "gravel"),
        Map.entry("vidrio", "glass"), Map.entry("cuarzo", "quartz"), Map.entry("amatista", "amethyst"),
        Map.entry("lapislazuli", "lapis"), Map.entry("obsidiana", "obsidian"),
        Map.entry("cobalto", "cobalt"), Map.entry("titanio", "titanium"), Map.entry("tungsteno", "tungsten"),
        Map.entry("osmio", "osmium"), Map.entry("iridio", "iridium"),
        Map.entry("espada", "sword"), Map.entry("pico", "pickaxe"), Map.entry("hacha", "axe"),
        Map.entry("pala", "shovel"), Map.entry("azada", "hoe"), Map.entry("casco", "helmet"),
        Map.entry("pechera", "chestplate"), Map.entry("pantalones", "leggings"), Map.entry("botas", "boots"),
        Map.entry("escudo", "shield"), Map.entry("arco", "bow"), Map.entry("ballesta", "crossbow"),
        Map.entry("flecha", "arrow"), Map.entry("tridente", "trident"), Map.entry("elitros", "elytra"),
        Map.entry("totem", "totem"), Map.entry("shulker", "shulker_box"),
        Map.entry("manzana", "apple"), Map.entry("pan", "bread"), Map.entry("papa", "potato"),
        Map.entry("zanahoria", "carrot"), Map.entry("trigo", "wheat"), Map.entry("semillas", "seeds"),
        Map.entry("carne", "beef"), Map.entry("pollo", "chicken"), Map.entry("cerdo", "porkchop"),
        Map.entry("cordero", "mutton"), Map.entry("pescado", "cod"), Map.entry("azucar", "sugar"),
        Map.entry("huevo", "egg"), Map.entry("miel", "honey"), Map.entry("galleta", "cookie"),
        Map.entry("perla", "ender_pearl"), Map.entry("polvora", "gunpowder"), Map.entry("hueso", "bone"),
        Map.entry("hilo", "string"), Map.entry("cuero", "leather"), Map.entry("pluma", "feather"),
        Map.entry("libro", "book"), Map.entry("papel", "paper"), Map.entry("antorcha", "torch"),
        Map.entry("linterna", "lantern"), Map.entry("tolva", "hopper"), Map.entry("cofre", "chest"),
        Map.entry("runa", "rune"), Map.entry("varita", "wand"), Map.entry("baculo", "staff"),
        Map.entry("grimorio", "grimoire"), Map.entry("esencia", "essence"), Map.entry("pergamino", "scroll"),
        Map.entry("sello", "seal"), Map.entry("altar", "altar"), Map.entry("tinta", "ink")
    );

    public static String classifyCategory(String itemId, Material m) {
        if (itemId != null && itemId.startsWith("ctm:")) return "CTM";
        if (m != null) {
            String n = m.name();
            if (isFoodMaterialName(n)) return "FOOD";
            if (isGearMaterialName(n)) return "GEAR";
            if (n.endsWith("_ORE") || n.contains("_INGOT") || n.contains("RAW_")
                    || n.contains("DIAMOND") || n.contains("EMERALD") || n.contains("NETHERITE")
                    || n.contains("COAL") || n.contains("IRON") || n.contains("GOLD")
                    || n.contains("COPPER") || n.contains("REDSTONE") || n.contains("LAPIS")
                    || n.contains("QUARTZ") || n.contains("AMETHYST")) return "ORES";
            if (m.isBlock()) return "BLOCKS";
        }
        return "MISC";
    }

    private static boolean isGearMaterialName(String n) {
        return n.endsWith("_SWORD") || n.endsWith("_PICKAXE") || n.endsWith("_AXE")
            || n.endsWith("_SHOVEL") || n.endsWith("_HOE") || n.endsWith("_HELMET")
            || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
            || n.endsWith("_BOW") || n.equals("CROSSBOW") || n.equals("SHIELD")
            || n.equals("TRIDENT") || n.equals("MACE") || n.equals("ELYTRA")
            || n.equals("TOTEM_OF_UNDYING") || n.equals("FISHING_ROD") || n.equals("SHEARS")
            || n.equals("FLINT_AND_STEEL");
    }

    private static boolean isFoodMaterialName(String n) {
        return n.contains("APPLE") || n.equals("BREAD") || n.contains("BEEF")
            || n.contains("PORKCHOP") || n.contains("CHICKEN") || n.contains("MUTTON")
            || n.contains("RABBIT") || n.equals("COD") || n.equals("COOKED_COD")
            || n.equals("SALMON") || n.equals("COOKED_SALMON") || n.equals("TROPICAL_FISH")
            || n.contains("CARROT") || n.contains("POTATO") || n.contains("BEETROOT")
            || n.equals("MELON_SLICE") || n.endsWith("_BERRIES") || n.equals("CHORUS_FRUIT")
            || n.equals("DRIED_KELP") || n.equals("COOKIE") || n.equals("PUMPKIN_PIE")
            || n.equals("CAKE") || n.endsWith("_STEW") || n.endsWith("_SOUP")
            || n.equals("HONEY_BOTTLE") || n.equals("MILK_BUCKET") || n.equals("EGG")
            || n.equals("SUGAR") || n.equals("WHEAT") || n.endsWith("_SEEDS")
            || n.equals("COCOA_BEANS") || n.equals("SUGAR_CANE");
    }

    public static boolean matchesQuery(String itemId, String query) {
        if (query == null || query.isBlank()) return true;
        if (itemId == null) return false;
        String q = stripAccents(query.trim().toLowerCase(Locale.ROOT));
        String id = itemId.toLowerCase(Locale.ROOT);
        String idSpaced = id.replace('_', ' ');
        if (id.contains(q) || idSpaced.contains(q)) return true;

        String[] tokens = q.split("\\s+");
        for (String tok : tokens) {
            if (tok.isEmpty()) continue;
            if (id.contains(tok)) continue;
            String mapped = ES_TO_EN.get(tok);
            if (mapped != null && id.contains(mapped)) continue;
            return false;
        }
        return tokens.length > 0;
    }

    private static String stripAccents(String input) {
        String norm = Normalizer.normalize(input, Normalizer.Form.NFD);
        return norm.replaceAll("\\p{M}+", "");
    }

    // ------------------------------------------------------------------
    // Catálogo + búsqueda (runtime, requiere CraftEngine cargado)
    // ------------------------------------------------------------------

    public void rebuild() {
        List<CatalogEntry> list = new ArrayList<>();
        for (Material m : Material.values()) {
            if (isTechnicalInvalid(m) || isCreativeOrUnobtainable(m)) continue;
            String id = "minecraft:" + m.name().toLowerCase(Locale.ROOT);
            list.add(new CatalogEntry(id, m, classifyCategory(id, m)));
        }
        try {
            for (Key key : CraftEngineItems.loadedItems().keySet()) {
                String id = key.asString();
                if (isInternalCtm(id)) continue;
                list.add(new CatalogEntry(id, null, classifyCategory(id, null)));
            }
        } catch (Throwable ignored) {
            // CraftEngine aún no poblado; se reconstruye en /ctm reload.
        }
        this.entries = List.copyOf(list);
    }

    public static boolean isEntryAllowedForBuy(CatalogEntry e, Set<String> liveBlacklist) {
        if (e == null || e.itemId() == null) return false;
        if (e.material() != null) {
            return isAllowedForBuy(e.itemId(), e.material(), liveBlacklist);
        }
        if (isInternalCtm(e.itemId())) return false;
        return liveBlacklist == null || !liveBlacklist.contains(e.itemId());
    }

    /** Filtra el catálogo exclusivamente a ítems permitidos para encargos BUY (4 capas + categoría + búsqueda). */
    public static List<CatalogEntry> filterBuyable(List<CatalogEntry> entries, String category, String query, Set<String> liveBlacklist) {
        if (entries == null || entries.isEmpty()) return List.of();
        boolean filterCat = category != null && !category.isBlank();
        boolean filterQuery = query != null && !query.isBlank();
        List<CatalogEntry> out = new ArrayList<>();
        for (CatalogEntry e : entries) {
            if (!isEntryAllowedForBuy(e, liveBlacklist)) continue;
            if (filterCat && !e.category().equalsIgnoreCase(category)) continue;
            if (filterQuery && !matchesQuery(e.itemId(), query)) continue;
            out.add(e);
        }
        return out;
    }

    public List<CatalogEntry> listBuyable(String category, String query, Set<String> liveBlacklist) {
        return filterBuyable(this.entries, category, query, liveBlacklist);
    }

    public boolean containsBuyableCtm(String itemId, Set<String> liveBlacklist) {
        if (itemId == null || !itemId.startsWith("ctm:") || isInternalCtm(itemId)) return false;
        if (liveBlacklist != null && liveBlacklist.contains(itemId)) return false;
        for (CatalogEntry e : this.entries) {
            if (e.itemId().equalsIgnoreCase(itemId)) return true;
        }
        return false;
    }

    /** Sugerencias rápidas para tab-completion de /mercado encargar <item_id>. */
    public static List<String> suggestBuyableIds(List<CatalogEntry> entries, String prefix, Set<String> liveBlacklist, int limit) {
        if (entries == null || entries.isEmpty()) return List.of();
        String pref = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
        int max = Math.max(1, Math.min(limit, 100));
        List<String> exactPrefix = new ArrayList<>();
        List<String> shortPrefix = new ArrayList<>();
        List<String> partial = new ArrayList<>();
        boolean hasColon = pref.contains(":");
        for (CatalogEntry e : entries) {
            if (!isEntryAllowedForBuy(e, liveBlacklist)) continue;
            String id = e.itemId();
            if (pref.isEmpty() || id.startsWith(pref)) {
                exactPrefix.add(id);
                if (exactPrefix.size() >= max) break;
            } else if (!hasColon && (id.startsWith("minecraft:" + pref) || id.startsWith("ctm:" + pref))) {
                if (shortPrefix.size() < max) shortPrefix.add(id);
            } else if (partial.size() < max && matchesQuery(id, pref)) {
                partial.add(id);
            }
        }
        List<String> combined = new ArrayList<>(Math.min(max, exactPrefix.size() + shortPrefix.size() + partial.size()));
        for (String s : exactPrefix) {
            combined.add(s);
            if (combined.size() >= max) return combined;
        }
        for (String s : shortPrefix) {
            combined.add(s);
            if (combined.size() >= max) return combined;
        }
        for (String s : partial) {
            combined.add(s);
            if (combined.size() >= max) return combined;
        }
        return combined;
    }

    public List<String> suggestBuyableIds(String prefix, Set<String> liveBlacklist, int limit) {
        return suggestBuyableIds(this.entries, prefix, liveBlacklist, limit);
    }

    public static List<CatalogEntry> search(List<CatalogEntry> entries, String query, int limit) {
        if (query == null || query.isBlank() || entries == null) return List.of();
        int max = Math.max(1, Math.min(limit, 200));
        List<CatalogEntry> out = new ArrayList<>();
        for (CatalogEntry e : entries) {
            if (matchesQuery(e.itemId(), query)) {
                out.add(e);
                if (out.size() >= max) break;
            }
        }
        return out;
    }

    public List<CatalogEntry> search(String query, int limit) {
        return search(this.entries, query, limit);
    }

    public int size() {
        return entries.size();
    }

    /** Página del catálogo (para selectores paginados). */
    public List<CatalogEntry> page(int offset, int limit) {
        int size = entries.size();
        if (offset < 0 || offset >= size) return List.of();
        int to = Math.min(size, offset + Math.max(1, Math.min(limit, 200)));
        return entries.subList(offset, to);
    }
}
