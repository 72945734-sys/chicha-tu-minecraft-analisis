package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Clandestine Professions Manager:
 *  - CHORO (unlock: 3 base jobs >= Lv 3):
 *      Shift + Right-Click behind another player (outside safe zones / non-allies) to pickpocket Soles only.
 *      Global random cooldown 15-20 min with live countdown. Fail -> alert victim + 15s Glowing.
 *  - ASESINO / SICARIO (unlock: Choro >= Lv 2):
 *      Toggleable mode with 1h playable cooldown (counts online time only) on activate/deactivate.
 *      Auto-deactivates after killing any player (entering 1h playable cooldown).
 *      /bounty <player> <amount>: only target kill counts for Assassin progression;
 *      2h online target warning, 5h online expiration (timer pauses while target is offline).
 */
public final class ClandestineJobManager implements Listener {

    public static final long ASSASSIN_TOGGLE_COOLDOWN_SEC = 3600L; // 1h playable
    public static final long CHORO_TOGGLE_COOLDOWN_SEC = 3600L;    // 1h playable
    public static final long BOUNTY_WARN_SEC = 7200L;              // 2h online
    public static final long BOUNTY_EXPIRE_SEC = 18000L;           // 5h online
    public static final double MIN_BOUNTY_SOLES = 2000.0;

    public static final class BountyContract {
        public final UUID targetUuid;
        public final String targetName;
        public final UUID issuerUuid;
        public final double rewardSoles;
        public UUID acceptedByUuid;
        public long elapsedOnlineSec;
        public boolean warnedAt2h;

        public BountyContract(UUID targetUuid, String targetName, UUID issuerUuid, double rewardSoles) {
            this.targetUuid = targetUuid;
            this.targetName = targetName;
            this.issuerUuid = issuerUuid;
            this.rewardSoles = rewardSoles;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Long> choroCooldownUntilMs = new ConcurrentHashMap<>();
    private final Set<UUID> activeChoros = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> choroPlayableCdSec = new ConcurrentHashMap<>();
    private final Set<UUID> activeAssassins = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> assassinPlayableCdSec = new ConcurrentHashMap<>();
    private final Map<UUID, BountyContract> bountiesByTarget = new ConcurrentHashMap<>();
    private BukkitTask tickTask;

    public ClandestineJobManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        for (DatabaseManager.BountyRecord rec : plugin.db().getAllBounties()) {
            BountyContract bc = new BountyContract(rec.targetUuid(), rec.targetName(), rec.issuerUuid(), rec.rewardSoles());
            if (rec.acceptedByUuid() != null && !rec.acceptedByUuid().isBlank()) {
                try {
                    bc.acceptedByUuid = UUID.fromString(rec.acceptedByUuid());
                } catch (IllegalArgumentException ignored) {}
            }
            bc.elapsedOnlineSec = rec.elapsedOnlineSec();
            bc.warnedAt2h = rec.warned2h();
            bountiesByTarget.put(rec.targetUuid(), bc);
        }
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickOneSecond, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    public boolean isChoroActive(UUID uuid) {
        return activeChoros.contains(uuid);
    }

    public List<String> getActiveChoroNames() {
        List<String> names = new ArrayList<>();
        for (UUID id : activeChoros) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                names.add(p.getName());
            }
        }
        return names;
    }

