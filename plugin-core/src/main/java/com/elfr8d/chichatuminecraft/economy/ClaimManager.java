package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import com.sk89q.worldedit.math.BlockVector3;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockBreakEvent;
import net.momirealms.craftengine.bukkit.api.event.CustomBlockPlaceEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Native protection blocks manager over WorldGuard API + BetterTeams + SQLite (Spec 01 §2).
 *   - ctm:claim_10 (10x10, r=5, 3,500 S/, N0+)
 *   - ctm:claim_25 (25x25, r=12, 18,000 S/, N1+)
 *   - ctm:claim_50 (50x50, r=25, 75,000 S/ + 4 ctm:osmium_ingot, N3+)
 */
public final class ClaimManager implements Listener {

    public record ClaimSpec(String id, String displayName, int radius, double priceSoles, int osmiumCost, int minRank) {}

    public static final List<ClaimSpec> SPECS = List.of(
        new ClaimSpec("ctm:claim_10", "Hito de Piedra (10×10)", 5, 3500.0, 0, 0),
        new ClaimSpec("ctm:claim_25", "Apacheta de Cobalto (25×25)", 12, 18000.0, 0, 1),
        new ClaimSpec("ctm:claim_50", "Monolito de Osmio (50×50)", 25, 75000.0, 4, 3)
    );

    private final ChichaTuMinecraftCore plugin;

    public ClaimManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public List<ClaimSpec> getSpecs() {
        var eco = plugin.economyConfig();
        return List.of(
            new ClaimSpec("ctm:claim_10", "Hito de Piedra (10×10)", 5, eco.claim10Price(), 0, 0),
            new ClaimSpec("ctm:claim_25", "Apacheta de Cobalto (25×25)", 12, eco.claim25Price(), 0, 1),
            new ClaimSpec("ctm:claim_50", "Monolito de Osmio (50×50)", 25, eco.claim50Price(), eco.claim50OsmiumCost(), 3)
        );
    }

    public Optional<ClaimSpec> getSpecById(String blockId) {
        return getSpecs().stream().filter(s -> s.id().equals(blockId)).findFirst();
    }

    public static Optional<ClaimSpec> getSpec(String blockId) {
        return SPECS.stream().filter(s -> s.id().equals(blockId)).findFirst();
    }

    public static int maxClaimsForRank(int rankLevel) {
        return switch (Math.max(0, Math.min(5, rankLevel))) {
            case 0 -> 1;
            case 1 -> 2;
            case 2 -> 3;
            case 3 -> 4;
            case 4 -> 5;
            default -> 6;
        };
    }

    public List<DatabaseManager.ClaimRecord> getPlayerClaims(UUID uuid) {
        return plugin.db().getClaimsByOwner(uuid);
    }

    public boolean buyClaimBlock(Player p, ClaimSpec spec) {
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        if (profile.rankLevel() < spec.minRank()) {
            p.sendMessage(TextUtil.msg("<#F87171>Requiere Rango N" + spec.minRank() + " para adquirir " + spec.displayName() + ". Revisa <#FACC15>/rangos<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (spec.osmiumCost() > 0 && ItemUtil.countCustomItem(p, "ctm:osmium_ingot") < spec.osmiumCost()) {
            p.sendMessage(TextUtil.msg("<#F87171>Necesitas <#22D3EE>" + spec.osmiumCost() + " Lingotes de Osmio <#F87171>en tu inventario."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().has(p, spec.priceSoles())) {
            double missing = spec.priceSoles() - plugin.eco().getBalance(p);
            p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing) + " <#F87171>— Usa <#FACC15>/jobs <#F87171>o <#FACC15>/vender<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().withdraw(p, spec.priceSoles())) {
            return false;
        }
        if (spec.osmiumCost() > 0) {
            ItemUtil.consumeCustomItem(p, "ctm:osmium_ingot", spec.osmiumCost());
        }
        ItemUtil.giveOrDrop(p, ItemUtil.buildItem(spec.id(), 1));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.15f);
        p.sendMessage(TextUtil.msg("<#4ADE80>✔ Adquiriste <#FACC15>" + spec.displayName() + "<#4ADE80>. Colócalo en el suelo para proteger tu parcela."));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceClaimBlock(CustomBlockPlaceEvent event) {
        String blockId = event.customBlock().id().asString();
        Optional<ClaimSpec> opt = getSpecById(blockId);
        if (opt.isEmpty()) return;

        ClaimSpec spec = opt.get();
        Player p = event.player();
        Location loc = event.location();
        World world = loc.getWorld();

        if (plugin.isRinconada(world)) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>No puedes proteger parcelas en La Rinconada (la dimensión se reinicia cada día a las 6:00 AM)."));
            return;
        }

        if (!plugin.wg().isAvailable()) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>WorldGuard no está activo; no se pudo crear la protección."));
            return;
        }

        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        int maxClaims = maxClaimsForRank(profile.rankLevel());
        List<DatabaseManager.ClaimRecord> existing = plugin.db().getClaimsByOwner(p.getUniqueId());
        if (existing.size() >= maxClaims && !p.hasPermission("ctm.admin")) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu límite de <#FACC15>" + maxClaims + " <#F87171>parcelas. Asciende de rango en <#FACC15>/rangos<#F87171>."));
            return;
        }

        int r = spec.radius();
        BlockVector3 min = BlockVector3.at(loc.getBlockX() - r, world.getMinHeight(), loc.getBlockZ() - r);
        BlockVector3 max = BlockVector3.at(loc.getBlockX() + r, world.getMaxHeight() - 1, loc.getBlockZ() + r);

        if (plugin.wg().overlapsAnyRegion(world, min, max, null)) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>Esta parcela se superpone con otra zona protegida (Spawn, Las Cucardas o parcela vecina)."));
            return;
        }

