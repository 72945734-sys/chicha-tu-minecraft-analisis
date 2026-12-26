package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Preventive guard ensuring forge-exclusive custom weapons, armors, and tools
 * can NEVER be crafted on vanilla crafting or smithing tables, even if a stale
 * recipe remains loaded. Equipping and using forged gear remains open to all players.
 */
public final class ForgeCraftGuardListener implements Listener {

    /**
     * Pure helper for JUnit 5: returns true when a custom item ID is exclusive to
     * the Blacksmith Forge Station and must be blocked on vanilla crafting tables.
     */
    public static boolean shouldBlockVanillaCraft(String resultCustomId) {
        return ForgeRecipeCatalog.isForgeExclusiveItem(resultCustomId);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareItemCraft(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType().isAir()) return;
        String customId = ItemUtil.getCustomId(result);
        if (shouldBlockVanillaCraft(customId)) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        String customId = ItemUtil.getCustomId(result);
        if (shouldBlockVanillaCraft(customId)) {
            event.setResult(null);
        }
    }
}
