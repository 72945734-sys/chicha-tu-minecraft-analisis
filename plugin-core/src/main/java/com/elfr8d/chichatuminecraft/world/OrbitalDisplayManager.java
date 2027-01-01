package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.OrbitalDisplayRepository;
import com.elfr8d.chichatuminecraft.db.OrbitalDisplayRepository.OrbitalDisplayRecord;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitPlane;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitPreset;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitRadius;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.OrbitSpeed;
import com.elfr8d.chichatuminecraft.world.OrbitalDisplayMath.SlotConfig;
import net.kyori.adventure.text.Component;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockPlaceEvent;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor runtime del Expositor Giratorio Configurable ({@code ctm:orbital_display_pedestal}).
 * Animación por interpolación GPU de {@link ItemDisplay} cada 6 ticks (sin {@code teleport()}),
 * hibernación automática sin jugadores cercanos y persistencia atómica en SQLite.
 */
public final class OrbitalDisplayManager implements Listener {

    private static final double ACTIVE_RANGE_SQ = 26.0 * 26.0;
    private static final int CHUNK_SCAN_RADIUS = 2;
    private static final float DISPLAY_SCALE = 0.48f;
    private static final float DISPLAY_VIEW_RANGE = 0.38f;
    private static final double ORBIT_CENTER_Y_OFFSET = 1.42;

    private static final int[] GUI_ITEM_SLOTS = {10, 11, 12, 13, 14, 15};
    private static final int[] GUI_PLANE_SLOTS = {19, 20, 21, 22, 23, 24};
    private static final int[] GUI_ORBIT_SLOTS = {28, 29, 30, 31, 32, 33};

    private record PosKey(String world, int x, int y, int z) {
        String chunkKey() {
            return world + ":" + Math.floorDiv(x, 16) + ":" + Math.floorDiv(z, 16);
        }
    }

    private static final class LivePedestal {
        final PosKey key;
        final UUID ownerUuid;
        String ownerName;
        List<SlotConfig> slots;
        final ItemDisplay[] entities = new ItemDisplay[OrbitalDisplayMath.MAX_SLOTS];

        LivePedestal(PosKey key, UUID ownerUuid, String ownerName, List<SlotConfig> slots) {
            this.key = key;
            this.ownerUuid = ownerUuid;
            this.ownerName = ownerName != null ? ownerName : "";
            this.slots = OrbitalDisplayMath.normalizeSlots(slots);
        }

        boolean hasAnyItem() {
            for (SlotConfig s : slots) {
                if (!s.isEmpty()) return true;
            }
            return false;
        }

