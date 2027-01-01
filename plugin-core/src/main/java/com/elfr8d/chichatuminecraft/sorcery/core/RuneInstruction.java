package com.elfr8d.chichatuminecraft.sorcery.core;

/**
 * Una instrucción individual en la cinta de la Mesa de Tejido Rúnico.
 * Cero dependencias de Bukkit/Paper.
 */
public record RuneInstruction(RuneType type, int tier, String param1, String param2) {

    public RuneInstruction {
        if (type == null) {
            throw new IllegalArgumentException("RuneType cannot be null");
        }
        tier = Math.max(1, Math.min(5, tier));
        param1 = (param1 == null || param1.isBlank()) ? type.defaultParam1() : param1.trim();
        param2 = (param2 == null || param2.isBlank()) ? type.defaultParam2() : param2.trim();
    }

    public static RuneInstruction defaultFor(RuneType type, int tier) {
        return new RuneInstruction(type, tier, type.defaultParam1(), type.defaultParam2());
    }

    public RuneInstruction cycleParam1() {
        var opts = type.param1Values();
        if (opts.isEmpty()) {
            return this;
        }
        int idx = opts.indexOf(param1);
        String next = opts.get((idx + 1) % opts.size());
        return new RuneInstruction(type, tier, next, param2);
    }

    public RuneInstruction cycleParam2() {
        var opts = type.param2Values();
        if (opts.isEmpty()) {
            return this;
        }
        int idx = opts.indexOf(param2);
        String next = opts.get((idx + 1) % opts.size());
        return new RuneInstruction(type, tier, param1, next);
    }

    public String tierRoman() {
        return switch (tier) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(tier);
        };
    }

    public String formatShort() {
        String base = type.name().toLowerCase(java.util.Locale.ROOT);
        if (param1.isEmpty() && param2.isEmpty()) {
            return base + "(T" + tier + ")";
        }
        if (param2.isEmpty()) {
            return base + "(" + param1 + ", T" + tier + ")";
        }
        return base + "(" + param1 + ", " + param2 + ", T" + tier + ")";
    }
}
