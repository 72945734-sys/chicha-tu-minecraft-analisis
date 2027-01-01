package com.elfr8d.chichatuminecraft.sorcery.runtime;

import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryClassicSpells;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryElement;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryMath;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryRecipeCatalog;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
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

/**
 * Lectura/escritura PDC y construcción de ítems rúnicos, pergaminos (abiertos/sellados)
 * y ranuras de hechizos en varitas/báculos (SPEC_SORCERY §8.1).
 */
public final class SorceryMetadata {

    public static final NamespacedKey KEY_RUNE_ID = new NamespacedKey("ctm", "rune_id");
    public static final NamespacedKey KEY_RUNE_TIER = new NamespacedKey("ctm", "rune_tier");
    public static final NamespacedKey KEY_RUNE_PARAM1 = new NamespacedKey("ctm", "rune_param1");
    public static final NamespacedKey KEY_RUNE_PARAM2 = new NamespacedKey("ctm", "rune_param2");

    public static final NamespacedKey KEY_SCROLL_PROGRAM = new NamespacedKey("ctm", "scroll_program");
    public static final NamespacedKey KEY_SCROLL_MODE = new NamespacedKey("ctm", "scroll_mode");
    public static final NamespacedKey KEY_SCROLL_SEALED = new NamespacedKey("ctm", "scroll_sealed");
    public static final NamespacedKey KEY_SCROLL_CHARGES = new NamespacedKey("ctm", "scroll_charges");
    public static final NamespacedKey KEY_SCROLL_MAX_CHARGES = new NamespacedKey("ctm", "scroll_max_charges");
    public static final NamespacedKey KEY_SCROLL_AUTHOR = new NamespacedKey("ctm", "scroll_author");
    public static final NamespacedKey KEY_SCROLL_HASH = new NamespacedKey("ctm", "scroll_hash");
    public static final NamespacedKey KEY_SCROLL_TITLE = new NamespacedKey("ctm", "scroll_title");
    public static final NamespacedKey KEY_SCROLL_COPY = new NamespacedKey("ctm", "scroll_is_copy");

    public static final NamespacedKey KEY_STAFF_UID = new NamespacedKey("ctm", "wand_uid");
    public static final NamespacedKey KEY_STAFF_TIER = new NamespacedKey("ctm", "staff_tier");
    public static final NamespacedKey KEY_STAFF_ACTIVE_SLOT = new NamespacedKey("ctm", "staff_active_slot");
    public static final NamespacedKey KEY_STAFF_SLOTS_DATA = new NamespacedKey("ctm", "staff_slots_json");
    public static final NamespacedKey KEY_STAFF_ESSENCES_DATA = new NamespacedKey("ctm", "staff_essences_json");

    public static final NamespacedKey KEY_ESSENCE_TIER = new NamespacedKey("ctm", "essence_tier");
    public static final NamespacedKey KEY_IMBUE_ELEMENT = new NamespacedKey("ctm", "imbue_element");
    public static final NamespacedKey KEY_IMBUE_ELEMENT_TIER = new NamespacedKey("ctm", "imbue_element_tier");
    public static final NamespacedKey KEY_IMBUE_MANA_SEAL_TIER = new NamespacedKey("ctm", "imbue_mana_seal_tier");
    public static final NamespacedKey KEY_IMBUE_TRIGGER_DATA = new NamespacedKey("ctm", "imbue_trigger_json");
    public static final NamespacedKey KEY_IMBUE_TRIGGER_SEALED = new NamespacedKey("ctm", "imbue_trigger_sealed");
    public static final NamespacedKey KEY_IMBUE_TRIGGER_COPY = new NamespacedKey("ctm", "imbue_trigger_copy");

    public static final String IMBUE_LORE_HEADER_PLAIN = "━━━ Imbuición Arcana ━━━";
    public static final String IMBUE_LORE_FOOTER_PLAIN = "━━━━━━━━━━━━━━━";
    private static final String IMBUE_LORE_HEADER_MM = "<!i><#475569>━━━ <#C084FC>Imbuición Arcana <#475569>━━━";
    private static final String IMBUE_LORE_FOOTER_MM = "<!i><#475569>━━━━━━━━━━━━━━━";

    private static final String SLOT_SEP = "\n~\n";

    private SorceryMetadata() {}

    // ==================== RUNAS ====================

