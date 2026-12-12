package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.sk89q.worldedit.math.BlockVector3;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.api.CraftEngineFurniture;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mega-Aldea "Las Cucardas" (Spec 04 §4.4 & Spec 05 §4.1):
 *   - 1 single max-size Jigsaw Mega-Village transformed automatically with CraftEngine Peruvian blocks/furniture,
 *     WorldGuard safe zone, and 12-18 FancyNpcs reusing 6 skins (max 3 copies each).
 *   - Coords [X, Y, Z] persisted in SQLite (server_kv 'cucardas_location') and displayed live in /menu Slot 22 & /glosario.
 *   - Service: 1,000 S/, 10% roll for +0.5 heart (+1.0 HP) up to +3 hearts (+6.0 HP) via independent AttributeModifier
 *     ctm:cucardas_extra_hp + cosmetic 5-min "Deslechado" state; resets cleanly to 0 on PlayerDeathEvent.
 */
public final class CucardasManager implements Listener {

    public static final String KV_LOCATION = "cucardas_location";

    private static final List<String> NPC_NAMES = List.of(
        "Rubí", "Esmeralda", "Vanessa", "Katiuska", "Marisol", "Génesis",
        "Xiomara", "Milagros", "Fiorella", "Camila", "Dayana", "Jazmín",
        "Valeria", "Lucero", "Estrella"
    );

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Long> serviceCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Long> deslechadoUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> venerealUntil = new ConcurrentHashMap<>();
    private int venerealTickCounter = 0;
    private BukkitTask cosmeticTask;

