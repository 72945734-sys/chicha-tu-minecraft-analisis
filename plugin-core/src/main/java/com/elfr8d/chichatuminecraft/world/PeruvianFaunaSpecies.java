package com.elfr8d.chichatuminecraft.world;

import java.util.Locale;
import java.util.Set;

/**
 * Pure metadata enum for the 7 Peruvian Fauna custom mobs.
 * Zero Bukkit/RegistryAccess dependencies so unit tests run standalone in JUnit 5.
 */
public enum PeruvianFaunaSpecies {
    PUMA_ANDINO(
        "puma_andino",
        "Puma Andino",
        "<#EAB308>",
        Set.of("windswept_hills", "taiga", "grove"),
        1, 1, 3, false
    ),
    GALLITO_ROCAS(
        "gallito_rocas",
        "Gallito de las Rocas",
        "<#FB923C>",
        Set.of("jungle", "bamboo_jungle", "lush_caves"),
        1, 1, 3, true
    ),
    OTORONGO(
        "otorongo",
        "Otorongo",
        "<#F59E0B>",
        Set.of("jungle", "sparse_jungle"),
        1, 1, 2, false
    ),
    DELFIN_ROSADO(
        "delfin_rosado",
        "Delfín Rosado",
        "<#F472B6>",
        Set.of("river", "mangrove_swamp"),
        1, 2, 3, true
    ),
    ANACONDA(
        "anaconda",
        "Anaconda",
        "<#84CC16>",
        Set.of("mangrove_swamp", "swamp", "jungle"),
        1, 1, 2, true
    ),
    PINGUINO_HUMBOLDT(
        "pinguino_humboldt",
        "Pingüino de Humboldt",
        "<#E2E8F0>",
        Set.of("stony_shore", "beach"),
        2, 4, 6, true
    ),
    LOBO_MARINO(
        "lobo_marino",
        "Lobo Marino",
        "<#A8A29E>",
        Set.of("stony_shore", "beach", "ocean"),
        2, 3, 5, true
    );

    private final String id;
    private final String displayName;
    private final String colorTag;
    private final Set<String> biomes;
    private final int minGroup;
    private final int maxGroup;
    private final int nearbyCap;
    private final boolean disableSightTrace;

    PeruvianFaunaSpecies(
        String id,
        String displayName,
        String colorTag,
        Set<String> biomes,
        int minGroup,
        int maxGroup,
        int nearbyCap,
        boolean disableSightTrace
    ) {
        this.id = id;
        this.displayName = displayName;
        this.colorTag = colorTag;
        this.biomes = biomes;
        this.minGroup = minGroup;
        this.maxGroup = maxGroup;
        this.nearbyCap = nearbyCap;
        this.disableSightTrace = disableSightTrace;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public String colorTag() { return colorTag; }
    public Set<String> biomes() { return biomes; }
    public int minGroup() { return minGroup; }
    public int maxGroup() { return maxGroup; }
    public int nearbyCap() { return nearbyCap; }
    public boolean disableSightTrace() { return disableSightTrace; }

    public boolean matchesBiome(String biomeKey) {
        if (biomeKey == null || biomeKey.isBlank()) return false;
        String clean = biomeKey.toLowerCase(Locale.ROOT);
        int colon = clean.indexOf(':');
        if (colon >= 0) {
            clean = clean.substring(colon + 1);
        }
        return biomes.contains(clean);
    }

    public static PeruvianFaunaSpecies byId(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.toLowerCase(Locale.ROOT).trim();
        for (PeruvianFaunaSpecies s : values()) {
            if (s.id.equals(clean)) return s;
        }
        return null;
    }
}
