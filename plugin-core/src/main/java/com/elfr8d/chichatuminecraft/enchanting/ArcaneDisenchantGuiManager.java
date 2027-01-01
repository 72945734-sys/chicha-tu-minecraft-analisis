package com.elfr8d.chichatuminecraft.enchanting;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantMath.ExtractTier;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantMath.PricingConfig;
import com.elfr8d.chichatuminecraft.enchanting.ArcaneDisenchantMath.TabMode;
import com.elfr8d.chichatuminecraft.roulette.OverchargedBookFactory;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive 6-row workstation GUI for the Mesa de Desencanto Arcano (ctm:arcane_disenchant_table):
 * - Tab 1 (REMOVE): Selective removal of any single enchantment or curse for S/.
 * - Tab 2 (EXTRACT): Extract exactly 1 enchantment onto a blank book with 3 tiers:
 *   SACRIFICE (0 S/, destroys source), STANDARD (clean source preserved), SURGICAL (other enchants preserved).
 * - Tab 3 (ANVIL): Opens the wear-free, unlimited-level Yunque Arcano.
 */
public final class ArcaneDisenchantGuiManager implements Listener {

    public static final String BLOCK_ID = "ctm:arcane_disenchant_table";

    private static final int GUI_SIZE = 54;

    // Header slots (row 0)
    private static final int SLOT_TAB_REMOVE = 1;
    private static final int SLOT_TAB_EXTRACT = 3;
    private static final int SLOT_TAB_ANVIL = 5;
    private static final int SLOT_INFO = 7;
    private static final int SLOT_CLOSE = 8;

    // REMOVE row 1
    private static final int SLOT_REMOVE_LABEL = 10;
    private static final int SLOT_REMOVE_SOURCE = 11;
    private static final int SLOT_REMOVE_ARROW = 13;
    private static final int SLOT_REMOVE_PREVIEW = 15;

    // EXTRACT row 1
    private static final int SLOT_EXTRACT_SOURCE = 10;
    private static final int SLOT_EXTRACT_PLUS = 11;
    private static final int SLOT_EXTRACT_BOOK = 12;
    private static final int SLOT_EXTRACT_ARROW = 13;
    private static final int SLOT_EXTRACT_PREVIEW_BOOK = 14;
    private static final int SLOT_EXTRACT_PREVIEW_SOURCE = 16;

    // Enchantment picker slots (rows 2 & 3)
    private static final int[] PICKER_SLOTS = {
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34
    };

    // Tier selector slots (row 4, EXTRACT mode)
    private static final int SLOT_TIER_SACRIFICE = 38;
    private static final int SLOT_TIER_STANDARD = 40;
    private static final int SLOT_TIER_SURGICAL = 42;

    // Confirm slot (row 5)
    private static final int SLOT_CONFIRM = 49;

    private final ChichaTuMinecraftCore plugin;
    private final UnlimitedAnvilListener unlimitedAnvil;
    private final Map<UUID, DisenchantHolder> openSessions = new ConcurrentHashMap<>();

    public ArcaneDisenchantGuiManager(ChichaTuMinecraftCore plugin, UnlimitedAnvilListener unlimitedAnvil) {
        this.plugin = plugin;
        this.unlimitedAnvil = unlimitedAnvil;
    }

    private static final class DisenchantHolder implements InventoryHolder {
        final UUID playerId;
        final TabMode tab;
        final Location blockLocation;
        final Map<Integer, String> slotToEnchantKey = new LinkedHashMap<>();
        Inventory inventory;
        ExtractTier extractTier = ExtractTier.STANDARD;
        String selectedEnchantKey;
        boolean internalSwitching;
        boolean itemsReturned;

        DisenchantHolder(UUID playerId, TabMode tab, Location blockLocation) {
            this.playerId = playerId;
            this.tab = tab;
            this.blockLocation = blockLocation;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private record EnchantEntry(String normalizedKey, Enchantment enchant, int level) {}

    // ==================== INTERACCIÓN CON EL BLOQUE ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;

        Player p = event.getPlayer();
        if (!AuthBridge.isAuthenticated(p)) return;

        Block clicked = event.getClickedBlock();
        ImmutableBlockState state = getCustomBlockStateSafe(clicked);
        if (state == null) return;

        String blockId = state.owner().value().id().asString();
        if (!BLOCK_ID.equals(blockId)) return;

        event.setCancelled(true);
        openGui(p, TabMode.REMOVE, clicked.getLocation());
    }

    public void openGui(Player player, TabMode tab, Location blockLocation) {
        openGuiInternal(player, tab, blockLocation, null, ExtractTier.STANDARD);
    }

    private void openGuiInternal(
        Player player,
        TabMode tab,
        Location blockLocation,
        ItemStack carrySource,
        ExtractTier preferredTier
    ) {
        TabMode effectiveTab = tab != null ? tab : TabMode.REMOVE;
        String title = effectiveTab == TabMode.REMOVE
            ? "<#C084FC><bold>Mesa Arcana</bold> <#94A3B8>· Eliminar"
            : "<#C084FC><bold>Mesa Arcana</bold> <#94A3B8>· Extraer";

        DisenchantHolder holder = new DisenchantHolder(player.getUniqueId(), effectiveTab, blockLocation);
        holder.extractTier = preferredTier != null ? preferredTier : ExtractTier.STANDARD;
        Inventory inv = Bukkit.createInventory(holder, GUI_SIZE, TextUtil.mm(title));
        holder.inventory = inv;

        if (carrySource != null && !carrySource.getType().isAir()) {
            inv.setItem(sourceSlot(effectiveTab), carrySource);
        }

        openSessions.put(player.getUniqueId(), holder);
        refreshGui(player, holder);
        player.openInventory(inv);
    }

    // ==================== RENDERIZADO ====================