    public static ItemStack buildRuneItem(RuneInstruction instr) {
        ItemStack stack = ItemUtil.buildItem(instr.type().craftEngineId(), 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_RUNE_ID, PersistentDataType.STRING, instr.type().name());
        pdc.set(KEY_RUNE_TIER, PersistentDataType.INTEGER, instr.tier());
        pdc.set(KEY_RUNE_PARAM1, PersistentDataType.STRING, instr.param1());
        pdc.set(KEY_RUNE_PARAM2, PersistentDataType.STRING, instr.param2());

        int tierColor = switch (instr.tier()) {
            case 2 -> 0x38BDF8;
            case 3 -> 0xC084FC;
            case 4 -> 0xFACC15;
            case 5 -> 0xFB7185;
            default -> instr.type().circleRgb();
        };
        try {
            CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
            cmd.setColors(List.of(Color.fromRGB(tierColor & 0xFFFFFF)));
            meta.setCustomModelDataComponent(cmd);
        } catch (Throwable ignored) {
        }

        String tierHex = switch (instr.tier()) {
            case 2 -> "#38BDF8";
            case 3 -> "#C084FC";
            case 4 -> "#FACC15";
            case 5 -> "#FB7185";
            default -> instr.type().categoryHex();
        };
        meta.displayName(TextUtil.mm("<!i><" + tierHex + ">Runa " + instr.type().displayName() + " " + instr.tierRoman()));
        if (instr.tier() >= 3) {
            meta.setEnchantmentGlintOverride(true);
        }
        List<Component> lore = new ArrayList<>();
        lore.add(TextUtil.mm("<!i><#94A3B8>Categoría: <" + instr.type().categoryHex() + ">" + instr.type().category().displayName()
            + " <#475569>· <#CBD5E1>Tier " + instr.tierRoman()));
        lore.add(TextUtil.mm("<!i><#38BDF8>Maná base: <#F8FAFC>" + String.format("%.1f",
            SorceryMath.computeStepManaCost(instr.type().baseMana(), instr.tier(), 0.0))
            + " <#475569>· <#94A3B8>Ops: <#F8FAFC>" + instr.type().ops()));
        if (instr.type().basePveDamage() > 0.0) {
            double dmg = SorceryMath.computePveDamage(instr.type().basePveDamage(), instr.tier(), 0.0, 0.0, 0.0, 0, 0.0);
            lore.add(TextUtil.mm("<!i><#F87171>Daño PvE base: <#F8FAFC>" + String.format("%.1f", dmg)));
        }
        if (!instr.param1().isEmpty()) {
            lore.add(TextUtil.mm("<!i><#CBD5E1>Param 1: <#FACC15>" + instr.param1()
                + (instr.param2().isEmpty() ? "" : " <#475569>· <#CBD5E1>Param 2: <#FACC15>" + instr.param2())));
        }
        lore.add(TextUtil.mm("<!i><#64748B>Coloca en la Mesa de Tejido Rúnico."));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    public static RuneInstruction readRune(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String rawId = pdc.get(KEY_RUNE_ID, PersistentDataType.STRING);
        RuneType type = rawId != null ? RuneType.fromName(rawId) : RuneType.fromCraftEngineId(ItemUtil.getCustomId(item));
        if (type == null) return null;
        int tier = pdc.getOrDefault(KEY_RUNE_TIER, PersistentDataType.INTEGER, 1);
        String p1 = pdc.getOrDefault(KEY_RUNE_PARAM1, PersistentDataType.STRING, type.defaultParam1());
        String p2 = pdc.getOrDefault(KEY_RUNE_PARAM2, PersistentDataType.STRING, type.defaultParam2());
        return new RuneInstruction(type, tier, p1, p2);
    }

    // ==================== PERGAMINOS ====================

    public static ItemStack buildCompiledScroll(
        SpellProgram program,
        boolean sealed,
        String authorName,
        String customTitle,
        int charges
    ) {
        return buildCompiledScroll(program, sealed, authorName, customTitle, charges, false);
    }

    public static ItemStack buildCompiledScroll(
        SpellProgram program,
        boolean sealed,
        String authorName,
        String customTitle,
        int charges,
        boolean isCopy
    ) {
        ItemStack stack = ItemUtil.buildItem(SorceryRecipeCatalog.SPELL_SCROLL, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;

        int safeCharges = Math.max(1, Math.min(20, charges));
        String title = (customTitle == null || customTitle.isBlank())
            ? ("Pergamino Arcano T" + program.maxTier())
            : customTitle.trim();

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_SCROLL_PROGRAM, PersistentDataType.STRING, program.serialize());
        pdc.set(KEY_SCROLL_MODE, PersistentDataType.STRING, program.mode().name());
        pdc.set(KEY_SCROLL_SEALED, PersistentDataType.BYTE, (byte) (sealed ? 1 : 0));
        pdc.set(KEY_SCROLL_COPY, PersistentDataType.BYTE, (byte) (isCopy ? 1 : 0));
        pdc.set(KEY_SCROLL_CHARGES, PersistentDataType.INTEGER, safeCharges);
        pdc.set(KEY_SCROLL_MAX_CHARGES, PersistentDataType.INTEGER, safeCharges);
        pdc.set(KEY_SCROLL_AUTHOR, PersistentDataType.STRING, authorName == null ? "Desconocido" : authorName);
        pdc.set(KEY_SCROLL_HASH, PersistentDataType.STRING, program.programHash());
        pdc.set(KEY_SCROLL_TITLE, PersistentDataType.STRING, title);

        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(true);
        meta.displayName(TextUtil.mm("<!i>" + (sealed ? "<#E879F9>🔒 " : "<#38BDF8>📜 ") + title));

        List<Component> lore = new ArrayList<>();
        lore.add(TextUtil.mm("<!i><#475569>━━━ <#C084FC>Pergamino Rúnico <#475569>━━━"));
        lore.add(TextUtil.mm("<!i><#CBD5E1>Tier: <#FACC15>T" + program.maxTier()
            + " <#475569>· <#CBD5E1>Cargas: <#4ADE80>" + safeCharges + "/" + safeCharges));
        lore.add(TextUtil.mm("<!i><#CBD5E1>Maná est.: <#38BDF8>" + String.format("%.1f", program.estimatedMana())
            + " <#475569>· <#CBD5E1>CD: <#F8FAFC>" + String.format("%.1fs", program.estimatedCooldownMs() / 1000.0)));
        lore.add(TextUtil.mm("<!i><#CBD5E1>Autor: <#F8FAFC>" + (authorName == null ? "Desconocido" : authorName)));
        if (isCopy) {
            lore.add(TextUtil.mm("<!i><#FACC15>📋 Copia Arcana (runas no extraíbles)"));
        }
        if (sealed) {
            lore.add(TextUtil.mm("<!i><#E879F9>🔒 Código sellado (ofuscado)"));
        } else {
            lore.add(TextUtil.mm("<!i><#94A3B8>Código fuente:"));
            int shown = Math.min(8, program.pseudocodeLines().size());
            for (int i = 0; i < shown; i++) {
                lore.add(TextUtil.mm("<!i><#CBD5E1>  " + program.pseudocodeLines().get(i)));
            }
            if (program.pseudocodeLines().size() > shown) {
                lore.add(TextUtil.mm("<!i><#64748B>  ... (+" + (program.pseudocodeLines().size() - shown) + " líneas)"));
            }
        }
        lore.add(TextUtil.mm("<!i><#475569>━━━━━━━━━━━━━━━"));
        lore.add(TextUtil.mm("<!i><#38BDF8>▸ Clic derecho para lanzar"));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    public static boolean isCompiledScroll(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(KEY_SCROLL_PROGRAM, PersistentDataType.STRING);
    }

    public static boolean isSealedScroll(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().getOrDefault(KEY_SCROLL_SEALED, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public static boolean isCopiedScroll(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().getOrDefault(KEY_SCROLL_COPY, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public static void markScrollAsCopy(ItemStack item) {
        if (!isCompiledScroll(item)) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean alreadyCopy = pdc.getOrDefault(KEY_SCROLL_COPY, PersistentDataType.BYTE, (byte) 0) == 1;
        pdc.set(KEY_SCROLL_COPY, PersistentDataType.BYTE, (byte) 1);
        if (!alreadyCopy && meta.lore() != null) {
            List<Component> lore = new ArrayList<>(meta.lore());
            boolean hasLine = lore.stream()
                .anyMatch(c -> PlainTextComponentSerializer.plainText().serialize(c).contains("Copia Arcana"));
            if (!hasLine) {
                int idx = Math.min(lore.size(), 4);
                lore.add(idx, TextUtil.mm("<!i><#FACC15>📋 Copia Arcana (runas no extraíbles)"));
                meta.lore(lore);
            }
        }
        item.setItemMeta(meta);
    }

    public static int getScrollMaxCharges(ItemStack item) {
        if (!isCompiledScroll(item)) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_SCROLL_MAX_CHARGES, PersistentDataType.INTEGER, 0);
    }

    public static String readScrollAuthor(ItemStack item) {
        if (!isCompiledScroll(item)) return "Desconocido";
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_SCROLL_AUTHOR, PersistentDataType.STRING, "Desconocido");
    }

    public static String getOrCreateStaffUid(ItemStack staff) {
        if (staff == null) return "default";
        ItemMeta meta = staff.getItemMeta();
        if (meta == null) return "default";
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String uid = pdc.get(KEY_STAFF_UID, PersistentDataType.STRING);
        if (uid == null || uid.isBlank()) {
            uid = java.util.UUID.randomUUID().toString().substring(0, 12);
            pdc.set(KEY_STAFF_UID, PersistentDataType.STRING, uid);
            staff.setItemMeta(meta);
        }
        return uid;
    }

    public static SpellProgram readScrollProgram(ItemStack item) {
        if (!isCompiledScroll(item)) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(KEY_SCROLL_PROGRAM, PersistentDataType.STRING);
        return SpellProgram.deserialize(raw, SorceryCompiler.CompileLimits.unlimitedForDeserialization());
    }

    public static int getScrollCharges(ItemStack item) {
        if (!isCompiledScroll(item)) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_SCROLL_CHARGES, PersistentDataType.INTEGER, 0);
    }

    public static int decrementScrollCharge(ItemStack item) {
        if (!isCompiledScroll(item)) return 0;
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        int cur = pdc.getOrDefault(KEY_SCROLL_CHARGES, PersistentDataType.INTEGER, 0);
        int max = pdc.getOrDefault(KEY_SCROLL_MAX_CHARGES, PersistentDataType.INTEGER, Math.max(1, cur));
        int next = Math.max(0, cur - 1);
        pdc.set(KEY_SCROLL_CHARGES, PersistentDataType.INTEGER, next);
        if (meta.lore() != null) {
            List<Component> lore = new ArrayList<>(meta.lore());
            for (int i = 0; i < lore.size(); i++) {
                String plain = PlainTextComponentSerializer.plainText().serialize(lore.get(i));
                if (plain.contains("Cargas:")) {
                    String tier = plain.contains("Tier:") ? plain.substring(plain.indexOf("Tier:") + 5, plain.indexOf("·")).trim() : "T1";
                    lore.set(i, TextUtil.mm("<!i><#CBD5E1>Tier: <#FACC15>" + tier
                        + " <#475569>· <#CBD5E1>Cargas: <#4ADE80>" + next + "/" + max));
                    break;
                }
            }
            meta.lore(lore);
        }
        item.setItemMeta(meta);
        return next;
    }

    // ==================== VARITAS / BÁCULOS ====================

    public static boolean hasAnyStaffSpell(ItemStack staff, SorceryMath.StaffSpec spec) {
        if (staff == null || spec == null) return false;
        for (SpellProgram sp : readStaffSlots(staff, spec)) {
            if (sp != null) return true;
        }
        return false;
    }

    public static List<SpellProgram> readStaffSlots(ItemStack staff, SorceryMath.StaffSpec spec) {
        int maxSaved = spec != null ? spec.savedSpells() : 1;
        List<SpellProgram> out = new ArrayList<>(maxSaved);
        for (int i = 0; i < maxSaved; i++) {
            out.add(null);
        }
        if (staff == null || !staff.hasItemMeta()) {
            return out;
        }
        String raw = staff.getItemMeta().getPersistentDataContainer().get(KEY_STAFF_SLOTS_DATA, PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) {
            return out;
        }
        String[] entries = raw.split(SLOT_SEP, -1);
        SorceryCompiler.CompileLimits lim = SorceryCompiler.CompileLimits.unlimitedForDeserialization();
        for (int i = 0; i < Math.min(maxSaved, entries.length); i++) {
            if (!entries[i].isBlank()) {
                out.set(i, SpellProgram.deserialize(entries[i], lim));
            }
        }
        return out;
    }

    public static void writeStaffSlot(ItemStack staff, int slotIdx, SpellProgram program, SorceryMath.StaffSpec spec) {
        if (staff == null || spec == null) return;
        List<SpellProgram> slots = readStaffSlots(staff, spec);
        int idx = Math.max(0, Math.min(slots.size() - 1, slotIdx));
        slots.set(idx, program);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < slots.size(); i++) {
            if (i > 0) sb.append(SLOT_SEP);
            SpellProgram sp = slots.get(i);
            if (sp != null) sb.append(sp.serialize());
        }

        ItemMeta meta = staff.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_STAFF_TIER, PersistentDataType.INTEGER, spec.tier());
        pdc.set(KEY_STAFF_SLOTS_DATA, PersistentDataType.STRING, sb.toString());
        if (!pdc.has(KEY_STAFF_ACTIVE_SLOT, PersistentDataType.INTEGER)) {
            pdc.set(KEY_STAFF_ACTIVE_SLOT, PersistentDataType.INTEGER, 0);
        }
        staff.setItemMeta(meta);
        refreshStaffLore(staff, spec);
    }

    public static int getActiveStaffSlot(ItemStack staff, SorceryMath.StaffSpec spec) {
        if (staff == null || !staff.hasItemMeta() || spec == null) return 0;
        int idx = staff.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_STAFF_ACTIVE_SLOT, PersistentDataType.INTEGER, 0);
        return Math.max(0, Math.min(spec.savedSpells() - 1, idx));
    }

