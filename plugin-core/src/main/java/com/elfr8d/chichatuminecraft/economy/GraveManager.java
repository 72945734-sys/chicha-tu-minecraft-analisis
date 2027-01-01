package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persistent SQLite Tombstone / Grave System (Spec 04 §3.1):
 *   - 00:00 -> 15:00: Private grace (owner only)
 *   - 15:00 -> 20:00: Public loot window (anyone)
 *   - 20:00: Expires & cleans up
 *   - Timers advance only while the grave's chunk is loaded with ENTITY_TICKING (like vanilla item despawn).
 *   - Persisted across restarts in SQLite; purged permanently in La Rinconada at 6:00 AM reset.
 */
public final class GraveManager implements Listener {

    static final long MAX_TICK_STEP_MS = 5_000L;
    static final long PERSIST_INTERVAL_MS = 10_000L;

    private final ChichaTuMinecraftCore plugin;
    private final Map<String, ActiveGrave> activeGraves = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCombatMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> tpCooldownUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> pendingTpConfirmUntilMs = new ConcurrentHashMap<>();
    private BukkitTask tickTask;
    private long lastTickWallMs;

    private static final class ActiveGrave {
        final DatabaseManager.GraveRecord record;
        UUID hologramUuid;
        long elapsedMs;
        long lastPersistedElapsedMs;
        boolean wasTicking;

        ActiveGrave(DatabaseManager.GraveRecord record) {
            this.record = record;
            this.elapsedMs = Math.max(0L, record.elapsedMs());
            this.lastPersistedElapsedMs = this.elapsedMs;
            this.wasTicking = false;
        }
    }

