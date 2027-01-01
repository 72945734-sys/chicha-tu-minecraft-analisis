package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath.ArmorSlotKind;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath.EvolutionRequirement;
import com.elfr8d.chichatuminecraft.forging.ArmorTrimEvolutionMath.TrimRarityTier;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Servicio y menú GUI en la Estación del Herrero para:
 * 1) Preservar Armor Trims vanilla y su evolución al forjar/mejorar armaduras custom.
 * 2) Traspasar Armor Trims desde piezas vanilla (ej. Netherite) a armaduras custom del mismo slot.
 * 3) Evolucionar Armor Trims (Nivel I -> II) otorgando Resistencia Mágica (hasta 48%) y runas flotantes.
 */
public final class ArmorTrimService implements Listener {

    public static final NamespacedKey KEY_TRIM_EVO_LEVEL = new NamespacedKey("ctm", "trim_evo_level");
    public static final NamespacedKey KEY_TRIM_PATTERN = new NamespacedKey("ctm", "trim_pattern_id");
    public static final NamespacedKey KEY_TRIM_MATERIAL = new NamespacedKey("ctm", "trim_material_id");
    private static final String TRIM_LORE_PREFIX = "✦ Trim Arcano:";
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    public record TrimSnapshot(String patternKey, String materialKey, int evoLevel) {
        public boolean hasTrim() {
            return patternKey != null && !patternKey.isBlank() && materialKey != null && !materialKey.isBlank();
        }
    }

    private static final class TrimGuiHolder implements InventoryHolder {
        final ForgeTier backTier;
        int selectedArmorInvSlot = -1;
        int donorVanillaInvSlot = -1;
        Inventory inv;

        TrimGuiHolder(ForgeTier backTier) {
            this.backTier = backTier != null ? backTier : ForgeTier.LATE;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final ChichaTuMinecraftCore plugin;

    public ArmorTrimService(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    // ==================== LECTURA / ESCRITURA DE METADATA ====================

    public static TrimSnapshot readTrimSnapshot(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return new TrimSnapshot("", "", 0);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return new TrimSnapshot("", "", 0);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        int evo = Math.max(0, pdc.getOrDefault(KEY_TRIM_EVO_LEVEL, PersistentDataType.INTEGER, 0));
        String pat = pdc.getOrDefault(KEY_TRIM_PATTERN, PersistentDataType.STRING, "");
        String mat = pdc.getOrDefault(KEY_TRIM_MATERIAL, PersistentDataType.STRING, "");

        if (meta instanceof ArmorMeta am && am.hasTrim() && am.getTrim() != null) {
            ArmorTrim trim = am.getTrim();
            try {
                var patKey = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN).getKey(trim.getPattern());
                var matKey = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL).getKey(trim.getMaterial());
                if (patKey != null) pat = patKey.getKey();
                if (matKey != null) mat = matKey.getKey();
            } catch (Throwable ignored) {
            }
        }
        return new TrimSnapshot(ArmorTrimEvolutionMath.normalizeKey(pat), ArmorTrimEvolutionMath.normalizeKey(mat), evo);
    }

