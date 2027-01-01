package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Esquema PDC estable, formateo dinámico de títulos y bloque de lore idempotente
 * para semillas y cogollos de Genética Botánica.
 * Sigue el mismo patrón puro + Bukkit que {@code ForgeMetadata}.
 */
public final class BotanyMetadata {

    public static final NamespacedKey KEY_WEED_POSITIVES = new NamespacedKey("ctm", "weed_positives");
    public static final NamespacedKey KEY_WEED_NEGATIVES = new NamespacedKey("ctm", "weed_negatives");
    public static final NamespacedKey KEY_WEED_EDITS = new NamespacedKey("ctm", "weed_edits");
    public static final NamespacedKey KEY_WEED_GENERATION = new NamespacedKey("ctm", "weed_generation");
    public static final NamespacedKey KEY_WEED_TINT_RGB = new NamespacedKey("ctm", "weed_tint_rgb");
    public static final NamespacedKey KEY_WEED_VISUAL_TIER = new NamespacedKey("ctm", "weed_visual_tier");
    public static final NamespacedKey KEY_WEED_BREEDER_UUID = new NamespacedKey("ctm", "weed_breeder_uuid");
    public static final NamespacedKey KEY_WEED_BREEDER_NAME = new NamespacedKey("ctm", "weed_breeder_name");
    public static final NamespacedKey KEY_JOINT_PUFFS = new NamespacedKey("ctm", "joint_puffs");
    public static final NamespacedKey KEY_JOINT_MAX_PUFFS = new NamespacedKey("ctm", "joint_max_puffs");
    public static final NamespacedKey KEY_WATERING_CHARGES = new NamespacedKey("ctm", "watering_charges");
    public static final NamespacedKey KEY_WATERING_MAX_CHARGES = new NamespacedKey("ctm", "watering_max_charges");

    public static final String LORE_HEADER_PLAIN = "━━━ Genética Botánica ━━━";
    public static final String LORE_FOOTER_PLAIN = "━━━━━━━━━━━━━━━";
    public static final String LORE_HEADER_MM = "<!i><#475569>━━━ <#4ADE80>Genética Botánica <#475569>━━━";
    public static final String LORE_FOOTER_MM = "<!i><#475569>━━━━━━━━━━━━━━━";

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern MINI_TAGS = Pattern.compile("<[^>]+>");

    public enum BotanyItemKind {
        SEED,
        FRESH_BUD,
        DRIED_BUD;

        public boolean isAnyBud() {
            return this == FRESH_BUD || this == DRIED_BUD;
        }
    }

    private BotanyMetadata() {}

    // ==================== HELPERS PUROS (TESTEABLES EN JUNIT 5) ====================

    public static String formatTitlePlain(BotanyGenome genome, boolean isBud) {
        return formatTitlePlain(genome, isBud ? BotanyItemKind.FRESH_BUD : BotanyItemKind.SEED);
    }

    public static String formatTitlePlain(BotanyGenome genome, BotanyItemKind kind) {
        BotanyItemKind effective = kind != null ? kind : BotanyItemKind.SEED;
        if (genome == null) {
            return switch (effective) {
                case FRESH_BUD -> "Cogollo";
                case DRIED_BUD -> "Cogollo Seco";
                case SEED -> "Semilla Silvestre";
            };
        }
        BotanyVisualTier tier = BotanyGeneticsMath.computeVisualTier(genome);
        String noun = switch (effective) {
            case FRESH_BUD -> "Cogollo";
            case DRIED_BUD -> "Cogollo Seco";
            case SEED -> (genome.isWild() && tier != BotanyVisualTier.WITHERED ? "Semilla Silvestre" : "Semilla");
        };
        return switch (tier) {
            case WITHERED -> noun + (effective == BotanyItemKind.DRIED_BUD ? " Marchito" : " Marchita");
            case COMMON -> noun + " Común";
            case SELECTA -> noun + " Selecta";
            case PREMIUM -> "✦ " + noun + " Premium";
            case PURE_RELIC -> "★ " + noun + " Reliquia Pura ★";
        };
    }

    public static String formatTitleMm(BotanyGenome genome, boolean isBud) {
        return formatTitleMm(genome, isBud ? BotanyItemKind.FRESH_BUD : BotanyItemKind.SEED);
    }

