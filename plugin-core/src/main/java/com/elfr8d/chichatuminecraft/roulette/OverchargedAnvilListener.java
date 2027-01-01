package com.elfr8d.chichatuminecraft.roulette;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Paper 26.3 Anvil listener for Overcharged Enchantment Books (+1).
 *
 * - Preserves maxLevel + 1 enchantments when applying an Overcharged Book onto compatible gear
 *   (preventing vanilla anvil clamping and respecting mutual enchantment conflicts).
 * - Also preserves existing overcharged levels on gear when renaming/repairing/combining in an anvil.
 */
public final class OverchargedAnvilListener implements Listener {

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        AnvilInventory inv = event.getInventory();
        ItemStack first = inv.getFirstItem();
        ItemStack second = inv.getSecondItem();
        if (first == null || first.getType().isAir()) {
            return;
        }

        // Case 1: Applying an Overcharged Book (slot 1) onto compatible gear (slot 0)
        if (OverchargedBookFactory.isOverchargedBook(second)) {
            handleOverchargedBookApplication(event, first, second);
            return;
        }

        // Case 2: Preserving an existing overcharged enchantment on slot 0 during normal anvil ops
        ItemStack vanillaResult = event.getResult();
        if (vanillaResult == null || vanillaResult.getType().isAir()) {
            return;
        }
        Map<Enchantment, Integer> leftEnchants = first.getEnchantments();
        boolean hasExistingOvercharge = leftEnchants.entrySet().stream()
            .anyMatch(e -> e.getValue() > e.getKey().getMaxLevel());
        if (!hasExistingOvercharge) {
            return;
        }

        Map<Enchantment, Integer> resultEnchants = vanillaResult.getEnchantments();
        Map<String, Enchantment> byKey = new HashMap<>();
        Map<String, Integer> leftMap = toNormalizedMap(leftEnchants, byKey);
        Map<String, Integer> resMap = toNormalizedMap(resultEnchants, byKey);
        Map<String, RouletteLogic.EnchantmentDef> catalog = buildCatalog(byKey);

        Map<String, Integer> preserved = RouletteLogic.preserveExistingOvercharges(leftMap, resMap, catalog);
        boolean modified = false;
        ItemStack adjusted = vanillaResult.clone();
        ItemMeta meta = adjusted.getItemMeta();
        if (meta == null) return;

        for (var entry : preserved.entrySet()) {
            Enchantment ench = byKey.get(entry.getKey());
            if (ench == null) continue;
            int current = meta.getEnchantLevel(ench);
            if (entry.getValue() > current) {
                meta.addEnchant(ench, entry.getValue(), true);
                modified = true;
            }
        }
        if (modified) {
            adjusted.setItemMeta(meta);
            event.setResult(adjusted);
        }
    }

    private void handleOverchargedBookApplication(PrepareAnvilEvent event, ItemStack first, ItemStack second) {
        // Only allow applying onto single non-book equipment items (prevents book+book stacking exploits)
        if (first.getAmount() != 1 || first.getType() == Material.ENCHANTED_BOOK) {
            return;
        }
        if (!(second.getItemMeta() instanceof EnchantmentStorageMeta bookMeta)) {
            return;
        }
        Map<Enchantment, Integer> stored = bookMeta.getStoredEnchants();
        if (stored.isEmpty()) {
            return;
        }

        Map<String, Enchantment> byKey = new HashMap<>();
        Map<String, Integer> targetMap = toNormalizedMap(first.getEnchantments(), byKey);
        Map<String, Integer> bookMap = toNormalizedMap(stored, byKey);
        Map<String, RouletteLogic.EnchantmentDef> catalog = buildCatalog(byKey);

        RouletteLogic.AnvilMergeResult merge = RouletteLogic.mergeOverchargedAnvil(
            targetMap,
            bookMap,
            catalog,
            key -> {
                Enchantment ench = byKey.get(key);
                return ench != null && ench.canEnchantItem(first);
            }
        );

        if (!merge.changed() || merge.appliedOverchargedCount() <= 0) {
            return;
        }

        ItemStack vanillaResult = event.getResult();
        ItemStack out = (vanillaResult != null && !vanillaResult.getType().isAir())
            ? vanillaResult.clone()
            : first.clone();

        ItemMeta outMeta = out.getItemMeta();
        if (outMeta == null) {
            return;
        }

        for (var entry : merge.mergedEnchantments().entrySet()) {
            Enchantment ench = byKey.get(entry.getKey());
            if (ench == null) continue;
            outMeta.addEnchant(ench, entry.getValue(), true);
        }

        AnvilView view = event.getView();
        String rename = view.getRenameText();
        if (rename != null && !rename.isBlank()) {
            outMeta.displayName(Component.text(rename));
        }

        out.setItemMeta(outMeta);
        event.setResult(out);

        int baseCost = Math.max(view.getRepairCost(), 10 + 5 * merge.appliedOverchargedCount());
        view.setMaximumRepairCost(Math.max(view.getMaximumRepairCost(), 100_000));
        view.setRepairCost(baseCost);
    }

    private static Map<String, Integer> toNormalizedMap(
        Map<Enchantment, Integer> source, Map<String, Enchantment> byKey
    ) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (var e : source.entrySet()) {
            String key = RouletteLogic.normalizeEnchantKey(e.getKey().getKey().getKey());
            byKey.put(key, e.getKey());
            map.put(key, e.getValue());
        }
        return map;
    }

    private static Map<String, RouletteLogic.EnchantmentDef> buildCatalog(Map<String, Enchantment> byKey) {
        Map<String, RouletteLogic.EnchantmentDef> catalog = new HashMap<>();
        for (var entry : byKey.entrySet()) {
            String key = entry.getKey();
            Enchantment ench = entry.getValue();
            Set<String> conflicts = new HashSet<>();
            for (var other : byKey.entrySet()) {
                if (!other.getKey().equals(key) && ench.conflictsWith(other.getValue())) {
                    conflicts.add(other.getKey());
                }
            }
            catalog.put(key, new RouletteLogic.EnchantmentDef(key, ench.getMaxLevel(), ench.isCursed(), conflicts));
        }
        return catalog;
    }
}
