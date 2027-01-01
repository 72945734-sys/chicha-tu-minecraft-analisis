package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.sorcery.core.AltarRitualCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.MagicCircleSignatureExtractor;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gestor de Rituales Físicos en el Altar Arcano ({@code ctm:arcane_altar}) — SPEC_SORCERY §7.4.
 * - Colocación visual con {@link ItemDisplay} flotantes no persistentes.
 * - Protección anti-robo por {@code ownerUuid}, timeout de 60s y devolución garantizada en quit/break/shutdown.
 * - Ritual dramático de 5 segundos (100 ticks) con círculo mágico giratorio y convergencia de ítems.
 */
public final class SorceryAltarManager implements Listener {

    public static final long IDLE_TIMEOUT_MS = 60_000L;
    public static final int RITUAL_DURATION_TICKS = 100; // 5.0s

    private record AltarKey(String world, int x, int y, int z) {}

    private static final class AltarSession {
        final AltarKey key;
        final Location center;
        final UUID ownerUuid;
        final List<ItemStack> items = new ArrayList<>();
        final List<ItemDisplay> displays = new ArrayList<>();
        long lastTouchedMs;
        boolean running = false;
        AltarRitualCatalog.AltarRitual activeRitual;
        int ritualTick = 0;

        AltarSession(AltarKey key, Location center, UUID ownerUuid) {
            this.key = key;
            this.center = center;
            this.ownerUuid = ownerUuid;
            this.lastTouchedMs = System.currentTimeMillis();
        }