    private void refreshGui(Player player, DisenchantHolder holder) {
        Inventory inv = holder.inventory;
        if (inv == null) return;

        // Fill decorative background without touching interactive slots
        ItemStack bg = makeItem(Material.PURPLE_STAINED_GLASS_PANE, " ", List.of(), false);
        ItemStack darkBg = makeItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        for (int i = 0; i < GUI_SIZE; i++) {
            if (isInteractiveSlot(holder.tab, i)) continue;
            if (i < 9 || i >= 45) {
                inv.setItem(i, darkBg);
            } else {
                inv.setItem(i, bg);
            }
        }

        int sorcLvl = getJobLevelSafe(player.getUniqueId(), JobManager.SORCERER_JOB_ID);
        int bsLvl = getJobLevelSafe(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        PricingConfig cfg = plugin.economyConfig().arcaneDisenchantPricing();
        double discountRate = ArcaneDisenchantMath.computeJobDiscountRate(sorcLvl, bsLvl, cfg);
        int discountPct = (int) Math.round(discountRate * 100.0);
        double balance = plugin.eco().getBalance(player);

        // Header tabs
        inv.setItem(SLOT_TAB_REMOVE, makeItem(
            Material.GRINDSTONE,
            (holder.tab == TabMode.REMOVE ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + "Eliminar Encantamiento",
            List.of(
                "<#CBD5E1>Quita un encantamiento o maldición",
                "<#CBD5E1>específico conservando el resto.",
                holder.tab == TabMode.REMOVE ? "<#4ADE80>✓ Pestaña activa" : "<#38BDF8>▸ Clic para abrir"
            ),
            holder.tab == TabMode.REMOVE
        ));

        inv.setItem(SLOT_TAB_EXTRACT, makeItem(
            Material.ENCHANTED_BOOK,
            (holder.tab == TabMode.EXTRACT ? "<#FACC15><bold>▸ " : "<#CBD5E1>") + "Extraer a Libro",
            List.of(
                "<#CBD5E1>Extrae 1 encantamiento hacia un libro",
                "<#CBD5E1>en blanco (3 modalidades de costo).",
                holder.tab == TabMode.EXTRACT ? "<#4ADE80>✓ Pestaña activa" : "<#38BDF8>▸ Clic para abrir"
            ),
            holder.tab == TabMode.EXTRACT
        ));

        double anvilFee = ArcaneDisenchantMath.computeArcaneAnvilFee(sorcLvl, bsLvl, cfg);
        inv.setItem(SLOT_TAB_ANVIL, makeItem(
            Material.ANVIL,
            "<#C084FC><bold>⚒ Yunque Arcano",
            List.of(
                "<#CBD5E1>Yunque especial <#4ADE80>sin desgaste acumulado",
                "<#CBD5E1>y <#4ADE80>sin límite de 40 niveles<#CBD5E1>.",
                "<#94A3B8>Costo en S/: " + (anvilFee <= 0.0 ? "<#4ADE80>Gratis (solo XP)" : "<#FACC15>" + TextUtil.formatSoles(anvilFee)),
                "<#38BDF8>▸ Clic para abrir el Yunque Arcano"
            ),
            false
        ));

        inv.setItem(SLOT_INFO, makeItem(
            Material.EXPERIENCE_BOTTLE,
            "<#38BDF8><bold>Saldo y Descuento",
            List.of(
                "<#CBD5E1>Saldo: <#FACC15>" + TextUtil.formatSoles(balance),
                "<#CBD5E1>Hechicero: <#C084FC>Nv. " + sorcLvl + " <#94A3B8>· <#CBD5E1>Herrero: <#FB923C>Nv. " + bsLvl,
                "<#CBD5E1>Descuento activo: <#4ADE80>-" + discountPct + "% <#94A3B8>(máx. " + (int) Math.round(cfg.jobDiscountMax() * 100.0) + "%)",
                "<#94A3B8>Usa el nivel más alto entre Hechicero y Herrero."
            ),
            false
        ));

        inv.setItem(SLOT_CLOSE, ItemUtil.buildGuiIcon(
            "ctm:icon_close",
            Material.BARRIER,
            "<#F87171><bold>Cerrar",
            List.of("<#94A3B8>Tus ítems se devolverán automáticamente.")
        ));

        // Read source item & collect enchantments
        ItemStack source = inv.getItem(sourceSlot(holder.tab));
        boolean validSingleSource = source != null && !source.getType().isAir() && source.getAmount() == 1;
        boolean sourceIsBook = validSingleSource && source.getType() == Material.ENCHANTED_BOOK;
        List<EnchantEntry> entries = validSingleSource ? readEnchantEntries(source) : List.of();

        // Keep selection valid
        EnchantEntry selected = findByKey(entries, holder.selectedEnchantKey);
        if (selected == null && !entries.isEmpty()) {
            selected = entries.get(0);
            holder.selectedEnchantKey = selected.normalizedKey();
        } else if (entries.isEmpty()) {
            holder.selectedEnchantKey = null;
        }

        // Auto-adjust extract tier if current tier isn't allowed for this source
        if (holder.tab == TabMode.EXTRACT && !entries.isEmpty()) {
            if (!ArcaneDisenchantMath.isExtractTierAllowed(holder.extractTier, sourceIsBook, entries.size())) {
                if (ArcaneDisenchantMath.isExtractTierAllowed(ExtractTier.STANDARD, sourceIsBook, entries.size())) {
                    holder.extractTier = ExtractTier.STANDARD;
                } else {
                    holder.extractTier = ExtractTier.SACRIFICE;
                }
            }
        }

        // Clear and fill enchantment picker
        holder.slotToEnchantKey.clear();
        for (int i = 0; i < PICKER_SLOTS.length; i++) {
            int slot = PICKER_SLOTS[i];
            if (i < entries.size()) {
                EnchantEntry e = entries.get(i);
                boolean isSelected = selected != null && selected.normalizedKey().equals(e.normalizedKey());
                boolean isCurse = e.enchant().isCursed() || ArcaneDisenchantMath.isCurseKey(e.normalizedKey());
                boolean isOver = ArcaneDisenchantMath.isOvercharged(e.level(), e.enchant().getMaxLevel());
                boolean isTreasure = ArcaneDisenchantMath.isTreasureKey(e.normalizedKey());

                Material iconMat = isOver ? Material.NETHER_STAR : (isCurse ? Material.RED_DYE : Material.ENCHANTED_BOOK);
                String name = OverchargedBookFactory.formatEnchantmentDisplay(e.enchant(), e.level());
                String tierTag = isOver ? "<#FACC15>Sobrecargado (+1)"
                    : (isCurse ? "<#F87171>Maldición"
                    : (isTreasure ? "<#38BDF8>Tesoro" : "<#CBD5E1>Normal"));

                double price = holder.tab == TabMode.REMOVE
                    ? ArcaneDisenchantMath.computeRemoveCost(e.normalizedKey(), e.level(), e.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg)
                    : ArcaneDisenchantMath.computeExtractCost(holder.extractTier, e.normalizedKey(), e.level(), e.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg);

                List<String> lore = new ArrayList<>();
                lore.add("<#94A3B8>Tipo: " + tierTag);
                if (holder.tab == TabMode.REMOVE) {
                    lore.add("<#CBD5E1>Costo al eliminar: <#FACC15>" + TextUtil.formatSoles(price));
                } else {
                    lore.add("<#CBD5E1>Modalidad: <#C084FC>" + tierDisplayName(holder.extractTier));
                    lore.add("<#CBD5E1>Costo al extraer: " + (price <= 0.0 ? "<#4ADE80>GRATIS (0 S/)" : "<#FACC15>" + TextUtil.formatSoles(price)));
                }
                if (discountPct > 0 && price > 0.0) {
                    lore.add("<#4ADE80>Incluye -" + discountPct + "% de descuento de oficio");
                }
                lore.add(isSelected ? "<#4ADE80>✓ Seleccionado" : "<#38BDF8>▸ Clic para seleccionar");

                inv.setItem(slot, makeItem(
                    iconMat,
                    (isSelected ? "<#FACC15><bold>▸ " : "<#E2E8F0>") + name,
                    lore,
                    isSelected
                ));
                holder.slotToEnchantKey.put(slot, e.normalizedKey());
            } else {
                inv.setItem(slot, makeItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), false));
            }
        }

        if (holder.tab == TabMode.REMOVE) {
            renderRemoveSection(inv, holder, source, validSingleSource, selected, sorcLvl, bsLvl, cfg, balance);
        } else {
            renderExtractSection(inv, holder, source, validSingleSource, sourceIsBook, entries.size(), selected, sorcLvl, bsLvl, cfg, balance);
        }
    }

