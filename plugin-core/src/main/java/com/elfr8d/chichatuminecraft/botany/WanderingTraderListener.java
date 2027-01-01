package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Inyecta una oferta garantizada de Semilla Silvestre ({@code ctm:weed_seed})
 * en el índice 0 de cada {@link WanderingTrader} que aparece en el mundo.
 */
public final class WanderingTraderListener implements Listener {

    private static final NamespacedKey KEY_TRADER_INJECTED = new NamespacedKey("ctm", "botany_trader_injected");

    private final ChichaTuMinecraftCore plugin;

    public WanderingTraderListener(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWanderingTraderSpawn(CreatureSpawnEvent event) {
        if (!(event.getEntity() instanceof WanderingTrader trader)) {
            return;
        }
        injectWildSeedRecipe(trader);
    }

    public boolean injectWildSeedRecipe(WanderingTrader trader) {
        if (trader == null) {
            return false;
        }
        EconomyConfig eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            return false;
        }
        if (trader.getPersistentDataContainer().has(KEY_TRADER_INJECTED, PersistentDataType.BYTE)) {
            return false;
        }

        List<MerchantRecipe> current = trader.getRecipes();
        for (MerchantRecipe existing : current) {
            if (BotanyMetadata.hasBotanyMetadata(existing.getResult())) {
                trader.getPersistentDataContainer().set(KEY_TRADER_INJECTED, PersistentDataType.BYTE, (byte) 1);
                return false;
            }
        }

        int offerCount = BotanyCropRules.rollTraderOfferCount(
            eco.botanyTraderMinOffers(),
            eco.botanyTraderMaxOffers(),
            ThreadLocalRandom.current()
        );
        List<MerchantRecipe> updated = new ArrayList<>(current.size() + offerCount);
        for (int i = 0; i < offerCount; i++) {
            updated.add(buildWildSeedRecipe(eco));
        }
        updated.addAll(current);
        trader.setRecipes(updated);
        trader.getPersistentDataContainer().set(KEY_TRADER_INJECTED, PersistentDataType.BYTE, (byte) 1);
        return true;
    }

    public MerchantRecipe buildWildSeedRecipe(EconomyConfig eco) {
        int cost = BotanyCropRules.rollTraderEmeraldCost(
            eco.botanyTraderEmeraldMin(),
            eco.botanyTraderEmeraldMax(),
            ThreadLocalRandom.current()
        );
        int maxUses = Math.max(1, eco.botanyTraderMaxUses());
        BotanyGenome wildGenome = BotanyGeneticsMath.rollWildSeed(ThreadLocalRandom.current());
        ItemStack seed = BotanyCropManager.buildSeedItem(wildGenome);

        MerchantRecipe recipe = new MerchantRecipe(seed, 0, maxUses, true, 2, 0.0f);
        recipe.addIngredient(new ItemStack(Material.EMERALD, cost));
        return recipe;
    }
}
