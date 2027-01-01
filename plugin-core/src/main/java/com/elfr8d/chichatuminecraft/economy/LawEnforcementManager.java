package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.PvpPowerScoreMath;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Nuevo oficio de Ley (Fase E):
 * - Identidad dinámica por rama nobiliaria: Andina -> Rondero (San Martín) | Virreinal -> Policía (Macana).
 * - Excluyente con Choro/Asesino y bloqueado si el jugador es Requisitoriado o tiene deuda negativa.
 * - Despacho aleatorio de 1–3 oficiales con TP seguro a 15–20 bloques tras 10 segundos.
 * - Golpe melee con San Martín / Macana contra Choro descubierto, Asesino descubierto o Requisitoriado
 *   inicia Domo de Redada (Opción A: criminal + oficiales asignados).
 */
public final class LawEnforcementManager implements CommandExecutor, TabCompleter, Listener {

    public static final class DispatchAlert {
        public final UUID criminalUuid;
        public final String criminalName;
        public final String crimeKind; // "CHORO" | "ASESINO"
        public final int maxOfficers;
        public final double bountyPool;
        public final long createdAtMs;
        public final long expiresAtMs;
        public final Set<UUID> acceptedOfficers = ConcurrentHashMap.newKeySet();
        public boolean dispatchOpen = false;

