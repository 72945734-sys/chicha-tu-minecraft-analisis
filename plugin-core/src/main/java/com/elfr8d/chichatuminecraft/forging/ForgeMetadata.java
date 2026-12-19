package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Stable PDC schema, dynamic title formatting, and idempotent lore block builder
 * for forged RPG equipment (Block 5B).
 *
 * Exposes pure read getters (getRarity, getEffect, getEffectTier) consumed directly by Block 5C.
 */
public final class ForgeMetadata {

    public static final NamespacedKey KEY_FORGE_RARITY = new NamespacedKey("ctm", "forge_rarity");
    public static final NamespacedKey KEY_FORGE_EFFECT = new NamespacedKey("ctm", "forge_effect");
    public static final NamespacedKey KEY_FORGE_EFFECT_TIER = new NamespacedKey("ctm", "forge_effect_tier");
    public static final NamespacedKey KEY_FORGE_BASE_NAME = new NamespacedKey("ctm", "forge_base_name");

    public static final String LORE_HEADER_PLAIN = "━━━ Forja RPG ━━━";
    public static final String LORE_FOOTER_PLAIN = "━━━━━━━━━━━━━━━";
    public static final String LORE_HEADER_MM = "<!i><#475569>━━━ <#FACC15>Forja RPG <#475569>━━━";
    public static final String LORE_FOOTER_MM = "<!i><#475569>━━━━━━━━━━━━━━━";

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern MINI_TAGS = Pattern.compile("<[^>]+>");
    private static final Pattern TRAILING_EFFECT_BRACKET = Pattern.compile("\\s*\\[[^\\]]+\\]\\s*$");

    private ForgeMetadata() {}

    // ==================== PURE HELPERS (JUNIT 5 TESTABLE) ====================

    /**
     * Maps ForgeRarity to effect tier:
     * COMUN = 0 (no special effect), RARO = 1, EPICO = 2, UNICO = 3.
     */
    public static int effectTierForRarity(ForgeRarity rarity) {
        if (rarity == null) {
            return 0;
        }
        return switch (rarity) {
            case COMUN -> 0;
            case RARO -> 1;
            case EPICO -> 2;
            case UNICO -> 3;
        };
    }

    public static Optional<ForgeRarity> parseRarity(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        for (ForgeRarity r : ForgeRarity.values()) {
            if (r.name().equals(norm)) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    /**
     * Cleans any MiniMessage tags and trailing [Effect] suffix so reforging
     * always derives a clean base name without stacking brackets.
     */
    public static String cleanBaseName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "Pieza Forjada";
        }
        String stripped = MINI_TAGS.matcher(rawName).replaceAll("").trim();
        stripped = TRAILING_EFFECT_BRACKET.matcher(stripped).replaceAll("").trim();
        return stripped.isEmpty() ? "Pieza Forjada" : stripped;
    }

    /**
     * Builds the dynamic plain-text title, e.g.:
     * - COMUN: "Espada de Osmio"
     * - RARO/EPICO/UNICO with effect: "Espada de Osmio [Matagigantes]"
     */
    public static String formatDynamicTitlePlain(String baseName, ForgeRarity rarity, ForgeEffect effect) {
        String clean = cleanBaseName(baseName);
        ForgeRarity effectiveRarity = rarity != null ? rarity : ForgeRarity.COMUN;
        int tier = effectTierForRarity(effectiveRarity);
        if (tier <= 0 || effect == null) {
            return clean;
        }
        return clean + " [" + effect.displayName() + "]";
    }

    /**
     * Builds the MiniMessage dynamic title. UNICO uses golden bold formatting.
     */
    public static String formatDynamicTitleMm(String baseName, ForgeRarity rarity, ForgeEffect effect) {
        String clean = cleanBaseName(baseName);
        ForgeRarity effectiveRarity = rarity != null ? rarity : ForgeRarity.COMUN;
        int tier = effectTierForRarity(effectiveRarity);
        if (tier <= 0 || effect == null) {
            return "<!i>" + effectiveRarity.colorTag() + clean;
        }
        if (effectiveRarity == ForgeRarity.UNICO) {
            return "<!i><#FACC15><bold>" + clean + " [" + effect.displayName() + "]</bold>";
        }
        return "<!i>" + effectiveRarity.colorTag() + clean
            + " <#94A3B8>[" + effectiveRarity.colorTag() + effect.displayName() + "<#94A3B8>]";
    }

