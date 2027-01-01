package com.elfr8d.chichatuminecraft.boss;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Invocación diaria privada de Minibosses y Bosses para Cazador Nv. 11–16 ({@code /cazador}).
 * Área instanciada de 30 bloques, aviso de 3s al salir antes de despawnear, aislamiento total
 * de daño/agro al invocador y 1 invocación diaria (reinicio 00:00 America/Lima).
 */
public final class HunterBossSummonManager implements CommandExecutor, TabCompleter, Listener {

    public static final double ARENA_RADIUS = 30.0;
    public static final long EXIT_GRACE_MS = 3_000L;
    public static final long MAX_DUEL_MS = 600_000L;

    public record HunterBossTier(
        int requiredLevel,
        String hunterTitle,
        String bossId,
        String bossName,
        String dimensionLabel,
        String materialIconName
    ) {}

    private static final List<HunterBossTier> TIERS = List.of(
        new HunterBossTier(11, "Rastreador del Monte", "chullachaqui", "Chullachaqui", "Overworld", "MOSS_BLOCK"),
        new HunterBossTier(12, "Cazador de Espectros", "el_tunche", "El Tunche", "Overworld", "SOUL_LANTERN"),
        new HunterBossTier(13, "Purificador del Azufre", "supay_azufre", "Supay de Azufre", "Nether", "BLAZE_POWDER"),
        new HunterBossTier(14, "Señor de la Mina", "el_muki", "El Muki", "Nether / La Rinconada", "RAW_GOLD"),
        new HunterBossTier(15, "Vigia del Vacío", "centinela_vacio", "Centinela del Vacío", "El End", "ENDER_EYE"),
        new HunterBossTier(16, "Matador de Amaru", "amaru", "Amaru", "El End", "DRAGON_HEAD")
    );

    private static final class ActiveSummon {
        final UUID summonerUuid;
        final UUID bossEntityUuid;
        final BossSpawnManager.BossSpec spec;
        final String worldName;
        final double anchorX, anchorY, anchorZ;
        final long expiresAtMs;
        long outsideSinceMs = 0L;

        ActiveSummon(UUID summonerUuid, UUID bossEntityUuid, BossSpawnManager.BossSpec spec,
                     String worldName, double anchorX, double anchorY, double anchorZ, long expiresAtMs) {
            this.summonerUuid = summonerUuid;
            this.bossEntityUuid = bossEntityUuid;
            this.spec = spec;
            this.worldName = worldName;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private static final int[] TIER_SLOTS = {10, 12, 14, 28, 30, 32};
    private static final int SLOT_BACK = 49;
    private static final int SLOT_CLOSE = 53;

    private static final class SummonGuiHolder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, ActiveSummon> bySummoner = new ConcurrentHashMap<>();
    private final Map<UUID, ActiveSummon> byBossEntity = new ConcurrentHashMap<>();
    private BukkitTask monitorTask;

    public HunterBossSummonManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public static List<HunterBossTier> tiers() {
        return TIERS;
    }

    public static HunterBossTier tierForLevel(int level) {
        for (HunterBossTier t : TIERS) {
            if (t.requiredLevel() == level) return t;
        }
        return null;
    }

    public static List<HunterBossTier> unlockedTiers(int hunterLevel) {
        return TIERS.stream().filter(t -> hunterLevel >= t.requiredLevel()).toList();
    }

    public static boolean isWithinArena(double dx, double dy, double dz, double radius) {
        if (radius <= 0.0) return false;
        return (dx * dx + dy * dy + dz * dz) <= (radius * radius);
    }

    public void start() {
        stop();
        monitorTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickActiveSummons, 20L, 20L);
    }

    public void stop() {
        if (monitorTask != null) {
            monitorTask.cancel();
            monitorTask = null;
        }
        for (ActiveSummon s : new ArrayList<>(bySummoner.values())) {
            despawnSession(s, null);
        }
        bySummoner.clear();
        byBossEntity.clear();
    }

