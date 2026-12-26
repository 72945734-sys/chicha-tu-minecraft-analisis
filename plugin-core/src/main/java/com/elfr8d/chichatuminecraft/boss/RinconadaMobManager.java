package com.elfr8d.chichatuminecraft.boss;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalType;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ConsumableListener;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.event.entity.EntityMoveEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vex;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Exclusive hostile mobs for ctm:la_rinconada (Spec 03 §4):
 *   1. Minero Congelado (32 HP, frost hit, drops 15-30 S/ + coal + 10% raw_titanium)
 *   2. Gólem de Escarcha (Y < 10, 70 HP, 8 HP + KB, drops 60-100 S/ + 25% raw_tungsten + 8% raw_osmium)
 *   3. Espectro de Altura (surface Y >= 60, 24 HP, harasses players without Mate de Coca, drops 25-45 S/ + 15% glowstone/amethyst)
 *   + Variant "Gran Recompensa" (3% natural spawn chance, gold glow, 2x HP, boosted speed, evasive AI, defender summons, 150-900 S/ uncapped)
 */
public final class RinconadaMobManager implements Listener {

    public static final String DOME_REGION_ID = "ctm_rinconada_camp";

    public static final double GRAND_REWARD_CHANCE = 0.03;
    public static final int GRAND_REWARD_MIN_SOLES = 150;
    public static final int GRAND_REWARD_MAX_SOLES = 900;
    public static final double MIN_GRAND_REWARD_HEALTH = 120.0;
    public static final double GRAND_REWARD_HEALTH_MULTIPLIER = 5.0;
    public static final double GRAND_REWARD_SPEED_MULTIPLIER = 1.25;
    public static final double MAX_GRAND_REWARD_SPEED = 0.50;
    public static final double DEFAULT_GRAND_REWARD_SPEED = 0.34;
    public static final double REINFORCEMENT_CHANCE = 0.10;
    public static final long REINFORCEMENT_COOLDOWN_MS = 7_000L;
    public static final int MAX_REINFORCEMENT_SUMMONS = 3;
    public static final int MIN_REINFORCEMENT_COUNT = 1;
    public static final int MAX_REINFORCEMENT_COUNT = 2;

    public static final String TAG_GRAND_REWARD = "ctm_gran_recompensa";
    public static final String TAG_REINFORCEMENT = "ctm_gran_recompensa_refuerzo";

    public static final NamespacedKey KEY_GRAND_REWARD = new NamespacedKey("ctm", "gran_recompensa");
    public static final NamespacedKey KEY_REWARD_AMOUNT = new NamespacedKey("ctm", "gran_recompensa_monto");
    public static final NamespacedKey KEY_SUMMON_COUNT = new NamespacedKey("ctm", "gran_recompensa_invocaciones");
    public static final NamespacedKey KEY_LAST_SUMMON_MS = new NamespacedKey("ctm", "gran_recompensa_ultimo_refuerzo_ms");
    public static final NamespacedKey KEY_REINFORCEMENT = new NamespacedKey("ctm", "gran_recompensa_refuerzo");

    private static final String TAG_BASE = "ctm_rinconada_mob";
    private static final String TAG_MINERO = "ctm_mob_minero";
    private static final String TAG_GOLEM = "ctm_mob_golem";
    private static final String TAG_ESPECTRO = "ctm_mob_espectro";
    private static final double FLEE_DETECT_RANGE_SQ = 24.0 * 24.0;
    private static final double FLEE_STEP_DISTANCE = 10.0;
    public static final double FLEE_SPEED_MODIFIER = 1.50;
    public static final double VEX_FLEE_VELOCITY = 0.45;

    private final ChichaTuMinecraftCore plugin;
    private BukkitTask mobTickTask;
    private int tickCounter = 0;

