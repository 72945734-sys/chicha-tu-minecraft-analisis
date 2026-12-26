package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.boss.BetterModelBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Llama;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Purchasable Mounts System (Rank 3+, summoned & dismissed via the Celular App):
 *  - Uses a non-client-controlled Llama base (setAware(false), physics active) driven 100% by Paper 26.3
 *    Player.getCurrentInput() (WASD + Space) so BetterModel 3.8.0 entity hiding never freezes movement.
 *  - llama: Llama de Guerra (25,000 S/) — fast mountain mount with 1.2 step height & high jump
 *  - condor: Cóndor Andino (45,000 S/) — full flight & glide (Space to ascend, WASD to fly where looking)
 */
public final class MountManager implements Listener {

    public record MountDef(String id, String displayName, double priceSoles, int minRank, double groundSpeed, double airSpeed, double jumpVel, boolean fly, String modelName) {}

    public static final Map<String, MountDef> MOUNTS = Map.of(
        "llama", new MountDef("llama", "Llama de Guerra", 25000.0, 3, 0.42, 0.36, 0.68, false, "montura_llama"),
        "condor", new MountDef("condor", "Cóndor Andino", 45000.0, 3, 0.38, 0.60, 0.44, true, "montura_condor")
    );

    private record ActiveMount(UUID entityUuid, String mountId) {}

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey mountOwnerKey;
    private final Map<UUID, ActiveMount> activeMountByPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastAnimByPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCombatMs = new ConcurrentHashMap<>();
    private BukkitTask controlTask;
    private long tickCounter = 0;

