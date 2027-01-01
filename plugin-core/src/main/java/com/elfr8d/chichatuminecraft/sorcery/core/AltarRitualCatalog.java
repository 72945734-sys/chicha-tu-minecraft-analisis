package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Catálogo puro de Rituales Físicos en el Altar Arcano ({@code ctm:arcane_altar}) — SPEC_SORCERY §5 & §7.4.
 * Incluye: Núcleo de Eco, Despertar de 5 Báculos, Despertar de 3 Grimorios T3–T5,
 * las 30 Runas T4 y T5, y Esencias/Sellos de Maná T4–T5.
 * Cero dependencias de Bukkit/Paper.
 */
public final class AltarRitualCatalog {

    public record RitualInput(String itemId, int amount, int requiredTier) {
        public RitualInput(String itemId, int amount) {
            this(itemId, amount, 0);
        }
    }

    public record AltarRitual(
        String id,
        String displayName,
        String resultId,
        int resultAmount,
        int resultTier,
        int minSorcererLevel,
        double xpReward,
        double solesReward,
        CirclePattern circlePattern,
        int circleRgb,
        List<RitualInput> inputs
    ) {
        public AltarRitual {
            inputs = List.copyOf(inputs);
        }
    }

    private static final List<AltarRitual> ALL = buildAll();
    private static final Map<String, AltarRitual> BY_ID = ALL.stream()
        .collect(Collectors.toUnmodifiableMap(AltarRitual::id, r -> r));

    private AltarRitualCatalog() {}

    public static List<AltarRitual> all() { return ALL; }

    public static AltarRitual byId(String id) { return id == null ? null : BY_ID.get(id); }

    /**
     * Encuentra el primer ritual cuyas entradas coincidan exactamente (o estén contenidas en su totalidad)
     * con los ítems depositados en el altar.
     * Clave de {@code placedCounts}: {@code itemId} (o {@code itemId + "#T" + tier} para ítems con tier).
     */
    public static AltarRitual matchExact(Map<String, Integer> placedCounts) {
        if (placedCounts == null || placedCounts.isEmpty()) return null;
        int totalPlaced = placedCounts.values().stream().mapToInt(Integer::intValue).sum();
        for (AltarRitual r : ALL) {
            int expectedTotal = r.inputs().stream().mapToInt(RitualInput::amount).sum();
            if (totalPlaced != expectedTotal) continue;
            boolean ok = true;
            for (RitualInput in : r.inputs()) {
                String key = in.requiredTier() > 0 ? (in.itemId() + "#T" + in.requiredTier()) : in.itemId();
                if (placedCounts.getOrDefault(key, 0) < in.amount()) {
                    ok = false;
                    break;
                }
            }
            if (ok) return r;
        }
        return null;
    }

