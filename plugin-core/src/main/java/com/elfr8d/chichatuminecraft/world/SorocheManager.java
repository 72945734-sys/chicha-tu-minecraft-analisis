package com.elfr8d.chichatuminecraft.world;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.combat.ConsumableListener;
import com.elfr8d.chichatuminecraft.forging.ForgeEffectMath;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Altitude sickness (Soroche / Extreme Cold) manager for ctm:la_rinconada (Spec 05 §2):
 *   - Safe zone: radius 20 around Campamento Base "Cúpula Blanca" (0, y, 0).
 *   - Outside safe zone without Mate de Coca or Relic T3 4p: +10% every 15s.
 *   - >= 50%: Slowness I + visual frost (setFreezeTicks).
 *   - >= 100%: Mining Fatigue I + 1 HP freeze damage every 5s.
 *   - Spawns SNOWFLAKE boundary particles at the 4 cardinal exits of Cúpula Blanca.
 */
public final class SorocheManager {

    private final ChichaTuMinecraftCore plugin;
    private final ArmorSetManager armorSets;
    private final ConsumableListener consumables;
    private final Map<UUID, Double> sorochePct = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> dmgTickCounter = new ConcurrentHashMap<>();
    private BukkitTask task;
    private int boundaryTick = 0;

    public SorocheManager(ChichaTuMinecraftCore plugin, ArmorSetManager armorSets, ConsumableListener consumables) {
        this.plugin = plugin;
        this.armorSets = armorSets;
        this.consumables = consumables;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public double getSorocheRatio(UUID uuid) {
        return Math.max(0.0, Math.min(1.0, sorochePct.getOrDefault(uuid, 0.0) / 100.0));
    }

    public double getSorochePercent(UUID uuid) {
        return sorochePct.getOrDefault(uuid, 0.0);
    }

    public boolean isInSafeCamp(Location loc) {
        if (loc == null || !plugin.isRinconada(loc.getWorld())) return false;
        double cx = plugin.getConfig().getDouble("rinconada.camp_x", 0.0);
        double cz = plugin.getConfig().getDouble("rinconada.camp_z", 0.0);
        double radius = plugin.getConfig().getDouble("rinconada.safe_radius", 20.0);
        double dx = loc.getX() - cx;
        double dz = loc.getZ() - cz;
        return (dx * dx + dz * dz) <= (radius * radius);
    }

    public void clearPlayer(UUID uuid) {
        sorochePct.remove(uuid);
        dmgTickCounter.remove(uuid);
    }

    private void tick() {
        double incPerSec = plugin.getConfig().getDouble("rinconada.soroche_increment", 10.0)
            / Math.max(1.0, plugin.getConfig().getDouble("rinconada.soroche_tick_seconds", 15.0));

        // Subtle SNOWFLAKE particles at the 4 exits of Cúpula Blanca every 2s
        boundaryTick++;
        if (boundaryTick % 2 == 0) {
            spawnDomeExitParticles();
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (!plugin.isRinconada(p.getWorld())) {
                sorochePct.remove(id);
                dmgTickCounter.remove(id);
                continue;
            }

            boolean protectedFromCold = isInSafeCamp(p.getLocation())
                || consumables.hasActiveBuff(id, ConsumableListener.BuffType.MATE_DE_COCA)
                || armorSets.hasRelicSorocheImmunity(p);

            double cur = sorochePct.getOrDefault(id, 0.0);
            if (protectedFromCold) {
                cur = Math.max(0.0, cur - 5.0);
                sorochePct.put(id, cur);
                dmgTickCounter.remove(id);
                continue;
            }

            double alientoReduction = (plugin.forgeEffects() != null)
                ? plugin.forgeEffects().getAlientoAndinoReduction(id)
                : 0.0;
            double effectiveInc = ForgeEffectMath.applyAlientoAndinoReduction(incPerSec, alientoReduction);
            cur = Math.min(100.0, cur + effectiveInc);
            sorochePct.put(id, cur);

            if (cur >= 50.0) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, true, false));
                int freezeTicks = (int) Math.round(ForgeEffectMath.applyAlientoAndinoReduction(90.0, alientoReduction));
                if (freezeTicks > 0) {
                    p.setFreezeTicks(Math.min(p.getMaxFreezeTicks(), Math.max(p.getFreezeTicks(), freezeTicks)));
                }
            }
            if (cur >= 100.0) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 40, 0, true, false));
                int sec = dmgTickCounter.merge(id, 1, Integer::sum);
                if (sec % 5 == 0) {
                    double freezeDmg = ForgeEffectMath.applyAlientoAndinoReduction(1.0, alientoReduction);
                    if (freezeDmg > 0.0) {
                        p.damage(freezeDmg);
                    }
                    p.sendActionBar(TextUtil.mm("<#F87171>❄ ¡Soroche extremo (100%)! Bebe <#4ADE80>Mate de Coca <#F87171>o vuelve a la Cúpula Blanca."));
                }
            }
        }
    }

    private void spawnDomeExitParticles() {
        World r = plugin.getRinconadaWorld();
        if (r == null || r.getPlayers().isEmpty()) return;
        double cx = plugin.getConfig().getDouble("rinconada.camp_x", 0.0);
        double cy = plugin.getConfig().getDouble("rinconada.camp_y", 100.0) + 1.5;
        double cz = plugin.getConfig().getDouble("rinconada.camp_z", 0.0);
        double rad = plugin.getConfig().getDouble("rinconada.safe_radius", 20.0);

        double[][] exits = {
            {cx + rad, cy, cz},
            {cx - rad, cy, cz},
            {cx, cy, cz + rad},
            {cx, cy, cz - rad}
        };
        for (double[] pt : exits) {
            Location loc = new Location(r, pt[0], pt[1], pt[2]);
            if (r.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                r.spawnParticle(Particle.SNOWFLAKE, loc, 6, 0.5, 1.0, 0.5, 0.01);
            }
        }
    }
}
