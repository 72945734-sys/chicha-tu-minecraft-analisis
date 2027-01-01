package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.BotanyRepository;
import com.elfr8d.chichatuminecraft.db.BotanyRepository.CirionTorchRecord;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.event.FurnitureBreakEvent;
import net.momirealms.craftengine.bukkit.api.event.FurniturePlaceEvent;
import net.momirealms.craftengine.bukkit.entity.furniture.BukkitFurniture;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Mega antorcha {@code ctm:cirion_peruano}:
 * <ul>
 *   <li>Sin límite global por jugador; límite espacial seguro de <b>1 Cirión por chunk</b>.</li>
 *   <li>Al colocarla, ilumina un área completa de <b>3×3 chunks (48×48)</b> con una rejilla
 *       <b>5×5 (25 focos)</b> de bloques invisibles {@code Material.LIGHT} (nivel 15).</li>
 *   <li>La colocación y limpieza se escalonan en lotes de {@value #LIGHT_BATCH_SIZE} focos por tick
 *       y solo tocan chunks cargados (diferido en {@link ChunkLoadEvent} si un chunk borde estaba
 *       descargado), evitando picos de iluminación y cargas síncronas.</li>
 *   <li>Usa índices en memoria {@code cirionByChunk} y {@code lightRefCounts} para mantener
 *       búsquedas {@code O(1)} en ruptura y partículas {@code O(P)} por jugador.</li>
 * </ul>
 */
public final class CirionTorchManager implements Listener {

    public static final String CIRION_ID = "ctm:cirion_peruano";
    public static final int LIGHT_BATCH_SIZE = 5;
    public static final int MAX_CIRIONS_PER_CHUNK = 1;

    /**
     * Offsets en X/Z relativos a {@code chunkMinX}/{@code chunkMinZ} para cubrir los 48 bloques
     * del área 3×3 chunks {@code [chunkMin - 16, chunkMin + 31]} con una rejilla uniforme 5×5
     * (espaciado de 10 bloques; distancia Manhattan máx. = 10 → luz ≥ 5 en todo el plano).
     */
    static final int[] GRID_OFFSETS_3X3 = {-12, -2, 8, 18, 28};

    private static final int[] Y_SEARCH_OFFSETS = {0, 1, -1, 2};
    private static final long PARTICLE_INTERVAL_TICKS = 30L;
    private static final double PARTICLE_RANGE_SQ = 24.0 * 24.0;
    private static final int PARTICLE_CHUNK_RADIUS = 2;

    private record PendingLightOp(String cirionPosKey, int x, int y, int z, boolean place) {}

    private final ChichaTuMinecraftCore plugin;
    private final BotanyRepository repo;
    private final ConcurrentHashMap<String, CirionTorchRecord> cachedCirions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> cirionByChunk = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Integer> lightRefCounts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<PendingLightOp>> pendingChunkOps = new ConcurrentHashMap<>();
    private final Set<BukkitTask> activeBatchTasks = ConcurrentHashMap.newKeySet();
    private BukkitTask particleTask;
    private int tickCounter = 0;

    public CirionTorchManager(ChichaTuMinecraftCore plugin, BotanyRepository repo) {
        this.plugin = plugin;
        this.repo = repo;
    }

    public void start() {
        stop();
        if (repo != null) {
            for (CirionTorchRecord rec : repo.listAllCirions()) {
                indexCirionRecord(rec);
            }
        }
        this.particleTask = Bukkit.getScheduler().runTaskTimer(plugin, this::emitParticles, 40L, PARTICLE_INTERVAL_TICKS);
    }

    public void stop() {
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
        for (BukkitTask t : activeBatchTasks) {
            if (t != null) {
                t.cancel();
            }
        }
        activeBatchTasks.clear();
        cachedCirions.clear();
        cirionByChunk.clear();
        lightRefCounts.clear();
        pendingChunkOps.clear();
    }

    // ==================== HELPERS PUROS (JUNIT 5 TESTEABLES) ====================

    /**
     * Devuelve las 25 posiciones (rejilla 5×5) de luz nivel 15 cubriendo el área de
     * 3×3 chunks (48×48 bloques) centrada en el chunk que contiene {@code (blockX, blockY, blockZ)}.
     */
    public static List<int[]> computeChunkLightGridOffsets(int blockX, int blockY, int blockZ) {
        int chunkMinX = Math.floorDiv(blockX, 16) * 16;
        int chunkMinZ = Math.floorDiv(blockZ, 16) * 16;
        int lightY = blockY + 1;
        List<int[]> out = new ArrayList<>(GRID_OFFSETS_3X3.length * GRID_OFFSETS_3X3.length);
        for (int dx : GRID_OFFSETS_3X3) {
            for (int dz : GRID_OFFSETS_3X3) {
                out.add(new int[]{chunkMinX + dx, lightY, chunkMinZ + dz});
            }
        }
        return List.copyOf(out);
    }

    /**
     * Valida si ya existe otro Cirión en el mismo chunk (límite espacial: máx. 1 por chunk).
     */
    public static boolean isChunkOccupiedByOtherCirion(
        Map<String, String> cirionsByChunk,
        String world,
        int blockX,
        int blockY,
        int blockZ
    ) {
        if (cirionsByChunk == null || world == null || world.isBlank()) {
            return false;
        }
        String existingPos = cirionsByChunk.get(chunkKeyFromBlock(world, blockX, blockZ));
        if (existingPos == null) {
            return false;
        }
        return !existingPos.equals(posKey(world, blockX, blockY, blockZ));
    }

    /**
     * Incrementa el contador de referencias de luces para un Cirión.
     */
    public static void addLightRefs(Map<String, Integer> refCounts, String world, List<int[]> coords) {
        if (refCounts == null || world == null || coords == null) {
            return;
        }
        for (int[] c : coords) {
            if (c == null || c.length < 3) continue;
            refCounts.merge(worldCoordKey(world, c[0], c[1], c[2]), 1, Integer::sum);
        }
    }

    /**
     * Decrementa el contador de referencias para cada luz de un Cirión roto y devuelve
     * únicamente las coordenadas cuyo contador llegó a 0 (seguras para limpiar a AIR).
     */
    public static List<int[]> releaseLightRefsAndCollectUnreferenced(
        Map<String, Integer> refCounts,
        String world,
        List<int[]> coords
    ) {
        if (coords == null || coords.isEmpty()) {
            return List.of();
        }
        List<int[]> toRemove = new ArrayList<>();
        for (int[] c : coords) {
            if (c == null || c.length < 3) continue;
            String key = worldCoordKey(world, c[0], c[1], c[2]);
            if (refCounts == null) {
                toRemove.add(c);
                continue;
            }
            Integer remaining = refCounts.compute(key, (k, v) -> (v == null || v <= 1) ? null : v - 1);
            if (remaining == null) {
                toRemove.add(c);
            }
        }
        return List.copyOf(toRemove);
    }

    public static String encodeLightCoords(List<int[]> coords) {
        if (coords == null || coords.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int[] c : coords) {
            if (c == null || c.length < 3) continue;
            if (!sb.isEmpty()) sb.append(';');
            sb.append(c[0]).append(',').append(c[1]).append(',').append(c[2]);
        }
        return sb.toString();
    }

    public static List<int[]> decodeLightCoords(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<int[]> out = new ArrayList<>();
        for (String token : csv.split(";")) {
            String[] parts = token.trim().split(",");
            if (parts.length != 3) continue;
            try {
                out.add(new int[]{
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())
                });
            } catch (NumberFormatException ignored) {
            }
        }
        return List.copyOf(out);
    }

    public static String chunkKey(String world, int chunkX, int chunkZ) {
        return world + ":" + chunkX + ":" + chunkZ;
    }

    public static String chunkKeyFromBlock(String world, int blockX, int blockZ) {
        return chunkKey(world, Math.floorDiv(blockX, 16), Math.floorDiv(blockZ, 16));
    }

    public static String posKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    public static String worldCoordKey(String world, int x, int y, int z) {
        return world + ":" + x + "," + y + "," + z;
    }

    // ==================== EVENTOS CRAFTENGINE Y PAPER ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFurniturePlaceGuard(FurniturePlaceEvent event) {
        BukkitFurniture furniture = event.furniture();
        if (furniture == null || !CIRION_ID.equals(furniture.id().asString())) {
            return;
        }
        Location loc = event.location();
        World w = loc.getWorld();
        if (w == null) {
            return;
        }
        if (isChunkOccupiedByOtherCirion(cirionByChunk, w.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) {
            event.setCancelled(true);
            Player player = event.player();
            if (player != null) {
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.7f, 1.0f);
                player.sendActionBar(TextUtil.mm(
                    "<#F87171>✖ Ya existe un Cirión en este chunk (máx. " + MAX_CIRIONS_PER_CHUNK
                        + " por chunk · ilumina 3×3 chunks)."
                ));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurniturePlace(FurniturePlaceEvent event) {
        BukkitFurniture furniture = event.furniture();
        if (furniture == null || !CIRION_ID.equals(furniture.id().asString())) {
            return;
        }
        Location loc = furniture.location();
        World w = loc.getWorld();
        if (w == null) {
            return;
        }

        int bx = loc.getBlockX();
        int by = loc.getBlockY();
        int bz = loc.getBlockZ();
        String worldName = w.getName();
        String pKey = posKey(worldName, bx, by, bz);
        String cKey = chunkKeyFromBlock(worldName, bx, bz);

        // Registrar de inmediato para bloquear colocaciones duplicadas mientras corren los lotes
        CirionTorchRecord initial = new CirionTorchRecord(worldName, bx, by, bz, "");
        cachedCirions.put(pKey, initial);
        cirionByChunk.put(cKey, pKey);
        if (repo != null) {
            repo.upsertCirion(initial);
        }

        Deque<int[]> queue = new ArrayDeque<>(computeChunkLightGridOffsets(bx, by, bz));
        List<int[]> placedLights = new ArrayList<>(queue.size());
        int totalTargets = queue.size();
        Player placer = event.player();

        w.playSound(loc, Sound.BLOCK_CANDLE_EXTINGUISH, SoundCategory.BLOCKS, 0.7f, 1.5f);
        w.spawnParticle(Particle.FLAME, loc.clone().add(0, 1.5, 0), 12, 0.15, 0.2, 0.15, 0.02);

        AtomicReference<BukkitTask> taskRef = new AtomicReference<>();
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // Si el cirión se rompió o reemplazó mientras aún se colocaban focos, detener y limpiar lo colocado
            if (cachedCirions.get(pKey) != initial) {
                cancelBatchTask(taskRef.get());
                if (!placedLights.isEmpty()) {
                    List<int[]> orphanRemovals = releaseLightRefsAndCollectUnreferenced(lightRefCounts, worldName, placedLights);
                    scheduleLightRemovalBatch(worldName, orphanRemovals);
                }
                return;
            }

            World liveWorld = Bukkit.getWorld(worldName);
            if (liveWorld == null) {
                cancelBatchTask(taskRef.get());
                return;
            }

            int processed = 0;
            while (processed < LIGHT_BATCH_SIZE && !queue.isEmpty()) {
                int[] target = queue.poll();
                processed++;
                int cx = Math.floorDiv(target[0], 16);
                int cz = Math.floorDiv(target[2], 16);
                if (!liveWorld.isChunkLoaded(cx, cz)) {
                    queuePendingOp(worldName, cx, cz, new PendingLightOp(pKey, target[0], target[1], target[2], true));
                    continue;
                }
                int[] placed = tryPlaceLightAtColumn(liveWorld, target[0], target[1], target[2]);
                if (placed != null) {
                    placedLights.add(placed);
                    lightRefCounts.merge(worldCoordKey(worldName, placed[0], placed[1], placed[2]), 1, Integer::sum);
                }
            }

            if (queue.isEmpty()) {
                cancelBatchTask(taskRef.get());
                CirionTorchRecord updated = new CirionTorchRecord(worldName, bx, by, bz, encodeLightCoords(placedLights));
                if (cachedCirions.replace(pKey, initial, updated)) {
                    if (repo != null) {
                        repo.upsertCirion(updated);
                    }
                    if (placer != null && placer.isOnline()) {
                        placer.sendActionBar(TextUtil.mm(
                            "<#FACC15>🕯 Cirión Peruano encendido · <#4ADE80>3×3 chunks iluminados ("
                                + placedLights.size() + "/" + totalTargets + " focos)."
                        ));
                    }
                } else if (!placedLights.isEmpty()) {
                    List<int[]> orphanRemovals = releaseLightRefsAndCollectUnreferenced(lightRefCounts, worldName, placedLights);
                    scheduleLightRemovalBatch(worldName, orphanRemovals);
                }
            }
        }, 0L, 1L);
        taskRef.set(task);
        activeBatchTasks.add(task);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFurnitureBreak(FurnitureBreakEvent event) {
        BukkitFurniture furniture = event.furniture();
        if (furniture == null || !CIRION_ID.equals(furniture.id().asString())) {
            return;
        }
        Location loc = furniture.location();
        World w = loc.getWorld();
        if (w == null) {
            return;
        }

        int bx = loc.getBlockX();
        int by = loc.getBlockY();
        int bz = loc.getBlockZ();
        String worldName = w.getName();
        String key = posKey(worldName, bx, by, bz);

        CirionTorchRecord rec = cachedCirions.remove(key);
        cirionByChunk.remove(chunkKeyFromBlock(worldName, bx, bz), key);
        if (rec == null && repo != null) {
            Optional<CirionTorchRecord> opt = repo.findCirion(worldName, bx, by, bz);
            rec = opt.orElse(null);
        }
        if (repo != null) {
            repo.deleteCirion(worldName, bx, by, bz);
        }
        if (rec == null) {
            return;
        }

        List<int[]> coords = decodeLightCoords(rec.lightsCsv());
        List<int[]> toRemove = releaseLightRefsAndCollectUnreferenced(lightRefCounts, worldName, coords);
        scheduleLightRemovalBatch(worldName, toRemove);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        World w = chunk.getWorld();
        String cKey = chunkKey(w.getName(), chunk.getX(), chunk.getZ());
        List<PendingLightOp> ops = pendingChunkOps.remove(cKey);
        if (ops == null || ops.isEmpty()) {
            return;
        }

        Map<String, List<int[]>> newlyPlacedByCirion = new ConcurrentHashMap<>();
        for (PendingLightOp op : ops) {
            if (op.place()) {
                if (!cachedCirions.containsKey(op.cirionPosKey())) {
                    continue;
                }
                int[] placed = tryPlaceLightAtColumn(w, op.x(), op.y(), op.z());
                if (placed != null) {
                    lightRefCounts.merge(worldCoordKey(w.getName(), placed[0], placed[1], placed[2]), 1, Integer::sum);
                    newlyPlacedByCirion.computeIfAbsent(op.cirionPosKey(), k -> new ArrayList<>()).add(placed);
                }
            } else {
                String coordKey = worldCoordKey(w.getName(), op.x(), op.y(), op.z());
                if (lightRefCounts.getOrDefault(coordKey, 0) <= 0) {
                    Block b = w.getBlockAt(op.x(), op.y(), op.z());
                    if (b.getType() == Material.LIGHT) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }

        for (Map.Entry<String, List<int[]>> entry : newlyPlacedByCirion.entrySet()) {
            CirionTorchRecord cur = cachedCirions.get(entry.getKey());
            if (cur == null) continue;
            List<int[]> merged = new ArrayList<>(decodeLightCoords(cur.lightsCsv()));
            merged.addAll(entry.getValue());
            CirionTorchRecord updated = new CirionTorchRecord(cur.world(), cur.x(), cur.y(), cur.z(), encodeLightCoords(merged));
            cachedCirions.put(entry.getKey(), updated);
            if (repo != null) {
                repo.upsertCirion(updated);
            }
        }
    }

    // ==================== INTERNOS ====================

    private void indexCirionRecord(CirionTorchRecord rec) {
        if (rec == null || rec.world() == null || rec.world().isBlank()) {
            return;
        }
        String pKey = posKey(rec.world(), rec.x(), rec.y(), rec.z());
        cachedCirions.put(pKey, rec);
        cirionByChunk.put(chunkKeyFromBlock(rec.world(), rec.x(), rec.z()), pKey);
        addLightRefs(lightRefCounts, rec.world(), decodeLightCoords(rec.lightsCsv()));
    }

    private int[] tryPlaceLightAtColumn(World w, int x, int baseY, int z) {
        int minY = w.getMinHeight();
        int maxY = w.getMaxHeight() - 1;
        for (int dy : Y_SEARCH_OFFSETS) {
            int y = baseY + dy;
            if (y < minY || y > maxY) {
                continue;
            }
            Block cand = w.getBlockAt(x, y, z);
            if (cand.getType() == Material.AIR || cand.getType() == Material.LIGHT) {
                if (cand.getType() == Material.AIR) {
                    Levelled lightData = (Levelled) Bukkit.createBlockData(Material.LIGHT);
                    lightData.setLevel(15);
                    cand.setBlockData(lightData, false);
                }
                return new int[]{cand.getX(), cand.getY(), cand.getZ()};
            }
        }
        return null;
    }

    private void scheduleLightRemovalBatch(String worldName, List<int[]> coordsToRemove) {
        if (coordsToRemove == null || coordsToRemove.isEmpty()) {
            return;
        }
        Deque<int[]> queue = new ArrayDeque<>(coordsToRemove);
        AtomicReference<BukkitTask> taskRef = new AtomicReference<>();
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            World liveWorld = Bukkit.getWorld(worldName);
            if (liveWorld == null) {
                cancelBatchTask(taskRef.get());
                return;
            }
            int processed = 0;
            while (processed < LIGHT_BATCH_SIZE && !queue.isEmpty()) {
                int[] c = queue.poll();
                processed++;
                String coordKey = worldCoordKey(worldName, c[0], c[1], c[2]);
                if (lightRefCounts.getOrDefault(coordKey, 0) > 0) {
                    continue;
                }
                int cx = Math.floorDiv(c[0], 16);
                int cz = Math.floorDiv(c[2], 16);
                if (!liveWorld.isChunkLoaded(cx, cz)) {
                    queuePendingOp(worldName, cx, cz, new PendingLightOp("", c[0], c[1], c[2], false));
                    continue;
                }
                Block b = liveWorld.getBlockAt(c[0], c[1], c[2]);
                if (b.getType() == Material.LIGHT) {
                    b.setType(Material.AIR, false);
                }
            }
            if (queue.isEmpty()) {
                cancelBatchTask(taskRef.get());
            }
        }, 0L, 1L);
        taskRef.set(task);
        activeBatchTasks.add(task);
    }

    private void queuePendingOp(String worldName, int chunkX, int chunkZ, PendingLightOp op) {
        String cKey = chunkKey(worldName, chunkX, chunkZ);
        pendingChunkOps.computeIfAbsent(cKey, k -> java.util.Collections.synchronizedList(new ArrayList<>())).add(op);
    }

    private void cancelBatchTask(BukkitTask task) {
        if (task != null) {
            task.cancel();
            activeBatchTasks.remove(task);
        }
    }

    private void emitParticles() {
        if (cirionByChunk.isEmpty()) {
            return;
        }
        tickCounter++;
        boolean emitEndRod = (tickCounter % 2 == 0);
        Set<String> emittedThisTick = new HashSet<>();

        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            String worldName = w.getName();
            Location pLoc = p.getLocation();
            int baseCx = Math.floorDiv(pLoc.getBlockX(), 16);
            int baseCz = Math.floorDiv(pLoc.getBlockZ(), 16);

            for (int dcx = -PARTICLE_CHUNK_RADIUS; dcx <= PARTICLE_CHUNK_RADIUS; dcx++) {
                for (int dcz = -PARTICLE_CHUNK_RADIUS; dcz <= PARTICLE_CHUNK_RADIUS; dcz++) {
                    String posKey = cirionByChunk.get(chunkKey(worldName, baseCx + dcx, baseCz + dcz));
                    if (posKey == null || emittedThisTick.contains(posKey)) {
                        continue;
                    }
                    CirionTorchRecord rec = cachedCirions.get(posKey);
                    if (rec == null || !w.isChunkLoaded(rec.x() >> 4, rec.z() >> 4)) {
                        continue;
                    }
                    double cx = rec.x() + 0.5;
                    double cy = rec.y() + 1.55;
                    double cz = rec.z() + 0.5;
                    double dx = pLoc.getX() - cx;
                    double dy = pLoc.getY() - cy;
                    double dz = pLoc.getZ() - cz;
                    if (dx * dx + dy * dy + dz * dz > PARTICLE_RANGE_SQ) {
                        continue;
                    }
                    emittedThisTick.add(posKey);
                    Location fx = new Location(w, cx, cy, cz);
                    w.spawnParticle(Particle.FLAME, fx, 1, 0.04, 0.05, 0.04, 0.005);
                    if (emitEndRod) {
                        w.spawnParticle(Particle.END_ROD, fx, 1, 0.12, 0.15, 0.12, 0.005);
                    }
                }
            }
        }
    }
}