    private static List<AltarRitual> buildAll() {
        List<AltarRitual> list = new ArrayList<>();

        // 1. Reactivo Maestro (Núcleo de Eco Resonante)
        list.add(new AltarRitual("ritual_resonant_echo_core", "Núcleo de Eco Resonante",
            SorceryRecipeCatalog.RESONANT_ECHO_CORE, 1, 0, 6, 35.0, 200.0,
            CirclePattern.LOOP, 0x22D3EE, List.of(
                new RitualInput("minecraft:echo_shard", 2),
                new RitualInput("minecraft:ender_eye", 1),
                new RitualInput("ctm:osmium_ingot", 2),
                new RitualInput(SorceryRecipeCatalog.MEMORY_PRISM, 1)
            )));

        // 2. Despertar de los 5 Báculos (Armazón forjado por Herrero + Núcleo Mágico/Jefe)
        list.add(new AltarRitual("ritual_awaken_cobalt_staff", "Despertar: Bastón de Cobalto",
            "ctm:cobalt_staff", 1, 3, 6, 45.0, 260.0,
            CirclePattern.LIGHTNING, 0x60A5FA, List.of(
                new RitualInput("ctm:frame_cobalt_staff", 1),
                new RitualInput(SorceryRecipeCatalog.RECHARGED_DIAMOND, 2),
                new RitualInput("ctm:cobalt_ingot", 2)
            )));
        list.add(new AltarRitual("ritual_awaken_sulfur_staff", "Despertar: Báculo de Azufre",
            "ctm:sulfur_staff", 1, 3, 6, 50.0, 280.0,
            CirclePattern.FIRE, 0xF97316, List.of(
                new RitualInput("ctm:frame_sulfur_staff", 1),
                new RitualInput("ctm:sulfur_catalyst", 1),
                new RitualInput(SorceryRecipeCatalog.CRYSTALLINE_BLAZE_ASH, 2)
            )));
        list.add(new AltarRitual("ritual_awaken_tunche_staff", "Despertar: Báculo Silbante",
            "ctm:tunche_staff", 1, 4, 7, 65.0, 380.0,
            CirclePattern.ICE, 0x38BDF8, List.of(
                new RitualInput("ctm:frame_tunche_staff", 1),
                new RitualInput("ctm:tunche_whistling_soul", 1),
                new RitualInput(SorceryRecipeCatalog.ETERNAL_ANDEAN_ICE, 2)
            )));
        list.add(new AltarRitual("ritual_awaken_muki_scepter", "Despertar: Cetro de Osmio del Muki",
            "ctm:muki_scepter", 1, 4, 8, 70.0, 420.0,
            CirclePattern.GRAVITY, 0x2DD4BF, List.of(
                new RitualInput("ctm:frame_muki_scepter", 1),
                new RitualInput("ctm:muki_osmium_heart", 1),
                new RitualInput(SorceryRecipeCatalog.RESONANT_ECHO_CORE, 1)
            )));
        list.add(new AltarRitual("ritual_awaken_amaru_staff", "Despertar: Báculo de Amaru (Reliquia)",
            "ctm:amaru_staff", 1, 5, 10, 80.0, 500.0,
            CirclePattern.FIRE, 0xFACC15, List.of(
                new RitualInput("ctm:frame_amaru_staff", 1),
                new RitualInput("ctm:amaru_scale", 2),
                new RitualInput(SorceryRecipeCatalog.RESONANT_ECHO_CORE, 1)
            )));

        // 3. Despertar de Grimorios T3–T5 (Broche forjado por Herrero + Grimorio previo + Drop)
        list.add(new AltarRitual("ritual_grimoire_titanium", "Despertar: Grimorio de Titanio (T3)",
            "ctm:grimoire_titanium", 1, 3, 6, 40.0, 240.0,
            CirclePattern.CONDITION, 0x38BDF8, List.of(
                new RitualInput("ctm:grimoire_clasp_titanium", 1),
                new RitualInput("ctm:grimoire_cobalt", 1),
                new RitualInput(SorceryRecipeCatalog.VOID_SENTINEL_SHARD, 1)
            )));
        list.add(new AltarRitual("ritual_grimoire_osmium", "Despertar: Grimorio de Osmio (T4)",
            "ctm:grimoire_osmium", 1, 4, 7, 55.0, 340.0,
            CirclePattern.LOOP, 0x22D3EE, List.of(
                new RitualInput("ctm:grimoire_clasp_osmium", 1),
                new RitualInput("ctm:grimoire_titanium", 1),
                new RitualInput("ctm:muki_osmium_heart", 1)
            )));
        list.add(new AltarRitual("ritual_grimoire_eclipse", "Despertar: Grimorio de Iridio Oscuro (T5)",
            "ctm:grimoire_eclipse_iridium", 1, 5, 9, 80.0, 500.0,
            CirclePattern.UMBRA, 0xC084FC, List.of(
                new RitualInput("ctm:grimoire_clasp_iridium", 1),
                new RitualInput("ctm:grimoire_osmium", 1),
                new RitualInput("ctm:amaru_scale", 1),
                new RitualInput("ctm:tunche_whistling_soul", 1)
            )));

        // 4. Las 30 Runas en Tier 4 y Tier 5
        for (RuneType rt : RuneType.values()) {
            String key = rt.name().toLowerCase(Locale.ROOT);
            String bossDropT4 = t4BossDropFor(rt);
            CirclePattern pat = rt.circlePattern() != null ? rt.circlePattern() : CirclePattern.WORLD;
            list.add(new AltarRitual(
                "ritual_rune_t4_" + key,
                "Runa " + rt.displayName() + " IV",
                rt.craftEngineId(), 1, 4, 7, 35.0, 200.0,
                pat, rt.circleRgb(), List.of(
                    new RitualInput(rt.craftEngineId(), 1, 3),
                    new RitualInput(SorceryRecipeCatalog.OSMIUM_RUNE_PLATE, 1),
                    new RitualInput(bossDropT4, 1)
                )
            ));
            String starOrHeart = (rt.category() == RuneType.Category.ACTION || rt.category() == RuneType.Category.SHAPE)
                ? "minecraft:nether_star" : "minecraft:heart_of_the_sea";
            list.add(new AltarRitual(
                "ritual_rune_t5_" + key,
                "Runa " + rt.displayName() + " V (Cataclismo)",
                rt.craftEngineId(), 1, 5, 9, 60.0, 380.0,
                pat, rt.circleRgb(), List.of(
                    new RitualInput(rt.craftEngineId(), 1, 4),
                    new RitualInput(SorceryRecipeCatalog.IRIDIUM_RUNE_PLATE, 1),
                    new RitualInput("ctm:amaru_scale", 1),
                    new RitualInput(starOrHeart, 1)
                )
            ));
        }

        // 5. Esencias Elementales T4–T5 y Sello de Maná T4–T5
        for (SorceryElement elem : SorceryElement.values()) {
            String k = elem.name().toLowerCase(Locale.ROOT);
            CirclePattern pat = switch (elem) {
                case FIRE -> CirclePattern.FIRE;
                case ICE -> CirclePattern.ICE;
                case LIGHTNING -> CirclePattern.LIGHTNING;
                case LIFE -> CirclePattern.LIFE;
                case GRAVITY -> CirclePattern.GRAVITY;
                case UMBRA -> CirclePattern.UMBRA;
            };
            list.add(new AltarRitual("ritual_essence_t4_" + k, "Esencia de " + elem.displayName() + " IV",
                elem.essenceItemId(), 1, 4, 7, 35.0, 210.0, pat, elem.rgb(), List.of(
                    new RitualInput(elem.essenceItemId(), 1, 3),
                    new RitualInput("ctm:osmium_ingot", 2),
                    new RitualInput(SorceryRecipeCatalog.RESONANT_ECHO_CORE, 1)
                )));
            list.add(new AltarRitual("ritual_essence_t5_" + k, "Esencia de " + elem.displayName() + " V",
                elem.essenceItemId(), 1, 5, 9, 60.0, 380.0, pat, elem.rgb(), List.of(
                    new RitualInput(elem.essenceItemId(), 1, 4),
                    new RitualInput("ctm:iridium_ingot", 2),
                    new RitualInput("ctm:amaru_scale", 1)
                )));
        }

        list.add(new AltarRitual("ritual_mana_seal_t4", "Sello de Maná IV",
            SorceryRecipeCatalog.MANA_SEAL, 1, 4, 7, 35.0, 200.0, CirclePattern.LOOP, 0x38BDF8, List.of(
                new RitualInput(SorceryRecipeCatalog.MANA_SEAL, 1, 3),
                new RitualInput("ctm:osmium_ingot", 2),
                new RitualInput(SorceryRecipeCatalog.MEMORY_PRISM, 1)
            )));
        list.add(new AltarRitual("ritual_mana_seal_t5", "Sello de Maná V",
            SorceryRecipeCatalog.MANA_SEAL, 1, 5, 9, 60.0, 380.0, CirclePattern.LOOP, 0xC084FC, List.of(
                new RitualInput(SorceryRecipeCatalog.MANA_SEAL, 1, 4),
                new RitualInput("ctm:iridium_ingot", 2),
                new RitualInput("ctm:amaru_scale", 1)
            )));

        return List.copyOf(list);
    }

    private static String t4BossDropFor(RuneType rt) {
        return switch (rt) {
            case DANO_HIELO, DANO_AGUA, ESTADO, DANO_ARCANO, SI -> "ctm:tunche_whistling_soul";
            case TELETRANSPORTAR, GUARDAR_MEM, CARGAR_MEM, TAJO_ARCANO -> SorceryRecipeCatalog.VOID_SENTINEL_SHARD;
            case DANO_FUEGO, EXPLOSION -> "ctm:sulfur_catalyst";
            default -> "ctm:muki_osmium_heart";
        };
    }
}
