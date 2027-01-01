package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.boss.BetterModelBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Handles Expansion Custom Mobs:
 *  1. Esqueletos "Chamos" (5% spawn chance, 100% visual: ctm:fierro pistol + orange Rappi backpack via BetterModel).
 *  2. Cuyes (6 realistic coat variants + Golden Dandelion 26.1+ age-lock on babies, drops ctm:cuy_crudo/chactado).
 *  3. Gallinazos (visual replacement of vanilla Phantom via BetterModel 'gallinazo', sightTrace=false).
 */
public final class ExpansionMobManager implements Listener {

    public static final List<String> CUY_VARIANTS = List.of(
        "cuy", "cuy_tricolor", "cuy_blanco", "cuy_negro", "cuy_crema", "cuy_manchado"
    );

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey chamoKey;
    private final NamespacedKey cuyKey;
    private final NamespacedKey cuyVariantKey;
    private final NamespacedKey gallinazoKey;

    public ExpansionMobManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.chamoKey = new NamespacedKey(plugin, "chamo_skeleton");
        this.cuyKey = new NamespacedKey(plugin, "cuy");
        this.cuyVariantKey = new NamespacedKey(plugin, "cuy_variant");
        this.gallinazoKey = new NamespacedKey(plugin, "gallinazo");
    }

    public boolean isGallinazo(Entity e) {
        return e != null && e.getPersistentDataContainer().has(gallinazoKey, PersistentDataType.BYTE);
    }

    public boolean isCuy(Entity e) {
        return e != null && e.getPersistentDataContainer().has(cuyKey, PersistentDataType.BYTE);
    }

    public String getCuyVariant(Entity e) {
        if (e == null) return "cuy";
        return normalizeCuyVariant(e.getPersistentDataContainer().get(cuyVariantKey, PersistentDataType.STRING));
    }

    public static boolean isCuyVariantId(String raw) {
        return raw != null && CUY_VARIANTS.contains(raw.toLowerCase(Locale.ROOT));
    }

    public static String normalizeCuyVariant(String raw) {
        if (raw != null && CUY_VARIANTS.contains(raw)) {
            return raw;
        }
        return "cuy";
    }

    /**
     * Weighted natural coat roll across the 6 Peruvian cuy variants.
     */
    public static String pickRandomCuyVariant(double roll) {
        double r = Math.max(0.0, Math.min(0.999999, roll));
        if (r < 0.25) return "cuy";          // Clásico alazán (25%)
        if (r < 0.45) return "cuy_tricolor"; // Tricolor (20%)
        if (r < 0.62) return "cuy_blanco";   // Blanco andino (17%)
        if (r < 0.76) return "cuy_negro";    // Negro azabache (14%)
        if (r < 0.89) return "cuy_crema";    // Crema dorado (13%)
        return "cuy_manchado";               // Manchado pinto (11%)
    }

    /**
     * Mendelian-inspired coat inheritance: 40% mother, 40% father, 20% random mutation.
     */
    public static String pickBredCuyVariant(String motherVariant, String fatherVariant, double inheritRoll, double mutationRoll) {
        double r = Math.max(0.0, Math.min(0.999999, inheritRoll));
        if (r < 0.40) return normalizeCuyVariant(motherVariant);
        if (r < 0.80) return normalizeCuyVariant(fatherVariant);
        return pickRandomCuyVariant(mutationRoll);
    }

    public boolean isChamoSkeleton(Entity e) {
        return e != null && e.getPersistentDataContainer().has(chamoKey, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();

        // 1. Esqueleto "Chamo" — 5% visual only (same vanilla bow/arrow mechanics)
        if (entity instanceof Skeleton sk && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) {
            double chance = plugin.getConfig().getDouble("mobs.chamo_skeleton_chance", 0.05);
            if (ThreadLocalRandom.current().nextDouble() < chance) {
                convertToChamoSkeleton(sk);
            }
            return;
        }

        // 2. Cuy — natural spawn in plains/mountains (15% of natural pigs)
        if (entity instanceof Pig pig && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) {
            if (ThreadLocalRandom.current().nextDouble() < 0.15) {
                convertToCuy(pig, !pig.isAdult());
            }
            return;
        }

        // 3. Gallinazo — visual replacement for all Phantoms (vanilla AI/drops preserved)
        if (entity instanceof Phantom phantom) {
            convertToGallinazo(phantom);
        }
    }

    public void convertToChamoSkeleton(Skeleton sk) {
        sk.getPersistentDataContainer().set(chamoKey, PersistentDataType.BYTE, (byte) 1);
        sk.customName(TextUtil.mm("<#FB923C>Esqueleto Chamo"));
        sk.setCustomNameVisible(false);
        if (sk.getEquipment() != null) {
            sk.getEquipment().setItemInMainHand(ItemUtil.buildItem("ctm:fierro", 1));
            sk.getEquipment().setItemInMainHandDropChance(0.05f);
        }
        BetterModelBridge.attachModel(sk, "chamo_skeleton", false, false, 0, 1.0, plugin.getLogger());
    }

    public Pig spawnCuy(Location loc, String variant) {
        if (loc == null || loc.getWorld() == null) return null;
        String normalized = normalizeCuyVariant(variant == null ? null : variant.toLowerCase(Locale.ROOT));
        return loc.getWorld().spawn(loc, Pig.class, CreatureSpawnEvent.SpawnReason.CUSTOM, pig -> {
            pig.setAdult();
            convertToCuy(pig, false, normalized);
        });
    }

    public Skeleton spawnChamoSkeleton(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().spawn(loc, Skeleton.class, CreatureSpawnEvent.SpawnReason.CUSTOM, this::convertToChamoSkeleton);
    }

    public Phantom spawnGallinazo(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return loc.getWorld().spawn(loc, Phantom.class, CreatureSpawnEvent.SpawnReason.CUSTOM, this::convertToGallinazo);
    }

    public void convertToGallinazo(Phantom phantom) {
        phantom.getPersistentDataContainer().set(gallinazoKey, PersistentDataType.BYTE, (byte) 1);
        phantom.customName(TextUtil.mm("<#94A3B8>Gallinazo"));
        phantom.setCustomNameVisible(false);
        BetterModelBridge.attachModel(phantom, "gallinazo", true, false, 0, 1.0, plugin.getLogger());
    }

    public void convertToCuy(Pig pig, boolean baby) {
        String variant = pickRandomCuyVariant(ThreadLocalRandom.current().nextDouble());
        convertToCuy(pig, baby, variant);
    }

    public void convertToCuy(Pig pig, boolean baby, String variant) {
        String normalized = normalizeCuyVariant(variant);
        pig.getPersistentDataContainer().set(cuyKey, PersistentDataType.BYTE, (byte) 1);
        pig.getPersistentDataContainer().set(cuyVariantKey, PersistentDataType.STRING, normalized);
        pig.customName(TextUtil.mm("<#FACC15>Cuy"));
        pig.setCustomNameVisible(false);
        if (baby) {
            pig.setBaby();
        }
        AttributeInstance scale = pig.getAttribute(Attribute.SCALE);
        if (scale != null) {
            scale.setBaseValue(baby ? 0.28 : 0.48);
        }
        BetterModelBridge.attachModel(pig, normalized, false, false, 0, baby ? 0.28 : 0.48, plugin.getLogger());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCuyBreed(EntityBreedEvent event) {
        if (isCuy(event.getMother()) || isCuy(event.getFather())) {
            if (event.getEntity() instanceof Pig babyPig) {
                String momVar = getCuyVariant(event.getMother());
                String dadVar = getCuyVariant(event.getFather());
                String childVar = pickBredCuyVariant(
                    momVar, dadVar,
                    ThreadLocalRandom.current().nextDouble(),
                    ThreadLocalRandom.current().nextDouble()
                );
                convertToCuy(babyPig, true, childVar);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (!(entity instanceof LivingEntity le)) continue;
            if (BetterModelBridge.hasActiveModel(le)) continue;
            if (entity instanceof Pig pig && isCuy(pig)) {
                String variant = getCuyVariant(pig);
                double scale = pig.isAdult() ? 0.48 : 0.28;
                BetterModelBridge.attachModel(pig, variant, false, false, 0, scale, plugin.getLogger());
            } else if (entity instanceof Skeleton sk && isChamoSkeleton(sk)) {
                BetterModelBridge.attachModel(sk, "chamo_skeleton", false, false, 0, 1.0, plugin.getLogger());
            } else if (entity instanceof Phantom phantom) {
                convertToGallinazo(phantom);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractCuyBaby(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Pig pig) || !isCuy(pig)) return;

        Player p = event.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        Material goldenDandelion = Material.matchMaterial("GOLDEN_DANDELION");
        if (goldenDandelion != null && hand.getType() == goldenDandelion) {
            if (!pig.isAdult()) {
                event.setCancelled(true);
                if (pig.getAgeLock()) {
                    p.sendActionBar(TextUtil.mm("<#FACC15>🌼 Este cuy bebé ya está congelado en su tamaño."));
                    return;
                }
                pig.setAgeLock(true);
                if (p.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                    hand.setAmount(hand.getAmount() - 1);
                }
                pig.getWorld().spawnParticle(Particle.HEART, pig.getLocation().add(0, 0.5, 0), 8, 0.3, 0.3, 0.3, 0.02);
                p.playSound(pig.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
                p.sendActionBar(TextUtil.mm("<#4ADE80>🌼 ¡Cuy bebé congelado! No crecerá nunca."));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCuyDeath(EntityDeathEvent event) {
        if (!isCuy(event.getEntity())) return;
        event.getDrops().removeIf(it -> it.getType() == Material.PORKCHOP || it.getType() == Material.COOKED_PORKCHOP);
        boolean cooked = event.getEntity().getFireTicks() > 0;
        event.getDrops().add(ItemUtil.buildItem(cooked ? "ctm:cuy_chactado" : "ctm:cuy_crudo", 1));
    }
}
