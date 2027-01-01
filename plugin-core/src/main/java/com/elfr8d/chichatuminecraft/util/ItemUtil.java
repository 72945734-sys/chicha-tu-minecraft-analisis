package com.elfr8d.chichatuminecraft.util;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import net.momirealms.craftengine.bukkit.item.BukkitItemDefinition;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Base64;
import java.util.List;

/**
 * Safe CraftEngine item builder & identifier helper.
 * Always identifies items via CraftEngineItems.getCustomItemId(item) (immune to anvil renaming).
 */
public final class ItemUtil {

    public static final String ANTI_BOSS_AMULET_ID = "ctm:amuleto_anti_boss";
    public static final String CHORO_LOCKPICK_ID = "ctm:ganzua_choro";
    public static final String ASSASSIN_DAGGER_ID = "ctm:daga_asesino";
    public static final String LAW_SAN_MARTIN_ID = "ctm:san_martin_rondero";
    public static final String LAW_MACANA_ID = "ctm:macana_policia";
    public static final String AMULET_STATE_ACTIVE = "ACTIVO";
    public static final String AMULET_STATE_INACTIVE = "INACTIVO";

    private static final NamespacedKey PDC_CUSTOM_ID = new NamespacedKey("ctm", "custom_id");
    private static final NamespacedKey PDC_ANTI_BOSS_STATE = new NamespacedKey("ctm", "anti_boss_state");

    private ItemUtil() {}

