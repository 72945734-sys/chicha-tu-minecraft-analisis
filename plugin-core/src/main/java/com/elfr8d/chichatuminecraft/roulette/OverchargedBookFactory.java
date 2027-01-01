package com.elfr8d.chichatuminecraft.roulette;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Factory and PDC validator for Overcharged Enchantment Books (Max Vanilla Level + 1).
 *
 * Uses ItemUtil's custom_id PDC convention ("ctm:overcharged_book") plus dedicated PDC tags
 * so anvil validation is immune to item renaming.
 */
public final class OverchargedBookFactory {

    public static final String OVERCHARGED_BOOK_ID = "ctm:overcharged_book";

    private static final NamespacedKey PDC_CUSTOM_ID = new NamespacedKey("ctm", "custom_id");
    private static final NamespacedKey PDC_OVERCHARGED_BOOK = new NamespacedKey("ctm", "overcharged_book");
    private static final NamespacedKey PDC_OVERCHARGED_ENCHANT = new NamespacedKey("ctm", "overcharged_enchant");

    private OverchargedBookFactory() {}

    public record CreatedBook(ItemStack item, Enchantment enchantment, int overchargedLevel, String friendlyLabel) {}

    /**
     * Collects all scalable, non-cursed, non-excluded enchantments from Paper's live registry.
     */
    public static List<Enchantment> eligibleEnchantments() {
        Registry<Enchantment> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
        List<Enchantment> eligible = new ArrayList<>();
        for (Enchantment ench : registry) {
            String key = ench.getKey().getKey();
            if (RouletteLogic.isEligibleForOvercharge(key, ench.getMaxLevel(), ench.isCursed())) {
                eligible.add(ench);
            }
        }
        eligible.sort(Comparator.comparing(e -> e.getKey().getKey()));
        return eligible;
    }

    public static final String DEFAULT_SOURCE_LORE = "Premio especial de la Ruleta Diaria";

    /**
     * Rolls a random eligible scalable enchantment and creates a MaxLevel + 1 Enchanted Book with PDC markers.
     */
    public static CreatedBook createRandomOverchargedBook(Random rng) {
        return createRandomOverchargedBook(rng, DEFAULT_SOURCE_LORE);
    }

    public static CreatedBook createRandomOverchargedBook(Random rng, String sourceLore) {
        List<Enchantment> pool = eligibleEnchantments();
        if (pool.isEmpty()) {
            return createOverchargedBook(Enchantment.SHARPNESS, sourceLore);
        }
        Random random = rng != null ? rng : new Random();
        Enchantment chosen = pool.get(random.nextInt(pool.size()));
        return createOverchargedBook(chosen, sourceLore);
    }

    public static CreatedBook createOverchargedBook(Enchantment enchantment) {
        return createOverchargedBook(enchantment, DEFAULT_SOURCE_LORE);
    }

    public static CreatedBook createOverchargedBook(Enchantment enchantment, String sourceLore) {
        Enchantment ench = enchantment != null ? enchantment : Enchantment.SHARPNESS;
        return createOverchargedBook(ench, RouletteLogic.overchargedLevel(ench.getMaxLevel()), sourceLore);
    }

    public static CreatedBook createOverchargedBook(Enchantment enchantment, int exactLevel, String sourceLore) {
        Enchantment ench = enchantment != null ? enchantment : Enchantment.SHARPNESS;
        int overLevel = Math.max(1, exactLevel);
        String effectiveSource = (sourceLore == null || sourceLore.isBlank()) ? DEFAULT_SOURCE_LORE : sourceLore;

        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        ItemMeta rawMeta = book.getItemMeta();
        String niceEnchantName = formatEnchantmentDisplay(ench, overLevel);

        if (rawMeta instanceof EnchantmentStorageMeta meta) {
            meta.addStoredEnchant(ench, overLevel, true);
            meta.setEnchantmentGlintOverride(true);

            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(PDC_CUSTOM_ID, PersistentDataType.STRING, OVERCHARGED_BOOK_ID);
            pdc.set(PDC_OVERCHARGED_BOOK, PersistentDataType.BYTE, (byte) 1);
            pdc.set(PDC_OVERCHARGED_ENCHANT, PersistentDataType.STRING,
                RouletteLogic.normalizeEnchantKey(ench.getKey().getKey()) + ":" + overLevel);

            meta.displayName(TextUtil.mm("<!i><#FACC15><bold>Libro Sobrecargado (+1)</bold> <#38BDF8>[" + niceEnchantName + "]"));
            meta.lore(TextUtil.lore(
                "<#CBD5E1>Encantamiento mítico: <#FACC15>" + niceEnchantName,
                "<#94A3B8>Supera el límite vanilla en +1 nivel.",
                "<#4ADE80>▸ Aplícalo en un Yunque sobre equipo compatible.",
                "<#94A3B8>" + effectiveSource
            ));
            book.setItemMeta(meta);
        }
        return new CreatedBook(book, ench, overLevel, "Libro Sobrecargado (" + niceEnchantName + ")");
    }