        String regionId = "ctm_claim_" + p.getUniqueId().toString().substring(0, 8) + "_" + System.currentTimeMillis() % 100000;
        Set<UUID> clanMembers = plugin.teams().getTeamMemberUuids(p);
        boolean ok = plugin.wg().createClaimRegion(world, regionId, min, max, p.getUniqueId(), clanMembers);
        if (!ok) {
            event.setCancelled(true);
            p.sendMessage(TextUtil.msg("<#F87171>No se pudo registrar la región en WorldGuard."));
            return;
        }

        DatabaseManager.ClaimRecord newRec = new DatabaseManager.ClaimRecord(
            regionId, p.getUniqueId(), world.getName(), spec.id(),
            loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), r, System.currentTimeMillis()
        );
        plugin.db().saveClaim(newRec);

        p.playSound(loc, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        p.sendMessage(TextUtil.msg("<#4ADE80>🛡 ¡Parcela creada! <#FACC15>" + spec.displayName()
            + " <#CBD5E1>(PvP OFF · Explosiones OFF · Clan sincronizado: <#38BDF8>" + Math.max(0, clanMembers.size() - 1) + " aliados<#CBD5E1>)."));
        p.sendMessage(TextUtil.msg("<#38BDF8>✦ Mostrando radio de protección con partículas (15s). Haz clic derecho en el bloque para volver a verlo."));
        showClaimBorder(p, newRec);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakClaimBlock(CustomBlockBreakEvent event) {
        String blockId = event.customBlock().id().asString();
        if (getSpecById(blockId).isEmpty()) return;

        Location loc = event.location();
        World world = loc.getWorld();
        Optional<DatabaseManager.ClaimRecord> recOpt = plugin.db().getClaimAtBlock(
            world.getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (recOpt.isEmpty()) return;

        DatabaseManager.ClaimRecord rec = recOpt.get();
        Player breaker = Bukkit.getPlayer(event.player().uuid());
        if (breaker != null && !breaker.getUniqueId().equals(rec.ownerUuid()) && !breaker.hasPermission("ctm.admin")) {
            event.setCancelled(true);
            breaker.sendMessage(TextUtil.msg("<#F87171>Solo el dueño de esta parcela puede retirar el bloque de protección."));
            return;
        }

        plugin.wg().removeRegion(world, rec.regionId());
        plugin.db().deleteClaim(rec.regionId());
        if (breaker != null) {
            breaker.playSound(loc, Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.0f);
            breaker.sendMessage(TextUtil.msg("<#FACC15>⚠ Protección removida y bloque recuperado."));
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInspectClaimBlock(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        var b = event.getClickedBlock();
        Optional<DatabaseManager.ClaimRecord> recOpt = plugin.db().getClaimAtBlock(
            b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (recOpt.isEmpty()) return;

        Player p = event.getPlayer();
        DatabaseManager.ClaimRecord rec = recOpt.get();
        int size = rec.radius() * 2 + 1;
        p.sendMessage(TextUtil.msg("<#38BDF8>🛡 Parcela <#FACC15>" + size + "×" + size
            + " <#CBD5E1>centrada en [" + rec.x() + ", " + rec.y() + ", " + rec.z() + "] · Mostrando perímetro (15s)."));
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
        showClaimBorder(p, rec);
    }

    public int showAllPlayerClaimBorders(Player p) {
        List<DatabaseManager.ClaimRecord> list = plugin.db().getClaimsByOwner(p.getUniqueId());
        int shown = 0;
        for (DatabaseManager.ClaimRecord rec : list) {
            if (p.getWorld().getName().equals(rec.world())) {
                showClaimBorder(p, rec);
                shown++;
            }
        }
        return shown;
    }

    /**
     * Renders a client-only 3D particle perimeter (cyan borders + gold corner pillars) for 15 seconds.
     */
    public void showClaimBorder(Player p, DatabaseManager.ClaimRecord rec) {
        World w = Bukkit.getWorld(rec.world());
        if (w == null || !p.getWorld().equals(w)) return;

        final double minX = rec.x() - rec.radius();
        final double maxX = rec.x() + rec.radius() + 1.0;
        final double minZ = rec.z() - rec.radius();
        final double maxZ = rec.z() + rec.radius() + 1.0;
        final Particle.DustOptions cyanDust = new Particle.DustOptions(Color.fromRGB(56, 189, 248), 1.35f);
        final Particle.DustOptions goldDust = new Particle.DustOptions(Color.fromRGB(250, 204, 21), 1.7f);
        final double step = rec.radius() >= 20 ? 2.0 : 1.0;

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!p.isOnline() || !p.getWorld().equals(w) || ticks >= 30) {
                    cancel();
                    return;
                }
                ticks++;
                double baseY = Math.max(w.getMinHeight() + 1, p.getLocation().getY() + 0.5);
                // 2 horizontal rings (feet+0.5 and +2.5)
                for (double yOff : new double[]{0.0, 2.2}) {
                    double y = baseY + yOff;
                    for (double x = minX; x <= maxX; x += step) {
                        p.spawnParticle(Particle.DUST, x, y, minZ, 1, 0, 0, 0, 0, cyanDust);
                        p.spawnParticle(Particle.DUST, x, y, maxZ, 1, 0, 0, 0, 0, cyanDust);
                    }
                    for (double z = minZ; z <= maxZ; z += step) {
                        p.spawnParticle(Particle.DUST, minX, y, z, 1, 0, 0, 0, 0, cyanDust);
                        p.spawnParticle(Particle.DUST, maxX, y, z, 1, 0, 0, 0, 0, cyanDust);
                    }
                }
                // 4 vertical gold corner beacons
                double[][] corners = {{minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ}};
                for (double[] c : corners) {
                    for (double dy = -1.0; dy <= 7.0; dy += 1.0) {
                        p.spawnParticle(Particle.DUST, c[0], baseY + dy, c[1], 1, 0, 0, 0, 0, goldDust);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    @EventHandler
    public void onJoinSyncClan(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> syncClanClaims(event.getPlayer()), 40L);
    }

    public void syncClanClaims(Player player) {
        if (player == null) return;
        syncClanClaimsForUuid(player.getUniqueId());
    }

    public void syncClanClaimsForUuid(UUID ownerUuid) {
        if (ownerUuid == null || !plugin.wg().isAvailable()) return;
        Set<UUID> members = plugin.teams().getTeamMemberUuids(ownerUuid);
        for (DatabaseManager.ClaimRecord rec : plugin.db().getClaimsByOwner(ownerUuid)) {
            World w = Bukkit.getWorld(rec.world());
            if (w != null) {
                plugin.wg().syncMembers(w, rec.regionId(), rec.ownerUuid(), members);
            }
        }
    }

    public void syncClanClaimsForUuids(java.util.Collection<UUID> uuids) {
        if (uuids == null || uuids.isEmpty() || !plugin.wg().isAvailable()) return;
        for (UUID uid : new java.util.HashSet<>(uuids)) {
            syncClanClaimsForUuid(uid);
        }
    }
}