    public static int setActiveStaffSlot(ItemStack staff, int slotIdx, SorceryMath.StaffSpec spec) {
        if (staff == null || spec == null) return 0;
        int clamped = Math.max(0, Math.min(spec.savedSpells() - 1, slotIdx));
        ItemMeta meta = staff.getItemMeta();
        if (meta == null) return 0;
        meta.getPersistentDataContainer().set(KEY_STAFF_ACTIVE_SLOT, PersistentDataType.INTEGER, clamped);
        staff.setItemMeta(meta);
        refreshStaffLore(staff, spec);
        return clamped;
    }

    public static void refreshStaffLore(ItemStack staff, SorceryMath.StaffSpec spec) {
        if (staff == null || spec == null) return;
        ItemMeta meta = staff.getItemMeta();
        if (meta == null) return;
        List<SpellProgram> slots = readStaffSlots(staff, spec);
        int active = getActiveStaffSlot(staff, spec);
        List<Component> lore = new ArrayList<>();
        lore.add(TextUtil.mm("<!i><#475569>━━━ <#C084FC>Hardware Arcano T" + spec.tier() + " <#475569>━━━"));
        lore.add(TextUtil.mm("<!i><#CBD5E1>Slots: <#F8FAFC>" + spec.maxSlots()
            + " <#475569>· <#CBD5E1>Ops: <#F8FAFC>" + spec.opsLimit()
            + " <#475569>· <#CBD5E1>Mem: <#FACC15>" + spec.maxRegisters()));
        lore.add(TextUtil.mm("<!i><#38BDF8>Maná +<#F8FAFC>" + (int) spec.bonusMana()
            + " <#475569>· <#38BDF8>Regen +<#F8FAFC>" + String.format("%.1f/s", spec.bonusRegenPerSec())
            + (spec.costReduction() > 0 ? " <#475569>· <#4ADE80>-" + (int) (spec.costReduction() * 100) + "% costo" : "")));
        if (spec.allowsLoop()) {
            lore.add(TextUtil.mm("<!i><#E879F9>∞ Compatible con Modo Bucle"));
        }
        lore.add(TextUtil.mm("<!i><#94A3B8>Hechizos (" + spec.savedSpells() + "):"));
        for (int i = 0; i < slots.size(); i++) {
            SpellProgram sp = slots.get(i);
            String prefix = (i == active) ? "<#FACC15>▸ " : "<#64748B>  ";
            if (sp == null) {
                lore.add(TextUtil.mm("<!i>" + prefix + "#" + (i + 1) + " <italic>Vacío</italic>"));
            } else {
                String tag = sp.mode() == SpellMode.LOOP ? " <#E879F9>[∞]" : "";
                lore.add(TextUtil.mm("<!i>" + prefix + "#" + (i + 1) + " <#F8FAFC>T" + sp.maxTier()
                    + " · " + sp.instructions().size() + " runas (" + String.format("%.0fM", sp.estimatedMana()) + ")" + tag));
            }
        }
        lore.add(TextUtil.mm("<!i><#475569>━━━━━━━━━━━━━━━"));
        lore.add(TextUtil.mm("<!i><#38BDF8>Clic Der.: Lanzar <#475569>· <#38BDF8>F: Rotar hechizo"));
        lore.add(TextUtil.mm("<!i><#38BDF8>Shift+Clic Der.: Selector / Mesa"));
        meta.lore(lore);
        staff.setItemMeta(meta);
    }