    private void renderRemoveSection(
        Inventory inv,
        DisenchantHolder holder,
        ItemStack source,
        boolean validSingleSource,
        EnchantEntry selected,
        int sorcLvl,
        int bsLvl,
        PricingConfig cfg,
        double balance
    ) {
        inv.setItem(SLOT_REMOVE_LABEL, makeItem(
            Material.PAPER,
            "<#CBD5E1>Coloca tu ítem o libro →",
            List.of("<#94A3B8>Solo 1 unidad por operación."),
            false
        ));

        if (!validSingleSource || selected == null) {
            inv.setItem(SLOT_REMOVE_ARROW, makeItem(Material.ARROW, "<#94A3B8>Vista previa", List.of("<#94A3B8>Coloca un ítem encantado."), false));
            inv.setItem(SLOT_REMOVE_PREVIEW, makeItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<#94A3B8>Resultado", List.of(), false));
            inv.setItem(SLOT_CONFIRM, makeItem(
                Material.RED_STAINED_GLASS_PANE,
                "<#F87171>Coloca un ítem encantado",
                List.of("<#94A3B8>Pon 1 equipo o libro en el slot vacío."),
                false
            ));
            return;
        }

        boolean isCurse = selected.enchant().isCursed() || ArcaneDisenchantMath.isCurseKey(selected.normalizedKey());
        double cost = ArcaneDisenchantMath.computeRemoveCost(
            selected.normalizedKey(), selected.level(), selected.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg
        );
        String enchName = OverchargedBookFactory.formatEnchantmentDisplay(selected.enchant(), selected.level());
        boolean canAfford = cost <= 0.0 || balance >= cost;

        inv.setItem(SLOT_REMOVE_ARROW, makeItem(
            Material.ARROW,
            "<#C084FC>Eliminar <#FACC15>" + enchName,
            List.of("<#CBD5E1>Costo: <#FACC15>" + TextUtil.formatSoles(cost)),
            false
        ));

        ItemStack preview = buildItemWithoutEnchant(source, selected.enchant());
        inv.setItem(SLOT_REMOVE_PREVIEW, preview);

        List<String> confirmLore = new ArrayList<>();
        confirmLore.add("<#CBD5E1>Se eliminará: <#F87171>" + enchName);
        confirmLore.add("<#CBD5E1>Costo total: <#FACC15>" + TextUtil.formatSoles(cost));
        if (source.getType() == Material.ENCHANTED_BOOK && readEnchantEntries(source).size() == 1) {
            confirmLore.add("<#FACC15>⚠ Es el último encantamiento: quedará como libro normal.");
        }
        if (canAfford) {
            confirmLore.add("<#4ADE80>▸ Clic para confirmar y eliminar");
            inv.setItem(SLOT_CONFIRM, makeItem(Material.LIME_WOOL, "<#4ADE80><bold>✓ Confirmar Eliminación", confirmLore, true));
        } else {
            confirmLore.add("<#F87171>✖ Saldo insuficiente (Tienes " + TextUtil.formatSoles(balance) + ")");
            inv.setItem(SLOT_CONFIRM, makeItem(Material.RED_STAINED_GLASS_PANE, "<#F87171><bold>✖ Saldo Insuficiente", confirmLore, false));
        }
    }

    private void renderExtractSection(
        Inventory inv,
        DisenchantHolder holder,
        ItemStack source,
        boolean validSingleSource,
        boolean sourceIsBook,
        int enchantCount,
        EnchantEntry selected,
        int sorcLvl,
        int bsLvl,
        PricingConfig cfg,
        double balance
    ) {
        inv.setItem(SLOT_EXTRACT_PLUS, makeItem(
            Material.YELLOW_STAINED_GLASS_PANE,
            "<#FACC15>+ Libro en blanco →",
            List.of("<#94A3B8>Coloca un Libro normal a la derecha."),
            false
        ));

        // Tier buttons
        renderTierButton(inv, SLOT_TIER_SACRIFICE, ExtractTier.SACRIFICE, holder.extractTier,
            sourceIsBook, enchantCount, selected, sorcLvl, bsLvl, cfg);
        renderTierButton(inv, SLOT_TIER_STANDARD, ExtractTier.STANDARD, holder.extractTier,
            sourceIsBook, enchantCount, selected, sorcLvl, bsLvl, cfg);
        renderTierButton(inv, SLOT_TIER_SURGICAL, ExtractTier.SURGICAL, holder.extractTier,
            sourceIsBook, enchantCount, selected, sorcLvl, bsLvl, cfg);

        ItemStack blankBook = inv.getItem(SLOT_EXTRACT_BOOK);
        boolean hasBlankBook = blankBook != null && blankBook.getType() == Material.BOOK && blankBook.getAmount() >= 1;

        if (!validSingleSource || selected == null) {
            inv.setItem(SLOT_EXTRACT_ARROW, makeItem(Material.ARROW, "<#94A3B8>Vista previa", List.of("<#94A3B8>Coloca origen y libro."), false));
            inv.setItem(SLOT_EXTRACT_PREVIEW_BOOK, makeItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<#94A3B8>Libro extraído", List.of(), false));
            inv.setItem(SLOT_EXTRACT_PREVIEW_SOURCE, makeItem(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<#94A3B8>Estado del origen", List.of(), false));
            inv.setItem(SLOT_CONFIRM, makeItem(
                Material.RED_STAINED_GLASS_PANE,
                "<#F87171>Coloca un ítem o libro encantado",
                List.of("<#94A3B8>Slot izquierdo: origen · Slot derecho: libro normal."),
                false
            ));
            return;
        }

        boolean isCurse = selected.enchant().isCursed() || ArcaneDisenchantMath.isCurseKey(selected.normalizedKey());
        double cost = ArcaneDisenchantMath.computeExtractCost(
            holder.extractTier, selected.normalizedKey(), selected.level(), selected.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg
        );
        String enchName = OverchargedBookFactory.formatEnchantmentDisplay(selected.enchant(), selected.level());
        boolean canAfford = cost <= 0.0 || balance >= cost;
        boolean tierAllowed = ArcaneDisenchantMath.isExtractTierAllowed(holder.extractTier, sourceIsBook, enchantCount);

        inv.setItem(SLOT_EXTRACT_ARROW, makeItem(
            Material.ARROW,
            "<#C084FC>Extraer <#FACC15>" + enchName,
            List.of(
                "<#CBD5E1>Modalidad: <#C084FC>" + tierDisplayName(holder.extractTier),
                "<#CBD5E1>Costo: " + (cost <= 0.0 ? "<#4ADE80>GRATIS (0 S/)" : "<#FACC15>" + TextUtil.formatSoles(cost))
            ),
            false
        ));

        inv.setItem(SLOT_EXTRACT_PREVIEW_BOOK, buildExtractedBook(selected.enchant(), selected.level()));

        ItemStack resultingSource = switch (holder.extractTier) {
            case SACRIFICE -> makeItem(Material.BARRIER, "<#F87171><bold>Origen destruido", List.of("<#94A3B8>El ítem/libro origen desaparecerá."), false);
            case STANDARD -> buildStrippedItem(source);
            case SURGICAL -> buildItemWithoutEnchant(source, selected.enchant());
        };
        inv.setItem(SLOT_EXTRACT_PREVIEW_SOURCE, resultingSource);

        List<String> confirmLore = new ArrayList<>();
        confirmLore.add("<#CBD5E1>Extraer: <#38BDF8>" + enchName);
        confirmLore.add("<#CBD5E1>Modalidad: <#C084FC>" + tierDisplayName(holder.extractTier));
        confirmLore.add("<#CBD5E1>Costo total: " + (cost <= 0.0 ? "<#4ADE80>GRATIS (0 S/)" : "<#FACC15>" + TextUtil.formatSoles(cost)));

        if (!tierAllowed) {
            confirmLore.add("<#F87171>✖ Modalidad no disponible para este origen.");
            inv.setItem(SLOT_CONFIRM, makeItem(Material.RED_STAINED_GLASS_PANE, "<#F87171><bold>✖ Modalidad Inválida", confirmLore, false));
        } else if (!hasBlankBook) {
            confirmLore.add("<#F87171>✖ Coloca un Libro normal en el slot derecho.");
            inv.setItem(SLOT_CONFIRM, makeItem(Material.RED_STAINED_GLASS_PANE, "<#F87171><bold>✖ Falta Libro en Blanco", confirmLore, false));
        } else if (!canAfford) {
            confirmLore.add("<#F87171>✖ Saldo insuficiente (Tienes " + TextUtil.formatSoles(balance) + ")");
            inv.setItem(SLOT_CONFIRM, makeItem(Material.RED_STAINED_GLASS_PANE, "<#F87171><bold>✖ Saldo Insuficiente", confirmLore, false));
        } else {
            confirmLore.add("<#4ADE80>▸ Clic para confirmar y extraer");
            inv.setItem(SLOT_CONFIRM, makeItem(Material.LIME_WOOL, "<#4ADE80><bold>✓ Confirmar Extracción", confirmLore, true));
        }
    }

    private void renderTierButton(
        Inventory inv,
        int slot,
        ExtractTier tier,
        ExtractTier currentTier,
        boolean sourceIsBook,
        int enchantCount,
        EnchantEntry selected,
        int sorcLvl,
        int bsLvl,
        PricingConfig cfg
    ) {
        boolean allowed = enchantCount == 0 || ArcaneDisenchantMath.isExtractTierAllowed(tier, sourceIsBook, enchantCount);
        boolean active = tier == currentTier && allowed;

        Material mat;
        String title;
        String desc;
        switch (tier) {
            case SACRIFICE -> {
                mat = allowed ? Material.FLINT_AND_STEEL : Material.GRAY_DYE;
                title = "Sacrificio (Gratis)";
                desc = "Destruye el origen y rescata 1 libro.";
            }
            case STANDARD -> {
                mat = allowed ? Material.IRON_INGOT : Material.GRAY_DYE;
                title = "Estándar (Conserva Limpio)";
                desc = "Conserva el ítem sin otros encantamientos.";
            }
            case SURGICAL -> {
                mat = allowed ? Material.AMETHYST_SHARD : Material.GRAY_DYE;
                title = "Quirúrgica (Conserva Resto)";
                desc = "Conserva el origen con los demás encantamientos.";
            }
            default -> throw new IllegalStateException();
        }

        List<String> lore = new ArrayList<>();
        lore.add("<#CBD5E1>" + desc);
        if (selected != null && allowed) {
            boolean isCurse = selected.enchant().isCursed() || ArcaneDisenchantMath.isCurseKey(selected.normalizedKey());
            double cost = ArcaneDisenchantMath.computeExtractCost(
                tier, selected.normalizedKey(), selected.level(), selected.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg
            );
            lore.add("<#CBD5E1>Costo: " + (cost <= 0.0 ? "<#4ADE80>0 S/ (Gratis)" : "<#FACC15>" + TextUtil.formatSoles(cost)));
        }
        if (!allowed) {
            if (tier == ExtractTier.STANDARD && sourceIsBook) {
                lore.add("<#F87171>✖ No aplica a libros encantados.");
            } else if (tier == ExtractTier.SURGICAL && enchantCount < 2) {
                lore.add("<#F87171>✖ Requiere 2 o más encantamientos.");
            }
        } else {
            lore.add(active ? "<#4ADE80>✓ Modalidad activa" : "<#38BDF8>▸ Clic para seleccionar");
        }

        inv.setItem(slot, makeItem(
            mat,
            (active ? "<#FACC15><bold>▸ " : (allowed ? "<#E2E8F0>" : "<#94A3B8>")) + title,
            lore,
            active
        ));
    }

    // ==================== EVENTOS DE INVENTARIO ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof DisenchantHolder)) {
            return;
        }
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < GUI_SIZE) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof DisenchantHolder holder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        ClickType click = event.getClick();
        if (click == ClickType.DOUBLE_CLICK || click == ClickType.NUMBER_KEY || click == ClickType.SWAP_OFFHAND) {
            event.setCancelled(true);
            return;
        }

        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) return;

        // Bottom inventory
        if (rawSlot >= GUI_SIZE) {
            if (event.isShiftClick()) {
                event.setCancelled(true);
                handleShiftClickFromBottom(player, holder, event.getCurrentItem(), event.getSlot());
                Bukkit.getScheduler().runTask(plugin, () -> refreshGui(player, holder));
            }
            return;
        }

        // Interactive slots inside GUI
        if (isInteractiveSlot(holder.tab, rawSlot)) {
            ItemStack cursor = event.getCursor();
            if (rawSlot == sourceSlot(holder.tab)) {
                if (cursor != null && !cursor.getType().isAir() && cursor.getAmount() > 1) {
                    event.setCancelled(true);
                    player.sendMessage(TextUtil.msg("<#F87171>✖ Coloca solo 1 ítem en el slot de origen."));
                    return;
                }
            } else if (holder.tab == TabMode.EXTRACT && rawSlot == SLOT_EXTRACT_BOOK) {
                if (cursor != null && !cursor.getType().isAir() && cursor.getType() != Material.BOOK) {
                    event.setCancelled(true);
                    player.sendMessage(TextUtil.msg("<#F87171>✖ Este slot solo acepta Libros en blanco."));
                    return;
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> refreshGui(player, holder));
            return;
        }

        // Non-interactive button slots
        event.setCancelled(true);

        if (rawSlot == SLOT_CLOSE) {
            player.closeInventory();
            return;
        }
        if (rawSlot == SLOT_TAB_REMOVE && holder.tab != TabMode.REMOVE) {
            switchTab(player, holder, TabMode.REMOVE);
            return;
        }
        if (rawSlot == SLOT_TAB_EXTRACT && holder.tab != TabMode.EXTRACT) {
            switchTab(player, holder, TabMode.EXTRACT);
            return;
        }
        if (rawSlot == SLOT_TAB_ANVIL) {
            holder.internalSwitching = true;
            returnInputItems(player, holder);
            openSessions.remove(player.getUniqueId(), holder);
            unlimitedAnvil.openArcaneAnvil(player);
            return;
        }

        String pickedKey = holder.slotToEnchantKey.get(rawSlot);
        if (pickedKey != null) {
            holder.selectedEnchantKey = pickedKey;
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.45f, 1.25f);
            refreshGui(player, holder);
            return;
        }

        if (holder.tab == TabMode.EXTRACT) {
            ExtractTier clickedTier = switch (rawSlot) {
                case SLOT_TIER_SACRIFICE -> ExtractTier.SACRIFICE;
                case SLOT_TIER_STANDARD -> ExtractTier.STANDARD;
                case SLOT_TIER_SURGICAL -> ExtractTier.SURGICAL;
                default -> null;
            };
            if (clickedTier != null) {
                ItemStack src = holder.inventory.getItem(SLOT_EXTRACT_SOURCE);
                boolean srcOk = src != null && !src.getType().isAir() && src.getAmount() == 1;
                boolean isBook = srcOk && src.getType() == Material.ENCHANTED_BOOK;
                int count = srcOk ? readEnchantEntries(src).size() : 0;
                if (count == 0 || ArcaneDisenchantMath.isExtractTierAllowed(clickedTier, isBook, count)) {
                    holder.extractTier = clickedTier;
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.45f, 1.1f);
                    refreshGui(player, holder);
                } else {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.5f, 1.0f);
                }
                return;
            }
        }

