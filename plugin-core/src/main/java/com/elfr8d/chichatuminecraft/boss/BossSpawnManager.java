package com.elfr8d.chichatuminecraft.boss;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Biome;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Natural rare spawning of the 3 Major Bosses (3h CD in SQLite, no fixed arenas, Glowing through walls,
 * global coords broadcast + ctm:event.boss_warning) and 3 Mini-Bosses (1h CD, 120m broadcast) (Spec 03).
 */
public final class BossSpawnManager implements Listener {

    public record BossSpec(
        String id,
        String displayName,
        String modelName,
        boolean major,
        EntityType baseType,
        double baseHp,
        double speed,
        double meleeDamage,
        double kbRes,
        NamedTextColor glowColor,
        String soundPrefix,
        String dimensionLabel
    ) {}

    public static final BossSpec EL_MUKI = new BossSpec(
        "el_muki", "El Muki, Señor de las Vetas", "el_muki", true,
        EntityType.WITHER_SKELETON, 450.0, 0.28, 9.0, 0.80,
        NamedTextColor.AQUA, "ctm:boss.muki", "La Rinconada"
    );
    public static final BossSpec EL_TUNCHE = new BossSpec(
        "el_tunche", "El Tunche, Espectro del Silbido", "el_tunche", true,
        EntityType.STRAY, 550.0, 0.34, 10.0, 0.65,
        NamedTextColor.DARK_AQUA, "ctm:boss.tunche", "Overworld"
    );
    public static final BossSpec AMARU = new BossSpec(
        "amaru", "Amaru, Serpiente de los Dos Mundos", "amaru_boss", true,
        EntityType.WITHER_SKELETON, 750.0, 0.30, 12.0, 0.90,
        NamedTextColor.GOLD, "ctm:boss.amaru", "El End"
    );

    public static final BossSpec CHULLACHAQUI = new BossSpec(
        "chullachaqui", "Chullachaqui", "chullachaqui", false,
        EntityType.HUSK, 160.0, 0.31, 7.0, 0.45,
        NamedTextColor.GREEN, "ctm:boss.chullachaqui", "Overworld"
    );
    public static final BossSpec SUPAY_AZUFRE = new BossSpec(
        "supay_azufre", "Supay de Azufre", "supay_nether", false,
        EntityType.WITHER_SKELETON, 240.0, 0.29, 8.5, 0.60,
        NamedTextColor.RED, "ctm:boss.supay", "Nether"
    );
    public static final BossSpec CENTINELA_VACIO = new BossSpec(
        "centinela_vacio", "Centinela del Vacío", "void_sentinel", false,
        EntityType.ENDERMAN, 320.0, 0.32, 9.5, 0.70,
        NamedTextColor.LIGHT_PURPLE, "ctm:boss.centinela", "El End"
    );

    public static final List<BossSpec> MAJOR_BOSSES = List.of(EL_MUKI, EL_TUNCHE, AMARU);
    public static final List<BossSpec> ALL_BOSSES = List.of(
        EL_MUKI, EL_TUNCHE, AMARU, CHULLACHAQUI, SUPAY_AZUFRE, CENTINELA_VACIO
    );

    private final ChichaTuMinecraftCore plugin;
    private final Map<String, UUID> activeBossById = new ConcurrentHashMap<>();
    private final Map<UUID, BossSpec> activeSpecByEntity = new ConcurrentHashMap<>();
    private BossCombatManager combatManager;

    public BossSpawnManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void setCombatManager(BossCombatManager combatManager) {
        this.combatManager = combatManager;
    }

    public static Optional<BossSpec> findSpec(String id) {
        return ALL_BOSSES.stream().filter(b -> b.id().equalsIgnoreCase(id)).findFirst();
    }

    public long getCooldownMs(BossSpec spec) {
        return spec.major()
            ? plugin.getConfig().getLong("bosses.major_cooldown_ms", 10_800_000L)
            : plugin.getConfig().getLong("bosses.mini_cooldown_ms", 3_600_000L);
    }

    public long getRemainingCooldownMs(BossSpec spec) {
        long last = plugin.db().getBossLastSpawnMs(spec.id());
        if (last <= 0L) return 0L;
        long rem = (last + getCooldownMs(spec)) - System.currentTimeMillis();
        return Math.max(0L, rem);
    }

    public Optional<LivingEntity> getActiveBoss(String bossId) {
        UUID eid = activeBossById.get(bossId);
        if (eid == null) return Optional.empty();
        Entity e = Bukkit.getEntity(eid);
        if (e instanceof LivingEntity le && le.isValid() && !le.isDead()) {
            return Optional.of(le);
        }
        activeBossById.remove(bossId);
        activeSpecByEntity.remove(eid);
        return Optional.empty();
    }

