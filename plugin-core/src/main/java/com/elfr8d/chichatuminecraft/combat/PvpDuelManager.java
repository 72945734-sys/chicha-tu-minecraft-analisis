package com.elfr8d.chichatuminecraft.combat;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Motor unificado de Duelos 1v1 consensuales (/duelo) y Domos forzados (Daga de Asesino 1v1
 * y Redada de Ley 1vN con 1–3 oficiales). Sin colocar bloques reales en el mapa.
 */
public final class PvpDuelManager implements CommandExecutor, TabCompleter, Listener {

    public static final long REQUEST_TIMEOUT_MS = 60_000L;
    public static final long DUEL_DURATION_MS = 180_000L;
    public static final long FORCED_DOME_DURATION_MS = 105_000L;
    public static final double MAX_START_DISTANCE = 32.0;
    public static final double MAX_ARENA_RADIUS = 48.0;
    public static final double FORCED_DOME_RADIUS = 26.0;

    public enum DomeKind {
        CONSENSUAL_1V1,
        ASSASSIN_FORCED,
        LAW_RAID
    }

    private record DuelRequest(UUID challenger, UUID target, long expiresAtMs) {}

    private static final class ActiveDuel {
        final Set<UUID> sideA;
        final Set<UUID> sideB;
        final Set<UUID> aliveA;
        final Set<UUID> aliveB;
        final DomeKind kind;
        final String worldName;
        final double anchorX;
        final double anchorY;
        final double anchorZ;
        final double radius;
        final long expiresAtMs;
        final Runnable onSideAWin;
        final Runnable onSideBWin;
        final Runnable onTimeout;
        boolean ended = false;

        ActiveDuel(Set<UUID> sideA, Set<UUID> sideB, DomeKind kind, String worldName,
                   double anchorX, double anchorY, double anchorZ, double radius, long expiresAtMs,
                   Runnable onSideAWin, Runnable onSideBWin, Runnable onTimeout) {
            this.sideA = ConcurrentHashMap.newKeySet();
            this.sideA.addAll(sideA);
            this.sideB = ConcurrentHashMap.newKeySet();
            this.sideB.addAll(sideB);
            this.aliveA = ConcurrentHashMap.newKeySet();
            this.aliveA.addAll(sideA);
            this.aliveB = ConcurrentHashMap.newKeySet();
            this.aliveB.addAll(sideB);
            this.kind = kind;
            this.worldName = worldName;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.radius = radius;
            this.expiresAtMs = expiresAtMs;
            this.onSideAWin = onSideAWin;
            this.onSideBWin = onSideBWin;
            this.onTimeout = onTimeout;
        }

        boolean isParticipant(UUID u) {
            return sideA.contains(u) || sideB.contains(u);
        }

        boolean isForced() {
            return kind == DomeKind.ASSASSIN_FORCED || kind == DomeKind.LAW_RAID;
        }

        boolean sameSide(UUID a, UUID b) {
            return (sideA.contains(a) && sideA.contains(b)) || (sideB.contains(a) && sideB.contains(b));
        }

