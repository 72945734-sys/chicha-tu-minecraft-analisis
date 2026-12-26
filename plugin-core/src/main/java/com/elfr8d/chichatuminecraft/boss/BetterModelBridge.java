package com.elfr8d.chichatuminecraft.boss;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.tracker.ModelScaler;
import kr.toxicity.model.api.tracker.TrackerModifier;
import kr.toxicity.model.api.tracker.TrackerUpdateAction;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;

import java.util.Optional;
import java.util.logging.Logger;

/**
 * Isolated BetterModel 3.8.0 integration bridge so boss/mob managers remain testable
 * in JUnit 5 without requiring BetterModel classes on the unit-test runtime classpath.
 */
public final class BetterModelBridge {

    private BetterModelBridge() {}

    public static void attachModel(LivingEntity entity, String modelName, boolean disableSightTrace,
                            boolean glow, int glowRgb, double entityScale, Logger logger) {
        if (entity == null || modelName == null || !Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            Optional<ModelRenderer> renderer = BetterModel.model(modelName);
            if (renderer.isPresent()) {
                TrackerModifier modifier = disableSightTrace
                    ? TrackerModifier.builder().sightTrace(false).damageAnimation(true).damageTint(true).build()
                    : TrackerModifier.DEFAULT;
                renderer.get().create(BukkitAdapter.adapt(entity), modifier, tracker -> {
                    tracker.scaler(ModelScaler.value(1.0f));
                    if (glow) {
                        tracker.update(TrackerUpdateAction.glow(true));
                        tracker.update(TrackerUpdateAction.glowColor(glowRgb));
                    }
                    tracker.updateBaseEntity();
                    tracker.forceUpdate(true);
                });
                if (logger != null) {
                    logger.info("[BetterModel] Modelo '" + modelName + "' vinculado a "
                        + entity.getUniqueId() + " (scale=" + entityScale + ", glow=" + glow + ")");
                }
            }
        } catch (Throwable t) {
            if (logger != null) {
                logger.fine("Fallback Vanilla temporal para modelo " + modelName + ": " + t.getMessage());
            }
        }
    }

    public static void syncGlow(LivingEntity entity, int glowRgb) {
        if (entity == null || !Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            var reg = BetterModel.registryOrNull(entity.getUniqueId());
            if (reg != null) {
                for (var tracker : reg.trackers()) {
                    tracker.update(TrackerUpdateAction.glow(true));
                    tracker.update(TrackerUpdateAction.glowColor(glowRgb));
                    tracker.updateBaseEntity();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void playAnimation(LivingEntity entity, String animation) {
        if (entity == null || animation == null || !Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            var reg = BetterModel.registryOrNull(entity.getUniqueId());
            if (reg != null) {
                for (var tracker : reg.trackers()) {
                    tracker.animate(animation);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void stopAnimation(LivingEntity entity, String animation) {
        if (entity == null || animation == null || !Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            var reg = BetterModel.registryOrNull(entity.getUniqueId());
            if (reg != null) {
                for (var tracker : reg.trackers()) {
                    tracker.stopAnimation(animation);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void closeModel(LivingEntity entity) {
        if (entity == null || !Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return;
        try {
            var reg = BetterModel.registryOrNull(entity.getUniqueId());
            if (reg != null) {
                reg.close();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean hasActiveModel(LivingEntity entity) {
        if (entity == null || !Bukkit.getPluginManager().isPluginEnabled("BetterModel")) return false;
        try {
            return BetterModel.registryOrNull(entity.getUniqueId()) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