    /**
     * Builds the clean MiniMessage lore block for the forged rarity/effect.
     */
    public static List<String> buildForgeLoreBlockMm(ForgeRarity rarity, ForgeEffect effect) {
        ForgeRarity effectiveRarity = rarity != null ? rarity : ForgeRarity.COMUN;
        int tier = effectTierForRarity(effectiveRarity);
        ForgeEffect activeEffect = (tier > 0) ? effect : null;

        List<String> lines = new ArrayList<>(5);
        lines.add(LORE_HEADER_MM);
        if (effectiveRarity == ForgeRarity.COMUN) {
            lines.add("<!i><#94A3B8>Rareza: <#CBD5E1>Común <#64748B>(Stats base limpios)");
            lines.add("<!i><#94A3B8>Efecto: <#64748B>Ninguno");
        } else {
            String rarityLabel = effectiveRarity == ForgeRarity.UNICO
                ? "<#FACC15><bold>" + effectiveRarity.displayName() + "</bold>"
                : effectiveRarity.colorTag() + effectiveRarity.displayName();
            lines.add("<!i><#94A3B8>Rareza: " + rarityLabel);
            if (activeEffect != null) {
                lines.add("<!i><#94A3B8>Efecto: " + effectiveRarity.colorTag()
                    + activeEffect.displayName() + " " + ForgeEffect.romanTier(tier)
                    + " <#64748B>(Nv. " + tier + ")");
                lines.add("<!i><#CBD5E1>▸ " + activeEffect.description());
            } else {
                lines.add("<!i><#94A3B8>Efecto: <#64748B>Ninguno");
            }
        }
        lines.add(LORE_FOOTER_MM);
        return List.copyOf(lines);
    }

    /**
     * Pure string-list version of idempotent forge lore replacement (for JUnit 5 tests).
     * Strips any existing Forja RPG block (identified via header/footer markers) and appends the new one.
     */
    public static List<String> replaceForgeLoreLines(List<String> existingLinesMm, ForgeRarity rarity, ForgeEffect effect) {
        List<String> cleaned = new ArrayList<>();
        if (existingLinesMm != null) {
            boolean insideBlock = false;
            for (String line : existingLinesMm) {
                String plain = stripTags(line).trim();
                if (LORE_HEADER_PLAIN.equals(plain)) {
                    insideBlock = true;
                    continue;
                }
                if (insideBlock) {
                    if (LORE_FOOTER_PLAIN.equals(plain)) {
                        insideBlock = false;
                    }
                    continue;
                }
                cleaned.add(line);
            }
        }
        cleaned.addAll(buildForgeLoreBlockMm(rarity, effect));
        return List.copyOf(cleaned);
    }

    /**
     * Adventure Component version of idempotent forge lore replacement.
     * Preserves all non-forge CraftEngine/custom lore lines untouched and replaces only the Forge block.
     */
    public static List<Component> replaceForgeLoreComponents(List<Component> existingLore, ForgeRarity rarity, ForgeEffect effect) {
        List<Component> cleaned = new ArrayList<>();
        if (existingLore != null) {
            boolean insideBlock = false;
            for (Component line : existingLore) {
                String plain = line != null ? PLAIN.serialize(line).trim() : "";
                if (LORE_HEADER_PLAIN.equals(plain)) {
                    insideBlock = true;
                    continue;
                }
                if (insideBlock) {
                    if (LORE_FOOTER_PLAIN.equals(plain)) {
                        insideBlock = false;
                    }
                    continue;
                }
                cleaned.add(line);
            }
        }
        for (String mmLine : buildForgeLoreBlockMm(rarity, effect)) {
            cleaned.add(TextUtil.mm(mmLine));
        }
        return cleaned;
    }

    private static String stripTags(String raw) {
        if (raw == null) return "";
        return MINI_TAGS.matcher(raw).replaceAll("");
    }

    // ==================== PDC READERS (BLOCK 5C PUBLIC API) ====================

