package com.elfr8d.chichatuminecraft.botany;

import java.util.Locale;
import java.util.Optional;

/**
 * Tier de potencia y severidad para los efectos de Genética Botánica.
 * Enum puro sin dependencias de Bukkit para pruebas unitarias en JUnit 5.
 */
public enum BotanyTier {
    T1(1, "T1"),
    T2(2, "T2"),
    T3(3, "T3");

    private final int level;
    private final String label;

    BotanyTier(int level, String label) {
        this.level = level;
        this.label = label;
    }

    public int level() {
        return level;
    }

    public String label() {
        return label;
    }

    public static BotanyTier max(BotanyTier a, BotanyTier b) {
        if (a == null) return b != null ? b : T1;
        if (b == null) return a;
        return a.level >= b.level ? a : b;
    }

    public static Optional<BotanyTier> fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        for (BotanyTier tier : values()) {
            if (tier.name().equals(norm)) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }
}