        Set<UUID> allParticipants() {
            Set<UUID> all = new HashSet<>(sideA);
            all.addAll(sideB);
            return all;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, List<DuelRequest>> pendingByTarget = new ConcurrentHashMap<>();
    private final Map<UUID, ActiveDuel> activeByPlayer = new ConcurrentHashMap<>();
    private final Set<ActiveDuel> activeDomes = ConcurrentHashMap.newKeySet();
    private BukkitTask tickTask;
    private BukkitTask particleTask;

    private static final Particle.DustOptions DUST_ASSASSIN = new Particle.DustOptions(Color.fromRGB(239, 68, 68), 1.4f);
    private static final Particle.DustOptions DUST_LAW = new Particle.DustOptions(Color.fromRGB(56, 189, 248), 1.4f);
    private static final Particle.DustOptions DUST_LAW_GOLD = new Particle.DustOptions(Color.fromRGB(250, 204, 21), 1.1f);

    public PvpDuelManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        particleTask = Bukkit.getScheduler().runTaskTimer(plugin, this::renderDomes, 5L, 5L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
        pendingByTarget.clear();
        activeByPlayer.clear();
        activeDomes.clear();
    }

    public static boolean isWithinArena(double dx, double dy, double dz, double maxRadius) {
        if (maxRadius <= 0.0) return false;
        return (dx * dx + dy * dy + dz * dz) <= (maxRadius * maxRadius);
    }

    public static boolean isWithinHorizontalRadius(double dx, double dz, double maxRadius) {
        if (maxRadius <= 0.0) return false;
        return (dx * dx + dz * dz) <= (maxRadius * maxRadius);
    }

    public boolean areInActiveDuel(UUID a, UUID b) {
        if (a == null || b == null || a.equals(b)) return false;
        ActiveDuel d = activeByPlayer.get(a);
        return d != null && d.isParticipant(b) && !d.sameSide(a, b);
    }

    public boolean isInAnyActiveDuel(UUID u) {
        return u != null && activeByPlayer.containsKey(u);
    }

    public boolean isInForcedDome(UUID u) {
        if (u == null) return false;
        ActiveDuel d = activeByPlayer.get(u);
        return d != null && d.isForced();
    }

    public boolean canEngageInCombat(Player attacker, Player victim) {
        if (attacker == null || victim == null) return true;
        ActiveDuel da = activeByPlayer.get(attacker.getUniqueId());
        ActiveDuel dv = activeByPlayer.get(victim.getUniqueId());
        if (da != null && da.isForced()) {
            return da == dv && !da.sameSide(attacker.getUniqueId(), victim.getUniqueId());
        }
        if (dv != null && dv.isForced()) {
            return false;
        }
        return true;
    }

    public boolean isInAnyUnrestrictedRegion(Location loc) {
        if (loc == null || loc.getWorld() == null || plugin.wg() == null) return false;
        List<String> regions = plugin.getConfig().getStringList("sorcery.pvp_unrestricted_regions");
        if (regions == null || regions.isEmpty()) return false;
        for (String regionId : regions) {
            if (regionId != null && !regionId.isBlank() && plugin.wg().isInRegion(loc, regionId.trim())) {
                return true;
            }
        }
        return false;
    }

    public boolean isUnrestrictedPvp(Player attacker, Player victim) {
        if (attacker == null || victim == null) return false;
        if (areInActiveDuel(attacker.getUniqueId(), victim.getUniqueId())) {
            return true;
        }
        return isInAnyUnrestrictedRegion(attacker.getLocation()) && isInAnyUnrestrictedRegion(victim.getLocation());
    }

    public boolean startForcedAssassinDome(Player assassin, Player victim, Runnable onAssassinWin, Runnable onVictimWinOrEscape) {
        if (assassin == null || victim == null || !assassin.isOnline() || !victim.isOnline()) return false;
        if (activeByPlayer.containsKey(assassin.getUniqueId()) || activeByPlayer.containsKey(victim.getUniqueId())) {
            return false;
        }
        Location mid = assassin.getLocation().clone().add(victim.getLocation()).multiply(0.5);
        ActiveDuel dome = new ActiveDuel(
            Set.of(assassin.getUniqueId()),
            Set.of(victim.getUniqueId()),
            DomeKind.ASSASSIN_FORCED,
            assassin.getWorld().getName(),
            mid.getX(), mid.getY(), mid.getZ(),
            FORCED_DOME_RADIUS,
            System.currentTimeMillis() + FORCED_DOME_DURATION_MS,
            onAssassinWin, onVictimWinOrEscape, onVictimWinOrEscape
        );
        registerDome(dome);
        Title title = Title.title(
            TextUtil.mm("<#EF4444><bold>🗡 ¡DUELO FORZADO!</bold>"),
            TextUtil.mm("<#FACC15>Domo de Asesino · " + (int) FORCED_DOME_RADIUS + "m · Sobrevive " + (FORCED_DOME_DURATION_MS / 1000L) + "s"),
            Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(2), Duration.ofMillis(350))
        );
        for (Player pl : List.of(assassin, victim)) {
            pl.showTitle(title);
            pl.setGliding(false);
            pl.playSound(pl.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_0, SoundCategory.PLAYERS, 0.9f, 0.85f);
        }
        assassin.sendMessage(TextUtil.msg("<#F87171>🗡 ¡Iniciaste un duelo forzado contra <#FACC15>" + victim.getName()
            + "<#F87171>! Domo activo (" + (int) FORCED_DOME_RADIUS + "m). Desconectarse = derrota automática."));
        victim.sendMessage(TextUtil.msg("<#F87171>⚠ ¡<#FACC15>" + assassin.getName()
            + " <#F87171>te atrapó en un duelo forzado de Asesino! Sobrevive <#FACC15>"
            + (FORCED_DOME_DURATION_MS / 1000L) + "s <#F87171>o derrótalo."));
        return true;
    }