    public CucardasManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        cosmeticTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            venerealTickCounter++;
            for (var it = deslechadoUntil.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                if (e.getValue() <= now) {
                    it.remove();
                    continue;
                }
                Player p = Bukkit.getPlayer(e.getKey());
                if (p != null && p.isOnline()) {
                    p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 2, 0.35, 0.15, 0.35, 0.01);
                }
            }
            for (var it = venerealUntil.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                if (e.getValue() <= now) {
                    it.remove();
                    plugin.db().setKv("venereal_" + e.getKey(), "0");
                    Player p = Bukkit.getPlayer(e.getKey());
                    if (p != null && p.isOnline()) {
                        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Te recuperaste de la <#84CC16>Enfermedad Venérea<#4ADE80>."));
                    }
                    continue;
                }
                Player p = Bukkit.getPlayer(e.getKey());
                if (p != null && p.isOnline()) {
                    long remSec = (e.getValue() - now + 999) / 1000;
                    if (venerealTickCounter % 4 == 0) {
                        p.sendActionBar(TextUtil.mm("<#84CC16>☣ Enfermedad Venérea <#94A3B8>("
                            + TextUtil.formatDuration(remSec) + ") · Usa Penicilina (/tienda)"));
                        p.getWorld().spawnParticle(Particle.SNEEZE, p.getLocation().add(0, 1.3, 0), 4, 0.35, 0.3, 0.35, 0.01);
                    }
                    if (venerealTickCounter % 16 == 0) {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 0, true, false, true));
                        p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40, 0, true, false, true));
                        p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 70, 0, true, false, true));
                    }
                }
            }
        }, 15L, 15L);
    }

    public void stop() {
        if (cosmeticTask != null) {
            cosmeticTask.cancel();
            cosmeticTask = null;
        }
    }

    public boolean isDeslechado(UUID uuid) {
        return deslechadoUntil.getOrDefault(uuid, 0L) > System.currentTimeMillis();
    }

    public long getDeslechadoRemainingSeconds(UUID uuid) {
        long rem = deslechadoUntil.getOrDefault(uuid, 0L) - System.currentTimeMillis();
        return rem > 0 ? (rem + 999) / 1000 : 0L;
    }

    public Optional<Location> getCucardasLocation() {
        Optional<String> raw = plugin.db().getKv(KV_LOCATION);
        if (raw.isEmpty()) return Optional.empty();
        String[] parts = raw.get().split(",");
        if (parts.length < 4) return Optional.empty();
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return Optional.empty();
        try {
            return Optional.of(new Location(w, Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3])));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public String formatCoordsAndDirection(Player player) {
        Optional<Location> opt = getCucardasLocation();
        if (opt.isEmpty()) {
            return "<#94A3B8>Pendiente de generar (/ctm setupcucardas)";
        }
        Location target = opt.get();
        String coords = "[" + target.getBlockX() + ", " + target.getBlockY() + ", " + target.getBlockZ() + "]";
        if (player == null || !player.getWorld().equals(target.getWorld())) {
            return "<#FACC15>" + coords + " <#94A3B8>(Overworld)";
        }
        int dist = (int) Math.round(player.getLocation().distance(target));
        String dir = cardinalDirection(player.getLocation(), target);
        return "<#FACC15>" + coords + " <#38BDF8>(" + dist + "m hacia " + dir + ")";
    }

    private String cardinalDirection(Location from, Location to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double angle = (Math.toDegrees(Math.atan2(dz, dx)) + 360.0) % 360.0;
        if (angle >= 337.5 || angle < 22.5) return "Este";
        if (angle < 67.5) return "Sureste";
        if (angle < 112.5) return "Sur";
        if (angle < 157.5) return "Suroeste";
        if (angle < 202.5) return "Oeste";
        if (angle < 247.5) return "Noroeste";
        if (angle < 292.5) return "Norte";
        return "Noreste";
    }

    public void saveLocation(World world, int x, int y, int z) {
        plugin.db().setKv(KV_LOCATION, world.getName() + "," + x + "," + y + "," + z);
    }

    /**
     * Requests a "Servicio" (1,000 S/, 5s cooldown, 10% roll for +0.5 heart up to +3 hearts via ctm:cucardas_extra_hp).
     */
    public boolean performService(Player p, String npcDisplayName) {
        long now = System.currentTimeMillis();
        long cdSec = plugin.getConfig().getLong("cucardas.cooldown_seconds", 5L);
        long until = serviceCooldown.getOrDefault(p.getUniqueId(), 0L);
        if (until > now) {
            p.sendActionBar(TextUtil.mm("<#F87171>⏳ Espera " + ((until - now + 999) / 1000) + "s antes de otro servicio."));
            return false;
        }

        var eco = plugin.economyConfig();
        double cost = eco.cucardasServiceCost();
        if (!plugin.eco().has(p, cost)) {
            double missing = cost - plugin.eco().getBalance(p);
            p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing) + " <#F87171>para el servicio. Usa <#FACC15>/jobs<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().withdraw(p, cost)) return false;
        if (plugin.tinka() != null) plugin.tinka().recordServiceFee(p, cost);

        serviceCooldown.put(p.getUniqueId(), now + cdSec * 1000L);
        p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 1.4, 0), 15, 0.6, 0.6, 0.6, 0.02);
        p.getWorld().playSound(p.getLocation(), "ctm:npc.cucardas.servicio", SoundCategory.PLAYERS, 1.0f, 1.0f);

        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        double curExtra = profile.cucardasExtraHp();
        double maxExtra = plugin.getConfig().getDouble("cucardas.max_extra_hp", 6.0);
        double chance = eco.cucardasHeartChance();

        if (curExtra >= maxExtra) {
            p.sendMessage(TextUtil.msg("<#F472B6>♥ ¡Gran servicio! <#CBD5E1>Ya tienes el máximo de <#FACC15>+3 ♥ <#CBD5E1>extra hasta que mueras (pero nadie te quita lo bailado)."));
            rollVenerealDisease(p, now);
            return true;
        }

        if (ThreadLocalRandom.current().nextDouble() < chance) {
            double nextExtra = Math.min(maxExtra, curExtra + 1.0); // +0.5 heart = +1.0 HP
            plugin.db().updatePlayerColumn(p.getUniqueId(), "cucardas_extra_hp", nextExtra);
            ArmorSetManager.applyCucardasHealthModifier(p, nextExtra);

            long durMs = plugin.getConfig().getLong("cucardas.deslechado_duration_seconds", 300L) * 1000L;
            deslechadoUntil.put(p.getUniqueId(), now + durMs);

            p.getWorld().playSound(p.getLocation(), "ctm:npc.cucardas.corazon_extra", SoundCategory.PLAYERS, 1.0f, 1.0f);
            p.sendMessage(TextUtil.msg("<#4ADE80>♥ ¡PREMIO! <#CBD5E1>Ganaste <#F472B6>+0.5 ♥ <#CBD5E1>(ahora <#FACC15>+"
                + (nextExtra / 2.0) + "/3.0 ♥<#CBD5E1>) y estado cosmético <#F472B6>\"Deslechado\" <#94A3B8>(5 min)."));
            p.sendActionBar(TextUtil.mm("<#F472B6>♥ Estado: Deslechado · +" + (nextExtra / 2.0) + "/3.0 ♥"));
        } else {
            p.sendMessage(TextUtil.msg("<#F472B6>♥ Servicio completado <#94A3B8>— Saliste relajado pero sin corazón extra esta vez (prob. 10%)."));
        }
        rollVenerealDisease(p, now);
        return true;
    }

    private void rollVenerealDisease(Player p, long now) {
        if (ItemUtil.consumeCustomItem(p, "ctm:proteccion_cucardas", 1)) {
            p.sendMessage(TextUtil.msg("<#38BDF8>🛡 Usaste Protección: <#4ADE80>0% probabilidad de contagio."));
            return;
        }
        double vChance = plugin.economyConfig().cucardasVenerealChance();
        if (ThreadLocalRandom.current().nextDouble() < vChance) {
            long durSec = plugin.getConfig().getLong("cucardas.venereal_duration_seconds", 480L);
            long until = now + durSec * 1000L;
            venerealUntil.put(p.getUniqueId(), until);
            plugin.db().setKv("venereal_" + p.getUniqueId(), String.valueOf(until));
            p.playSound(p.getLocation(), Sound.ENTITY_ZOMBIE_INFECT, 0.9f, 0.85f);
            p.sendMessage(TextUtil.msg("<#84CC16>☣ ¡MALA SUERTE! <#F87171>Contrajiste <#84CC16><bold>Enfermedad Venérea</bold> <#94A3B8>("
                + TextUtil.formatDuration(durSec) + "). La leche no la cura; compra <#FACC15>Penicilina <#94A3B8>en <#FACC15>/tienda<#94A3B8>."));
            p.sendActionBar(TextUtil.mm("<#84CC16>☣ Enfermedad Venérea · Compra Penicilina en /tienda"));
        }
    }

    public boolean isInfected(UUID uuid) {
        return venerealUntil.getOrDefault(uuid, 0L) > System.currentTimeMillis();
    }

    public boolean cureVenereal(Player p) {
        if (!isInfected(p.getUniqueId())) {
            return false;
        }
        venerealUntil.remove(p.getUniqueId());
        plugin.db().setKv("venereal_" + p.getUniqueId(), "0");
        p.removePotionEffect(PotionEffectType.WEAKNESS);
        p.removePotionEffect(PotionEffectType.POISON);
        p.removePotionEffect(PotionEffectType.NAUSEA);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
        p.sendMessage(TextUtil.msg("<#4ADE80>💉 ¡Curado! <#CBD5E1>La <#FACC15>Penicilina <#CBD5E1>eliminó la Enfermedad Venérea."));
        return true;
    }

    @EventHandler
    public void onJoinLoadVenereal(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.db().getKv("venereal_" + id).ifPresent(raw -> {
            try {
                long until = Long.parseLong(raw);
                if (until > System.currentTimeMillis()) {
                    venerealUntil.put(id, until);
                }
            } catch (NumberFormatException ignored) {
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsumeMilk(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() != Material.MILK_BUCKET) return;
        Player p = event.getPlayer();
        if (isInfected(p.getUniqueId())) {
            p.sendMessage(TextUtil.msg("<#84CC16>☣ La leche no cura la Enfermedad Venérea. <#CBD5E1>Compra <#FACC15>Penicilina <#CBD5E1>en <#FACC15>/tienda<#CBD5E1>."));
        }
    }

    /**
     * Resets ONLY ctm:cucardas_extra_hp on death, leaving ctm:tungsten_set_hp completely intact.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeathResetCucardasHp(PlayerDeathEvent event) {
        Player p = event.getEntity();
        deslechadoUntil.remove(p.getUniqueId());
        if (venerealUntil.remove(p.getUniqueId()) != null) {
            plugin.db().setKv("venereal_" + p.getUniqueId(), "0");
        }
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        if (profile.cucardasExtraHp() > 0.0) {
            plugin.db().updatePlayerColumn(p.getUniqueId(), "cucardas_extra_hp", 0.0);
            ArmorSetManager.applyCucardasHealthModifier(p, 0.0);
        }
    }

    /**
     * /ctm setupcucardas [here]: generates 1 single max-size Jigsaw Mega-Village, transforms its blocks
     * with Peruvian CraftEngine blocks + 3D furniture, removes vanilla villagers, deploys 15 FancyNpcs
     * (6 skins, max 3 copies each), creates WorldGuard safe region, and persists [X, Y, Z] in SQLite.
     */
    public void setupMegaVillage(CommandSender sender, boolean useSenderLocation) {
        World overworld = Bukkit.getWorld(plugin.getConfig().getString("worlds.overworld", "world"));
        if (overworld == null && !Bukkit.getWorlds().isEmpty()) {
            overworld = Bukkit.getWorlds().get(0);
        }
        if (overworld == null) {
            sender.sendMessage(TextUtil.msg("<#F87171>No se encontró el mundo Overworld."));
            return;
        }

        int cx, cy, cz;
        if (useSenderLocation && sender instanceof Player p && p.getWorld().equals(overworld)) {
            cx = p.getLocation().getBlockX();
            cz = p.getLocation().getBlockZ();
            cy = overworld.getHighestBlockYAt(cx, cz);
        } else {
            // Search up to 24 candidate spots (350-650m from Spawn) for solid dry land (y >= 64, not water/ice)
            Location sp = plugin.rinconadaReset().getOverworldSpawn();
            cx = sp.getBlockX() + 450;
            cz = sp.getBlockZ();
            cy = 70;
            for (int attempt = 0; attempt < 24; attempt++) {
                double angle = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2);
                double dist = ThreadLocalRandom.current().nextDouble(350, 620);
                int tx = sp.getBlockX() + (int) Math.round(Math.cos(angle) * dist);
                int tz = sp.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
                overworld.getChunkAt(tx >> 4, tz >> 4).load(true);
                int ty = overworld.getHighestBlockYAt(tx, tz);
                Material topMat = overworld.getBlockAt(tx, ty, tz).getType();
                if (ty >= 64 && topMat.isSolid() && topMat != Material.ICE && topMat != Material.PACKED_ICE
                        && topMat != Material.BLUE_ICE && topMat != Material.WATER) {
                    cx = tx;
                    cz = tz;
                    cy = ty;
                    break;
                }
            }
        }

        saveLocation(overworld, cx, cy, cz);
        sender.sendMessage(TextUtil.msg("<#FACC15>🏗 Generando Mega-Aldea \"Las Cucardas\" en <#38BDF8>[" + cx + ", " + cy + ", " + cz + "]..."));

        // Force-load 11x11 chunk area around (cx, cz) so /place structure NEVER fails with "That position is not loaded"!
        int centerChunkX = cx >> 4;
        int centerChunkZ = cz >> 4;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                var ch = overworld.getChunkAt(centerChunkX + dx, centerChunkZ + dz);
                ch.load(true);
                ch.setForceLoaded(true);
            }
        }

        World finalWorld = overworld;
        int fx = cx, fy = cy, fz = cz;

        // 1. Place full vanilla village_plains 2 ticks later (after chunks are ticked & loaded)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean placed = Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                "execute in minecraft:overworld run place structure minecraft:village_plains " + fx + " " + fy + " " + fz);
            plugin.getLogger().info("[Las Cucardas] place structure minecraft:village_plains at " + fx + "," + fy + "," + fz + " -> " + placed);
        }, 2L);

        // 2. Transform village materials, place Peruvian furniture, remove vanilla villagers, protect, spawn 15 FancyNpcs & release forceload
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int replaced = transformVillageBlocks(finalWorld, fx, fy, fz, 65);
            placeVillageFurniture(finalWorld, fx, fy, fz);

            // Clear vanilla villagers in bounding box
            int removedVillagers = 0;
            Location center = new Location(finalWorld, fx + 0.5, fy + 1.0, fz + 0.5);
            for (Entity e : finalWorld.getNearbyEntities(center, 70, 35, 70)) {
                if (e instanceof Villager) {
                    e.remove();
                    removedVillagers++;
                }
            }

            // WorldGuard protection over full bounding box
            String regionName = plugin.getConfig().getString("cucardas.region_name", "ctm_las_cucardas");
            if (plugin.wg().isAvailable()) {
                plugin.wg().createSafeZone(
                    finalWorld,
                    regionName,
                    BlockVector3.at(fx - 70, finalWorld.getMinHeight(), fz - 70),
                    BlockVector3.at(fx + 70, finalWorld.getMaxHeight() - 1, fz + 70)
                );
            }

            // Spawn 15 FancyNpcs reusing 6 skins (max 3 copies per skin: skins 1..6 -> 3,3,3,2,2,2 = 15)
            int spawnedNpcs = 0;
            if (plugin.npcs() != null && plugin.npcs().isFancyNpcsReady()) {
                for (int i = 0; i < NPC_NAMES.size(); i++) {
                    int skinIdx = (i % 6) + 1;
                    double rad = (Math.PI * 2 * i) / NPC_NAMES.size();
                    double ring = (i < 6) ? 6.5 : 16.0;
                    int nx = fx + (int) Math.round(Math.cos(rad) * ring);
                    int nz = fz + (int) Math.round(Math.sin(rad) * ring);
                    int ny = finalWorld.getHighestBlockYAt(nx, nz) + 1;
                    Location npcLoc = new Location(finalWorld, nx + 0.5, ny, nz + 0.5);
                    var npc = plugin.npcs().createOrMoveNpc(
                        "ctm_cucarda_" + (i + 1),
                        "<#F472B6>" + NPC_NAMES.get(i) + " <#FACC15>♥",
                        npcLoc,
                        "cucarda_" + skinIdx + ".png"
                    );
                    if (npc != null) spawnedNpcs++;
                }
            }

            // Release temporary force-loaded chunks
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    finalWorld.getChunkAt(centerChunkX + dx, centerChunkZ + dz).setForceLoaded(false);
                }
            }

            sender.sendMessage(TextUtil.msg("<#4ADE80>✔ Mega-Aldea \"Las Cucardas\" lista en <#FACC15>[" + fx + ", " + fy + ", " + fz + "] "
                + "<#CBD5E1>· Bloques transformados: " + replaced
                + " · Aldeanos limpiados: " + removedVillagers
                + " · FancyNpcs: " + spawnedNpcs + "/15 · Región WG '" + regionName + "' activa."));
        }, 45L);
    }

    /**
     * /ctm setcucardas: manually sets the player's current location as the Las Cucardas plaza center
     * (updates SQLite + /menu Slot 22 + WorldGuard safe zone without altering terrain).
     */
    public void setCucardasCenterManual(Player p) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        if (w == null) return;
        int fx = loc.getBlockX(), fy = loc.getBlockY(), fz = loc.getBlockZ();
        saveLocation(w, fx, fy, fz);
        String regionName = plugin.getConfig().getString("cucardas.region_name", "ctm_las_cucardas");
        if (plugin.wg().isAvailable()) {
            plugin.wg().createSafeZone(
                w,
                regionName,
                BlockVector3.at(fx - 70, w.getMinHeight(), fz - 70),
                BlockVector3.at(fx + 70, w.getMaxHeight() - 1, fz + 70)
            );
        }
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Centro de \"Las Cucardas\" fijado manualmente en <#FACC15>[" + fx + ", " + fy + ", " + fz + "] "
            + "<#CBD5E1>(/menu Slot 22 y región WG '" + regionName + "' actualizados)."));
    }

    /**
     * /ctm cucardanpc <1..15>: places or moves a specific Las Cucardas NPC exactly where the admin stands and looks.
     */
    public boolean placeSingleCucardaNpc(Player p, int index) {
        if (index < 1 || index > NPC_NAMES.size()) {
            p.sendMessage(TextUtil.msg("<#F87171>Número inválido. Usa un valor entre <#FACC15>1 y " + NPC_NAMES.size() + "<#F87171>."));
            return false;
        }
        if (plugin.npcs() == null || !plugin.npcs().isFancyNpcsReady()) {
            p.sendMessage(TextUtil.msg("<#F87171>FancyNpcs no está activo."));
            return false;
        }
        String name = NPC_NAMES.get(index - 1);
        int skinIdx = ((index - 1) % 6) + 1;
        var npc = plugin.npcs().createOrMoveNpc(
            "ctm_cucarda_" + index,
            "<#F472B6>" + name + " <#FACC15>♥",
            p.getLocation(),
            "cucarda_" + skinIdx + ".png"
        );
        if (npc != null) {
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ NPC #" + index + " (<#F472B6>" + name + "<#4ADE80>, skin cucarda_" + skinIdx
                + ".png) colocada exactamente en tu posición."));
            return true;
        }
        p.sendMessage(TextUtil.msg("<#F87171>No se pudo colocar la NPC #" + index + "."));
        return false;
    }

    private int transformVillageBlocks(World w, int cx, int cy, int cz, int radius) {
        int replaced = 0;
        Key adobe = Key.of("ctm:adobe_brick");
        Key algarrobo = Key.of("ctm:algarrobo_planks");
        Key sillar = Key.of("ctm:sillar_block");
        Key carvedSillar = Key.of("ctm:carved_sillar");
        Key aguayo = Key.of("ctm:aguayo_block");
        Key roofTile = Key.of("ctm:andean_roof_tile");
        Key punoSlate = Key.of("ctm:puno_slate");

        int minY = Math.max(w.getMinHeight() + 2, cy - 8);
        int maxY = Math.min(w.getMaxHeight() - 2, cy + 28);

        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                for (int y = minY; y <= maxY; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    Material m = b.getType();
                    Key target = switch (m) {
                        case OAK_PLANKS, SPRUCE_PLANKS, BIRCH_PLANKS -> algarrobo;
                        case COBBLESTONE, MOSSY_COBBLESTONE -> sillar;
                        case STONE_BRICKS, CHISELED_STONE_BRICKS -> carvedSillar;
                        case TERRACOTTA, WHITE_TERRACOTTA, YELLOW_TERRACOTTA -> adobe;
                        case RED_WOOL, YELLOW_WOOL, LIME_WOOL, WHITE_WOOL -> aguayo;
                        case BRICKS -> roofTile;
                        case GRAVEL, DIRT_PATH -> (Math.abs(x + z) % 3 == 0 ? punoSlate : null);
                        default -> null;
                    };
                    if (target != null) {
                        CraftEngineBlocks.place(b.getLocation(), target, false);
                        replaced++;
                    } else if (m == Material.OAK_STAIRS) {
                        var data = b.getBlockData().getAsString().replace("minecraft:oak_stairs", "minecraft:mangrove_stairs");
                        b.setBlockData(Bukkit.createBlockData(data), false);
                    } else if (m == Material.COBBLESTONE_STAIRS) {
                        var data = b.getBlockData().getAsString().replace("minecraft:cobblestone_stairs", "minecraft:brick_stairs");
                        b.setBlockData(Bukkit.createBlockData(data), false);
                    }
                }
            }
        }
        return replaced;
    }

    private void placeVillageFurniture(World w, int cx, int cy, int cz) {
        try {
            int y0 = w.getHighestBlockYAt(cx, cz) + 1;
            CraftEngineFurniture.place(new Location(w, cx + 0.5, y0, cz - 4.5), Key.of("ctm:neon_sign_chicha"), "ground", false);
            CraftEngineFurniture.place(new Location(w, cx + 3.5, w.getHighestBlockYAt(cx + 3, cz) + 1, cz + 0.5), Key.of("ctm:chicheria_table"), "ground", false);
            CraftEngineFurniture.place(new Location(w, cx - 3.5, w.getHighestBlockYAt(cx - 3, cz) + 1, cz + 0.5), Key.of("ctm:algarrobo_bench"), "ground", false);
            CraftEngineFurniture.place(new Location(w, cx + 4.5, w.getHighestBlockYAt(cx + 4, cz + 2) + 1, cz + 2.5), Key.of("ctm:jaba_chicha"), "ground", false);
            CraftEngineFurniture.place(new Location(w, cx - 2.5, w.getHighestBlockYAt(cx - 2, cz - 2) + 1, cz - 2.5), Key.of("ctm:miner_lantern"), "ground", false);
        } catch (Throwable ignored) {
        }
    }
}