    public static void writeTrimSnapshot(ItemStack target, TrimSnapshot snap) {
        if (target == null || target.getType().isAir() || snap == null) return;
        ItemMeta meta = target.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        if (!snap.hasTrim()) {
            pdc.remove(KEY_TRIM_EVO_LEVEL);
            pdc.remove(KEY_TRIM_PATTERN);
            pdc.remove(KEY_TRIM_MATERIAL);
            if (meta instanceof ArmorMeta am) {
                am.setTrim(null);
            }
            stripTrimLore(meta);
            target.setItemMeta(meta);
            return;
        }

        pdc.set(KEY_TRIM_PATTERN, PersistentDataType.STRING, snap.patternKey());
        pdc.set(KEY_TRIM_MATERIAL, PersistentDataType.STRING, snap.materialKey());
        if (snap.evoLevel() > 0) {
            pdc.set(KEY_TRIM_EVO_LEVEL, PersistentDataType.INTEGER, Math.min(ArmorTrimEvolutionMath.MAX_EVO_LEVEL, snap.evoLevel()));
        } else {
            pdc.remove(KEY_TRIM_EVO_LEVEL);
        }

        if (meta instanceof ArmorMeta am) {
            try {
                TrimPattern tp = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN)
                    .get(NamespacedKey.minecraft(snap.patternKey()));
                TrimMaterial tm = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL)
                    .get(NamespacedKey.minecraft(snap.materialKey()));
                if (tp != null && tm != null) {
                    am.setTrim(new ArmorTrim(tm, tp));
                }
            } catch (Throwable ignored) {
            }
        }

