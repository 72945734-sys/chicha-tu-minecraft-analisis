package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

/**
 * Server signature humor events (Spec 04 §3.2):
 *   1. PvP kill message: "<jugador_x> fue detonado por <jugador_y>" (Vanilla sound only).
 *   2. Charged Creeper explosion plays custom 3D sound ctm:entity.charged_creeper.explode (volume 2.0).
 */
public final class HumorEventsListener implements Listener {

    @EventHandler(priority = EventPriority.HIGH)
    public void onPvpDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            event.deathMessage(TextUtil.mm(
                "<red>💥 <yellow>" + victim.getName()
                + " <gray>fue <red><bold>detonado</bold> <gray>por <gold>" + killer.getName()
            ));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChargedCreeperExplode(EntityExplodeEvent event) {
        if (event.getEntity() instanceof Creeper creeper && creeper.isPowered()) {
            creeper.getWorld().playSound(
                creeper.getLocation(),
                "ctm:entity.charged_creeper.explode",
                SoundCategory.HOSTILE,
                2.0f,
                1.0f
            );
        }
    }
}
