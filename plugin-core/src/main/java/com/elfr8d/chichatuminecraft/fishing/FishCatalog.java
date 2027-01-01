package com.elfr8d.chichatuminecraft.fishing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Static immutable catalog of 36 custom fish species (12 per dimension: 4 Común, 4 Raro, 2 Épico, 2 Legendario).
 */
public final class FishCatalog {

    public static final String NETHERITE_FISHING_ROD_ID = "ctm:netherite_fishing_rod";

    private static final List<FishSpecies> ALL;
    private static final Map<String, FishSpecies> BY_ID;
    private static final Map<FishDimension, List<FishSpecies>> BY_DIMENSION;

    static {
        List<FishSpecies> list = List.of(
            // ==================== OVERWORLD (12) ====================
            new FishSpecies("ctm:fish_pejerrey_costero", "Pejerrey Costero", FishDimension.OVERWORLD, FishRarity.COMUN, 0.35, 120.0, "Pez fino plateado de la costa peruana."),
            new FishSpecies("ctm:fish_anchoveta_peruana", "Anchoveta Peruana", FishDimension.OVERWORLD, FishRarity.COMUN, 0.25, 130.0, "Cardumen clásico de aguas frías."),
            new FishSpecies("ctm:fish_lisa_rio", "Lisa de Río", FishDimension.OVERWORLD, FishRarity.COMUN, 1.10, 150.0, "Ágil y brillante entre corrientes dulces."),
            new FishSpecies("ctm:fish_bagre_amazonico", "Bagre Amazónico", FishDimension.OVERWORLD, FishRarity.COMUN, 2.40, 175.0, "De bigotes largos y carne firme."),

            new FishSpecies("ctm:fish_trucha_andina", "Trucha Arcoíris Andina", FishDimension.OVERWORLD, FishRarity.RARO, 1.80, 320.0, "Pintas rosadas de lagunas de altura."),
            new FishSpecies("ctm:fish_corvina_plateada", "Corvina Plateada", FishDimension.OVERWORLD, FishRarity.RARO, 3.20, 360.0, "Apreciada en las cevicherías del puerto."),
            new FishSpecies("ctm:fish_doncella_ucayali", "Doncella del Ucayali", FishDimension.OVERWORLD, FishRarity.RARO, 5.50, 410.0, "Depredadora rayada de ríos profundos."),
            new FishSpecies("ctm:fish_pirana_roja", "Piraña Roja", FishDimension.OVERWORLD, FishRarity.RARO, 1.20, 440.0, "Pequeña, feroz y de aletas carmesí."),

            new FishSpecies("ctm:fish_paiche_amazonico", "Paiche Amazónico", FishDimension.OVERWORLD, FishRarity.EPICO, 25.00, 950.0, "Gigante escamado de la selva baja."),
            new FishSpecies("ctm:fish_lenguado_real", "Lenguado Real", FishDimension.OVERWORLD, FishRarity.EPICO, 4.50, 1100.0, "Rareza costera de aletas doradas."),

            new FishSpecies("ctm:fish_dorado_titicaca", "Pez Dorado del Titicaca", FishDimension.OVERWORLD, FishRarity.LEGENDARIO, 8.00, 2000.0, "Reliquia sagrada bañada en sol andino."),
            new FishSpecies("ctm:fish_carpa_chicha_imperial", "Carpa Chicha Imperial", FishDimension.OVERWORLD, FishRarity.LEGENDARIO, 12.00, 2200.0, "Brilla con colores neón de leyenda."),

            // ==================== NETHER (12) ====================
            new FishSpecies("ctm:fish_sardina_magma", "Sardina de Magma", FishDimension.NETHER, FishRarity.COMUN, 0.45, 180.0, "Sobrevive en la superficie hirviente."),
            new FishSpecies("ctm:fish_pez_ceniza", "Pez Ceniza", FishDimension.NETHER, FishRarity.COMUN, 0.90, 200.0, "Cuerpo grisáceo con brasas internas."),
            new FishSpecies("ctm:fish_anguila_basalto", "Anguila de Basalto", FishDimension.NETHER, FishRarity.COMUN, 2.20, 230.0, "Se desliza entre pilares volcánicos."),
            new FishSpecies("ctm:fish_carpa_netherrack", "Carpa de Netherrack", FishDimension.NETHER, FishRarity.COMUN, 3.00, 260.0, "Escamas rojas resistentes al fuego."),

            new FishSpecies("ctm:fish_pirana_blaze", "Piraña de Blaze", FishDimension.NETHER, FishRarity.RARO, 1.50, 480.0, "Muerde anzuelos al rojo vivo."),
            new FishSpecies("ctm:fish_cuerno_cuarzo", "Pez Cuerno de Cuarzo", FishDimension.NETHER, FishRarity.RARO, 2.80, 530.0, "Aleta frontal tallada en cuarzo puro."),
            new FishSpecies("ctm:fish_raya_alma_azul", "Raya de Alma Azul", FishDimension.NETHER, FishRarity.RARO, 4.20, 600.0, "Planea bajo mares de lava y almas."),
            new FishSpecies("ctm:fish_pargo_carmesi", "Pargo Carmesí", FishDimension.NETHER, FishRarity.RARO, 3.60, 650.0, "Escamas vivas como esporas carmesí."),

            new FishSpecies("ctm:fish_anguila_obsidiana", "Anguila de Obsidiana Llorosa", FishDimension.NETHER, FishRarity.EPICO, 9.50, 1450.0, "Destila lágrimas violetas incandescentes."),
            new FishSpecies("ctm:fish_tiburon_magma", "Tiburón de Magma", FishDimension.NETHER, FishRarity.EPICO, 35.00, 1650.0, "Cazador temido de los lagos de lava."),

            new FishSpecies("ctm:fish_koi_netherite", "Koi Infernal de Netherite", FishDimension.NETHER, FishRarity.LEGENDARIO, 14.00, 2900.0, "Escamas forjadas en metal ancestral."),
            new FishSpecies("ctm:fish_leviatan_brasas", "Leviatán de Brasas", FishDimension.NETHER, FishRarity.LEGENDARIO, 48.00, 3200.0, "Monarca ígneo de las profundidades."),

            // ==================== LA RINCONADA (12) ====================
            new FishSpecies("ctm:fish_carachi_helado", "Carachi Helado", FishDimension.RINCONADA, FishRarity.COMUN, 0.40, 220.0, "Resistente al hielo perpetuo de altura."),
            new FishSpecies("ctm:fish_pejerrey_glaciar", "Pejerrey de Glaciar", FishDimension.RINCONADA, FishRarity.COMUN, 0.55, 245.0, "Translúcido como escarcha recién caída."),
            new FishSpecies("ctm:fish_bagre_escarcha", "Bagre de Escarcha", FishDimension.RINCONADA, FishRarity.COMUN, 2.10, 280.0, "Habita pozos oscuros bajo la nieve."),
            new FishSpecies("ctm:fish_minnow_pizarra", "Minnow de Pizarra", FishDimension.RINCONADA, FishRarity.COMUN, 0.30, 300.0, "Pequeño y veloz junto a vetas mineras."),

            new FishSpecies("ctm:fish_trucha_cobalto", "Trucha de Cobalto", FishDimension.RINCONADA, FishRarity.RARO, 2.50, 580.0, "Brillo azul metálico de mina glacial."),
            new FishSpecies("ctm:fish_salmon_titanio", "Salmón de Titanio", FishDimension.RINCONADA, FishRarity.RARO, 4.80, 640.0, "Escamas templadas contra el soroche."),
            new FishSpecies("ctm:fish_cristal_andino", "Pez Cristal Andino", FishDimension.RINCONADA, FishRarity.RARO, 1.90, 700.0, "Refracta la luz de las antorchas."),
            new FishSpecies("ctm:fish_raya_tundra", "Raya de Tundra", FishDimension.RINCONADA, FishRarity.RARO, 6.00, 760.0, "Alas pálidas bajo el hielo del glaciar."),

            new FishSpecies("ctm:fish_salmon_osmio", "Salmón de Osmio", FishDimension.RINCONADA, FishRarity.EPICO, 11.00, 1750.0, "Pesado y luminiscente como el osmio."),
            new FishSpecies("ctm:fish_esturion_tungsteno", "Esturión de Tungsteno", FishDimension.RINCONADA, FishRarity.EPICO, 28.00, 1950.0, "Coraza mineral casi indestructible."),

            new FishSpecies("ctm:fish_trucha_iridio", "Trucha Reliquia de Iridio", FishDimension.RINCONADA, FishRarity.LEGENDARIO, 15.00, 3400.0, "Irradia energía violeta del abismo."),
            new FishSpecies("ctm:fish_corona_muki", "Pez Corona del Muki", FishDimension.RINCONADA, FishRarity.LEGENDARIO, 22.00, 3800.0, "Tributo místico del guardián de la mina.")
        );

        Map<String, FishSpecies> byId = new LinkedHashMap<>();
        EnumMap<FishDimension, List<FishSpecies>> byDim = new EnumMap<>(FishDimension.class);
        for (FishDimension d : FishDimension.values()) {
            byDim.put(d, new ArrayList<>());
        }
        for (FishSpecies species : list) {
            if (byId.put(species.id(), species) != null) {
                throw new IllegalStateException("Duplicate FishSpecies id: " + species.id());
            }
            byDim.get(species.dimension()).add(species);
        }
        EnumMap<FishDimension, List<FishSpecies>> frozenDim = new EnumMap<>(FishDimension.class);
        for (Map.Entry<FishDimension, List<FishSpecies>> e : byDim.entrySet()) {
            frozenDim.put(e.getKey(), Collections.unmodifiableList(e.getValue()));
        }

        ALL = List.copyOf(list);
        BY_ID = Collections.unmodifiableMap(byId);
        BY_DIMENSION = Collections.unmodifiableMap(frozenDim);
    }

    private FishCatalog() {}

    public static List<FishSpecies> all() {
        return ALL;
    }

    public static Optional<FishSpecies> byId(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_ID.get(id));
    }

    public static List<FishSpecies> byDimension(FishDimension dimension) {
        if (dimension == null) {
            return List.of();
        }
        return BY_DIMENSION.getOrDefault(dimension, List.of());
    }

    public static List<FishSpecies> byDimensionAndRarity(FishDimension dimension, FishRarity rarity) {
        if (dimension == null || rarity == null) {
            return List.of();
        }
        List<FishSpecies> result = new ArrayList<>();
        for (FishSpecies species : byDimension(dimension)) {
            if (species.rarity() == rarity) {
                result.add(species);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static boolean isCustomFishId(String id) {
        return id != null && BY_ID.containsKey(id);
    }
}