    public void onPersonalBossDefeated(UUID bossEntityUuid, UUID summonerUuid, BossSpawnManager.BossSpec spec) {
        byBossEntity.remove(bossEntityUuid);
        bySummoner.remove(summonerUuid);
    }

    private void tickActiveSummons() {
        long now = System.currentTimeMillis();
        for (ActiveSummon s : new ArrayList<>(bySummoner.values())) {
            Player p = Bukkit.getPlayer(s.summonerUuid);
            if (p == null || !p.isOnline()) {
                despawnSession(s, null);
                continue;
            }
            if (now >= s.expiresAtMs) {
                despawnSession(s, "<#94A3B8>⏳ Tiempo límite de invocación agotado (10 min). El jefe se retiró.");
                continue;
            }
            World w = Bukkit.getWorld(s.worldName);
            if (w == null || !p.getWorld().equals(w)) {
                despawnSession(s, "<#F87171>⚔ Saliste del mundo del duelo. Tu jefe invocado se retiró.");
                continue;
            }

            // Anillo visual de la arena (30 bloques) visible solo al invocador
            for (int i = 0; i < 36; i++) {
                double ang = (Math.PI * 2.0 * i) / 36.0;
                double px = s.anchorX + Math.cos(ang) * ARENA_RADIUS;
                double pz = s.anchorZ + Math.sin(ang) * ARENA_RADIUS;
                p.spawnParticle(Particle.SOUL_FIRE_FLAME, px, s.anchorY + 0.5, pz, 1, 0, 0.1, 0, 0);
            }

            Location loc = p.getLocation();
            boolean inside = isWithinArena(loc.getX() - s.anchorX, loc.getY() - s.anchorY, loc.getZ() - s.anchorZ, ARENA_RADIUS);
            if (inside) {
                s.outsideSinceMs = 0L;
            } else {
                if (s.outsideSinceMs == 0L) {
                    s.outsideSinceMs = now;
                }
                long elapsed = now - s.outsideSinceMs;
                if (elapsed >= EXIT_GRACE_MS) {
                    despawnSession(s, "<#F87171>⚔ Abandonaste el círculo de duelo (30m). Tu jefe invocado desapareció.");
                } else {
                    long rem = Math.max(1L, (EXIT_GRACE_MS - elapsed + 999L) / 1000L);
                    p.sendActionBar(TextUtil.mm("<#F87171>⚠ ¡Regresa al círculo de duelo! Despawn en <#FACC15>" + rem + "s"));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.7f);
                }
            }
        }
    }

    private void despawnSession(ActiveSummon s, String message) {
        bySummoner.remove(s.summonerUuid);
        byBossEntity.remove(s.bossEntityUuid);
        if (plugin.bossCombat() != null) {
            plugin.bossCombat().forceDespawnPersonalBoss(s.bossEntityUuid);
        }
        if (message != null) {
            Player p = Bukkit.getPlayer(s.summonerUuid);
            if (p != null && p.isOnline()) {
                p.sendMessage(TextUtil.msg(message));
            }
        }
    }

    public void openGui(Player p) {
        if (p == null) return;
        int hunterLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.HUNTER_JOB_ID) : 0;
        String today = plugin.currentDayKey();
        boolean summonedToday = plugin.db().hasHunterSummonedToday(today, p.getUniqueId());
        boolean inDuel = bySummoner.containsKey(p.getUniqueId());

        SummonGuiHolder holder = new SummonGuiHolder();
        Inventory inv = Bukkit.createInventory(holder, 54, TextUtil.mm("<#F59E0B>⚔ Cazador · Invocación de Jefes"));
        holder.inv = inv;

