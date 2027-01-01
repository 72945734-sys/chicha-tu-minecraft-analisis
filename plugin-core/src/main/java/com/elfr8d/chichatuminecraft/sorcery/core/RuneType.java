package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Catálogo cerrado de las 30 Runas Base del Lenguaje Rúnico (SPEC_SORCERY §3.5).
 * Cero dependencias de Bukkit/Paper.
 */
public enum RuneType {
    // --- Sensores / Cursor (6) ---
    YO("ctm:rune_self", "Yo", Category.CURSOR, 1.0, 1, 0.0, CirclePattern.WORLD, 0x22D3EE,
        List.of(), List.of()),
    MIRAR("ctm:rune_look", "Mirar", Category.CURSOR, 3.0, 1, 0.0, CirclePattern.TRIGGER, 0x38BDF8,
        List.of("14", "20", "26", "8"), List.of()),
    MOVER_POS("ctm:rune_move_pos", "Mover Pos", Category.CURSOR, 3.0, 1, 0.0, CirclePattern.GRAVITY, 0x38BDF8,
        List.of("arriba", "adelante", "abajo", "atras", "izq", "der"), List.of("4", "8", "16", "18", "2")),
    ROTAR_DIR("ctm:rune_rotate_dir", "Rotar Dir", Category.CURSOR, 2.0, 1, 0.0, CirclePattern.GRAVITY, 0x0EA5E9,
        List.of("yaw", "pitch"), List.of("+45", "+90", "+30", "+15", "-30", "-45")),
    APUNTAR_A("ctm:rune_aim_at", "Apuntar A", Category.CURSOR, 2.0, 1, 0.0, CirclePattern.TRIGGER, 0x67E8F9,
        List.of("A", "B", "C", "YO"), List.of()),
    BUSCAR_ENTIDADES("ctm:rune_search", "Buscar Entidades", Category.CURSOR, 6.0, 2, 0.0, CirclePattern.CONDITION, 0x06B6D4,
        List.of("5", "7", "3"), List.of("enemigos", "aliados", "todos", "jugadores")),

    // --- Memoria (2) ---
    GUARDAR_MEM("ctm:rune_mem_store", "Guardar Mem", Category.MEMORY, 3.0, 1, 0.0, CirclePattern.LOOP, 0xFACC15,
        List.of("A", "B", "C"), List.of("POS", "ENTIDAD", "DIR")),
    CARGAR_MEM("ctm:rune_mem_load", "Cargar Mem", Category.MEMORY, 2.0, 1, 0.0, CirclePattern.LOOP, 0xFDE047,
        List.of("A", "B", "C"), List.of()),

    // --- Formas (2) ---
    PROYECTIL("ctm:rune_projectile", "Proyectil", Category.SHAPE, 7.0, 2, 0.0, CirclePattern.TRIGGER, 0x60A5FA,
        List.of("normal", "rapido", "pesado"), List.of("recto", "gravedad", "homing")),
    SELLO_VISUAL("ctm:rune_seal_visual", "Sello Visual", Category.SHAPE, 4.0, 1, 0.0, CirclePattern.LOOP, 0x60A5FA,
        List.of("3", "5", "2"), List.of("2:suelo", "3:suelo", "5:suelo", "1:suelo", "2:frontal", "3:frontal")),