    public boolean startLawRaidDome(Set<UUID> officerUuids, Player criminal, Runnable onLawWin, Runnable onCriminalWinOrEscape) {
        if (officerUuids == null || officerUuids.isEmpty() || criminal == null || !criminal.isOnline()) return false;
        if (activeByPlayer.containsKey(criminal.getUniqueId())) return false;
        Set<UUID> validOfficers = new HashSet<>();
        for (UUID u : officerUuids) {
            Player op = Bukkit.getPlayer(u);
            if (op != null && op.isOnline() && op.getWorld().equals(criminal.getWorld()) && !activeByPlayer.containsKey(u)) {
                validOfficers.add(u);
            }
        }
        if (validOfficers.isEmpty()) return false;

        Location anchor = criminal.getLocation();
        ActiveDuel dome = new ActiveDuel(
            validOfficers,
            Set.of(criminal.getUniqueId()),
            DomeKind.LAW_RAID,
            anchor.getWorld().getName(),
            anchor.getX(), anchor.getY(), anchor.getZ(),
            FORCED_DOME_RADIUS,
            System.currentTimeMillis() + FORCED_DOME_DURATION_MS,
            onLawWin, onCriminalWinOrEscape, onCriminalWinOrEscape
        );
        registerDome(dome);
        Title title = Title.title(
            TextUtil.mm("<#38BDF8><bold>🛡 ¡REDADA DE LEY!</bold>"),
            TextUtil.mm("<#FACC15>Domo activo (" + validOfficers.size() + " oficial/es) · Radio " + (int) FORCED_DOME_RADIUS + "m"),
            Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(2), Duration.ofMillis(350))
        );
        for (UUID u : dome.allParticipants()) {
            Player pl = Bukkit.getPlayer(u);
            if (pl != null && pl.isOnline()) {
                pl.showTitle(title);
                pl.setGliding(false);
                pl.playSound(pl.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_1, SoundCategory.PLAYERS, 0.9f, 1.0f);
                pl.sendMessage(TextUtil.msg("<#38BDF8>🛡 ¡Domo de Redada iniciado! <#CBD5E1>Terceros no pueden interferir. Desconectarse = derrota automática."));
            }
        }
        return true;
    }

    private void registerDome(ActiveDuel d) {
        activeDomes.add(d);
        for (UUID u : d.allParticipants()) {
            activeByPlayer.put(u, d);
        }
    }

