package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.boss.BetterModelBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Cod;
import org.bukkit.entity.Dolphin;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.entity.PolarBear;
import org.bukkit.entity.Rabbit;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Turtle;
import org.bukkit.entity.WaterMob;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages the 7 iconic Peruvian Fauna custom mobs:
 *  - Biome-mapped natural spawning with local density caps & group spawning
 *  - BetterModel 3.8.0 attachment & chunk reload re-attachment
 *  - Custom species AI (Puma day/night & prey hunt, Otorongo ambush, Bufeo swim buffs,
 *    Anaconda constriction, Humboldt torpedo swim, Lobo Marino pack defense, Gallito shoulder pet)
 */
public final class PeruvianFaunaManager implements Listener {

    private static final long PUMA_PROVOKE_DURATION_MS = 45_000L;
    private static final long OTORONGO_AMBUSH_CD_MS = 12_000L;
    private static final long OTORONGO_AMBUSH_WINDOW_MS = 3_000L;
    public static final double OTORONGO_AMBUSH_BONUS_DAMAGE = 4.5;

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey faunaIdKey;
    private final Set<UUID> activeFauna = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> pumaProvokedUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> otorongoAmbushCdMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> otorongoAmbushWindowMs = new ConcurrentHashMap<>();
    private final Map<UUID, Long> jumpCdMs = new ConcurrentHashMap<>();
    private BukkitTask aiTask;
    private long tickCount = 0L;

