package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.sorcery.core.MagicCircleSignatureExtractor;
import com.elfr8d.chichatuminecraft.ui.CosmeticParticleGeometry;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renderizador de círculos mágicos multicapa (SPEC_SORCERY §6.3):
 * - Usa {@link ItemDisplay} efímeros no persistentes (visibleByDefault=false) con filtrado por espectador (<=32m y anti-lag).
 * - Interpolación nativa a 60 FPS en el cliente, brillo máximo Brightness(15,15), rotación contrarrotante.
 * - Tope estricto de 4 círculos activos por lanzador y <=8 partículas DUST/tick por círculo.
 * - Limpieza total en expiración, quit, cambio de mundo y onDisable.
 */
public final class MagicCircleRenderer {

    public static final int MAX_ACTIVE_CIRCLES_PER_CASTER = 4;
    public static final int MAX_DUST_PARTICLES_PER_TICK = 8;

    private static final class ActiveCircle {
        final UUID casterUuid;
        final World world;
        final Location origin;
        final Vector forward;
        final boolean frontal;
        final double radiusOverride;
        final MagicCircleSignatureExtractor.CircleSignature signature;
        final List<ItemDisplay> displays;
        final int maxTicks;
        int tick = 0;

        ActiveCircle(
            UUID casterUuid,
            World world,
            Location origin,
            Vector forward,
            boolean frontal,
            double radiusOverride,
            MagicCircleSignatureExtractor.CircleSignature signature,
            List<ItemDisplay> displays,
            int maxTicks
        ) {
            this.casterUuid = casterUuid;
            this.world = world;
            this.origin = origin;
            this.forward = forward;
            this.frontal = frontal;
            this.radiusOverride = radiusOverride;
            this.signature = signature;
            this.displays = displays;
            this.maxTicks = maxTicks;
        }

        void remove() {
            for (ItemDisplay d : displays) {
                try {
                    if (d != null && d.isValid()) {
                        d.remove();
                    }
                } catch (Throwable ignored) {
                }
            }
            displays.clear();
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final Map<UUID, Deque<ActiveCircle>> activeByCaster = new ConcurrentHashMap<>();
    private BukkitTask tickTask;

    public MagicCircleRenderer(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (tickTask != null) {
            tickTask.cancel();
        }
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (Deque<ActiveCircle> dq : activeByCaster.values()) {
            while (!dq.isEmpty()) {
                ActiveCircle c = dq.poll();
                if (c != null) c.remove();
            }
        }
        activeByCaster.clear();
    }

    public void clearCaster(UUID casterUuid) {
        if (casterUuid == null) return;
        Deque<ActiveCircle> dq = activeByCaster.remove(casterUuid);
        if (dq != null) {
            while (!dq.isEmpty()) {
                ActiveCircle c = dq.poll();
                if (c != null) c.remove();
            }
        }
    }

    public void spawnCircle(
        Player caster,
        Location origin,
        Vector dir,
        MagicCircleSignatureExtractor.CircleSignature signature,
        boolean frontal,
        double radiusOverride,
        int durationTicks
    ) {
        if (caster == null || origin == null || origin.getWorld() == null || signature == null || signature.layers().isEmpty()) {
            return;
        }
        World world = origin.getWorld();
        int safeTicks = Math.max(10, Math.min(200, durationTicks));
        Vector forward = (dir == null || dir.lengthSquared() < 1e-6)
            ? new Vector(0, 0, 1)
            : dir.clone().normalize();
        Location baseLoc = frontal
            ? origin.clone().add(forward.clone().multiply(1.2))
            : origin.clone();

        Deque<ActiveCircle> dq = activeByCaster.computeIfAbsent(caster.getUniqueId(), k -> new ArrayDeque<>());
        while (dq.size() >= MAX_ACTIVE_CIRCLES_PER_CASTER) {
            ActiveCircle oldest = dq.pollFirst();
            if (oldest != null) oldest.remove();
        }

        List<ItemDisplay> displays = new ArrayList<>(signature.layers().size());
        for (MagicCircleSignatureExtractor.CircleLayer layer : signature.layers()) {
            Location layerLoc = frontal
                ? baseLoc.clone().add(forward.clone().multiply(layer.yOffset()))
                : baseLoc.clone().add(0.0, layer.yOffset(), 0.0);
            if (frontal) {
                layerLoc.setDirection(forward);
            } else {
                layerLoc.setYaw(0.0f);
                layerLoc.setPitch(0.0f);
            }

            try {
                ItemDisplay disp = (ItemDisplay) world.spawnEntity(layerLoc, EntityType.ITEM_DISPLAY);
                disp.setPersistent(false);
                disp.setVisibleByDefault(false);
                disp.setBillboard(Display.Billboard.FIXED);
                disp.setBrightness(new Display.Brightness(15, 15));
                disp.setViewRange(0.55f); // ~35 blocks
                disp.setInterpolationDuration(2);
                disp.setItemStack(buildTintedCircleItem(layer));

                AxisAngle4f baseRot = frontal
                    ? new AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f)
                    : new AxisAngle4f((float) (Math.PI / 2.0), 1.0f, 0.0f, 0.0f);
                disp.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    baseRot,
                    new Vector3f(0.1f, 0.1f, 0.1f),
                    new AxisAngle4f(0f, 0f, 0f, 1f)
                ));

                applyViewerVisibility(caster.getUniqueId(), disp, layerLoc);
                displays.add(disp);
            } catch (Throwable ignored) {
            }
        }

