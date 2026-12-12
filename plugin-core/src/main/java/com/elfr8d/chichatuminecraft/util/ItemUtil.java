package com.elfr8d.chichatuminecraft.util;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import net.momirealms.craftengine.bukkit.item.BukkitItemDefinition;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Base64;
import java.util.List;

/**
 * Safe CraftEngine item builder & identifier helper.
 * Always identifies items via CraftEngineItems.getCustomItemId(item) (immune to anvil renaming).
 */
public final class ItemUtil {

    private ItemUtil() {}

    public static String getCustomId(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        try {
            Key key = CraftEngineItems.getCustomItemId(item);
            return key != null ? key.asString() : null;
        } catch (Throwable ignored) {
            return null;
        }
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
        if (customIconId != null && !customIconId.isEmpty()) {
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
}