    public static String readScrollTitle(ItemStack item) {
        if (!isCompiledScroll(item)) return "Hechizo";
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_SCROLL_TITLE, PersistentDataType.STRING, "Hechizo");
    }

    // ==================== MIGRACIÓN LEGACY (COBALT & AMARU) ====================

    public static boolean ensureClassicStaffMigrated(ItemStack staff) {
        if (staff == null || staff.getType().isAir()) return false;
        String id = ItemUtil.getCustomId(staff);
        SorceryMath.StaffSpec spec = SorceryMath.getStaffSpec(id);
        if (spec == null) return false;
        SpellProgram classic = SorceryClassicSpells.defaultForStaff(id);
        if (classic == null) return false;
        if (staff.hasItemMeta() && staff.getItemMeta().getPersistentDataContainer().has(KEY_STAFF_SLOTS_DATA, PersistentDataType.STRING)) {
            return false;
        }
        writeStaffSlot(staff, 0, classic, spec);
        setActiveStaffSlot(staff, 0, spec);
        return true;
    }

    // ==================== ESENCIAS ELEMENTALES Y SELLO DE MANÁ ====================

    public static ItemStack buildEssenceItem(SorceryElement element, int tier) {
        int t = SorceryMath.clampTier(tier);
        ItemStack stack = ItemUtil.buildItem(element.essenceItemId(), 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.getPersistentDataContainer().set(KEY_ESSENCE_TIER, PersistentDataType.INTEGER, t);
        if (t >= 3) meta.setEnchantmentGlintOverride(true);
        meta.displayName(TextUtil.mm("<!i><" + element.hexColor() + ">Esencia de " + element.displayName() + " " + roman(t)));
        meta.lore(List.of(
            TextUtil.mm("<!i><#CBD5E1>En Báculo: <" + element.hexColor() + ">+" + (int) Math.round(SorceryElement.staffDamageBonus(t) * 100)
                + "% daño · -" + (int) Math.round(SorceryElement.staffCostReduction(t) * 100) + "% maná"),
            TextUtil.mm("<!i><#CBD5E1>En Arma: <#F97316>+" + String.format("%.1f", SorceryElement.weaponFlatPveBonus(t)) + " PvE"),
            TextUtil.mm("<!i><#CBD5E1>En Armadura: <#4ADE80>+" + (int) Math.round(SorceryElement.armorResistanceRatio(t) * 100) + "% resistencia"),
            TextUtil.mm("<!i><#38BDF8>▸ Usa /hechizo imbuir (equipo en mano, esencia en offhand)")
        ));
        stack.setItemMeta(meta);
        return stack;
    }

    public static int readEssenceTier(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return 0;
        if (SorceryElement.fromEssenceId(ItemUtil.getCustomId(item)) == null) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_ESSENCE_TIER, PersistentDataType.INTEGER, 1);
    }

    public static ItemStack buildManaSealItem(int tier) {
        int t = SorceryMath.clampTier(tier);
        ItemStack stack = ItemUtil.buildItem(SorceryRecipeCatalog.MANA_SEAL, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.getPersistentDataContainer().set(KEY_ESSENCE_TIER, PersistentDataType.INTEGER, t);
        if (t >= 3) meta.setEnchantmentGlintOverride(true);
        meta.displayName(TextUtil.mm("<!i><#38BDF8>Sello de Maná " + roman(t)));
        meta.lore(List.of(
            TextUtil.mm("<!i><#CBD5E1>En Armadura: <#38BDF8>+" + (int) SorceryElement.manaSealMaxBonus(t)
                + " Maná máx. · +" + String.format("%.1f/s", SorceryElement.manaSealRegenBonus(t)) + " regen"),
            TextUtil.mm("<!i><#38BDF8>▸ Usa /hechizo imbuir (armadura en mano, sello en offhand)")
        ));
        stack.setItemMeta(meta);
        return stack;
    }

    public static int readManaSealItemTier(ItemStack item) {
        if (item == null || !SorceryRecipeCatalog.MANA_SEAL.equals(ItemUtil.getCustomId(item)) || !item.hasItemMeta()) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_ESSENCE_TIER, PersistentDataType.INTEGER, 1);
    }

    // ==================== ENGARCE EN BÁCULOS ====================

    public record SocketedEssence(SorceryElement element, int tier) {}

    public static List<SocketedEssence> readStaffEssences(ItemStack staff) {
        List<SocketedEssence> out = new ArrayList<>();
        if (staff == null || !staff.hasItemMeta()) return out;
        String raw = staff.getItemMeta().getPersistentDataContainer().get(KEY_STAFF_ESSENCES_DATA, PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) return out;
        for (String tok : raw.split(";")) {
            String[] p = tok.split(":");
            if (p.length != 2) continue;
            SorceryElement el = SorceryElement.fromName(p[0]);
            if (el == null) continue;
            try {
                out.add(new SocketedEssence(el, SorceryMath.clampTier(Integer.parseInt(p[1]))));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static boolean socketStaffEssence(ItemStack staff, SorceryElement element, int tier, SorceryMath.StaffSpec spec) {
        if (staff == null || element == null || spec == null || spec.essenceSlots() <= 0) return false;
        List<SocketedEssence> cur = new ArrayList<>(readStaffEssences(staff));
        int t = SorceryMath.clampTier(tier);
        boolean replaced = false;
        for (int i = 0; i < cur.size(); i++) {
            if (cur.get(i).element() == element) {
                cur.set(i, new SocketedEssence(element, t));
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            if (cur.size() >= spec.essenceSlots()) return false;
            cur.add(new SocketedEssence(element, t));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cur.size(); i++) {
            if (i > 0) sb.append(';');
            sb.append(cur.get(i).element().name()).append(':').append(cur.get(i).tier());
        }
        ItemMeta meta = staff.getItemMeta();
        if (meta == null) return false;
        meta.getPersistentDataContainer().set(KEY_STAFF_ESSENCES_DATA, PersistentDataType.STRING, sb.toString());
        staff.setItemMeta(meta);
        refreshStaffLore(staff, spec);
        refreshImbueLore(staff);
        return true;
    }

    // ==================== IMBUICIÓN DE ARMAS / ARMADURAS (COEXISTE CON ForgeMetadata) ====================

    public static void applyElementImbue(ItemStack equipment, SorceryElement element, int tier) {
        if (equipment == null || element == null) return;
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_IMBUE_ELEMENT, PersistentDataType.STRING, element.name());
        pdc.set(KEY_IMBUE_ELEMENT_TIER, PersistentDataType.INTEGER, SorceryMath.clampTier(tier));
        equipment.setItemMeta(meta);
        refreshImbueLore(equipment);
    }

    public static void applyManaSealImbue(ItemStack armor, int tier) {
        if (armor == null) return;
        ItemMeta meta = armor.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(KEY_IMBUE_MANA_SEAL_TIER, PersistentDataType.INTEGER, SorceryMath.clampTier(tier));
        armor.setItemMeta(meta);
        refreshImbueLore(armor);
    }

    public static void clearStaffEssences(ItemStack staff) {
        if (staff == null || !staff.hasItemMeta()) return;
        ItemMeta meta = staff.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().remove(KEY_STAFF_ESSENCES_DATA);
        staff.setItemMeta(meta);
        refreshImbueLore(staff);
    }

    public static void applyTriggerScrollImbue(ItemStack equipment, SpellProgram program) {
        applyTriggerScrollImbue(equipment, program, false, false);
    }

    public static void applyTriggerScrollImbue(ItemStack equipment, SpellProgram program, boolean sealed, boolean isCopy) {
        if (equipment == null || program == null || program.mode() != SpellMode.IMBUE_TRIGGER || program.imbueTrigger() == null) return;
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(KEY_IMBUE_TRIGGER_DATA, PersistentDataType.STRING, program.serialize());
        pdc.set(KEY_IMBUE_TRIGGER_SEALED, PersistentDataType.BYTE, (byte) (sealed ? 1 : 0));
        pdc.set(KEY_IMBUE_TRIGGER_COPY, PersistentDataType.BYTE, (byte) (isCopy ? 1 : 0));
        equipment.setItemMeta(meta);
        refreshImbueLore(equipment);
    }

    public static boolean isImbueTriggerSealed(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_IMBUE_TRIGGER_SEALED, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public static boolean isImbueTriggerCopied(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_IMBUE_TRIGGER_COPY, PersistentDataType.BYTE, (byte) 0) == 1;
    }

    public static void clearElementImbue(ItemStack equipment) {
        if (equipment == null || !equipment.hasItemMeta()) return;
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.remove(KEY_IMBUE_ELEMENT);
        pdc.remove(KEY_IMBUE_ELEMENT_TIER);
        equipment.setItemMeta(meta);
        refreshImbueLore(equipment);
    }

    public static void clearManaSealImbue(ItemStack equipment) {
        if (equipment == null || !equipment.hasItemMeta()) return;
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().remove(KEY_IMBUE_MANA_SEAL_TIER);
        equipment.setItemMeta(meta);
        refreshImbueLore(equipment);
    }

    public static void clearTriggerScrollImbue(ItemStack equipment) {
        if (equipment == null || !equipment.hasItemMeta()) return;
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.remove(KEY_IMBUE_TRIGGER_DATA);
        pdc.remove(KEY_IMBUE_TRIGGER_SEALED);
        pdc.remove(KEY_IMBUE_TRIGGER_COPY);
        equipment.setItemMeta(meta);
        refreshImbueLore(equipment);
    }

    public static void clearEquipmentImbues(ItemStack equipment) {
        if (equipment == null || !equipment.hasItemMeta()) return;
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.remove(KEY_IMBUE_ELEMENT);
        pdc.remove(KEY_IMBUE_ELEMENT_TIER);
        pdc.remove(KEY_IMBUE_MANA_SEAL_TIER);
        pdc.remove(KEY_IMBUE_TRIGGER_DATA);
        pdc.remove(KEY_IMBUE_TRIGGER_SEALED);
        pdc.remove(KEY_IMBUE_TRIGGER_COPY);
        equipment.setItemMeta(meta);
        refreshImbueLore(equipment);
    }

    /**
     * Transfiere intactas todas las imbuiciones arcanas (Esencia Elemental, Sello de Maná
     * y Pergamino Reactivo con sus flags sellado/copia) desde {@code source} a {@code target}.
     */
    public static void preserveImbues(ItemStack source, ItemStack target) {
        if (source == null || target == null || !source.hasItemMeta()) return;
        ItemMeta srcMeta = source.getItemMeta();
        ItemMeta dstMeta = target.getItemMeta();
        if (srcMeta == null || dstMeta == null) return;
        PersistentDataContainer src = srcMeta.getPersistentDataContainer();
        PersistentDataContainer dst = dstMeta.getPersistentDataContainer();
        boolean copiedAny = false;

        String elem = src.get(KEY_IMBUE_ELEMENT, PersistentDataType.STRING);
        int elemTier = src.getOrDefault(KEY_IMBUE_ELEMENT_TIER, PersistentDataType.INTEGER, 0);
        if (elem != null && !elem.isBlank() && elemTier > 0) {
            dst.set(KEY_IMBUE_ELEMENT, PersistentDataType.STRING, elem);
            dst.set(KEY_IMBUE_ELEMENT_TIER, PersistentDataType.INTEGER, elemTier);
            copiedAny = true;
        }
        int sealTier = src.getOrDefault(KEY_IMBUE_MANA_SEAL_TIER, PersistentDataType.INTEGER, 0);
        if (sealTier > 0) {
            dst.set(KEY_IMBUE_MANA_SEAL_TIER, PersistentDataType.INTEGER, sealTier);
            copiedAny = true;
        }
        String trigData = src.get(KEY_IMBUE_TRIGGER_DATA, PersistentDataType.STRING);
        if (trigData != null && !trigData.isBlank()) {
            dst.set(KEY_IMBUE_TRIGGER_DATA, PersistentDataType.STRING, trigData);
            byte sealed = src.getOrDefault(KEY_IMBUE_TRIGGER_SEALED, PersistentDataType.BYTE, (byte) 0);
            byte isCopy = src.getOrDefault(KEY_IMBUE_TRIGGER_COPY, PersistentDataType.BYTE, (byte) 0);
            dst.set(KEY_IMBUE_TRIGGER_SEALED, PersistentDataType.BYTE, sealed);
            dst.set(KEY_IMBUE_TRIGGER_COPY, PersistentDataType.BYTE, isCopy);
            copiedAny = true;
        }
        if (copiedAny) {
            target.setItemMeta(dstMeta);
            refreshImbueLore(target);
        }
    }

    public static SorceryElement readImbueElement(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return SorceryElement.fromName(item.getItemMeta().getPersistentDataContainer().get(KEY_IMBUE_ELEMENT, PersistentDataType.STRING));
    }

    public static int readImbueElementTier(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_IMBUE_ELEMENT_TIER, PersistentDataType.INTEGER, 0);
    }

    public static int readImbueManaSealTier(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(KEY_IMBUE_MANA_SEAL_TIER, PersistentDataType.INTEGER, 0);
    }

    public static SpellProgram readImbueTriggerProgram(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(KEY_IMBUE_TRIGGER_DATA, PersistentDataType.STRING);
        return SpellProgram.deserialize(raw, SorceryCompiler.CompileLimits.unlimitedForDeserialization());
    }

    public static void refreshImbueLore(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        List<Component> existing = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();

        // Eliminar únicamente el bloque previo de "Imbuición Arcana" (jamás toca "Forja RPG"!)
        List<Component> cleaned = new ArrayList<>();
        boolean skipping = false;
        for (Component c : existing) {
            String plain = PlainTextComponentSerializer.plainText().serialize(c).trim();
            if (plain.equals(IMBUE_LORE_HEADER_PLAIN)) {
                skipping = true;
                continue;
            }
            if (skipping) {
                if (plain.equals(IMBUE_LORE_FOOTER_PLAIN)) {
                    skipping = false;
                }
                continue;
            }
            cleaned.add(c);
        }

        List<SocketedEssence> staffEss = readStaffEssences(item);
        SorceryElement elem = readImbueElement(item);
        int elemTier = readImbueElementTier(item);
        int manaSealTier = readImbueManaSealTier(item);
        SpellProgram trigProg = readImbueTriggerProgram(item);

        if (!staffEss.isEmpty() || (elem != null && elemTier > 0) || manaSealTier > 0 || trigProg != null) {
            cleaned.add(TextUtil.mm(IMBUE_LORE_HEADER_MM));
            for (SocketedEssence se : staffEss) {
                cleaned.add(TextUtil.mm("<!i><" + se.element().hexColor() + ">✦ Esencia " + se.element().displayName() + " " + roman(se.tier())
                    + " <#94A3B8>(+" + (int) Math.round(SorceryElement.staffDamageBonus(se.tier()) * 100) + "% daño)"));
            }
            if (elem != null && elemTier > 0) {
                cleaned.add(TextUtil.mm("<!i><" + elem.hexColor() + ">✦ Imbuición " + elem.displayName() + " " + roman(elemTier)));
            }
            if (manaSealTier > 0) {
                cleaned.add(TextUtil.mm("<!i><#38BDF8>✦ Sello de Maná " + roman(manaSealTier)
                    + " <#94A3B8>(+" + (int) SorceryElement.manaSealMaxBonus(manaSealTier) + "M, +"
                    + String.format("%.1f/s", SorceryElement.manaSealRegenBonus(manaSealTier)) + ")"));
            }
            if (trigProg != null && trigProg.imbueTrigger() != null) {
                cleaned.add(TextUtil.mm("<!i><#E879F9>⚡ Reactivo: " + trigProg.imbueTrigger().label()
                    + " <#94A3B8>(T" + trigProg.maxTier() + " · " + String.format("%.0fM", trigProg.estimatedMana()) + ")"));
            }
            cleaned.add(TextUtil.mm(IMBUE_LORE_FOOTER_MM));
        }

        meta.lore(cleaned);
        item.setItemMeta(meta);
    }

    private static String roman(int tier) {
        return switch (tier) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(tier);
        };
    }
}
