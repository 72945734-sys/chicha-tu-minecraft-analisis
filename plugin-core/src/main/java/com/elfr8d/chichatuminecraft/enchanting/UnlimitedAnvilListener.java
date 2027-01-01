package com.elfr8d.chichatuminecraft.enchanting;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.GameMode;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.view.AnvilView;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Global unlimited anvil level cap (>= 40 levels allowed) plus virtual
 * wear-free "Yunque Arcano" opened from the Mesa de Desencanto Arcano.
 */
public final class UnlimitedAnvilListener implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, AnvilView> activeArcaneAnvils = new ConcurrentHashMap<>();

    public UnlimitedAnvilListener(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void openArcaneAnvil(Player player) {
        if (player == null || !player.isOnline()) return;
        AnvilView view = MenuType.ANVIL.builder()
            .title(TextUtil.mm("<#C084FC><bold>⚒ Yunque Arcano</bold> <#94A3B8>(Sin Desgaste)"))
            .checkReachable(false)
            .build(player);
        view.setMaximumRepairCost(ArcaneDisenchantMath.UNLIMITED_ANVIL_CAP);
        activeArcaneAnvils.put(player.getUniqueId(), view);
        view.open();
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.5f, 1.25f);
    }

    public boolean isArcaneAnvil(UUID playerId, AnvilView view) {
        if (playerId == null || view == null) return false;
        return activeArcaneAnvils.get(playerId) == view;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getView() instanceof AnvilView anvilView) {
            anvilView.setMaximumRepairCost(ArcaneDisenchantMath.UNLIMITED_ANVIL_CAP);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        AnvilView view = event.getView();
        view.setMaximumRepairCost(ArcaneDisenchantMath.UNLIMITED_ANVIL_CAP);

        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) {
            return;
        }
        if (!(view.getPlayer() instanceof Player player)) {
            return;
        }

        boolean arcane = isArcaneAnvil(player.getUniqueId(), view);
        int leftPenalty = 0;
        int rightPenalty = 0;

        if (arcane) {
            AnvilInventory inv = event.getInventory();
            leftPenalty = getRepairCost(inv.getFirstItem());
            rightPenalty = getRepairCost(inv.getSecondItem());
            int stripped = ArcaneDisenchantMath.computeArcaneAnvilXpCost(
                view.getRepairCost(),
                leftPenalty,
                rightPenalty
            );
            view.setRepairCost(stripped);

            ItemStack cleanOut = result.clone();
            ItemMeta meta = cleanOut.getItemMeta();
            if (meta instanceof Repairable rep) {
                rep.setRepairCost(0);
                cleanOut.setItemMeta(meta);
                event.setResult(cleanOut);
            }
        }

        int finalCost = view.getRepairCost();
        if (finalCost >= 40) {
            boolean creative = player.getGameMode() == GameMode.CREATIVE;
            int level = player.getLevel();
            if (creative || level >= finalCost) {
                String label = arcane ? "Yunque Arcano" : "Costo real del yunque";
                player.sendActionBar(TextUtil.mm(
                    "<#4ADE80>⚒ " + label + ": <#FACC15>" + finalCost + " niveles "
                        + "<#CBD5E1>(Tienes: " + (creative ? "∞" : level) + ") — <#4ADE80>¡Puedes retirar el ítem!"
                ));
            } else {
                int missing = finalCost - level;
                player.sendActionBar(TextUtil.mm(
                    "<#F87171>✖ Costo real del yunque: <#FACC15>" + finalCost + " niveles "
                        + "<#CBD5E1>(Te faltan <#F87171>" + missing + "<#CBD5E1> niveles)"
                ));
            }
        } else if (arcane && (leftPenalty + rightPenalty) > 0) {
            player.sendActionBar(TextUtil.mm(
                "<#C084FC>⚒ Yunque Arcano: <#4ADE80>0 desgaste aplicado "
                    + "<#CBD5E1>· Costo real: <#FACC15>" + finalCost + " niveles"
            ));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArcaneAnvilClick(InventoryClickEvent event) {
        if (!(event.getView() instanceof AnvilView view)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!isArcaneAnvil(player.getUniqueId(), view)) return;
        if (event.getRawSlot() != 2) return;

        ItemStack result = view.getTopInventory().getItem(2);
        if (result == null || result.getType().isAir()) return;

        int sorcLvl = getJobLevelSafe(player.getUniqueId(), JobManager.SORCERER_JOB_ID);
        int bsLvl = getJobLevelSafe(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        double fee = ArcaneDisenchantMath.computeArcaneAnvilFee(
            sorcLvl, bsLvl, plugin.economyConfig().arcaneDisenchantPricing()
        );

        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        int xpCost = view.getRepairCost();
        if (!creative && player.getLevel() < xpCost) {
            event.setCancelled(true);
            player.sendMessage(TextUtil.msg(
                "<#F87171>✖ Necesitas <#FACC15>" + xpCost + " niveles <#F87171>de XP (tienes " + player.getLevel() + ")."
            ));
            return;
        }

        if (fee > 0.0) {
            if (!canReceiveResult(event, player, result)) {
                return;
            }
            if (!plugin.eco().has(player, fee)) {
                event.setCancelled(true);
                player.sendMessage(TextUtil.msg(
                    "<#F87171>✖ Necesitas <#FACC15>" + TextUtil.formatSoles(fee) + " <#F87171>para usar el Yunque Arcano."
                ));
                return;
            }
            if (!plugin.eco().withdraw(player, fee)) {
                event.setCancelled(true);
                player.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo procesar el cobro de " + TextUtil.formatSoles(fee) + "."));
                return;
            }
            if (plugin.tinka() != null) {
                plugin.tinka().recordServiceFee(player, fee);
            }
        }

        player.getWorld().spawnParticle(
            Particle.ENCHANT,
            player.getLocation().add(0.0, 1.15, 0.0),
            18,
            0.35, 0.35, 0.35,
            0.5
        );
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (event.getView() instanceof AnvilView view) {
            activeArcaneAnvils.remove(player.getUniqueId(), view);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        activeArcaneAnvils.remove(event.getPlayer().getUniqueId());
    }

    public void shutdown() {
        activeArcaneAnvils.clear();
    }

    private int getJobLevelSafe(UUID uuid, String jobId) {
        return plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, jobId) : 0;
    }

    private static int getRepairCost(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return 0;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Repairable rep && rep.hasRepairCost()) {
            return Math.max(0, rep.getRepairCost());
        }
        return 0;
    }

    private static boolean canReceiveResult(InventoryClickEvent event, Player player, ItemStack result) {
        if (event.isShiftClick()) {
            for (ItemStack slot : player.getInventory().getStorageContents()) {
                if (slot == null || slot.getType().isAir()) return true;
                if (slot.isSimilar(result) && slot.getAmount() + result.getAmount() <= slot.getMaxStackSize()) {
                    return true;
                }
            }
            return false;
        }
        ItemStack cursor = event.getCursor();
        if (cursor == null || cursor.getType().isAir()) return true;
        return cursor.isSimilar(result) && cursor.getAmount() + result.getAmount() <= cursor.getMaxStackSize();
    }
}