    public BossSpec getBossSpec(UUID entityUuid) {
        return activeSpecByEntity.get(entityUuid);
    }

    public Map<UUID, BossSpec> getActiveBosses() {
        return activeSpecByEntity;
    }

    public void unregisterBoss(UUID entityUuid, String bossId) {
        activeSpecByEntity.remove(entityUuid);
        activeBossById.remove(bossId, entityUuid);
    }

    public static double computeScaledHp(double baseHp, int nearbyPlayers, double perExtraPlayer) {
        int extra = Math.max(0, nearbyPlayers - 2);
        return Math.round(baseHp * (1.0 + perExtraPlayer * extra));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onNaturalSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        if (!(event.getEntity() instanceof Monster)) return;

        Location loc = event.getLocation();
        World w = loc.getWorld();
        if (w == null) return;
        if (plugin.wg().isInAnyProtectedRegion(loc)) return;

        double roll = ThreadLocalRandom.current().nextDouble();

        // 1. La Rinconada -> El Muki (Y < 30, outside Cúpula Blanca, 0.3%)
        if (plugin.isRinconada(w)) {
            if (!plugin.soroche().isInSafeCamp(loc) && loc.getBlockY() < 30 && roll < 0.003) {
                if (canNaturallySpawn(EL_MUKI)) {
                    event.setCancelled(true);
                    spawnBoss(EL_MUKI, loc);
                }
            }
            return;
        }

        // 2. Overworld -> El Tunche (night, forest/jungle/swamp/taiga, 0.25%) or Chullachaqui (night/caves, 1.5%)
        if (w.getEnvironment() == World.Environment.NORMAL) {
            long time = w.getTime();
            boolean isNight = time >= 13000 && time <= 23000;
            if (isNight && isTuncheBiome(loc.getBlock().getBiome()) && roll < 0.0025 && canNaturallySpawn(EL_TUNCHE)) {
                event.setCancelled(true);
                spawnBoss(EL_TUNCHE, loc);
            } else if ((isNight || loc.getBlockY() < 50) && roll < 0.015 && canNaturallySpawn(CHULLACHAQUI)) {
                event.setCancelled(true);
                spawnBoss(CHULLACHAQUI, loc);
            }
            return;
        }

        // 3. Nether -> Supay de Azufre (2.0%)
        if (w.getEnvironment() == World.Environment.NETHER) {
            if (roll < 0.020 && canNaturallySpawn(SUPAY_AZUFRE)) {
                event.setCancelled(true);
                spawnBoss(SUPAY_AZUFRE, loc);
            }
            return;
        }

        // 4. The End -> Amaru (outer islands with 12x12 safe solid ground, 0.4%) or Centinela del Vacío (2.5%)
        if (w.getEnvironment() == World.Environment.THE_END) {
            double distOrigin = Math.hypot(loc.getX(), loc.getZ());
            if (distOrigin > 150.0) {
                if (roll < 0.004 && canNaturallySpawn(AMARU) && hasSafeSolidPlatform(loc, 6)) {
                    event.setCancelled(true);
                    spawnBoss(AMARU, loc);
                } else if (event.getEntityType() == EntityType.ENDERMAN && roll < 0.025 && canNaturallySpawn(CENTINELA_VACIO)) {
                    event.setCancelled(true);
                    spawnBoss(CENTINELA_VACIO, loc);
                }
            }
        }
    }

    private boolean canNaturallySpawn(BossSpec spec) {
        return getActiveBoss(spec.id()).isEmpty() && getRemainingCooldownMs(spec) == 0L;
    }

    private boolean isTuncheBiome(Biome biome) {
        String key = biome.getKey().getKey().toLowerCase();
        return key.contains("dark_forest") || key.contains("jungle") || key.contains("swamp")
            || key.contains("taiga") || key.contains("forest");
    }

    private boolean hasSafeSolidPlatform(Location center, int halfSize) {
        World w = center.getWorld();
        if (w == null) return false;
        int cx = center.getBlockX();
        int cy = center.getBlockY() - 1;
        int cz = center.getBlockZ();
        int solid = 0;
        int checked = 0;
        for (int dx = -halfSize; dx <= halfSize; dx += 2) {
            for (int dz = -halfSize; dz <= halfSize; dz += 2) {
                checked++;
                for (int dy = -2; dy <= 2; dy++) {
                    if (w.getBlockAt(cx + dx, cy + dy, cz + dz).getType().isSolid()) {
                        solid++;
                        break;
                    }
                }
            }
        }
        return checked > 0 && ((double) solid / checked) >= 0.80;
    }