    public static Optional<ForgeRarity> getRarity(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null ? getRarity(meta.getPersistentDataContainer()) : Optional.empty();
    }

    public static Optional<ForgeRarity> getRarity(PersistentDataContainer pdc) {
        if (pdc == null) return Optional.empty();
        return parseRarity(pdc.get(KEY_FORGE_RARITY, PersistentDataType.STRING));
    }

    public static Optional<ForgeEffect> getEffect(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null ? getEffect(meta.getPersistentDataContainer()) : Optional.empty();
    }

    public static Optional<ForgeEffect> getEffect(PersistentDataContainer pdc) {
        if (pdc == null) return Optional.empty();
        if (getEffectTier(pdc) <= 0) {
            return Optional.empty();
        }
        return ForgeEffect.fromKey(pdc.get(KEY_FORGE_EFFECT, PersistentDataType.STRING));
    }

    public static int getEffectTier(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return 0;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null ? getEffectTier(meta.getPersistentDataContainer()) : 0;
    }

    public static int getEffectTier(PersistentDataContainer pdc) {
        if (pdc == null) return 0;
        Integer stored = pdc.get(KEY_FORGE_EFFECT_TIER, PersistentDataType.INTEGER);
        if (stored != null) {
            return Math.max(0, Math.min(3, stored));
        }
        return getRarity(pdc).map(ForgeMetadata::effectTierForRarity).orElse(0);
    }

    public static Optional<String> getBaseName(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null ? getBaseName(meta.getPersistentDataContainer()) : Optional.empty();
    }

    public static Optional<String> getBaseName(PersistentDataContainer pdc) {
        if (pdc == null) return Optional.empty();
        String base = pdc.get(KEY_FORGE_BASE_NAME, PersistentDataType.STRING);
        return (base == null || base.isBlank()) ? Optional.empty() : Optional.of(base);
    }

    public static boolean isForgedItem(ItemStack item) {
        return getRarity(item).isPresent();
    }

    // ==================== PDC + TITLE + LORE WRITER ====================

    /**
     * Writes forge PDC keys, dynamic display name, and idempotent lore block onto the given ItemStack.
     * Safe to call repeatedly on reforge without duplicating lore or stacking effect brackets.
     */
    public static void applyForgeMetadata(ItemStack item, String fallbackBaseName, ForgeRarity rarity, ForgeEffect effect) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        ForgeRarity effectiveRarity = rarity != null ? rarity : ForgeRarity.COMUN;
        int tier = effectTierForRarity(effectiveRarity);
        ForgeEffect effectiveEffect = (tier > 0) ? effect : null;

        String existingBase = pdc.get(KEY_FORGE_BASE_NAME, PersistentDataType.STRING);
        String resolvedBase;
        if (existingBase != null && !existingBase.isBlank()) {
            resolvedBase = cleanBaseName(existingBase);
        } else if (fallbackBaseName != null && !fallbackBaseName.isBlank()) {
            resolvedBase = cleanBaseName(fallbackBaseName);
        } else if (meta.hasDisplayName() && meta.displayName() != null) {
            resolvedBase = cleanBaseName(PLAIN.serialize(meta.displayName()));
        } else if (meta.hasItemName()) {
            resolvedBase = cleanBaseName(PLAIN.serialize(meta.itemName()));
        } else {
            resolvedBase = "Pieza Forjada";
        }

        pdc.set(KEY_FORGE_RARITY, PersistentDataType.STRING, effectiveRarity.name());
        pdc.set(KEY_FORGE_EFFECT_TIER, PersistentDataType.INTEGER, tier);
        pdc.set(KEY_FORGE_BASE_NAME, PersistentDataType.STRING, resolvedBase);
        if (effectiveEffect != null) {
            pdc.set(KEY_FORGE_EFFECT, PersistentDataType.STRING, effectiveEffect.name());
        } else {
            pdc.remove(KEY_FORGE_EFFECT);
        }

        meta.displayName(TextUtil.mm(formatDynamicTitleMm(resolvedBase, effectiveRarity, effectiveEffect)));
        meta.lore(replaceForgeLoreComponents(meta.lore(), effectiveRarity, effectiveEffect));
        item.setItemMeta(meta);
    }
}
