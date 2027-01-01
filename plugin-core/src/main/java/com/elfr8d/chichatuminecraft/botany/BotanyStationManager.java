package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.property.Property;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Estaciones físicas interactivas de Botánica y Herrería:
 * - {@code ctm:amethyst_composter}: acepta semillas, cogollos frescos y cogollos secos
 *   (5 ítems -> suelta 2× Polvo de Hueso de Amatista y se vacía).
 * - {@code ctm:genetics_table}: abre el Laboratorio Genético ({@link BotanyGuiManager#openLab}).
 * - {@code ctm:blacksmith_station}: abre la Estación del Herrero ({@code ForgeGuiManager#openForgeHome}).
 */
public final class BotanyStationManager implements Listener {

    public static final String AMETHYST_COMPOSTER_ID = "ctm:amethyst_composter";
    public static final String GENETICS_TABLE_ID = "ctm:genetics_table";
    public static final String BLACKSMITH_STATION_ID = "ctm:blacksmith_station";

    public static final int MAX_VISUAL_LEVEL = 4;

    public record ComposterStepResult(int nextVisualLevel, boolean completed) {}

    private final ChichaTuMinecraftCore plugin;

    public BotanyStationManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    // ==================== HELPERS PUROS (JUNIT 5 TESTEABLES) ====================

    public static boolean isCompostableBotanyItemId(String customId) {
        if (customId == null || customId.isBlank()) {
            return false;
        }
        return BotanyCropRules.WEED_SEED_ID.equalsIgnoreCase(customId)
            || BotanyCropRules.WEED_BUD_ID.equalsIgnoreCase(customId)
            || BotanyCropRules.WEED_BUD_DRIED_ID.equalsIgnoreCase(customId);
    }

    public static ComposterStepResult computeNextComposterStep(int currentLevel, int itemsPerFill) {
        int threshold = Math.max(1, itemsPerFill);
        int next = Math.max(0, currentLevel) + 1;
        if (next >= threshold) {
            return new ComposterStepResult(0, true);
        }
        return new ComposterStepResult(Math.min(MAX_VISUAL_LEVEL, next), false);
    }

    // ==================== INTERACCIÓN ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return;
        }
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) {
            return;
        }

        Block clicked = event.getClickedBlock();
        ImmutableBlockState state = getCustomBlockStateSafe(clicked);
        if (state == null) {
            return;
        }
        String blockId = state.owner().value().id().asString();

        if (GENETICS_TABLE_ID.equals(blockId)) {
            event.setCancelled(true);
            if (plugin.botanyGui() != null) {
                plugin.botanyGui().openLab(p);
            }
            return;
        }

        if (BLACKSMITH_STATION_ID.equals(blockId)) {
            event.setCancelled(true);
            if (plugin.forgeGui() != null) {
                plugin.forgeGui().openForgeHome(p);
            }
            return;
        }

        if (AMETHYST_COMPOSTER_ID.equals(blockId)) {
            handleComposterInteract(event, p, clicked, state);
        }
    }

    private void handleComposterInteract(
        PlayerInteractEvent event,
        Player p,
        Block block,
        ImmutableBlockState currentState
    ) {
        ItemStack hand = event.getItem();
        if (hand == null || hand.getType().isAir()) {
            int level = readLevelProperty(currentState);
            EconomyConfig eco = plugin.economyConfig();
            int perFill = eco != null ? eco.botanyComposterItemsPerFill() : 5;
            p.sendActionBar(TextUtil.mm("<#C084FC>Compostador de Amatista: <#FACC15>" + level + "/" + perFill
                + " <#94A3B8>(usa semillas, cogollos frescos o secos)."));
            return;
        }

        String customId = ItemUtil.getCustomId(hand);
        if (!isCompostableBotanyItemId(customId)) {
            return;
        }

        event.setCancelled(true);
        if (!plugin.wg().canBuild(p, block.getLocation())) {
            p.sendMessage(TextUtil.msg("<#F87171>No tienes permiso para usar este Compostador aquí."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return;
        }

        EconomyConfig eco = plugin.economyConfig();
        int itemsPerFill = eco != null ? eco.botanyComposterItemsPerFill() : 5;
        int amethystOutput = eco != null ? eco.botanyComposterAmethystOutput() : 2;

        int currentLevel = readLevelProperty(currentState);
        ComposterStepResult step = computeNextComposterStep(currentLevel, itemsPerFill);

        if (p.getGameMode() != GameMode.CREATIVE) {
            hand.setAmount(hand.getAmount() - 1);
        }

        setComposterLevel(block.getLocation(), currentState.owner().value(), step.nextVisualLevel());

        Location fxLoc = block.getLocation().add(0.5, 1.05, 0.5);
        World w = block.getWorld();
        Particle.DustOptions amethystDust = new Particle.DustOptions(Color.fromRGB(0xC084FC), 1.15f);

        if (step.completed()) {
            ItemStack reward = ItemUtil.buildItem(BotanyCropRules.AMETHYST_BONEMEAL_ID, amethystOutput);
            if (reward != null && !reward.getType().isAir()) {
                w.dropItemNaturally(fxLoc, reward);
            }
            w.spawnParticle(Particle.DUST, fxLoc, 16, 0.35, 0.25, 0.35, 0.0, amethystDust);
            w.spawnParticle(Particle.END_ROD, fxLoc, 8, 0.28, 0.28, 0.28, 0.02);
            w.playSound(fxLoc, Sound.BLOCK_COMPOSTER_READY, SoundCategory.BLOCKS, 0.9f, 1.1f);
            w.playSound(fxLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.95f, 1.25f);
            p.sendActionBar(TextUtil.mm("<#C084FC>✨ ¡Compostador lleno! Obtuviste <#FACC15>"
                + amethystOutput + "× Polvo de Hueso de Amatista<#C084FC>."));
        } else {
            w.spawnParticle(Particle.COMPOSTER, fxLoc, 8, 0.28, 0.15, 0.28, 0.0);
            w.spawnParticle(Particle.DUST, fxLoc, 6, 0.25, 0.18, 0.25, 0.0, amethystDust);
            w.playSound(fxLoc, Sound.BLOCK_COMPOSTER_FILL_SUCCESS, SoundCategory.BLOCKS, 0.85f, 1.15f);
            p.sendActionBar(TextUtil.mm("<#C084FC>💜 Compostador de Amatista: <#FACC15>"
                + step.nextVisualLevel() + "/" + itemsPerFill));
        }
    }

    private static ImmutableBlockState getCustomBlockStateSafe(Block b) {
        try {
            if (!CraftEngineBlocks.isCustomBlock(b)) {
                return null;
            }
            return CraftEngineBlocks.getCustomBlockState(b);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int readLevelProperty(ImmutableBlockState state) {
        if (state == null) {
            return 0;
        }
        try {
            BlockDefinition def = state.owner().value();
            if (!def.hasProperty("level")) {
                return 0;
            }
            Property<?> prop = def.getProperty("level");
            Object val = state.get(prop);
            if (val instanceof Number n) {
                return n.intValue();
            }
            if (val != null) {
                return Integer.parseInt(val.toString());
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static void setComposterLevel(Location loc, BlockDefinition def, int level) {
        if (loc == null || def == null) {
            return;
        }
        try {
            if (def.hasProperty("level")) {
                Property<?> prop = def.getProperty("level");
                CompoundTag nbt = new CompoundTag();
                prop.createOptionalTag(String.valueOf(level)).ifPresent(tag -> nbt.put(prop.name(), tag));
                ImmutableBlockState nextState = def.getBlockState(nbt);
                if (nextState != null) {
                    CraftEngineBlocks.place(loc, nextState, false);
                    return;
                }
            }
            CraftEngineBlocks.place(loc, def.id(), false);
        } catch (Throwable ignored) {
        }
    }
}