    public LivingEntity spawnBoss(BossSpec spec, Location loc) {
        World w = loc.getWorld();
        if (w == null) return null;

        int nearbyPlayers = 0;
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= 64.0 * 64.0) nearbyPlayers++;
        }
        double perExtra = plugin.getConfig().getDouble("bosses.hp_scale_per_extra_player", 0.25);
        double scaledHp = computeScaledHp(spec.baseHp(), nearbyPlayers, perExtra);

        LivingEntity entity = (LivingEntity) w.spawnEntity(loc, spec.baseType());
        entity.customName(TextUtil.mm((spec.major() ? "<#FACC15><bold>⚡ " : "<#38BDF8><bold>✦ ") + spec.displayName() + "</bold>"));
        entity.setCustomNameVisible(true);
        entity.setRemoveWhenFarAway(false);
        entity.setGlowing(true);
        entity.setSilent(true); // Silencia 100% los sonidos vanilla del mob base (solo audios custom ctm:boss.*)
        if (entity.getEquipment() != null) {
            entity.getEquipment().clear();
        }
        entity.addScoreboardTag(spec.major() ? "ctm_major_boss" : "ctm_mini_boss");
        entity.addScoreboardTag("ctm_boss_" + spec.id());

        var hpAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        if (hpAttr != null) {
            hpAttr.setBaseValue(scaledHp); // Mob entity (NOT player!)
            entity.setHealth(scaledHp);
        }
        var spdAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spdAttr != null) spdAttr.setBaseValue(spec.speed());
        var atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(spec.meleeDamage());
        var kbAttr = entity.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(spec.kbRes());

        applyGlowTeamColor(entity, spec);
        attachBetterModel(entity, spec.modelName());

        // Persist cooldown in SQLite immediately on spawn (Spec 03 §1)
        plugin.db().setBossLastSpawnMs(spec.id(), System.currentTimeMillis());
        activeBossById.put(spec.id(), entity.getUniqueId());
        activeSpecByEntity.put(entity.getUniqueId(), spec);
        if (combatManager != null) {
            combatManager.registerActiveBoss(entity, spec);
        }

        // Sounds + announcements
        w.playSound(loc, spec.soundPrefix() + ".spawn", SoundCategory.HOSTILE, 2.0f, 1.0f);
        String coordStr = "[X: " + loc.getBlockX() + ", Y: " + loc.getBlockY() + ", Z: " + loc.getBlockZ() + "]";

        if (spec.major()) {
            Bukkit.broadcast(TextUtil.msg("<#FACC15><bold>⚡ ¡" + spec.displayName() + " ha despertado</bold> <#CBD5E1>en <#38BDF8>"
                + spec.dimensionLabel() + " <#CBD5E1>en <#FACC15>" + coordStr + "<#CBD5E1>! <#94A3B8>(Visible a través de las paredes)"));
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(p.getLocation(), "ctm:event.boss_warning", SoundCategory.MASTER, 1.0f, 1.0f);
            }
            if (plugin.hud() != null) {
                plugin.hud().triggerBossBanner(spec.displayName(), spec.dimensionLabel() + " " + coordStr);
            }
        } else {
            for (Player p : w.getPlayers()) {
                if (p.getLocation().distanceSquared(loc) <= 120.0 * 120.0) {
                    p.sendMessage(TextUtil.msg("<#38BDF8>✦ Mini-Jefe <#FACC15>" + spec.displayName()
                        + " <#CBD5E1>apareció cerca en <#FACC15>" + coordStr));
                }
            }
        }

        plugin.getLogger().info("[BossSpawn] Spawned " + spec.id() + " (HP=" + scaledHp + ") at " + w.getName() + " " + coordStr);
        return entity;
    }

    private void applyGlowTeamColor(LivingEntity entity, BossSpec spec) {
        try {
            Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
            String teamName = "ctm_g_" + spec.id().substring(0, Math.min(8, spec.id().length()));
            Team team = sb.getTeam(teamName);
            if (team == null) {
                team = sb.registerNewTeam(teamName);
            }
            team.color(spec.glowColor());
            team.addEntry(entity.getUniqueId().toString());
        } catch (Throwable ignored) {
        }
    }

    private void attachBetterModel(LivingEntity entity, String modelName) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            Optional<ModelRenderer> renderer = BetterModel.model(modelName);
            if (renderer.isPresent()) {
                renderer.get().create(BukkitAdapter.adapt(entity));
                plugin.getLogger().info("[BetterModel] Modelo '" + modelName + "' vinculado a " + entity.getUniqueId());
            }
        } catch (Throwable t) {
            plugin.getLogger().fine("Fallback Vanilla temporal para modelo " + modelName + ": " + t.getMessage());
        }
    }

    public void playModelAnimation(LivingEntity entity, String animation) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            var reg = BetterModel.registryOrNull(entity.getUniqueId());
            if (reg != null) {
                for (var tracker : reg.trackers()) {
                    tracker.animate(animation);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