    // --- Acciones Combate / Física / Apoyo (11) ---
    DANO_FUEGO("ctm:rune_dmg_fire", "Daño Fuego", Category.ACTION, 9.0, 1, 8.0, CirclePattern.FIRE, 0xEF4444,
        List.of(), List.of()),
    DANO_HIELO("ctm:rune_dmg_ice", "Daño Hielo", Category.ACTION, 8.0, 1, 7.5, CirclePattern.ICE, 0x38BDF8,
        List.of(), List.of()),
    DANO_AGUA("ctm:rune_dmg_water", "Daño Agua", Category.ACTION, 8.5, 1, 7.5, CirclePattern.ICE, 0x0EA5E9,
        List.of(), List.of()),
    DANO_RAYO("ctm:rune_dmg_lightning", "Daño Rayo", Category.ACTION, 11.0, 1, 9.5, CirclePattern.LIGHTNING, 0xFACC15,
        List.of(), List.of()),
    DANO_ARCANO("ctm:rune_dmg_arcane", "Daño Arcano", Category.ACTION, 10.0, 1, 8.5, CirclePattern.UMBRA, 0xA855F7,
        List.of(), List.of()),
    TAJO_ARCANO("ctm:rune_weapon_slash", "Tajo Arcano", Category.ACTION, 10.0, 2, 8.0, CirclePattern.TRIGGER, 0x38BDF8,
        List.of("horizontal", "diagonal", "cruz"), List.of("7", "9", "5")),
    EXPLOSION("ctm:rune_explosion", "Explosión", Category.ACTION, 14.0, 2, 11.0, CirclePattern.FIRE, 0xF97316,
        List.of("3.5", "5.0", "2.5"), List.of("fuego", "hielo", "rayo", "arcano", "umbra", "agua")),
    IMPULSAR("ctm:rune_impulse", "Impulsar", Category.ACTION, 7.0, 1, 0.0, CirclePattern.GRAVITY, 0x2DD4BF,
        List.of("dir", "arriba", "abajo", "hacia_pos", "desde_pos"), List.of("0.9", "1.3", "1.8", "0.5")),
    ESTADO("ctm:rune_status", "Estado", Category.ACTION, 8.0, 1, 0.0, CirclePattern.UMBRA, 0xC084FC,
        List.of("quemar", "congelar", "levitar", "cegar", "silenciar", "veneno", "wither", "mojar"), List.of("2", "3", "4", "1")),
    APOYO("ctm:rune_support", "Apoyo", Category.ACTION, 11.0, 1, 0.0, CirclePattern.LIFE, 0x4ADE80,
        List.of("curar", "escudo", "limpiar", "saturar"), List.of()),
    TELETRANSPORTAR("ctm:rune_teleport", "Teletransportar", Category.ACTION, 16.0, 2, 0.0, CirclePattern.GRAVITY, 0xE879F9,
        List.of("yo", "target"), List.of()),

    // --- Interacción con Mundo (2) ---
    BLOQUE_TEMPORAL("ctm:rune_temp_block", "Bloque Temporal", Category.WORLD, 6.0, 2, 0.0, CirclePattern.WORLD, 0xF59E0B,
        List.of("hielo", "piedra_arcana", "luz"), List.of("6", "9", "12", "3")),
    ALTERAR_BLOQUE("ctm:rune_alter_block", "Alterar Bloque", Category.WORLD, 8.0, 2, 0.0, CirclePattern.WORLD, 0xD97706,
        List.of("encender", "congelar_agua", "derretir", "romper", "minar_3x3", "eficiencia"), List.of()),

    // --- Flujo / Eventos (7) ---
    AL_IMPACTAR("ctm:rune_on_hit", "Al Impactar", Category.FLOW, 4.0, 1, 0.0, CirclePattern.TRIGGER, 0xFDE047,
        List.of(), List.of()),
    ESPERAR("ctm:rune_wait", "Esperar", Category.FLOW, 2.0, 1, 0.0, CirclePattern.LOOP, 0xFCD34D,
        List.of("0.4", "0.6", "1.0", "1.5", "2.0", "3.0", "0.2"), List.of()),
    REPETIR("ctm:rune_repeat", "Repetir", Category.FLOW, 3.0, 1, 0.0, CirclePattern.LOOP, 0xEC4899,
        List.of("2", "3", "4", "6", "8"), List.of()),
    PARA_CADA("ctm:rune_foreach", "Para Cada", Category.FLOW, 4.0, 1, 0.0, CirclePattern.CONDITION, 0xDB2777,
        List.of("4", "8", "12", "16"), List.of()),
    SI("ctm:rune_if", "Si", Category.FLOW, 2.0, 1, 0.0, CirclePattern.CONDITION, 0xA855F7,
        Arrays.stream(RuneCondition.values()).map(Enum::name).toList(), List.of()),
    SINO("ctm:rune_else", "Sino", Category.FLOW, 1.0, 0, 0.0, CirclePattern.CONDITION, 0x9333EA,
        List.of(), List.of()),
    FIN("ctm:rune_end", "Fin", Category.FLOW, 0.0, 0, 0.0, null, 0xCBD5E1,
        List.of(), List.of()),