        DispatchAlert(UUID criminalUuid, String criminalName, String crimeKind, int maxOfficers,
                      double bountyPool, long createdAtMs, long expiresAtMs) {
            this.criminalUuid = criminalUuid;
            this.criminalName = criminalName;
            this.crimeKind = crimeKind;
            this.maxOfficers = Math.max(1, Math.min(3, maxOfficers));
            this.bountyPool = Math.max(0.0, bountyPool);
            this.createdAtMs = createdAtMs;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final Set<UUID> onDutyOfficers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, DispatchAlert> alertsByCriminal = new ConcurrentHashMap<>();
    private BukkitTask cleanupTask;

    public LawEnforcementManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        cleanupTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            alertsByCriminal.entrySet().removeIf(e -> e.getValue().expiresAtMs <= now);
        }, 40L, 40L);
    }

    public void stop() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
        alertsByCriminal.clear();
    }

    public boolean isOnDuty(UUID uuid) {
        return uuid != null && onDutyOfficers.contains(uuid);
    }

    public int getActiveOfficerCount() {
        int n = 0;
        for (UUID u : onDutyOfficers) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline()) n++;
        }
        return n;
    }

    public String getRoleTitle(Player p) {
        if (p == null) return "Rondero";
        var prof = plugin.db().getPlayerProfile(p.getUniqueId());
        return "VIRREINAL".equalsIgnoreCase(prof.rankBranch()) ? "Policía" : "Rondero";
    }

    public void toggleDuty(Player p) {
        UUID u = p.getUniqueId();
        String role = getRoleTitle(p);
        if (onDutyOfficers.remove(u)) {
            p.sendMessage(TextUtil.msg("<#94A3B8>🛡 Saliste de servicio como <#38BDF8>" + role + "<#94A3B8>."));
            if (plugin.chatTab() != null) plugin.chatTab().refreshAllTabs();
            return;
        }
        int lvl = plugin.jobs().getJobLevel(u, JobManager.LAW_JOB_ID);
        if (lvl <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>Debes desbloquear el oficio <#38BDF8>" + role + " <#F87171>en /jobs primero."));
            return;
        }
        if (plugin.clandestine() != null && (plugin.clandestine().isChoroActive(u) || plugin.clandestine().isAssassinActive(u))) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ No puedes entrar en servicio policial mientras tienes activo Choro o Asesino."));
            return;
        }
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().hasActiveWantedOrDebt(u)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ No puedes ser " + role + " mientras estés Requisitoriado o tengas deuda negativa."));
            return;
        }
        onDutyOfficers.add(u);
        p.sendMessage(TextUtil.msg("<#38BDF8>🛡 Servicio de <bold>" + role + "</bold> ACTIVADO. <#CBD5E1>Apareces en TAB. Recibirás alertas de Choros/Asesinos y bonos PvE en Raids."));
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, SoundCategory.PLAYERS, 0.9f, 1.1f);
        if (plugin.chatTab() != null) plugin.chatTab().refreshAllTabs();
    }

    public void dispatchCriminalAlert(Player criminal, String crimeKind, int powerGap, double totalBounty) {
        if (criminal == null || !criminal.isOnline()) return;
        double roll = ThreadLocalRandom.current().nextDouble();
        int maxOfficers = PvpPowerScoreMath.rollOfficerSlots(powerGap, totalBounty, roll);
        long now = System.currentTimeMillis();
        DispatchAlert alert = new DispatchAlert(
            criminal.getUniqueId(), criminal.getName(), crimeKind,
            maxOfficers, totalBounty, now, now + 65_000L
        );
        alertsByCriminal.put(criminal.getUniqueId(), alert);

        criminal.sendMessage(TextUtil.msg("<#F87171>🚨 ¡Has sido detectado! Hasta <#FACC15>" + maxOfficers
            + " <#F87171>rondero(s)/policía(s) pueden responder a tu posición (TP en 10s)."));

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            DispatchAlert live = alertsByCriminal.get(criminal.getUniqueId());
            if (live != alert || live.expiresAtMs <= System.currentTimeMillis()) return;
            live.dispatchOpen = true;
            String crimIp = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getPlayerIp(criminal) : "";
            for (UUID oid : onDutyOfficers) {
                Player op = Bukkit.getPlayer(oid);
                if (op == null || !op.isOnline() || oid.equals(criminal.getUniqueId())) continue;
                if (plugin.teams() != null && plugin.teams().areTeammates(op, criminal)) continue;
                String oIp = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getPlayerIp(op) : "";
                if (!PvpPowerScoreMath.isValidBountyClaim(oid, criminal.getUniqueId(), false, oIp, crimIp)) continue;
                op.sendMessage(TextUtil.msg("<#38BDF8>🚨 ALERTA (" + crimeKind + "): <#FACC15>" + criminal.getName()
                    + " <#CBD5E1>· Cupos: <#4ADE80>" + maxOfficers + " <#CBD5E1>· Pool: <#FACC15>" + TextUtil.formatSoles(totalBounty)
                    + " <click:run_command:'/ley acudir " + criminal.getName() + "'><#4ADE80><bold>[ACUDIR (TP 15-20m)]</bold></click>"));
                op.playSound(op.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 0.9f, 1.25f);
            }
        }, 200L); // 10 segundos
    }

    private void handleRespond(Player officer, String criminalName) {
        if (!isOnDuty(officer.getUniqueId())) {
            officer.sendMessage(TextUtil.msg("<#F87171>Debes activar el servicio con <#38BDF8>/ley toggle <#F87171>para acudir."));
            return;
        }
        DispatchAlert matched = null;
        if (criminalName != null && !criminalName.isBlank()) {
            for (DispatchAlert a : alertsByCriminal.values()) {
                if (a.criminalName.equalsIgnoreCase(criminalName)) {
                    matched = a;
                    break;
                }
            }
        } else {
            for (DispatchAlert a : alertsByCriminal.values()) {
                if (a.dispatchOpen && a.acceptedOfficers.size() < a.maxOfficers) {
                    matched = a;
                    break;
                }
            }
        }
        if (matched == null) {
            officer.sendMessage(TextUtil.msg("<#94A3B8>No hay alertas abiertas con ese nombre."));
            return;
        }
        if (!matched.dispatchOpen) {
            long waitSec = Math.max(1L, ((matched.createdAtMs + 10_000L) - System.currentTimeMillis() + 999L) / 1000L);
            officer.sendMessage(TextUtil.msg("<#FACC15>⏳ El despacho se abre en " + waitSec + "s."));
            return;
        }
        if (!matched.acceptedOfficers.contains(officer.getUniqueId()) && matched.acceptedOfficers.size() >= matched.maxOfficers) {
            officer.sendMessage(TextUtil.msg("<#F87171>✖ Todos los cupos de esta alerta (" + matched.maxOfficers + ") ya fueron tomados."));
            return;
        }
        Player criminal = Bukkit.getPlayer(matched.criminalUuid);
        if (criminal == null || !criminal.isOnline()) {
            officer.sendMessage(TextUtil.msg("<#94A3B8>El objetivo se desconectó."));
            return;
        }
        if (plugin.teams() != null && plugin.teams().areTeammates(officer, criminal)) {
            officer.sendMessage(TextUtil.msg("<#F87171>✖ No puedes acudir contra un miembro de tu mismo clan."));
            return;
        }
        String oIp = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getPlayerIp(officer) : "";
        String cIp = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getPlayerIp(criminal) : "";
        if (!PvpPowerScoreMath.isValidBountyClaim(officer.getUniqueId(), criminal.getUniqueId(), false, oIp, cIp)) {
            officer.sendMessage(TextUtil.msg("<#F87171>✖ No puedes acudir contra la misma IP."));
            return;
        }

        matched.acceptedOfficers.add(officer.getUniqueId());
        Location tpLoc = findSafeOffsetLocation(criminal.getLocation(), 15.0, 20.0);
        officer.teleport(tpLoc);
        officer.playSound(tpLoc, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.9f, 1.0f);
        officer.sendMessage(TextUtil.msg("<#38BDF8>🛡 Llegaste a ~" + (int) tpLoc.distance(criminal.getLocation())
            + " bloques de <#FACC15>" + criminal.getName() + "<#38BDF8>. Usa tu San Martín / Macana para iniciar la Redada."));
        criminal.sendMessage(TextUtil.msg("<#F87171>🚨 ¡Un " + getRoleTitle(officer) + " viene en camino! ("
            + matched.acceptedOfficers.size() + "/" + matched.maxOfficers + ")"));
    }

    private Location findSafeOffsetLocation(Location origin, double minDist, double maxDist) {
        World w = origin.getWorld();
        if (w == null) return origin.clone();
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);
            double dist = ThreadLocalRandom.current().nextDouble(minDist, maxDist);
            int tx = (int) Math.floor(origin.getX() + Math.cos(angle) * dist);
            int tz = (int) Math.floor(origin.getZ() + Math.sin(angle) * dist);
            int ty = w.getHighestBlockYAt(tx, tz);
            Block ground = w.getBlockAt(tx, ty, tz);
            Block above1 = w.getBlockAt(tx, ty + 1, tz);
            Block above2 = w.getBlockAt(tx, ty + 2, tz);
            if (ground.getType().isSolid() && !above1.getType().isSolid() && !above2.getType().isSolid()) {
                Location res = new Location(w, tx + 0.5, ty + 1.0, tz + 0.5);
                Vector toTarget = origin.toVector().subtract(res.toVector());
                res.setDirection(toTarget);
                return res;
            }
        }
        return origin.clone().add(minDist, 1.0, 0.0);
    }

    // ==================== INTERACCIÓN: TOGGLE VISUAL & REDADA EN DOMO ====================

    @EventHandler
    public void onToggleLawWeapon(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        if (!p.isSneaking() || !AuthBridge.isAuthenticated(p)) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!ItemUtil.isLawWeapon(hand)) return;

        ItemStack swapped = ItemUtil.toggleLawWeapon(hand);
        p.getInventory().setItemInMainHand(swapped);
        boolean isMacana = ItemUtil.LAW_MACANA_ID.equals(ItemUtil.getCustomId(swapped));
        p.sendActionBar(TextUtil.mm(isMacana
            ? "<#38BDF8>🛡 Cambiado a <bold>Macana de Policía</bold>"
            : "<#38BDF8>🛡 Cambiado a <bold>San Martín de Rondero</bold>"));
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, SoundCategory.PLAYERS, 0.8f, 1.2f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLawStrikeCriminal(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player officer)) return;
        if (!(event.getEntity() instanceof Player criminal)) return;
        if (!isOnDuty(officer.getUniqueId())) return;
        if (!ItemUtil.isLawWeapon(officer.getInventory().getItemInMainHand())) return;
        if (plugin.duels() == null || plugin.duels().isInAnyActiveDuel(officer.getUniqueId())
                || plugin.duels().isInAnyActiveDuel(criminal.getUniqueId())) return;

        UUID cId = criminal.getUniqueId();
        boolean choroAlert = plugin.clandestine() != null && plugin.clandestine().isChoroAlertActive(cId);
        boolean assassinAlert = plugin.clandestine() != null && plugin.clandestine().isAssassinAlertActive(cId);
        boolean wanted = plugin.pvpAbuse() != null && plugin.pvpAbuse().hasActiveWanted(cId);
        if (!choroAlert && !assassinAlert && !wanted) return;

        boolean sameTeam = plugin.teams() != null && plugin.teams().areTeammates(officer, criminal);
        String oIp = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getPlayerIp(officer) : "";
        String cIp = plugin.pvpAbuse() != null ? plugin.pvpAbuse().getPlayerIp(criminal) : "";
        if (!PvpPowerScoreMath.isValidBountyClaim(officer.getUniqueId(), cId, sameTeam, oIp, cIp)) {
            officer.sendActionBar(TextUtil.mm("<#F87171>✖ No puedes iniciar redada contra tu clan o misma IP."));
            return;
        }

        // Opción A: Redada en domo con los oficiales asignados a la alerta (1–3)
        Set<UUID> raidOfficers = new HashSet<>();
        raidOfficers.add(officer.getUniqueId());
        DispatchAlert alert = alertsByCriminal.get(cId);
        if (alert != null) {
            raidOfficers.addAll(alert.acceptedOfficers);
        }

        boolean started = plugin.duels().startLawRaidDome(
            raidOfficers, criminal,
            () -> {
                alertsByCriminal.remove(cId);
                if (plugin.clandestine() != null) {
                    plugin.clandestine().settleLawCapture(cId, raidOfficers);
                }
            },
            () -> {
                alertsByCriminal.remove(cId);
                if (plugin.clandestine() != null) {
                    plugin.clandestine().clearTemporaryAlert(cId);
                }
                if (criminal.isOnline()) {
                    criminal.sendMessage(TextUtil.msg("<#4ADE80>✔ Escapaste/venciste a la redada. Tu alerta temporal se limpió."));
                }
            }
        );
        if (started) {
            event.setDamage(Math.min(event.getDamage(), 2.0));
        }
    }

    // ==================== COMANDO /ley (/rondero, /policia) ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Solo jugadores pueden usar /ley.");
            return true;
        }
        if (args.length == 0 || "toggle".equalsIgnoreCase(args[0])) {
            toggleDuty(p);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "lista" -> {
                List<String> names = new ArrayList<>();
                for (UUID u : onDutyOfficers) {
                    Player op = Bukkit.getPlayer(u);
                    if (op != null && op.isOnline()) {
                        names.add(op.getName() + " (" + getRoleTitle(op) + ")");
                    }
                }
                p.sendMessage(TextUtil.msg("<#38BDF8>🛡 Oficiales en servicio (" + names.size() + "): "
                    + (names.isEmpty() ? "<#94A3B8>ninguno" : "<#F8FAFC>" + String.join(", ", names))));
                if (!alertsByCriminal.isEmpty()) {
                    p.sendMessage(TextUtil.msg("<#FACC15>🚨 Alertas activas:"));
                    for (DispatchAlert a : alertsByCriminal.values()) {
                        p.sendMessage(TextUtil.msg("  <#F87171>• " + a.criminalName + " (" + a.crimeKind + ") <#94A3B8>· "
                            + a.acceptedOfficers.size() + "/" + a.maxOfficers + " oficiales · " + TextUtil.formatSoles(a.bountyPool)));
                    }
                }
            }
            case "acudir", "tp" -> handleRespond(p, args.length >= 2 ? args[1] : null);
            case "estado" -> {
                boolean duty = isOnDuty(p.getUniqueId());
                p.sendMessage(TextUtil.msg("<#38BDF8>🛡 Estado " + getRoleTitle(p) + ": "
                    + (duty ? "<#4ADE80>EN SERVICIO" : "<#94A3B8>Fuera de servicio")
                    + " <#94A3B8>· Alertas abiertas: <#FACC15>" + alertsByCriminal.size()));
            }
            default -> p.sendMessage(TextUtil.msg("<#38BDF8>🛡 Uso: /ley [toggle | lista | acudir [jugador] | estado]"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            return List.of("toggle", "lista", "acudir", "estado").stream()
                .filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2 && ("acudir".equalsIgnoreCase(args[0]) || "tp".equalsIgnoreCase(args[0]))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            return alertsByCriminal.values().stream()
                .map(a -> a.criminalName)
                .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(pref))
                .toList();
        }
        return List.of();
    }
}