        if (!displays.isEmpty()) {
            dq.addLast(new ActiveCircle(caster.getUniqueId(), world, baseLoc, forward, frontal, radiusOverride, signature, displays, safeTicks));
        }
    }

    private ItemStack buildTintedCircleItem(MagicCircleSignatureExtractor.CircleLayer layer) {
        ItemStack stack = ItemUtil.buildItem(layer.pattern().craftEngineItemId(), 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            try {
                CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
                cmd.setColors(List.of(Color.fromRGB(layer.rgb() & 0xFFFFFF)));
                meta.setCustomModelDataComponent(cmd);
                stack.setItemMeta(meta);
            } catch (Throwable ignored) {
            }
        }
        return stack;
    }

    private void applyViewerVisibility(UUID casterUuid, ItemDisplay disp, Location loc) {
        World w = loc.getWorld();
        if (w == null) return;
        for (Player viewer : w.getPlayers()) {
            boolean same = viewer.getUniqueId().equals(casterUuid);
            boolean hides = plugin.cosmetics() != null && plugin.cosmetics().isThirdPartyParticlesHidden(viewer.getUniqueId());
            double distSq = viewer.getLocation().distanceSquared(loc);
            if (CosmeticParticleGeometry.shouldRenderToViewer(same, hides, distSq, CosmeticParticleGeometry.MAX_RENDER_RADIUS_SQ)) {
                viewer.showEntity(plugin, disp);
            } else {
                viewer.hideEntity(plugin, disp);
            }
        }
    }

    private void tickAll() {
        var it = activeByCaster.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Deque<ActiveCircle> dq = entry.getValue();
            dq.removeIf(circle -> {
                if (circle.tick >= circle.maxTicks || circle.displays.isEmpty()) {
                    circle.remove();
                    return true;
                }
                animateCircle(circle);
                circle.tick++;
                return false;
            });
            if (dq.isEmpty()) {
                it.remove();
            }
        }
    }

    private void animateCircle(ActiveCircle circle) {
        double grow = Math.min(1.0, (circle.tick + 1) / 6.0);
        int rem = circle.maxTicks - circle.tick;
        double shrink = rem < 8 ? Math.max(0.05, rem / 8.0) : 1.0;
        double animScale = grow * shrink;

        List<MagicCircleSignatureExtractor.CircleLayer> layers = circle.signature.layers();
        for (int i = 0; i < Math.min(layers.size(), circle.displays.size()); i++) {
            ItemDisplay disp = circle.displays.get(i);
            if (disp == null || !disp.isValid()) continue;
            MagicCircleSignatureExtractor.CircleLayer layer = layers.get(i);
            double targetSize = circle.radiusOverride > 0.0
                ? Math.min(5.5, circle.radiusOverride * (1.0 + i * 0.25))
                : layer.scale();
            float s = (float) Math.max(0.05, targetSize * animScale * 1.6);
            float spin = (float) (circle.tick * layer.angularSpeedRadPerTick());

            org.joml.Quaternionf leftRot = circle.frontal
                ? new org.joml.Quaternionf().rotateZ(spin)
                : new org.joml.Quaternionf().rotateX((float) (Math.PI / 2.0)).rotateZ(spin);

            disp.setInterpolationDelay(0);
            disp.setInterpolationDuration(2);
            disp.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                leftRot,
                new Vector3f(s, s, s),
                new org.joml.Quaternionf()
            ));
        }

        // Borde ligero de partículas DUST (<= 8 partículas/tick por círculo)
        if (circle.tick % 2 == 0 && !layers.isEmpty()) {
            MagicCircleSignatureExtractor.CircleLayer outer = layers.get(layers.size() - 1);
            double r = Math.min(5.5, (circle.radiusOverride > 0.0 ? circle.radiusOverride : outer.scale()) * animScale * 0.65);
            int pts = Math.min(MAX_DUST_PARTICLES_PER_TICK, 4 + layers.size());
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(outer.rgb() & 0xFFFFFF), 0.9f);
            for (int k = 0; k < pts; k++) {
                double a = (circle.tick * 0.12) + (Math.PI * 2.0 * k / pts);
                double ox = Math.cos(a) * r;
                double oz = Math.sin(a) * r;
                Location pLoc = circle.frontal
                    ? circle.origin.clone().add(ox * 0.5, oz * 0.5, 0)
                    : circle.origin.clone().add(ox, 0.08, oz);
                for (Player viewer : circle.world.getPlayers()) {
                    boolean same = viewer.getUniqueId().equals(circle.casterUuid);
                    boolean hides = plugin.cosmetics() != null && plugin.cosmetics().isThirdPartyParticlesHidden(viewer.getUniqueId());
                    if (CosmeticParticleGeometry.shouldRenderToViewer(same, hides, viewer.getLocation().distanceSquared(pLoc), CosmeticParticleGeometry.MAX_RENDER_RADIUS_SQ)) {
                        viewer.spawnParticle(Particle.DUST, pLoc, 1, 0.02, 0.04, 0.02, 0.0, dust);
                    }
                }
            }
        }
    }
}
