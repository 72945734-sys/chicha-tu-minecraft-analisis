package com.elfr8d.chichatuminecraft.boss;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ConsumableListener;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Exclusive hostile mobs for ctm:la_rinconada (Spec 03 §4):
 *   1. Minero Congelado (32 HP, frost hit, drops 15-30 S/ + coal + 10% raw_titanium)
 *   2. Gólem de Escarcha (Y < 10, 70 HP, 8 HP + KB, drops 60-100 S/ + 25% raw_tungsten + 8% raw_osmium)
 *   3. Espectro de Altura (surface Y >= 60, 24 HP, harasses players without Mate de Coca, drops 25-45 S/ + 15% glowstone/amethyst)
 */
public final class RinconadaMobManager implements Listener {

    private static final String TAG_BASE = "ctm_rinconada_mob";
    private static final String TAG_MINERO = "ctm_mob_minero";
    private static final String TAG_GOLEM = "ctm_mob_golem";
    private static final String TAG_ESPECTRO = "ctm_mob_espectro";

    private final ChichaTuMinecraftCore plugin;

    public RinconadaMobManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    /**
     * Admin helper for `/ctm spawnmob <minero_congelado|golem_escarcha|espectro_altura>`.
     */
    public LivingEntity spawnCustomMob(String mobId, Location loc) {
        if (loc == null || loc.getWorld() == null || mobId == null) return null;
        String key = mobId.toLowerCase();
        return switch (key) {
            case "golem_escarcha" -> {
                LivingEntity mob = (LivingEntity) loc.getWorld().spawnEntity(loc, EntityType.HUSK);
                mob.addScoreboardTag(TAG_BASE);
                mob.addScoreboardTag(TAG_GOLEM);
                mob.setSilent(true);
                mob.setPersistent(true);
                mob.customName(TextUtil.mm("<#38BDF8>Gólem de Escarcha"));
                setMobStats(mob, 70.0, 0.23, 8.0, 0.7);
                attachModel(mob, "golem_escarcha");
                yield mob;
            }
            case "espectro_altura" -> {
                LivingEntity vex = (LivingEntity) loc.getWorld().spawnEntity(loc.clone().add(0, 1.2, 0), EntityType.VEX);
                vex.addScoreboardTag(TAG_BASE);
                vex.addScoreboardTag(TAG_ESPECTRO);
                vex.setSilent(true);
                vex.setPersistent(true);
                vex.customName(TextUtil.mm("<#E2E8F0>Espectro de Altura"));
                setMobStats(vex, 24.0, 0.32, 5.5, 0.1);
                attachModel(vex, "espectro_altura");
                loc.getWorld().playSound(loc, "ctm:mob.espectro_altura.howl", SoundCategory.HOSTILE, 0.9f, 1.0f);
                yield vex;
            }
            case "minero_congelado" -> {
                LivingEntity mob = (LivingEntity) loc.getWorld().spawnEntity(loc, EntityType.HUSK);
                mob.addScoreboardTag(TAG_BASE);
                mob.addScoreboardTag(TAG_MINERO);
                mob.setSilent(true);
                mob.setPersistent(true);
                mob.customName(TextUtil.mm("<#94A3B8>Minero Congelado"));
                setMobStats(mob, 32.0, 0.25, 5.0, 0.2);
                attachModel(mob, "minero_congelado");
                yield mob;
            }
            default -> null;
        };
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onRinconadaSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        Location loc = event.getLocation();
        if (!plugin.isRinconada(loc.getWorld())) return;
        if (plugin.soroche().isInSafeCamp(loc)) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getEntity() instanceof Monster)) return;
        if (event.getEntity().getScoreboardTags().contains("ctm_major_boss")) return;

        int y = loc.getBlockY();
        LivingEntity mob = event.getEntity();
        mob.addScoreboardTag(TAG_BASE);
        mob.setSilent(true); // Solo audios custom ctm:mob.*

        if (y < 10 && ThreadLocalRandom.current().nextDouble() < 0.35) {
            // Gólem de Escarcha (deep veins)
            mob.addScoreboardTag(TAG_GOLEM);
            mob.customName(TextUtil.mm("<#38BDF8>Gólem de Escarcha"));
            setMobStats(mob, 70.0, 0.23, 8.0, 0.7);
            attachModel(mob, "golem_escarcha");
        } else if (y >= 60 && ThreadLocalRandom.current().nextDouble() < 0.35) {
            // Espectro de Altura (frozen surface)
            event.setCancelled(true);
            LivingEntity vex = (LivingEntity) loc.getWorld().spawnEntity(loc.add(0, 1.5, 0), EntityType.VEX);
            vex.addScoreboardTag(TAG_BASE);
            vex.addScoreboardTag(TAG_ESPECTRO);
            vex.setSilent(true);
            vex.customName(TextUtil.mm("<#E2E8F0>Espectro de Altura"));
            setMobStats(vex, 24.0, 0.32, 5.5, 0.1);
            attachModel(vex, "espectro_altura");
            loc.getWorld().playSound(loc, "ctm:mob.espectro_altura.howl", SoundCategory.HOSTILE, 0.9f, 1.0f);
        } else {
            // Minero Congelado
            mob.addScoreboardTag(TAG_MINERO);
            mob.customName(TextUtil.mm("<#94A3B8>Minero Congelado"));
            setMobStats(mob, 32.0, 0.25, 5.0, 0.2);
            attachModel(mob, "minero_congelado");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaMobHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        var damager = event.getDamager();
        if (!damager.getScoreboardTags().contains(TAG_BASE)) return;

        if (damager instanceof LivingEntity living && plugin.bossSpawns() != null) {
            plugin.bossSpawns().playModelAnimation(living, "attack");
        }
        if (damager.getScoreboardTags().contains(TAG_MINERO)) {
            victim.setFreezeTicks(Math.min(victim.getMaxFreezeTicks(), victim.getFreezeTicks() + 60));
            damager.getWorld().playSound(damager.getLocation(), "ctm:mob.minero_congelado.step", SoundCategory.HOSTILE, 0.8f, 1.0f);
        } else if (damager.getScoreboardTags().contains(TAG_GOLEM)) {
            damager.getWorld().playSound(damager.getLocation(), "ctm:mob.golem_escarcha.attack", SoundCategory.HOSTILE, 1.1f, 0.95f);
            var push = victim.getLocation().toVector().subtract(damager.getLocation().toVector()).normalize().multiply(0.8).setY(0.3);
            victim.setVelocity(push);
        } else if (damager.getScoreboardTags().contains(TAG_ESPECTRO)) {
            if (!plugin.consumables().hasActiveBuff(victim.getUniqueId(), ConsumableListener.BuffType.MATE_DE_COCA)) {
                event.setDamage(event.getDamage() * 1.25);
            }
            damager.getWorld().playSound(damager.getLocation(), "ctm:mob.espectro_altura.howl", SoundCategory.HOSTILE, 0.9f, 1.1f);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRinconadaMobDeath(EntityDeathEvent event) {
        LivingEntity mob = event.getEntity();
        if (!mob.getScoreboardTags().contains(TAG_BASE)) return;
        Player killer = mob.getKiller();
        if (killer == null) return; // Prevents AFK fall/suffocation trap loot & Soles
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        boolean fromGrinder = mob.getScoreboardTags().contains("ctm_spawner_mob")
            || plugin.jobs().isGrinderBurst(killer, mob.getLocation());

        if (mob.getScoreboardTags().contains(TAG_MINERO)) {
            plugin.jobs().payDirectJobSoles(killer, rng.nextInt(10, 21), fromGrinder);
            event.getDrops().add(new ItemStack(Material.COAL, rng.nextInt(1, 3)));
            if (!fromGrinder && rng.nextDouble() < 0.10) event.getDrops().add(ItemUtil.buildItem("ctm:raw_titanium", 1));
        } else if (mob.getScoreboardTags().contains(TAG_GOLEM)) {
            plugin.jobs().payDirectJobSoles(killer, rng.nextInt(35, 56), fromGrinder);
            if (!fromGrinder && rng.nextDouble() < 0.20) event.getDrops().add(ItemUtil.buildItem("ctm:raw_tungsten", 1));
            if (!fromGrinder && rng.nextDouble() < 0.06) event.getDrops().add(ItemUtil.buildItem("ctm:raw_osmium", 1));
        } else if (mob.getScoreboardTags().contains(TAG_ESPECTRO)) {
            plugin.jobs().payDirectJobSoles(killer, rng.nextInt(18, 31), fromGrinder);
            if (!fromGrinder && rng.nextDouble() < 0.15) {
                event.getDrops().add(new ItemStack(rng.nextBoolean() ? Material.GLOWSTONE_DUST : Material.AMETHYST_SHARD, 1));
            }
        }
    }

    private void setMobStats(LivingEntity mob, double hp, double spd, double atk, double kb) {
        var h = mob.getAttribute(Attribute.MAX_HEALTH);
        if (h != null) { h.setBaseValue(hp); mob.setHealth(hp); }
        var s = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (s != null) s.setBaseValue(spd);
        var a = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (a != null) a.setBaseValue(atk);
        var k = mob.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (k != null) k.setBaseValue(kb);
    }

    private void attachModel(LivingEntity mob, String modelName) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            BetterModel.model(modelName).ifPresent(r -> r.create(BukkitAdapter.adapt(mob)));
        } catch (Throwable ignored) {
        }
    }
}