    // --- Modificadores (2) ---
    MULTICAST("ctm:rune_multicast", "Multicast", Category.MODIFIER, 4.0, 1, 0.0, CirclePattern.TRIGGER, 0x84CC16,
        List.of("2", "3"), List.of()),
    EFICIENCIA("ctm:rune_efficiency", "Eficiencia", Category.MODIFIER, 0.0, 0, 0.0, CirclePattern.LIFE, 0xA3E635,
        List.of("0.10", "0.15", "0.20", "0.25"), List.of());

    public enum Category {
        CURSOR("Cursor", "#22D3EE"),
        MEMORY("Memoria", "#FACC15"),
        SHAPE("Forma", "#60A5FA"),
        ACTION("Acción", "#F97316"),
        WORLD("Mundo", "#F59E0B"),
        FLOW("Flujo", "#EC4899"),
        MODIFIER("Modificador", "#84CC16");

        private final String displayName;
        private final String hexColor;

        Category(String displayName, String hexColor) {
            this.displayName = displayName;
            this.hexColor = hexColor;
        }

        public String displayName() {
            return displayName;
        }

        public String hexColor() {
            return hexColor;
        }
    }

    private final String craftEngineId;
    private final String displayName;
    private final Category category;
    private final double baseMana;
    private final int ops;
    private final double basePveDamage;
    private final CirclePattern circlePattern;
    private final int circleRgb;
    private final List<String> param1Values;
    private final List<String> param2Values;

    RuneType(
        String craftEngineId,
        String displayName,
        Category category,
        double baseMana,
        int ops,
        double basePveDamage,
        CirclePattern circlePattern,
        int circleRgb,
        List<String> param1Values,
        List<String> param2Values
    ) {
        this.craftEngineId = craftEngineId;
        this.displayName = displayName;
        this.category = category;
        this.baseMana = baseMana;
        this.ops = ops;
        this.basePveDamage = basePveDamage;
        this.circlePattern = circlePattern;
        this.circleRgb = circleRgb;
        this.param1Values = param1Values;
        this.param2Values = param2Values;
    }

    public String craftEngineId() {
        return craftEngineId;
    }

    public String displayName() {
        return displayName;
    }

    public Category category() {
        return category;
    }

    public String categoryHex() {
        return category.hexColor();
    }

    public double baseMana() {
        return baseMana;
    }

    public int ops() {
        return ops;
    }

    public double basePveDamage() {
        return basePveDamage;
    }

    public CirclePattern circlePattern() {
        return circlePattern;
    }

    public int circleRgb() {
        return circleRgb;
    }

    public List<String> param1Values() {
        return param1Values;
    }

    public List<String> param2Values() {
        return param2Values;
    }

    public boolean isDirectDamage() {
        return switch (this) {
            case DANO_FUEGO, DANO_HIELO, DANO_AGUA, DANO_RAYO, DANO_ARCANO, TAJO_ARCANO, EXPLOSION -> true;
            default -> false;
        };
    }

    public boolean isHarmful() {
        return isDirectDamage() || this == ESTADO || this == IMPULSAR;
    }

    public String defaultParam1() {
        return param1Values.isEmpty() ? "" : param1Values.get(0);
    }

    public String defaultParam2() {
        return param2Values.isEmpty() ? "" : param2Values.get(0);
    }

    public static RuneType fromCraftEngineId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String norm = id.trim().toLowerCase(Locale.ROOT);
        for (RuneType t : values()) {
            if (t.craftEngineId.equals(norm)) {
                return t;
            }
        }
        return null;
    }

    public static RuneType fromName(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        for (RuneType t : values()) {
            if (t.name().equals(norm)) {
                return t;
            }
        }
        return null;
    }
}
