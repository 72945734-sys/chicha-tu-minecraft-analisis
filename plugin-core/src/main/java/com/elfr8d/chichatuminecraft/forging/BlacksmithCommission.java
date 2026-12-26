package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.roulette.RouletteLogic;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure immutable model for a Daily Blacksmith Commission (Encargo Diario de Herrero).
 * Ordered daily from highest payout (slot 0 — Maestro) to lowest payout (slot 4 — Básico).
 */
public record BlacksmithCommission(
    int slotIndex,
    String commissionId,
    String dayKey,
    DifficultyTier difficulty,
    String itemId,
    String itemDisplayName,
    String fallbackMaterialName,
    boolean customItem,
    EquipmentKind equipmentKind,
    Map<String, Integer> requiredEnchantments,
    ForgeEffect requiredForgeEffect,
    int requiredForgeEffectMinTier,
    double fullRewardSoles,
    double forgeXpReward,
    boolean specialRoll
) {

    public enum DifficultyTier {
        MAESTRO(1, "Maestro", "<#FACC15>"),
        EXPERTO(2, "Experto", "<#C084FC>"),
        DIFICIL(3, "Difícil", "<#38BDF8>"),
        INTERMEDIO(4, "Intermedio", "<#4ADE80>"),
        BASICO(5, "Básico", "<#CBD5E1>");

        private final int rank;
        private final String displayName;
        private final String colorTag;

        DifficultyTier(int rank, String displayName, String colorTag) {
            this.rank = rank;
            this.displayName = displayName;
            this.colorTag = colorTag;
        }

        public int rank() { return rank; }
        public String displayName() { return displayName; }
        public String colorTag() { return colorTag; }

        public static DifficultyTier forSortedIndex(int idx) {
            return switch (idx) {
                case 0 -> MAESTRO;
                case 1 -> EXPERTO;
                case 2 -> DIFICIL;
                case 3 -> INTERMEDIO;
                default -> BASICO;
            };
        }
    }

    public enum EquipmentKind {
        PICKAXE(ForgeCategory.TOOL),
        AXE(ForgeCategory.TOOL),
        SHOVEL(ForgeCategory.TOOL),
        HOE(ForgeCategory.TOOL),
        SWORD(ForgeCategory.WEAPON),
        CUSTOM_WEAPON(ForgeCategory.WEAPON),
        HELMET(ForgeCategory.ARMOR),
        CHESTPLATE(ForgeCategory.ARMOR),
        LEGGINGS(ForgeCategory.ARMOR),
        BOOTS(ForgeCategory.ARMOR);

        private final ForgeCategory forgeCategory;

        EquipmentKind(ForgeCategory forgeCategory) {
            this.forgeCategory = forgeCategory;
        }

        public ForgeCategory forgeCategory() {
            return forgeCategory;
        }
    }

    public BlacksmithCommission {
        Map<String, Integer> copy = new LinkedHashMap<>();
        if (requiredEnchantments != null) {
            for (Map.Entry<String, Integer> entry : requiredEnchantments.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null && entry.getValue() > 0) {
                    copy.put(normalizeEnchantKey(entry.getKey()), entry.getValue());
                }
            }
        }
        requiredEnchantments = Collections.unmodifiableMap(copy);
        if (requiredForgeEffect == null) {
            requiredForgeEffectMinTier = 0;
        } else {
            requiredForgeEffectMinTier = Math.max(1, Math.min(3, requiredForgeEffectMinTier));
        }
        fullRewardSoles = Math.max(0.0, fullRewardSoles);
        forgeXpReward = Math.max(0.0, forgeXpReward);
    }

    public boolean requiresForgeEffect() {
        return requiredForgeEffect != null && requiredForgeEffectMinTier > 0;
    }

    /**
     * Proportional reward based on remaining item durability ratio [0.0, 1.0].
     * 100% durability = 100% reward; 50% durability = 50% reward.
     */
    public double payoutForDurabilityRatio(double durabilityRatio) {
        if (!Double.isFinite(durabilityRatio) || durabilityRatio <= 0.0) {
            return 0.0;
        }
        double clamped = Math.max(0.0, Math.min(1.0, durabilityRatio));
        return Math.round(fullRewardSoles * clamped * 100.0) / 100.0;
    }

    public BlacksmithCommission withAssignedSlot(int newSlotIndex, DifficultyTier assignedTier) {
        String id = dayKey + "#" + newSlotIndex + ":" + itemId;
        return new BlacksmithCommission(
            newSlotIndex,
            id,
            dayKey,
            assignedTier != null ? assignedTier : DifficultyTier.forSortedIndex(newSlotIndex),
            itemId,
            itemDisplayName,
            fallbackMaterialName,
            customItem,
            equipmentKind,
            requiredEnchantments,
            requiredForgeEffect,
            requiredForgeEffectMinTier,
            fullRewardSoles,
            forgeXpReward,
            specialRoll
        );
    }

    public static String normalizeEnchantKey(String raw) {
        return RouletteLogic.normalizeEnchantKey(raw);
    }

    public static String formatEnchantLabel(String enchantKey, int level) {
        String norm = normalizeEnchantKey(enchantKey);
        String name = spanishEnchantName(norm);
        if (level <= 1 && isSingleLevelEnchant(norm)) {
            return name;
        }
        return name + " " + RouletteLogic.formatRomanLevel(level);
    }

    public static boolean isSingleLevelEnchant(String normKey) {
        return switch (normKey) {
            case "silk_touch", "mending", "aqua_affinity", "infinity", "flame", "multishot", "channeling" -> true;
            default -> false;
        };
    }

    public static String spanishEnchantName(String rawKey) {
        String key = normalizeEnchantKey(rawKey);
        return switch (key) {
            case "sharpness" -> "Filo";
            case "smite" -> "Castigo";
            case "bane_of_arthropods" -> "Perdición de los Artrópodos";
            case "knockback" -> "Empuje";
            case "fire_aspect" -> "Aspecto Ígneo";
            case "looting" -> "Botín";
            case "sweeping_edge" -> "Filo Arrasador";
            case "protection" -> "Protección";
            case "fire_protection" -> "Protección contra el Fuego";
            case "blast_protection" -> "Protección contra Explosiones";
            case "projectile_protection" -> "Protección contra Proyectiles";
            case "feather_falling" -> "Caída de Pluma";
            case "respiration" -> "Respiración";
            case "aqua_affinity" -> "Afinidad Acuática";
            case "thorns" -> "Espinas";
            case "depth_strider" -> "Agilidad Acuática";
            case "frost_walker" -> "Paso Helado";
            case "soul_speed" -> "Velocidad de Alma";
            case "swift_sneak" -> "Sigilo Veloz";
            case "efficiency" -> "Eficiencia";
            case "unbreaking" -> "Irrompibilidad";
            case "fortune" -> "Fortuna";
            case "silk_touch" -> "Toque de Seda";
            case "mending" -> "Reparación";
            default -> {
                String clean = key.replace('_', ' ').trim();
                if (clean.isEmpty()) yield "Encantamiento";
                yield Character.toUpperCase(clean.charAt(0)) + clean.substring(1).toLowerCase(Locale.ROOT);
            }
        };
    }

    public static String formatForgeEffectRequirement(ForgeEffect effect, int minTier) {
        if (effect == null || minTier <= 0) return "";
        String rarityHint = switch (minTier) {
            case 1 -> "Raro+";
            case 2 -> "Épico+";
            default -> "Único";
        };
        return effect.displayName() + " " + ForgeEffect.romanTier(minTier) + "+ (" + rarityHint + ")";
    }
}