    public static String formatTitleMm(BotanyGenome genome, BotanyItemKind kind) {
        BotanyItemKind effective = kind != null ? kind : BotanyItemKind.SEED;
        if (genome == null) {
            return switch (effective) {
                case FRESH_BUD -> "<!i><#86EFAC>Cogollo";
                case DRIED_BUD -> "<!i><#D97706>Cogollo Seco";
                case SEED -> "<!i><#86EFAC>Semilla Silvestre";
            };
        }
        BotanyVisualTier tier = BotanyGeneticsMath.computeVisualTier(genome);
        String noun = switch (effective) {
            case FRESH_BUD -> "Cogollo";
            case DRIED_BUD -> "Cogollo Seco";
            case SEED -> (genome.isWild() && tier != BotanyVisualTier.WITHERED ? "Semilla Silvestre" : "Semilla");
        };
        String tintTag = "<" + BotanyColorPalette.toHex(genome.tintRgb()) + ">";
        return switch (tier) {
            case WITHERED -> "<!i><#94A3B8>" + noun + (effective == BotanyItemKind.DRIED_BUD ? " Marchito" : " Marchita");
            case COMMON -> effective == BotanyItemKind.DRIED_BUD
                ? "<!i><#D97706>" + noun + " Común"
                : "<!i><#86EFAC>" + noun + " Común";
            case SELECTA -> "<!i>" + tintTag + noun + " Selecta";
            case PREMIUM -> "<!i>" + tintTag + "<bold>✦ " + noun + " Premium</bold>";
            case PURE_RELIC -> "<!i><#FACC15><bold>★ " + noun + " Reliquia Pura ★</bold>";
        };
    }

    public static List<String> buildLoreBlockMm(BotanyGenome genome, boolean isBud) {
        return buildLoreBlockMm(genome, isBud ? BotanyItemKind.FRESH_BUD : BotanyItemKind.SEED);
    }

    public static List<String> buildLoreBlockMm(BotanyGenome genome, BotanyItemKind kind) {
        BotanyItemKind effective = kind != null ? kind : BotanyItemKind.SEED;
        boolean isBud = effective.isAnyBud();
        if (genome == null) {
            return List.of(LORE_HEADER_MM, "<!i><#94A3B8>Sin datos genéticos", LORE_FOOTER_MM);
        }
        BotanyVisualTier tier = BotanyGeneticsMath.computeVisualTier(genome);
        String tintHex = BotanyColorPalette.toHex(genome.tintRgb());

        List<String> lines = new ArrayList<>();
        lines.add(LORE_HEADER_MM);
        lines.add("<!i><#94A3B8>Calidad: " + tier.colorTag() + tier.displayName()
            + " <#64748B>· <" + tintHex + ">● " + tintHex);
        if (isBud) {
            lines.add("<!i><#94A3B8>Cepa: <#CBD5E1>Gen " + genome.generation());
            if (effective == BotanyItemKind.DRIED_BUD) {
                lines.add("<!i><#D97706>Estado: <#4ADE80>Secado · Listo para liar en Porro (con Papel)");
            } else {
                lines.add("<!i><#94A3B8>Estado: <#FACC15>Fresco · Ponlo arriba en Soporte de Pociones para secar");
            }
        } else {
            lines.add("<!i><#94A3B8>Cepa: <#CBD5E1>Gen " + genome.generation()
                + " <#64748B>· <#94A3B8>Cirugías: <#FACC15>" + genome.edits() + "/" + BotanyGenome.MAX_EDITS);
        }

        if (genome.positives().isEmpty()) {
            lines.add("<!i><#4ADE80>Viaje: <#64748B>Ninguno (Marchita)");
        } else {
            lines.add("<!i><#4ADE80>Viaje (Efectos positivos):");
            for (Map.Entry<BotanyEffect, Integer> entry : genome.positives().entrySet()) {
                BotanyEffect eff = entry.getKey();
                lines.add("<!i>  <#4ADE80>▸ " + eff.displayName() + " " + BotanyEffect.romanLevel(entry.getValue())
                    + " <#64748B>(" + eff.tier().label() + ")");
            }
        }

        if (genome.negatives().isEmpty()) {
            lines.add("<!i><#F87171>Bajón: <#4ADE80>Ninguno (Cepa Pura)");
        } else {
            lines.add("<!i><#F87171>Bajón (Al expirar):");
            for (Map.Entry<BotanyEffect, Integer> entry : genome.negatives().entrySet()) {
                BotanyEffect eff = entry.getKey();
                lines.add("<!i>  <#F87171>▸ " + eff.displayName() + " " + BotanyEffect.romanLevel(entry.getValue())
                    + " <#64748B>(" + eff.tier().label() + ")");
            }
        }

        if (isBud) {
            if (genome.isSigned()) {
                String name = genome.breederName().isBlank() ? "Desconocido" : genome.breederName();
                lines.add("<!i><#94A3B8>Cosechado por: <#F8FAFC>" + name + " <#4ADE80>(Libre para /mercado)");
            } else {
                lines.add("<!i><#94A3B8>Cosecha Silvestre <#4ADE80>(Libre para /mercado)");
            }
        } else {
            if (genome.isSigned()) {
                String name = genome.breederName().isBlank() ? "Desconocido" : genome.breederName();
                lines.add("<!i><#94A3B8>Cultivador: <#FACC15>" + name + " <#64748B>(Propiedad exclusiva)");
            } else {
                lines.add("<!i><#94A3B8>Propiedad: <#4ADE80>Silvestre libre");
            }
        }

        lines.add(LORE_FOOTER_MM);
        return List.copyOf(lines);
    }