        ItemStack filler = pane(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(4, icon(Material.NETHER_STAR, "<#F59E0B><bold>Duelos Privados de Cazador</bold>", List.of(
            "<#CBD5E1>Tu nivel de Cazador: <#FACC15>Nv." + hunterLvl + "/" + JobManager.HUNTER_MAX_LEVEL,
            inDuel ? "<#F59E0B>⚔ Tienes un duelo activo" : (summonedToday
                ? "<#F87171>⏳ Ya invocaste hoy (reinicia a las 00:00 PET)"
                : "<#4ADE80>✔ Invocación diaria disponible"),
            "<#94A3B8>Arena privada de 30m · Solo tú puedes atacar/recibir daño",
            "<#94A3B8>No afecta el cooldown global de 3h ni el radar /boss"
        )));

        for (int i = 0; i < TIERS.size() && i < TIER_SLOTS.length; i++) {
            HunterBossTier t = TIERS.get(i);
            boolean unlocked = hunterLvl >= t.requiredLevel();
            Material mat = Material.matchMaterial(t.materialIconName());
            if (mat == null) mat = Material.WITHER_SKELETON_SKULL;
            List<String> lore = new ArrayList<>();
            lore.add("<#CBD5E1>Título: <#FACC15>" + t.hunterTitle());
            lore.add("<#CBD5E1>Dimensión temática: <#38BDF8>" + t.dimensionLabel());
            lore.add("<#CBD5E1>Requisito: <#FACC15>Cazador Nv." + t.requiredLevel());
            lore.add("");
            if (!unlocked) {
                lore.add("<#F87171>🔒 Bloqueado (sube a Cazador Nv." + t.requiredLevel() + " en /jobs)");
            } else if (inDuel) {
                lore.add("<#F59E0B>⚠ Termina tu duelo actual primero");
            } else if (summonedToday) {
                lore.add("<#F87171>⏳ Límite diario usado (reinicia 00:00 PET)");
            } else {
                lore.add("<#4ADE80>▸ Clic para invocar duelo privado aquí");
            }
            inv.setItem(TIER_SLOTS[i], icon(mat, (unlocked ? "<#FACC15>" : "<#64748B>") + "<bold>" + t.bossName() + "</bold>", lore));
        }

        inv.setItem(SLOT_BACK, icon(Material.ARROW, "<#CBD5E1>← Volver a /jobs", List.of()));
        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER, "<#F87171>Cerrar", List.of()));
        p.openInventory(inv);
    }

    public boolean trySummon(Player p, HunterBossTier tier) {
        if (p == null || tier == null) return false;
        UUID uuid = p.getUniqueId();
        int hunterLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, JobManager.HUNTER_JOB_ID) : 0;
        if (hunterLvl < tier.requiredLevel()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas <#FACC15>Cazador Nv." + tier.requiredLevel() + " <#F87171>(" + tier.hunterTitle() + ") para invocar a " + tier.bossName() + "."));
            return false;
        }
        if (bySummoner.containsKey(uuid)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Ya tienes un jefe privado invocado."));
            return false;
        }
        String dayKey = plugin.currentDayKey();
        if (plugin.db().hasHunterSummonedToday(dayKey, uuid)) {
            p.sendMessage(TextUtil.msg("<#F87171>⏳ Ya realizaste tu invocación diaria hoy. Se reinicia a las <#FACC15>00:00 PET<#F87171>."));
            return false;
        }
        Location pLoc = p.getLocation();
        if (plugin.wg() != null && (plugin.wg().isPvpDenied(pLoc) || plugin.wg().isInAnyProtectedRegion(pLoc))) {
            p.sendMessage(TextUtil.msg("<#F87171>🛡 No puedes invocar jefes dentro de una zona protegida."));
            return false;
        }
        BossSpawnManager.BossSpec spec = BossSpawnManager.findSpec(tier.bossId()).orElse(null);
        if (spec == null || plugin.bossSpawns() == null) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Error interno: especificación de jefe no encontrada."));
            return false;
        }

        Location spawnLoc = findSafeSpawnAhead(p, spec);
        if (spawnLoc == null) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ No hay terreno seguro frente a ti (busca una zona despejada de al menos " + spec.requiredClearance() + " bloques de altura)."));
            return false;
        }

        if (!plugin.db().tryRecordHunterSummon(dayKey, uuid, spec.id())) {
            p.sendMessage(TextUtil.msg("<#F87171>⏳ Ya realizaste tu invocación diaria hoy."));
            return false;
        }

        LivingEntity boss = plugin.bossSpawns().spawnPersonalHunterBoss(spec, spawnLoc, p);
        if (boss == null) {
            plugin.db().deleteHunterSummon(dayKey, uuid);
            p.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo invocar al jefe aquí. Tu cupo diario fue devuelto."));
            return false;
        }

        ActiveSummon session = new ActiveSummon(
            uuid,
            boss.getUniqueId(),
            spec,
            spawnLoc.getWorld().getName(),
            pLoc.getX(), pLoc.getY(), pLoc.getZ(),
            System.currentTimeMillis() + MAX_DUEL_MS
        );
        bySummoner.put(uuid, session);
        byBossEntity.put(boss.getUniqueId(), session);

        p.playSound(p.getLocation(), Sound.ITEM_GOAT_HORN_SOUND_0, SoundCategory.PLAYERS, 0.9f, 0.95f);
        p.sendMessage(TextUtil.msg("<#F59E0B>⚔ ¡Invocaste a <#FACC15>" + spec.displayName() + "<#F59E0B> en duelo privado! <#CBD5E1>Arena: <#38BDF8>30m <#CBD5E1>(si sales 3s, desaparece)."));
        return true;
    }

    private Location findSafeSpawnAhead(Player p, BossSpawnManager.BossSpec spec) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(1, 0, 0);
        dir.normalize();
        World w = p.getWorld();
        int baseY = p.getLocation().getBlockY();
        for (int dist : new int[]{6, 5, 7, 8, 4}) {
            double x = Math.floor(p.getLocation().getX() + dir.getX() * dist) + 0.5;
            double z = Math.floor(p.getLocation().getZ() + dir.getZ() * dist) + 0.5;
            for (int dy = 2; dy >= -2; dy--) {
                Location probe = new Location(w, x, baseY + dy, z);
                if (plugin.bossSpawns().isSafeBossSpawnLocation(spec, probe)) {
                    return probe;
                }
            }
        }
        return null;
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof SummonGuiHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        if (raw == SLOT_CLOSE) {
            p.closeInventory();
            return;
        }
        if (raw == SLOT_BACK) {
            if (plugin.gui() != null) plugin.gui().openJobs(p);
            return;
        }
        for (int i = 0; i < TIER_SLOTS.length && i < TIERS.size(); i++) {
            if (raw == TIER_SLOTS[i]) {
                p.closeInventory();
                trySummon(p, TIERS.get(i));
                return;
            }
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        ActiveSummon s = bySummoner.get(e.getEntity().getUniqueId());
        if (s != null) {
            despawnSession(s, "<#F87171>⚔ Caíste en combate. Tu jefe privado se retiró.");
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        ActiveSummon s = bySummoner.get(e.getPlayer().getUniqueId());
        if (s != null) {
            despawnSession(s, null);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Solo jugadores pueden usar /cazador.");
            return true;
        }
        if (args.length >= 1) {
            String arg = args[0].toLowerCase(Locale.ROOT);
            for (HunterBossTier t : TIERS) {
                if (t.bossId().equalsIgnoreCase(arg)) {
                    trySummon(p, t);
                    return true;
                }
            }
        }
        openGui(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            return TIERS.stream().map(HunterBossTier::bossId).filter(id -> id.startsWith(pref)).toList();
        }
        return List.of();
    }

    private static ItemStack pane(Material m, String nameMm) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + nameMm));
            it.setItemMeta(meta);
        }
        return it;
    }

    private static ItemStack icon(Material m, String nameMm, List<String> loreMm) {
        return ItemUtil.buildGuiIcon(null, m, nameMm, loreMm);
    }
}
