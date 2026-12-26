package com.elfr8d.chichatuminecraft.phone;

import org.bukkit.Material;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Curated palette of recognizable vanilla blocks for Ubícate P checkpoints.
 * Validation helpers are pure string-based so JUnit 5 tests can run without Paper RegistryAccess.
 */
public final class WaypointIconPalette {

    public static final String DEFAULT_ICON = "LODESTONE";

    public record PaletteEntry(String materialName, String displayLabel) {}

    private static final List<PaletteEntry> ENTRIES = List.of(
        new PaletteEntry("LODESTONE", "Magnetita (Por defecto)"),
        new PaletteEntry("BEACON", "Faro"),
        new PaletteEntry("CAMPFIRE", "Fogata"),
        new PaletteEntry("CHEST", "Cofre"),
        new PaletteEntry("CRAFTING_TABLE", "Mesa de Crafteo"),
        new PaletteEntry("FURNACE", "Horno"),
        new PaletteEntry("ANVIL", "Yunque"),
        new PaletteEntry("ENCHANTING_TABLE", "Mesa de Encantamientos"),
        new PaletteEntry("ENDER_CHEST", "Cofre de Ender"),
        new PaletteEntry("DIAMOND_ORE", "Mena de Diamante"),
        new PaletteEntry("GOLD_BLOCK", "Bloque de Oro"),
        new PaletteEntry("IRON_BLOCK", "Bloque de Hierro"),
        new PaletteEntry("EMERALD_BLOCK", "Bloque de Esmeralda"),
        new PaletteEntry("HAY_BLOCK", "Bala de Heno"),
        new PaletteEntry("OAK_LOG", "Tronco de Roble"),
        new PaletteEntry("BRICKS", "Ladrillos"),
        new PaletteEntry("OBSIDIAN", "Obsidiana"),
        new PaletteEntry("LANTERN", "Farol"),
        new PaletteEntry("BELL", "Campana"),
        new PaletteEntry("RED_BED", "Cama Roja"),
        new PaletteEntry("NETHER_BRICKS", "Ladrillos del Nether"),
        new PaletteEntry("END_STONE", "Piedra del End")
    );

    private static final Set<String> ALLOWED_NAMES = ENTRIES.stream()
        .map(PaletteEntry::materialName)
        .collect(Collectors.toUnmodifiableSet());

    private WaypointIconPalette() {}

    public static List<PaletteEntry> entries() {
        return ENTRIES;
    }

    public static boolean isValidIcon(String rawMaterialName) {
        if (rawMaterialName == null || rawMaterialName.isBlank()) {
            return false;
        }
        return ALLOWED_NAMES.contains(rawMaterialName.trim().toUpperCase(Locale.ROOT));
    }

    public static String normalizeOrDefault(String rawMaterialName) {
        if (rawMaterialName == null || rawMaterialName.isBlank()) {
            return DEFAULT_ICON;
        }
        String normalized = rawMaterialName.trim().toUpperCase(Locale.ROOT);
        return ALLOWED_NAMES.contains(normalized) ? normalized : DEFAULT_ICON;
    }

    public static String labelFor(String rawMaterialName) {
        String normalized = normalizeOrDefault(rawMaterialName);
        for (PaletteEntry entry : ENTRIES) {
            if (entry.materialName().equals(normalized)) {
                return entry.displayLabel();
            }
        }
        return "Magnetita";
    }

    public static Material resolveMaterial(String rawMaterialName) {
        String normalized = normalizeOrDefault(rawMaterialName);
        Material matched = Material.matchMaterial(normalized);
        return matched != null ? matched : Material.LODESTONE;
    }
}