    /**
     * Reemplazo idempotente de lore en lista de strings MiniMessage (testeable sin Bukkit).
     */
    public static List<String> replaceBotanyLoreLines(List<String> existingLinesMm, BotanyGenome genome, boolean isBud) {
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
        cleaned.addAll(buildLoreBlockMm(genome, isBud));
        return List.copyOf(cleaned);
    }

    public static List<Component> replaceBotanyLoreComponents(List<Component> existingLore, BotanyGenome genome, boolean isBud) {
        return replaceBotanyLoreComponents(existingLore, genome, isBud ? BotanyItemKind.FRESH_BUD : BotanyItemKind.SEED);
    }

    public static List<Component> replaceBotanyLoreComponents(List<Component> existingLore, BotanyGenome genome, BotanyItemKind kind) {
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
        for (String mmLine : buildLoreBlockMm(genome, kind)) {
            cleaned.add(TextUtil.mm(mmLine));
        }
        return cleaned;
    }

    private static String stripTags(String raw) {
        if (raw == null) return "";
        return MINI_TAGS.matcher(raw).replaceAll("");
    }

    public static String jointStageKey(int remainingPuffs, int maxPuffs) {
        int safeMax = Math.max(1, maxPuffs);
        int safeRem = Math.max(0, Math.min(safeMax, remainingPuffs));
        if (safeRem >= safeMax) return "full";
        if (safeRem <= 1) return "stub";
        return "half";
    }

    public static int nextJointPuffsAfterConsume(int currentPuffs) {
        return Math.max(0, currentPuffs - 1);
    }

    public static String renderJointPuffsBar(int remainingPuffs, int maxPuffs) {
        int safeMax = Math.max(1, maxPuffs);
        int safeRem = Math.max(0, Math.min(safeMax, remainingPuffs));
        return "<#4ADE80>" + "●".repeat(safeRem) + "<#475569>" + "○".repeat(safeMax - safeRem)
            + " <#CBD5E1>(" + safeRem + "/" + safeMax + ")";
    }

    public static String formatJointTitlePlain(BotanyGenome genome, int remainingPuffs, int maxPuffs) {
        int safeMax = Math.max(1, maxPuffs);
        int safeRem = Math.max(0, Math.min(safeMax, remainingPuffs));
        if (genome == null) {
            return "Porro Botánico (" + safeRem + "/" + safeMax + ")";
        }
        BotanyVisualTier tier = BotanyGeneticsMath.computeVisualTier(genome);
        String base = switch (tier) {
            case WITHERED -> "Porro Marchito";
            case COMMON -> "Porro Común";
            case SELECTA -> "Porro Selecto";
            case PREMIUM -> "✦ Porro Premium";
            case PURE_RELIC -> "★ Porro Reliquia Pura ★";
        };
        return base + " (" + safeRem + "/" + safeMax + ")";
    }

