package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Extrae la firma visual multicapa del círculo mágico según el orden de las runas (SPEC_SORCERY §6.2).
 * Cero dependencias de Bukkit/Paper.
 */
public final class MagicCircleSignatureExtractor {

    public static final int MAX_LAYERS = 3;
    private static final double[] LAYER_SCALES = {1.00, 1.55, 2.20};
    private static final double[] LAYER_Y_OFFSETS = {0.02, 0.04, 0.06};
    private static final double[] LAYER_SPEEDS = {+0.045, -0.028, +0.015};

    public record CircleLayer(
        CirclePattern pattern,
        int rgb,
        double scale,
        double yOffset,
        double angularSpeedRadPerTick
    ) {}

    public record CircleSignature(
        List<CircleLayer> layers,
        double tierScale,
        boolean frontalDefault
    ) {
        public CircleSignature {
            layers = List.copyOf(layers);
        }

        public static CircleSignature empty() {
            return new CircleSignature(List.of(), 0.75, false);
        }
    }

    private MagicCircleSignatureExtractor() {}

    public static double tierScale(int maxTier) {
        return switch (Math.max(1, Math.min(5, maxTier))) {
            case 1 -> 0.75;
            case 2 -> 0.95;
            case 3 -> 1.20;
            case 4 -> 1.45;
            case 5 -> 1.70;
            default -> 0.75;
        };
    }

    public static CircleSignature extract(List<RuneInstruction> instructions) {
        if (instructions == null || instructions.isEmpty()) {
            return CircleSignature.empty();
        }
        int maxTier = 1;
        boolean frontalDefault = false;
        List<CircleLayer> layers = new ArrayList<>(MAX_LAYERS);

        CirclePattern lastPattern = null;
        int lastRgb = -1;

        for (RuneInstruction instr : instructions) {
            if (instr == null) continue;
            if (instr.tier() > maxTier) {
                maxTier = instr.tier();
            }
            RuneType type = instr.type();
            if (type == RuneType.SELLO_VISUAL && instr.param2().contains("frontal")) {
                frontalDefault = true;
            }
            CirclePattern pat = type.circlePattern();
            if (pat == null) {
                continue;
            }
            int rgb = resolveRgb(instr);
            if (pat == lastPattern && rgb == lastRgb) {
                continue;
            }
            lastPattern = pat;
            lastRgb = rgb;

            if (layers.size() < MAX_LAYERS) {
                int idx = layers.size();
                double ts = tierScale(maxTier); // preliminary; re-scaled below
                layers.add(new CircleLayer(
                    pat,
                    rgb,
                    LAYER_SCALES[idx] * ts,
                    LAYER_Y_OFFSETS[idx],
                    LAYER_SPEEDS[idx]
                ));
            }
        }

        if (layers.isEmpty()) {
            return new CircleSignature(List.of(
                new CircleLayer(CirclePattern.TRIGGER, 0x38BDF8, LAYER_SCALES[0] * tierScale(maxTier), LAYER_Y_OFFSETS[0], LAYER_SPEEDS[0])
            ), tierScale(maxTier), frontalDefault);
        }

        double finalTierScale = tierScale(maxTier);
        List<CircleLayer> scaled = new ArrayList<>(layers.size());
        for (int i = 0; i < layers.size(); i++) {
            CircleLayer l = layers.get(i);
            scaled.add(new CircleLayer(
                l.pattern(),
                l.rgb(),
                Math.min(5.5, LAYER_SCALES[i] * finalTierScale),
                LAYER_Y_OFFSETS[i],
                LAYER_SPEEDS[i]
            ));
        }
        return new CircleSignature(scaled, finalTierScale, frontalDefault);
    }

    private static int resolveRgb(RuneInstruction instr) {
        if (instr.type() == RuneType.EXPLOSION) {
            return switch (instr.param2().toLowerCase(java.util.Locale.ROOT)) {
                case "hielo" -> 0x38BDF8;
                case "rayo" -> 0xFACC15;
                case "arcano" -> 0xA855F7;
                case "umbra" -> 0xC084FC;
                default -> 0xF97316;
            };
        }
        if (instr.type() == RuneType.APOYO && "escudo".equalsIgnoreCase(instr.param1())) {
            return 0xFEF08A;
        }
        return instr.type().circleRgb();
    }
}