    /**
     * Validates an Overcharged Book via ItemUtil.getCustomId() and its dedicated PDC marker.
     */
    public static boolean isOverchargedBook(ItemStack item) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK || !item.hasItemMeta()) {
            return false;
        }
        if (!ItemUtil.isCustomId(item, OVERCHARGED_BOOK_ID)) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        Byte flag = meta.getPersistentDataContainer().get(PDC_OVERCHARGED_BOOK, PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    /**
     * Removes stale overcharged PDC tags from an enchanted book if none of its remaining
     * stored enchantments exceed their vanilla max level.
     */
    public static void clearOverchargedPdcIfNoOverchargeRemains(ItemStack item) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK || !item.hasItemMeta()) {
            return;
        }
        if (!(item.getItemMeta() instanceof EnchantmentStorageMeta meta)) {
            return;
        }
        boolean hasOvercharge = meta.getStoredEnchants().entrySet().stream()
            .anyMatch(e -> e.getValue() > e.getKey().getMaxLevel());
        if (hasOvercharge) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean changed = false;
        if (OVERCHARGED_BOOK_ID.equals(pdc.get(PDC_CUSTOM_ID, PersistentDataType.STRING))) {
            pdc.remove(PDC_CUSTOM_ID);
            changed = true;
        }
        if (pdc.has(PDC_OVERCHARGED_BOOK, PersistentDataType.BYTE)) {
            pdc.remove(PDC_OVERCHARGED_BOOK);
            changed = true;
        }
        if (pdc.has(PDC_OVERCHARGED_ENCHANT, PersistentDataType.STRING)) {
            pdc.remove(PDC_OVERCHARGED_ENCHANT);
            changed = true;
        }
        if (changed) {
            meta.setEnchantmentGlintOverride(null);
            item.setItemMeta(meta);
        }
    }

    public static String formatEnchantmentDisplay(Enchantment ench, int level) {
        String key = RouletteLogic.normalizeEnchantKey(ench.getKey().getKey());
        String spanish = spanishNameForKey(key);
        if (spanish != null) {
            return spanish + " " + RouletteLogic.formatRomanLevel(level);
        }
        try {
            Component comp = ench.displayName(level);
            String plain = PlainTextComponentSerializer.plainText().serialize(comp);
            if (plain != null && !plain.isBlank()) {
                return plain;
            }
        } catch (Throwable ignored) {}
        String fallback = key.replace('_', ' ');
        if (!fallback.isEmpty()) {
            fallback = Character.toUpperCase(fallback.charAt(0)) + fallback.substring(1).toLowerCase(Locale.ROOT);
        }
        return fallback + " " + RouletteLogic.formatRomanLevel(level);
    }

    private static String spanishNameForKey(String key) {
        return switch (key) {
            case "sharpness" -> "Filo";
            case "smite" -> "Castigo";
            case "bane_of_arthropods" -> "Perdición de los Artrópodos";
            case "knockback" -> "Empuje";
            case "fire_aspect" -> "Aspecto Ígneo";
            case "looting" -> "Botín";
            case "sweeping_edge" -> "Filo Arrasador";
            case "protection" -> "Protección";
            case "fire_protection" -> "Protección contra el Fuego";
            case "feather_falling" -> "Caída de Pluma";
            case "blast_protection" -> "Protección contra Explosiones";
            case "projectile_protection" -> "Protección contra Proyectiles";
            case "respiration" -> "Respiración";
            case "thorns" -> "Espinas";
            case "depth_strider" -> "Agilidad Acuática";
            case "frost_walker" -> "Paso Helado";
            case "soul_speed" -> "Velocidad de Alma";
            case "swift_sneak" -> "Sigilo Veloz";
            case "efficiency" -> "Eficiencia";
            case "unbreaking" -> "Irrompibilidad";
            case "fortune" -> "Fortuna";
            case "power" -> "Poder";
            case "punch" -> "Retroceso";
            case "luck_of_the_sea" -> "Suerte Marina";
            case "lure" -> "Atracción";
            case "loyalty" -> "Lealtad";
            case "impaling" -> "Empalamiento";
            case "riptide" -> "Propulsión Acuática";
            case "quick_charge" -> "Carga Rápida";
            case "piercing" -> "Perforación";
            case "density" -> "Densidad";
            case "breach" -> "Brecha";
            case "wind_burst" -> "Ráfaga de Viento";
            case "mending" -> "Reparación";
            case "silk_touch" -> "Toque de Seda";
            case "infinity" -> "Infinidad";
            case "flame" -> "Fuego";
            case "aqua_affinity" -> "Afinidad Acuática";
            case "channeling" -> "Conductividad";
            case "multishot" -> "Multidisparo";
            case "binding_curse", "binding" -> "Maldición de Ligamiento";
            case "vanishing_curse", "vanishing" -> "Maldición de Desaparición";
            default -> null;
        };
    }
}