    public int getActiveChoroCount() {
        int count = 0;
        for (UUID id : activeChoros) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) count++;
        }
        return count;
    }

    public long getChoroToggleCooldownRemainingSec(UUID uuid) {
        return Math.max(0L, choroPlayableCdSec.getOrDefault(uuid, 0L));
    }

    public boolean isAssassinActive(UUID uuid) {
        return activeAssassins.contains(uuid);
    }

    public List<String> getActiveAssassinNames() {
        List<String> names = new ArrayList<>();
        for (UUID id : activeAssassins) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                names.add(p.getName());
            }
        }
        return names;
    }

    public int getActiveAssassinCount() {
        int count = 0;
        for (UUID id : activeAssassins) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) count++;
        }
        return count;
    }

    public long getChoroCooldownRemainingSec(UUID uuid) {
        long rem = choroCooldownUntilMs.getOrDefault(uuid, 0L) - System.currentTimeMillis();
        return rem > 0 ? (rem + 999) / 1000 : 0L;
    }

    public long getAssassinCooldownRemainingSec(UUID uuid) {
        return Math.max(0L, assassinPlayableCdSec.getOrDefault(uuid, 0L));
    }

    private void tickOneSecond() {
        // 1. Decrement playable cooldowns only for online players + apply stealth passive
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            Long cCd = choroPlayableCdSec.get(id);
            if (cCd != null && cCd > 0) {
                long next = cCd - 1;
                if (next <= 0) {
                    choroPlayableCdSec.remove(id);
                    plugin.db().setKv("choro_cd_" + id, "0");
                } else {
                    choroPlayableCdSec.put(id, next);
                    if (next % 30 == 0) {
                        plugin.db().setKv("choro_cd_" + id, String.valueOf(next));
                    }
                }
            }
            Long cd = assassinPlayableCdSec.get(id);
            if (cd != null && cd > 0) {
                long next = cd - 1;
                if (next <= 0) {
                    assassinPlayableCdSec.remove(id);
                    plugin.db().setKv("assassin_cd_" + id, "0");
                } else {
                    assassinPlayableCdSec.put(id, next);
                    if (next % 30 == 0) {
                        plugin.db().setKv("assassin_cd_" + id, String.valueOf(next));
                    }
                }
            }
            if (activeAssassins.contains(id)) {
                long time = p.getWorld().getTime();
                boolean isNight = time >= 13000 && time <= 23000;
                if (p.isSneaking() || isNight) {
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0, true, false, false));
                }
            }
        }

        // 2. Tick active accepted bounties ONLY while target is online
        for (var it = bountiesByTarget.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            BountyContract bc = entry.getValue();
            if (bc.acceptedByUuid == null) continue;

            Player target = Bukkit.getPlayer(bc.targetUuid);
            if (target == null || !target.isOnline()) {
                continue; // Timer pauses while target is offline
            }

            bc.elapsedOnlineSec++;
            if (!bc.warnedAt2h && bc.elapsedOnlineSec >= BOUNTY_WARN_SEC) {
                bc.warnedAt2h = true;
                plugin.db().saveBounty(bc.targetUuid, bc.targetName, bc.issuerUuid, bc.acceptedByUuid,
                    bc.rewardSoles, bc.elapsedOnlineSec, bc.warnedAt2h);
                target.sendMessage(TextUtil.msg("<#F87171>⚠ ¡ALERTA! <#FACC15>Hay un Asesino activo tras tu cabeza por un contrato de recompensa."));
                target.playSound(target.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.4f);
            } else if (bc.elapsedOnlineSec % 30 == 0) {
                plugin.db().saveBounty(bc.targetUuid, bc.targetName, bc.issuerUuid, bc.acceptedByUuid,
                    bc.rewardSoles, bc.elapsedOnlineSec, bc.warnedAt2h);
            }
            if (bc.elapsedOnlineSec >= BOUNTY_EXPIRE_SEC) {
                it.remove();
                plugin.db().deleteBounty(bc.targetUuid);
                double refund = Math.round(bc.rewardSoles * plugin.economyConfig().bountyExpireRefundRatio() * 100.0) / 100.0;
                if (refund > 0.0) {
                    Player issuer = Bukkit.getPlayer(bc.issuerUuid);
                    if (issuer != null && issuer.isOnline()) {
                        plugin.eco().deposit(issuer, refund);
                        issuer.sendMessage(TextUtil.msg("<#FACC15>⏱ Tu contrato sobre <#F8FAFC>" + bc.targetName
                            + " <#FACC15>expiró tras 5h online. Reembolso del 90%: <#4ADE80>" + TextUtil.formatSoles(refund) + "<#FACC15>."));
                    } else {
                        plugin.db().addOfflinePayout(bc.issuerUuid, refund, "Reembolso 90% contrato expirado (" + bc.targetName + ")");
                    }
                }
                target.sendMessage(TextUtil.msg("<#4ADE80>✔ El contrato sobre tu cabeza ha expirado tras 5 horas."));
                Player assassin = Bukkit.getPlayer(bc.acceptedByUuid);
                if (assassin != null && assassin.isOnline()) {
                    assassin.sendMessage(TextUtil.msg("<#F87171>⏱ Tu contrato contra <#FACC15>" + bc.targetName + " <#F87171>expiró tras 5 horas."));
                }
            }
        }
    }

    @EventHandler
    public void onJoinLoadState(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.db().getKv("choro_cd_" + id).ifPresent(raw -> {
            try {
                long sec = Long.parseLong(raw);
                if (sec > 0) choroPlayableCdSec.put(id, sec);
            } catch (NumberFormatException ignored) {
            }
        });
        plugin.db().getKv("assassin_cd_" + id).ifPresent(raw -> {
            try {
                long sec = Long.parseLong(raw);
                if (sec > 0) assassinPlayableCdSec.put(id, sec);
            } catch (NumberFormatException ignored) {
            }
        });
    }

    // =========================================================================
    // CHORO — Pickpocket (Money only, Players only, 15-20 min random global CD)
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickpocket(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Player victim)) return;

        Player thief = event.getPlayer();
        if (!thief.isSneaking()) return;
        if (thief.getUniqueId().equals(victim.getUniqueId())) return;

        int choroLvl = plugin.jobs().getJobLevel(thief.getUniqueId(), "choro");
        if (choroLvl <= 0) return;

        // Check behind victim
        Vector victimLook = victim.getLocation().getDirection().setY(0).normalize();
        Vector toThief = thief.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0).normalize();
        if (victimLook.dot(toThief) > 0.15) {
            return; // Must be behind the victim
        }

        event.setCancelled(true);

        if (!activeChoros.contains(thief.getUniqueId())) {
            thief.sendActionBar(TextUtil.mm("<#FACC15>💰 Activa tu modo Choro (<#4ADE80>/choro<#FACC15> o en /jobs) para poder robar."));
            return;
        }

        if (plugin.wg().isPvpDenied(thief.getLocation()) || plugin.wg().isPvpDenied(victim.getLocation())) {
            thief.sendActionBar(TextUtil.mm("<#F87171>🛡 No puedes robar en zonas seguras."));
            return;
        }
        if (plugin.teams().areTeammates(thief, victim)) {
            thief.sendActionBar(TextUtil.mm("<#F87171>No puedes robar a un miembro de tu propio clan."));
            return;
        }

        long remSec = getChoroCooldownRemainingSec(thief.getUniqueId());
        if (remSec > 0) {
            thief.sendActionBar(TextUtil.mm("<#FACC15>⏳ Cooldown Choro: <#F87171>" + TextUtil.formatDuration(remSec)));
            return;
        }

        // Random global cooldown configured in economy.yml (default 15..20 min)
        var eco = plugin.economyConfig();
        long minCd = eco.choroCooldownMinSeconds();
        long maxCd = Math.max(minCd, eco.choroCooldownMaxSeconds());
        long nextCdSec = (minCd == maxCd) ? minCd : ThreadLocalRandom.current().nextLong(minCd, maxCd + 1L);
        choroCooldownUntilMs.put(thief.getUniqueId(), System.currentTimeMillis() + nextCdSec * 1000L);

        double successChance = Math.min(0.65, 0.35 + (choroLvl - 1) * 0.03);
        if (ThreadLocalRandom.current().nextDouble() < successChance) {
            double victimBal = plugin.eco().getBalance(victim);
            if (victimBal < 20.0) {
                thief.sendActionBar(TextUtil.mm("<#94A3B8>El bolsillo de " + victim.getName() + " estaba vacío..."));
                return;
            }
            double minPct = eco.choroMinStealPct();
            double maxPct = Math.max(minPct, eco.choroMaxStealPct());
            double pct = (minPct == maxPct) ? minPct : ThreadLocalRandom.current().nextDouble(minPct, maxPct);
            double minSoles = eco.choroMinStealSoles();
            double maxSoles = Math.max(minSoles, eco.choroMaxStealSoles());
            double stolen = Math.min(maxSoles, Math.max(minSoles, Math.round(victimBal * pct * 100.0) / 100.0));
            if (plugin.eco().withdraw(victim, stolen)) {
                plugin.eco().deposit(thief, stolen);
                incrementJobAction(thief.getUniqueId(), "choro", 1);
                thief.playSound(thief.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);
                thief.sendMessage(TextUtil.msg("<#4ADE80>💰 ¡Robo exitoso! <#CBD5E1>Bolseaste <#FACC15>" + TextUtil.formatSoles(stolen)
                    + " <#CBD5E1>a <#FACC15>" + victim.getName() + "<#CBD5E1>. Próximo robo en <#38BDF8>" + TextUtil.formatDuration(nextCdSec) + "<#CBD5E1>."));
                victim.sendMessage(TextUtil.msg("<#F87171>⚠ Sientes tu bolsillo más ligero... alguien te robó <#FACC15>" + TextUtil.formatSoles(stolen) + "<#F87171>."));
            }
        } else {
            thief.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 15 * 20, 0, true, false, true));
            thief.playSound(thief.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 0.8f);
            thief.sendMessage(TextUtil.msg("<#F87171>🚨 ¡Te atraparon intentando robar a <#FACC15>" + victim.getName()
                + "<#F87171>! Quedas marcado 15s. Cooldown: <#38BDF8>" + TextUtil.formatDuration(nextCdSec) + "<#F87171>."));
            victim.sendMessage(TextUtil.msg("<#F87171>🚨 ¡ALERTA! <#FACC15>" + thief.getName() + " <#F87171>intentó robarte por la espalda."));
            victim.playSound(victim.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 0.7f);
        }
    }

    // =========================================================================
    // ASESINO — Toggle, Backstab, Auto-deactivate & /bounty
    // =========================================================================

    public void toggleChoro(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "choro");
        if (lvl <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>Debes desbloquear la profesión <#FACC15>Choro <#F87171>en /jobs (requiere 3 profesiones base a Nv. 3)."));
            return;
        }
        long cd = getChoroToggleCooldownRemainingSec(p.getUniqueId());
        if (cd > 0 && !p.hasPermission("ctm.admin")) {
            p.sendMessage(TextUtil.msg("<#F87171>No puedes cambiar el estado de Choro aún. Faltan <#FACC15>"
                + TextUtil.formatDuration(cd) + " <#94A3B8>(tiempo jugable)."));
            return;
        }
        if (activeChoros.remove(p.getUniqueId())) {
            choroPlayableCdSec.put(p.getUniqueId(), CHORO_TOGGLE_COOLDOWN_SEC);
            plugin.db().setKv("choro_cd_" + p.getUniqueId(), String.valueOf(CHORO_TOGGLE_COOLDOWN_SEC));
            p.sendMessage(TextUtil.msg("<#94A3B8>💰 Modo <#FACC15>Choro <#94A3B8>desactivado. Cooldown: <#FACC15>1h jugable<#94A3B8>."));
        } else {
            activeChoros.add(p.getUniqueId());
            choroPlayableCdSec.put(p.getUniqueId(), CHORO_TOGGLE_COOLDOWN_SEC);
            plugin.db().setKv("choro_cd_" + p.getUniqueId(), String.valueOf(CHORO_TOGGLE_COOLDOWN_SEC));
            p.sendMessage(TextUtil.msg("<#FACC15>💰 Modo <bold>Choro</bold> ACTIVADO. <#CBD5E1>Apareces en TAB/lista. Cooldown para desactivar: <#FACC15>1h jugable<#CBD5E1>."));
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        }
        if (plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
    }

    public void showActiveChoros(Player p) {
        List<String> names = getActiveChoroNames();
        if (names.isEmpty()) {
            p.sendMessage(TextUtil.msg("<#94A3B8>💰 Choros activos ahora: <#4ADE80>0 <#94A3B8>(ninguno conectado)."));
        } else {
            p.sendMessage(TextUtil.msg("<#FACC15>💰 Choros activos (" + names.size() + "): <#F8FAFC>" + String.join(", ", names)));
        }
    }

    public void toggleAssassin(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), "asesino");
        if (lvl <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>Debes desbloquear la profesión <#FACC15>Asesino <#F87171>en /jobs (requiere Choro Nv. 2)."));
            return;
        }
        long cd = getAssassinCooldownRemainingSec(p.getUniqueId());
        if (cd > 0 && !p.hasPermission("ctm.admin")) {
            p.sendMessage(TextUtil.msg("<#F87171>No puedes cambiar el estado de Asesino aún. Faltan <#FACC15>"
                + TextUtil.formatDuration(cd) + " <#94A3B8>(tiempo jugable)."));
            return;
        }
        if (activeAssassins.remove(p.getUniqueId())) {
            assassinPlayableCdSec.put(p.getUniqueId(), ASSASSIN_TOGGLE_COOLDOWN_SEC);
            plugin.db().setKv("assassin_cd_" + p.getUniqueId(), String.valueOf(ASSASSIN_TOGGLE_COOLDOWN_SEC));
            p.sendMessage(TextUtil.msg("<#94A3B8>🗡 Modo <#F87171>Asesino <#94A3B8>desactivado. Cooldown: <#FACC15>1h jugable<#94A3B8>."));
        } else {
            activeAssassins.add(p.getUniqueId());
            assassinPlayableCdSec.put(p.getUniqueId(), ASSASSIN_TOGGLE_COOLDOWN_SEC);
            plugin.db().setKv("assassin_cd_" + p.getUniqueId(), String.valueOf(ASSASSIN_TOGGLE_COOLDOWN_SEC));
            p.sendMessage(TextUtil.msg("<#F87171>🗡 Modo <bold>Asesino</bold> ACTIVADO. <#CBD5E1>Apareces en TAB/lista. Cooldown para desactivar: <#FACC15>1h jugable<#CBD5E1>."));
            p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.3f);
        }
        if (plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
    }

    public void showActiveAssassins(Player p) {
        List<String> names = getActiveAssassinNames();
        if (names.isEmpty()) {
            p.sendMessage(TextUtil.msg("<#94A3B8>🗡 Asesinos activos ahora: <#4ADE80>0 <#94A3B8>(ninguno conectado)."));
        } else {
            p.sendMessage(TextUtil.msg("<#F87171>🗡 Asesinos activos (" + names.size() + "): <#FACC15>" + String.join(", ", names)));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAssassinBackstab(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!activeAssassins.contains(attacker.getUniqueId())) return;
        if (plugin.teams().areTeammates(attacker, victim)) return;

        Vector victimLook = victim.getLocation().getDirection().setY(0).normalize();
        Vector toAttacker = attacker.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0).normalize();
        if (victimLook.dot(toAttacker) < 0.0) {
            int lvl = Math.max(1, plugin.jobs().getJobLevel(attacker.getUniqueId(), "asesino"));
            double bonus = Math.min(0.20, 0.05 + (lvl - 1) * 0.015); // Respects PvP balance
            event.setDamage(event.getDamage() * (1.0 + bonus));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAssassinKillPlayer(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;
        if (!activeAssassins.contains(killer.getUniqueId())) return;

        BountyContract bc = bountiesByTarget.get(victim.getUniqueId());
        if (bc != null && killer.getUniqueId().equals(bc.acceptedByUuid)
                && !killer.getUniqueId().equals(bc.issuerUuid)
                && !plugin.teams().areTeammates(killer, victim)) {
            bountiesByTarget.remove(victim.getUniqueId());
            plugin.db().deleteBounty(victim.getUniqueId());
            plugin.eco().deposit(killer, bc.rewardSoles);
            incrementJobAction(killer.getUniqueId(), "asesino", 1);
            Bukkit.broadcast(TextUtil.msg("<#F87171>🗡 ¡Contrato cumplido! <#FACC15>" + killer.getName()
                + " <#CBD5E1>eliminó a <#FACC15>" + victim.getName() + " <#CBD5E1>y cobró <#4ADE80>" + TextUtil.formatSoles(bc.rewardSoles) + "<#CBD5E1>."));
        } else {
            killer.sendMessage(TextUtil.msg("<#94A3B8>Mataste a " + victim.getName() + " sin contrato /bounty activo (no suma progreso de Asesino)."));
        }

        // Auto-deactivate after killing any player + 1h playable cooldown
        activeAssassins.remove(killer.getUniqueId());
        assassinPlayableCdSec.put(killer.getUniqueId(), ASSASSIN_TOGGLE_COOLDOWN_SEC);
        plugin.db().setKv("assassin_cd_" + killer.getUniqueId(), String.valueOf(ASSASSIN_TOGGLE_COOLDOWN_SEC));
        killer.sendMessage(TextUtil.msg("<#FACC15>⚠ Tu profesión de Asesino se desactivó automáticamente tras la baja (cooldown: 1h jugable)."));
        if (plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
    }

    public boolean handleBountyCommand(Player p, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("lista")) {
            if (bountiesByTarget.isEmpty()) {
                p.sendMessage(TextUtil.msg("<#94A3B8>No hay contratos /bounty activos en este momento."));
                return true;
            }
            p.sendMessage(TextUtil.msg("<#F87171>🗡 Contratos activos:"));
            for (BountyContract bc : bountiesByTarget.values()) {
                String status = bc.acceptedByUuid == null ? "<#4ADE80>Disponible (/bounty aceptar " + bc.targetName + ")"
                    : "<#FACC15>Aceptado (" + TextUtil.formatDuration(BOUNTY_EXPIRE_SEC - bc.elapsedOnlineSec) + " restantes)";
                p.sendMessage(TextUtil.msg("  <#CBD5E1>• <#FACC15>" + bc.targetName + " <#94A3B8>— <#4ADE80>"
                    + TextUtil.formatSoles(bc.rewardSoles) + " <#94A3B8>· " + status));
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("aceptar") && args.length >= 2) {
            if (!activeAssassins.contains(p.getUniqueId())) {
                p.sendMessage(TextUtil.msg("<#F87171>Debes tener la profesión <#FACC15>Asesino <#F87171>activa (/asesino toggle) para aceptar contratos."));
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            BountyContract found = null;
            for (BountyContract bc : bountiesByTarget.values()) {
                if (bc.targetName.equalsIgnoreCase(args[1]) || (target != null && bc.targetUuid.equals(target.getUniqueId()))) {
                    found = bc;
                    break;
                }
            }
            if (found == null) {
                p.sendMessage(TextUtil.msg("<#F87171>No existe un contrato activo para " + args[1] + "."));
                return true;
            }
            if (found.targetUuid.equals(p.getUniqueId())) {
                p.sendMessage(TextUtil.msg("<#F87171>No puedes aceptar un contrato sobre ti mismo."));
                return true;
            }
            if (found.issuerUuid.equals(p.getUniqueId())) {
                p.sendMessage(TextUtil.msg("<#F87171>No puedes aceptar tu propio contrato /bounty."));
                return true;
            }
            Player issuer = Bukkit.getPlayer(found.issuerUuid);
            if ((issuer != null && plugin.teams().areTeammates(p, issuer))
                    || (target != null && plugin.teams().areTeammates(p, target))) {
                p.sendMessage(TextUtil.msg("<#F87171>No puedes aceptar contratos donde participe un miembro de tu mismo clan."));
                return true;
            }
            if (found.acceptedByUuid != null) {
                p.sendMessage(TextUtil.msg("<#F87171>Este contrato ya fue tomado por otro Asesino."));
                return true;
            }
            found.acceptedByUuid = p.getUniqueId();
            plugin.db().saveBounty(found.targetUuid, found.targetName, found.issuerUuid, found.acceptedByUuid,
                found.rewardSoles, found.elapsedOnlineSec, found.warnedAt2h);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Contrato aceptado contra <#FACC15>" + found.targetName
                + " <#4ADE80>(" + TextUtil.formatSoles(found.rewardSoles) + "). <#94A3B8>Aviso al objetivo en 2h online · expira en 5h online."));
            return true;
        }

        if (args.length >= 2) {
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                p.sendMessage(TextUtil.msg("<#F87171>El jugador objetivo debe estar conectado."));
                return true;
            }
            if (target.getUniqueId().equals(p.getUniqueId())) {
                p.sendMessage(TextUtil.msg("<#F87171>No puedes poner recompensa sobre ti mismo."));
                return true;
            }
            double amount;
            try {
                amount = Double.parseDouble(args[1]);
            } catch (NumberFormatException e) {
                p.sendMessage(TextUtil.msg("<#F87171>Monto inválido. Uso: /bounty <jugador> <monto>"));
                return true;
            }
            double minBounty = plugin.economyConfig().asesinoMinBountySoles();
            if (amount < minBounty) {
                p.sendMessage(TextUtil.msg("<#F87171>La recompensa mínima es <#FACC15>" + TextUtil.formatSoles(minBounty) + "<#F87171>."));
                return true;
            }
            if (bountiesByTarget.containsKey(target.getUniqueId())) {
                p.sendMessage(TextUtil.msg("<#F87171>Ya existe un contrato activo sobre " + target.getName() + "."));
                return true;
            }
            if (!plugin.eco().withdraw(p, amount)) {
                p.sendMessage(TextUtil.msg("<#F87171>No tienes suficientes Soles (" + TextUtil.formatSoles(amount) + ")."));
                return true;
            }
            bountiesByTarget.put(target.getUniqueId(), new BountyContract(target.getUniqueId(), target.getName(), p.getUniqueId(), amount));
            plugin.db().saveBounty(target.getUniqueId(), target.getName(), p.getUniqueId(), null, amount, 0L, false);
            p.sendMessage(TextUtil.msg("<#4ADE80>✔ Contrato creado sobre <#FACC15>" + target.getName() + " <#4ADE80>por <#FACC15>" + TextUtil.formatSoles(amount) + "<#4ADE80>."));
            return true;
        }

        p.sendMessage(TextUtil.msg("<#CBD5E1>Uso: <#FACC15>/bounty <jugador> <monto> <#94A3B8>| <#FACC15>/bounty lista <#94A3B8>| <#FACC15>/bounty aceptar <jugador>"));
        return true;
    }

    private void incrementJobAction(UUID uuid, String jobId, int delta) {
        DatabaseManager.JobData jd = plugin.db().getPlayerJobs(uuid).get(jobId);
        if (jd != null && jd.level() > 0) {
            plugin.db().savePlayerJob(uuid, jobId, jd.level(), jd.xp() + 25.0, jd.actionsDone() + delta);
        }
    }
}
