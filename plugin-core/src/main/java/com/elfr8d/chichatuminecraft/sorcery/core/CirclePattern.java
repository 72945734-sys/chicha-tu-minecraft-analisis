package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.Locale;

/**
 * Los 10 patrones geométricos blancos (256x256 PNG + alpha) de círculos mágicos (SPEC_SORCERY §6.1).
 * Cero dependencias de Bukkit/Paper.
 */
public enum CirclePattern {
    FIRE,
    ICE,
    LIGHTNING,
    LIFE,
    UMBRA,
    GRAVITY,
    CONDITION,
    LOOP,
    WORLD,
    TRIGGER;

    public String craftEngineItemId() {
        return "ctm:circle_" + name().toLowerCase(Locale.ROOT);
    }

    public String textureName() {
        return "pattern_" + name().toLowerCase(Locale.ROOT);
    }
}
