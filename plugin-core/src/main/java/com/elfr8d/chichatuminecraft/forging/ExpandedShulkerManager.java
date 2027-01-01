package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository.ExpandedShulkerRecord;
import com.elfr8d.chichatuminecraft.db.ExpandedShulkerRepository.PlacedShulkerRecord;
import com.elfr8d.chichatuminecraft.forging.ExpandedShulkerMath.BlockPosKey;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockPlaceEvent;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.entity.player.InteractionHand;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor runtime de Shulkers Reforzadas colocables (T1=36, T2=54, T3=81 paginada).
 * Funciona como bloque custom CraftEngine en el mundo: apertura únicamente desde el bloque,
 * respaldo SQLite por {@code shulker_uuid}, registro anti-dupe {@code placed_expanded_shulkers},
 * protecciones contra pistones/explosiones/fuego/decay y bloqueo de Shulkers anidadas.
 */
public final class ExpandedShulkerManager implements Listener {

    public static final NamespacedKey KEY_SHULKER_UUID = new NamespacedKey("ctm", "shulker_uuid");
    public static final NamespacedKey KEY_SHULKER_COUNT = new NamespacedKey("ctm", "shulker_item_count");
    private static final String OCCUPANCY_PREFIX = "Ocupación:";
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private static final class ShulkerSessionHolder implements InventoryHolder {
        final UUID playerUuid;
        final String shulkerUuid;
        final int tier;
        final int capacity;
        final BlockPosKey blockPos;
        final List<String> slotsData;
        int page;
        Inventory inv;
        boolean switchingPage = false;

        ShulkerSessionHolder(
            UUID playerUuid,
            String shulkerUuid,
            int tier,
            BlockPosKey blockPos,
            List<String> slotsData,
            int page
        ) {
            this.playerUuid = playerUuid;
            this.shulkerUuid = shulkerUuid;
            this.tier = tier;
            this.capacity = ExpandedShulkerMath.capacityForTier(tier);
            this.blockPos = blockPos;
            this.slotsData = slotsData;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final ExpandedShulkerRepository repo;
    private final Map<BlockPosKey, PlacedShulkerRecord> placedByPos = new ConcurrentHashMap<>();
    private final Map<String, BlockPosKey> posByShulkerUuid = new ConcurrentHashMap<>();
    private final Map<String, UUID> activeLocksByShulker = new ConcurrentHashMap<>();
    private final Map<UUID, ShulkerSessionHolder> activeByPlayer = new ConcurrentHashMap<>();
    private final Map<BlockPosKey, Long> recentBreaksMs = new ConcurrentHashMap<>();

    public ExpandedShulkerManager(ChichaTuMinecraftCore plugin, ExpandedShulkerRepository repo) {
        this.plugin = plugin;
        this.repo = repo;
    }

    public void start() {
        placedByPos.clear();
        posByShulkerUuid.clear();
        if (repo != null) {
            for (PlacedShulkerRecord rec : repo.loadAllPlaced()) {
                BlockPosKey pos = new BlockPosKey(rec.world(), rec.x(), rec.y(), rec.z());
                placedByPos.put(pos, rec);
                posByShulkerUuid.put(rec.shulkerUuid(), pos);
            }
        }
    }

    public void stop() {
        for (UUID uid : new ArrayList<>(activeByPlayer.keySet())) {
            Player p = Bukkit.getPlayer(uid);
            ShulkerSessionHolder h = activeByPlayer.remove(uid);
            if (h != null) {
                flushGuiPageToBuffer(h);
                persistSession(h);
                activeLocksByShulker.remove(h.shulkerUuid);
                if (p != null && p.isOnline()) {
                    p.closeInventory();
                }
            }
        }
        activeLocksByShulker.clear();
        recentBreaksMs.clear();
    }

    // ==================== METADATA / HELPERS ESTÁTICOS ====================

    public static String readShulkerUuid(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        String id = meta.getPersistentDataContainer().get(KEY_SHULKER_UUID, PersistentDataType.STRING);
        return (id == null || id.isBlank()) ? null : id;
    }

    public static int readStoredItemCount(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        return Math.max(0, meta.getPersistentDataContainer().getOrDefault(KEY_SHULKER_COUNT, PersistentDataType.INTEGER, 0));
    }

    public static String getOrAssignShulkerUuid(ItemStack item, int tier) {
        String existing = readShulkerUuid(item);
        if (existing != null) return existing;
        String fresh = UUID.randomUUID().toString();
        writeShulkerMetadata(item, fresh, tier, 0);
        return fresh;
    }

    public static void writeShulkerMetadata(ItemStack item, String shulkerUuid, int tier, int occupiedCount) {
        if (item == null || shulkerUuid == null || shulkerUuid.isBlank()) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_SHULKER_UUID, PersistentDataType.STRING, shulkerUuid);
        pdc.set(KEY_SHULKER_COUNT, PersistentDataType.INTEGER, Math.max(0, occupiedCount));

        int cap = ExpandedShulkerMath.capacityForTier(tier);
        List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.removeIf(line -> PLAIN.serialize(line).contains(OCCUPANCY_PREFIX));
        lore.add(TextUtil.mm("<!i><#38BDF8>▸ " + OCCUPANCY_PREFIX + " <#FACC15>" + Math.max(0, occupiedCount)
            + "<#64748B>/<#F8FAFC>" + cap + " ranuras"));
        meta.lore(lore);
        item.setItemMeta(meta);
    }

    /**
     * Preserva el {@code shulker_uuid} y contenido en SQLite al mejorar una Shulker T1→T2 o T2→T3 en Herrería.
     */
    public void transferOrInitializeOnForge(ItemStack baseItem, ItemStack forgedResult, int resultTier) {
        String prevUuid = readShulkerUuid(baseItem);
        if (prevUuid != null && !prevUuid.isBlank()) {
            int count = readStoredItemCount(baseItem);
            if (repo != null) {
                Optional<ExpandedShulkerRecord> recOpt = repo.find(prevUuid);
                if (recOpt.isPresent()) {
                    count = recOpt.get().itemCount();
                    repo.upgradeTier(prevUuid, resultTier, System.currentTimeMillis());
                }
            }
            writeShulkerMetadata(forgedResult, prevUuid, resultTier, count);
        } else {
            writeShulkerMetadata(forgedResult, UUID.randomUUID().toString(), resultTier, 0);
        }
    }

    public boolean isShulkerLocked(String shulkerUuid) {
        return shulkerUuid != null
            && (activeLocksByShulker.containsKey(shulkerUuid) || posByShulkerUuid.containsKey(shulkerUuid));
    }

    // ==================== COLOCACIÓN ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(CustomBlockPlaceEvent event) {
        int tier = ExpandedShulkerMath.tierForCustomId(event.customBlock().id().asString());
        if (tier <= 0) return;

        Player p = event.player();
        Location loc = event.location();
        World w = loc.getWorld();
        if (p == null || w == null) return;

        if (!AuthBridge.isAuthenticated(p)) {
            event.setCancelled(true);
            return;
        }

        if (!plugin.wg().canBuild(p, loc)) {
            event.setCancelled(true);
            p.sendActionBar(TextUtil.mm("<#F87171>✖ No tienes permiso para colocar esta Shulker aquí."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            return;
        }

        ItemStack handItem = event.hand() == InteractionHand.OFF_HAND
            ? p.getInventory().getItemInOffHand()
            : p.getInventory().getItemInMainHand();

        String existingUuid = readShulkerUuid(handItem);
        if (existingUuid != null && (posByShulkerUuid.containsKey(existingUuid) || activeLocksByShulker.containsKey(existingUuid))) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>✖ Esta Shulker Reforzada ya se encuentra colocada o abierta en el mundo."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            return;
        }

        String shulkerUuid;
        if (existingUuid == null || existingUuid.isBlank() || (handItem != null && handItem.getAmount() > 1)) {
            shulkerUuid = UUID.randomUUID().toString();
        } else {
            shulkerUuid = existingUuid;
        }

        BlockPosKey pos = new BlockPosKey(w.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        PlacedShulkerRecord orphan = placedByPos.get(pos);
        if (orphan != null) {
            if (activeLocksByShulker.containsKey(orphan.shulkerUuid())) {
                event.setCancelled(true);
                p.sendActionBar(TextUtil.mm("<#F87171>🔒 Hay una Shulker abierta en esta posición."));
                return;
            }
            placedByPos.remove(pos, orphan);
            posByShulkerUuid.remove(orphan.shulkerUuid(), pos);
            if (repo != null) {
                repo.deletePlacedAt(pos.world(), pos.x(), pos.y(), pos.z());
            }
        }

        long now = System.currentTimeMillis();
        PlacedShulkerRecord rec = new PlacedShulkerRecord(
            pos.world(), pos.x(), pos.y(), pos.z(), shulkerUuid, tier, p.getUniqueId().toString(), now
        );
        if (repo != null && !repo.savePlaced(rec)) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo registrar la Shulker (posible duplicado bloqueado)."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            return;
        }

        placedByPos.put(pos, rec);
        posByShulkerUuid.put(shulkerUuid, pos);
        recentBreaksMs.remove(pos);
        if (repo != null && repo.find(shulkerUuid).isEmpty()) {
            repo.upsert(new ExpandedShulkerRecord(shulkerUuid, tier, p.getUniqueId().toString(), "", 0, now));
        }
    }

    // ==================== APERTURA DESDE BLOQUE COLOCADO ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;

        ImmutableBlockState state = getCustomBlockStateSafe(clicked);
        int blockTier = state != null ? ExpandedShulkerMath.tierForCustomId(state.owner().value().id().asString()) : 0;
        if (blockTier <= 0) return;

        // Permitir colocar bloques, tolvas u otras shulkers apoyados contra la shulker al agacharse
        if (p.isSneaking() && event.getItem() != null && !event.getItem().getType().isAir()) {
            return;
        }

        event.setCancelled(true);

        if (!plugin.wg().canAccessContainer(p, clicked.getLocation())) {
            p.sendActionBar(TextUtil.mm("<#F87171>✖ No tienes permiso para abrir esta Shulker aquí."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            return;
        }

        if (activeByPlayer.containsKey(p.getUniqueId())) {
            return;
        }

        BlockPosKey pos = posOf(clicked);
        PlacedShulkerRecord placed = placedByPos.get(pos);
        if (placed == null) {
            long now = System.currentTimeMillis();
            String freshUuid = UUID.randomUUID().toString();
            placed = new PlacedShulkerRecord(
                pos.world(), pos.x(), pos.y(), pos.z(), freshUuid, blockTier, p.getUniqueId().toString(), now
            );
            if (repo != null && !repo.savePlaced(placed)) {
                p.sendActionBar(TextUtil.mm("<#F87171>✖ No se pudo abrir esta Shulker (error de registro)."));
                return;
            }
            placedByPos.put(pos, placed);
            posByShulkerUuid.put(freshUuid, pos);
            if (repo != null && repo.find(freshUuid).isEmpty()) {
                repo.upsert(new ExpandedShulkerRecord(freshUuid, blockTier, p.getUniqueId().toString(), "", 0, now));
            }
        }

        if (activeLocksByShulker.putIfAbsent(placed.shulkerUuid(), p.getUniqueId()) != null) {
            p.sendActionBar(TextUtil.mm("<#F87171>🔒 Otro jugador ya tiene abierta esta Shulker."));
            p.playSound(p.getLocation(), Sound.BLOCK_CHEST_LOCKED, SoundCategory.BLOCKS, 0.75f, 1.1f);
            return;
        }

        int tier = placed.tier();
        int cap = ExpandedShulkerMath.capacityForTier(tier);
        List<String> loaded = repo != null
            ? repo.find(placed.shulkerUuid())
                .map(r -> ExpandedShulkerMath.decodeContents(r.slotsData(), cap))
                .orElseGet(() -> ExpandedShulkerMath.createEmptySlots(cap))
            : ExpandedShulkerMath.createEmptySlots(cap);

        ShulkerSessionHolder holder = new ShulkerSessionHolder(
            p.getUniqueId(), placed.shulkerUuid(), tier, pos, loaded, 0
        );
        activeByPlayer.put(p.getUniqueId(), holder);
        openPage(p, holder, 0, true);
    }

    private void openPage(Player p, ShulkerSessionHolder h, int targetPage, boolean playOpenSound) {
        h.page = Math.max(0, Math.min(ExpandedShulkerMath.pageCountForTier(h.tier) - 1, targetPage));
        int guiSize = ExpandedShulkerMath.guiSizeForTier(h.tier);
        String title = switch (h.tier) {
            case 1 -> "<#38BDF8><bold>Shulker Reforzada (36)</bold>";
            case 2 -> "<#FACC15><bold>Shulker de Tungsteno (54)</bold>";
            default -> "<#E879F9><bold>Shulker de Iridio (81)</bold> <#94A3B8>· Pág. " + (h.page + 1) + "/2";
        };
        Inventory inv = Bukkit.createInventory(h, guiSize, TextUtil.mm(title));
        h.inv = inv;

        int editable = ExpandedShulkerMath.editableSlotsOnPage(h.tier, h.page);
        for (int s = 0; s < editable; s++) {
            int gIdx = ExpandedShulkerMath.toGlobalSlotIndex(h.tier, h.page, s);
            String b64 = gIdx >= 0 ? h.slotsData.get(gIdx) : "";
            if (b64 != null && !b64.isBlank()) {
                ItemStack stack = ItemUtil.deserializeBase64(b64);
                if (stack != null) inv.setItem(s, stack);
            }
        }

        if (ExpandedShulkerMath.isPaginatedTier(h.tier)) {
            ItemStack locked = navIcon(Material.BLACK_STAINED_GLASS_PANE, "<#475569>Ranura bloqueada (Pág. 2: 36 slots)", List.of());
            for (int s = editable; s < 45; s++) {
                inv.setItem(s, locked);
            }
            ItemStack bar = navIcon(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of());
            for (int s = 45; s < 54; s++) {
                inv.setItem(s, bar);
            }
            if (h.page > 0) {
                inv.setItem(45, navIcon(Material.ARROW, "<#38BDF8>◀ Página 1 (Slots 1–45)", List.of("<#CBD5E1>Clic para volver a la página 1.")));
            }
            int occ = ExpandedShulkerMath.countOccupiedSlots(h.slotsData);
            inv.setItem(49, navIcon(Material.ENDER_EYE, "<#E879F9>Capacidad Reliquia: <#FACC15>" + occ + "/81",
                List.of("<#CBD5E1>Guardado automático en base de datos.")));
            if (h.page == 0) {
                inv.setItem(53, navIcon(Material.ARROW, "<#38BDF8>Página 2 (Slots 46–81) ▶", List.of("<#CBD5E1>Clic para ir a la página 2.")));
            }
        }

        h.switchingPage = true;
        try {
            p.openInventory(inv);
        } finally {
            h.switchingPage = false;
        }
        if (playOpenSound) {
            playShulkerSound(h.blockPos, p, Sound.BLOCK_SHULKER_BOX_OPEN, 1.0f);
        } else {
            p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.7f, 1.25f);
        }
    }

    // ==================== ROTURA Y ANTI-DUPE ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCustomBreak(CustomBlockBreakEvent event) {
        int blockTier = ExpandedShulkerMath.tierForCustomId(event.customBlock().id().asString());
        if (blockTier <= 0) return;

        Player breaker = event.player() != null ? Bukkit.getPlayer(event.player().uuid()) : null;
        handleBreak(event.bukkitBlock(), blockTier, true, breaker, () -> event.setCancelled(true), () -> event.setDropItems(false));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVanillaBreakFallback(BlockBreakEvent event) {
        Block block = event.getBlock();
        BlockPosKey pos = posOf(block);
        PlacedShulkerRecord placed = placedByPos.get(pos);
        if (placed == null) return;

        // Si CraftEngine reconoce el bloque como custom, disparará CustomBlockBreakEvent inmediatamente después:
        // solo validamos permisos/candado y suprimimos el drop vanilla para que onCustomBreak sea la única fuente del drop.
        if (getCustomBlockStateSafe(block) != null) {
            Player breaker = event.getPlayer();
            if (breaker != null && !plugin.wg().canBuild(breaker, block.getLocation())) {
                event.setCancelled(true);
                breaker.sendActionBar(TextUtil.mm("<#F87171>✖ No tienes permiso para picar esta Shulker aquí."));
                breaker.playSound(breaker.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
                return;
            }
            if (activeLocksByShulker.containsKey(placed.shulkerUuid())) {
                event.setCancelled(true);
                if (breaker != null) {
                    breaker.sendActionBar(TextUtil.mm("<#F87171>🔒 No puedes romper esta Shulker mientras está abierta."));
                    breaker.playSound(breaker.getLocation(), Sound.BLOCK_CHEST_LOCKED, SoundCategory.BLOCKS, 0.75f, 1.1f);
                }
                return;
            }
            event.setDropItems(false);
            return;
        }

        handleBreak(block, placed.tier(), false, event.getPlayer(), () -> event.setCancelled(true), () -> event.setDropItems(false));
    }

    private void handleBreak(
        Block block,
        int fallbackTier,
        boolean allowUntrackedDrop,
        Player breaker,
        Runnable cancelAction,
        Runnable suppressDefaultDrop
    ) {
        if (block == null || block.getWorld() == null) return;
        Location loc = block.getLocation();

        if (breaker != null && !plugin.wg().canBuild(breaker, loc)) {
            cancelAction.run();
            breaker.sendActionBar(TextUtil.mm("<#F87171>✖ No tienes permiso para picar esta Shulker aquí."));
            breaker.playSound(breaker.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            return;
        }

        BlockPosKey pos = posOf(block);
        PlacedShulkerRecord existing = placedByPos.get(pos);
        if (existing != null && activeLocksByShulker.containsKey(existing.shulkerUuid())) {
            cancelAction.run();
            if (breaker != null) {
                breaker.sendActionBar(TextUtil.mm("<#F87171>🔒 No puedes romper esta Shulker mientras está abierta."));
                breaker.playSound(breaker.getLocation(), Sound.BLOCK_CHEST_LOCKED, SoundCategory.BLOCKS, 0.75f, 1.1f);
            }
            return;
        }

        suppressDefaultDrop.run();

        if (!claimBreakDedupe(pos)) {
            return;
        }

        PlacedShulkerRecord removed = placedByPos.remove(pos);
        boolean creative = breaker != null && breaker.getGameMode() == GameMode.CREATIVE;
        if (removed == null) {
            if (allowUntrackedDrop && ExpandedShulkerMath.shouldDropOnBreak(creative, 0)) {
                String dropId = ExpandedShulkerMath.customIdForTier(fallbackTier);
                if (dropId != null) {
                    ItemStack drop = ItemUtil.buildItem(dropId, 1);
                    writeShulkerMetadata(drop, UUID.randomUUID().toString(), fallbackTier, 0);
                    block.getWorld().dropItemNaturally(loc.clone().add(0.5, 0.35, 0.5), drop);
                }
            }
            return;
        }

        posByShulkerUuid.remove(removed.shulkerUuid(), pos);
        if (repo != null) {
            repo.deletePlacedAt(pos.world(), pos.x(), pos.y(), pos.z());
        }

        int itemCount = repo != null
            ? repo.find(removed.shulkerUuid()).map(ExpandedShulkerRecord::itemCount).orElse(0)
            : 0;

        if (ExpandedShulkerMath.shouldDropOnBreak(creative, itemCount)) {
            String dropId = ExpandedShulkerMath.customIdForTier(removed.tier());
            if (dropId != null) {
                ItemStack drop = ItemUtil.buildItem(dropId, 1);
                writeShulkerMetadata(drop, removed.shulkerUuid(), removed.tier(), itemCount);
                block.getWorld().dropItemNaturally(loc.clone().add(0.5, 0.35, 0.5), drop);
            }
        }
    }

    private boolean claimBreakDedupe(BlockPosKey pos) {
        long now = System.currentTimeMillis();
        if (recentBreaksMs.size() > 256) {
            recentBreaksMs.entrySet().removeIf(e -> !ExpandedShulkerMath.isDuplicateBreak(e.getValue(), now));
        }
        boolean[] claimed = {false};
        recentBreaksMs.compute(pos, (k, prev) -> {
            if (ExpandedShulkerMath.isDuplicateBreak(prev, now)) {
                return prev;
            }
            claimed[0] = true;
            return now;
        });
        return claimed[0];
    }

    // ==================== PROTECCIONES DE MUNDO ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) {
            if (isPlacedShulkerBlock(b)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) {
            if (isPlacedShulkerBlock(b)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isPlacedShulkerBlock);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isPlacedShulkerBlock);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        if (isPlacedShulkerBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeavesDecay(LeavesDecayEvent event) {
        if (isPlacedShulkerBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    // ==================== GUARDIAS ANTI-DUPE Y ANTI-ANIDACIÓN ====================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        ShulkerSessionHolder h = activeByPlayer.get(p.getUniqueId());
        if (h == null) return;

        // Bloquear mover/intercambiar la propia shulker abierta o insertar shulkers por tecla numérica/offhand
        if (event.getClick() == ClickType.SWAP_OFFHAND) {
            ItemStack off = p.getInventory().getItemInOffHand();
            if (isForbiddenOrLockedStack(off, h.shulkerUuid)) {
                event.setCancelled(true);
                return;
            }
        }
        if (event.getClick() == ClickType.NUMBER_KEY) {
            int btn = event.getHotbarButton();
            ItemStack hotbar = (btn >= 0 && btn < 9) ? p.getInventory().getItem(btn) : null;
            if (isForbiddenOrLockedStack(hotbar, h.shulkerUuid)) {
                event.setCancelled(true);
                return;
            }
        }

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        if (isLockedOpenShulker(current, h.shulkerUuid) || isLockedOpenShulker(cursor, h.shulkerUuid)) {
            event.setCancelled(true);
            return;
        }

        int topSize = h.inv != null ? h.inv.getSize() : 0;
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < topSize) {
            // Navegación / slots bloqueados en T3
            int gIdx = ExpandedShulkerMath.toGlobalSlotIndex(h.tier, h.page, raw);
            if (gIdx < 0) {
                event.setCancelled(true);
                if (h.tier == 3 && raw == 45 && h.page == 1) {
                    flushGuiPageToBuffer(h);
                    persistSession(h);
                    openPage(p, h, 0, false);
                } else if (h.tier == 3 && raw == 53 && h.page == 0) {
                    flushGuiPageToBuffer(h);
                    persistSession(h);
                    openPage(p, h, 1, false);
                }
                return;
            }
            if (isNestedShulkerStack(cursor)) {
                event.setCancelled(true);
                p.sendActionBar(TextUtil.mm("<#F87171>✖ No puedes guardar Shulkers dentro de otra Shulker."));
            }
        } else if (event.isShiftClick() && isNestedShulkerStack(current)) {
            event.setCancelled(true);
            p.sendActionBar(TextUtil.mm("<#F87171>✖ No puedes guardar Shulkers dentro de otra Shulker."));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        ShulkerSessionHolder h = activeByPlayer.get(p.getUniqueId());
        if (h == null) return;

        int topSize = h.inv != null ? h.inv.getSize() : 0;
        boolean touchesTop = event.getRawSlots().stream().anyMatch(s -> s >= 0 && s < topSize);
        if (!touchesTop) return;

        if (isForbiddenOrLockedStack(event.getOldCursor(), h.shulkerUuid)) {
            event.setCancelled(true);
            return;
        }
        for (int s : event.getRawSlots()) {
            if (s >= 0 && s < topSize && ExpandedShulkerMath.toGlobalSlotIndex(h.tier, h.page, s) < 0) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShulkerSessionHolder h)) return;
        if (h.switchingPage) return;

        Player p = (event.getPlayer() instanceof Player pl) ? pl : null;
        activeByPlayer.remove(h.playerUuid, h);
        flushGuiPageToBuffer(h);
        persistSession(h);
        activeLocksByShulker.remove(h.shulkerUuid);
        playShulkerSound(h.blockPos, p, Sound.BLOCK_SHULKER_BOX_CLOSE, 0.95f);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ShulkerSessionHolder h = activeByPlayer.remove(event.getPlayer().getUniqueId());
        if (h != null) {
            flushGuiPageToBuffer(h);
            persistSession(h);
            activeLocksByShulker.remove(h.shulkerUuid);
        }
    }

    // ==================== PERSISTENCIA Y UTILIDADES ====================

    private void flushGuiPageToBuffer(ShulkerSessionHolder h) {
        if (h.inv == null) return;
        int editable = ExpandedShulkerMath.editableSlotsOnPage(h.tier, h.page);
        for (int s = 0; s < editable; s++) {
            int gIdx = ExpandedShulkerMath.toGlobalSlotIndex(h.tier, h.page, s);
            if (gIdx < 0) continue;
            ItemStack st = h.inv.getItem(s);
            if (st == null || st.getType().isAir()) {
                h.slotsData.set(gIdx, "");
            } else {
                h.slotsData.set(gIdx, ItemUtil.serializeBase64(st));
            }
        }
    }

    private void persistSession(ShulkerSessionHolder h) {
        int occupied = ExpandedShulkerMath.countOccupiedSlots(h.slotsData);
        if (repo != null) {
            String encoded = ExpandedShulkerMath.encodeContents(h.slotsData, h.capacity);
            repo.upsert(new ExpandedShulkerRecord(
                h.shulkerUuid, h.tier, h.playerUuid.toString(), encoded, occupied, System.currentTimeMillis()
            ));
        }
    }

    private boolean isPlacedShulkerBlock(Block b) {
        if (b == null || b.getWorld() == null) return false;
        if (placedByPos.containsKey(posOf(b))) return true;
        ImmutableBlockState state = getCustomBlockStateSafe(b);
        return state != null && ExpandedShulkerMath.isShulkerBlockId(state.owner().value().id().asString());
    }

    private static BlockPosKey posOf(Block b) {
        return new BlockPosKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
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

    private static void playShulkerSound(BlockPosKey pos, Player fallback, Sound sound, float pitch) {
        if (pos != null) {
            World w = Bukkit.getWorld(pos.world());
            if (w != null) {
                w.playSound(new Location(w, pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5),
                    sound, SoundCategory.BLOCKS, 0.85f, pitch);
                return;
            }
        }
        if (fallback != null && fallback.isOnline()) {
            fallback.playSound(fallback.getLocation(), sound, SoundCategory.BLOCKS, 0.85f, pitch);
        }
    }

    private static boolean isLockedOpenShulker(ItemStack item, String openShulkerUuid) {
        if (item == null || item.getType().isAir() || openShulkerUuid == null) return false;
        return openShulkerUuid.equals(readShulkerUuid(item));
    }

    private static boolean isNestedShulkerStack(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        return ExpandedShulkerMath.isDisallowedNestedItem(item.getType().name(), ItemUtil.getCustomId(item));
    }

    private static boolean isForbiddenOrLockedStack(ItemStack item, String openShulkerUuid) {
        return isLockedOpenShulker(item, openShulkerUuid) || isNestedShulkerStack(item);
    }

    private static ItemStack navIcon(Material mat, String titleMm, List<String> loreMm) {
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
