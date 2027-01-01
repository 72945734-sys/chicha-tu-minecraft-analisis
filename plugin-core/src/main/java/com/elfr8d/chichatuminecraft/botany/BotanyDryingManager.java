package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Usa el Soporte de Pociones (Brewing Stand) como estación de secado:
 * - Entrada (ARRIBA, slot 3): Cogollo Fresco ({@code ctm:weed_bud})
 * - Salida (ABAJO, slots 0, 1 o 2): Cogollo Seco ({@code ctm:weed_bud_dried})
 * preservando el 100% de su genoma, color tintable, calidad visual y firma.
 *
 * Los Cogollos Secos son obligatorios para liar Porros Botánicos ({@code ctm:weed_joint}).
 */
public final class BotanyDryingManager implements Listener {

    public static final int INPUT_SLOT = 3;
    public static final int[] OUTPUT_SLOTS = {0, 1, 2};

    private static final long TICK_STEP = 5L; // 0.25 s
    private static final int MAX_VISUAL_BREWING_TICKS = 400;
    private static final int FUEL_SLOT = 4;

    private static final class DryingSession {
        final String worldName;
        final int x;
        final int y;
        final int z;
        int totalTicks;
        int remainingTicks;
        boolean started;
        long lastHintMs;

        DryingSession(String worldName, int x, int y, int z, int totalTicks) {
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.totalTicks = Math.max(20, totalTicks);
            this.remainingTicks = this.totalTicks;
            this.started = false;
            this.lastHintMs = 0L;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final ConcurrentHashMap<String, DryingSession> activeStands = new ConcurrentHashMap<>();
    private BukkitTask task;

    public BotanyDryingManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_STEP, TICK_STEP);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        activeStands.clear();
    }

    // ==================== HELPERS PUROS (JUNIT 5 TESTEABLES) ====================

    public static boolean isFreshBudId(String customId) {
        return BotanyCropRules.WEED_BUD_ID.equalsIgnoreCase(customId);
    }

    public static boolean isDriedBudId(String customId) {
        return BotanyCropRules.WEED_BUD_DRIED_ID.equalsIgnoreCase(customId);
    }

    public static boolean isAnyBotanyBudId(String customId) {
        return isFreshBudId(customId) || isDriedBudId(customId);
    }

    public static int firstAvailableOutputSlot(boolean[] occupiedLowerSlots) {
        if (occupiedLowerSlots == null) {
            return -1;
        }
        int limit = Math.min(OUTPUT_SLOTS.length, occupiedLowerSlots.length);
        for (int i = 0; i < limit; i++) {
            if (!occupiedLowerSlots[i]) {
                return OUTPUT_SLOTS[i];
            }
        }
        return -1;
    }

    public static int computeVisualBrewingTimeTicks(int remainingTicks, int totalTicks) {
        if (totalTicks <= 0 || remainingTicks <= 0) {
            return 0;
        }
        double ratio = Math.max(0.0, Math.min(1.0, (double) remainingTicks / (double) totalTicks));
        return (int) Math.round(ratio * MAX_VISUAL_BREWING_TICKS);
    }