    private void unregisterDome(ActiveDuel d) {
        d.ended = true;
        activeDomes.remove(d);
        for (UUID u : d.allParticipants()) {
            activeByPlayer.remove(u, d);
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        pendingByTarget.entrySet().removeIf(entry -> {
            entry.getValue().removeIf(r -> r.expiresAtMs() <= now);
            return entry.getValue().isEmpty();
        });

        for (ActiveDuel d : new ArrayList<>(activeDomes)) {
            if (d.ended) continue;
            if (now >= d.expiresAtMs) {
                if (d.isForced()) {
                    endForcedDome(d, null, d.onTimeout, "tiempo límite agotado (el objetivo escapó)");
                } else {
                    endConsensualDuel(d, null, "tiempo límite agotado (empate)");
                }
                continue;
            }
            if (d.kind == DomeKind.CONSENSUAL_1V1) {
                UUID aId = d.sideA.iterator().next();
                UUID bId = d.sideB.iterator().next();
                Player a = Bukkit.getPlayer(aId);
                Player b = Bukkit.getPlayer(bId);
                if (a == null || b == null || !a.isOnline() || !b.isOnline()) {
                    endConsensualDuel(d, null, "uno de los duelistas se desconectó");
                    continue;
                }
                if (!isInsideAnchor(a, d) || !isInsideAnchor(b, d)) {
                    UUID winner = !isInsideAnchor(a, d) && isInsideAnchor(b, d) ? bId
                        : (isInsideAnchor(a, d) && !isInsideAnchor(b, d) ? aId : null);
                    endConsensualDuel(d, winner, "salida de la arena de duelo (48 bloques)");
                }
            }
        }
    }

    private void renderDomes() {
        if (activeDomes.isEmpty()) return;
        for (ActiveDuel d : activeDomes) {
            if (d.ended || !d.isForced()) continue;
            World w = Bukkit.getWorld(d.worldName);
            if (w == null) continue;
            Particle.DustOptions dust = d.kind == DomeKind.ASSASSIN_FORCED ? DUST_ASSASSIN : DUST_LAW;
            int points = 32;
            for (int i = 0; i < points; i++) {
                double angle = (Math.PI * 2.0 * i) / points;
                double px = d.anchorX + Math.cos(angle) * d.radius;
                double pz = d.anchorZ + Math.sin(angle) * d.radius;
                for (double dy = 0.5; dy <= 4.5; dy += 2.0) {
                    Particle.DustOptions pOpt = (d.kind == DomeKind.LAW_RAID && dy == 2.5) ? DUST_LAW_GOLD : dust;
                    w.spawnParticle(Particle.DUST, px, d.anchorY + dy, pz, 1, 0, 0, 0, 0, pOpt);
                }
            }
        }
    }

    private static boolean isInsideAnchor(Player p, ActiveDuel d) {
        World w = p.getWorld();
        if (w == null || !d.worldName.equals(w.getName())) return false;
        Location loc = p.getLocation();
        return isWithinArena(loc.getX() - d.anchorX, loc.getY() - d.anchorY, loc.getZ() - d.anchorZ, d.radius);
    }

    private void endConsensualDuel(ActiveDuel d, UUID winnerUuid, String reason) {
        if (d.ended) return;
        unregisterDome(d);
        Player winner = winnerUuid != null ? Bukkit.getPlayer(winnerUuid) : null;
        String msg = winner != null
            ? "<#FACC15>⚔ Duelo finalizado: <#4ADE80><bold>" + winner.getName() + "</bold> <#CBD5E1>ganó (" + reason + ")."
            : "<#94A3B8>⚔ Duelo finalizado: " + reason + ".";
        for (UUID u : d.allParticipants()) {
            Player pl = Bukkit.getPlayer(u);
            if (pl != null && pl.isOnline()) {
                pl.sendMessage(TextUtil.msg(msg));
                pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 0.9f);
            }
        }
    }