    public RinconadaMobManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        tickCounter = 0;
        mobTickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickRinconadaMobs, 10L, 10L);
    }

    public void stop() {
        if (mobTickTask != null) {
            mobTickTask.cancel();
            mobTickTask = null;
        }
        if (plugin.teams() != null) {
            plugin.teams().clearAllGoldGlow();
        }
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
                setMobStats(mob, 70.0, 0.23, 8.0, 0.7, 1.25);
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
                setMobStats(vex, 24.0, 0.32, 5.5, 0.1, 1.0);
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
                setMobStats(mob, 32.0, 0.25, 5.0, 0.2, 1.0);
                attachModel(mob, "minero_congelado");
                yield mob;
            }
            default -> null;
        };
    }

    // ======================== Pure JUnit Helpers ========================

    public static boolean shouldBecomeGrandReward(double roll) {
        return roll >= 0.0 && roll < GRAND_REWARD_CHANCE;
    }

    public static boolean canBecomeGrandReward(
        boolean inRinconada,
        boolean inDome,
        boolean isCommonMonster,
        boolean isBossOrMiniboss,
        boolean isReinforcement,
        boolean alreadyGrandReward
    ) {
        return inRinconada
            && !inDome
            && isCommonMonster
            && !isBossOrMiniboss
            && !isReinforcement
            && !alreadyGrandReward;
    }

    public static int rollRewardAmount(double unitRandom) {
        double clamped = Double.isNaN(unitRandom) ? 0.0 : Math.max(0.0, Math.min(0.999999999, unitRandom));
        int span = GRAND_REWARD_MAX_SOLES - GRAND_REWARD_MIN_SOLES + 1;
        return GRAND_REWARD_MIN_SOLES + Math.min(span - 1, (int) Math.floor(clamped * span));
    }

    public static int clampRewardAmount(int amount) {
        return Math.max(GRAND_REWARD_MIN_SOLES, Math.min(GRAND_REWARD_MAX_SOLES, amount));
    }

    public static double computeGrandRewardMaxHealth(double baseMaxHealth) {
        if (baseMaxHealth <= 0.0 || Double.isNaN(baseMaxHealth)) {
            return MIN_GRAND_REWARD_HEALTH;
        }
        return Math.max(MIN_GRAND_REWARD_HEALTH, baseMaxHealth * GRAND_REWARD_HEALTH_MULTIPLIER);
    }

    public static double computeGrandRewardMoveSpeed(double baseSpeed) {
        if (baseSpeed <= 0.0 || Double.isNaN(baseSpeed)) {
            return DEFAULT_GRAND_REWARD_SPEED;
        }
        return Math.min(MAX_GRAND_REWARD_SPEED, baseSpeed * GRAND_REWARD_SPEED_MULTIPLIER);
    }

    public static boolean canTriggerReinforcement(
        boolean isGrandReward,
        boolean hitByPlayer,
        int currentSummonCount,
        long lastSummonMs,
        long nowMs,
        double roll
    ) {
        if (!isGrandReward || !hitByPlayer) return false;
        if (currentSummonCount < 0 || currentSummonCount >= MAX_REINFORCEMENT_SUMMONS) return false;
        if (lastSummonMs > 0L && (nowMs - lastSummonMs) < REINFORCEMENT_COOLDOWN_MS) return false;
        return roll >= 0.0 && roll < REINFORCEMENT_CHANCE;
    }

    public static int rollReinforcementCount(double unitRandom) {
        double clamped = Double.isNaN(unitRandom) ? 0.0 : Math.max(0.0, Math.min(0.999999999, unitRandom));
        int span = MAX_REINFORCEMENT_COUNT - MIN_REINFORCEMENT_COUNT + 1;
        return MIN_REINFORCEMENT_COUNT + Math.min(span - 1, (int) Math.floor(clamped * span));
    }

    public static String formatGrandRewardName(int rewardAmount) {
        return "Gran Recompensa - S/ " + clampRewardAmount(rewardAmount);
    }

    public static boolean isOffensiveGoalKey(String goalKey) {
        if (goalKey == null || goalKey.isBlank()) return false;
        String key = goalKey.toLowerCase(Locale.ROOT);
        return key.contains("attack")
            || key.contains("target")
            || key.contains("hurt")
            || key.contains("swell")
            || key.contains("charge")
            || key.contains("leap")
            || key.contains("shoot")
            || key.contains("pounce")
            || key.contains("follow_target")
            || key.contains("break_door");
    }

    public static double[] computeFleeStep(double mobX, double mobZ, double playerX, double playerZ, double distance) {
        double dx = mobX - playerX;
        double dz = mobZ - playerZ;
        double len = Math.hypot(dx, dz);
        if (len < 1.0e-6) {
            return new double[]{distance, 0.0};
        }
        return new double[]{(dx / len) * distance, (dz / len) * distance};
    }

    public static boolean isGrandReward(Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(KEY_GRAND_REWARD, PersistentDataType.BYTE);
    }

    public static boolean isReinforcement(Entity entity) {
        if (entity == null) return false;
        return entity.getPersistentDataContainer().has(KEY_REINFORCEMENT, PersistentDataType.BYTE)
            || entity.getScoreboardTags().contains(TAG_REINFORCEMENT);
    }

    private static boolean isExcludedBossOrMinion(Entity entity) {
        if (entity == null) return true;
        var tags = entity.getScoreboardTags();
        return tags.contains("ctm_major_boss")
            || tags.contains("ctm_mini_boss")
            || tags.contains("ctm_boss_minion")
            || tags.contains("ctm_tunche_clone");
    }

    // ======================== Events ========================

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onRinconadaSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        Location loc = event.getLocation();
        if (!plugin.isRinconada(loc.getWorld())) return;
        if (isInDomeRegion(loc) || plugin.soroche().isInSafeCamp(loc)) {
            event.setCancelled(true);
            return;
        }
        Entity raw = event.getEntity();
        if (!(raw instanceof Monster)) return;
        if (isExcludedBossOrMinion(raw) || isReinforcement(raw) || isGrandReward(raw)) return;

        int y = loc.getBlockY();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        LivingEntity spawnedMob;
        String modelName;

        if (y < 10 && rng.nextDouble() < 0.35) {
            // Gólem de Escarcha (deep veins)
            spawnedMob = event.getEntity();
            spawnedMob.addScoreboardTag(TAG_BASE);
            spawnedMob.addScoreboardTag(TAG_GOLEM);
            spawnedMob.setSilent(true);
            spawnedMob.customName(TextUtil.mm("<#38BDF8>Gólem de Escarcha"));
            setMobStats(spawnedMob, 70.0, 0.23, 8.0, 0.7, 1.25);
            modelName = "golem_escarcha";
        } else if (y >= 60 && rng.nextDouble() < 0.35) {
            // Espectro de Altura (frozen surface)
            event.setCancelled(true);
            spawnedMob = (LivingEntity) loc.getWorld().spawnEntity(loc.clone().add(0, 1.5, 0), EntityType.VEX);
            spawnedMob.addScoreboardTag(TAG_BASE);
            spawnedMob.addScoreboardTag(TAG_ESPECTRO);
            spawnedMob.setSilent(true);
            spawnedMob.customName(TextUtil.mm("<#E2E8F0>Espectro de Altura"));
            setMobStats(spawnedMob, 24.0, 0.32, 5.5, 0.1, 1.0);
            modelName = "espectro_altura";
            loc.getWorld().playSound(loc, "ctm:mob.espectro_altura.howl", SoundCategory.HOSTILE, 0.9f, 1.0f);
        } else {
            // Minero Congelado
            spawnedMob = event.getEntity();
            spawnedMob.addScoreboardTag(TAG_BASE);
            spawnedMob.addScoreboardTag(TAG_MINERO);
            spawnedMob.setSilent(true);
            spawnedMob.customName(TextUtil.mm("<#94A3B8>Minero Congelado"));
            setMobStats(spawnedMob, 32.0, 0.25, 5.0, 0.2, 1.0);
            modelName = "minero_congelado";
        }

        attachModel(spawnedMob, modelName);

        boolean eligible = canBecomeGrandReward(
            plugin.isRinconada(spawnedMob.getWorld()),
            isInDomeRegion(spawnedMob.getLocation()) || plugin.soroche().isInSafeCamp(spawnedMob.getLocation()),
            spawnedMob instanceof Monster,
            isExcludedBossOrMinion(spawnedMob),
            isReinforcement(spawnedMob),
            isGrandReward(spawnedMob)
        );
        if (eligible && shouldBecomeGrandReward(rng.nextDouble())) {
            promoteToGrandReward(spawnedMob, rng);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaMobTarget(EntityTargetLivingEntityEvent event) {
        if (!isGrandReward(event.getEntity())) return;
        if (event.getTarget() instanceof Player) {
            event.setCancelled(true);
            event.setTarget(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaMobMove(EntityMoveEvent event) {
        if (!event.hasChangedBlock()) return;
        LivingEntity entity = event.getEntity();
        if (!isRinconadaMob(entity)) return;
        if (isInDomeRegion(event.getTo())) {
            despawnDomeIntruder(entity);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaMobTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || !isRinconadaMob(entity)) return;
        if (isInDomeRegion(event.getTo())) {
            event.setCancelled(true);
            despawnDomeIntruder(entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRinconadaMobRemove(EntityRemoveFromWorldEvent event) {
        if (isGrandReward(event.getEntity())) {
            clearGrandRewardVisuals(event.getEntity());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRinconadaMobHit(EntityDamageByEntityEvent event) {
        if (isRinconadaMob(event.getEntity()) && event.getEntity() instanceof LivingEntity victimMob) {
            if (isInDomeRegion(victimMob.getLocation())) {
                event.setCancelled(true);
                despawnDomeIntruder(victimMob);
                return;
            }
            Player attacker = resolvePlayerAttacker(event.getDamager());
            if (attacker != null && isInDomeRegion(attacker.getLocation())) {
                event.setCancelled(true); // Anti-cheese: block safe-farming from inside the dome
                return;
            }
            if (isGrandReward(victimMob) && attacker != null && event.getDamage() > 0.0) {
                trySummonReinforcements(victimMob, attacker);
                if (victimMob instanceof Mob fleeingMob) {
                    evadePlayer(fleeingMob, attacker);
                }
            }
        }
        if (!(event.getEntity() instanceof Player victim)) return;
        Entity damager = event.getDamager();
        LivingEntity livingDamager = resolveLivingDamager(damager);
        if (isGrandReward(damager) || isGrandReward(livingDamager)) {
            event.setCancelled(true);
            if (livingDamager instanceof Mob m) {
                m.setTarget(null);
            }
            return;
        }
        if (!damager.getScoreboardTags().contains(TAG_BASE)) return;
        if (isInDomeRegion(damager.getLocation()) && damager instanceof LivingEntity intruder) {
            event.setCancelled(true);
            despawnDomeIntruder(intruder);
            return;
        }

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

    @EventHandler(priority = EventPriority.HIGH)
    public void onRinconadaMobDeath(EntityDeathEvent event) {
        LivingEntity mob = event.getEntity();
        boolean grandReward = isGrandReward(mob);
        if (grandReward) {
            clearGrandRewardVisuals(mob);
        }
        if (isReinforcement(mob)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            return;
        }
        if (!mob.getScoreboardTags().contains(TAG_BASE) && !grandReward) return;

        Player killer = mob.getKiller();
        if (killer == null) return; // Prevents AFK fall/suffocation trap loot & Soles

        if (grandReward) {
            Integer stored = mob.getPersistentDataContainer().get(KEY_REWARD_AMOUNT, PersistentDataType.INTEGER);
            int rewardAmount = stored != null ? clampRewardAmount(stored) : GRAND_REWARD_MIN_SOLES;
            if (plugin.eco() != null) {
                plugin.eco().depositUncapped(killer, rewardAmount);
            }
            String formatted = TextUtil.formatSoles(rewardAmount);
            killer.sendMessage(TextUtil.msg("<#FACC15><bold>★ ¡Gran Recompensa! <#4ADE80>+" + formatted + " <#CBD5E1>(sin límite diario)."));
            killer.sendActionBar(TextUtil.mm("<#FACC15>★ Gran Recompensa <#4ADE80>+" + formatted));
            killer.playSound(killer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.85f, 1.3f);
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        boolean fromGrinder = mob.getScoreboardTags().contains("ctm_spawner_mob")
            || plugin.jobs().isGrinderBurst(killer, mob.getLocation());

        if (mob.getScoreboardTags().contains(TAG_MINERO)) {
            if (!grandReward) plugin.jobs().payDirectJobSoles(killer, rng.nextInt(10, 21), fromGrinder);
            event.getDrops().add(new ItemStack(Material.COAL, rng.nextInt(1, 3)));
            if (!fromGrinder && rng.nextDouble() < 0.10) event.getDrops().add(ItemUtil.buildItem("ctm:raw_titanium", 1));
        } else if (mob.getScoreboardTags().contains(TAG_GOLEM)) {
            if (!grandReward) plugin.jobs().payDirectJobSoles(killer, rng.nextInt(35, 56), fromGrinder);
            if (!fromGrinder && rng.nextDouble() < 0.20) event.getDrops().add(ItemUtil.buildItem("ctm:raw_tungsten", 1));
            if (!fromGrinder && rng.nextDouble() < 0.06) event.getDrops().add(ItemUtil.buildItem("ctm:raw_osmium", 1));
        } else if (mob.getScoreboardTags().contains(TAG_ESPECTRO)) {
            if (!grandReward) plugin.jobs().payDirectJobSoles(killer, rng.nextInt(18, 31), fromGrinder);
            if (!fromGrinder && rng.nextDouble() < 0.15) {
                event.getDrops().add(new ItemStack(rng.nextBoolean() ? Material.GLOWSTONE_DUST : Material.AMETHYST_SHARD, 1));
            }
        }
    }

    // ======================== Grand Reward Internals ========================

    private void promoteToGrandReward(LivingEntity mob, ThreadLocalRandom rng) {
        if (mob == null) return;
        int rewardAmount = rollRewardAmount(rng.nextDouble());
        PersistentDataContainer pdc = mob.getPersistentDataContainer();
        pdc.set(KEY_GRAND_REWARD, PersistentDataType.BYTE, (byte) 1);
        pdc.set(KEY_REWARD_AMOUNT, PersistentDataType.INTEGER, rewardAmount);
        pdc.set(KEY_SUMMON_COUNT, PersistentDataType.INTEGER, 0);
        pdc.set(KEY_LAST_SUMMON_MS, PersistentDataType.LONG, 0L);
        mob.addScoreboardTag(TAG_GRAND_REWARD);

        var maxHealthAttr = mob.getAttribute(Attribute.MAX_HEALTH);
        double baseHp = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : mob.getHealth();
        double scaledHp = computeGrandRewardMaxHealth(baseHp);
        if (maxHealthAttr != null) {
            maxHealthAttr.setBaseValue(scaledHp);
        }
        mob.setHealth(scaledHp);

        var moveSpeedAttr = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (moveSpeedAttr != null) {
            moveSpeedAttr.setBaseValue(computeGrandRewardMoveSpeed(moveSpeedAttr.getBaseValue()));
        }
        var flySpeedAttr = mob.getAttribute(Attribute.FLYING_SPEED);
        if (flySpeedAttr != null) {
            flySpeedAttr.setBaseValue(computeGrandRewardMoveSpeed(flySpeedAttr.getBaseValue()));
        }

        mob.setGlowing(true);
        if (plugin.teams() != null) {
            plugin.teams().applyGoldGlow(mob);
        }
        BetterModelBridge.syncGlow(mob, NamedTextColor.GOLD.value());
        mob.customName(Component.text(formatGrandRewardName(rewardAmount), NamedTextColor.GOLD)
            .decoration(TextDecoration.ITALIC, false));
        mob.setCustomNameVisible(true);

        stripOffensiveGoals(mob);
    }

    private void stripOffensiveGoals(LivingEntity entity) {
        if (!(entity instanceof Mob mob)) return;
        mob.setTarget(null);
        mob.setAggressive(false);
        try {
            var goals = Bukkit.getMobGoals();
            goals.removeAllGoals(mob, GoalType.TARGET);
            for (Goal<Mob> goal : new ArrayList<>(goals.getAllGoals(mob))) {
                String key = goal.getKey().getNamespacedKey().getKey();
                if (isOffensiveGoalKey(key)) {
                    goals.removeGoal(mob, goal);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void trySummonReinforcements(LivingEntity victimMob, Player attacker) {
        PersistentDataContainer pdc = victimMob.getPersistentDataContainer();
        int currentSummons = pdc.getOrDefault(KEY_SUMMON_COUNT, PersistentDataType.INTEGER, 0);
        long lastSummonMs = pdc.getOrDefault(KEY_LAST_SUMMON_MS, PersistentDataType.LONG, 0L);
        long nowMs = System.currentTimeMillis();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        if (!canTriggerReinforcement(true, true, currentSummons, lastSummonMs, nowMs, rng.nextDouble())) {
            return;
        }

        pdc.set(KEY_SUMMON_COUNT, PersistentDataType.INTEGER, currentSummons + 1);
        pdc.set(KEY_LAST_SUMMON_MS, PersistentDataType.LONG, nowMs);

        int count = rollReinforcementCount(rng.nextDouble());
        Location origin = victimMob.getLocation();
        World w = origin.getWorld();
        if (w == null) return;

        int spawned = 0;
        for (int i = 0; i < count; i++) {
            double ox = rng.nextDouble(-2.8, 2.8);
            double oz = rng.nextDouble(-2.8, 2.8);
            Location spawnLoc = findSafeNearLocation(origin, ox, oz);
            if (spawnLoc == null || isInDomeRegion(spawnLoc) || plugin.soroche().isInSafeCamp(spawnLoc)) {
                continue;
            }
            LivingEntity defender = (LivingEntity) w.spawnEntity(spawnLoc, EntityType.HUSK);
            defender.getPersistentDataContainer().set(KEY_REINFORCEMENT, PersistentDataType.BYTE, (byte) 1);
            defender.addScoreboardTag(TAG_REINFORCEMENT);
            defender.addScoreboardTag(TAG_BASE);
            defender.addScoreboardTag(TAG_MINERO);
            defender.setSilent(true);
            defender.setPersistent(false);
            defender.customName(TextUtil.mm("<#F87171>Guardia de Botín"));
            setMobStats(defender, 24.0, 0.27, 5.0, 0.2, 0.95);
            attachModel(defender, "minero_congelado");
            if (defender instanceof Mob dm) {
                dm.setTarget(attacker);
            }
            spawned++;
        }

        if (spawned > 0) {
            w.spawnParticle(Particle.FLAME, origin.clone().add(0, 1.0, 0), 18, 0.8, 0.6, 0.8, 0.03);
            w.playSound(origin, Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, SoundCategory.HOSTILE, 0.9f, 1.1f);
        }
    }

    private void tickRinconadaMobs() {
        tickCounter++;
        World rw = plugin.getRinconadaWorld();
        if (rw == null) return;
        boolean syncViewerGlow = (tickCounter % 2) == 0;

        for (LivingEntity entity : rw.getLivingEntities()) {
            boolean grandReward = isGrandReward(entity);
            if ((isRinconadaMob(entity) || grandReward) && isInDomeRegion(entity.getLocation())) {
                despawnDomeIntruder(entity);
                continue;
            }
            if (grandReward && entity instanceof Mob mob) {
                mob.setTarget(null);
                evadeNearestPlayer(mob);
                if (syncViewerGlow) {
                    if (!mob.isGlowing()) {
                        mob.setGlowing(true);
                    }
                    if (plugin.teams() != null) {
                        plugin.teams().ensureGoldGlowOnViewerScoreboards(mob);
                    }
                }
            }
        }
    }

    private void evadeNearestPlayer(Mob mob) {
        Location mobLoc = mob.getLocation();
        Player nearest = null;
        double bestDistSq = FLEE_DETECT_RANGE_SQ;
        for (Player p : mob.getWorld().getPlayers()) {
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) continue;
            double dSq = p.getLocation().distanceSquared(mobLoc);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                nearest = p;
            }
        }
        if (nearest != null) {
            evadePlayer(mob, nearest);
        }
    }

    private void evadePlayer(Mob mob, Player threat) {
        if (mob == null || threat == null || !mob.isValid() || mob.isDead()) return;
        Location mobLoc = mob.getLocation();
        Location threatLoc = threat.getLocation();
        double[] baseStep = computeFleeStep(
            mobLoc.getX(), mobLoc.getZ(), threatLoc.getX(), threatLoc.getZ(), FLEE_STEP_DISTANCE
        );
        double[] anglesRad = {0.0, Math.PI / 4.0, -Math.PI / 4.0, Math.PI / 2.0, -Math.PI / 2.0};
        for (double angle : anglesRad) {
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double dx = baseStep[0] * cos - baseStep[1] * sin;
            double dz = baseStep[0] * sin + baseStep[1] * cos;
            Location dest = findSafeNearLocation(mobLoc, dx, dz);
            if (dest == null || isInDomeRegion(dest)) continue;
            if (mob instanceof Vex) {
                dest.setY(Math.max(mobLoc.getY(), threatLoc.getY() + 1.5));
            }
            boolean pathAccepted = mob.getPathfinder().moveTo(dest, FLEE_SPEED_MODIFIER);
            if (!pathAccepted && mob instanceof Vex) {
                Vector away = new Vector(dx, 0.25, dz).normalize().multiply(VEX_FLEE_VELOCITY);
                mob.setVelocity(away);
            }
            return;
        }
    }

    private Location findSafeNearLocation(Location origin, double dx, double dz) {
        World w = origin.getWorld();
        if (w == null) return null;
        double targetX = origin.getX() + dx;
        double targetZ = origin.getZ() + dz;
        int bx = (int) Math.floor(targetX);
        int bz = (int) Math.floor(targetZ);
        int baseY = origin.getBlockY();
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) {
            return null;
        }
        for (int dy = 3; dy >= -4; dy--) {
            int y = baseY + dy;
            if (y <= w.getMinHeight() + 1 || y >= w.getMaxHeight() - 2) continue;
            Block feet = w.getBlockAt(bx, y, bz);
            Block head = w.getBlockAt(bx, y + 1, bz);
            Block ground = w.getBlockAt(bx, y - 1, bz);
            if (feet.isPassable() && head.isPassable() && ground.isSolid()) {
                return new Location(w, targetX, y, targetZ);
            }
        }
        return new Location(w, targetX, origin.getY(), targetZ);
    }

    private void setMobStats(LivingEntity mob, double hp, double spd, double atk, double kb, double scale) {
        var h = mob.getAttribute(Attribute.MAX_HEALTH);
        if (h != null) { h.setBaseValue(hp); mob.setHealth(hp); }
        var s = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (s != null) s.setBaseValue(spd);
        var a = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (a != null) a.setBaseValue(atk);
        var k = mob.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (k != null) k.setBaseValue(kb);
        var sc = mob.getAttribute(Attribute.SCALE);
        if (sc != null && scale > 0.0) sc.setBaseValue(scale);
    }

    private void attachModel(LivingEntity mob, String modelName) {
        BetterModelBridge.attachModel(mob, modelName, false, false, 0, 1.0, null);
    }

    private boolean isRinconadaMob(Entity entity) {
        if (!(entity instanceof LivingEntity) || !plugin.isRinconada(entity.getWorld())) {
            return false;
        }
        if (entity.getScoreboardTags().contains(TAG_BASE) || isGrandReward(entity) || isReinforcement(entity)) {
            return true;
        }
        return entity instanceof Monster && !isExcludedBossOrMinion(entity);
    }

    private boolean isInDomeRegion(Location loc) {
        if (loc == null || !plugin.isRinconada(loc.getWorld())) return false;
        return plugin.wg().isInRegion(loc, DOME_REGION_ID);
    }

    private void despawnDomeIntruder(LivingEntity entity) {
        if (entity == null) return;
        clearGrandRewardVisuals(entity);
        if (!entity.isValid()) return;
        BetterModelBridge.closeModel(entity);
        entity.remove();
    }

    private void clearGrandRewardVisuals(Entity entity) {
        if (entity == null) return;
        if (plugin.teams() != null) {
            plugin.teams().clearGoldGlow(entity);
        }
        entity.setGlowing(false);
    }

    private Player resolvePlayerAttacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    private LivingEntity resolveLivingDamager(Entity damager) {
        if (damager instanceof LivingEntity le) return le;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof LivingEntity le) return le;
        return null;
    }
}