    // ==================== INTERACCIÓN CON SOPORTE DE POCIONES ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getInventory() instanceof BrewerInventory inv)) {
            return;
        }
        BrewingStand stand = inv.getHolder();
        if (stand == null) {
            return;
        }
        if (hasValidFreshBudInInput(inv)) {
            registerStand(stand);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory() instanceof BrewerInventory brewer)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player p)) {
            return;
        }
        BrewingStand stand = brewer.getHolder();
        if (stand == null) {
            return;
        }

        int rawSlot = event.getRawSlot();
        boolean clickingTop = rawSlot >= 0 && rawSlot < brewer.getSize();
        ClickType click = event.getClick();
        Inventory clickedInv = event.getClickedInventory();
        ItemStack cursor = p.getItemOnCursor();
        ItemStack current = (clickedInv != null && event.getSlot() >= 0 && event.getSlot() < clickedInv.getSize())
            ? clickedInv.getItem(event.getSlot())
            : null;

        // Bloquear acciones de intercambio peligrosas cuando se interactúa con el Soporte de Pociones
        if (isDangerousClickType(click)) {
            boolean touchesBotany = isAnyBotanyBud(current) || isAnyBotanyBud(cursor);
            if (!touchesBotany && click == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
                touchesBotany = isAnyBotanyBud(p.getInventory().getItem(event.getHotbarButton()));
            }
            if (!touchesBotany && click == ClickType.SWAP_OFFHAND) {
                touchesBotany = isAnyBotanyBud(p.getInventory().getItemInOffHand());
            }
            if (touchesBotany || (clickingTop && isManagedSlot(rawSlot) && (isAnyBotanyBud(brewer.getItem(INPUT_SLOT)) || hasAnyBotanyBudInOutputs(brewer)))) {
                event.setCancelled(true);
                p.updateInventory();
                return;
            }
        }

        // 1. Click en el slot SUPERIOR (slot 3 = ENTRADA)
        if (clickingTop && rawSlot == INPUT_SLOT) {
            ItemStack inputNow = brewer.getItem(INPUT_SLOT);

            // Colocar 1 Cogollo Fresco arriba
            if (isValidFreshBud(cursor) && isEmpty(inputNow)) {
                if (click != ClickType.LEFT && click != ClickType.RIGHT) {
                    event.setCancelled(true);
                    return;
                }
                if (!AuthBridge.isAuthenticated(p) || !isBotanyEnabled()) {
                    event.setCancelled(true);
                    return;
                }
                event.setCancelled(true);
                ItemStack placed = cursor.clone();
                placed.setAmount(1);
                // Primero descontar del cursor real, luego escribir en el Soporte
                if (cursor.getAmount() <= 1) {
                    p.setItemOnCursor(null);
                } else {
                    ItemStack nextCursor = cursor.clone();
                    nextCursor.setAmount(cursor.getAmount() - 1);
                    p.setItemOnCursor(nextCursor);
                }
                brewer.setItem(INPUT_SLOT, placed);
                p.updateInventory();
                registerStand(stand);
                p.playSound(stand.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.BLOCKS, 0.55f, 1.0f);
                return;
            }

            // Bloquear meter Cogollo Seco arriba
            if (isDriedBud(cursor)) {
                event.setCancelled(true);
                p.sendActionBar(TextUtil.mm("<#D97706>Este cogollo ya está seco. <#4ADE80>Líalo con Papel en una mesa de crafteo."));
                return;
            }

            // Retirar Cogollo Fresco del slot superior de forma explícita y atómica
            if (isAnyBotanyBud(inputNow)) {
                event.setCancelled(true);
                if (!AuthBridge.isAuthenticated(p)) {
                    return;
                }
                if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
                    if (p.getInventory().firstEmpty() == -1) {
                        p.sendActionBar(TextUtil.mm("<#F87171>Tu inventario está lleno."));
                        return;
                    }
                    ItemStack taken = inputNow.clone();
                    brewer.setItem(INPUT_SLOT, null);
                    p.getInventory().addItem(taken);
                    p.updateInventory();
                    refreshStandState(stand);
                    return;
                }
                if ((click == ClickType.LEFT || click == ClickType.RIGHT) && isEmpty(cursor)) {
                    ItemStack taken = inputNow.clone();
                    brewer.setItem(INPUT_SLOT, null);
                    p.setItemOnCursor(taken);
                    p.updateInventory();
                    refreshStandState(stand);
                    return;
                }
                return;
            }
            return;
        }

        // 2. Click en los slots INFERIORES (slots 0, 1, 2 = SALIDA de Cogollos Secos)
        if (clickingTop && isOutputSlot(rawSlot)) {
            ItemStack slotItem = brewer.getItem(rawSlot);

            // Impedir colocar Cogollo Fresco o Seco abajo manualmente
            if (isValidFreshBud(cursor)) {
                event.setCancelled(true);
                p.sendActionBar(TextUtil.mm("<#FACC15>⬆ Coloca el Cogollo Fresco en el slot <#4ADE80>SUPERIOR <#FACC15>para secarlo."));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.1f);
                return;
            }
            if (isDriedBud(cursor)) {
                event.setCancelled(true);
                return;
            }

            // Retirar Cogollo Seco (o residual fresco) de forma explícita y atómica
            if (isAnyBotanyBud(slotItem)) {
                event.setCancelled(true);
                if (!AuthBridge.isAuthenticated(p)) {
                    return;
                }
                if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
                    if (p.getInventory().firstEmpty() == -1) {
                        p.sendActionBar(TextUtil.mm("<#F87171>Tu inventario está lleno."));
                        return;
                    }
                    ItemStack taken = slotItem.clone();
                    brewer.setItem(rawSlot, null);
                    p.getInventory().addItem(taken);
                    p.updateInventory();
                    refreshStandState(stand);
                    return;
                }
                if ((click == ClickType.LEFT || click == ClickType.RIGHT) && isEmpty(cursor)) {
                    ItemStack taken = slotItem.clone();
                    brewer.setItem(rawSlot, null);
                    p.setItemOnCursor(taken);
                    p.updateInventory();
                    refreshStandState(stand);
                    return;
                }
                return;
            }
            return;
        }

        // 3. Shift-click desde el inventario del jugador para subir 1 Cogollo Fresco al slot SUPERIOR (slot 3)
        if (!clickingTop && (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) && clickedInv != null) {
            if (isValidFreshBud(current)) {
                event.setCancelled(true);
                if (!AuthBridge.isAuthenticated(p) || !isBotanyEnabled()) {
                    return;
                }
                if (!isEmpty(brewer.getItem(INPUT_SLOT))) {
                    p.sendActionBar(TextUtil.mm("<#FACC15>El slot superior ya está ocupado."));
                    return;
                }
                int srcSlot = event.getSlot();
                ItemStack liveSrc = clickedInv.getItem(srcSlot);
                if (!isValidFreshBud(liveSrc)) {
                    return;
                }
                ItemStack placed = liveSrc.clone();
                placed.setAmount(1);
                // PRIMERO descontar del inventario real del jugador, LUEGO insertar en el Soporte
                if (liveSrc.getAmount() <= 1) {
                    clickedInv.setItem(srcSlot, null);
                } else {
                    ItemStack remaining = liveSrc.clone();
                    remaining.setAmount(liveSrc.getAmount() - 1);
                    clickedInv.setItem(srcSlot, remaining);
                }
                brewer.setItem(INPUT_SLOT, placed);
                p.updateInventory();
                registerStand(stand);
                p.playSound(stand.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.BLOCKS, 0.55f, 1.0f);
                return;
            }
            if (isDriedBud(current)) {
                event.setCancelled(true);
                return;
            }
        }

        // 4. Reevaluar si se agregó/quitó polvo de blaze
        if (clickingTop && rawSlot == FUEL_SLOT) {
            Bukkit.getScheduler().runTask(plugin, () -> refreshStandState(stand));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory() instanceof BrewerInventory brewer)) {
            return;
        }
        if (!isAnyBotanyBud(event.getOldCursor())) {
            return;
        }
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot >= 0 && rawSlot < brewer.getSize()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (!isAnyBotanyBud(event.getItem())) {
            return;
        }
        if (event.getSource() instanceof BrewerInventory || event.getDestination() instanceof BrewerInventory) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block b = event.getBlock();
        if (b.getType() == Material.BREWING_STAND) {
            activeStands.remove(standKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()));
        }
    }

    // ==================== TICK DE SECADO (ARRIBA → ABAJO, SIN SNAPSHOTS) ====================

    private void tick() {
        if (activeStands.isEmpty() || !isBotanyEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        var eco = plugin.economyConfig();
        int configuredTotalTicks = Math.max(20, (eco != null ? eco.botanyDryingSeconds() : 15) * 20);

        Iterator<Map.Entry<String, DryingSession>> it = activeStands.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, DryingSession> entry = it.next();
            DryingSession session = entry.getValue();
            World world = Bukkit.getWorld(session.worldName);
            if (world == null || !world.isChunkLoaded(session.x >> 4, session.z >> 4)) {
                continue;
            }
            Block block = world.getBlockAt(session.x, session.y, session.z);
            // BlockState VIVO (useSnapshot = false) para nunca sobrescribir ítems con snapshots obsoletos
            BlockState state = block.getState(false);
            if (!(state instanceof BrewingStand stand)) {
                it.remove();
                continue;
            }
            BrewerInventory inv = stand.getInventory();
            ItemStack input = inv.getItem(INPUT_SLOT);
            if (!isValidFreshBud(input)) {
                if (session.started) {
                    stand.setBrewingTime(0);
                }
                it.remove();
                continue;
            }

            int outSlot = findFirstEmptyOutputSlot(inv);
            if (outSlot < 0) {
                if (now - session.lastHintMs >= 5_000L) {
                    session.lastHintMs = now;
                    notifyNearbyPlayers(stand.getLocation(), "<#FACC15>⬇ Libera un espacio abajo en el Soporte de Pociones para recibir el Cogollo Seco.");
                }
                continue;
            }

            if (!session.started) {
                int fuel = stand.getFuelLevel();
                if (fuel <= 0) {
                    ItemStack fuelItem = inv.getItem(FUEL_SLOT);
                    if (fuelItem != null && fuelItem.getType() == Material.BLAZE_POWDER && fuelItem.getAmount() > 0) {
                        if (fuelItem.getAmount() <= 1) {
                            inv.setItem(FUEL_SLOT, null);
                        } else {
                            ItemStack remFuel = fuelItem.clone();
                            remFuel.setAmount(fuelItem.getAmount() - 1);
                            inv.setItem(FUEL_SLOT, remFuel);
                        }
                        fuel = 20;
                    } else {
                        if (now - session.lastHintMs >= 5_000L) {
                            session.lastHintMs = now;
                            notifyNearbyPlayers(stand.getLocation(), "<#FACC15>🔥 Añade <#FB923C>Polvo de Blaze <#FACC15>al Soporte de Pociones para secar el cogollo.");
                        }
                        continue;
                    }
                }
                stand.setFuelLevel(Math.max(0, fuel - 1));
                session.totalTicks = configuredTotalTicks;
                session.remainingTicks = configuredTotalTicks;
                session.started = true;
            }

            session.remainingTicks -= (int) TICK_STEP;
            Location fxLoc = stand.getLocation().add(0.5, 1.05, 0.5);
            if (session.remainingTicks > 0) {
                int visual = computeVisualBrewingTimeTicks(session.remainingTicks, session.totalTicks);
                stand.setBrewingTime(visual);
                world.spawnParticle(Particle.SMOKE, fxLoc, 2, 0.14, 0.10, 0.14, 0.01);
                if (session.remainingTicks % 20 == 0) {
                    world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, fxLoc, 1, 0.10, 0.12, 0.10, 0.01);
                }
                continue;
            }

            // ¡Secado completado! Revalidar en vivo entrada + salida, consumir ARRIBA primero, entregar ABAJO después.
            ItemStack liveInput = inv.getItem(INPUT_SLOT);
            Optional<BotanyGenome> genomeOpt = isValidFreshBud(liveInput) ? BotanyMetadata.readGenome(liveInput) : Optional.empty();
            int liveOutSlot = findFirstEmptyOutputSlot(inv);
            if (genomeOpt.isEmpty() || liveOutSlot < 0) {
                stand.setBrewingTime(0);
                it.remove();
                continue;
            }

            if (liveInput.getAmount() <= 1) {
                inv.setItem(INPUT_SLOT, null);
            } else {
                ItemStack remainingInput = liveInput.clone();
                remainingInput.setAmount(liveInput.getAmount() - 1);
                inv.setItem(INPUT_SLOT, remainingInput);
            }
            inv.setItem(liveOutSlot, BotanyCropManager.buildDriedBudItem(genomeOpt.get()));
            stand.setBrewingTime(0);
            it.remove();

            world.playSound(fxLoc, Sound.BLOCK_BREWING_STAND_BREW, SoundCategory.BLOCKS, 0.8f, 1.25f);
            world.playSound(fxLoc, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.35f, 1.4f);
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, fxLoc, 6, 0.22, 0.18, 0.22, 0.015);
            notifyNearbyPlayers(stand.getLocation(), "<#D97706>🔥 ¡Secado completo! <#4ADE80>Recoge tu Cogollo Seco abajo (líalo con Papel).");
        }
    }

    private void registerStand(BrewingStand stand) {
        String key = standKey(stand.getWorld().getName(), stand.getX(), stand.getY(), stand.getZ());
        int totalTicks = Math.max(20, (plugin.economyConfig() != null ? plugin.economyConfig().botanyDryingSeconds() : 15) * 20);
        activeStands.computeIfAbsent(key, k -> new DryingSession(stand.getWorld().getName(), stand.getX(), stand.getY(), stand.getZ(), totalTicks));
    }

    private void refreshStandState(BrewingStand stand) {
        if (stand == null) {
            return;
        }
        BlockState liveState = stand.getBlock().getState(false);
        if (!(liveState instanceof BrewingStand liveStand)) {
            activeStands.remove(standKey(stand.getWorld().getName(), stand.getX(), stand.getY(), stand.getZ()));
            return;
        }
        String key = standKey(liveStand.getWorld().getName(), liveStand.getX(), liveStand.getY(), liveStand.getZ());
        if (hasValidFreshBudInInput(liveStand.getInventory())) {
            registerStand(liveStand);
        } else {
            DryingSession removed = activeStands.remove(key);
            if (removed != null && removed.started) {
                liveStand.setBrewingTime(0);
            }
        }
    }

    private boolean isBotanyEnabled() {
        var eco = plugin.economyConfig();
        return eco != null && eco.botanyEnabled();
    }

    private static boolean hasValidFreshBudInInput(BrewerInventory inv) {
        return isValidFreshBud(inv.getItem(INPUT_SLOT));
    }

    private static boolean hasAnyBotanyBudInOutputs(BrewerInventory inv) {
        for (int slot : OUTPUT_SLOTS) {
            if (isAnyBotanyBud(inv.getItem(slot))) {
                return true;
            }
        }
        return false;
    }

    private static int findFirstEmptyOutputSlot(BrewerInventory inv) {
        boolean[] occupied = new boolean[OUTPUT_SLOTS.length];
        for (int i = 0; i < OUTPUT_SLOTS.length; i++) {
            occupied[i] = !isEmpty(inv.getItem(OUTPUT_SLOTS[i]));
        }
        return firstAvailableOutputSlot(occupied);
    }

    private static boolean isOutputSlot(int slot) {
        return slot == 0 || slot == 1 || slot == 2;
    }

    private static boolean isManagedSlot(int slot) {
        return slot == INPUT_SLOT || isOutputSlot(slot);
    }

    private static boolean isDangerousClickType(ClickType click) {
        return click == ClickType.NUMBER_KEY
            || click == ClickType.SWAP_OFFHAND
            || click == ClickType.DOUBLE_CLICK
            || click == ClickType.DROP
            || click == ClickType.CONTROL_DROP
            || click == ClickType.MIDDLE
            || click == ClickType.CREATIVE;
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private static boolean isValidFreshBud(ItemStack item) {
        if (isEmpty(item)) {
            return false;
        }
        return isFreshBudId(ItemUtil.getCustomId(item)) && BotanyMetadata.readGenome(item).isPresent();
    }

    private static boolean isDriedBud(ItemStack item) {
        if (isEmpty(item)) {
            return false;
        }
        return isDriedBudId(ItemUtil.getCustomId(item));
    }

    private static boolean isAnyBotanyBud(ItemStack item) {
        if (isEmpty(item)) {
            return false;
        }
        return isAnyBotanyBudId(ItemUtil.getCustomId(item));
    }

    private static void notifyNearbyPlayers(Location loc, String mm) {
        World w = loc.getWorld();
        if (w == null) return;
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= 8.0 * 8.0) {
                p.sendActionBar(TextUtil.mm(mm));
            }
        }
    }

    private static String standKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }
}