    private void endForcedDome(ActiveDuel d, Boolean sideAWon, Runnable callback, String reason) {
        if (d.ended) return;
        unregisterDome(d);
        String prefix = d.kind == DomeKind.ASSASSIN_FORCED ? "<#F87171>🗡 Duelo de Asesino" : "<#38BDF8>🛡 Redada de Ley";
        for (UUID u : d.allParticipants()) {
            Player pl = Bukkit.getPlayer(u);
            if (pl != null && pl.isOnline()) {
                pl.sendMessage(TextUtil.msg(prefix + " finalizada: <#CBD5E1>" + reason + "."));
                pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, sideAWon == null ? 0.9f : 1.15f);
            }
        }
        if (callback != null) {
            try {
                callback.run();
            } catch (Throwable ignored) {
            }
        }
    }

    // ==================== CONTENCIÓN SELECTIVA Y ANTI-ESCAPE ====================

    private boolean isEscapeLockedCriminal(UUID uuid) {
        return plugin.clandestine() != null
            && (plugin.clandestine().isChoroAlertActive(uuid) || plugin.clandestine().isAssassinAlertActive(uuid));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        Location to = event.getTo();
        if (to == null) return;
        UUID u = p.getUniqueId();

        ActiveDuel d = activeByPlayer.get(u);
        if (d != null && d.isForced() && to.getWorld().getName().equals(d.worldName)) {
            double dx = to.getX() - d.anchorX;
            double dz = to.getZ() - d.anchorZ;
            double distSq = dx * dx + dz * dz;
            double limit = d.radius - 0.6;
            if (distSq > (limit * limit)) {
                Vector push = new Vector(-dx, 0.12, -dz).normalize().multiply(0.55);
                p.setVelocity(push);
                p.sendActionBar(TextUtil.mm("<#F87171>⛔ No puedes salir del domo de duelo."));
                event.setTo(event.getFrom());
                return;
            }
        }

        // Rebote suave para criminales con alerta activa intentando entrar a zona segura (PVP=DENY)
        if (isEscapeLockedCriminal(u) && plugin.wg() != null
                && !plugin.wg().isPvpDenied(event.getFrom()) && plugin.wg().isPvpDenied(to)) {
            event.setCancelled(true);
            Vector back = event.getFrom().toVector().subtract(to.toVector());
            if (back.lengthSquared() < 0.001) back = p.getLocation().getDirection().multiply(-1);
            back.setY(0.15).normalize().multiply(0.5);
            p.setVelocity(back);
            p.sendActionBar(TextUtil.mm("<#F87171>🚨 ¡No puedes entrar a zona segura mientras estás descubierto!"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        UUID u = p.getUniqueId();
        var cause = event.getCause();
        if (cause == PlayerTeleportEvent.TeleportCause.PLUGIN) return;
        if (isInForcedDome(u) || isEscapeLockedCriminal(u)) {
            event.setCancelled(true);
            p.sendActionBar(TextUtil.mm("<#F87171>⛔ Teletransporte bloqueado durante el duelo/alerta."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onToggleGlide(EntityToggleGlideEvent event) {
        if (!(event.getEntity() instanceof Player p) || !event.isGliding()) return;
        UUID u = p.getUniqueId();
        if (isInForcedDome(u) || isEscapeLockedCriminal(u)) {
            event.setCancelled(true);
            p.sendActionBar(TextUtil.mm("<#F87171>⛔ Elytra bloqueada durante el duelo/alerta."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPearlLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof EnderPearl)) return;
        if (!(event.getEntity().getShooter() instanceof Player p)) return;
        UUID u = p.getUniqueId();
        if (isInForcedDome(u) || isEscapeLockedCriminal(u)) {
            event.setCancelled(true);
            p.sendActionBar(TextUtil.mm("<#F87171>⛔ Ender Pearl bloqueada durante el duelo/alerta."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChorusConsume(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() != org.bukkit.Material.CHORUS_FRUIT) return;
        UUID u = event.getPlayer().getUniqueId();
        if (isInForcedDome(u) || isEscapeLockedCriminal(u)) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(TextUtil.mm("<#F87171>⛔ Chorus Fruit bloqueada durante el duelo/alerta."));
        }
    }

    private boolean isBlockedProtectedLocation(Location loc) {
        if (plugin.wg() == null || loc == null) return false;
        return plugin.wg().isPvpDenied(loc)
            || (plugin.wg().isInAnyProtectedRegion(loc) && !isInAnyUnrestrictedRegion(loc));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onAllowConsensualDuelDamage(EntityDamageByEntityEvent event) {
        if (!event.isCancelled()) return;
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) return;
        ActiveDuel d = activeByPlayer.get(attacker.getUniqueId());
        if (d == null || d.ended || d.kind != DomeKind.CONSENSUAL_1V1) return;
        if (!d.isParticipant(victim.getUniqueId()) || d.sameSide(attacker.getUniqueId(), victim.getUniqueId())) return;
        if (isBlockedProtectedLocation(attacker.getLocation()) || isBlockedProtectedLocation(victim.getLocation())) return;
        if (plugin.teams() != null && plugin.teams().areTeammatesOrAllies(attacker, victim)) {
            event.setCancelled(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDomeDamageIsolation(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) return;
        if (!canEngageInCombat(attacker, victim)) {
            event.setCancelled(true);
            attacker.sendActionBar(TextUtil.mm("<#94A3B8>⛔ No puedes interferir en un duelo/redada en curso."));
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        UUID dead = event.getEntity().getUniqueId();
        ActiveDuel d = activeByPlayer.get(dead);
        if (d == null || d.ended) return;
        if (d.kind == DomeKind.CONSENSUAL_1V1) {
            UUID opp = d.sideA.contains(dead) ? d.sideB.iterator().next() : d.sideA.iterator().next();
            endConsensualDuel(d, opp, "derrota en combate");
            return;
        }
        d.aliveA.remove(dead);
        d.aliveB.remove(dead);
        if (d.aliveB.isEmpty()) {
            endForcedDome(d, true, d.onSideAWin, "objetivo eliminado");
        } else if (d.aliveA.isEmpty()) {
            endForcedDome(d, false, d.onSideBWin, "el objetivo venció");
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID u = event.getPlayer().getUniqueId();
        pendingByTarget.remove(u);
        ActiveDuel d = activeByPlayer.get(u);
        if (d == null || d.ended) return;
        if (d.kind == DomeKind.CONSENSUAL_1V1) {
            UUID opp = d.sideA.contains(u) ? d.sideB.iterator().next() : d.sideA.iterator().next();
            endConsensualDuel(d, opp, event.getPlayer().getName() + " abandonó el duelo");
            return;
        }
        // Combat Log en domo forzado = derrota automática del bando que se desconecta
        d.aliveA.remove(u);
        d.aliveB.remove(u);
        if (d.aliveB.isEmpty()) {
            endForcedDome(d, true, d.onSideAWin, event.getPlayer().getName() + " se desconectó (derrota automática)");
        } else if (d.aliveA.isEmpty()) {
            endForcedDome(d, false, d.onSideBWin, event.getPlayer().getName() + " se desconectó (derrota automática)");
        }
    }

    // ==================== COMANDO /duelo ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Solo jugadores pueden usar /duelo.");
            return true;
        }
        if (args.length == 0) {
            p.sendMessage(TextUtil.msg("<#FACC15>⚔ Uso: <#F8FAFC>/duelo <jugador> <#475569>| <#F8FAFC>aceptar [jugador] <#475569>| <#F8FAFC>rechazar [jugador] <#475569>| <#F8FAFC>cancelar <#475569>| <#F8FAFC>estado"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "aceptar", "accept" -> handleAccept(p, args.length >= 2 ? args[1] : null);
            case "rechazar", "decline" -> handleDecline(p, args.length >= 2 ? args[1] : null);
            case "cancelar", "rendirse", "forfeit" -> handleCancel(p);
            case "estado", "status" -> handleStatus(p);
            default -> handleChallenge(p, args[0]);
        }
        return true;
    }

    private void handleChallenge(Player challenger, String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null || !target.isOnline()) {
            challenger.sendMessage(TextUtil.msg("<#F87171>✖ El jugador <#FACC15>" + targetName + " <#F87171>no está conectado."));
            return;
        }
        if (target.getUniqueId().equals(challenger.getUniqueId())) {
            challenger.sendMessage(TextUtil.msg("<#F87171>✖ No puedes retarte a ti mismo."));
            return;
        }
        if (activeByPlayer.containsKey(challenger.getUniqueId()) || activeByPlayer.containsKey(target.getUniqueId())) {
            challenger.sendMessage(TextUtil.msg("<#F87171>✖ Uno de los jugadores ya está en un duelo activo."));
            return;
        }
        if (!challenger.getWorld().equals(target.getWorld())
            || challenger.getLocation().distanceSquared(target.getLocation()) > (MAX_START_DISTANCE * MAX_START_DISTANCE)) {
            challenger.sendMessage(TextUtil.msg("<#F87171>✖ Debes estar en el mismo mundo y a menos de <#FACC15>" + (int) MAX_START_DISTANCE + " bloques <#F87171>de " + target.getName() + "."));
            return;
        }
        if (isBlockedProtectedLocation(challenger.getLocation()) || isBlockedProtectedLocation(target.getLocation())) {
            challenger.sendMessage(TextUtil.msg("<#F87171>🛡 No pueden iniciar un duelo dentro de una zona protegida. Salgan fuera de su parcela o zona segura."));
            return;
        }

        long now = System.currentTimeMillis();
        List<DuelRequest> list = pendingByTarget.computeIfAbsent(target.getUniqueId(), k -> new ArrayList<>());
        list.removeIf(r -> r.expiresAtMs() <= now || r.challenger().equals(challenger.getUniqueId()));
        list.add(new DuelRequest(challenger.getUniqueId(), target.getUniqueId(), now + REQUEST_TIMEOUT_MS));

        challenger.sendMessage(TextUtil.msg("<#4ADE80>⚔ Reto de duelo (100% daño mágico puro) enviado a <#FACC15>" + target.getName() + "<#4ADE80>. Expira en 60s."));
        challenger.playSound(challenger.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.8f, 1.2f);
        target.sendMessage(TextUtil.msg("<#FACC15>⚔ " + challenger.getName() + " <#CBD5E1>te reta a un <#F87171>Duelo 1v1 (100% daño mágico puro, sin caps)<#CBD5E1>. Usa <#4ADE80>/duelo aceptar " + challenger.getName() + " <#CBD5E1>o <#F87171>/duelo rechazar " + challenger.getName() + "<#CBD5E1>."));
        target.playSound(target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9f, 1.1f);
    }

    private void handleAccept(Player target, String challengerName) {
        if (activeByPlayer.containsKey(target.getUniqueId())) {
            target.sendMessage(TextUtil.msg("<#F87171>✖ Ya estás en un duelo activo."));
            return;
        }
        long now = System.currentTimeMillis();
        List<DuelRequest> list = pendingByTarget.get(target.getUniqueId());
        if (list == null || list.isEmpty()) {
            target.sendMessage(TextUtil.msg("<#94A3B8>No tienes retos de duelo pendientes."));
            return;
        }
        list.removeIf(r -> r.expiresAtMs() <= now);
        DuelRequest matched = null;
        if (challengerName != null && !challengerName.isBlank()) {
            Player ch = Bukkit.getPlayerExact(challengerName);
            if (ch != null) {
                for (DuelRequest r : list) {
                    if (r.challenger().equals(ch.getUniqueId())) {
                        matched = r;
                        break;
                    }
                }
            }
        } else if (!list.isEmpty()) {
            matched = list.get(list.size() - 1);
        }
        if (matched == null) {
            target.sendMessage(TextUtil.msg("<#F87171>✖ No se encontró ese reto pendiente."));
            return;
        }
        list.remove(matched);
        if (list.isEmpty()) pendingByTarget.remove(target.getUniqueId());

        Player challenger = Bukkit.getPlayer(matched.challenger());
        if (challenger == null || !challenger.isOnline() || activeByPlayer.containsKey(challenger.getUniqueId())) {
            target.sendMessage(TextUtil.msg("<#F87171>✖ El retador ya no está disponible."));
            return;
        }
        if (!challenger.getWorld().equals(target.getWorld())
            || challenger.getLocation().distanceSquared(target.getLocation()) > (MAX_START_DISTANCE * MAX_START_DISTANCE)) {
            target.sendMessage(TextUtil.msg("<#F87171>✖ Deben estar a menos de " + (int) MAX_START_DISTANCE + " bloques en el mismo mundo."));
            return;
        }
        if (isBlockedProtectedLocation(challenger.getLocation()) || isBlockedProtectedLocation(target.getLocation())) {
            target.sendMessage(TextUtil.msg("<#F87171>🛡 No pueden iniciar un duelo dentro de una zona protegida. Salgan fuera de su parcela o zona segura."));
            return;
        }

        double ax = (challenger.getLocation().getX() + target.getLocation().getX()) * 0.5;
        double ay = (challenger.getLocation().getY() + target.getLocation().getY()) * 0.5;
        double az = (challenger.getLocation().getZ() + target.getLocation().getZ()) * 0.5;
        ActiveDuel duel = new ActiveDuel(
            Set.of(challenger.getUniqueId()),
            Set.of(target.getUniqueId()),
            DomeKind.CONSENSUAL_1V1,
            challenger.getWorld().getName(),
            ax, ay, az,
            MAX_ARENA_RADIUS,
            now + DUEL_DURATION_MS,
            null, null, null
        );
        registerDome(duel);

        Title title = Title.title(
            TextUtil.mm("<#F87171><bold>⚔ ¡DUELO 1v1!</bold>"),
            TextUtil.mm("<#FACC15>100% Daño Puro · Radio 48m · 3 min"),
            Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400))
        );
        for (Player pl : List.of(challenger, target)) {
            pl.showTitle(title);
            pl.playSound(pl.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_0, SoundCategory.PLAYERS, 0.9f, 1.0f);
            pl.sendMessage(TextUtil.msg("<#FACC15>⚔ ¡Duelo iniciado entre <#F8FAFC>" + challenger.getName() + " <#FACC15>y <#F8FAFC>" + target.getName()
                + "<#FACC15>! 100% daño mágico puro (3 min · radio 48 bloques)."));
        }
    }

    private void handleDecline(Player target, String challengerName) {
        List<DuelRequest> list = pendingByTarget.get(target.getUniqueId());
        if (list == null || list.isEmpty()) {
            target.sendMessage(TextUtil.msg("<#94A3B8>No tienes retos de duelo pendientes."));
            return;
        }
        if (challengerName == null || challengerName.isBlank()) {
            list.clear();
            pendingByTarget.remove(target.getUniqueId());
            target.sendMessage(TextUtil.msg("<#94A3B8>Rechazaste todos los retos pendientes."));
            return;
        }
        Player ch = Bukkit.getPlayerExact(challengerName);
        if (ch != null && list.removeIf(r -> r.challenger().equals(ch.getUniqueId()))) {
            if (list.isEmpty()) pendingByTarget.remove(target.getUniqueId());
            target.sendMessage(TextUtil.msg("<#94A3B8>Rechazaste el reto de " + ch.getName() + "."));
            ch.sendMessage(TextUtil.msg("<#94A3B8>" + target.getName() + " rechazó tu reto de duelo."));
        } else {
            target.sendMessage(TextUtil.msg("<#F87171>✖ No había reto pendiente de " + challengerName + "."));
        }
    }

    private void handleCancel(Player p) {
        ActiveDuel d = activeByPlayer.get(p.getUniqueId());
        if (d != null) {
            if (d.isForced()) {
                p.sendMessage(TextUtil.msg("<#F87171>⛔ No puedes cancelar un duelo forzado o redada."));
                return;
            }
            UUID opp = d.sideA.contains(p.getUniqueId()) ? d.sideB.iterator().next() : d.sideA.iterator().next();
            endConsensualDuel(d, opp, p.getName() + " se rindió");
            return;
        }
        boolean removedAny = false;
        for (var entry : pendingByTarget.entrySet()) {
            if (entry.getValue().removeIf(r -> r.challenger().equals(p.getUniqueId()))) {
                removedAny = true;
            }
        }
        p.sendMessage(TextUtil.msg(removedAny
            ? "<#94A3B8>Cancelaste tu reto de duelo pendiente."
            : "<#94A3B8>No tienes duelos activos ni retos enviados."));
    }

    private void handleStatus(Player p) {
        ActiveDuel d = activeByPlayer.get(p.getUniqueId());
        if (d != null) {
            long remSec = Math.max(0L, (d.expiresAtMs - System.currentTimeMillis()) / 1000L);
            p.sendMessage(TextUtil.msg("<#FACC15>⚔ Duelo activo (" + d.kind.name() + ") · Quedan <#38BDF8>" + remSec + "s<#94A3B8>."));
            return;
        }
        List<DuelRequest> list = pendingByTarget.get(p.getUniqueId());
        if (list != null && !list.isEmpty()) {
            p.sendMessage(TextUtil.msg("<#FACC15>⚔ Tienes " + list.size() + " reto(s) de duelo pendiente(s). Usa <#4ADE80>/duelo aceptar<#FACC15>."));
        } else {
            p.sendMessage(TextUtil.msg("<#94A3B8>Sin duelo activo ni retos pendientes."));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            List<String> opts = new ArrayList<>(List.of("aceptar", "rechazar", "cancelar", "estado"));
            for (Player pl : Bukkit.getOnlinePlayers()) {
                if (!(sender instanceof Player self) || !self.getUniqueId().equals(pl.getUniqueId())) {
                    opts.add(pl.getName());
                }
            }
            return opts.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(pref)).toList();
        }
        if (args.length == 2 && ("aceptar".equalsIgnoreCase(args[0]) || "rechazar".equalsIgnoreCase(args[0]))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(pref))
                .toList();
        }
        return List.of();
    }
}
