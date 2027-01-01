package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.MukiOreScannerMath.BlockOffset;
import com.elfr8d.chichatuminecraft.combat.MukiOreScannerMath.OreHit;
import com.elfr8d.chichatuminecraft.combat.MukiOreScannerMath.OreTarget;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

/**
 * Runtime manager for the Muki Pickaxe ("Ojo del Socavón v2"):
 * - Shift+F cycles the persisted ore filter on the pickaxe (PDC).
 * - Shift+Right Click launches a 4-tick spherical sonar scan (radius 12).
 * - Highlights up to 16 veins through walls via client-side glowing BlockDisplays (PacketEvents 2.14.0).
 * - Emits colored Particle.DUST guide trails toward the closest ore and refunds 50% mana/CD on empty scans.
 */
public final class MukiOreScannerManager implements Listener {

    public static final String MUKI_PICKAXE_ID = "ctm:muki_pickaxe";

    // EntityData indices verified against Paper 26.3 Entity / Display / Display$BlockDisplay
    private static final int META_SHARED_FLAGS = 0;
    private static final int META_TRANSLATION = 11;
    private static final int META_SCALE = 12;
    private static final int META_VIEW_RANGE = 17;
    private static final int META_GLOW_COLOR_OVERRIDE = 22;
    private static final int META_BLOCK_STATE = 23;
    private static final byte FLAG_GLOWING = 0x40;

    private static final Vector3f HIGHLIGHT_TRANSLATION = new Vector3f(0.002f, 0.002f, 0.002f);
    private static final Vector3f HIGHLIGHT_SCALE = new Vector3f(0.996f, 0.996f, 0.996f);

    private static final int ENTITY_ID_BASE = 1_900_000_000;
    private static final int ENTITY_ID_MAX = 2_050_000_000;

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey targetKey;
    private final List<List<BlockOffset>> precomputedShells;
    private final AtomicInteger entityIdGen = new AtomicInteger(ENTITY_ID_BASE);
    private final AtomicBoolean packetErrorLogged = new AtomicBoolean(false);
    private final Map<UUID, ActiveScanState> activeScans = new ConcurrentHashMap<>();
    private volatile int highlightBlockStateGlobalId = -1;

    private static final class ActiveScanState {
        final UUID worldId;
        final Map<Long, Integer> blockKeyToEntityId = new ConcurrentHashMap<>();
        final List<BukkitTask> tasks = new ArrayList<>();

        ActiveScanState(UUID worldId) {
            this.worldId = worldId;
        }

        void cancelTasks() {
            for (BukkitTask task : tasks) {
                if (task != null) {
                    task.cancel();
                }
            }
            tasks.clear();
        }
    }

