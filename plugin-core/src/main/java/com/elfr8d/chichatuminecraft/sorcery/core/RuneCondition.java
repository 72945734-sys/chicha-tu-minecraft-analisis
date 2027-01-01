package com.elfr8d.chichatuminecraft.sorcery.core;

/**
 * Las 13 condiciones parametrizables de la runa SI (SPEC_SORCERY §3.5).
 * Cero dependencias de Bukkit/Paper.
 */
public enum RuneCondition {
    HAY_ENTIDAD("Hay Entidad"),
    ES_ENEMIGO("Es Enemigo"),
    ES_JUGADOR("Es Jugador"),
    ES_JEFE("Es Jefe"),
    EN_LLAMAS("En Llamas"),
    CONGELADO("Congelado"),
    EN_EL_AIRE("En el Aire"),
    EN_AGUA("En Agua"),
    VIDA_BAJA("Vida < 40%"),
    MANA_ALTO("Maná > 50%"),
    DE_NOCHE("De Noche"),
    LLUEVE("Llueve"),
    AZAR_50("Azar 50%");

    private final String label;

    RuneCondition(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public RuneCondition next() {
        RuneCondition[] vals = values();
        return vals[(ordinal() + 1) % vals.length];
    }

    public static RuneCondition fromName(String raw) {
        if (raw == null || raw.isBlank()) {
            return HAY_ENTIDAD;
        }
        String norm = raw.trim().toUpperCase(java.util.Locale.ROOT);
        for (RuneCondition c : values()) {
            if (c.name().equals(norm)) {
                return c;
            }
        }
        return HAY_ENTIDAD;
    }
}