    public static String formatJointTitleMm(BotanyGenome genome, int remainingPuffs, int maxPuffs) {
        int safeMax = Math.max(1, maxPuffs);
        int safeRem = Math.max(0, Math.min(safeMax, remainingPuffs));
        String suffix = " <#94A3B8>(" + safeRem + "/" + safeMax + ")";
        if (genome == null) {
            return "<!i><#86EFAC>Porro Botánico" + suffix;
        }
        BotanyVisualTier tier = BotanyGeneticsMath.computeVisualTier(genome);
        String tintTag = "<" + BotanyColorPalette.toHex(genome.tintRgb()) + ">";
        return switch (tier) {
            case WITHERED -> "<!i><#94A3B8>Porro Marchito" + suffix;
            case COMMON -> "<!i><#86EFAC>Porro Común" + suffix;
            case SELECTA -> "<!i>" + tintTag + "Porro Selecto" + suffix;
            case PREMIUM -> "<!i>" + tintTag + "<bold>✦ Porro Premium</bold>" + suffix;
            case PURE_RELIC -> "<!i><#FACC15><bold>★ Porro Reliquia Pura ★</bold>" + suffix;
        };
    }

    public static List<String> buildJointLoreBlockMm(BotanyGenome genome, int remainingPuffs, int maxPuffs) {
        List<String> base = new ArrayList<>(buildLoreBlockMm(genome, true));
        int insertAt = Math.max(1, base.size() - 1);
        base.add(insertAt, "<!i><#94A3B8>Caladas restantes: " + renderJointPuffsBar(remainingPuffs, maxPuffs));
        base.add(insertAt + 1, "<!i><#38BDF8>▸ Mantén Clic Der. para fumar (1 toma por calada)");
        return List.copyOf(base);
    }

    public static List<Component> replaceJointLoreComponents(
        List<Component> existingLore, BotanyGenome genome, int remainingPuffs, int maxPuffs
    ) {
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
        for (String mmLine : buildJointLoreBlockMm(genome, remainingPuffs, maxPuffs)) {
            cleaned.add(TextUtil.mm(mmLine));
        }
        return cleaned;
    }

