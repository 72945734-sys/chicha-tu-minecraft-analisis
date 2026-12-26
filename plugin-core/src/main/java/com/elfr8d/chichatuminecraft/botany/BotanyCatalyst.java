package com.elfr8d.chichatuminecraft.botany;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Catalizadores de Cirugía y Cruce para el Laboratorio Genético.
 * Incluye los IDs verificados de ítems vanilla y CraftEngine (ctm:).
 */
public final class BotanyCatalyst {

    public static final String ITEM_DIAMOND = "minecraft:diamond";
    public static final String ITEM_NETHERITE_INGOT = "minecraft:netherite_ingot";
    public static final String ITEM_COBALT_INGOT = "ctm:cobalt_ingot";
    public static final String ITEM_TITANIUM_INGOT = "ctm:titanium_ingot";
    public static final String ITEM_TUNGSTEN_INGOT = "ctm:tungsten_ingot";
    public static final String ITEM_OSMIUM_INGOT = "ctm:osmium_ingot";
    public static final String ITEM_IRIDIUM_INGOT = "ctm:iridium_ingot";

    private BotanyCatalyst() {}

    public enum Surgery {
        DIAMOND(
            "Diamante",
            List.of(ITEM_DIAMOND),
            1,
            150.0,
            0.55,
            0.35,
            0.10,
            "Debilita -1 nivel (borra si es Nv. I)"
        ),
        COBALT_TITANIUM(
            "Cobalto / Titanio",
            List.of(ITEM_COBALT_INGOT, ITEM_TITANIUM_INGOT),
            1,
            300.0,
            0.35,
            0.55,
            0.10,
            "Potencia +1 nivel (máx. Nv. III) o muta efecto del mismo Tier"
        ),
        NETHERITE(
            "Netherita",
            List.of(ITEM_NETHERITE_INGOT),
            1,
            600.0,
            0.65,
            0.35,
            0.0,
            "Elimina 1 efecto completo"
        ),
        TUNGSTEN_OSMIUM(
            "Tungsteno / Osmio",
            List.of(ITEM_TUNGSTEN_INGOT, ITEM_OSMIUM_INGOT),
            1,
            1000.0,
            0.80,
            0.20,
            0.0,
            "Elimina 1 efecto completo con alta precisión"
        ),
        IRIDIUM(
            "Iridio",
            List.of(ITEM_IRIDIUM_INGOT),
            1,
            2500.0,
            0.92,
            0.08,
            0.0,
            "Purificación Reliquia (elimina 1 efecto)"
        );

        private final String displayName;
        private final List<String> acceptedItemIds;
        private final int itemAmount;
        private final double defaultCostSoles;
        private final double negativeChance;
        private final double positiveChance;
        private final double specialChance;
        private final String summary;

        Surgery(
            String displayName,
            List<String> acceptedItemIds,
            int itemAmount,
            double defaultCostSoles,
            double negativeChance,
            double positiveChance,
            double specialChance,
            String summary
        ) {
            this.displayName = displayName;
            this.acceptedItemIds = List.copyOf(acceptedItemIds);
            this.itemAmount = itemAmount;
            this.defaultCostSoles = defaultCostSoles;
            this.negativeChance = negativeChance;
            this.positiveChance = positiveChance;
            this.specialChance = specialChance;
            this.summary = summary;
        }

        public String displayName() { return displayName; }
        public List<String> acceptedItemIds() { return acceptedItemIds; }
        public int itemAmount() { return itemAmount; }
        public double defaultCostSoles() { return defaultCostSoles; }
        public double negativeChance() { return negativeChance; }
        public double positiveChance() { return positiveChance; }
        public double specialChance() { return specialChance; }
        public String summary() { return summary; }

        public boolean acceptsItemId(String itemId) {
            if (itemId == null) return false;
            return acceptedItemIds.contains(itemId.trim().toLowerCase(Locale.ROOT));
        }

        public static Optional<Surgery> fromKey(String raw) {
            if (raw == null || raw.isBlank()) return Optional.empty();
            String norm = raw.trim().toUpperCase(Locale.ROOT);
            for (Surgery s : values()) {
                if (s.name().equals(norm)) return Optional.of(s);
            }
            return Optional.empty();
        }
    }

    public enum Cross {
        NONE(
            "Sin Catalizador",
            List.of(),
            0,
            200.0,
            0.05,
            0.45,
            0.25,
            0.25
        ),
        DIAMOND(
            "Diamante",
            List.of(ITEM_DIAMOND),
            2,
            300.0,
            0.12,
            0.50,
            0.23,
            0.15
        ),
        COBALT_TITANIUM(
            "Cobalto / Titanio",
            List.of(ITEM_COBALT_INGOT, ITEM_TITANIUM_INGOT),
            2,
            500.0,
            0.18,
            0.52,
            0.20,
            0.10
        ),
        NETHERITE(
            "Netherita",
            List.of(ITEM_NETHERITE_INGOT),
            1,
            800.0,
            0.28,
            0.47,
            0.17,
            0.08
        ),
        OSMIUM(
            "Osmio",
            List.of(ITEM_OSMIUM_INGOT),
            1,
            1500.0,
            0.38,
            0.44,
            0.13,
            0.05
        ),
        IRIDIUM(
            "Iridio",
            List.of(ITEM_IRIDIUM_INGOT),
            1,
            3000.0,
            0.50,
            0.38,
            0.09,
            0.03
        );

        private final String displayName;
        private final List<String> acceptedItemIds;
        private final int itemAmount;
        private final double defaultCostSoles;
        private final double pureChance;
        private final double hybridChance;
        private final double dominantChance;
        private final double cursedChance;

        Cross(
            String displayName,
            List<String> acceptedItemIds,
            int itemAmount,
            double defaultCostSoles,
            double pureChance,
            double hybridChance,
            double dominantChance,
            double cursedChance
        ) {
            this.displayName = displayName;
            this.acceptedItemIds = List.copyOf(acceptedItemIds);
            this.itemAmount = itemAmount;
            this.defaultCostSoles = defaultCostSoles;
            this.pureChance = pureChance;
            this.hybridChance = hybridChance;
            this.dominantChance = dominantChance;
            this.cursedChance = cursedChance;
        }

        public String displayName() { return displayName; }
        public List<String> acceptedItemIds() { return acceptedItemIds; }
        public int itemAmount() { return itemAmount; }
        public double defaultCostSoles() { return defaultCostSoles; }
        public double pureChance() { return pureChance; }
        public double hybridChance() { return hybridChance; }
        public double dominantChance() { return dominantChance; }
        public double cursedChance() { return cursedChance; }

        public boolean acceptsItemId(String itemId) {
            if (itemAmount <= 0 || acceptedItemIds.isEmpty()) return true;
            if (itemId == null) return false;
            return acceptedItemIds.contains(itemId.trim().toLowerCase(Locale.ROOT));
        }

        public static Optional<Cross> fromKey(String raw) {
            if (raw == null || raw.isBlank()) return Optional.empty();
            String norm = raw.trim().toUpperCase(Locale.ROOT);
            for (Cross c : values()) {
                if (c.name().equals(norm)) return Optional.of(c);
            }
            return Optional.empty();
        }
    }
}
