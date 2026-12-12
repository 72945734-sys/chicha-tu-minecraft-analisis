package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles the 4 Peruvian consumables (Spec 01) + special item right-click actions
 * (ctm:guia_del_servidor -> /glosario, ctm:pase_minero -> activate daily pass).
 */
public final class ConsumableListener implements Listener {

    public enum BuffType {
        MATE_DE_COCA("Mate de Coca", 600_000L, 30_000L),
        INCA_KOLA("Inca Kola", 45_000L, 45_000L),
        CEVICHE("Ceviche", 90_000L, 120_000L),
        CAUSA_LIMENA("Causa Limeña", 60_000L, 120_000L);

        public final String displayName;
        public final long buffDurationMs;
        public final long cooldownMs;

        BuffType(String displayName, long buffDurationMs, long cooldownMs) {
            this.displayName = displayName;
            this.buffDurationMs = buffDurationMs;
            this.cooldownMs = cooldownMs;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final ManaManager manaManager;
    private final Map<UUID, Map<BuffType, Long>> buffExpiry = new ConcurrentHashMap<>();
    private final Map<UUID, Map<BuffType, Long>> cooldownExpiry = new ConcurrentHashMap<>();
    private BukkitTask expiryTask;

    public ConsumableListener(ChichaTuMinecraftCore plugin, ManaManager manaManager) {
        this.plugin = plugin;
        this.manaManager = manaManager;
    }

    public void start() {
        expiryTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (var entry : buffExpiry.entrySet()) {
                UUID uuid = entry.getKey();
                Player p = Bukkit.getPlayer(uuid);
                Map<BuffType, Long> map = entry.getValue();
                for (BuffType type : BuffType.values()) {
                    Long exp = map.get(type);
                    if (exp != null && exp <= now) {
                        map.remove(type);
                        if (p != null && p.isOnline()) {
                            p.playSound(p.getLocation(), "ctm:consumable.buff_expira", SoundCategory.PLAYERS, 0.8f, 1.0f);
                            p.sendActionBar(TextUtil.mm("<#F87171>⏱ Expiró el efecto de <#FACC15>" + type.displayName));
                        }
                    }
                }
            }
        }, 20L, 20L);
    }

    public void stop() {
        if (expiryTask != null) {
            expiryTask.cancel();
            expiryTask = null;
        }
    }

    public boolean hasActiveBuff(UUID uuid, BuffType type) {
        Long exp = buffExpiry.getOrDefault(uuid, Map.of()).get(type);
        return exp != null && exp > System.currentTimeMillis();
    }

    public long getRemainingBuffSeconds(UUID uuid, BuffType type) {
        Long exp = buffExpiry.getOrDefault(uuid, Map.of()).get(type);
        if (exp == null) return 0L;
        long rem = exp - System.currentTimeMillis();
        return rem > 0 ? (rem + 999) / 1000 : 0L;
    }

    public void clearPlayer(UUID uuid) {
        buffExpiry.remove(uuid);
        cooldownExpiry.remove(uuid);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        ItemStack item = event.getItem();
        String id = ItemUtil.getCustomId(item);
        if (id == null) return;

        BuffType type = switch (id) {
            case "ctm:mate_de_coca" -> BuffType.MATE_DE_COCA;
            case "ctm:inca_kola" -> BuffType.INCA_KOLA;
            case "ctm:ceviche" -> BuffType.CEVICHE;
            case "ctm:causa_limena" -> BuffType.CAUSA_LIMENA;
            default -> null;
        };
        if (type == null) return;

        Player p = event.getPlayer();
        long now = System.currentTimeMillis();
        Map<BuffType, Long> cds = cooldownExpiry.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(BuffType.class));
        long cdUntil = cds.getOrDefault(type, 0L);
        if (cdUntil > now) {
            event.setCancelled(true);
            long remSec = (cdUntil - now + 999) / 1000;
            p.sendActionBar(TextUtil.mm("<#F87171>⏳ " + type.displayName + " en enfriamiento: <#FACC15>" + remSec + "s"));
            return;
        }

        cds.put(type, now + type.cooldownMs);
        buffExpiry.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(BuffType.class))
            .put(type, now + type.buffDurationMs);

        switch (type) {
            case MATE_DE_COCA -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 30 * 20, 0, true, true));
                manaManager.addMana(p.getUniqueId(), 15.0);
                p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1.1, 0), 14, 0.4, 0.4, 0.4);
                p.sendActionBar(TextUtil.mm("<#4ADE80>🍃 Mate de Coca activo: Inmunidad al Soroche (10m) · +15 Maná"));
            }
            case INCA_KOLA -> {
                manaManager.addMana(p.getUniqueId(), 45.0);
                p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 45 * 20, 0, true, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 20, 0, true, true));
                p.getWorld().spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1.1, 0), 18, 0.4, 0.5, 0.4);
                p.sendActionBar(TextUtil.mm("<#FACC15>✨ ¡Inca Kola! +45 Maná · Prisa I (45s) · Velocidad I (20s)"));
            }
            case CEVICHE -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 90 * 20, 0, true, true));
                p.getWorld().spawnParticle(Particle.FLAME, p.getLocation().add(0, 1.0, 0), 16, 0.4, 0.3, 0.4, 0.02);
                p.sendActionBar(TextUtil.mm("<#FACC15>🌶 Ceviche bravo: Fuerza I + 10% daño PvE a Jefes (90s)"));
            }
            case CAUSA_LIMENA -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60 * 20, 0, true, true));
                p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 45 * 20, 0, true, true));
                p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1.0, 0), 14, 0.4, 0.4, 0.4, 0.02);
                p.sendActionBar(TextUtil.mm("<#FACC15>🛡 Causa Limeña: Resistencia I (60s) · Absorción +2 ♥ (45s)"));
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onSpecialItemRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;
        ItemStack item = event.getItem();
        if (item == null) return;
        String id = ItemUtil.getCustomId(item);
        if (id == null) return;

        if ("ctm:celular".equals(id)) {
            event.setCancelled(true);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
            if (plugin.phoneGui() != null) {
                plugin.phoneGui().openPhoneHome(p);
            }
        } else if ("ctm:guia_del_servidor".equals(id)) {
            event.setCancelled(true);
            p.performCommand("glosario");
        } else if ("ctm:pase_minero".equals(id)) {
            event.setCancelled(true);
            String today = plugin.currentDayKey();
            var profile = plugin.db().getPlayerProfile(p.getUniqueId());
            if (today.equals(profile.miningPassDay())) {
                p.sendMessage(TextUtil.msg("Ya tienes el <#38BDF8>Pase Minero <#CBD5E1>activo hoy. Usa <#FACC15>/boss <#CBD5E1>para viajar a La Rinconada."));
                return;
            }
            item.setAmount(item.getAmount() - 1);
            plugin.db().updatePlayerColumn(p.getUniqueId(), "mining_pass_day", today);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Pase Minero activado hasta las 6:00 AM PET. Usa <#FACC15>/boss <#4ADE80>para viajar a La Rinconada."));
        } else if ("ctm:penicilina".equals(id)) {
            event.setCancelled(true);
            if (plugin.cucardas() != null && plugin.cucardas().cureVenereal(p)) {
                item.setAmount(item.getAmount() - 1);
            } else {
                p.sendMessage(TextUtil.msg("<#94A3B8>No tienes ninguna Enfermedad Venérea activa."));
            }
        }
    }
}