        void removeDisplays() {
            for (ItemDisplay d : displays) {
                try {
                    if (d != null && d.isValid()) d.remove();
                } catch (Throwable ignored) {
                }
            }
            displays.clear();
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final MagicCircleRenderer circleRenderer;
    private final Map<AltarKey, AltarSession> sessions = new ConcurrentHashMap<>();
    private BukkitTask tickTask;

    public SorceryAltarManager(ChichaTuMinecraftCore plugin, MagicCircleRenderer circleRenderer) {
        this.plugin = plugin;
        this.circleRenderer = circleRenderer;
    }

    public void start() {
        if (tickTask != null) tickTask.cancel();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 2L, 2L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (AltarKey key : new ArrayList<>(sessions.keySet())) {
            cancelAndRefund(key, false);
        }
        sessions.clear();
    }

    public void handleAltarInteract(Player p, Block block, ItemStack held) {
        if (p == null || block == null) return;
        if (plugin.wg() != null && !plugin.wg().canBuild(p, block.getLocation())) {
            p.sendMessage(TextUtil.msg("<#F87171>🛡 No tienes permiso para usar un Altar Arcano en esta región."));
            return;
        }
        AltarKey key = new AltarKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        AltarSession s = sessions.get(key);

        if (s != null && !s.ownerUuid.equals(p.getUniqueId())) {
            p.sendActionBar(TextUtil.mm("<#F87171>🔒 Este Altar Arcano está en uso por otro jugador."));
            return;
        }
        if (s != null && s.running) {
            p.sendActionBar(TextUtil.mm("<#C084FC>✦ Ritual en curso..."));
            return;
        }

        // Shift + mano vacía -> cancelar y devolver ítems
        if (p.isSneaking() && (held == null || held.getType().isAir())) {
            if (s != null) {
                cancelAndRefund(key, true);
            } else {
                p.sendActionBar(TextUtil.mm("<#94A3B8>Altar Arcano vacío. Coloca los materiales con Clic Der. y activa con tu varita."));
            }
            return;
        }

        // Activar ritual con varita/báculo
        String cid = ItemUtil.getCustomId(held);
        if (SorceryMath.isStaffOrWand(cid)) {
            if (s == null || s.items.isEmpty()) {
                p.sendMessage(TextUtil.msg("<#FACC15>ℹ Coloca los ingredientes del ritual con Clic Derecho sobre el Altar y luego tócalo con tu varita."));
                return;
            }
            tryStartRitual(p, s);
            return;
        }

        // Colocar 1 unidad del ítem en mano sobre el altar
        if (held == null || held.getType().isAir()) {
            p.sendActionBar(TextUtil.mm("<#94A3B8>Coloca materiales con Clic Der. · Shift+Clic Der. vacío para retirar · Varita para activar."));
            return;
        }
        if (s == null) {
            s = new AltarSession(key, block.getLocation().add(0.5, 1.35, 0.5), p.getUniqueId());
            sessions.put(key, s);
        }
        if (s.items.size() >= 12) {
            p.sendActionBar(TextUtil.mm("<#F87171>✖ El Altar ya alcanzó el máximo de 12 ítems."));
            return;
        }

        ItemStack placed = held.asOne();
        held.setAmount(held.getAmount() - 1);
        s.items.add(placed);
        s.lastTouchedMs = System.currentTimeMillis();
        spawnFloatingDisplay(s, placed);

        p.getWorld().playSound(s.center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.15f + s.items.size() * 0.05f);
        AltarRitualCatalog.AltarRitual match = AltarRitualCatalog.matchExact(buildPlacedCounts(s.items));
        if (match != null) {
            p.sendActionBar(TextUtil.mm("<#4ADE80>✦ Ritual listo: <#FACC15>" + match.displayName() + " <#CBD5E1>— toca con tu varita para iniciar."));
        } else {
            p.sendActionBar(TextUtil.mm("<#C084FC>✦ Ofrenda colocada (" + s.items.size() + " ítems). Toca con varita cuando esté completo."));
        }
    }

    private void tryStartRitual(Player p, AltarSession s) {
        int sorcLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.SORCERER_JOB_ID) : 0;
        if (sorcLvl < 6) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ El Altar Arcano requiere <#C084FC>Hechicero Nv.6 <#F87171>(actual: Nv." + sorcLvl + ")."));
            return;
        }
        AltarRitualCatalog.AltarRitual match = AltarRitualCatalog.matchExact(buildPlacedCounts(s.items));
        if (match == null) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Los ítems en el Altar no coinciden con ningún ritual válido. (Shift+Clic Der. con mano vacía para retirar)."));
            p.playSound(s.center, Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.8f, 0.9f);
            return;
        }
        if (sorcLvl < match.minSorcererLevel()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Este ritual requiere <#C084FC>Hechicero Nv." + match.minSorcererLevel() + "<#F87171>."));
            return;
        }

        s.running = true;
        s.activeRitual = match;
        s.ritualTick = 0;
        s.lastTouchedMs = System.currentTimeMillis();

        var layer1 = new MagicCircleSignatureExtractor.CircleLayer(match.circlePattern(), match.circleRgb(), 1.6, 0.03, 0.055);
        var layer2 = new MagicCircleSignatureExtractor.CircleLayer(com.elfr8d.chichatuminecraft.sorcery.core.CirclePattern.LOOP, 0xFACC15, 2.35, 0.05, -0.032);
        var sig = new MagicCircleSignatureExtractor.CircleSignature(List.of(layer1, layer2), 1.45, false);
        circleRenderer.spawnCircle(p, s.center.clone().add(0, -1.25, 0), new Vector(0, 0, 1), sig, false, 2.4, RITUAL_DURATION_TICKS + 10);