    public GraveManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        lastTickWallMs = System.currentTimeMillis();
        // Restore persisted graves from SQLite
        for (DatabaseManager.GraveRecord rec : plugin.db().getAllGraves()) {
            ActiveGrave ag = new ActiveGrave(rec);
            activeGraves.put(rec.graveId(), ag);
            spawnVisuals(ag);
        }

        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickGraves, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (ActiveGrave ag : activeGraves.values()) {
            persistElapsedIfNeeded(ag, true);
            removeHologram(ag);
        }
    }

    static long computeTickStepMs(long previousWallMs, long nowMs) {
        if (previousWallMs <= 0L || nowMs <= previousWallMs) return 0L;
        return Math.min(MAX_TICK_STEP_MS, nowMs - previousWallMs);
    }

    static long advanceElapsedMs(long currentElapsedMs, long stepMs, boolean chunkEntityTicking) {
        long base = Math.max(0L, currentElapsedMs);
        if (!chunkEntityTicking || stepMs <= 0L) return base;
        return base + stepMs;
    }

    static boolean isGravePublic(long elapsedMs, long privateMs) {
        return elapsedMs >= privateMs;
    }

    static boolean isGraveExpired(long elapsedMs, long totalMs) {
        return elapsedMs >= totalMs;
    }

    static boolean shouldPersistElapsed(long elapsedMs, long lastPersistedElapsedMs, boolean forceFlush) {
        return elapsedMs != lastPersistedElapsedMs
            && (forceFlush || (elapsedMs - lastPersistedElapsedMs) >= PERSIST_INTERVAL_MS);
    }

    static String formatHologramMiniMessage(String ownerName, long elapsedMs, long privateMs, long totalMs) {
        String line2 = !isGravePublic(elapsedMs, privateMs)
            ? "<#38BDF8>🔒 Solo dueño — " + TextUtil.formatDuration((privateMs - elapsedMs + 999) / 1000)
            : "<#F87171>🔓 ¡Pública! — Desaparece en " + TextUtil.formatDuration(Math.max(0L, totalMs - elapsedMs + 999) / 1000);
        return "<#FACC15><bold>✝ Lápida de " + ownerName + "</bold>\n" + line2;
    }

    private long privateMs() {
        return plugin.getConfig().getLong("graves.private_minutes", 15L) * 60_000L;
    }

    private long totalMs() {
        return (plugin.getConfig().getLong("graves.private_minutes", 15L)
            + plugin.getConfig().getLong("graves.public_minutes", 5L)) * 60_000L;
    }

    public static boolean shouldBypassGrave(boolean choroActive, boolean assassinActive, boolean assassinVulnerable) {
        return choroActive || assassinActive || assassinVulnerable;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack it : event.getDrops()) {
            if (it != null && !it.getType().isAir()) {
                drops.add(it.clone());
            }
        }
        if (drops.isEmpty()) return;

        if (plugin.clandestine() != null) {
            var clan = plugin.clandestine();
            UUID uid = p.getUniqueId();
            if (shouldBypassGrave(clan.isChoroActive(uid), clan.isAssassinActive(uid), clan.isAssassinVulnerable(uid))) {
                p.sendMessage(TextUtil.msg("<#F87171>✝ Tenías un oficio clandestino activo: no se creó lápida y todos tus ítems cayeron al suelo."));
                return;
            }
        }

        event.getDrops().clear();
        Location safe = findSafeLocation(p.getLocation());
        String encoded = serializeItems(drops);
        String graveId = "grave_" + p.getUniqueId().toString().substring(0, 8) + "_" + System.currentTimeMillis();

        boolean abuseProtected = plugin.pvpAbuse() != null && plugin.pvpAbuse().consumeAbuseProtectedDeath(p.getUniqueId());
        DatabaseManager.GraveRecord rec = new DatabaseManager.GraveRecord(
            graveId, p.getUniqueId(), p.getName(), safe.getWorld().getName(),
            safe.getBlockX(), safe.getBlockY(), safe.getBlockZ(),
            System.currentTimeMillis(), 0L, encoded, abuseProtected
        );
        plugin.db().saveGrave(rec);

        ActiveGrave ag = new ActiveGrave(rec);
        activeGraves.put(graveId, ag);
        spawnVisuals(ag);

        long privMin = plugin.getConfig().getLong("graves.private_minutes", 15L);
        long pubMin = plugin.getConfig().getLong("graves.public_minutes", 5L);
        if (abuseProtected) {
            p.sendMessage(TextUtil.msg("<#4ADE80>✝ Tu lápida se creó en <#38BDF8>[" + safe.getBlockX() + ", "
                + safe.getBlockY() + ", " + safe.getBlockZ() + "] <#94A3B8>(" + safe.getWorld().getName()
                + ") — <#4ADE80>🛡 100% Protegida por muerte abusiva (nunca será pública)."));
        } else {
            p.sendMessage(TextUtil.msg("<#FACC15>✝ Tu lápida se creó en <#38BDF8>[" + safe.getBlockX() + ", "
                + safe.getBlockY() + ", " + safe.getBlockZ() + "] <#94A3B8>(" + safe.getWorld().getName()
                + ") — Privada " + privMin + "m, luego pública " + pubMin + "m (solo corre con chunk cargado)."));
        }
        if (plugin.isRinconada(safe.getWorld())) {
            p.sendMessage(TextUtil.msg("<#F87171>⚠ Atención: las lápidas en La Rinconada se pierden permanentemente al reinicio de las 6:00 AM PET."));
        }
        if (canUseGraveTp(p)) {
            double cost = tpCostSoles();
            p.sendMessage(TextUtil.msg("<#CBD5E1>Rango 5+: puedes volver con <click:run_command:'/tumba tp'><#FACC15><underlined>/tumba tp</underlined></click> <#94A3B8>(" + TextUtil.formatSoles(cost) + ")."));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombatDamage(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();
        if (event.getEntity() instanceof Player victim) {
            lastCombatMs.put(victim.getUniqueId(), now);
        }
        if (event.getDamager() instanceof Player attacker) {
            lastCombatMs.put(attacker.getUniqueId(), now);
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player attacker) {
            lastCombatMs.put(attacker.getUniqueId(), now);
        }
    }

    public boolean canUseGraveTp(Player p) {
        if (p.hasPermission("ctm.grave.tp") || p.hasPermission("ctm.admin")) {
            return true;
        }
        return plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel() >= 5;
    }

    public double tpCostSoles() {
        var eco = plugin.economyConfig();
        return Math.max(eco.graveTpMinCost(), eco.graveTpCost());
    }

    private long tpCooldownMs() {
        return Math.max(1L, plugin.economyConfig().graveTpCooldownMinutes()) * 60_000L;
    }

    private long combatTagMs() {
        return Math.max(5L, plugin.getConfig().getLong("graves.combat_tag_seconds", 15L)) * 1000L;
    }

    private ActiveGrave findLatestGraveFor(UUID ownerUuid) {
        ActiveGrave latest = null;
        for (ActiveGrave ag : activeGraves.values()) {
            if (ag.record.ownerUuid().equals(ownerUuid)) {
                if (latest == null || ag.record.createdAt() > latest.record.createdAt()) {
                    latest = ag;
                }
            }
        }
        return latest;
    }

    public boolean handleGraveTpCommand(Player p, boolean confirmed) {
        if (!canUseGraveTp(p)) {
            p.sendMessage(TextUtil.msg("<#F87171>Requiere <#FACC15>Rango 5 (Inca / Virrey) <#F87171>para teletransportarte a tu tumba."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return true;
        }

        long now = System.currentTimeMillis();
        long combatUntil = lastCombatMs.getOrDefault(p.getUniqueId(), 0L) + combatTagMs();
        if (now < combatUntil) {
            long rem = (combatUntil - now + 999) / 1000;
            p.sendMessage(TextUtil.msg("<#F87171>No puedes usar /tumba tp en combate. Espera <#FACC15>" + rem + "s<#F87171>."));
            return true;
        }

        long cdUntil = tpCooldownUntilMs.getOrDefault(p.getUniqueId(), 0L);
        if (now < cdUntil && !p.hasPermission("ctm.admin")) {
            long rem = (cdUntil - now + 999) / 1000;
            p.sendMessage(TextUtil.msg("<#F87171>Cooldown activo de /tumba tp: <#FACC15>" + TextUtil.formatDuration(rem) + "<#F87171>."));
            return true;
        }

        ActiveGrave grave = findLatestGraveFor(p.getUniqueId());
        if (grave == null) {
            p.sendMessage(TextUtil.msg("<#F87171>No tienes ninguna lápida activa en este momento."));
            return true;
        }

        World w = Bukkit.getWorld(grave.record.world());
        if (w == null) {
            p.sendMessage(TextUtil.msg("<#F87171>El mundo de tu lápida no está disponible."));
            return true;
        }

        double cost = tpCostSoles();
        if (!plugin.eco().has(p, cost)) {
            double missing = cost - plugin.eco().getBalance(p);
            p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing)
                + " <#F87171>para usar /tumba tp (costo: <#FACC15>" + TextUtil.formatSoles(cost) + "<#F87171>)."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return true;
        }

        if (!confirmed) {
            pendingTpConfirmUntilMs.put(p.getUniqueId(), now + 20_000L);
            p.sendMessage(TextUtil.msg("<#FACC15>⚠ Confirmación requerida: <#CBD5E1>Teletransportarte a tu lápida en <#38BDF8>["
                + grave.record.x() + ", " + grave.record.y() + ", " + grave.record.z() + "] <#CBD5E1>cuesta <#FACC15>"
                + TextUtil.formatSoles(cost) + "<#CBD5E1>."));
            p.sendMessage(TextUtil.msg("<click:run_command:'/tumba tp confirmar'><#4ADE80><bold>[✔ CONFIRMAR TP (-"
                + TextUtil.formatSoles(cost) + ")]</bold></click> <#94A3B8>(expira en 20s)"));
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.0f);
            return true;
        }

        long confirmUntil = pendingTpConfirmUntilMs.getOrDefault(p.getUniqueId(), 0L);
        if (now > confirmUntil) {
            p.sendMessage(TextUtil.msg("<#F87171>La confirmación expiró. Ejecuta <#FACC15>/tumba tp <#F87171>nuevamente."));
            return true;
        }
        pendingTpConfirmUntilMs.remove(p.getUniqueId());

        if (!plugin.eco().withdraw(p, cost)) {
            p.sendMessage(TextUtil.msg("<#F87171>No se pudo procesar el cobro de " + TextUtil.formatSoles(cost) + "."));
            return true;
        }

        Location dest = new Location(w, grave.record.x() + 0.5, grave.record.y() + 1.0, grave.record.z() + 0.5,
            p.getLocation().getYaw(), p.getLocation().getPitch());
        p.teleport(dest);
        tpCooldownUntilMs.put(p.getUniqueId(), now + tpCooldownMs());
        p.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Teletransportado a tu lápida por <#FACC15>" + TextUtil.formatSoles(cost) + "<#4ADE80>."));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractGrave(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;

        Block b = event.getClickedBlock();
        ActiveGrave found = findGraveAt(b.getLocation());
        if (found == null) return;

        event.setCancelled(true);
        Player p = event.getPlayer();
        long elapsed = found.elapsedMs;
        boolean isOwner = p.getUniqueId().equals(found.record.ownerUuid()) || p.hasPermission("ctm.admin");
        boolean isAbuseProtected = found.record.abuseProtected();
        boolean isPublic = !isAbuseProtected && isGravePublic(elapsed, privateMs());

        if (!isOwner && !isPublic) {
            if (isAbuseProtected) {
                p.sendActionBar(TextUtil.mm("<#4ADE80>🛡 Lápida protegida de <#FACC15>" + found.record.ownerName()
                    + " <#94A3B8>(muerte abusiva: solo su dueño puede abrirla)"));
            } else {
                long remSec = (privateMs() - elapsed + 999) / 1000;
                p.sendActionBar(TextUtil.mm("<#F87171>🔒 Lápida privada de <#FACC15>" + found.record.ownerName()
                    + " <#94A3B8>(pública en " + TextUtil.formatDuration(remSec) + ")"));
            }
            p.playSound(p.getLocation(), Sound.BLOCK_CHEST_LOCKED, 0.8f, 1.0f);
            return;
        }

        // Remove-before-grant atomic lock against double-interaction
        if (activeGraves.get(found.record.graveId()) == null) return;
        destroyGrave(found);

        List<ItemStack> items = deserializeItems(found.record.itemsBase64());
        for (ItemStack it : items) {
            ItemUtil.giveOrDrop(p, it);
        }
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.3f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Recuperaste el contenido de la lápida de <#FACC15>" + found.record.ownerName() + "<#4ADE80>."));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakGraveBlock(BlockBreakEvent event) {
        if (findGraveAt(event.getBlock().getLocation()) != null) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(TextUtil.mm("<#FACC15>Haz clic derecho en la lápida para recoger el inventario."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplodeGrave(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> findGraveAt(b.getLocation()) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplodeGrave(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> findGraveAt(b.getLocation()) != null);
    }

    @EventHandler
    public void onChunkLoadRestoreGraves(ChunkLoadEvent event) {
        String worldName = event.getWorld().getName();
        int cx = event.getChunk().getX();
        int cz = event.getChunk().getZ();
        for (ActiveGrave ag : activeGraves.values()) {
            if (ag.record.world().equals(worldName)
                    && (ag.record.x() >> 4) == cx && (ag.record.z() >> 4) == cz
                    && (ag.hologramUuid == null || Bukkit.getEntity(ag.hologramUuid) == null)) {
                spawnVisuals(ag);
            }
        }
    }

    @EventHandler
    public void onChunkUnloadGraves(ChunkUnloadEvent event) {
        String worldName = event.getWorld().getName();
        int cx = event.getChunk().getX();
        int cz = event.getChunk().getZ();
        for (ActiveGrave ag : activeGraves.values()) {
            if (ag.record.world().equals(worldName)
                    && (ag.record.x() >> 4) == cx && (ag.record.z() >> 4) == cz) {
                ag.wasTicking = false;
                persistElapsedIfNeeded(ag, true);
                removeHologram(ag);
            }
        }
    }

    public int purgeRinconadaGraves() {
        int removed = 0;
        for (ActiveGrave ag : new ArrayList<>(activeGraves.values())) {
            World w = Bukkit.getWorld(ag.record.world());
            if ((w != null && plugin.isRinconada(w)) || ag.record.world().toLowerCase().contains("rinconada")) {
                destroyGrave(ag);
                removed++;
            }
        }
        String cfgWorld = plugin.getConfig().getString("worlds.rinconada", "world_ctm_la_rinconada");
        plugin.db().purgeGravesInWorld(cfgWorld);
        return removed;
    }

    private boolean isGraveChunkTicking(DatabaseManager.GraveRecord rec) {
        World w = Bukkit.getWorld(rec.world());
        if (w == null) return false;
        int cx = rec.x() >> 4;
        int cz = rec.z() >> 4;
        if (!w.isChunkLoaded(cx, cz)) return false;
        Chunk chunk = w.getChunkAt(cx, cz);
        return chunk.getLoadLevel() == Chunk.LoadLevel.ENTITY_TICKING;
    }

    private void persistElapsedIfNeeded(ActiveGrave ag, boolean forceFlush) {
        if (shouldPersistElapsed(ag.elapsedMs, ag.lastPersistedElapsedMs, forceFlush)) {
            plugin.db().updateGraveElapsedMs(ag.record.graveId(), ag.elapsedMs);
            ag.lastPersistedElapsedMs = ag.elapsedMs;
        }
    }

    private void tickGraves() {
        long now = System.currentTimeMillis();
        long stepMs = computeTickStepMs(lastTickWallMs, now);
        lastTickWallMs = now;
        long priv = privateMs();
        long tot = totalMs();

        for (ActiveGrave ag : new ArrayList<>(activeGraves.values())) {
            boolean ticking = isGraveChunkTicking(ag.record);
            if (!ticking) {
                if (ag.wasTicking) {
                    ag.wasTicking = false;
                    persistElapsedIfNeeded(ag, true);
                }
                continue;
            }
            ag.wasTicking = true;
            long effectiveStep = Math.min(stepMs, Math.max(0L, now - ag.record.createdAt()));
            ag.elapsedMs = advanceElapsedMs(ag.elapsedMs, effectiveStep, true);
            if (!ag.record.abuseProtected() && isGraveExpired(ag.elapsedMs, tot)) {
                destroyGrave(ag);
                continue;
            }
            persistElapsedIfNeeded(ag, false);
            Entity e = (ag.hologramUuid != null) ? Bukkit.getEntity(ag.hologramUuid) : null;
            if (!(e instanceof TextDisplay td)) {
                spawnVisuals(ag);
            } else {
                String text = ag.record.abuseProtected()
                    ? "<#4ADE80>🛡 Lápida Protegida\n<#FACC15>" + ag.record.ownerName() + "\n<#94A3B8>Solo su dueño"
                    : formatHologramMiniMessage(ag.record.ownerName(), ag.elapsedMs, priv, tot);
                td.text(TextUtil.mm(text));
            }
        }
    }

    private void spawnVisuals(ActiveGrave ag) {
        World w = Bukkit.getWorld(ag.record.world());
        if (w == null) return;
        Location loc = new Location(w, ag.record.x(), ag.record.y(), ag.record.z());
        if (!w.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;

        Block below = loc.clone().add(0, -1, 0).getBlock();
        if (!below.getType().isSolid()) {
            below.setType(Material.COBBLESTONE, false);
        }
        Block marker = loc.getBlock();
        if (marker.getType().isAir() || marker.isLiquid() || marker.isPassable()) {
            marker.setType(Material.POLISHED_BLACKSTONE_WALL, false);
        }

        removeHologram(ag);
        Location holoLoc = loc.clone().add(0.5, 1.35, 0.5);
        TextDisplay td = (TextDisplay) w.spawnEntity(holoLoc, EntityType.TEXT_DISPLAY);
        td.setBillboard(Display.Billboard.CENTER);
        td.setSeeThrough(false);
        td.setPersistent(false);
        String holoText = ag.record.abuseProtected()
            ? "<#4ADE80>🛡 Lápida Protegida\n<#FACC15>" + ag.record.ownerName() + "\n<#94A3B8>Solo su dueño"
            : formatHologramMiniMessage(ag.record.ownerName(), ag.elapsedMs, privateMs(), totalMs());
        td.text(TextUtil.mm(holoText));
        ag.hologramUuid = td.getUniqueId();
    }

    private void removeHologram(ActiveGrave ag) {
        if (ag.hologramUuid != null) {
            Entity e = Bukkit.getEntity(ag.hologramUuid);
            if (e != null) e.remove();
            ag.hologramUuid = null;
        }
    }

    private void destroyGrave(ActiveGrave ag) {
        activeGraves.remove(ag.record.graveId());
        plugin.db().deleteGrave(ag.record.graveId());
        removeHologram(ag);
        World w = Bukkit.getWorld(ag.record.world());
        if (w != null && w.isChunkLoaded(ag.record.x() >> 4, ag.record.z() >> 4)) {
            Block b = w.getBlockAt(ag.record.x(), ag.record.y(), ag.record.z());
            if (b.getType() == Material.POLISHED_BLACKSTONE_WALL) {
                b.setType(Material.AIR, false);
            }
        }
    }

    private ActiveGrave findGraveAt(Location loc) {
        for (ActiveGrave ag : activeGraves.values()) {
            if (ag.record.world().equals(loc.getWorld().getName())
                    && ag.record.x() == loc.getBlockX()
                    && ag.record.y() == loc.getBlockY()
                    && ag.record.z() == loc.getBlockZ()) {
                return ag;
            }
        }
        return null;
    }

    private Location findSafeLocation(Location raw) {
        World w = raw.getWorld();
        int x = raw.getBlockX();
        int z = raw.getBlockZ();
        int y = Math.max(w.getMinHeight() + 2, Math.min(w.getMaxHeight() - 3, raw.getBlockY()));
        Location loc = new Location(w, x, y, z);
        // Move up out of lava if needed
        int tries = 0;
        while (loc.getBlock().getType() == Material.LAVA && tries < 12 && loc.getBlockY() < w.getMaxHeight() - 3) {
            loc.add(0, 1, 0);
            tries++;
        }
        // Avoid colliding with an existing grave at exact same coordinates
        if (findGraveAt(loc) != null) {
            int[][] offsets = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{-1,-1},{0,2}};
            for (int[] off : offsets) {
                Location cand = loc.clone().add(off[0], off.length > 2 ? off[2] : 0, off[1]);
                if (findGraveAt(cand) == null) {
                    return cand;
                }
            }
        }
        return loc;
    }

    private String serializeItems(List<ItemStack> items) {
        byte[] bytes = ItemStack.serializeItemsAsBytes(items);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private List<ItemStack> deserializeItems(String b64) {
        if (b64 == null || b64.isEmpty()) return List.of();
        try {
            byte[] bytes = Base64.getDecoder().decode(b64);
            ItemStack[] arr = ItemStack.deserializeItemsFromBytes(bytes);
            List<ItemStack> out = new ArrayList<>();
            for (ItemStack it : arr) {
                if (it != null && !it.getType().isAir()) out.add(it);
            }
            return out;
        } catch (Throwable t) {
            return List.of();
        }
    }
}