    public PeruvianFaunaManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.faunaIdKey = new NamespacedKey(plugin, "ctm_fauna_id");
    }

    public void start() {
        aiTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickFaunaAi, 20L, 20L);
    }

    public void stop() {
        if (aiTask != null) {
            aiTask.cancel();
            aiTask = null;
        }
        activeFauna.clear();
        pumaProvokedUntilMs.clear();
        otorongoAmbushCdMs.clear();
        otorongoAmbushWindowMs.clear();
        jumpCdMs.clear();
    }

    public PeruvianFaunaSpecies getSpecies(Entity e) {
        if (e == null) return null;
        String raw = e.getPersistentDataContainer().get(faunaIdKey, PersistentDataType.STRING);
        return PeruvianFaunaSpecies.byId(raw);
    }

    // ---- Pure static testable helpers ----

    public static boolean isNightTime(long worldTime) {
        long t = ((worldTime % 24_000L) + 24_000L) % 24_000L;
        return t >= 13_000L && t < 23_000L;
    }

    public static boolean shouldPumaAggroPlayer(long worldTime, boolean provoked) {
        return provoked || isNightTime(worldTime);
    }

    public static boolean isValidSurfaceSpawn(PeruvianFaunaSpecies species, int blockY, int skyLight) {
        if (species == null) return false;
        if (species == PeruvianFaunaSpecies.GALLITO_ROCAS) return true;
        return blockY >= 55 && skyLight > 0;
    }

    public static double computeOtorongoAmbushDamage(double baseDamage, boolean ambushReady) {
        return ambushReady ? baseDamage + OTORONGO_AMBUSH_BONUS_DAMAGE : baseDamage;
    }

    /**
     * Pure biome-to-species natural spawn roll table matching the exact Peruvian Fauna spec.
     * Returns null when the roll keeps the vanilla mob.
     */
    public static PeruvianFaunaSpecies selectSpeciesForBiome(
        String biomeKey,
        boolean nearWater,
        boolean nearJungleOrSwamp,
        boolean isWaterMob,
        double roll
    ) {
        if (biomeKey == null || biomeKey.isBlank()) return null;
        String key = biomeKey.toLowerCase(Locale.ROOT);
        int colon = key.indexOf(':');
        if (colon >= 0) key = key.substring(colon + 1);
        double r = Math.max(0.0, Math.min(0.999999, roll));

        return switch (key) {
            case "windswept_hills", "taiga", "grove" ->
                (!isWaterMob && r < 0.10) ? PeruvianFaunaSpecies.PUMA_ANDINO : null;
            case "jungle" -> {
                if (isWaterMob || nearWater) {
                    yield r < 0.08 ? PeruvianFaunaSpecies.ANACONDA : null;
                }
                if (r < 0.06) yield PeruvianFaunaSpecies.OTORONGO;
                if (r < 0.11) yield PeruvianFaunaSpecies.GALLITO_ROCAS;
                yield null;
            }
            case "sparse_jungle" ->
                (!isWaterMob && r < 0.08) ? PeruvianFaunaSpecies.OTORONGO : null;
            case "bamboo_jungle" ->
                (!isWaterMob && r < 0.07) ? PeruvianFaunaSpecies.GALLITO_ROCAS : null;
            case "lush_caves" ->
                (!isWaterMob && r < 0.08) ? PeruvianFaunaSpecies.GALLITO_ROCAS : null;
            case "river" -> {
                if (!isWaterMob) yield null;
                double chance = nearJungleOrSwamp ? 0.14 : 0.04;
                yield r < chance ? PeruvianFaunaSpecies.DELFIN_ROSADO : null;
            }
            case "mangrove_swamp" -> {
                if (isWaterMob) {
                    if (r < 0.14) yield PeruvianFaunaSpecies.DELFIN_ROSADO;
                    if (r < 0.24) yield PeruvianFaunaSpecies.ANACONDA;
                    yield null;
                }
                yield r < 0.12 ? PeruvianFaunaSpecies.ANACONDA : null;
            }
            case "swamp" ->
                (isWaterMob || nearWater) && r < 0.12 ? PeruvianFaunaSpecies.ANACONDA : null;
            case "stony_shore", "beach" -> {
                if (r < 0.10) yield PeruvianFaunaSpecies.PINGUINO_HUMBOLDT;
                if (r < 0.19) yield PeruvianFaunaSpecies.LOBO_MARINO;
                yield null;
            }
            case "ocean" ->
                (isWaterMob && r < 0.06) ? PeruvianFaunaSpecies.LOBO_MARINO : null;
            default -> null;
        };
    }

    // ---- Spawning & Re-attachment ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();

        // Re-attach Gallito de las Rocas model when dismounting player shoulder
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SHOULDER_ENTITY) {
            if (getSpecies(entity) == PeruvianFaunaSpecies.GALLITO_ROCAS) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (entity.isValid() && !BetterModelBridge.hasActiveModel(entity)) {
                        attachModel(entity, PeruvianFaunaSpecies.GALLITO_ROCAS);
                        activeFauna.add(entity.getUniqueId());
                    }
                });
            }
            return;
        }

        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        World world = entity.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) return;

        // Avoid interfering with existing custom mobs/bosses
        if (plugin.expansionMobs() != null && (plugin.expansionMobs().isCuy(entity)
            || plugin.expansionMobs().isChamoSkeleton(entity)
            || plugin.expansionMobs().isGallinazo(entity))) {
            return;
        }
        if (getSpecies(entity) != null) return;

        Location loc = entity.getLocation();
        String biomeKey = loc.getBlock().getBiome().getKey().getKey();
        boolean isWaterMob = entity instanceof WaterMob || entity.isInWater();
        boolean nearWater = isNearWater(loc, 4);
        boolean nearJungleOrSwamp = isNearJungleOrSwamp(loc);

        PeruvianFaunaSpecies chosen = selectSpeciesForBiome(
            biomeKey, nearWater, nearJungleOrSwamp, isWaterMob, ThreadLocalRandom.current().nextDouble()
        );
        if (chosen == null) return;
        if (!isValidSurfaceSpawn(chosen, loc.getBlockY(), loc.getBlock().getLightFromSky())) return;

        if (countNearbyFauna(loc, chosen, 48.0) >= chosen.nearbyCap()) return;

        // Replace vanilla spawn with configured Peruvian fauna (+ group if applicable)
        event.setCancelled(true);
        spawnFaunaGroup(chosen, loc);
    }

    public LivingEntity spawnFauna(PeruvianFaunaSpecies species, Location loc) {
        if (species == null || loc == null || loc.getWorld() == null) return null;
        World w = loc.getWorld();
        LivingEntity spawned = switch (species) {
            case PUMA_ANDINO -> w.spawn(loc, Wolf.class, CreatureSpawnEvent.SpawnReason.CUSTOM, wolf -> {
                wolf.setAdult();
                wolf.setSilent(true);
                configureAttributes(wolf, 1.28, 32.0, 6.5, 0.36, 1.5);
            });
            case GALLITO_ROCAS -> w.spawn(loc, Parrot.class, CreatureSpawnEvent.SpawnReason.CUSTOM, parrot -> {
                parrot.setVariant(Parrot.Variant.RED);
                configureAttributes(parrot, 1.15, 8.0, -1.0, -1.0, -1.0);
            });
            case OTORONGO -> w.spawn(loc, Wolf.class, CreatureSpawnEvent.SpawnReason.CUSTOM, wolf -> {
                wolf.setAdult();
                wolf.setAngry(true);
                wolf.setSilent(true);
                configureAttributes(wolf, 1.45, 48.0, 9.5, 0.38, 1.35);
            });
            case DELFIN_ROSADO -> w.spawn(loc, Dolphin.class, CreatureSpawnEvent.SpawnReason.CUSTOM, dolphin -> {
                configureAttributes(dolphin, 1.08, 16.0, -1.0, -1.0, -1.0);
            });
            case ANACONDA -> w.spawn(loc, Drowned.class, CreatureSpawnEvent.SpawnReason.CUSTOM, drowned -> {
                drowned.setAdult();
                drowned.setShouldBurnInDay(false);
                drowned.setSilent(true);
                if (drowned.getEquipment() != null) {
                    drowned.getEquipment().clear();
                }
                configureAttributes(drowned, 1.05, 40.0, 7.0, 0.31, 1.0);
            });
            case PINGUINO_HUMBOLDT -> w.spawn(loc, Turtle.class, CreatureSpawnEvent.SpawnReason.CUSTOM, turtle -> {
                turtle.setAdult();
                configureAttributes(turtle, 0.90, 14.0, -1.0, 0.14, -1.0);
            });
            case LOBO_MARINO -> w.spawn(loc, PolarBear.class, CreatureSpawnEvent.SpawnReason.CUSTOM, bear -> {
                bear.setAdult();
                bear.setSilent(true);
                bear.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, Integer.MAX_VALUE, 0, true, false, false));
                configureAttributes(bear, 1.15, 36.0, 6.5, 0.26, 1.2);
            });
        };

        if (spawned != null) {
            spawned.getPersistentDataContainer().set(faunaIdKey, PersistentDataType.STRING, species.id());
            spawned.customName(TextUtil.mm(species.colorTag() + species.displayName()));
            spawned.setCustomNameVisible(false);
            attachModel(spawned, species);
            activeFauna.add(spawned.getUniqueId());
        }
        return spawned;
    }

    private void spawnFaunaGroup(PeruvianFaunaSpecies species, Location origin) {
        int count = species.minGroup() >= species.maxGroup()
            ? species.minGroup()
            : ThreadLocalRandom.current().nextInt(species.minGroup(), species.maxGroup() + 1);
        for (int i = 0; i < count; i++) {
            Location loc = origin.clone();
            if (i > 0) {
                double dx = ThreadLocalRandom.current().nextDouble(-3.5, 3.5);
                double dz = ThreadLocalRandom.current().nextDouble(-3.5, 3.5);
                loc.add(dx, 0, dz);
                if (!loc.getBlock().isPassable() || !loc.clone().add(0, 1, 0).getBlock().isPassable()) {
                    loc = origin.clone();
                }
            }
            spawnFauna(species, loc);
        }
    }

    private void configureAttributes(
        LivingEntity entity,
        double scale,
        double maxHp,
        double attackDmg,
        double moveSpeed,
        double stepHeight
    ) {
        if (scale > 0.0) setAttr(entity, Attribute.SCALE, scale);
        if (maxHp > 0.0) {
            setAttr(entity, Attribute.MAX_HEALTH, maxHp);
            entity.setHealth(maxHp);
        }
        if (attackDmg >= 0.0) setAttr(entity, Attribute.ATTACK_DAMAGE, attackDmg);
        if (moveSpeed > 0.0) setAttr(entity, Attribute.MOVEMENT_SPEED, moveSpeed);
        if (stepHeight > 0.0) setAttr(entity, Attribute.STEP_HEIGHT, stepHeight);
    }

    private void setAttr(LivingEntity entity, Attribute attr, double value) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(value);
        }
    }

    private void attachModel(LivingEntity entity, PeruvianFaunaSpecies species) {
        BetterModelBridge.attachModel(
            entity, species.id(), species.disableSightTrace(), false, 0, 1.0, plugin.getLogger()
        );
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (!(entity instanceof LivingEntity le)) continue;
            PeruvianFaunaSpecies sp = getSpecies(le);
            if (sp == null) continue;
            activeFauna.add(le.getUniqueId());
            if (!BetterModelBridge.hasActiveModel(le)) {
                attachModel(le, sp);
            }
        }
    }

    // ---- Periodic Custom AI ----

    private void tickFaunaAi() {
        tickCount++;
        long now = System.currentTimeMillis();
        var it = activeFauna.iterator();
        while (it.hasNext()) {
            UUID uid = it.next();
            Entity e = Bukkit.getEntity(uid);
            if (!(e instanceof LivingEntity le) || !le.isValid() || le.isDead()) {
                it.remove();
                pumaProvokedUntilMs.remove(uid);
                otorongoAmbushCdMs.remove(uid);
                otorongoAmbushWindowMs.remove(uid);
                jumpCdMs.remove(uid);
                continue;
            }
            PeruvianFaunaSpecies sp = getSpecies(le);
            if (sp == null) {
                it.remove();
                continue;
            }
            switch (sp) {
                case PUMA_ANDINO -> tickPuma(le, now);
                case OTORONGO -> tickOtorongo(le, now);
                case DELFIN_ROSADO -> tickDelfin(le);
                case ANACONDA -> tickAnaconda(le);
                case PINGUINO_HUMBOLDT -> tickPinguino(le);
                case LOBO_MARINO -> tickLoboMarino(le);
                case GALLITO_ROCAS -> { /* Parrot AI + shoulder perch handled natively */ }
            }
        }
    }

    private void tickPuma(LivingEntity le, long now) {
        if (!(le instanceof Wolf wolf)) return;
        boolean provoked = now < pumaProvokedUntilMs.getOrDefault(wolf.getUniqueId(), 0L);
        boolean aggro = shouldPumaAggroPlayer(wolf.getWorld().getTime(), provoked);

        if (aggro) {
            wolf.setAngry(true);
            LivingEntity target = wolf.getTarget();
            if (!(target instanceof Player p) || !isSurvivalTarget(p) || p.getLocation().distanceSquared(wolf.getLocation()) > 324.0) {
                Player nearest = findNearestPlayer(wolf.getLocation(), 16.0);
                if (nearest != null) {
                    wolf.setTarget(nearest);
                    target = nearest;
                }
            }
            if (target != null) {
                tryAgileLeap(wolf, target, 4.0, 11.0, 0.56, 0.62, 5_000L, now);
            }
        } else {
            wolf.setAngry(false);
            // Daytime: avoid players unless provoked
            Player closePlayer = findNearestPlayer(wolf.getLocation(), 6.5);
            if (closePlayer != null) {
                if (wolf.getTarget() instanceof Player) {
                    wolf.setTarget(null);
                }
                Vector away = wolf.getLocation().toVector().subtract(closePlayer.getLocation().toVector()).setY(0);
                if (away.lengthSquared() > 0.01) {
                    away.normalize().multiply(0.32).setY(wolf.isOnGround() ? 0.24 : wolf.getVelocity().getY());
                    wolf.setVelocity(away);
                }
                return;
            }
            // Hunt passive prey (Sheep / Rabbit)
            LivingEntity target = wolf.getTarget();
            if (!(target instanceof Sheep) && !(target instanceof Rabbit)) {
                LivingEntity prey = findNearestPrey(wolf.getLocation(), 14.0, e -> e instanceof Sheep || e instanceof Rabbit);
                if (prey != null) {
                    wolf.setTarget(prey);
                    target = prey;
                }
            }
            if (target != null) {
                tryAgileLeap(wolf, target, 3.5, 9.5, 0.50, 0.55, 6_000L, now);
            }
        }
    }

    private void tickOtorongo(LivingEntity le, long now) {
        if (!(le instanceof Wolf wolf)) return;
        wolf.setAngry(true);
        LivingEntity target = wolf.getTarget();
        if (!(target instanceof Player p) || !isSurvivalTarget(p) || p.getLocation().distanceSquared(wolf.getLocation()) > 324.0) {
            Player nearest = findNearestPlayer(wolf.getLocation(), 15.0);
            if (nearest != null) {
                wolf.setTarget(nearest);
                target = nearest;
            }
        }
        if (target != null && now >= otorongoAmbushCdMs.getOrDefault(wolf.getUniqueId(), 0L)) {
            double distSq = wolf.getLocation().distanceSquared(target.getLocation());
            if (distSq >= 20.0 && distSq <= 144.0) {
                Vector dir = target.getLocation().toVector().subtract(wolf.getLocation().toVector()).normalize();
                wolf.setVelocity(dir.multiply(0.82).setY(0.46));
                wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.45f, 1.55f);
                BetterModelBridge.playAnimation(wolf, "attack");
                otorongoAmbushCdMs.put(wolf.getUniqueId(), now + OTORONGO_AMBUSH_CD_MS);
                otorongoAmbushWindowMs.put(wolf.getUniqueId(), now + OTORONGO_AMBUSH_WINDOW_MS);
            }
        }
    }

    private void tickDelfin(LivingEntity le) {
        boolean buffedAny = false;
        for (Player p : le.getWorld().getPlayers()) {
            if (!p.isInWater()) continue;
            if (p.getLocation().distanceSquared(le.getLocation()) <= 100.0) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 160, 0, true, false, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 300, 0, true, false, true));
                buffedAny = true;
            }
        }
        if (buffedAny && tickCount % 4 == 0) {
            le.getWorld().spawnParticle(Particle.HEART, le.getLocation().add(0, 0.8, 0), 2, 0.4, 0.2, 0.4, 0.02);
        }
    }

    private void tickAnaconda(LivingEntity le) {
        if (!(le instanceof Drowned drowned)) return;
        if (drowned.isInWater() && drowned.getTarget() != null) {
            Vector dir = drowned.getTarget().getLocation().toVector().subtract(drowned.getLocation().toVector());
            if (dir.lengthSquared() > 0.5) {
                dir.normalize().multiply(0.28);
                drowned.setVelocity(drowned.getVelocity().multiply(0.6).add(dir));
            }
        }
        if (drowned.getTarget() == null) {
            Player nearest = findNearestPlayer(drowned.getLocation(), 14.0);
            if (nearest != null) {
                drowned.setTarget(nearest);
            }
        }
    }

    private void tickPinguino(LivingEntity le) {
        if (le.isInWater()) {
            BetterModelBridge.playAnimation(le, "attack"); // Torpedo underwater swim pose
            Vector v = le.getVelocity();
            double hSq = v.getX() * v.getX() + v.getZ() * v.getZ();
            if (hSq > 0.0005 && hSq < 0.22) {
                le.setVelocity(new Vector(v.getX() * 1.45, v.getY(), v.getZ() * 1.45));
            }
        } else {
            BetterModelBridge.stopAnimation(le, "attack");
        }
    }

    private void tickLoboMarino(LivingEntity le) {
        if (!(le instanceof PolarBear bear)) return;
        if (bear.getTarget() instanceof Player) return;
        if (bear.isInWater()) {
            LivingEntity fish = findNearestPrey(bear.getLocation(), 12.0, e -> e instanceof Cod || e instanceof Salmon);
            if (fish != null) {
                bear.setTarget(fish);
                Vector dir = fish.getLocation().toVector().subtract(bear.getLocation().toVector());
                if (dir.lengthSquared() > 0.5) {
                    dir.normalize().multiply(0.26);
                    bear.setVelocity(bear.getVelocity().multiply(0.55).add(dir));
                }
            }
        }
    }

    private void tryAgileLeap(
        LivingEntity le,
        LivingEntity target,
        double minDist,
        double maxDist,
        double yVel,
        double horizVel,
        long cooldownMs,
        long now
    ) {
        if (!le.isOnGround() || now < jumpCdMs.getOrDefault(le.getUniqueId(), 0L)) return;
        double dSq = le.getLocation().distanceSquared(target.getLocation());
        if (dSq >= minDist * minDist && dSq <= maxDist * maxDist) {
            Vector dir = target.getLocation().toVector().subtract(le.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() > 0.01) {
                dir.normalize().multiply(horizVel).setY(yVel);
                le.setVelocity(dir);
                BetterModelBridge.playAnimation(le, "attack");
                jumpCdMs.put(le.getUniqueId(), now + cooldownMs);
            }
        }
    }

    // ---- Event Hooks ----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        PeruvianFaunaSpecies sp = getSpecies(event.getRightClicked());
        if (sp == PeruvianFaunaSpecies.PUMA_ANDINO || sp == PeruvianFaunaSpecies.OTORONGO) {
            ItemStack hand = event.getPlayer().getInventory().getItemInMainHand();
            if (hand.getType() == Material.BONE) {
                event.setCancelled(true);
                event.getPlayer().sendActionBar(TextUtil.mm("<#FACC15>⚠ No puedes domesticar a un " + sp.displayName() + " salvaje."));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();

        // Player attacking fauna -> Puma provoke & Lobo Marino pack defense
        if (event.getDamager() instanceof Player attacker && event.getEntity() instanceof LivingEntity victim) {
            PeruvianFaunaSpecies vSp = getSpecies(victim);
            if (vSp == PeruvianFaunaSpecies.PUMA_ANDINO && victim instanceof Wolf wolf) {
                pumaProvokedUntilMs.put(wolf.getUniqueId(), now + PUMA_PROVOKE_DURATION_MS);
                wolf.setAngry(true);
                wolf.setTarget(attacker);
            } else if (vSp == PeruvianFaunaSpecies.LOBO_MARINO) {
                for (Entity nearby : victim.getNearbyEntities(18.0, 10.0, 18.0)) {
                    if (nearby instanceof PolarBear ally && getSpecies(ally) == PeruvianFaunaSpecies.LOBO_MARINO) {
                        ally.setTarget(attacker);
                        BetterModelBridge.playAnimation(ally, "attack");
                    }
                }
                victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_POLAR_BEAR_WARNING, 0.8f, 0.9f);
            }
        }

        // Fauna attacking target -> Otorongo ambush bonus & Anaconda constriction slowness
        if (event.getDamager() instanceof LivingEntity damager) {
            PeruvianFaunaSpecies dSp = getSpecies(damager);
            if (dSp == PeruvianFaunaSpecies.OTORONGO) {
                Long win = otorongoAmbushWindowMs.remove(damager.getUniqueId());
                boolean ambush = win != null && now <= win;
                if (ambush) {
                    event.setDamage(computeOtorongoAmbushDamage(event.getDamage(), true));
                    event.getEntity().getWorld().spawnParticle(
                        Particle.CRIT, event.getEntity().getLocation().add(0, 1.0, 0), 10, 0.3, 0.3, 0.3, 0.1
                    );
                }
                BetterModelBridge.playAnimation(damager, "attack");
            } else if (dSp == PeruvianFaunaSpecies.ANACONDA && event.getEntity() instanceof LivingEntity target) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2, true, true, true));
                target.getWorld().playSound(target.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 0.6f, 0.55f);
                BetterModelBridge.playAnimation(damager, "attack");
            } else if (dSp == PeruvianFaunaSpecies.PUMA_ANDINO || dSp == PeruvianFaunaSpecies.LOBO_MARINO) {
                BetterModelBridge.playAnimation(damager, "attack");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        PeruvianFaunaSpecies sp = getSpecies(entity);
        if (sp == null) return;

        UUID uid = entity.getUniqueId();
        activeFauna.remove(uid);
        pumaProvokedUntilMs.remove(uid);
        otorongoAmbushCdMs.remove(uid);
        otorongoAmbushWindowMs.remove(uid);
        jumpCdMs.remove(uid);

        event.getDrops().clear();
        var rnd = ThreadLocalRandom.current();
        switch (sp) {
            case PUMA_ANDINO, OTORONGO -> {
                event.getDrops().add(new ItemStack(Material.LEATHER, rnd.nextInt(1, 3)));
                event.getDrops().add(new ItemStack(Material.BONE, rnd.nextInt(1, 2)));
            }
            case GALLITO_ROCAS -> event.getDrops().add(new ItemStack(Material.FEATHER, rnd.nextInt(1, 3)));
            case DELFIN_ROSADO -> event.getDrops().add(new ItemStack(Material.COD, rnd.nextInt(1, 3)));
            case ANACONDA -> {
                event.getDrops().add(new ItemStack(Material.LEATHER, rnd.nextInt(1, 3)));
                event.getDrops().add(new ItemStack(Material.SLIME_BALL, rnd.nextInt(0, 2)));
            }
            case PINGUINO_HUMBOLDT -> {
                event.getDrops().add(new ItemStack(Material.FEATHER, rnd.nextInt(1, 2)));
                event.getDrops().add(new ItemStack(Material.COD, 1));
            }
            case LOBO_MARINO -> {
                event.getDrops().add(new ItemStack(Material.LEATHER, rnd.nextInt(1, 3)));
                event.getDrops().add(new ItemStack(rnd.nextBoolean() ? Material.COD : Material.SALMON, rnd.nextInt(1, 3)));
            }
        }
    }

    // ---- Spatial Helpers ----

    private int countNearbyFauna(Location loc, PeruvianFaunaSpecies species, double radius) {
        int count = 0;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, radius, radius * 0.6, radius)) {
            if (getSpecies(e) == species) count++;
        }
        return count;
    }

    private boolean isNearWater(Location loc, int radius) {
        Block center = loc.getBlock();
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                Block b = center.getRelative(dx, 0, dz);
                if (b.getType() == Material.WATER || b.getRelative(BlockFace.DOWN).getType() == Material.WATER) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isNearJungleOrSwamp(Location loc) {
        Block center = loc.getBlock();
        for (int dx = -24; dx <= 24; dx += 12) {
            for (int dz = -24; dz <= 24; dz += 12) {
                String k = center.getRelative(dx, 0, dz).getBiome().getKey().getKey().toLowerCase(Locale.ROOT);
                if (k.contains("jungle") || k.contains("swamp")) return true;
            }
        }
        return false;
    }

    private boolean isSurvivalTarget(Player p) {
        if (p == null || !p.isOnline() || p.isDead()) return false;
        GameMode gm = p.getGameMode();
        return gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE;
    }

    private Player findNearestPlayer(Location loc, double maxDist) {
        double bestSq = maxDist * maxDist;
        Player best = null;
        for (Player p : loc.getWorld().getPlayers()) {
            if (!isSurvivalTarget(p)) continue;
            double dSq = p.getLocation().distanceSquared(loc);
            if (dSq < bestSq) {
                bestSq = dSq;
                best = p;
            }
        }
        return best;
    }

    private LivingEntity findNearestPrey(Location loc, double maxDist, java.util.function.Predicate<Entity> match) {
        double bestSq = maxDist * maxDist;
        LivingEntity best = null;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, maxDist, maxDist * 0.5, maxDist)) {
            if (!(e instanceof LivingEntity le) || le.isDead() || !match.test(e)) continue;
            double dSq = le.getLocation().distanceSquared(loc);
            if (dSq < bestSq) {
                bestSq = dSq;
                best = le;
            }
        }
        return best;
    }
}