        synchronized void despawnEntities() {
            for (int i = 0; i < entities.length; i++) {
                ItemDisplay d = entities[i];
                entities[i] = null;
                if (d != null) {
                    try {
                        if (d.isValid()) d.remove();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private static final class PedestalGuiHolder implements InventoryHolder {
        final PosKey key;
        Inventory inv;

        PedestalGuiHolder(PosKey key) {
            this.key = key;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final OrbitalDisplayRepository repo;
    private final Map<PosKey, LivePedestal> pedestals = new ConcurrentHashMap<>();
    private final Map<String, Set<PosKey>> byChunk = new ConcurrentHashMap<>();
    private BukkitTask animTask;
    private long tickAccum = 0L;

    public OrbitalDisplayManager(ChichaTuMinecraftCore plugin, OrbitalDisplayRepository repo) {
        this.plugin = plugin;
        this.repo = repo;
    }

    public void start() {
        stop();
        if (repo != null) {
            for (OrbitalDisplayRecord rec : repo.listAll()) {
                PosKey key = new PosKey(rec.world(), rec.x(), rec.y(), rec.z());
                LivePedestal lp = new LivePedestal(key, rec.ownerUuid(), rec.ownerName(), OrbitalDisplayMath.decodeSlots(rec.slotsData()));
                indexPedestal(lp);
            }
        }
        int step = OrbitalDisplayMath.INTERPOLATION_TICKS;
        this.animTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAnimations, step, step);
    }

    public void stop() {
        if (animTask != null) {
            animTask.cancel();
            animTask = null;
        }
        for (LivePedestal lp : pedestals.values()) {
            lp.despawnEntities();
        }
        pedestals.clear();
        byChunk.clear();
    }

    // ==================== COLOCACIÓN Y RUPTURA ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(CustomBlockPlaceEvent event) {
        if (!OrbitalDisplayMath.PEDESTAL_BLOCK_ID.equals(event.customBlock().id().asString())) {
            return;
        }
        Player p = event.player();
        Location loc = event.location();
        World w = loc.getWorld();
        if (p == null || w == null) return;

        if (plugin.isRinconada(w)) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>✖ No puedes colocar Expositores Giratorios en La Rinconada (la dimensión se reinicia a diario)."));
            return;
        }

        PosKey key = new PosKey(w.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        Set<PosKey> inChunk = byChunk.get(key.chunkKey());
        if (inChunk != null && inChunk.size() >= OrbitalDisplayMath.MAX_PER_CHUNK && !inChunk.contains(key)) {
            event.setCancelled(true);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            p.sendActionBar(TextUtil.mm("<#F87171>✖ Límite alcanzado: máx. " + OrbitalDisplayMath.MAX_PER_CHUNK + " Expositores por chunk."));
            return;
        }

        if (!p.hasPermission("ctm.admin")) {
            int rankLvl = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();
            int maxAllowed = OrbitalDisplayMath.maxDisplaysForRank(rankLvl);
            int owned = countOwnedInMemory(p.getUniqueId());
            if (owned >= maxAllowed) {
                event.setCancelled(true);
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
                p.sendMessage(TextUtil.msg("<#F87171>✖ Alcanzaste tu límite de <#FACC15>" + maxAllowed
                    + " <#F87171>Expositores Giratorios (sube en <#38BDF8>/rangos <#F87171>para ampliar)."));
                return;
            }
        }

        LivePedestal lp = new LivePedestal(key, p.getUniqueId(), p.getName(), OrbitalDisplayMath.createDefaultSlots());
        indexPedestal(lp);
        persist(lp);
        w.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.9f, 1.25f);
        p.sendActionBar(TextUtil.mm("<#38BDF8>✦ Expositor Giratorio colocado · <#CBD5E1>Clic Der. con ítem o vacío para configurar."));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCustomBreak(CustomBlockBreakEvent event) {
        if (!OrbitalDisplayMath.PEDESTAL_BLOCK_ID.equals(event.customBlock().id().asString())) {
            return;
        }
        Location loc = event.location();
        if (loc.getWorld() == null) return;
        PosKey key = new PosKey(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        LivePedestal lp = pedestals.get(key);
        if (lp == null) return;

        Player breaker = event.player() != null ? Bukkit.getPlayer(event.player().uuid()) : null;
        if (breaker != null && !canManage(breaker, lp)) {
            event.setCancelled(true);
            breaker.sendActionBar(TextUtil.mm("<#F87171>🔒 Solo el dueño (<#FACC15>" + lp.ownerName + "<#F87171>) puede retirar este Expositor."));
            return;
        }
        removeAndRefundPedestal(key, breaker);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVanillaBreakFallback(BlockBreakEvent event) {
        Block b = event.getBlock();
        PosKey key = new PosKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        LivePedestal lp = pedestals.get(key);
        if (lp == null) return;
        if (!canManage(event.getPlayer(), lp)) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(TextUtil.mm("<#F87171>🔒 Solo el dueño (<#FACC15>" + lp.ownerName + "<#F87171>) puede retirar este Expositor."));
            return;
        }
        removeAndRefundPedestal(key, event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> pedestals.containsKey(new PosKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ())));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> pedestals.containsKey(new PosKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ())));
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        String cKey = event.getWorld().getName() + ":" + event.getChunk().getX() + ":" + event.getChunk().getZ();
        Set<PosKey> keys = byChunk.get(cKey);
        if (keys == null) return;
        for (PosKey key : keys) {
            LivePedestal lp = pedestals.get(key);
            if (lp != null) lp.despawnEntities();
        }
    }

    // ==================== INTERACCIÓN Y MENÚ GUI ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null || !isPedestalBlock(clicked)) {
            return;
        }
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) {
            return;
        }
        event.setCancelled(true);

        PosKey key = new PosKey(clicked.getWorld().getName(), clicked.getX(), clicked.getY(), clicked.getZ());
        LivePedestal lp = pedestals.computeIfAbsent(key, k -> {
            LivePedestal created = new LivePedestal(k, p.getUniqueId(), p.getName(), OrbitalDisplayMath.createDefaultSlots());
            byChunk.computeIfAbsent(k.chunkKey(), ck -> ConcurrentHashMap.newKeySet()).add(k);
            persist(created);
            return created;
        });

