package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.net.InetSocketAddress;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sistema global anti-abuso PvP (Fase B):
 * - Power Score (0–100) combinando Rango Nobiliario + Oficios/Jefes + max(armadura, arma/báculo).
 * - Ventana de defensa propia (60s) para evitar karma bombing.
 * - Estado Requisitoriado: bloqueo online de 40 min (80 min si repite víctima) sobre /mercado,
 *   /vender, tienda celular, TPs y Cofre Ender remoto.
 * - Bounty automático permanente con cobro diferido y deuda negativa (player_debt) al morir.
 * - Anti-lavado estricto: mismo clan o misma IP no cobra ni limpia el bounty.
 */
public final class PvpAbuseManager implements Listener {

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, DatabaseManager.WantedRecord> wantedCache = new ConcurrentHashMap<>();
    private final Map<UUID, Map<UUID, Long>> lastAttackByAggressor = new ConcurrentHashMap<>();
    private final Set<UUID> abuseProtectedDeaths = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastKnownIpSeenMs = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastKnownIp = new ConcurrentHashMap<>();
    private BukkitTask tickTask;
    private int tickCounter = 0;

    public PvpAbuseManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        wantedCache.clear();
        for (DatabaseManager.WantedRecord rec : plugin.db().listAllWantedRecords()) {
            wantedCache.put(rec.uuid(), rec);
        }
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickOneSecond, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        persistAllWanted();
    }

    private void persistAllWanted() {
        for (DatabaseManager.WantedRecord rec : wantedCache.values()) {
            plugin.db().saveWantedRecord(rec);
        }
    }

    private void tickOneSecond() {
        tickCounter++;
        boolean flushDb = (tickCounter % 10) == 0;
        boolean needTabRefresh = false;

        for (Player online : Bukkit.getOnlinePlayers()) {
            UUID u = online.getUniqueId();
            String ip = readLiveIp(online);
            if (!ip.isEmpty()) {
                lastKnownIp.put(u, ip);
                lastKnownIpSeenMs.put(u, System.currentTimeMillis());
            }

            DatabaseManager.WantedRecord rec = wantedCache.get(u);
            if (rec == null || rec.lockRemainingSec() <= 0L) continue;

            long nextLock = rec.lockRemainingSec() - 1L;
            DatabaseManager.WantedRecord updated = new DatabaseManager.WantedRecord(
                rec.uuid(), online.getName(), rec.bountySoles(), rec.strikes(),
                Math.max(0L, nextLock), rec.lastVictimUuid(), rec.lastOffenseMs()
            );
            wantedCache.put(u, updated);

            if (nextLock == 0L) {
                plugin.db().saveWantedRecord(updated);
                online.sendMessage(TextUtil.msg("<#4ADE80>✔ Terminó tu restricción temporal de servicios. <#F87171>Recuerda: tu bounty permanente de <#FACC15>"
                    + TextUtil.formatSoles(updated.bountySoles()) + " <#F87171>sigue activo hasta que otro jugador te elimine."));
                online.playSound(online.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.1f);
                needTabRefresh = true;
            } else if (flushDb) {
                plugin.db().saveWantedRecord(updated);
            }
        }

        // Limpiar registros viejos de defensa propia cada 30s
        if ((tickCounter % 30) == 0) {
            long cutoff = System.currentTimeMillis() - PvpPowerScoreMath.SELF_DEFENSE_WINDOW_MS;
            lastAttackByAggressor.entrySet().removeIf(entry -> {
                entry.getValue().entrySet().removeIf(e -> e.getValue() < cutoff);
                return entry.getValue().isEmpty();
            });
        }

        if (needTabRefresh && plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
    }

    // ==================== POWER SCORE ====================

    public int computePowerScore(Player p, ItemStack weaponUsed) {
        if (p == null) return 0;
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        var jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        int top3Sum = jobs.values().stream()
            .map(DatabaseManager.JobData::level)
            .sorted(Comparator.reverseOrder())
            .limit(3)
            .mapToInt(Integer::intValue)
            .sum();
        int bossKills = prof.mukiKills() + prof.tuncheKills() + prof.amaruKills() + prof.miniBossKills();
        int armorScore = scoreArmorEquipped(p);
        ItemStack wep = (weaponUsed != null && !weaponUsed.getType().isAir())
            ? weaponUsed
            : p.getInventory().getItemInMainHand();
        int weaponScore = scoreWeaponItem(wep);
        return PvpPowerScoreMath.computeTotalPowerScore(prof.rankLevel(), top3Sum, bossKills, armorScore, weaponScore);
    }

    public int scoreArmorEquipped(Player p) {
        ItemStack[] armor = p.getInventory().getArmorContents();
        if (armor == null) return 0;
        int total = 0;
        int pieces = 0;
        for (ItemStack it : armor) {
            if (it == null || it.getType().isAir()) continue;
            total += scoreSingleArmorPiece(it);
            pieces++;
        }
        return pieces == 0 ? 0 : Math.min(PvpPowerScoreMath.MAX_GEAR_POINTS, total / 4);
    }

    private int scoreSingleArmorPiece(ItemStack it) {
        String cid = ItemUtil.getCustomId(it);
        if (cid != null) {
            String low = cid.toLowerCase(Locale.ROOT);
            if (low.contains("iridium") || low.contains("dark_iridium") || low.contains("eclipse") || low.contains("amaru")) return 50;
            if (low.contains("osmium") || low.contains("relic") || low.contains("muki") || low.contains("tunche")) return 44;
            if (low.contains("tungsten") || low.contains("titanium")) return 38;
            if (low.contains("cobalt")) return 30;
            return 28;
        }
        Material m = it.getType();
        String n = m.name();
        if (n.startsWith("NETHERITE_")) return 36;
        if (n.startsWith("DIAMOND_")) return 28;
        if (n.startsWith("IRON_")) return 18;
        if (n.startsWith("CHAINMAIL_") || n.startsWith("GOLDEN_")) return 12;
        if (n.startsWith("LEATHER_")) return 6;
        return 10;
    }

    private int scoreWeaponItem(ItemStack it) {
        if (it == null || it.getType().isAir()) return 0;
        String cid = ItemUtil.getCustomId(it);
        if (cid != null) {
            SorceryMath.StaffSpec staff = SorceryMath.getStaffSpec(cid);
            if (staff != null) {
                return switch (staff.tier()) {
                    case 5 -> 50;
                    case 4 -> 42;
                    case 3 -> 32;
                    case 2 -> 22;
                    default -> 14;
                };
            }
            String low = cid.toLowerCase(Locale.ROOT);
            if (low.contains("iridium") || low.contains("amaru") || low.contains("eclipse")) return 50;
            if (low.contains("osmium") || low.contains("muki") || low.contains("tunche")) return 42;
            if (low.contains("tungsten") || low.contains("titanium")) return 35;
            if (low.contains("cobalt") || low.contains("sulfur")) return 28;
            if (ItemUtil.ASSASSIN_DAGGER_ID.equals(cid)) return 30;
            return 22;
        }
        String n = it.getType().name();
        if (n.startsWith("NETHERITE_")) return 36;
        if (n.startsWith("DIAMOND_")) return 28;
        if (n.startsWith("IRON_")) return 18;
        if (n.startsWith("STONE_") || n.startsWith("GOLDEN_")) return 10;
        if (n.startsWith("WOODEN_")) return 6;
        if (it.getType() == Material.BOW || it.getType() == Material.CROSSBOW || it.getType() == Material.TRIDENT) return 22;
        if (it.getType() == Material.MACE) return 38;
        return 0;
    }

    // ==================== DEFENSA PROPIA / EXENCIONES ====================

    public void recordPvpAttack(UUID attacker, UUID victim) {
        if (attacker == null || victim == null || attacker.equals(victim)) return;
        lastAttackByAggressor
            .computeIfAbsent(victim, k -> new ConcurrentHashMap<>())
            .put(attacker, System.currentTimeMillis());
    }

    public boolean wasAttackedRecentlyBy(UUID defender, UUID aggressor) {
        if (defender == null || aggressor == null) return false;
        Map<UUID, Long> map = lastAttackByAggressor.get(defender);
        if (map == null) return false;
        Long ts = map.get(aggressor);
        return ts != null && (System.currentTimeMillis() - ts) <= PvpPowerScoreMath.SELF_DEFENSE_WINDOW_MS;
    }

    public boolean isLawlessLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        String wName = loc.getWorld().getName();
        List<String> lawlessWorlds = plugin.getConfig().getStringList("pvp_abuse.lawless_worlds");
        for (String w : lawlessWorlds) {
            if (w != null && w.trim().equalsIgnoreCase(wName)) return true;
        }
        if (plugin.wg() != null) {
            List<String> lawlessRegions = plugin.getConfig().getStringList("pvp_abuse.lawless_regions");
            for (String r : lawlessRegions) {
                if (r != null && !r.isBlank() && plugin.wg().isInRegion(loc, r.trim())) return true;
            }
        }
        return false;
    }

    public String getPlayerIp(Player p) {
        if (p == null) return "";
        String live = readLiveIp(p);
        if (!live.isEmpty()) return live;
        return lastKnownIp.getOrDefault(p.getUniqueId(), "");
    }

    private String readLiveIp(Player p) {
        InetSocketAddress addr = p.getAddress();
        if (addr == null) return "";
        if (addr.getAddress() != null) {
            return PvpPowerScoreMath.normalizeIp(addr.getAddress().getHostAddress());
        }
        return PvpPowerScoreMath.normalizeIp(addr.getHostString());
    }

    // ==================== CONSULTAS PÚBLICAS ====================

    public DatabaseManager.WantedRecord getWantedRecord(UUID uuid) {
        return uuid == null ? null : wantedCache.get(uuid);
    }

    public double getWantedBounty(UUID uuid) {
        DatabaseManager.WantedRecord r = getWantedRecord(uuid);
        return r != null ? r.bountySoles() : 0.0;
    }

    public boolean hasActiveWanted(UUID uuid) {
        return getWantedBounty(uuid) > 0.009;
    }

    public boolean hasActiveWantedOrDebt(UUID uuid) {
        if (uuid == null) return false;
        return hasActiveWanted(uuid) || plugin.eco().getDebt(uuid) > 0.009;
    }

    public long getLockRemainingSec(UUID uuid) {
        DatabaseManager.WantedRecord r = getWantedRecord(uuid);
        return r != null ? Math.max(0L, r.lockRemainingSec()) : 0L;
    }

    public boolean isServiceLocked(UUID uuid) {
        return getLockRemainingSec(uuid) > 0L;
    }

    public boolean denyIfServiceLocked(Player p) {
        if (p == null || p.hasPermission("ctm.admin")) return false;
        long rem = getLockRemainingSec(p.getUniqueId());
        if (rem <= 0L) return false;
        p.sendMessage(TextUtil.msg("<#F87171>⚖ Estado Requisitoriado: servicios bloqueados por <#FACC15>"
            + TextUtil.formatDuration(rem) + " <#F87171>(tiempo online)."));
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_LOCKED, 0.8f, 0.9f);
        return true;
    }

    public List<DatabaseManager.WantedRecord> listActiveWanted() {
        return wantedCache.values().stream()
            .filter(r -> r.bountySoles() > 0.009)
            .sorted(Comparator.comparingDouble(DatabaseManager.WantedRecord::bountySoles).reversed())
            .toList();
    }

    public boolean consumeAbuseProtectedDeath(UUID victimUuid) {
        return victimUuid != null && abuseProtectedDeaths.remove(victimUuid);
    }

    public void clearWantedAfterCapture(UUID victimUuid) {
        if (victimUuid == null) return;
        wantedCache.remove(victimUuid);
        plugin.db().deleteWantedRecord(victimUuid);
        if (plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
    }

    // ==================== EVENTOS ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvpDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) return;
        recordPvpAttack(attacker.getUniqueId(), victim.getUniqueId());
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;

        // 1. Si la víctima tenía Bounty automático de Requisitoriado -> intentar cobrar y limpiar
        DatabaseManager.WantedRecord victimWanted = wantedCache.get(victim.getUniqueId());
        if (victimWanted != null && victimWanted.bountySoles() > 0.009) {
            boolean sameClan = plugin.teams() != null && plugin.teams().areTeammates(killer, victim);
            String killerIp = getPlayerIp(killer);
            String victimIp = getPlayerIp(victim);
            if (!PvpPowerScoreMath.isValidBountyClaim(killer.getUniqueId(), victim.getUniqueId(), sameClan, killerIp, victimIp)) {
                killer.sendMessage(TextUtil.msg("<#F87171>✖ Bounty de <#FACC15>" + victim.getName()
                    + " <#F87171>no válido: mismo clan o misma IP (ni se paga ni se limpia la penalización)."));
                return;
            }
            double bounty = victimWanted.bountySoles();
            clearWantedAfterCapture(victim.getUniqueId());
            plugin.eco().withdrawOrDebt(victim, bounty);
            plugin.eco().depositUncapped(killer, bounty);
            Bukkit.broadcast(TextUtil.msg("<#4ADE80>⚖ ¡REQUISITORIADO ABATIDO! <#FACC15>" + killer.getName()
                + " <#CBD5E1>eliminó a <#F87171>" + victim.getName() + " <#CBD5E1>y cobró <#4ADE80>"
                + TextUtil.formatSoles(bounty) + "<#CBD5E1>!"));
            killer.playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
            return;
        }

        // 2. Exenciones de abuso
        if (isLawlessLocation(victim.getLocation()) || isLawlessLocation(killer.getLocation())) return;
        if (plugin.duels() != null && plugin.duels().areInActiveDuel(killer.getUniqueId(), victim.getUniqueId())) return;
        if (wasAttackedRecentlyBy(killer.getUniqueId(), victim.getUniqueId())) return;
        if (plugin.clandestine() != null) {
            UUID vid = victim.getUniqueId();
            if (plugin.clandestine().isChoroAlertActive(vid) || plugin.clandestine().isAssassinAlertActive(vid)
                    || plugin.clandestine().hasManualBounty(vid)) {
                return;
            }
        }
        if (plugin.law() != null && (plugin.law().isOnDuty(killer.getUniqueId()) || plugin.law().isOnDuty(victim.getUniqueId()))) {
            return;
        }

        // 3. Evaluar brecha de Power Score
        int attackerScore = computePowerScore(killer, killer.getInventory().getItemInMainHand());
        int victimScore = computePowerScore(victim, victim.getInventory().getItemInMainHand());
        int fairGap = plugin.getConfig().getInt("pvp_abuse.fair_gap_threshold", PvpPowerScoreMath.DEFAULT_FAIR_GAP);
        int veteranFloor = plugin.getConfig().getInt("pvp_abuse.veteran_floor", PvpPowerScoreMath.DEFAULT_VETERAN_FLOOR);
        int severeGap = plugin.getConfig().getInt("pvp_abuse.severe_gap_threshold", PvpPowerScoreMath.DEFAULT_SEVERE_GAP);

        PvpPowerScoreMath.AbuseLevel level = PvpPowerScoreMath.classifyGap(
            attackerScore, victimScore, fairGap, veteranFloor, severeGap
        );
        if (level == PvpPowerScoreMath.AbuseLevel.FAIR) return;

        // 4. Aplicar penalizaciones: lápida protegida + bloqueo 40m/80m + bounty diferido acumulado
        abuseProtectedDeaths.add(victim.getUniqueId());
        DatabaseManager.WantedRecord prev = wantedCache.get(killer.getUniqueId());
        int nextStrikes = (prev != null ? prev.strikes() : 0) + 1;
        boolean repeatVictim = prev != null && victim.getUniqueId().toString().equals(prev.lastVictimUuid());
        long addLockSec = repeatVictim
            ? plugin.getConfig().getLong("pvp_abuse.repeat_lock_seconds", PvpPowerScoreMath.REPEAT_VICTIM_LOCK_SECONDS)
            : plugin.getConfig().getLong("pvp_abuse.normal_lock_seconds", PvpPowerScoreMath.NORMAL_LOCK_SECONDS);
        long nextLockSec = (prev != null ? prev.lockRemainingSec() : 0L) + addLockSec;

        double maxPerStrike = plugin.economyConfig().abuseBountyMaxPerStrike();
        double maxTotal = plugin.economyConfig().abuseBountyMaxTotal();
        double killerBal = plugin.eco().getBalance(killer);
        double inc = PvpPowerScoreMath.computeAbuseBountyIncrement(nextStrikes, killerBal, maxPerStrike);
        double nextBounty = PvpPowerScoreMath.accumulateBounty(prev != null ? prev.bountySoles() : 0.0, inc, maxTotal);

        DatabaseManager.WantedRecord updated = new DatabaseManager.WantedRecord(
            killer.getUniqueId(), killer.getName(), nextBounty, nextStrikes,
            nextLockSec, victim.getUniqueId().toString(), System.currentTimeMillis()
        );
        wantedCache.put(killer.getUniqueId(), updated);
        plugin.db().saveWantedRecord(updated);

        String repeatNote = repeatVictim ? " (REINCIDENCIA contra el mismo jugador: +1h20m)" : "";
        killer.sendMessage(TextUtil.msg("<#F87171>⚖ ¡KILL ABUSIVO DETECTADO! <#CBD5E1>Tu Power Score (<#FACC15>"
            + attackerScore + "<#CBD5E1>) vs <#FACC15>" + victim.getName() + " (" + victimScore + ")<#CBD5E1>."
            + " Estado <#F87171><bold>REQUISITORIADO</bold>" + repeatNote + "."));
        killer.sendMessage(TextUtil.msg("<#F87171>• Servicios bloqueados: <#FACC15>" + TextUtil.formatDuration(nextLockSec)
            + " <#94A3B8>(online) · <#F87171>Bounty acumulado (se cobra al morir): <#FACC15>" + TextUtil.formatSoles(nextBounty)));
        killer.playSound(killer.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.4f);

        victim.sendMessage(TextUtil.msg("<#4ADE80>🛡 Tu lápida quedó 100% protegida por muerte abusiva. <#FACC15>"
            + killer.getName() + " <#CBD5E1>fue declarado <#F87171>REQUISITORIADO <#CBD5E1>(Bounty: <#FACC15>"
            + TextUtil.formatSoles(nextBounty) + "<#CBD5E1>)."));
        Bukkit.broadcast(TextUtil.msg("<#F87171>⚖ ¡REQUISITORIADO! <#FACC15>" + killer.getName()
            + " <#CBD5E1>abusó de <#FACC15>" + victim.getName() + " <#CBD5E1>· Recompensa permanente: <#FACC15>"
            + TextUtil.formatSoles(nextBounty) + "<#CBD5E1> (visible en TAB)."));

        if (plugin.chatTab() != null) {
            plugin.chatTab().refreshAllTabs();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommandGuard(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (p.hasPermission("ctm.admin")) return;
        if (!isServiceLocked(p.getUniqueId())) return;

        if (com.elfr8d.chichatuminecraft.util.ClanCommandGuardMath.isWantedBlockedCommand(event.getMessage())) {
            event.setCancelled(true);
            denyIfServiceLocked(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        DatabaseManager.WantedRecord rec = wantedCache.get(event.getPlayer().getUniqueId());
        if (rec != null) {
            plugin.db().saveWantedRecord(rec);
        }
    }
}
