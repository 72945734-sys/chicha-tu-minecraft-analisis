package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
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
    public static final long ASSASSIN_VULNERABILITY_SEC = 1200L;   // 20m online vulnerability
    public static final long CHORO_TOGGLE_COOLDOWN_SEC = 3600L;    // 1h playable
    public static final long CHORO_ALERT_SLOWNESS_SEC = 20L;
    public static final long CHORO_ALERT_BOUNTY_SEC = 60L;
    public static final double CHORO_BASE_ALERT_CHANCE = 0.50;
    public static final double CHORO_MIN_ALERT_CHANCE = 0.20;
    public static final double CHORO_REPEAT_DECAY_FACTOR = 0.30;
    public static final double CHORO_REPEAT_MIN_MULTIPLIER = 0.05;
    public static final long BOUNTY_WARN_SEC = 7200L;              // 2h online
    public static final long BOUNTY_EXPIRE_SEC = 18000L;           // 5h online
    public static final double MIN_BOUNTY_SOLES = 2000.0;

    public enum AssassinPhase { INACTIVE, ACTIVE, VULNERABLE }

    /**
     * Pure pausable state machine for the Asesino job and its 20-minute post-kill vulnerability window.
     */
    public static final class AssassinSessionState {
        private AssassinPhase phase;
        private long vulnerabilityRemainingSec;
        private long cooldownRemainingSec;

        public AssassinSessionState(AssassinPhase phase, long vulnerabilityRemainingSec, long cooldownRemainingSec) {
            this.phase = phase != null ? phase : AssassinPhase.INACTIVE;
            this.vulnerabilityRemainingSec = Math.max(0L, vulnerabilityRemainingSec);
            this.cooldownRemainingSec = Math.max(0L, cooldownRemainingSec);
        }

        public AssassinPhase phase() { return phase; }
        public long vulnerabilityRemainingSec() { return vulnerabilityRemainingSec; }
        public long cooldownRemainingSec() { return cooldownRemainingSec; }

        public boolean isActiveOrVulnerable() {
            return phase == AssassinPhase.ACTIVE || (phase == AssassinPhase.VULNERABLE && vulnerabilityRemainingSec > 0);
        }

        public boolean isVulnerable() {
            return phase == AssassinPhase.VULNERABLE && vulnerabilityRemainingSec > 0;
        }

        public boolean canPerformAssassinKill() {
            return phase == AssassinPhase.ACTIVE;
        }

        public boolean canToggle(boolean isAdmin) {
            if (phase == AssassinPhase.VULNERABLE) return false;
            return isAdmin || cooldownRemainingSec <= 0;
        }

        public void activate(long toggleCooldownSec) {
            this.phase = AssassinPhase.ACTIVE;
            this.vulnerabilityRemainingSec = 0L;
            this.cooldownRemainingSec = Math.max(0L, toggleCooldownSec);
        }

        public void deactivate(long toggleCooldownSec) {
            this.phase = AssassinPhase.INACTIVE;
            this.vulnerabilityRemainingSec = 0L;
            this.cooldownRemainingSec = Math.max(0L, toggleCooldownSec);
        }

        public void onKillCompleted(long vulnerabilityDurationSec) {
            if (phase != AssassinPhase.ACTIVE) return;
            this.phase = AssassinPhase.VULNERABLE;
            this.vulnerabilityRemainingSec = Math.max(1L, vulnerabilityDurationSec);
        }

        /**
         * Advances 1 online second. Returns true if the 20-min vulnerability window just finished naturally.
         */
        public boolean tickOnlineOneSecond(long normalCooldownSec) {
            if (phase == AssassinPhase.VULNERABLE) {
                if (vulnerabilityRemainingSec > 0) {
                    vulnerabilityRemainingSec--;
                }
                if (vulnerabilityRemainingSec <= 0) {
                    this.phase = AssassinPhase.INACTIVE;
                    this.vulnerabilityRemainingSec = 0L;
                    this.cooldownRemainingSec = Math.max(0L, normalCooldownSec);
                    return true;
                }
                return false;
            }
            if (cooldownRemainingSec > 0) {
                cooldownRemainingSec--;
            }
            return false;
        }

        /**
         * Closes the vulnerability window immediately on death and starts normal cooldown.
         * Returns true if the player died while vulnerable.
         */
        public boolean onDeath(long normalCooldownSec) {
            if (phase == AssassinPhase.VULNERABLE) {
                this.phase = AssassinPhase.INACTIVE;
                this.vulnerabilityRemainingSec = 0L;
                this.cooldownRemainingSec = Math.max(0L, normalCooldownSec);
                return true;
            }
            return false;
        }
    }

    public record ChoroVictimStreak(UUID lastVictimUuid, int consecutiveCount) {
        public ChoroVictimStreak nextForVictim(UUID victimUuid) {
            if (victimUuid == null) return this;
            if (victimUuid.equals(lastVictimUuid)) {
                return new ChoroVictimStreak(victimUuid, consecutiveCount + 1);
            }
            return new ChoroVictimStreak(victimUuid, 1);
        }
    }

    public static final class ChoroAlertBounty {
        public final UUID thiefUuid;
        public final double rewardSoles;
        public long remainingSec;
        private boolean claimed;

        public ChoroAlertBounty(UUID thiefUuid, double rewardSoles, long durationSec) {
            this.thiefUuid = thiefUuid;
            this.rewardSoles = rewardSoles;
            this.remainingSec = Math.max(1L, durationSec);
        }

        public synchronized boolean tryClaim() {
            if (claimed) return false;
            claimed = true;
            return true;
        }

        public synchronized boolean isClaimed() {
            return claimed;
        }
    }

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
    private final Map<UUID, ChoroVictimStreak> choroLastVictims = new ConcurrentHashMap<>();
    private final Map<UUID, ChoroAlertBounty> choroAlertBounties = new ConcurrentHashMap<>();
    private final Map<UUID, AssassinSessionState> assassinStates = new ConcurrentHashMap<>();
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
        for (var entry : assassinStates.entrySet()) {
            UUID id = entry.getKey();
            AssassinSessionState st = entry.getValue();
            plugin.db().setKv("assassin_cd_" + id, String.valueOf(st.cooldownRemainingSec()));
            plugin.db().setKv("assassin_vuln_" + id, String.valueOf(st.vulnerabilityRemainingSec()));
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.teams() != null) {
                plugin.teams().clearRedGlow(p);
            }
        }
    }

    // Pure testable helpers for Choro math & anti-abuse
    public static double computeChoroAlertChance(int choroLevel) {
        return computeChoroAlertChance(choroLevel, CHORO_BASE_ALERT_CHANCE, CHORO_MIN_ALERT_CHANCE);
    }

    public static double computeChoroAlertChance(int choroLevel, double baseChance, double minChance) {
        double high = Math.max(baseChance, minChance);
        double low = Math.min(baseChance, minChance);
        int maxLevel = Math.max(2, JobManager.MAX_JOB_LEVEL);
        int clampedLevel = Math.max(1, Math.min(maxLevel, choroLevel));
        double step = (high - low) / (maxLevel - 1);
        double chance = high - (clampedLevel - 1) * step;
        return Math.max(low, Math.min(high, Math.round(chance * 10000.0) / 10000.0));
    }

    public static double computeRepeatVictimMultiplier(int consecutiveCount) {
        return computeRepeatVictimMultiplier(consecutiveCount, CHORO_REPEAT_DECAY_FACTOR, CHORO_REPEAT_MIN_MULTIPLIER);
    }

    public static double computeRepeatVictimMultiplier(int consecutiveCount, double decayFactor, double minMultiplier) {
        if (consecutiveCount <= 1) return 1.0;
        int repeats = consecutiveCount - 1;
        double mult = Math.pow(Math.max(0.01, Math.min(1.0, decayFactor)), repeats);
        return Math.max(Math.max(0.01, minMultiplier), mult);
    }

    public static double applyVictimAbusePenalty(double baseStolenSoles, int consecutiveCount, double victimBalanceSoles) {
        return applyVictimAbusePenalty(baseStolenSoles, consecutiveCount, victimBalanceSoles,
            CHORO_REPEAT_DECAY_FACTOR, CHORO_REPEAT_MIN_MULTIPLIER);
    }

    public static double applyVictimAbusePenalty(
        double baseStolenSoles,
        int consecutiveCount,
        double victimBalanceSoles,
        double decayFactor,
        double minMultiplier
    ) {
        if (!Double.isFinite(baseStolenSoles) || !Double.isFinite(victimBalanceSoles)
                || baseStolenSoles <= 0.0 || victimBalanceSoles <= 0.0) {
            return 0.0;
        }
        double mult = computeRepeatVictimMultiplier(consecutiveCount, decayFactor, minMultiplier);
        double penalized = Math.round(baseStolenSoles * mult * 100.0) / 100.0;
        double capped = Math.min(victimBalanceSoles, Math.max(0.01, penalized));
        return Math.round(capped * 100.0) / 100.0;
    }

    public static double computeChoroAlertBounty(double stolenSoles) {
        if (!Double.isFinite(stolenSoles) || stolenSoles <= 0.0) return 0.0;
        return Math.round(stolenSoles * 100.0) / 100.0;
    }

    public static boolean canClaimChoroBounty(UUID victimUuid, UUID killerUuid, boolean sameTeam, boolean alreadyClaimed) {
        if (alreadyClaimed || victimUuid == null || killerUuid == null) return false;
        if (victimUuid.equals(killerUuid)) return false;
        return !sameTeam;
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
        AssassinSessionState st = assassinStates.get(uuid);
        return st != null && st.isActiveOrVulnerable();
    }

    public boolean isAssassinVulnerable(UUID uuid) {
        AssassinSessionState st = assassinStates.get(uuid);
        return st != null && st.isVulnerable();
    }

    public long getAssassinVulnerabilityRemainingSec(UUID uuid) {
        AssassinSessionState st = assassinStates.get(uuid);
        return st != null ? st.vulnerabilityRemainingSec() : 0L;
    }

    public boolean hasActiveChoroAlert(UUID uuid) {
        ChoroAlertBounty cab = choroAlertBounties.get(uuid);
        return cab != null && cab.remainingSec > 0 && !cab.isClaimed();
    }

    public List<String> getActiveAssassinNames() {
        List<String> names = new ArrayList<>();
        for (var entry : assassinStates.entrySet()) {
            if (!entry.getValue().isActiveOrVulnerable()) continue;
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) {
                names.add(p.getName());
            }
        }
        return names;
    }

    public int getActiveAssassinCount() {
        int count = 0;
        for (var entry : assassinStates.entrySet()) {
            if (!entry.getValue().isActiveOrVulnerable()) continue;
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null && p.isOnline()) count++;
        }
        return count;
    }

    public long getChoroCooldownRemainingSec(UUID uuid) {
        long rem = choroCooldownUntilMs.getOrDefault(uuid, 0L) - System.currentTimeMillis();
        return rem > 0 ? (rem + 999) / 1000 : 0L;
    }

    public long getAssassinCooldownRemainingSec(UUID uuid) {
        AssassinSessionState st = assassinStates.get(uuid);
        return st != null ? st.cooldownRemainingSec() : 0L;
    }

    private void syncRedGlow(Player p) {
        if (p == null) return;
        UUID id = p.getUniqueId();
        boolean shouldGlow = isAssassinVulnerable(id) || hasActiveChoroAlert(id);
        if (shouldGlow) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 40, 0, true, false, true));
            if (plugin.teams() != null) {
                plugin.teams().ensureRedGlowOnViewerScoreboards(p);
            }
        } else {
            p.removePotionEffect(PotionEffectType.GLOWING);
            if (plugin.teams() != null) {
                plugin.teams().clearRedGlow(p);
            }
        }
    }

    private void tickOneSecond() {
        // 1. Decrement playable cooldowns & Assassin vulnerability ONLY for online players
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

            AssassinSessionState st = assassinStates.get(id);
            if (st != null) {
                boolean wasVuln = st.isVulnerable();
                long prevCd = st.cooldownRemainingSec();
                boolean vulnFinished = st.tickOnlineOneSecond(ASSASSIN_TOGGLE_COOLDOWN_SEC);

                if (st.isVulnerable()) {
                    long rem = st.vulnerabilityRemainingSec();
                    if (rem % 15 == 0) {
                        plugin.db().setKv("assassin_vuln_" + id, String.valueOf(rem));
                    }
                    syncRedGlow(p);
                } else if (vulnFinished) {
                    plugin.db().setKv("assassin_vuln_" + id, "0");
                    plugin.db().setKv("assassin_cd_" + id, String.valueOf(st.cooldownRemainingSec()));
                    syncRedGlow(p);
                    p.sendMessage(TextUtil.msg("<#4ADE80>✔ Sobreviviste los 20 min de vulnerabilidad. <#CBD5E1>Tu modo Asesino se desactivó (cooldown: <#FACC15>1h jugable<#CBD5E1>)."));
                    if (plugin.chatTab() != null) {
                        plugin.chatTab().refreshAllTabs();
                    }
                    if (plugin.scoreboard() != null) {
                        plugin.scoreboard().refreshPlayerNow(p);
                    }
                } else if (prevCd > 0) {
                    long nextCd = st.cooldownRemainingSec();
                    if (nextCd <= 0) {
                        plugin.db().setKv("assassin_cd_" + id, "0");
                        if (st.phase() == AssassinPhase.INACTIVE) {
                            assassinStates.remove(id, st);
                        }
                    } else if (nextCd % 30 == 0) {
                        plugin.db().setKv("assassin_cd_" + id, String.valueOf(nextCd));
                    }
                }

                if (!wasVuln && st.phase() == AssassinPhase.ACTIVE) {
                    long time = p.getWorld().getTime();
                    boolean isNight = time >= 13000 && time <= 23000;
                    if (p.isSneaking() || isNight) {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0, true, false, false));
                    }
                }
            }
        }

        // 2. Tick 1-min Choro alert bounties (cleans up on expiry even if thief logged out)
        for (var it = choroAlertBounties.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            UUID thiefId = entry.getKey();
            ChoroAlertBounty cab = entry.getValue();
            cab.remainingSec--;
            Player thief = Bukkit.getPlayer(thiefId);
            if (cab.remainingSec <= 0) {
                it.remove();
                if (thief != null && thief.isOnline()) {
                    syncRedGlow(thief);
                    thief.sendMessage(TextUtil.msg("<#4ADE80>✔ Expiró tu alerta de Choro y la recompensa sobre tu cabeza."));
                }
            } else if (thief != null && thief.isOnline()) {
                syncRedGlow(thief);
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
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        plugin.db().getKv("choro_cd_" + id).ifPresent(raw -> {
            try {
                long sec = Long.parseLong(raw);
                if (sec > 0) choroPlayableCdSec.put(id, sec);
            } catch (NumberFormatException ignored) {
            }
        });

        long loadedCd = parsePositiveLong(plugin.db().getKv("assassin_cd_" + id).orElse("0"));
        long loadedVuln = parsePositiveLong(plugin.db().getKv("assassin_vuln_" + id).orElse("0"));

        AssassinSessionState existing = assassinStates.get(id);
        if (existing == null) {
            if (loadedVuln > 0) {
                existing = new AssassinSessionState(AssassinPhase.VULNERABLE, loadedVuln, loadedCd);
                assassinStates.put(id, existing);
            } else if (loadedCd > 0) {
                existing = new AssassinSessionState(AssassinPhase.INACTIVE, 0L, loadedCd);
                assassinStates.put(id, existing);
            }
        }

        if (existing != null && existing.isVulnerable()) {
            long rem = existing.vulnerabilityRemainingSec();
            p.sendMessage(TextUtil.msg("<#F87171>⚠ Tu ventana de vulnerabilidad de Asesino continúa: faltan <#FACC15>"
                + TextUtil.formatDuration(rem) + " <#F87171>online (sin tumba + Glowing rojo)."));
            syncRedGlow(p);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) syncRedGlow(p);
            }, 10L);
        } else if (hasActiveChoroAlert(id)) {
            syncRedGlow(p);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) syncRedGlow(p);
            }, 10L);
        }
    }

    @EventHandler
    public void onQuitPauseAndCleanGlow(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        AssassinSessionState st = assassinStates.get(id);
        if (st != null) {
            plugin.db().setKv("assassin_cd_" + id, String.valueOf(st.cooldownRemainingSec()));
            plugin.db().setKv("assassin_vuln_" + id, String.valueOf(st.vulnerabilityRemainingSec()));
        }
        if (plugin.teams() != null) {
            plugin.teams().clearRedGlow(p);
        }
    }

    private static long parsePositiveLong(String raw) {
        try {
            return Math.max(0L, Long.parseLong(raw.trim()));
        } catch (Exception ignored) {
            return 0L;
        }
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

        ItemStack mainHand = thief.getInventory().getItemInMainHand();
        if (!ItemUtil.isCustomId(mainHand, ItemUtil.CHORO_LOCKPICK_ID)) {
            thief.sendActionBar(TextUtil.mm("<#F87171>🔒 Necesitas sostener una <#FACC15>Ganzúa de Choro <#F87171>(/tienda) para robar."));
            return;
        }

        long remSec = getChoroCooldownRemainingSec(thief.getUniqueId());
        if (remSec > 0) {
            thief.sendActionBar(TextUtil.mm("<#FACC15>⏳ Cooldown Choro: <#F87171>" + TextUtil.formatDuration(remSec)));
            return;
        }

        double victimBal = plugin.eco().getBalance(victim);
        if (victimBal < 1.0) {
            thief.sendActionBar(TextUtil.mm("<#94A3B8>El bolsillo de " + victim.getName() + " está vacío..."));
            return;
        }

        // Random global cooldown configured in economy.yml (default 15..20 min)
        var eco = plugin.economyConfig();
        long minCd = eco.choroCooldownMinSeconds();
        long maxCd = Math.max(minCd, eco.choroCooldownMaxSeconds());
        long nextCdSec = (minCd == maxCd) ? minCd : ThreadLocalRandom.current().nextLong(minCd, maxCd + 1L);
        choroCooldownUntilMs.put(thief.getUniqueId(), System.currentTimeMillis() + nextCdSec * 1000L);

        double minPct = eco.choroMinStealPct();
        double maxPct = Math.max(minPct, eco.choroMaxStealPct());
        double pct = (minPct == maxPct) ? minPct : ThreadLocalRandom.current().nextDouble(minPct, maxPct);
        double minSoles = eco.choroMinStealSoles();
        double maxSoles = Math.max(minSoles, eco.choroMaxStealSoles());
        double rawStolen = Math.min(maxSoles, Math.max(minSoles, Math.round(victimBal * pct * 100.0) / 100.0));

        ChoroVictimStreak streak = choroLastVictims.compute(
            thief.getUniqueId(),
            (k, prev) -> prev == null ? new ChoroVictimStreak(victim.getUniqueId(), 1) : prev.nextForVictim(victim.getUniqueId())
        );
        double stolen = applyVictimAbusePenalty(
            rawStolen, streak.consecutiveCount(), victimBal,
            eco.choroRepeatVictimDecay(), eco.choroRepeatVictimMinMultiplier()
        );
        if (stolen <= 0.0 || !plugin.eco().withdraw(victim, stolen)) {
            thief.sendActionBar(TextUtil.mm("<#94A3B8>El bolsillo de " + victim.getName() + " está vacío..."));
            return;
        }

        plugin.eco().deposit(thief, stolen);
        incrementJobAction(thief.getUniqueId(), "choro", 1);
        thief.playSound(thief.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);

        String repeatNote = streak.consecutiveCount() > 1
            ? " <#F87171>(víctima repetida ×" + streak.consecutiveCount() + ": monto reducido; roba a otro jugador para reiniciar)"
            : "";
        thief.sendMessage(TextUtil.msg("<#4ADE80>💰 ¡Robo exitoso! <#CBD5E1>Bolseaste <#FACC15>" + TextUtil.formatSoles(stolen)
            + " <#CBD5E1>a <#FACC15>" + victim.getName() + "<#CBD5E1>. Próximo robo en <#38BDF8>"
            + TextUtil.formatDuration(nextCdSec) + "<#CBD5E1>." + repeatNote));
        victim.sendMessage(TextUtil.msg("<#F87171>⚠ Sientes tu bolsillo más ligero... alguien te robó <#FACC15>"
            + TextUtil.formatSoles(stolen) + "<#F87171>."));

        double alertChance = computeChoroAlertChance(choroLvl, eco.choroAlertBaseChance(), eco.choroAlertMinChance());
        if (ThreadLocalRandom.current().nextDouble() < alertChance) {
            long slowSec = eco.choroAlertSlownessSeconds();
            long bountySec = eco.choroAlertBountySeconds();
            double bountyReward = computeChoroAlertBounty(stolen);

            thief.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) (slowSec * 20L), 0, true, false, true));
            thief.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, (int) (bountySec * 20L), 0, true, false, true));
            if (plugin.teams() != null) {
                plugin.teams().applyRedGlow(thief);
            }
            choroAlertBounties.put(thief.getUniqueId(), new ChoroAlertBounty(thief.getUniqueId(), bountyReward, bountySec));

            Location loc = thief.getLocation();
            String coordStr = loc.getWorld().getName() + " [" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + "]";
            Bukkit.broadcast(TextUtil.msg("<#F87171>🚨 ¡CHORO DESCUBIERTO! <#FACC15>" + thief.getName()
                + " <#CBD5E1>robó a <#FACC15>" + victim.getName() + " <#CBD5E1>en <#38BDF8>" + coordStr
                + "<#CBD5E1>. Recompensa por matarlo (" + bountySec + "s): <#4ADE80>" + TextUtil.formatSoles(bountyReward) + "<#CBD5E1>!"));

            thief.playSound(thief.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 0.8f);
            thief.sendMessage(TextUtil.msg("<#F87171>🚨 ¡Te descubrieron! Lentitud " + slowSec + "s, Glowing rojo "
                + bountySec + "s y recompensa de <#FACC15>" + TextUtil.formatSoles(bountyReward) + " <#F87171>por tu cabeza."));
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
        AssassinSessionState st = assassinStates.computeIfAbsent(
            p.getUniqueId(), k -> new AssassinSessionState(AssassinPhase.INACTIVE, 0L, 0L));
        if (st.isVulnerable()) {
            p.sendMessage(TextUtil.msg("<#F87171>⚠ Estás en ventana de vulnerabilidad tras un asesinato (<#FACC15>"
                + TextUtil.formatDuration(st.vulnerabilityRemainingSec()) + " <#F87171>restantes). Sobrevive o muere para cerrar el ciclo."));
            return;
        }
        if (!st.canToggle(p.hasPermission("ctm.admin"))) {
            p.sendMessage(TextUtil.msg("<#F87171>No puedes cambiar el estado de Asesino aún. Faltan <#FACC15>"
                + TextUtil.formatDuration(st.cooldownRemainingSec()) + " <#94A3B8>(tiempo jugable)."));
            return;
        }
        if (st.phase() == AssassinPhase.ACTIVE) {
            st.deactivate(ASSASSIN_TOGGLE_COOLDOWN_SEC);
            plugin.db().setKv("assassin_cd_" + p.getUniqueId(), String.valueOf(ASSASSIN_TOGGLE_COOLDOWN_SEC));
            p.sendMessage(TextUtil.msg("<#94A3B8>🗡 Modo <#F87171>Asesino <#94A3B8>desactivado. Cooldown: <#FACC15>1h jugable<#94A3B8>."));
        } else {
            st.activate(ASSASSIN_TOGGLE_COOLDOWN_SEC);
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
        AssassinSessionState st = assassinStates.get(attacker.getUniqueId());
        if (st == null || !st.canPerformAssassinKill()) return;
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

        // 1. Choro alert bounty payout & cleanup (clears on death even if unclaimed or teammate kill)
        ChoroAlertBounty choroAlert = choroAlertBounties.remove(victim.getUniqueId());
        if (choroAlert != null) {
            if (choroAlert.tryClaim() && killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
                boolean sameTeam = plugin.teams().areTeammates(killer, victim);
                if (canClaimChoroBounty(victim.getUniqueId(), killer.getUniqueId(), sameTeam, false)) {
                    plugin.eco().deposit(killer, choroAlert.rewardSoles);
                    Bukkit.broadcast(TextUtil.msg("<#4ADE80>💰 ¡Recompensa de Choro cobrada! <#FACC15>" + killer.getName()
                        + " <#CBD5E1>abatió a <#FACC15>" + victim.getName() + " <#CBD5E1>y ganó <#4ADE80>"
                        + TextUtil.formatSoles(choroAlert.rewardSoles) + "<#CBD5E1>."));
                } else if (sameTeam) {
                    killer.sendMessage(TextUtil.msg("<#F87171>No cobras la recompensa de Choro porque <#FACC15>"
                        + victim.getName() + " <#F87171>pertenece a tu mismo clan."));
                }
            }
            syncRedGlow(victim);
        }

        // 2. If victim was an Assassin in the 20-min vulnerability window, close it immediately + normal cooldown
        AssassinSessionState victimState = assassinStates.get(victim.getUniqueId());
        if (victimState != null && victimState.onDeath(ASSASSIN_TOGGLE_COOLDOWN_SEC)) {
            plugin.db().setKv("assassin_vuln_" + victim.getUniqueId(), "0");
            plugin.db().setKv("assassin_cd_" + victim.getUniqueId(), String.valueOf(ASSASSIN_TOGGLE_COOLDOWN_SEC));
            syncRedGlow(victim);
            victim.sendMessage(TextUtil.msg("<#F87171>☠ Moriste durante tu ventana de vulnerabilidad. <#CBD5E1>Modo Asesino cerrado (cooldown: <#FACC15>1h jugable<#CBD5E1>)."));
            if (plugin.chatTab() != null) {
                plugin.chatTab().refreshAllTabs();
            }
            if (plugin.scoreboard() != null) {
                plugin.scoreboard().refreshPlayerNow(victim);
            }
        }

        // 3. Killer Assassin check (only if ACTIVE and not already in vulnerability window)
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;
        AssassinSessionState killerState = assassinStates.get(killer.getUniqueId());
        if (killerState == null || !killerState.canPerformAssassinKill()) return;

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

        // Enter 20-min vulnerability window (blocks new kills, keeps active without grave + red Glowing)
        long vulnSec = plugin.economyConfig().asesinoVulnerabilitySeconds();
        killerState.onKillCompleted(vulnSec);
        plugin.db().setKv("assassin_vuln_" + killer.getUniqueId(), String.valueOf(vulnSec));
        syncRedGlow(killer);
        if (plugin.teams() != null) {
            plugin.teams().applyRedGlow(killer);
        }
        killer.sendMessage(TextUtil.msg("<#F87171>⚠ ¡Asesinato concretado! Nuevos asesinatos bloqueados. Quedas en <#FACC15>vulnerabilidad de "
            + TextUtil.formatDuration(vulnSec) + " <#F87171>(sin tumba al morir + Glowing rojo)."));
        if (plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
        if (plugin.scoreboard() != null) {
            plugin.scoreboard().refreshPlayerNow(killer);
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
            AssassinSessionState st = assassinStates.get(p.getUniqueId());
            if (st != null && st.isVulnerable()) {
                p.sendMessage(TextUtil.msg("<#F87171>Estás en ventana de vulnerabilidad de Asesino y no puedes aceptar nuevos contratos."));
                return true;
            }
            if (st == null || !st.canPerformAssassinKill()) {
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
