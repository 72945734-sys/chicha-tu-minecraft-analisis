package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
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
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Handles Expansion Custom Mobs:
 *  1. Esqueletos "Chamos" (5% spawn chance, 100% visual: ctm:fierro pistol + orange Rappi backpack via BetterModel).
 *  2. Cuyes (adult & baby scaled Pig + BetterModel 'cuy', Golden Dandelion 26.1+ age-lock on babies, drops ctm:cuy_crudo/chactado).
 */
public final class ExpansionMobManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey chamoKey;
    private final NamespacedKey cuyKey;

    public ExpansionMobManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.chamoKey = new NamespacedKey(plugin, "chamo_skeleton");
        this.cuyKey = new NamespacedKey(plugin, "cuy");
    }

    public boolean isCuy(Entity e) {
        return e != null && e.getPersistentDataContainer().has(cuyKey, PersistentDataType.BYTE);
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
                sk.getPersistentDataContainer().set(chamoKey, PersistentDataType.BYTE, (byte) 1);
                sk.customName(TextUtil.mm("<#FB923C>Esqueleto Chamo"));
                sk.setCustomNameVisible(false);
                if (sk.getEquipment() != null) {
                    sk.getEquipment().setItemInMainHand(ItemUtil.buildItem("ctm:fierro", 1));
                    sk.getEquipment().setItemInMainHandDropChance(0.05f);
                }
                applyBetterModelSafe(sk, "chamo_skeleton");
            }
            return;
        }

        // 2. Cuy — natural spawn in plains/mountains (15% of natural pigs)
        if (entity instanceof Pig pig && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) {
            if (ThreadLocalRandom.current().nextDouble() < 0.15) {
                convertToCuy(pig, !pig.isAdult());
            }
        }
    }

    public void convertToCuy(Pig pig, boolean baby) {
        pig.getPersistentDataContainer().set(cuyKey, PersistentDataType.BYTE, (byte) 1);
        pig.customName(TextUtil.mm("<#FACC15>Cuy"));
        pig.setCustomNameVisible(false);
        if (baby) {
            pig.setBaby();
        }
        AttributeInstance scale = pig.getAttribute(Attribute.SCALE);
        if (scale != null) {
            scale.setBaseValue(baby ? 0.28 : 0.48);
        }
        applyBetterModelSafe(pig, "cuy");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCuyBreed(EntityBreedEvent event) {
        if (isCuy(event.getMother()) || isCuy(event.getFather())) {
            if (event.getEntity() instanceof Pig babyPig) {
                convertToCuy(babyPig, true);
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

    private void applyBetterModelSafe(Entity entity, String modelName) {
        if (!Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            var opt = BetterModel.model(modelName);
            if (opt.isPresent()) {
                opt.get().create(BukkitAdapter.adapt(entity));
            } else {
                plugin.getLogger().warning("[BetterModel] Modelo no encontrado: '" + modelName + "' (ejecuta /bettermodel reload)");
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("[BetterModel] Error vinculando '" + modelName + "': " + t.getMessage());
        }
    }
}