        p.getWorld().playSound(s.center, Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.9f, 1.1f);
        p.sendMessage(TextUtil.msg("<#C084FC>✦ Iniciando ritual: <#FACC15>" + match.displayName() + " <#94A3B8>(5s)..."));
    }

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (AltarKey key : new ArrayList<>(sessions.keySet())) {
            AltarSession s = sessions.get(key);
            if (s == null) continue;
            if (!s.running) {
                if ((now - s.lastTouchedMs) >= IDLE_TIMEOUT_MS) {
                    cancelAndRefund(key, true);
                    continue;
                }
                animateOrbit(s, 0.85, (now / 50.0) * 0.06, 0.0);
            } else {
                s.ritualTick += 2;
                double progress = Math.min(1.0, s.ritualTick / (double) RITUAL_DURATION_TICKS);
                double radius = 0.85 * (1.0 - progress * 0.85);
                animateOrbit(s, radius, s.ritualTick * 0.14, progress * 0.85);

                World w = s.center.getWorld();
                if (w != null) {
                    Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(s.activeRitual.circleRgb() & 0xFFFFFF), 1.15f);
                    w.spawnParticle(Particle.DUST, s.center.clone().add(0, progress * 0.6, 0), 4, 0.35, 0.25, 0.35, 0.0, dust);
                    w.spawnParticle(Particle.END_ROD, s.center.clone().add(0, progress * 0.8, 0), 2, 0.2, 0.2, 0.2, 0.02);
                }

                if (s.ritualTick >= RITUAL_DURATION_TICKS) {
                    completeRitual(key, s);
                }
            }
        }
    }

    private void completeRitual(AltarKey key, AltarSession s) {
        AltarRitualCatalog.AltarRitual ritual = s.activeRitual;
        s.removeDisplays();
        sessions.remove(key);

        ItemStack result = buildRitualResult(ritual);
        Player owner = Bukkit.getPlayer(s.ownerUuid);
        World w = s.center.getWorld();
        if (w != null) {
            w.strikeLightningEffect(s.center);
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, s.center, 25, 0.5, 0.6, 0.5, 0.15);
            w.playSound(s.center, Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9f, 1.2f);
        }

        if (owner != null && owner.isOnline()) {
            var left = owner.getInventory().addItem(result);
            for (ItemStack rem : left.values()) {
                plugin.db().addPendingReward(s.ownerUuid, "altar_ritual", ritual.resultId(), rem.getAmount(), ItemUtil.serializeBase64(rem));
                owner.sendMessage(TextUtil.msg("<#FACC15>ℹ Inventario lleno: resultado enviado a <#38BDF8>/recompensas<#FACC15>."));
            }
            if (plugin.jobs() != null) {
                plugin.jobs().grantSorceryProgress(owner, ritual.solesReward(), ritual.xpReward(), false);
            }
            owner.sendMessage(TextUtil.msg("<#4ADE80>✦ ¡Ritual completado: <#FACC15>" + ritual.displayName() + "<#4ADE80>!"));
        } else {
            plugin.db().addPendingReward(s.ownerUuid, "altar_ritual", ritual.resultId(), result.getAmount(), ItemUtil.serializeBase64(result));
        }
    }

    private ItemStack buildRitualResult(AltarRitualCatalog.AltarRitual r) {
        RuneType rt = RuneType.fromCraftEngineId(r.resultId());
        if (rt != null) {
            return SorceryMetadata.buildRuneItem(RuneInstruction.defaultFor(rt, Math.max(1, r.resultTier())));
        }
        SorceryElement elem = SorceryElement.fromEssenceId(r.resultId());
        if (elem != null) {
            return SorceryMetadata.buildEssenceItem(elem, Math.max(1, r.resultTier()));
        }
        if (SorceryRecipeCatalog.MANA_SEAL.equals(r.resultId())) {
            return SorceryMetadata.buildManaSealItem(Math.max(1, r.resultTier()));
        }
        ItemStack stack = ItemUtil.buildItem(r.resultId(), r.resultAmount());
        SorceryMath.StaffSpec staffSpec = SorceryMath.getStaffSpec(r.resultId());
        if (staffSpec != null) {
            SorceryMetadata.ensureClassicStaffMigrated(stack);
            SorceryMetadata.refreshStaffLore(stack, staffSpec);
        }
        return stack;
    }

    private void cancelAndRefund(AltarKey key, boolean notify) {
        AltarSession s = sessions.remove(key);
        if (s == null) return;
        s.removeDisplays();
        Player owner = Bukkit.getPlayer(s.ownerUuid);
        for (ItemStack it : s.items) {
            if (it == null || it.getType().isAir()) continue;
            if (owner != null && owner.isOnline()) {
                var left = owner.getInventory().addItem(it);
                for (ItemStack rem : left.values()) {
                    plugin.db().addPendingReward(s.ownerUuid, "altar_refund", itemKeySimple(rem), rem.getAmount(), ItemUtil.serializeBase64(rem));
                }
            } else {
                plugin.db().addPendingReward(s.ownerUuid, "altar_refund", itemKeySimple(it), it.getAmount(), ItemUtil.serializeBase64(it));
            }
        }
        s.items.clear();
        if (notify && owner != null && owner.isOnline()) {
            owner.sendMessage(TextUtil.msg("<#FACC15>ℹ Ofrendas del Altar Arcano devueltas."));
        }
    }

    private void spawnFloatingDisplay(AltarSession s, ItemStack item) {
        World w = s.center.getWorld();
        if (w == null) return;
        try {
            ItemDisplay d = (ItemDisplay) w.spawnEntity(s.center, EntityType.ITEM_DISPLAY);
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setInterpolationDuration(2);
            d.setItemStack(item.asOne());
            d.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(), new Vector3f(0.45f, 0.45f, 0.45f), new Quaternionf()));
            s.displays.add(d);
        } catch (Throwable ignored) {
        }
    }

    private void animateOrbit(AltarSession s, double radius, double baseAngle, double liftY) {
        int n = s.displays.size();
        for (int i = 0; i < n; i++) {
            ItemDisplay d = s.displays.get(i);
            if (d == null || !d.isValid()) continue;
            double a = baseAngle + (Math.PI * 2.0 * i / Math.max(1, n));
            Location target = s.center.clone().add(Math.cos(a) * radius, liftY + Math.sin(baseAngle * 2.0 + i) * 0.08, Math.sin(a) * radius);
            d.teleport(target);
        }
    }

    private Map<String, Integer> buildPlacedCounts(List<ItemStack> items) {
        Map<String, Integer> map = new HashMap<>();
        for (ItemStack it : items) {
            if (it == null || it.getType().isAir()) continue;
            String key;
            RuneInstruction rune = SorceryMetadata.readRune(it);
            if (rune != null) {
                key = rune.type().craftEngineId() + "#T" + rune.tier();
            } else if (SorceryMetadata.readEssenceTier(it) > 0) {
                key = ItemUtil.getCustomId(it) + "#T" + SorceryMetadata.readEssenceTier(it);
            } else if (SorceryMetadata.readManaSealItemTier(it) > 0) {
                key = SorceryRecipeCatalog.MANA_SEAL + "#T" + SorceryMetadata.readManaSealItemTier(it);
            } else {
                String cid = ItemUtil.getCustomId(it);
                key = cid != null ? cid : ("minecraft:" + it.getType().name().toLowerCase(Locale.ROOT));
            }
            map.merge(key, it.getAmount(), Integer::sum);
        }
        return map;
    }

    private static String itemKeySimple(ItemStack it) {
        String cid = ItemUtil.getCustomId(it);
        return cid != null ? cid : it.getType().name();
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        AltarKey key = new AltarKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        if (sessions.containsKey(key)) {
            cancelAndRefund(key, true);
            return;
        }
        try {
            ImmutableBlockState st = CraftEngineBlocks.getCustomBlockState(b);
            if (st != null && SorceryRecipeCatalog.ARCANE_ALTAR_BLOCK.equals(st.owner().value().id().asString())) {
                cancelAndRefund(key, true);
            }
        } catch (Throwable ignored) {
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        for (var entry : new ArrayList<>(sessions.entrySet())) {
            if (entry.getValue().ownerUuid.equals(uuid) && !entry.getValue().running) {
                cancelAndRefund(entry.getKey(), false);
            }
        }
    }
}