        if (!canManage(p, lp)) {
            p.sendActionBar(TextUtil.mm("<#38BDF8>✦ Expositor Giratorio de <#FACC15>"
                + (lp.ownerName.isBlank() ? "otro jugador" : lp.ownerName)));
            return;
        }

        ItemStack hand = event.getItem();
        if (!p.isSneaking() && hand != null && !hand.getType().isAir()) {
            if (tryInsertOneItem(p, lp, hand)) {
                return;
            }
        }
        openConfigGui(p, lp);
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof PedestalGuiHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p)) return;

        LivePedestal lp = pedestals.get(holder.key);
        if (lp == null || !canManage(p, lp)) {
            p.closeInventory();
            return;
        }

        int raw = event.getRawSlot();
        // Clic en el inventario propio inferior -> insertar 1 unidad en la primera ranura libre
        if (raw >= 54) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && !clicked.getType().isAir() && tryInsertOneItem(p, lp, clicked)) {
                renderGui(holder.inv, lp);
            }
            return;
        }

        for (int i = 0; i < OrbitalDisplayMath.MAX_SLOTS; i++) {
            if (raw == GUI_ITEM_SLOTS[i]) {
                withdrawSingleSlot(p, lp, i);
                renderGui(holder.inv, lp);
                return;
            }
            if (raw == GUI_PLANE_SLOTS[i]) {
                updateSlotConfig(lp, i, lp.slots.get(i).withPlane(lp.slots.get(i).plane().next()));
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.3f);
                renderGui(holder.inv, lp);
                return;
            }
            if (raw == GUI_ORBIT_SLOTS[i]) {
                SlotConfig cur = lp.slots.get(i);
                SlotConfig next = event.isRightClick()
                    ? cur.withSpeed(cur.speed().next())
                    : cur.withRadius(cur.radius().next());
                updateSlotConfig(lp, i, next);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.15f);
                renderGui(holder.inv, lp);
                return;
            }
        }

        switch (raw) {
            case 45 -> p.closeInventory();
            case 47 -> applyGuiPreset(p, holder.inv, lp, OrbitPreset.SOLAR_RING);
            case 48 -> applyGuiPreset(p, holder.inv, lp, OrbitPreset.ATOM_CROSS);
            case 49 -> applyGuiPreset(p, holder.inv, lp, OrbitPreset.GYROSCOPE);
            case 50 -> applyGuiPreset(p, holder.inv, lp, OrbitPreset.CROWN_VERTICAL);
            case 53 -> {
                withdrawAllSlots(p, lp);
                renderGui(holder.inv, lp);
            }
            default -> {}
        }
    }

    // ==================== LÓGICA DE SLOTS Y RENDER GUI ====================

    private boolean tryInsertOneItem(Player p, LivePedestal lp, ItemStack sourceStack) {
        String cid = ItemUtil.getCustomId(sourceStack);
        if (OrbitalDisplayMath.isDisallowedMaterialName(sourceStack.getType().name())
            || com.elfr8d.chichatuminecraft.forging.ExpandedShulkerMath.isExpandedShulkerId(cid)) {
            p.sendActionBar(TextUtil.mm("<#F87171>✖ No puedes colocar Shulker Boxes dentro de un Expositor."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return false;
        }
        int freeIdx = -1;
        for (int i = 0; i < OrbitalDisplayMath.MAX_SLOTS; i++) {
            if (lp.slots.get(i).isEmpty()) {
                freeIdx = i;
                break;
            }
        }
        if (freeIdx < 0) {
            return false;
        }
        String b64 = ItemUtil.serializeBase64(sourceStack.asOne());
        if (b64.isEmpty()) return false;

        if (p.getGameMode() != GameMode.CREATIVE) {
            sourceStack.setAmount(sourceStack.getAmount() - 1);
        }
        updateSlotConfig(lp, freeIdx, lp.slots.get(freeIdx).withItem(b64));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.85f, 1.2f + freeIdx * 0.06f);
        p.sendActionBar(TextUtil.mm("<#4ADE80>✦ Objeto añadido a la ranura #" + (freeIdx + 1)
            + " <#94A3B8>(" + lp.slots.get(freeIdx).plane().label() + ")."));
        return true;
    }

    private void withdrawSingleSlot(Player p, LivePedestal lp, int slotIdx) {
        SlotConfig cur = lp.slots.get(slotIdx);
        if (cur.isEmpty()) return;
        ItemStack restored = ItemUtil.deserializeBase64(cur.itemBase64());
        updateSlotConfig(lp, slotIdx, cur.withItem(""));
        if (restored != null) {
            deliverOrMailbox(lp.ownerUuid, p, restored);
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.15f);
        }
    }

    private void withdrawAllSlots(Player p, LivePedestal lp) {
        List<ItemStack> toReturn = new ArrayList<>();
        List<SlotConfig> cleared = new ArrayList<>(OrbitalDisplayMath.MAX_SLOTS);
        for (SlotConfig sc : lp.slots) {
            if (!sc.isEmpty()) {
                ItemStack st = ItemUtil.deserializeBase64(sc.itemBase64());
                if (st != null) toReturn.add(st);
            }
            cleared.add(sc.withItem(""));
        }
        lp.slots = List.copyOf(cleared);
        lp.despawnEntities();
        persist(lp);
        for (ItemStack st : toReturn) {
            deliverOrMailbox(lp.ownerUuid, p, st);
        }
        if (!toReturn.isEmpty()) {
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.0f);
        }
    }

    private void applyGuiPreset(Player p, Inventory inv, LivePedestal lp, OrbitPreset preset) {
        lp.slots = OrbitalDisplayMath.applyPreset(lp.slots, preset);
        persist(lp);
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.35f);
        renderGui(inv, lp);
    }

    private void updateSlotConfig(LivePedestal lp, int idx, SlotConfig next) {
        List<SlotConfig> copy = new ArrayList<>(lp.slots);
        copy.set(idx, next);
        lp.slots = List.copyOf(copy);
        if (next.isEmpty() && lp.entities[idx] != null) {
            try {
                if (lp.entities[idx].isValid()) lp.entities[idx].remove();
            } catch (Throwable ignored) {
            }
            lp.entities[idx] = null;
        }
        persist(lp);
    }

    private void openConfigGui(Player p, LivePedestal lp) {
        PedestalGuiHolder holder = new PedestalGuiHolder(lp.key);
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<#38BDF8>✦ Expositor Giratorio Configurable"));
        holder.inv = inv;
        renderGui(inv, lp);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 0.75f, 1.2f);
    }

    private void renderGui(Inventory inv, LivePedestal lp) {
        ItemStack bg = icon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, bg);

        for (int i = 0; i < OrbitalDisplayMath.MAX_SLOTS; i++) {
            SlotConfig sc = lp.slots.get(i);
            ItemStack displaySlot;
            if (sc.isEmpty()) {
                displaySlot = icon(Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                    "<#38BDF8>Ranura #" + (i + 1) + " (Vacía)",
                    List.of("<#CBD5E1>Haz clic en un objeto de tu inventario", "<#CBD5E1>para ponerlo en órbita aquí."));
            } else {
                ItemStack real = ItemUtil.deserializeBase64(sc.itemBase64());
                displaySlot = real != null ? real.clone() : new ItemStack(Material.BARRIER);
                ItemMeta m = displaySlot.getItemMeta();
                if (m != null) {
                    List<Component> lore = m.hasLore() && m.lore() != null ? new ArrayList<>(m.lore()) : new ArrayList<>();
                    lore.add(TextUtil.mm("<!i><#475569>━━━━━━━━━━━━━━━"));
                    lore.add(TextUtil.mm("<!i><#FACC15>▸ Clic para retirar al inventario"));
                    m.lore(lore);
                    displaySlot.setItemMeta(m);
                }
            }
            inv.setItem(GUI_ITEM_SLOTS[i], displaySlot);

            OrbitPlane pl = sc.plane();
            inv.setItem(GUI_PLANE_SLOTS[i], icon(planeIconMaterial(pl),
                "<" + pl.hexColor() + ">Plano #" + (i + 1) + ": " + pl.label(),
                List.of(
                    "<#CBD5E1>Combina planos distintos por objeto.",
                    "<#4ADE80>Clic para cambiar plano (H / V / Diag)"
                )));

            inv.setItem(GUI_ORBIT_SLOTS[i], icon(Material.CLOCK,
                "<#FACC15>Órbita #" + (i + 1),
                List.of(
                    "<#CBD5E1>Radio: <#38BDF8>" + sc.radius().label(),
                    "<#CBD5E1>Giro: <#C084FC>" + sc.speed().label(),
                    "<#4ADE80>Clic Izq.: Radio · Clic Der.: Velocidad"
                )));
        }

        inv.setItem(45, icon(Material.ARROW, "<#F87171>Cerrar", List.of("<#94A3B8>Tus diseños quedan guardados.")));
        inv.setItem(47, icon(Material.SUNFLOWER, "<#FACC15>Preset: Anillo Solar",
            List.of("<#CBD5E1>Todos los objetos orbitan en horizontal.")));
        inv.setItem(48, icon(Material.END_CRYSTAL, "<#C084FC>Preset: Átomo Cruzado",
            List.of("<#CBD5E1>Combina Diagonales +45° y -45° opuestas.")));
        inv.setItem(49, icon(Material.RECOVERY_COMPASS, "<#38BDF8>Preset: Giroscopio Arcano",
            List.of("<#CBD5E1>Combina Horizontal + Vertical E-O y N-S.")));
        inv.setItem(50, icon(Material.NETHER_STAR, "<#4ADE80>Preset: Corona Vertical",
            List.of("<#CBD5E1>Ruedas verticales cruzadas a 90°.")));
        inv.setItem(53, icon(Material.HOPPER, "<#F97316>Retirar Todos los Objetos",
            List.of("<#CBD5E1>Devuelve todos los objetos a tu inventario.")));
    }

    // ==================== ANIMACIÓN POR INTERPOLACIÓN GPU ====================

    private void tickAnimations() {
        if (pedestals.isEmpty()) return;
        tickAccum += OrbitalDisplayMath.INTERPOLATION_TICKS;

        Set<PosKey> activeThisStep = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            Location pLoc = p.getLocation();
            int baseCx = Math.floorDiv(pLoc.getBlockX(), 16);
            int baseCz = Math.floorDiv(pLoc.getBlockZ(), 16);
            for (int dcx = -CHUNK_SCAN_RADIUS; dcx <= CHUNK_SCAN_RADIUS; dcx++) {
                for (int dcz = -CHUNK_SCAN_RADIUS; dcz <= CHUNK_SCAN_RADIUS; dcz++) {
                    Set<PosKey> keys = byChunk.get(w.getName() + ":" + (baseCx + dcx) + ":" + (baseCz + dcz));
                    if (keys == null) continue;
                    for (PosKey key : keys) {
                        double dx = pLoc.getX() - (key.x + 0.5);
                        double dy = pLoc.getY() - (key.y + 1.0);
                        double dz = pLoc.getZ() - (key.z + 0.5);
                        if (dx * dx + dy * dy + dz * dz <= ACTIVE_RANGE_SQ) {
                            activeThisStep.add(key);
                        }
                    }
                }
            }
        }

        for (LivePedestal lp : pedestals.values()) {
            if (!lp.hasAnyItem() || !activeThisStep.contains(lp.key)) {
                lp.despawnEntities();
                continue;
            }
            World w = Bukkit.getWorld(lp.key.world);
            if (w == null || !w.isChunkLoaded(lp.key.x >> 4, lp.key.z >> 4)) {
                lp.despawnEntities();
                continue;
            }
            animatePedestal(w, lp);
        }
    }

    private void animatePedestal(World w, LivePedestal lp) {
        Location center = new Location(w, lp.key.x + 0.5, lp.key.y + ORBIT_CENTER_Y_OFFSET, lp.key.z + 0.5);
        List<SlotConfig> slots = lp.slots;

        for (int i = 0; i < OrbitalDisplayMath.MAX_SLOTS; i++) {
            SlotConfig sc = slots.get(i);
            if (sc.isEmpty()) {
                if (lp.entities[i] != null) {
                    try { if (lp.entities[i].isValid()) lp.entities[i].remove(); } catch (Throwable ignored) {}
                    lp.entities[i] = null;
                }
                continue;
            }

            ItemDisplay d = lp.entities[i];
            boolean newlySpawned = false;
            if (d == null || !d.isValid()) {
                ItemStack stack = ItemUtil.deserializeBase64(sc.itemBase64());
                if (stack == null) continue;
                d = (ItemDisplay) w.spawnEntity(center, EntityType.ITEM_DISPLAY);
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.FIXED);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(DISPLAY_VIEW_RANGE);
                d.setItemStack(stack.asOne());
                lp.entities[i] = d;
                newlySpawned = true;
            }

            double phase = OrbitalDisplayMath.computeGroupPhaseOffset(i, slots);
            double angle = tickAccum * sc.speed().radPerTick() + phase;
            double[] off = OrbitalDisplayMath.computeOffset(sc.plane(), sc.radius().meters(), angle, tickAccum * 0.09 + i);

            Quaternionf selfSpin = new Quaternionf().rotateY((float) (angle + Math.PI * 0.5));
            Transformation tf = new Transformation(
                new Vector3f((float) off[0], (float) off[1], (float) off[2]),
                selfSpin,
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                new Quaternionf()
            );
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(newlySpawned ? 0 : OrbitalDisplayMath.INTERPOLATION_TICKS);
            d.setTransformation(tf);
        }
    }

    // ==================== HELPERS ====================

    private void indexPedestal(LivePedestal lp) {
        pedestals.put(lp.key, lp);
        byChunk.computeIfAbsent(lp.key.chunkKey(), k -> ConcurrentHashMap.newKeySet()).add(lp.key);
    }

    private void persist(LivePedestal lp) {
        if (repo == null) return;
        repo.upsert(new OrbitalDisplayRecord(
            lp.key.world, lp.key.x, lp.key.y, lp.key.z,
            lp.ownerUuid, lp.ownerName, OrbitalDisplayMath.encodeSlots(lp.slots), System.currentTimeMillis()
        ));
    }

    private void removeAndRefundPedestal(PosKey key, Player actor) {
        LivePedestal lp = pedestals.remove(key);
        Set<PosKey> chunkSet = byChunk.get(key.chunkKey());
        if (chunkSet != null) chunkSet.remove(key);
        if (repo != null) repo.delete(key.world, key.x, key.y, key.z);
        if (lp == null) return;

        lp.despawnEntities();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getOpenInventory().getTopInventory().getHolder() instanceof PedestalGuiHolder h && h.key.equals(key)) {
                online.closeInventory();
            }
        }
        Player ownerOnline = Bukkit.getPlayer(lp.ownerUuid);
        Player recipient = (ownerOnline != null && ownerOnline.isOnline()) ? ownerOnline : actor;
        for (SlotConfig sc : lp.slots) {
            if (sc.isEmpty()) continue;
            ItemStack st = ItemUtil.deserializeBase64(sc.itemBase64());
            if (st != null) {
                deliverOrMailbox(lp.ownerUuid, recipient, st);
            }
        }
    }

    private void deliverOrMailbox(UUID ownerUuid, Player recipient, ItemStack stack) {
        if (recipient != null && recipient.isOnline() && recipient.getUniqueId().equals(ownerUuid)) {
            var left = recipient.getInventory().addItem(stack);
            for (ItemStack rem : left.values()) {
                sendToPendingRewards(ownerUuid, rem);
            }
        } else {
            sendToPendingRewards(ownerUuid, stack);
        }
    }

    private void sendToPendingRewards(UUID ownerUuid, ItemStack stack) {
        String cid = ItemUtil.getCustomId(stack);
        String key = cid != null ? cid : stack.getType().name();
        plugin.db().addPendingReward(ownerUuid, "orbital_display", key, stack.getAmount(), ItemUtil.serializeBase64(stack));
    }

    private int countOwnedInMemory(UUID ownerUuid) {
        int count = 0;
        for (LivePedestal lp : pedestals.values()) {
            if (lp.ownerUuid.equals(ownerUuid)) count++;
        }
        return count;
    }

    private static boolean canManage(Player p, LivePedestal lp) {
        return p != null && (lp.ownerUuid.equals(p.getUniqueId()) || p.hasPermission("ctm.admin"));
    }

    private static boolean isPedestalBlock(Block b) {
        try {
            if (!CraftEngineBlocks.isCustomBlock(b)) return false;
            ImmutableBlockState st = CraftEngineBlocks.getCustomBlockState(b);
            return st != null && OrbitalDisplayMath.PEDESTAL_BLOCK_ID.equals(st.owner().value().id().asString());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Material planeIconMaterial(OrbitPlane plane) {
        return switch (plane) {
            case HORIZONTAL -> Material.HEART_OF_THE_SEA;
            case VERTICAL_EW -> Material.COMPASS;
            case VERTICAL_NS -> Material.EMERALD;
            case DIAGONAL_A -> Material.AMETHYST_SHARD;
            case DIAGONAL_B -> Material.ECHO_SHARD;
        };
    }

    private static ItemStack icon(Material mat, String titleMm, List<String> loreMm) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + titleMm));
            List<Component> lore = new ArrayList<>(loreMm.size());
            for (String l : loreMm) lore.add(TextUtil.mm("<!i>" + l));
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
