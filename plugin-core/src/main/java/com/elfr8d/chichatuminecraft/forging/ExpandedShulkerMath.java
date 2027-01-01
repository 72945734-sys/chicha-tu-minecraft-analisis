package com.elfr8d.chichatuminecraft.forging;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Matemática pura de paginación, capacidad, anti-anidación y serialización dispersa
 * para las Shulkers Expandidas de Herrería (T1=36, T2=54, T3=81).
 * Cero dependencias de Bukkit/RegistryAccess (100% testeable en JUnit 5).
 */
public final class ExpandedShulkerMath {

    public static final String SHULKER_T1_ID = "ctm:expanded_shulker_t1";
    public static final String SHULKER_T2_ID = "ctm:expanded_shulker_t2";
    public static final String SHULKER_T3_ID = "ctm:expanded_shulker_t3";

    public static final int CAPACITY_T1 = 36;
    public static final int CAPACITY_T2 = 54;
    public static final int CAPACITY_T3 = 81;

    public static final int T3_PAGE0_SLOTS = 45;
    public static final int T3_PAGE1_SLOTS = 36;

    public static final long BREAK_DEDUPE_WINDOW_MS = 500L;

    public record BlockPosKey(String world, int x, int y, int z) {}

    private ExpandedShulkerMath() {}

    public static boolean isDuplicateBreak(Long lastBreakMs, long nowMs) {
        return lastBreakMs != null && (nowMs - lastBreakMs) >= 0L && (nowMs - lastBreakMs) < BREAK_DEDUPE_WINDOW_MS;
    }

    public static int tierForCustomId(String customId) {
        if (customId == null || customId.isBlank()) return 0;
        return switch (customId.trim().toLowerCase(Locale.ROOT)) {
            case SHULKER_T1_ID -> 1;
            case SHULKER_T2_ID -> 2;
            case SHULKER_T3_ID -> 3;
            default -> 0;
        };
    }

    public static String customIdForTier(int tier) {
        return switch (tier) {
            case 1 -> SHULKER_T1_ID;
            case 2 -> SHULKER_T2_ID;
            case 3 -> SHULKER_T3_ID;
            default -> null;
        };
    }

    public static boolean isShulkerBlockId(String blockId) {
        return isExpandedShulkerId(blockId);
    }

    public static boolean shouldDropOnBreak(boolean creativeMode, int itemCount) {
        return !creativeMode || itemCount > 0;
    }

    public static boolean isExpandedShulkerId(String customId) {
        return tierForCustomId(customId) > 0;
    }

    public static int capacityForTier(int tier) {
        return switch (tier) {
            case 1 -> CAPACITY_T1;
            case 2 -> CAPACITY_T2;
            case 3 -> CAPACITY_T3;
            default -> throw new IllegalArgumentException("Invalid expanded shulker tier: " + tier);
        };
    }

    public static int guiSizeForTier(int tier) {
        return tier == 1 ? 36 : 54;
    }

    public static int pageCountForTier(int tier) {
        return tier == 3 ? 2 : 1;
    }

    public static boolean isPaginatedTier(int tier) {
        return tier == 3;
    }

    public static int editableSlotsOnPage(int tier, int page) {
        return switch (tier) {
            case 1 -> 36;
            case 2 -> 54;
            case 3 -> (page == 0) ? T3_PAGE0_SLOTS : T3_PAGE1_SLOTS;
            default -> 0;
        };
    }

    /**
     * Convierte {@code (tier, page, guiSlot)} al índice global {@code [0, capacity)}.
     * Devuelve {@code -1} si el slot pertenece a la barra de navegación o bloqueo de T3.
     */
    public static int toGlobalSlotIndex(int tier, int page, int guiSlot) {
        if (guiSlot < 0) return -1;
        return switch (tier) {
            case 1 -> guiSlot < 36 ? guiSlot : -1;
            case 2 -> guiSlot < 54 ? guiSlot : -1;
            case 3 -> {
                if (page == 0) {
                    yield guiSlot < T3_PAGE0_SLOTS ? guiSlot : -1;
                } else if (page == 1) {
                    yield guiSlot < T3_PAGE1_SLOTS ? (T3_PAGE0_SLOTS + guiSlot) : -1;
                } else {
                    yield -1;
                }
            }
            default -> -1;
        };
    }

    /**
     * Bloquea meter cualquier Shulker vanilla o Shulker Expandida dentro de una Shulker Expandida.
     */
    public static boolean isDisallowedNestedItem(String materialName, String customId) {
        if (isExpandedShulkerId(customId)) {
            return true;
        }
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        String upper = materialName.trim().toUpperCase(Locale.ROOT);
        return upper.contains("SHULKER_BOX");
    }

    public static List<String> createEmptySlots(int capacity) {
        List<String> list = new ArrayList<>(capacity);
        for (int i = 0; i < capacity; i++) {
            list.add("");
        }
        return list;
    }

    public static int countOccupiedSlots(List<String> slots) {
        if (slots == null || slots.isEmpty()) return 0;
        int count = 0;
        for (String b64 : slots) {
            if (b64 != null && !b64.isBlank()) count++;
        }
        return count;
    }

    /**
     * Codificación dispersa {@code idx|base64} por línea únicamente para slots ocupados.
     */
    public static String encodeContents(List<String> slots, int capacity) {
        if (slots == null || slots.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(capacity, slots.size());
        for (int i = 0; i < limit; i++) {
            String val = slots.get(i);
            if (val == null || val.isBlank()) continue;
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(i).append('|').append(val.trim().replace("\n", "").replace("|", ""));
        }
        return sb.toString();
    }

    public static List<String> decodeContents(String raw, int capacity) {
        List<String> out = createEmptySlots(capacity);
        if (raw == null || raw.isBlank()) {
            return out;
        }
        for (String line : raw.split("\n")) {
            if (line.isBlank()) continue;
            int sep = line.indexOf('|');
            if (sep <= 0 || sep + 1 >= line.length()) continue;
            try {
                int idx = Integer.parseInt(line.substring(0, sep).trim());
                if (idx >= 0 && idx < capacity) {
                    out.set(idx, line.substring(sep + 1).trim());
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }
}
