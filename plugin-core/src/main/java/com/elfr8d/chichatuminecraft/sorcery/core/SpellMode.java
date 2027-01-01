package com.elfr8d.chichatuminecraft.sorcery.core;

/**
 * Modos de ejecución de un programa rúnico y disparadores de imbuición (SPEC_SORCERY §3.4).
 */
public enum SpellMode {
    RUN_ONCE("Una vez", 0),
    LOOP("Bucle", 20),
    IMBUE_TRIGGER("Imbuición", 0);

    private final String label;
    private final int defaultIntervalTicks;

    SpellMode(String label, int defaultIntervalTicks) {
        this.label = label;
        this.defaultIntervalTicks = defaultIntervalTicks;
    }

    public String label() {
        return label;
    }

    public int defaultIntervalTicks() {
        return defaultIntervalTicks;
    }

    public static SpellMode fromName(String raw) {
        if (raw == null || raw.isBlank()) {
            return RUN_ONCE;
        }
        try {
            return valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return RUN_ONCE;
        }
    }

    public enum ImbueTrigger {
        ON_HIT("Al Golpear", 6_000L),
        ON_DAMAGED("Al Recibir Daño", 10_000L),
        ON_KILL("Al Matar", 8_000L),
        ON_MINE("Al Minar", 6_000L),
        ON_RIGHT_CLICK("Al Clic Derecho", 3_500L);

        private final String label;
        private final long baseCooldownMs;

        ImbueTrigger(String label, long baseCooldownMs) {
            this.label = label;
            this.baseCooldownMs = baseCooldownMs;
        }

        public String label() {
            return label;
        }

        public long baseCooldownMs() {
            return baseCooldownMs;
        }

        public static ImbueTrigger fromName(String raw) {
            if (raw == null || raw.isBlank()) {
                return ON_HIT;
            }
            try {
                return valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return ON_HIT;
            }
        }
    }
}