    public static int getJointPuffs(ItemStack item, int fallback) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return fallback;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return fallback;
        Integer stored = meta.getPersistentDataContainer().get(KEY_JOINT_PUFFS, PersistentDataType.INTEGER);
        return stored != null ? stored : fallback;
    }

    public static int getJointMaxPuffs(ItemStack item, int fallback) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return fallback;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return fallback;
        Integer stored = meta.getPersistentDataContainer().get(KEY_JOINT_MAX_PUFFS, PersistentDataType.INTEGER);
        return stored != null && stored > 0 ? stored : fallback;
    }

    /**
     * Escribe metadatos genéticos + estado de caladas (3 -> 2 -> 1) + CustomModelData
     * ("full" | "half" | "stub") para el Cigarro / Porro Botánico (ctm:weed_joint).
     */
    public static void applyJointMetadata(ItemStack item, BotanyGenome genome, int remainingPuffs, int maxPuffs) {
        if (item == null || item.getType().isAir() || genome == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        int safeMax = Math.max(1, maxPuffs);
        int safeRem = Math.max(1, Math.min(safeMax, remainingPuffs));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        BotanyVisualTier visualTier = BotanyGeneticsMath.computeVisualTier(genome);
        int rgb = genome.tintRgb() & 0xFFFFFF;
        String stageKey = jointStageKey(safeRem, safeMax);

        pdc.set(KEY_WEED_POSITIVES, PersistentDataType.STRING, BotanyGenome.encodeEffects(genome.positives()));
        pdc.set(KEY_WEED_NEGATIVES, PersistentDataType.STRING, BotanyGenome.encodeEffects(genome.negatives()));
        pdc.set(KEY_WEED_EDITS, PersistentDataType.INTEGER, genome.edits());
        pdc.set(KEY_WEED_GENERATION, PersistentDataType.INTEGER, genome.generation());
        pdc.set(KEY_WEED_TINT_RGB, PersistentDataType.INTEGER, rgb);
        pdc.set(KEY_WEED_VISUAL_TIER, PersistentDataType.STRING, visualTier.modelKey());
        pdc.set(KEY_WEED_BREEDER_UUID, PersistentDataType.STRING, genome.breederUuid() != null ? genome.breederUuid() : "");
        pdc.set(KEY_WEED_BREEDER_NAME, PersistentDataType.STRING, genome.breederName());
        pdc.set(KEY_JOINT_PUFFS, PersistentDataType.INTEGER, safeRem);
        pdc.set(KEY_JOINT_MAX_PUFFS, PersistentDataType.INTEGER, safeMax);

        meta.displayName(TextUtil.mm(formatJointTitleMm(genome, safeRem, safeMax)));
        meta.lore(replaceJointLoreComponents(meta.lore(), genome, safeRem, safeMax));
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(visualTier.hasGlint());

        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(stageKey, visualTier.modelKey()));
        cmd.setColors(List.of(Color.fromRGB(rgb)));
        meta.setCustomModelDataComponent(cmd);

        item.setItemMeta(meta);
    }

    // ==================== LECTORES PDC ====================

    public static boolean hasBotanyMetadata(ItemStack item) {
        return readGenome(item).isPresent();
    }

    public static Optional<BotanyGenome> readGenome(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null ? readGenome(meta.getPersistentDataContainer()) : Optional.empty();
    }

    public static Optional<BotanyGenome> readGenome(PersistentDataContainer pdc) {
        if (pdc == null) {
            return Optional.empty();
        }
        if (!pdc.has(KEY_WEED_POSITIVES, PersistentDataType.STRING)
            && !pdc.has(KEY_WEED_NEGATIVES, PersistentDataType.STRING)
            && !pdc.has(KEY_WEED_GENERATION, PersistentDataType.INTEGER)) {
            return Optional.empty();
        }
        String posRaw = pdc.get(KEY_WEED_POSITIVES, PersistentDataType.STRING);
        String negRaw = pdc.get(KEY_WEED_NEGATIVES, PersistentDataType.STRING);
        Integer edits = pdc.get(KEY_WEED_EDITS, PersistentDataType.INTEGER);
        Integer generation = pdc.get(KEY_WEED_GENERATION, PersistentDataType.INTEGER);
        Integer tintRgb = pdc.get(KEY_WEED_TINT_RGB, PersistentDataType.INTEGER);
        String breederUuid = pdc.get(KEY_WEED_BREEDER_UUID, PersistentDataType.STRING);
        String breederName = pdc.get(KEY_WEED_BREEDER_NAME, PersistentDataType.STRING);

        return Optional.of(new BotanyGenome(
            BotanyGenome.decodeEffects(posRaw, true),
            BotanyGenome.decodeEffects(negRaw, false),
            edits != null ? edits : 0,
            generation != null ? generation : 1,
            tintRgb != null ? tintRgb : BotanyColorPalette.MINT_GREEN,
            breederUuid,
            breederName
        ));
    }

    public static Optional<BotanyVisualTier> getVisualTier(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return Optional.empty();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String stored = pdc.get(KEY_WEED_VISUAL_TIER, PersistentDataType.STRING);
        Optional<BotanyVisualTier> parsed = BotanyVisualTier.fromModelKey(stored);
        if (parsed.isPresent()) {
            return parsed;
        }
        return readGenome(pdc).map(BotanyGeneticsMath::computeVisualTier);
    }

    // ==================== ESCRITOR PDC + TÍTULO + LORE + CMD ====================

    /**
     * Escribe las claves PDC, título dinámico, lore idempotente, stack máximo 1,
     * glint en PREMIUM/PURE_RELIC y CustomModelDataComponent (strings + colors sin dyed_color).
     */
    public static void applyMetadata(ItemStack item, BotanyGenome genome, boolean isBud) {
        applyMetadata(item, genome, isBud ? BotanyItemKind.FRESH_BUD : BotanyItemKind.SEED);
    }

    public static void applyMetadata(ItemStack item, BotanyGenome genome, BotanyItemKind kind) {
        if (item == null || item.getType().isAir() || genome == null) {
            return;
        }
        BotanyItemKind effective = kind != null ? kind : BotanyItemKind.SEED;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        BotanyVisualTier visualTier = BotanyGeneticsMath.computeVisualTier(genome);
        int rgb = genome.tintRgb() & 0xFFFFFF;

        pdc.set(KEY_WEED_POSITIVES, PersistentDataType.STRING, BotanyGenome.encodeEffects(genome.positives()));
        pdc.set(KEY_WEED_NEGATIVES, PersistentDataType.STRING, BotanyGenome.encodeEffects(genome.negatives()));
        pdc.set(KEY_WEED_EDITS, PersistentDataType.INTEGER, genome.edits());
        pdc.set(KEY_WEED_GENERATION, PersistentDataType.INTEGER, genome.generation());
        pdc.set(KEY_WEED_TINT_RGB, PersistentDataType.INTEGER, rgb);
        pdc.set(KEY_WEED_VISUAL_TIER, PersistentDataType.STRING, visualTier.modelKey());
        pdc.set(KEY_WEED_BREEDER_UUID, PersistentDataType.STRING, genome.breederUuid() != null ? genome.breederUuid() : "");
        pdc.set(KEY_WEED_BREEDER_NAME, PersistentDataType.STRING, genome.breederName());

        meta.displayName(TextUtil.mm(formatTitleMm(genome, effective)));
        meta.lore(replaceBotanyLoreComponents(meta.lore(), genome, effective));
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(visualTier.hasGlint());

        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(visualTier.modelKey()));
        cmd.setColors(List.of(Color.fromRGB(rgb)));
        meta.setCustomModelDataComponent(cmd);

        item.setItemMeta(meta);
    }

    // ==================== REGADERA BOTÁNICA (ctm:watering_can) ====================

    public static String wateringCanModelKey(int charges) {
        return charges > 0 ? "filled" : "empty";
    }

    public static String renderWateringCanBar(int charges, int maxCharges) {
        int safeMax = Math.max(1, maxCharges);
        int safeCharges = Math.max(0, Math.min(safeMax, charges));
        return "<#38BDF8>" + "●".repeat(safeCharges) + "<#475569>" + "○".repeat(safeMax - safeCharges)
            + " <#CBD5E1>(" + safeCharges + "/" + safeMax + ")";
    }

    public static String formatWateringCanTitleMm(int charges, int maxCharges) {
        int safeMax = Math.max(1, maxCharges);
        int safeCharges = Math.max(0, Math.min(safeMax, charges));
        String color = safeCharges > 0 ? "<#38BDF8>" : "<#94A3B8>";
        return "<!i>" + color + "Regadera Botánica <#CBD5E1>(" + safeCharges + "/" + safeMax + ")";
    }

    public static int getWateringCanCharges(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return 0;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;
        Integer stored = meta.getPersistentDataContainer().get(KEY_WATERING_CHARGES, PersistentDataType.INTEGER);
        return stored != null ? Math.max(0, stored) : 0;
    }

    public static int getWateringCanMaxCharges(ItemStack item, int defaultMax) {
        int fallback = Math.max(1, defaultMax);
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return fallback;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return fallback;
        Integer stored = meta.getPersistentDataContainer().get(KEY_WATERING_MAX_CHARGES, PersistentDataType.INTEGER);
        return stored != null && stored > 0 ? stored : fallback;
    }

    public static void applyWateringCanMetadata(ItemStack item, int charges, int maxCharges) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        int safeMax = Math.max(1, maxCharges);
        int safeCharges = Math.max(0, Math.min(safeMax, charges));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_WATERING_CHARGES, PersistentDataType.INTEGER, safeCharges);
        pdc.set(KEY_WATERING_MAX_CHARGES, PersistentDataType.INTEGER, safeMax);

        meta.displayName(TextUtil.mm(formatWateringCanTitleMm(safeCharges, safeMax)));
        meta.lore(List.of(
            TextUtil.mm("<!i><#94A3B8>Agua: " + renderWateringCanBar(safeCharges, safeMax)),
            TextUtil.mm("<!i><#CBD5E1>▸ Clic der. en agua o caldero para llenar."),
            TextUtil.mm("<!i><#4ADE80>▸ Clic der. en planta etapa 2 para florecer al instante.")
        ));
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(safeCharges > 0);

        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(wateringCanModelKey(safeCharges)));
        meta.setCustomModelDataComponent(cmd);

        item.setItemMeta(meta);
    }
}