    public MountManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.mountOwnerKey = new NamespacedKey(plugin, "ctm_mount_owner");
    }

    public MountDef getMount(String mountId) {
        MountDef base = MOUNTS.get(mountId);
        if (base == null) return null;
        var eco = plugin.economyConfig();
        return new MountDef(
            base.id(), base.displayName(),
            eco.mountPrice(mountId, base.priceSoles()),
            eco.mountMinRank(mountId, base.minRank()),
            base.groundSpeed(), base.airSpeed(), base.jumpVel(), base.fly(), base.modelName()
        );
    }

    public void start() {
        controlTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickMountControls, 1L, 1L);
    }

    private void tickMountControls() {
        tickCounter++;
        for (var entry : activeMountByPlayer.entrySet()) {
            ActiveMount active = entry.getValue();
            MountDef def = getMount(active.mountId());
            if (def == null) continue;

            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || !p.isOnline()) continue;
            Entity vehicle = p.getVehicle();
            if (vehicle == null || !vehicle.getUniqueId().equals(active.entityUuid())) continue;

            Input input = p.getCurrentInput();
            Vector vel = vehicle.getVelocity();
            Vector look = p.getLocation().getDirection();
            Vector forward = look.clone().setY(0);
            if (forward.lengthSquared() > 0.0001) {
                forward.normalize();
            }
            // Right vector perpendicular to forward on XZ plane
            Vector right = new Vector(-forward.getZ(), 0, forward.getX());

            double moveF = (input.isForward() ? 1.0 : 0.0) - (input.isBackward() ? 1.0 : 0.0);
            double moveS = (input.isRight() ? 1.0 : 0.0) - (input.isLeft() ? 1.0 : 0.0);

            Vector wish = new Vector(0, 0, 0);
            if (moveF != 0.0) wish.add(forward.clone().multiply(moveF));
            if (moveS != 0.0) wish.add(right.clone().multiply(moveS * 0.75));
            if (wish.lengthSquared() > 1.0) wish.normalize();

            boolean onGround = vehicle.isOnGround();
            double speed = onGround ? def.groundSpeed() : def.airSpeed();

            double vx = wish.lengthSquared() > 0.001 ? wish.getX() * speed : vel.getX() * 0.72;
            double vz = wish.lengthSquared() > 0.001 ? wish.getZ() * speed : vel.getZ() * 0.72;
            double vy = vel.getY();

            if (def.fly()) {
                if (input.isJump()) {
                    vy = def.jumpVel(); // Flap upward
                    if (tickCounter % 12 == 0) {
                        vehicle.getWorld().playSound(vehicle.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.55f, 1.35f);
                        vehicle.getWorld().spawnParticle(Particle.CLOUD, vehicle.getLocation().add(0, 0.4, 0), 5, 0.6, 0.1, 0.6, 0.03);
                    }
                } else if (!onGround) {
                    if (moveF > 0) {
                        vy = Math.max(-0.20, Math.min(0.38, look.getY() * 0.45));
                    } else {
                        vy = Math.max(vy, -0.07); // Smooth glide
                    }
                }
            } else {
                // Ground mount (Llama de Guerra): jump when on ground
                if (input.isJump() && onGround) {
                    vy = def.jumpVel();
                }
            }

            vehicle.setVelocity(new Vector(vx, vy, vz));
            vehicle.setFallDistance(0f);
            vehicle.setRotation(p.getLocation().getYaw(), 0f);

            double horizSpeedSq = vx * vx + vz * vz;
            String nextAnim = selectMountAnimation(def.fly(), onGround, input.isJump(), horizSpeedSq, vy);
            if (vehicle instanceof LivingEntity le) {
                String prevAnim = lastAnimByPlayer.put(entry.getKey(), nextAnim);
                if (!nextAnim.equals(prevAnim) || ("flap".equals(nextAnim) && tickCounter % 14 == 0)) {
                    BetterModelBridge.playAnimation(le, nextAnim);
                }
            }
            if (def.fly()) {
                if (!onGround && "glide".equals(nextAnim) && tickCounter % 8 == 0) {
                    vehicle.getWorld().spawnParticle(Particle.CLOUD, vehicle.getLocation().add(0, 0.3, 0), 2, 0.8, 0.1, 0.8, 0.01);
                }
            } else if ("walk".equals(nextAnim) && onGround && tickCounter % 6 == 0) {
                vehicle.getWorld().spawnParticle(Particle.CLOUD, vehicle.getLocation().add(0, 0.1, 0), 1, 0.25, 0.05, 0.25, 0.01);
            }
        }
    }

    /**
     * Pure static animation selector for unit-testing mount state transitions.
     */
    public static String selectMountAnimation(boolean fly, boolean onGround, boolean jumping, double horizSpeedSq, double velY) {
        if (fly) {
            if (jumping) return "flap";
            if (!onGround) return "glide";
            if (horizSpeedSq > 0.002) return "walk";
            return "idle";
        }
        if (!onGround && (jumping || velY > 0.12)) return "jump";
        if (horizSpeedSq > 0.002) return "walk";
        return "idle";
    }

    public Set<String> getOwnedMounts(UUID uuid) {
        Set<String> set = new HashSet<>();
        plugin.db().getKv("mounts_" + uuid).ifPresent(raw -> {
            if (!raw.isBlank()) {
                set.addAll(Arrays.asList(raw.split(",")));
            }
        });
        return set;
    }

    public boolean ownsMount(UUID uuid, String mountId) {
        return getOwnedMounts(uuid).contains(mountId);
    }

    public boolean buyMount(Player p, String mountId) {
        MountDef def = getMount(mountId);
        if (def == null) return false;
        int rank = plugin.db().getPlayerProfile(p.getUniqueId()).rankLevel();
        if (rank < def.minRank() && !p.hasPermission("ctm.admin")) {
            p.sendMessage(TextUtil.msg("<#F87171>Requiere <#FACC15>Rango " + def.minRank() + " <#F87171>para comprar " + def.displayName() + "."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (ownsMount(p.getUniqueId(), mountId)) {
            p.sendMessage(TextUtil.msg("<#FACC15>Ya posees la montura <#4ADE80>" + def.displayName() + "<#FACC15>. Invócala desde tu Celular."));
            return false;
        }
        if (!plugin.eco().has(p, def.priceSoles())) {
            double missing = def.priceSoles() - plugin.eco().getBalance(p);
            p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing) + " <#F87171>para comprar " + def.displayName() + "."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().withdraw(p, def.priceSoles())) return false;

        Set<String> owned = getOwnedMounts(p.getUniqueId());
        owned.add(mountId);
        plugin.db().setKv("mounts_" + p.getUniqueId(), String.join(",", owned));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ ¡Montura comprada! <#FACC15>" + def.displayName()
            + " <#CBD5E1>ya está disponible en la app <#38BDF8>Monturas <#CBD5E1>de tu Celular (/cel)."));
        return true;
    }

    public void summonOrDismiss(Player p, String mountId) {
        MountDef def = getMount(mountId);
        if (def == null) return;
        if (!ownsMount(p.getUniqueId(), mountId)) {
            p.sendMessage(TextUtil.msg("<#F87171>No posees esta montura. Cómprala en <#FACC15>/cel monturas <#94A3B8>(Rango 3+)."));
            return;
        }
        if (dismissActiveMount(p.getUniqueId())) {
            p.sendMessage(TextUtil.msg("<#94A3B8>Montura guardada en tu Celular."));
            return;
        }
        long now = System.currentTimeMillis();
        if (now < lastCombatMs.getOrDefault(p.getUniqueId(), 0L) + 10_000L) {
            p.sendMessage(TextUtil.msg("<#F87171>No puedes invocar monturas en combate."));
            return;
        }

        Llama mount = p.getWorld().spawn(p.getLocation(), Llama.class, l -> {
            l.setTamed(true);
            l.setOwner(p);
            l.setAdult();
            l.setAware(false); // Disables autonomous wandering while keeping full physics + setVelocity
            l.setSilent(true);
            l.setInvulnerable(true);
            l.customName(TextUtil.mm("<#FACC15>" + def.displayName() + " <#94A3B8>(" + p.getName() + ")"));
            l.getPersistentDataContainer().set(mountOwnerKey, PersistentDataType.STRING, p.getUniqueId().toString());
            if (l.getAttribute(Attribute.STEP_HEIGHT) != null) {
                l.getAttribute(Attribute.STEP_HEIGHT).setBaseValue(1.25);
            }
            if (def.fly()) {
                l.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, Integer.MAX_VALUE, 0, true, false, false));
            }
        });

        BetterModelBridge.attachModel(mount, def.modelName(), def.fly(), false, 0, 1.0, plugin.getLogger());
        activeMountByPlayer.put(p.getUniqueId(), new ActiveMount(mount.getUniqueId(), mountId));
        lastAnimByPlayer.put(p.getUniqueId(), "idle");
        BetterModelBridge.playAnimation(mount, "idle");
        mount.addPassenger(p);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.5, 0.3, 0.5, 0.05);
        p.playSound(p.getLocation(), Sound.ENTITY_HORSE_SADDLE, 0.9f, 1.1f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Invocaste a tu <#FACC15>" + def.displayName() + "<#4ADE80>. Al bajar se guarda automáticamente."));
        if (def.fly()) {
            p.sendMessage(TextUtil.msg("<#38BDF8>🦅 Controles Cóndor: <#FACC15>[W/A/S/D] <#CBD5E1>volar · <#FACC15>[ESPACIO] <#CBD5E1>subir · <#FACC15>[SHIFT] <#CBD5E1>bajar."));
        } else {
            p.sendMessage(TextUtil.msg("<#FACC15>🦙 Controles Llama: <#FACC15>[W/A/S/D] <#CBD5E1>moverte · <#FACC15>[ESPACIO] <#CBD5E1>saltar · <#FACC15>[SHIFT] <#CBD5E1>bajar."));
        }
    }

    public boolean dismissActiveMount(UUID playerUuid) {
        lastAnimByPlayer.remove(playerUuid);
        ActiveMount active = activeMountByPlayer.remove(playerUuid);
        if (active == null) return false;
        Entity e = Bukkit.getEntity(active.entityUuid());
        if (e != null && e.isValid()) {
            if (e instanceof LivingEntity le) {
                BetterModelBridge.closeModel(le);
            }
            e.remove();
            return true;
        }
        return false;
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player p) {
            ActiveMount active = activeMountByPlayer.get(p.getUniqueId());
            if (active != null && active.entityUuid().equals(event.getDismounted().getUniqueId())) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> dismissActiveMount(p.getUniqueId()), 2L);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        dismissActiveMount(event.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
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

    public void stop() {
        if (controlTask != null) {
            controlTask.cancel();
            controlTask = null;
        }
        for (UUID playerUuid : Set.copyOf(activeMountByPlayer.keySet())) {
            dismissActiveMount(playerUuid);
        }
    }
}