    public static String getCustomId(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        try {
            Key key = CraftEngineItems.getCustomItemId(item);
            if (key != null) return key.asString();
        } catch (Throwable ignored) {
        }
        try {
            if (item.hasItemMeta()) {
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    return meta.getPersistentDataContainer().get(PDC_CUSTOM_ID, PersistentDataType.STRING);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean isCustomId(ItemStack item, String expectedId) {
        return expectedId != null && expectedId.equals(getCustomId(item));
    }

    public static boolean isRegisteredCustomItem(String itemId) {
        if (itemId == null || (!itemId.startsWith("ctm:") && !itemId.startsWith("default:"))) {
            return false;
        }
        try {
            return CraftEngineItems.byId(Key.of(itemId)) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static ItemStack buildItem(String itemId, int amount) {
        if (itemId == null || itemId.isEmpty()) {
            return new ItemStack(Material.AIR);
        }
        if (ANTI_BOSS_AMULET_ID.equals(itemId)) {
            return buildAntiBossAmulet(true);
        }
        if (CHORO_LOCKPICK_ID.equals(itemId)) {
            return buildChoroLockpick();
        }
        if (ASSASSIN_DAGGER_ID.equals(itemId)) {
            return buildAssassinDagger();
        }
        if (LAW_SAN_MARTIN_ID.equals(itemId)) {
            return buildLawWeapon(false);
        }
        if (LAW_MACANA_ID.equals(itemId)) {
            return buildLawWeapon(true);
        }
        if (itemId.startsWith("ctm:") || itemId.startsWith("default:")) {
            try {
                BukkitItemDefinition def = CraftEngineItems.byId(Key.of(itemId));
                if (def != null) {
                    ItemStack built = def.buildBukkitItem();
                    built.setAmount(Math.max(1, Math.min(amount, built.getMaxStackSize())));
                    return built;
                }
            } catch (Throwable ignored) {
            }
        }
        String matName = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        Material mat = Material.matchMaterial(matName.toUpperCase());
        if (mat == null) {
            mat = Material.PAPER;
        }
        return new ItemStack(mat, Math.max(1, Math.min(amount, mat.getMaxStackSize())));
    }

    public static ItemStack buildGuiIcon(String customIconId, Material fallback, String displayNameMm, List<String> loreMm) {
        ItemStack stack = null;
        if (ANTI_BOSS_AMULET_ID.equals(customIconId)) {
            stack = buildAntiBossAmulet(true);
        } else if (CHORO_LOCKPICK_ID.equals(customIconId)) {
            stack = buildChoroLockpick();
        } else if (ASSASSIN_DAGGER_ID.equals(customIconId)) {
            stack = buildAssassinDagger();
        } else if (LAW_SAN_MARTIN_ID.equals(customIconId)) {
            stack = buildLawWeapon(false);
        } else if (LAW_MACANA_ID.equals(customIconId)) {
            stack = buildLawWeapon(true);
        } else if (customIconId != null && !customIconId.isEmpty()) {
            try {
                BukkitItemDefinition def = CraftEngineItems.byId(Key.of(customIconId));
                if (def != null) {
                    stack = def.buildBukkitItem();
                }
            } catch (Throwable ignored) {
            }
        }
        if (stack == null || stack.getType().isAir()) {
            stack = new ItemStack(fallback != null ? fallback : Material.PAPER);
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + displayNameMm));
            if (loreMm != null && !loreMm.isEmpty()) {
                meta.lore(loreMm.stream().map(s -> TextUtil.mm("<!i>" + s)).toList());
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    /**
     * Serializa un ItemStack a Base64 usando el formato binario nativo de Paper 26.3
     * (preserva NBT, encantamientos, durabilidad y componentes de CraftEngine).
     */
    public static String serializeBase64(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return "";
        try {
            return Base64.getEncoder().encodeToString(stack.serializeAsBytes());
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * Deserializa un ItemStack desde Base64. Devuelve null si está vacío o corrupto.
     */
    public static ItemStack deserializeBase64(String b64) {
        if (b64 == null || b64.isEmpty()) return null;
        try {
            ItemStack s = ItemStack.deserializeBytes(Base64.getDecoder().decode(b64));
            return (s == null || s.getType().isAir()) ? null : s;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void giveOrDrop(Player player, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return;
        var leftovers = player.getInventory().addItem(stack);
        for (ItemStack left : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }

    public static int countCustomItem(Player player, String customId) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (isCustomId(item, customId)) {
                total += item.getAmount();
            }
        }
        return total;
    }

    public static boolean consumeCustomItem(Player player, String customId, int needed) {
        if (countCustomItem(player, customId) < needed) return false;
        int rem = needed;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && rem > 0; i++) {
            ItemStack item = contents[i];
            if (isCustomId(item, customId)) {
                int take = Math.min(rem, item.getAmount());
                item.setAmount(item.getAmount() - take);
                if (item.getAmount() <= 0) {
                    contents[i] = null;
                }
                rem -= take;
            }
        }
        player.getInventory().setContents(contents);
        return true;
    }

    public static boolean isAmuletStateActive(String state) {
        return AMULET_STATE_ACTIVE.equalsIgnoreCase(state);
    }

    public static String nextAmuletState(String currentState) {
        return isAmuletStateActive(currentState) ? AMULET_STATE_INACTIVE : AMULET_STATE_ACTIVE;
    }

    public static ItemStack buildAntiBossAmulet(boolean active) {
        ItemStack item = new ItemStack(Material.HEART_OF_THE_SEA, 1);
        applyAntiBossAmuletState(item, active);
        return item;
    }

    public static boolean isAntiBossAmuletActive(ItemStack item) {
        if (!isCustomId(item, ANTI_BOSS_AMULET_ID) || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        String state = meta.getPersistentDataContainer().get(PDC_ANTI_BOSS_STATE, PersistentDataType.STRING);
        return isAmuletStateActive(state);
    }

    public static boolean toggleAntiBossAmulet(ItemStack item) {
        boolean nextActive = !isAntiBossAmuletActive(item);
        applyAntiBossAmuletState(item, nextActive);
        return nextActive;
    }

    private static void applyAntiBossAmuletState(ItemStack item, boolean active) {
        if (item == null || item.getType().isAir()) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(PDC_CUSTOM_ID, PersistentDataType.STRING, ANTI_BOSS_AMULET_ID);
        meta.getPersistentDataContainer().set(
            PDC_ANTI_BOSS_STATE,
            PersistentDataType.STRING,
            active ? AMULET_STATE_ACTIVE : AMULET_STATE_INACTIVE
        );
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(active);
        meta.displayName(TextUtil.mm("<!i><#38BDF8><bold>Amuleto Apu Anti-Boss</bold>"));
        meta.lore(active
            ? List.of(
                TextUtil.mm("<!i><#CBD5E1>Estado: <#4ADE80><bold>ACTIVO</bold>"),
                TextUtil.mm("<!i><#94A3B8>Bloquea el spawn cercano de Jefes y Mini-Jefes"),
                TextUtil.mm("<!i><#94A3B8>mientras lo lleves en tu inventario."),
                TextUtil.mm("<!i><#38BDF8>▸ Clic derecho en mano para desactivar")
            )
            : List.of(
                TextUtil.mm("<!i><#CBD5E1>Estado: <#F87171><bold>INACTIVO</bold>"),
                TextUtil.mm("<!i><#94A3B8>Permite el spawn natural de Jefes y Mini-Jefes."),
                TextUtil.mm("<!i><#38BDF8>▸ Clic derecho en mano para activar")
            ));
        item.setItemMeta(meta);
    }

    /**
     * Crea la herramienta custom del Choro (CraftEngine 2D/3D híbrido si está disponible,
     * con fallback retrocompatible de material vanilla + PDC).
     */
    public static ItemStack buildChoroLockpick() {
        try {
            BukkitItemDefinition def = CraftEngineItems.byId(Key.of(CHORO_LOCKPICK_ID));
            if (def != null) {
                ItemStack built = def.buildBukkitItem();
                built.setAmount(1);
                return built;
            }
        } catch (Throwable ignored) {
        }
        ItemStack item = new ItemStack(Material.TRIPWIRE_HOOK, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_CUSTOM_ID, PersistentDataType.STRING, CHORO_LOCKPICK_ID);
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(true);
            meta.displayName(TextUtil.mm("<!i><#FACC15><bold>Ganzúa de Choro</bold>"));
            meta.lore(List.of(
                TextUtil.mm("<!i><#CBD5E1>Herramienta clandestina de carterista"),
                TextUtil.mm("<!i><#94A3B8>En modo Choro: <#4ADE80>robo 100% garantizado"),
                TextUtil.mm("<!i><#94A3B8>Agáchate + clic derecho detrás de tu víctima."),
                TextUtil.mm("<!i><#F87171>⚠ Riesgo de alerta (50%→20% según nivel)")
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack buildAssassinDagger() {
        try {
            BukkitItemDefinition def = CraftEngineItems.byId(Key.of(ASSASSIN_DAGGER_ID));
            if (def != null) {
                ItemStack built = def.buildBukkitItem();
                built.setAmount(1);
                return built;
            }
        } catch (Throwable ignored) {
        }
        ItemStack item = new ItemStack(Material.IRON_SWORD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_CUSTOM_ID, PersistentDataType.STRING, ASSASSIN_DAGGER_ID);
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(true);
            meta.displayName(TextUtil.mm("<!i><#EF4444><bold>Daga de Asesino</bold>"));
            meta.lore(List.of(
                TextUtil.mm("<!i><#CBD5E1>Hoja clandestina de ejecución."),
                TextUtil.mm("<!i><#94A3B8>En modo duelo asesino (/asesino duelo):"),
                TextUtil.mm("<!i><#F87171>Golpe melee inicia duelo forzado en domo."),
                TextUtil.mm("<!i><#94A3B8>No funciona con hechizos mágicos.")
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    public static boolean isLawWeapon(ItemStack item) {
        String cid = getCustomId(item);
        return LAW_SAN_MARTIN_ID.equals(cid) || LAW_MACANA_ID.equals(cid);
    }

    public static ItemStack buildLawWeapon(boolean macana) {
        String id = macana ? LAW_MACANA_ID : LAW_SAN_MARTIN_ID;
        try {
            BukkitItemDefinition def = CraftEngineItems.byId(Key.of(id));
            if (def != null) {
                ItemStack built = def.buildBukkitItem();
                built.setAmount(1);
                return built;
            }
        } catch (Throwable ignored) {
        }
        ItemStack item = new ItemStack(macana ? Material.BLAZE_ROD : Material.STICK, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_CUSTOM_ID, PersistentDataType.STRING, id);
            meta.setMaxStackSize(1);
            meta.setEnchantmentGlintOverride(true);
            meta.displayName(TextUtil.mm(macana
                ? "<!i><#38BDF8><bold>Macana de Policía</bold>"
                : "<!i><#38BDF8><bold>San Martín de Rondero</bold>"));
            meta.lore(List.of(
                TextUtil.mm(macana
                    ? "<!i><#CBD5E1>Herramienta oficial de la Policía Virreinal."
                    : "<!i><#CBD5E1>Herramienta oficial de las Rondas Campesinas."),
                TextUtil.mm("<!i><#94A3B8>Golpe melee contra criminales marcados:"),
                TextUtil.mm("<!i><#38BDF8>Inicia Domo de Redada (1–3 oficiales)."),
                TextUtil.mm(macana
                    ? "<!i><#FACC15>Shift + Clic Der. <#94A3B8>alterna a San Martín."
                    : "<!i><#FACC15>Shift + Clic Der. <#94A3B8>alterna a Macana de Policía.")
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack toggleLawWeapon(ItemStack current) {
        boolean toMacana = LAW_SAN_MARTIN_ID.equals(getCustomId(current));
        return buildLawWeapon(toMacana);
    }
}