    public MukiOreScannerManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.targetKey = new NamespacedKey(plugin, "muki_ore_target");
        this.precomputedShells = MukiOreScannerMath.buildSphericalShells(
            MukiOreScannerMath.SCAN_RADIUS,
            MukiOreScannerMath.SONAR_SHELLS
        );
    }

    public OreTarget readTarget(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return OreTarget.ALL;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return OreTarget.ALL;
        }
        String raw = meta.getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
        return OreTarget.parseTarget(raw);
    }

    public void writeTarget(ItemStack item, OreTarget target) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        OreTarget safe = (target == null) ? OreTarget.ALL : target;
        meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, safe.pdcKey());
        item.setItemMeta(meta);
    }

    @EventHandler
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p) || !p.isSneaking()) {
            return;
        }
        ItemStack mainHand = p.getInventory().getItemInMainHand();
        if (!MUKI_PICKAXE_ID.equals(ItemUtil.getCustomId(mainHand))) {
            return;
        }
        event.setCancelled(true);
        OreTarget current = readTarget(mainHand);
        OreTarget next = OreTarget.nextTarget(current);
        writeTarget(mainHand, next);

        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.7f, 1.35f);
        p.sendActionBar(TextUtil.mm(
            "<#22D3EE>⛏ Objetivo del Pico del Muki: <" + next.hexColor() + "><bold>"
                + next.displayName() + "</bold> <#94A3B8>(Shift+F cambiar · Shift+Clic Der. escanear)"
        ));
    }

    public void startScan(Player p, ItemStack pickaxe, Runnable onZeroFound) {
        UUID playerId = p.getUniqueId();
        clearPlayer(playerId, p);

        OreTarget filter = readTarget(pickaxe);
        World world = p.getWorld();
        UUID worldId = world.getUID();
        Location originBlockLoc = p.getLocation().getBlock().getLocation();
        int ox = originBlockLoc.getBlockX();
        int oy = originBlockLoc.getBlockY();
        int oz = originBlockLoc.getBlockZ();

        ActiveScanState state = new ActiveScanState(worldId);
        activeScans.put(playerId, state);

        List<OreHit> allHits = new ArrayList<>();
        int[] highlightedCount = {0};

        int shellCount = precomputedShells.size();
        for (int s = 0; s < shellCount; s++) {
            final int shellIdx = s;
            BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline() || activeScans.get(playerId) != state || !p.getWorld().getUID().equals(worldId)) {
                    return;
                }
                p.playSound(
                    p.getLocation(),
                    Sound.BLOCK_AMETHYST_BLOCK_RESONATE,
                    SoundCategory.PLAYERS,
                    0.35f,
                    0.85f + shellIdx * 0.18f
                );

                int minY = world.getMinHeight();
                int maxY = world.getMaxHeight();
                List<BlockOffset> offsets = precomputedShells.get(shellIdx);
                for (BlockOffset offset : offsets) {
                    int bx = ox + offset.dx();
                    int by = oy + offset.dy();
                    int bz = oz + offset.dz();
                    if (by < minY || by >= maxY) {
                        continue;
                    }
                    Block b = world.getBlockAt(bx, by, bz);
                    String matName = b.getType().name();
                    if (MukiOreScannerMath.isFastSkipVanillaMaterial(matName)) {
                        continue;
                    }

                    OreTarget detected = resolveBlockOre(b, matName);
                    if (!MukiOreScannerMath.matchesFilter(filter, detected)) {
                        continue;
                    }

                    allHits.add(new OreHit(bx, by, bz, offset.distSq(), detected));
                    if (highlightedCount[0] < MukiOreScannerMath.MAX_HIGHLIGHTS) {
                        int entityId = spawnHighlightPacket(p, bx, by, bz, detected);
                        if (entityId != -1) {
                            state.blockKeyToEntityId.put(packBlockPos(bx, by, bz), entityId);
                        }
                        highlightedCount[0]++;
                    }
                }

                if (shellIdx == shellCount - 1) {
                    finishScan(p, playerId, state, filter, allHits, onZeroFound);
                }
            }, s);
            state.tasks.add(task);
        }
    }

    private void finishScan(Player p, UUID playerId, ActiveScanState state,
                            OreTarget filter, List<OreHit> allHits, Runnable onZeroFound) {
        if (allHits.isEmpty()) {
            if (onZeroFound != null) {
                onZeroFound.run();
            }
            clearPlayer(playerId, p);
            p.sendActionBar(TextUtil.mm(
                "<#94A3B8>⛏ Ojo del Socavón (<" + filter.hexColor() + ">" + filter.displayName()
                    + "<#94A3B8>): sin vetas en 12m · <#4ADE80>50% maná y CD devueltos"
            ));
            return;
        }

        OreHit closest = MukiOreScannerMath.selectClosest(allHits, 1).get(0);
        Location pLoc = p.getLocation();
        double dist = Math.sqrt(closest.distSq());
        String hint = MukiOreScannerMath.formatDirectionHint(
            closest.x() + 0.5 - pLoc.getX(),
            closest.y() + 0.5 - pLoc.getY(),
            closest.z() + 0.5 - pLoc.getZ()
        );

        if (filter == OreTarget.ALL) {
            p.sendActionBar(TextUtil.mm(
                "<#22D3EE>⛏ Ojo del Socavón: ¡<#FACC15>" + allHits.size()
                    + "<#22D3EE> menas en 12m! Más cercana: <" + closest.oreType().hexColor() + ">"
                    + closest.oreType().displayName() + " <#F8FAFC>("
                    + String.format("%.1fm", dist) + " · " + hint + ")"
            ));
        } else {
            p.sendActionBar(TextUtil.mm(
                "<" + filter.hexColor() + ">⛏ " + filter.displayName()
                    + ": ¡<#FACC15>" + allHits.size() + "<" + filter.hexColor()
                    + "> menas en 12m! Más cercana a <#F8FAFC>"
                    + String.format("%.1fm", dist) + " <#94A3B8>(" + hint + ")"
            ));
        }

        scheduleGuidePulses(p, playerId, state, closest);

        BukkitTask expireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (activeScans.get(playerId) == state) {
                clearPlayer(playerId, p.isOnline() ? p : null);
            }
        }, MukiOreScannerMath.HIGHLIGHT_DURATION_TICKS);
        state.tasks.add(expireTask);
    }

    private void scheduleGuidePulses(Player p, UUID playerId, ActiveScanState state, OreHit target) {
        Particle.DustOptions dustOpts = new Particle.DustOptions(Color.fromRGB(target.oreType().rgb()), 1.35f);
        double tx = target.x() + 0.5;
        double ty = target.y() + 0.5;
        double tz = target.z() + 0.5;

        for (int pulse = 0; pulse < MukiOreScannerMath.GUIDE_PULSES; pulse++) {
            long delay = pulse * MukiOreScannerMath.GUIDE_PULSE_INTERVAL_TICKS;
            BukkitTask pulseTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline() || activeScans.get(playerId) != state || !p.getWorld().getUID().equals(state.worldId)) {
                    return;
                }
                Location start = p.getEyeLocation().add(0.0, -0.2, 0.0);
                Vector delta = new Vector(tx - start.getX(), ty - start.getY(), tz - start.getZ());
                double fullDist = delta.length();
                if (fullDist < 0.6) {
                    return;
                }
                Vector dir = delta.multiply(1.0 / fullDist);
                double maxLen = Math.min(fullDist, 6.5);
                double solidPenetration = 0.0;
                boolean hitWallSpark = false;

                for (double d = 0.8; d <= maxLen; d += 0.45) {
                    Location pt = start.clone().add(dir.getX() * d, dir.getY() * d, dir.getZ() * d);
                    boolean solid = pt.getBlock().getType().isSolid();
                    p.spawnParticle(Particle.DUST, pt, 1, 0.03, 0.03, 0.03, 0.0, dustOpts);
                    if (solid) {
                        if (!hitWallSpark) {
                            p.spawnParticle(Particle.DUST, pt, 5, 0.14, 0.14, 0.14, 0.0, dustOpts);
                            hitWallSpark = true;
                        }
                        solidPenetration += 0.45;
                        if (solidPenetration > 1.2) {
                            break;
                        }
                    }
                }
            }, delay);
            state.tasks.add(pulseTask);
        }
    }

    private OreTarget resolveBlockOre(Block b, String matName) {
        if ("DIAMOND_ORE".equals(matName) || "DEEPSLATE_DIAMOND_ORE".equals(matName) || "ANCIENT_DEBRIS".equals(matName)) {
            return MukiOreScannerMath.resolveOreType(null, matName);
        }
        if (CraftEngineBlocks.isCustomBlock(b)) {
            ImmutableBlockState st = CraftEngineBlocks.getCustomBlockState(b);
            if (st != null && st.owner() != null) {
                String bid = st.owner().value().id().asString();
                return MukiOreScannerMath.resolveOreType(bid, null);
            }
        }
        return null;
    }

    private int spawnHighlightPacket(Player p, int bx, int by, int bz, OreTarget ore) {
        try {
            if (!isPacketEventsReady()) {
                spawnDustFallback(p, bx, by, bz, ore);
                return -1;
            }
            int globalBlockStateId = ensureHighlightBlockStateId();
            if (globalBlockStateId < 0) {
                spawnDustFallback(p, bx, by, bz, ore);
                return -1;
            }
            int entityId = nextEntityId();
            UUID uuid = UUID.randomUUID();
            WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(
                entityId,
                Optional.of(uuid),
                EntityTypes.BLOCK_DISPLAY,
                new Vector3d(bx, by, bz),
                0.0f,
                0.0f,
                0.0f,
                0,
                Optional.empty()
            );
            List<EntityData<?>> metadata = List.of(
                new EntityData<>(META_SHARED_FLAGS, EntityDataTypes.BYTE, FLAG_GLOWING),
                new EntityData<>(META_TRANSLATION, EntityDataTypes.VECTOR3F, HIGHLIGHT_TRANSLATION),
                new EntityData<>(META_SCALE, EntityDataTypes.VECTOR3F, HIGHLIGHT_SCALE),
                new EntityData<>(META_VIEW_RANGE, EntityDataTypes.FLOAT, 1.0f),
                new EntityData<>(META_GLOW_COLOR_OVERRIDE, EntityDataTypes.INT, ore.rgb()),
                new EntityData<>(META_BLOCK_STATE, EntityDataTypes.BLOCK_STATE, globalBlockStateId)
            );
            WrapperPlayServerEntityMetadata metaPkt = new WrapperPlayServerEntityMetadata(entityId, metadata);
            var pm = PacketEvents.getAPI().getPlayerManager();
            pm.sendPacket(p, spawn);
            pm.sendPacket(p, metaPkt);
            return entityId;
        } catch (Throwable t) {
            if (packetErrorLogged.compareAndSet(false, true)) {
                plugin.getLogger().log(Level.WARNING,
                    "MukiOreScannerManager: error enviando BlockDisplay glowing vía PacketEvents; usando partículas fallback", t);
            }
            spawnDustFallback(p, bx, by, bz, ore);
            return -1;
        }
    }

    private void spawnDustFallback(Player p, int bx, int by, int bz, OreTarget ore) {
        Particle.DustOptions dustOpts = new Particle.DustOptions(Color.fromRGB(ore.rgb()), 1.5f);
        p.spawnParticle(Particle.DUST, bx + 0.5, by + 0.5, bz + 0.5, 10, 0.35, 0.35, 0.35, 0.0, dustOpts);
    }

    private void destroyHighlightsPacket(Player p, int... entityIds) {
        if (p == null || !p.isOnline() || entityIds == null || entityIds.length == 0) {
            return;
        }
        try {
            if (!isPacketEventsReady()) {
                return;
            }
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(entityIds);
            PacketEvents.getAPI().getPlayerManager().sendPacket(p, destroy);
        } catch (Throwable t) {
            if (packetErrorLogged.compareAndSet(false, true)) {
                plugin.getLogger().log(Level.WARNING,
                    "MukiOreScannerManager: error destruyendo BlockDisplay vía PacketEvents", t);
            }
        }
    }

    private int ensureHighlightBlockStateId() {
        int cached = this.highlightBlockStateGlobalId;
        if (cached >= 0) {
            return cached;
        }
        int computed = SpigotConversionUtil.fromBukkitBlockData(Bukkit.createBlockData(Material.STONE)).getGlobalId();
        this.highlightBlockStateGlobalId = computed;
        return computed;
    }

    private boolean isPacketEventsReady() {
        return Bukkit.getPluginManager().isPluginEnabled("packetevents")
            && PacketEvents.getAPI() != null
            && PacketEvents.getAPI().isInitialized();
    }

    private int nextEntityId() {
        int id = entityIdGen.getAndIncrement();
        if (id >= ENTITY_ID_MAX) {
            entityIdGen.compareAndSet(id + 1, ENTITY_ID_BASE);
            return ENTITY_ID_BASE;
        }
        return id;
    }

    private static long packBlockPos(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38)
            | (((long) z & 0x3FFFFFFL) << 12)
            | ((long) y & 0xFFFL);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (activeScans.isEmpty()) {
            return;
        }
        Block block = event.getBlock();
        UUID worldId = block.getWorld().getUID();
        long key = packBlockPos(block.getX(), block.getY(), block.getZ());

        for (Map.Entry<UUID, ActiveScanState> entry : activeScans.entrySet()) {
            ActiveScanState state = entry.getValue();
            if (!state.worldId.equals(worldId)) {
                continue;
            }
            Integer entityId = state.blockKeyToEntityId.remove(key);
            if (entityId != null) {
                Player viewer = Bukkit.getPlayer(entry.getKey());
                destroyHighlightsPacket(viewer, entityId);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        clearPlayer(event.getPlayer().getUniqueId(), null);
    }

    private void clearPlayer(UUID playerId, Player onlinePlayer) {
        ActiveScanState removed = activeScans.remove(playerId);
        if (removed == null) {
            return;
        }
        removed.cancelTasks();
        if (onlinePlayer != null && !removed.blockKeyToEntityId.isEmpty()) {
            int[] ids = removed.blockKeyToEntityId.values().stream().mapToInt(Integer::intValue).toArray();
            destroyHighlightsPacket(onlinePlayer, ids);
        }
        removed.blockKeyToEntityId.clear();
    }

    public void stop() {
        for (Map.Entry<UUID, ActiveScanState> entry : new ArrayList<>(activeScans.entrySet())) {
            ActiveScanState state = activeScans.remove(entry.getKey());
            if (state == null) {
                continue;
            }
            state.cancelTasks();
            if (!state.blockKeyToEntityId.isEmpty()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null && p.isOnline()) {
                    int[] ids = state.blockKeyToEntityId.values().stream().mapToInt(Integer::intValue).toArray();
                    destroyHighlightsPacket(p, ids);
                }
                state.blockKeyToEntityId.clear();
            }
        }
    }
}