        refreshTrimLoreOnMeta(meta, snap);
        target.setItemMeta(meta);
    }

    public static void preserveTrimAndEvolution(ItemStack source, ItemStack target) {
        TrimSnapshot snap = readTrimSnapshot(source);
        if (snap.hasTrim()) {
            writeTrimSnapshot(target, snap);
        }
    }

    public static void refreshTrimLoreIfPresent(ItemStack item) {
        TrimSnapshot snap = readTrimSnapshot(item);
        if (!snap.hasTrim() || snap.evoLevel() <= 0) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        refreshTrimLoreOnMeta(meta, snap);
        item.setItemMeta(meta);
    }

    private static void stripTrimLore(ItemMeta meta) {
        if (!meta.hasLore() || meta.lore() == null) return;
        List<Component> lore = new ArrayList<>(meta.lore());
        lore.removeIf(c -> PLAIN.serialize(c).contains(TRIM_LORE_PREFIX));
        meta.lore(lore);
    }

    private static void refreshTrimLoreOnMeta(ItemMeta meta, TrimSnapshot snap) {
        List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.removeIf(c -> PLAIN.serialize(c).contains(TRIM_LORE_PREFIX));
        if (snap.hasTrim() && snap.evoLevel() > 0) {
            TrimRarityTier tier = ArmorTrimEvolutionMath.classifyPattern(snap.patternKey());
            double pct = ArmorTrimEvolutionMath.computePieceMagicResistance(snap.patternKey(), snap.evoLevel()) * 100.0;
            String numeral = snap.evoLevel() >= 2 ? "II" : "I";
            String color = tier != null ? tier.hexColor() : "#C084FC";
            lore.add(TextUtil.mm("<!i><" + color + ">" + TRIM_LORE_PREFIX + " <bold>"
                + ArmorTrimEvolutionMath.prettyId(snap.patternKey()) + " " + numeral + "</bold> <#94A3B8>("
                + ArmorTrimEvolutionMath.prettyId(snap.materialKey()) + ") · <#4ADE80>+" + (int) Math.round(pct) + "% Res. Mágica"));
        }
        meta.lore(lore);
    }

    // ==================== MENÚ GUI EN HERRERÍA ====================

    public void openTrimMenu(Player p, ForgeTier backTier) {
        int bsLvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (bsLvl <= 0) {
            plugin.forgeGui().openForgeHome(p);
            return;
        }
        TrimGuiHolder h = new TrimGuiHolder(backTier);
        Inventory inv = Bukkit.createInventory(h, 54, TextUtil.mm("<#E879F9><bold>✦ Trims Arcanos & Resistencia Mágica</bold>"));
        h.inv = inv;
        autoSelectInitialSlots(p, h);
        renderTrimGui(p, h);
        p.openInventory(inv);
    }

    private void autoSelectInitialSlots(Player p, TrimGuiHolder h) {
        ItemStack[] st = p.getInventory().getStorageContents();
        for (int i = 0; i < st.length; i++) {
            ItemStack it = st[i];
            if (it == null || it.getType().isAir() || it.getAmount() != 1) continue;
            if (ArmorSlotKind.classify(it.getType().name(), ItemUtil.getCustomId(it)) == null) continue;
            if (h.selectedArmorInvSlot < 0 && ItemUtil.getCustomId(it) != null) {
                h.selectedArmorInvSlot = i;
            }
        }
        if (h.selectedArmorInvSlot < 0) {
            for (int i = 0; i < st.length; i++) {
                ItemStack it = st[i];
                if (it != null && !it.getType().isAir() && it.getAmount() == 1
                    && ArmorSlotKind.classify(it.getType().name(), null) != null
                    && readTrimSnapshot(it).hasTrim()) {
                    h.selectedArmorInvSlot = i;
                    break;
                }
            }
        }
        syncMatchingDonor(p, h);
    }

    private void syncMatchingDonor(Player p, TrimGuiHolder h) {
        h.donorVanillaInvSlot = -1;
        ItemStack target = getSlotSafe(p, h.selectedArmorInvSlot);
        if (target == null) return;
        ArmorSlotKind targetKind = ArmorSlotKind.classify(target.getType().name(), ItemUtil.getCustomId(target));
        if (targetKind == null) return;

        ItemStack[] st = p.getInventory().getStorageContents();
        for (int i = 0; i < st.length; i++) {
            if (i == h.selectedArmorInvSlot) continue;
            ItemStack cand = st[i];
            if (cand == null || cand.getType().isAir() || cand.getAmount() != 1) continue;
            if (ItemUtil.getCustomId(cand) != null) continue; // Donante vanilla (ej. Netherite)
            if (ArmorSlotKind.classify(cand.getType().name(), null) == targetKind && readTrimSnapshot(cand).hasTrim()) {
                h.donorVanillaInvSlot = i;
                return;
            }
        }
    }

    private void renderTrimGui(Player p, TrimGuiHolder h) {
        ItemStack bg = guiIcon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) h.inv.setItem(i, bg);

        int bsLvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        ItemStack target = getSlotSafe(p, h.selectedArmorInvSlot);
        ItemStack donor = getSlotSafe(p, h.donorVanillaInvSlot);

        h.inv.setItem(4, guiIcon(Material.AMETHYST_CLUSTER,
            "<#E879F9><bold>Evolución de Armor Trims</bold>",
            List.of(
                "<#CBD5E1>1. Haz clic en una <#FACC15>Armadura <#CBD5E1>de tu inventario",
                "<#CBD5E1>   para seleccionarla como objetivo.",
                "<#CBD5E1>2. <#38BDF8>Shift+Clic <#CBD5E1>en una armadura vanilla con Trim",
                "<#CBD5E1>   (ej. Netherite) para elegirla como donante.",
                "<#94A3B8>2+ piezas evolucionadas activan runas flotantes!"
            )));

        // Slot 20: Pieza Objetivo
        if (target == null) {
            h.inv.setItem(20, guiIcon(Material.PURPLE_STAINED_GLASS_PANE,
                "<#C084FC>Pieza Objetivo (Vacía)",
                List.of("<#CBD5E1>Haz clic sobre una armadura de tu inventario.")));
        } else {
            ItemStack preview = target.clone();
            h.inv.setItem(20, preview);
        }

        // Slot 24: Donante Vanilla (para traspaso)
        if (donor == null) {
            h.inv.setItem(24, guiIcon(Material.CYAN_STAINED_GLASS_PANE,
                "<#38BDF8>Donante Vanilla con Trim (Opcional)",
                List.of(
                    "<#CBD5E1>Usa <#FACC15>Shift+Clic <#CBD5E1>sobre tu pieza Netherite/Diamante",
                    "<#CBD5E1>con Trim del mismo slot (Casco→Casco, etc.).",
                    "<#94A3B8>No destruye tu armadura antigua: solo mueve el Trim."
                )));
        } else {
            h.inv.setItem(24, donor.clone());
        }

        // Slot 30: Acción Evolucionar Trim (Nivel I -> II)
        TrimSnapshot snap = readTrimSnapshot(target);
        TrimRarityTier rarity = snap.hasTrim() ? ArmorTrimEvolutionMath.classifyPattern(snap.patternKey()) : null;
        EvolutionRequirement req = ArmorTrimEvolutionMath.requirementForNextLevel(rarity, snap.evoLevel());

        if (target == null || !snap.hasTrim()) {
            h.inv.setItem(30, guiIcon(Material.BARRIER,
                "<#F87171>Evolucionar Trim (Requiere Trim aplicado)",
                List.of("<#CBD5E1>Aplica un Armor Trim en Mesa de Herrería", "<#CBD5E1>o traspásalo desde tu Netherite (botón derecho).")));
        } else if (req == null) {
            double pct = ArmorTrimEvolutionMath.computePieceMagicResistance(snap.patternKey(), snap.evoLevel()) * 100.0;
            h.inv.setItem(30, guiIcon(Material.NETHER_STAR,
                "<#4ADE80><bold>✔ Trim en Nivel Máximo (II)</bold>",
                List.of("<#CBD5E1>Patrón: <#FACC15>" + ArmorTrimEvolutionMath.prettyId(snap.patternKey())
                    + " <#94A3B8>(" + (rarity != null ? rarity.displayName() : "") + ")",
                    "<#CBD5E1>Resistencia Mágica: <#4ADE80>+" + (int) Math.round(pct) + "%")));
        } else {
            double nextPct = ArmorTrimEvolutionMath.computePieceMagicResistance(snap.patternKey(), req.targetEvoLevel()) * 100.0;
            List<String> lore = new ArrayList<>();
            lore.add("<#CBD5E1>Patrón: " + rarity.hexColor() + ArmorTrimEvolutionMath.prettyId(snap.patternKey())
                + " (" + rarity.displayName() + ")");
            lore.add("<#CBD5E1>Mejora a Nivel <#FACC15>" + (req.targetEvoLevel() == 2 ? "II" : "I")
                + " <#CBD5E1>→ <#4ADE80>+" + (int) Math.round(nextPct) + "% Res. Mágica");
            lore.add("");
            lore.add((bsLvl >= req.minBlacksmithLevel() ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Herrero Nv." + req.minBlacksmithLevel());
            lore.add((plugin.eco().has(p, req.costSoles()) ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Costo: <#FACC15>" + TextUtil.formatSoles(req.costSoles()));
            for (var e : req.ingredients().entrySet()) {
                int have = plugin.forge().countIngredientInStorage(p, e.getKey(), h.selectedArmorInvSlot);
                lore.add((have >= e.getValue() ? "<#4ADE80>✔ " : "<#F87171>✖ ")
                    + ForgeService.friendlyItemName(e.getKey()) + " <#94A3B8>(" + have + "/" + e.getValue() + ")");
            }
            lore.add("");
            lore.add("<#E879F9>▸ Clic para evolucionar Trim Arcano");
            h.inv.setItem(30, guiIcon(Material.ECHO_SHARD, "<#E879F9><bold>✦ Evolucionar Trim a Nivel "
                + (req.targetEvoLevel() == 2 ? "II" : "I") + "</bold>", lore));
        }

        // Slot 32: Acción Traspasar Trim (Vanilla -> Custom)
        TrimSnapshot donorSnap = readTrimSnapshot(donor);
        List<String> trLore = new ArrayList<>();
        trLore.add("<#CBD5E1>Mueve el Trim de tu pieza vanilla donante");
        trLore.add("<#CBD5E1>hacia tu armadura custom objetivo.");
        trLore.add("");
        trLore.add((bsLvl >= ArmorTrimEvolutionMath.TRANSFER_MIN_BLACKSMITH_LEVEL ? "<#4ADE80>✔ " : "<#F87171>✖ ")
            + "Herrero Nv." + ArmorTrimEvolutionMath.TRANSFER_MIN_BLACKSMITH_LEVEL);
        trLore.add((plugin.eco().has(p, ArmorTrimEvolutionMath.TRANSFER_COST_SOLES) ? "<#4ADE80>✔ " : "<#F87171>✖ ")
            + "Costo: <#FACC15>" + TextUtil.formatSoles(ArmorTrimEvolutionMath.TRANSFER_COST_SOLES));
        for (var e : ArmorTrimEvolutionMath.TRANSFER_INGREDIENTS.entrySet()) {
            int have = plugin.forge().countIngredientInStorage(p, e.getKey(), -1);
            trLore.add((have >= e.getValue() ? "<#4ADE80>✔ " : "<#F87171>✖ ")
                + ForgeService.friendlyItemName(e.getKey()) + " <#94A3B8>(" + have + "/" + e.getValue() + ")");
        }
        if (donor != null && donorSnap.hasTrim()) {
            trLore.add("");
            trLore.add("<#38BDF8>Trim a traspasar: <#FACC15>" + ArmorTrimEvolutionMath.prettyId(donorSnap.patternKey())
                + " (" + ArmorTrimEvolutionMath.prettyId(donorSnap.materialKey()) + ")");
            trLore.add("<#4ADE80>▸ Clic para ejecutar traspaso");
        } else {
            trLore.add("");
            trLore.add("<#F87171>Selecciona una armadura donante con Shift+Clic.");
        }
        h.inv.setItem(32, guiIcon(Material.SMITHING_TABLE, "<#38BDF8><bold>⇄ Traspasar Trim desde Vanilla</bold>", trLore));

        h.inv.setItem(45, guiIcon(Material.ARROW, "<#FACC15>◀ Volver a la Forja", List.of()));
        h.inv.setItem(49, guiIcon(Material.BARRIER, "<#F87171>✕ Cerrar", List.of()));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof TrimGuiHolder h)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p)) return;

        int raw = event.getRawSlot();
        if (raw >= 54) {
            int clickedInvSlot = event.getSlot();
            ItemStack clicked = getSlotSafe(p, clickedInvSlot);
            if (clicked == null || clicked.getAmount() != 1) return;
            if (ArmorSlotKind.classify(clicked.getType().name(), ItemUtil.getCustomId(clicked)) == null) {
                p.sendActionBar(TextUtil.mm("<#F87171>✖ Selecciona una pieza de armadura (1 unidad)."));
                return;
            }
            if (event.isShiftClick()) {
                if (ItemUtil.getCustomId(clicked) != null || !readTrimSnapshot(clicked).hasTrim()) {
                    p.sendActionBar(TextUtil.mm("<#F87171>✖ El donante debe ser una armadura vanilla que tenga un Armor Trim."));
                    return;
                }
                h.donorVanillaInvSlot = clickedInvSlot;
            } else {
                h.selectedArmorInvSlot = clickedInvSlot;
                syncMatchingDonor(p, h);
            }
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.25f);
            renderTrimGui(p, h);
            return;
        }

        switch (raw) {
            case 30 -> {
                executeEvolution(p, h);
                renderTrimGui(p, h);
            }
            case 32 -> {
                executeTransfer(p, h);
                renderTrimGui(p, h);
            }
            case 45 -> plugin.forgeGui().openForgeStation(p, h.backTier);
            case 49 -> p.closeInventory();
            default -> {}
        }
    }

    // ==================== TRANSACCIONES ATÓMICAS ====================

    private void executeEvolution(Player p, TrimGuiHolder h) {
        int bsLvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        ItemStack target = getSlotSafe(p, h.selectedArmorInvSlot);
        TrimSnapshot snap = readTrimSnapshot(target);
        if (target == null || target.getAmount() != 1 || !snap.hasTrim()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Selecciona una armadura con Armor Trim."));
            return;
        }
        TrimRarityTier rarity = ArmorTrimEvolutionMath.classifyPattern(snap.patternKey());
        EvolutionRequirement req = ArmorTrimEvolutionMath.requirementForNextLevel(rarity, snap.evoLevel());
        if (req == null) return;

        if (bsLvl < req.minBlacksmithLevel()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Requiere Herrero Nv." + req.minBlacksmithLevel() + "."));
            return;
        }
        for (var e : req.ingredients().entrySet()) {
            if (plugin.forge().countIngredientInStorage(p, e.getKey(), h.selectedArmorInvSlot) < e.getValue()) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Falta material: " + ForgeService.friendlyItemName(e.getKey()) + "."));
                return;
            }
        }
        if (!plugin.eco().withdraw(p, req.costSoles())) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Saldo insuficiente (" + TextUtil.formatSoles(req.costSoles()) + ")."));
            return;
        }

        ItemStack[] backup = cloneContents(p.getInventory().getStorageContents());
        ItemStack[] working = cloneContents(backup);
        try {
            for (var e : req.ingredients().entrySet()) {
                if (!consumeIngredient(working, e.getKey(), e.getValue(), h.selectedArmorInvSlot)) {
                    throw new IllegalStateException("Insumo faltante");
                }
            }
            ItemStack updated = working[h.selectedArmorInvSlot].clone();
            writeTrimSnapshot(updated, new TrimSnapshot(snap.patternKey(), snap.materialKey(), req.targetEvoLevel()));
            working[h.selectedArmorInvSlot] = updated;
            p.getInventory().setStorageContents(working);
            plugin.armorSets().recalculatePlayer(p);
            plugin.jobs().grantBlacksmithForgeXp(p, req.forgeXpReward(), req.costSoles());
            p.playSound(p.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.9f, 1.25f);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.35f);
            p.sendMessage(TextUtil.msg("<#4ADE80>✦ ¡Trim Arcano evolucionado a Nivel <#FACC15>"
                + (req.targetEvoLevel() == 2 ? "II" : "I") + "<#4ADE80>!"));
        } catch (Throwable t) {
            p.getInventory().setStorageContents(backup);
            plugin.eco().deposit(p, req.costSoles());
            p.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo completar la evolución (reembolsado)."));
        }
    }

    private void executeTransfer(Player p, TrimGuiHolder h) {
        int bsLvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (bsLvl < ArmorTrimEvolutionMath.TRANSFER_MIN_BLACKSMITH_LEVEL) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Requiere Herrero Nv." + ArmorTrimEvolutionMath.TRANSFER_MIN_BLACKSMITH_LEVEL + "."));
            return;
        }
        ItemStack target = getSlotSafe(p, h.selectedArmorInvSlot);
        ItemStack donor = getSlotSafe(p, h.donorVanillaInvSlot);
        if (target == null || donor == null || h.selectedArmorInvSlot == h.donorVanillaInvSlot
            || target.getAmount() != 1 || donor.getAmount() != 1) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Selecciona tanto la armadura objetivo como la armadura vanilla donante."));
            return;
        }
        if (ItemUtil.getCustomId(target) == null || ItemUtil.getCustomId(donor) != null) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ El traspaso debe ser desde una pieza vanilla hacia una armadura custom (ctm:)."));
            return;
        }
        ArmorSlotKind tk = ArmorSlotKind.classify(target.getType().name(), ItemUtil.getCustomId(target));
        ArmorSlotKind dk = ArmorSlotKind.classify(donor.getType().name(), null);
        if (tk == null || tk != dk) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Ambas piezas deben ser del mismo tipo (Casco→Casco, Pechera→Pechera, etc.)."));
            return;
        }
        TrimSnapshot donorSnap = readTrimSnapshot(donor);
        if (!donorSnap.hasTrim()) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ La pieza donante no tiene ningún Armor Trim."));
            return;
        }
        for (var e : ArmorTrimEvolutionMath.TRANSFER_INGREDIENTS.entrySet()) {
            if (plugin.forge().countIngredientInStorage(p, e.getKey(), -1) < e.getValue()) {
                p.sendMessage(TextUtil.msg("<#F87171>✖ Falta material: " + ForgeService.friendlyItemName(e.getKey()) + "."));
                return;
            }
        }
        if (!plugin.eco().withdraw(p, ArmorTrimEvolutionMath.TRANSFER_COST_SOLES)) {
            p.sendMessage(TextUtil.msg("<#F87171>✖ Saldo insuficiente (" + TextUtil.formatSoles(ArmorTrimEvolutionMath.TRANSFER_COST_SOLES) + ")."));
            return;
        }

        ItemStack[] backup = cloneContents(p.getInventory().getStorageContents());
        ItemStack[] working = cloneContents(backup);
        try {
            for (var e : ArmorTrimEvolutionMath.TRANSFER_INGREDIENTS.entrySet()) {
                if (!consumeIngredient(working, e.getKey(), e.getValue(), -1)) {
                    throw new IllegalStateException("Insumo faltante");
                }
            }
            ItemStack nextTarget = working[h.selectedArmorInvSlot].clone();
            ItemStack nextDonor = working[h.donorVanillaInvSlot].clone();
            int keptEvo = Math.max(donorSnap.evoLevel(), readTrimSnapshot(nextTarget).evoLevel());
            writeTrimSnapshot(nextTarget, new TrimSnapshot(donorSnap.patternKey(), donorSnap.materialKey(), keptEvo));
            writeTrimSnapshot(nextDonor, new TrimSnapshot("", "", 0));
            working[h.selectedArmorInvSlot] = nextTarget;
            working[h.donorVanillaInvSlot] = nextDonor;
            p.getInventory().setStorageContents(working);
            h.donorVanillaInvSlot = -1;
            plugin.armorSets().recalculatePlayer(p);
            p.playSound(p.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.9f, 1.15f);
            p.sendMessage(TextUtil.msg("<#4ADE80>⇄ ¡Trim <#FACC15>" + ArmorTrimEvolutionMath.prettyId(donorSnap.patternKey())
                + " <#4ADE80>traspasado con éxito a tu armadura custom!"));
        } catch (Throwable t) {
            p.getInventory().setStorageContents(backup);
            plugin.eco().deposit(p, ArmorTrimEvolutionMath.TRANSFER_COST_SOLES);
            p.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo completar el traspaso (reembolsado)."));
        }
    }

    private static ItemStack getSlotSafe(Player p, int slot) {
        if (p == null || slot < 0 || slot >= 36) return null;
        ItemStack it = p.getInventory().getStorageContents()[slot];
        return (it == null || it.getType().isAir()) ? null : it;
    }

    private static ItemStack[] cloneContents(ItemStack[] src) {
        return Arrays.stream(src).map(it -> it == null ? null : it.clone()).toArray(ItemStack[]::new);
    }

    private static boolean consumeIngredient(ItemStack[] storage, String id, int needed, int excludeSlot) {
        int rem = needed;
        for (int i = 0; i < storage.length && rem > 0; i++) {
            if (i == excludeSlot) continue;
            ItemStack st = storage[i];
            if (ForgeService.matchesIngredient(st, id)) {
                int take = Math.min(rem, st.getAmount());
                rem -= take;
                if (st.getAmount() <= take) storage[i] = null;
                else st.setAmount(st.getAmount() - take);
            }
        }
        return rem == 0;
    }

    private static ItemStack guiIcon(Material mat, String titleMm, List<String> loreMm) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + titleMm));
            List<Component> lore = new ArrayList<>(loreMm.size());
            for (String l : loreMm) lore.add(TextUtil.mm("<!i>" + l));
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
