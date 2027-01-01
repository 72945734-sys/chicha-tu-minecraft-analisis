package com.elfr8d.chichatuminecraft.sorcery.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Programa rúnico compilado (serializable a PDC de forma compacta y sin dependencias externas).
 * Formato compacto: {@code v1|MODE|loopIntervalTicks|imbueTrigger|TYPE:tier:p1:p2;...}
 */
public record SpellProgram(
    SpellMode mode,
    int loopIntervalTicks,
    SpellMode.ImbueTrigger imbueTrigger,
    List<RuneInstruction> instructions,
    double estimatedMana,
    int estimatedOps,
    double estimatedPveDamage,
    double estimatedPvpDamage,
    long estimatedCooldownMs,
    int maxTier,
    String programHash,
    List<String> pseudocodeLines,
    MagicCircleSignatureExtractor.CircleSignature circleSignature
) {
    public SpellProgram {
        mode = mode == null ? SpellMode.RUN_ONCE : mode;
        instructions = List.copyOf(instructions);
        pseudocodeLines = List.copyOf(pseudocodeLines);
        circleSignature = circleSignature == null ? MagicCircleSignatureExtractor.CircleSignature.empty() : circleSignature;
        programHash = (programHash == null || programHash.isBlank())
            ? computeHash(mode, loopIntervalTicks, imbueTrigger, instructions)
            : programHash;
    }

    public boolean hasHarmfulAction() {
        for (RuneInstruction r : instructions) {
            if (r.type().isHarmful()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasDirectDamageAction() {
        for (RuneInstruction r : instructions) {
            if (r.type().isDirectDamage()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasTeleportAction() {
        for (RuneInstruction r : instructions) {
            if (r.type() == RuneType.TELETRANSPORTAR) {
                return true;
            }
        }
        return false;
    }

    public SorceryMath.SpellCooldownCategory cooldownCategory() {
        if (hasDirectDamageAction()) {
            return SorceryMath.SpellCooldownCategory.OFFENSIVE;
        }
        if (hasHarmfulAction()) {
            return SorceryMath.SpellCooldownCategory.CONTROL;
        }
        return SorceryMath.SpellCooldownCategory.UTILITY;
    }

    public boolean hasExplicitLongWait() {
        for (RuneInstruction r : instructions) {
            if (r.type() == RuneType.ESPERAR) {
                try {
                    if (Double.parseDouble(r.param1()) >= 0.8) {
                        return true;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return false;
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append("v1|")
            .append(mode.name()).append('|')
            .append(loopIntervalTicks).append('|')
            .append(imbueTrigger == null ? "" : imbueTrigger.name()).append('|');
        for (int i = 0; i < instructions.size(); i++) {
            if (i > 0) sb.append(';');
            RuneInstruction r = instructions.get(i);
            sb.append(r.type().name()).append(':')
                .append(r.tier()).append(':')
                .append(enc(r.param1())).append(':')
                .append(enc(r.param2()));
        }
        return sb.toString();
    }

    public static SpellProgram deserialize(String raw, SorceryCompiler.CompileLimits fallbackLimits) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] parts = raw.split("\\|", -1);
        if (parts.length < 5 || !"v1".equals(parts[0])) {
            return null;
        }
        SpellMode mode = SpellMode.fromName(parts[1]);
        int loopTicks = 20;
        try {
            loopTicks = Math.max(0, Integer.parseInt(parts[2]));
        } catch (NumberFormatException ignored) {
        }
        SpellMode.ImbueTrigger trig = parts[3].isBlank() ? null : SpellMode.ImbueTrigger.fromName(parts[3]);
        List<RuneInstruction> instrs = new ArrayList<>();
        if (!parts[4].isBlank()) {
            for (String token : parts[4].split(";")) {
                if (token.isBlank()) continue;
                String[] f = token.split(":", -1);
                if (f.length < 2) continue;
                RuneType rt = RuneType.fromName(f[0]);
                if (rt == null) continue;
                int tier = 1;
                try {
                    tier = Integer.parseInt(f[1]);
                } catch (NumberFormatException ignored) {
                }
                String p1 = f.length >= 3 ? dec(f[2]) : "";
                String p2 = f.length >= 4 ? dec(f[3]) : "";
                instrs.add(new RuneInstruction(rt, tier, p1, p2));
            }
        }
        if (instrs.isEmpty()) {
            return null;
        }
        SorceryCompiler.CompileLimits limits = fallbackLimits != null
            ? fallbackLimits
            : SorceryCompiler.CompileLimits.unlimitedForDeserialization();
        SorceryCompiler.CompileResult res = SorceryCompiler.compile(instrs, mode, loopTicks, trig, limits);
        return res.ok() ? res.program() : null;
    }

    public static String computeHash(
        SpellMode mode,
        int loopIntervalTicks,
        SpellMode.ImbueTrigger trigger,
        List<RuneInstruction> instructions
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(mode).append('|').append(loopIntervalTicks).append('|').append(trigger).append('|');
        for (RuneInstruction r : instructions) {
            sb.append(r.type().name()).append(':').append(r.tier()).append(':')
                .append(r.param1()).append(':').append(r.param2()).append(';');
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(sb.toString().hashCode());
        }
    }

    private static String enc(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("%", "%25").replace(":", "%3A").replace(";", "%3B").replace("|", "%7C");
    }

    private static String dec(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("%7C", "|").replace("%3B", ";").replace("%3A", ":").replace("%25", "%");
    }
}