        if (rawSlot == SLOT_CONFIRM) {
            if (holder.tab == TabMode.REMOVE) {
                executeRemove(player, holder);
            } else {
                executeExtract(player, holder);
            }
        }
    }

    private void handleShiftClickFromBottom(Player player, DisenchantHolder holder, ItemStack clicked, int bottomSlot) {
        if (clicked == null || clicked.getType().isAir()) return;

        if (holder.tab == TabMode.EXTRACT && clicked.getType() == Material.BOOK) {
            ItemStack current = holder.inventory.getItem(SLOT_EXTRACT_BOOK);
            if (current == null || current.getType().isAir()) {
                holder.inventory.setItem(SLOT_EXTRACT_BOOK, clicked.clone());
                player.getInventory().setItem(bottomSlot, null);
                return;
            }
            if (current.getType() == Material.BOOK && current.getAmount() < current.getMaxStackSize()) {
                int add = Math.min(clicked.getAmount(), current.getMaxStackSize() - current.getAmount());
                current.setAmount(current.getAmount() + add);
                holder.inventory.setItem(SLOT_EXTRACT_BOOK, current);
                int left = clicked.getAmount() - add;
                player.getInventory().setItem(bottomSlot, left > 0 ? cloneWithAmount(clicked, left) : null);
                return;
            }
        }

        if (!readEnchantEntries(clicked).isEmpty() && clicked.getAmount() == 1) {
            int dstSlot = sourceSlot(holder.tab);
            ItemStack currentSrc = holder.inventory.getItem(dstSlot);
            if (currentSrc == null || currentSrc.getType().isAir()) {
                holder.inventory.setItem(dstSlot, clicked.clone());
                player.getInventory().setItem(bottomSlot, null);
            }
        }
    }

    private void switchTab(Player player, DisenchantHolder oldHolder, TabMode targetTab) {
        oldHolder.internalSwitching = true;
        ItemStack carrySource = null;
        ItemStack extraBook = null;

        int oldSrcSlot = sourceSlot(oldHolder.tab);
        ItemStack src = oldHolder.inventory.getItem(oldSrcSlot);
        if (src != null && !src.getType().isAir()) {
            carrySource = src.clone();
            oldHolder.inventory.setItem(oldSrcSlot, null);
        }

        if (oldHolder.tab == TabMode.EXTRACT) {
            ItemStack book = oldHolder.inventory.getItem(SLOT_EXTRACT_BOOK);
            if (book != null && !book.getType().isAir()) {
                extraBook = book.clone();
                oldHolder.inventory.setItem(SLOT_EXTRACT_BOOK, null);
            }
        }

        if (extraBook != null) {
            giveOrDrop(player, extraBook);
        }

        oldHolder.itemsReturned = true;
        openSessions.remove(player.getUniqueId(), oldHolder);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.5f, 1.15f);
        openGuiInternal(player, targetTab, oldHolder.blockLocation, carrySource, oldHolder.extractTier);
    }

    // ==================== EJECUCIÓN ====================

    private void executeRemove(Player player, DisenchantHolder holder) {
        ItemStack source = holder.inventory.getItem(SLOT_REMOVE_SOURCE);
        if (source == null || source.getType().isAir() || source.getAmount() != 1) {
            player.sendMessage(TextUtil.msg("<#F87171>✖ Coloca un único ítem o libro encantado."));
            return;
        }
        List<EnchantEntry> entries = readEnchantEntries(source);
        EnchantEntry selected = findByKey(entries, holder.selectedEnchantKey);
        if (selected == null) {
            player.sendMessage(TextUtil.msg("<#F87171>✖ Selecciona un encantamiento para eliminar."));
            return;
        }

        int sorcLvl = getJobLevelSafe(player.getUniqueId(), JobManager.SORCERER_JOB_ID);
        int bsLvl = getJobLevelSafe(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        PricingConfig cfg = plugin.economyConfig().arcaneDisenchantPricing();
        boolean isCurse = selected.enchant().isCursed() || ArcaneDisenchantMath.isCurseKey(selected.normalizedKey());
        double cost = ArcaneDisenchantMath.computeRemoveCost(
            selected.normalizedKey(), selected.level(), selected.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg
        );

        if (cost > 0.0) {
            if (!plugin.eco().has(player, cost)) {
                player.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas <#FACC15>" + TextUtil.formatSoles(cost) + "<#F87171>."));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.5f, 1.0f);
                return;
            }
            if (!plugin.eco().withdraw(player, cost)) {
                player.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo procesar el pago."));
                return;
            }
            if (plugin.tinka() != null) {
                plugin.tinka().recordServiceFee(player, cost);
            }
        }

        ItemStack updated = buildItemWithoutEnchant(source, selected.enchant());
        holder.inventory.setItem(SLOT_REMOVE_SOURCE, updated);
        holder.selectedEnchantKey = null;

        String enchName = OverchargedBookFactory.formatEnchantmentDisplay(selected.enchant(), selected.level());
        Location fxLoc = fxLocation(player, holder.blockLocation);
        fxLoc.getWorld().playSound(fxLoc, Sound.BLOCK_GRINDSTONE_USE, SoundCategory.BLOCKS, 0.8f, 1.15f);
        spawnArcaneParticles(fxLoc);

        player.sendMessage(TextUtil.msg(
            "<#4ADE80>✓ Eliminaste <#FACC15>" + enchName + " <#CBD5E1>por <#FACC15>" + TextUtil.formatSoles(cost) + "<#CBD5E1>."
        ));
        refreshGui(player, holder);
    }

    private void executeExtract(Player player, DisenchantHolder holder) {
        ItemStack source = holder.inventory.getItem(SLOT_EXTRACT_SOURCE);
        if (source == null || source.getType().isAir() || source.getAmount() != 1) {
            player.sendMessage(TextUtil.msg("<#F87171>✖ Coloca un único ítem o libro encantado."));
            return;
        }
        ItemStack blankBook = holder.inventory.getItem(SLOT_EXTRACT_BOOK);
        if (blankBook == null || blankBook.getType() != Material.BOOK || blankBook.getAmount() < 1) {
            player.sendMessage(TextUtil.msg("<#F87171>✖ Coloca al menos 1 Libro en blanco en el slot derecho."));
            return;
        }
        List<EnchantEntry> entries = readEnchantEntries(source);
        EnchantEntry selected = findByKey(entries, holder.selectedEnchantKey);
        if (selected == null) {
            player.sendMessage(TextUtil.msg("<#F87171>✖ Selecciona un encantamiento para extraer."));
            return;
        }

        boolean sourceIsBook = source.getType() == Material.ENCHANTED_BOOK;
        if (!ArcaneDisenchantMath.isExtractTierAllowed(holder.extractTier, sourceIsBook, entries.size())) {
            player.sendMessage(TextUtil.msg("<#F87171>✖ Esa modalidad no está permitida para este objeto."));
            return;
        }

        int sorcLvl = getJobLevelSafe(player.getUniqueId(), JobManager.SORCERER_JOB_ID);
        int bsLvl = getJobLevelSafe(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        PricingConfig cfg = plugin.economyConfig().arcaneDisenchantPricing();
        boolean isCurse = selected.enchant().isCursed() || ArcaneDisenchantMath.isCurseKey(selected.normalizedKey());
        double cost = ArcaneDisenchantMath.computeExtractCost(
            holder.extractTier, selected.normalizedKey(), selected.level(), selected.enchant().getMaxLevel(), isCurse, sorcLvl, bsLvl, cfg
        );

        if (cost > 0.0) {
            if (!plugin.eco().has(player, cost)) {
                player.sendMessage(TextUtil.msg("<#F87171>✖ Necesitas <#FACC15>" + TextUtil.formatSoles(cost) + "<#F87171>."));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.5f, 1.0f);
                return;
            }
            if (!plugin.eco().withdraw(player, cost)) {
                player.sendMessage(TextUtil.msg("<#F87171>✖ No se pudo procesar el pago."));
                return;
            }
            if (plugin.tinka() != null) {
                plugin.tinka().recordServiceFee(player, cost);
            }
        }

        // Consume 1 blank book
        if (blankBook.getAmount() <= 1) {
            holder.inventory.setItem(SLOT_EXTRACT_BOOK, null);
        } else {
            blankBook.setAmount(blankBook.getAmount() - 1);
            holder.inventory.setItem(SLOT_EXTRACT_BOOK, blankBook);
        }

        // Update source according to selected tier
        switch (holder.extractTier) {
            case SACRIFICE -> holder.inventory.setItem(SLOT_EXTRACT_SOURCE, null);
            case STANDARD -> holder.inventory.setItem(SLOT_EXTRACT_SOURCE, buildStrippedItem(source));
            case SURGICAL -> holder.inventory.setItem(SLOT_EXTRACT_SOURCE, buildItemWithoutEnchant(source, selected.enchant()));
        }

        ItemStack extractedBook = buildExtractedBook(selected.enchant(), selected.level());
        giveOrDrop(player, extractedBook);
        holder.selectedEnchantKey = null;

        String enchName = OverchargedBookFactory.formatEnchantmentDisplay(selected.enchant(), selected.level());
        Location fxLoc = fxLocation(player, holder.blockLocation);
        fxLoc.getWorld().playSound(fxLoc, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.BLOCKS, 0.9f, 1.1f);
        fxLoc.getWorld().playSound(fxLoc, Sound.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.4f, 1.3f);
        spawnArcaneParticles(fxLoc);

        String costText = cost <= 0.0 ? "<#4ADE80>GRATIS" : "<#FACC15>" + TextUtil.formatSoles(cost);
        player.sendMessage(TextUtil.msg(
            "<#4ADE80>✓ Extrajiste <#38BDF8>" + enchName + " <#CBD5E1>(" + tierDisplayName(holder.extractTier)
                + ") · Costo: " + costText + "<#CBD5E1>."
        ));
        refreshGui(player, holder);
    }

    // ==================== CIERRE SEGURO Y SHUTDOWN ====================

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof DisenchantHolder holder)) return;
        if (holder.internalSwitching) return;
        if (event.getPlayer() instanceof Player player) {
            returnInputItems(player, holder);
            openSessions.remove(player.getUniqueId(), holder);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        DisenchantHolder holder = openSessions.remove(player.getUniqueId());
        if (holder != null) {
            returnInputItems(player, holder);
        }
    }

    public void shutdown() {
        for (Map.Entry<UUID, DisenchantHolder> entry : openSessions.entrySet()) {
            DisenchantHolder holder = entry.getValue();
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) {
                returnInputItems(p, holder);
            }
        }
        openSessions.clear();
    }

    private void returnInputItems(Player player, DisenchantHolder holder) {
        if (holder == null || holder.inventory == null) return;
        synchronized (holder) {
            if (holder.itemsReturned) return;
            holder.itemsReturned = true;

            List<ItemStack> toReturn = new ArrayList<>();
            int[] slots = holder.tab == TabMode.REMOVE
                ? new int[]{SLOT_REMOVE_SOURCE}
                : new int[]{SLOT_EXTRACT_SOURCE, SLOT_EXTRACT_BOOK};

            for (int slot : slots) {
                ItemStack stack = holder.inventory.getItem(slot);
                if (stack != null && !stack.getType().isAir()) {
                    toReturn.add(stack.clone());
                    holder.inventory.setItem(slot, null);
                }
            }
            for (ItemStack item : toReturn) {
                giveOrDrop(player, item);
            }
        }
    }

    // ==================== HELPERS ====================

    private static int sourceSlot(TabMode tab) {
        return tab == TabMode.REMOVE ? SLOT_REMOVE_SOURCE : SLOT_EXTRACT_SOURCE;
    }

    private static boolean isInteractiveSlot(TabMode tab, int rawSlot) {
        if (tab == TabMode.REMOVE) {
            return rawSlot == SLOT_REMOVE_SOURCE;
        }
        return rawSlot == SLOT_EXTRACT_SOURCE || rawSlot == SLOT_EXTRACT_BOOK;
    }

    private static List<EnchantEntry> readEnchantEntries(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return List.of();
        }
        Map<Enchantment, Integer> map;
        if (item.getType() == Material.ENCHANTED_BOOK && item.getItemMeta() instanceof EnchantmentStorageMeta storage) {
            map = storage.getStoredEnchants();
        } else {
            map = item.getEnchantments();
        }
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        List<EnchantEntry> list = new ArrayList<>(map.size());
        for (Map.Entry<Enchantment, Integer> e : map.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) continue;
            list.add(new EnchantEntry(ArcaneDisenchantMath.normalizeKey(e.getKey().getKey().getKey()), e.getKey(), e.getValue()));
        }
        list.sort(Comparator.comparing(EnchantEntry::normalizedKey));
        return list;
    }

    private static EnchantEntry findByKey(List<EnchantEntry> entries, String key) {
        if (key == null || entries.isEmpty()) return null;
        for (EnchantEntry e : entries) {
            if (e.normalizedKey().equals(key)) return e;
        }
        return null;
    }

    private static ItemStack buildExtractedBook(Enchantment ench, int level) {
        if (ArcaneDisenchantMath.isOvercharged(level, ench.getMaxLevel())) {
            return OverchargedBookFactory.createOverchargedBook(ench, level, "Extraído en Mesa de Desencanto Arcano").item();
        }
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        if (book.getItemMeta() instanceof EnchantmentStorageMeta meta) {
            meta.addStoredEnchant(ench, level, true);
            book.setItemMeta(meta);
        }
        return book;
    }

    private static ItemStack buildItemWithoutEnchant(ItemStack source, Enchantment toRemove) {
        ItemStack clone = source.clone();
        if (clone.getType() == Material.ENCHANTED_BOOK && clone.getItemMeta() instanceof EnchantmentStorageMeta storage) {
            storage.removeStoredEnchant(toRemove);
            if (storage.getStoredEnchants().isEmpty()) {
                return new ItemStack(Material.BOOK, 1);
            }
            clone.setItemMeta(storage);
            OverchargedBookFactory.clearOverchargedPdcIfNoOverchargeRemains(clone);
            return clone;
        }
        ItemMeta meta = clone.getItemMeta();
        if (meta != null) {
            meta.removeEnchant(toRemove);
            clone.setItemMeta(meta);
        }
        return clone;
    }

    private static ItemStack buildStrippedItem(ItemStack source) {
        if (source.getType() == Material.ENCHANTED_BOOK) {
            return new ItemStack(Material.BOOK, 1);
        }
        ItemStack clone = source.clone();
        ItemMeta meta = clone.getItemMeta();
        if (meta != null) {
            for (Enchantment ench : new ArrayList<>(meta.getEnchants().keySet())) {
                meta.removeEnchant(ench);
            }
            clone.setItemMeta(meta);
        }
        return clone;
    }

    private static String tierDisplayName(ExtractTier tier) {
        return switch (tier) {
            case SACRIFICE -> "Sacrificio";
            case STANDARD -> "Estándar";
            case SURGICAL -> "Quirúrgica";
        };
    }

    private int getJobLevelSafe(UUID uuid, String jobId) {
        return plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, jobId) : 0;
    }

    private static ItemStack makeItem(Material mat, String nameMm, List<String> loreMm, boolean glint) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm("<!i>" + nameMm));
            if (loreMm != null && !loreMm.isEmpty()) {
                meta.lore(loreMm.stream().map(s -> TextUtil.mm("<!i>" + s)).toList());
            }
            if (glint) {
                meta.setEnchantmentGlintOverride(true);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack cloneWithAmount(ItemStack item, int amount) {
        ItemStack c = item.clone();
        c.setAmount(amount);
        return c;
    }

    private static void giveOrDrop(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) return;
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        if (!overflow.isEmpty()) {
            World w = player.getWorld();
            Location loc = player.getLocation();
            for (ItemStack drop : overflow.values()) {
                w.dropItemNaturally(loc, drop);
            }
        }
    }

    private static Location fxLocation(Player player, Location blockLocation) {
        if (blockLocation != null && blockLocation.getWorld() != null) {
            return blockLocation.clone().add(0.5, 1.05, 0.5);
        }
        return player.getLocation().add(0.0, 1.1, 0.0);
    }

    private static void spawnArcaneParticles(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        loc.getWorld().spawnParticle(Particle.ENCHANT, loc, 26, 0.45, 0.35, 0.45, 0.6);
        loc.getWorld().spawnParticle(Particle.PORTAL, loc, 12, 0.3, 0.25, 0.3, 0.25);
    }

    private static ImmutableBlockState getCustomBlockStateSafe(Block b) {
        try {
            if (!CraftEngineBlocks.isCustomBlock(b)) {
                return null;
            }
            return CraftEngineBlocks.getCustomBlockState(b);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
