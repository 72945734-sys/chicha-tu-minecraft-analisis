package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyGeneticsMath.CrossOutcome;
import com.elfr8d.chichatuminecraft.botany.BotanyService.CrossPlan;
import com.elfr8d.chichatuminecraft.botany.BotanyService.OperationResult;
import com.elfr8d.chichatuminecraft.botany.BotanyService.SurgeryPlan;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import com.elfr8d.chichatuminecraft.phone.PhoneGuiManager;
import com.elfr8d.chichatuminecraft.phone.PhoneLayoutSpec;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Interfaz celular de 2 pestañas ("Cirugía" y "Cruce") del Laboratorio Genético.
 * Renderiza en las 5 columnas visibles del Celular con Dock persistente (47/49/51)
 * y devolución garantizada de bandejas ante cualquier salida o cierre.
 */
public final class BotanyGuiManager implements Listener {

    public enum TabMode {
        SURGERY,
        CROSS
    }

    private static final NamespacedKey KEY_UI_PLACEHOLDER = new NamespacedKey("ctm", "botany_lab_placeholder");
    private static final int[] TRAY_SLOTS = {
        PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT,
        PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT,
        PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT
    };

    private static final class LabHolder implements InventoryHolder {
        final UUID playerUuid;
        TabMode tab;
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Inventory inv;
        boolean closingHandled;

        LabHolder(UUID playerUuid, TabMode tab) {
            this.playerUuid = playerUuid;
            this.tab = tab;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final ChichaTuMinecraftCore plugin;
    private final BotanyService service;
    private final Map<UUID, LabHolder> openLabs = new ConcurrentHashMap<>();

    public BotanyGuiManager(ChichaTuMinecraftCore plugin, BotanyService service) {
        this.plugin = plugin;
        this.service = service;
    }

    public void openLab(Player p) {
        if (p == null || !AuthBridge.isAuthenticated(p)) {
            return;
        }
        int farmerLevel = plugin.jobs().getJobLevel(p.getUniqueId(), BotanyService.FARMER_JOB_ID);
        int minLevel = plugin.economyConfig() != null ? plugin.economyConfig().botanyMinLevelForLab() : 1;
        if (!BotanyService.hasLabAccess(farmerLevel, minLevel)) {
            p.sendMessage(TextUtil.msg("<#F87171>🔒 Necesitas el oficio <#FACC15>Agricultor Nv." + minLevel
                + " <#F87171>para abrir el Laboratorio Genético."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            plugin.gui().openJobs(p);
            return;
        }

        LabHolder existing = openLabs.remove(p.getUniqueId());
        if (existing != null && !existing.closingHandled) {
            existing.closingHandled = true;
            returnTrayItems(p, existing);
        }

        plugin.phoneGui().pushScreenHistory(p, PhoneLayoutSpec.PhoneScreen.BOTANY_LAB);
        LabHolder holder = new LabHolder(p.getUniqueId(), TabMode.SURGERY);
        holder.inv = PhoneGuiManager.createPhoneInventory(holder, "ctm:gui_cel_app");
        openLabs.put(p.getUniqueId(), holder);

        renderLab(p, holder);
        p.openInventory(holder.inv);
    }

    public void onPlayerQuit(UUID uuid) {
        if (uuid == null) return;
        LabHolder holder = openLabs.remove(uuid);
        if (holder != null && !holder.closingHandled) {
            holder.closingHandled = true;
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                returnTrayItems(p, holder);
            }
        }
    }

    public void stop() {
        for (Map.Entry<UUID, LabHolder> entry : new ArrayList<>(openLabs.entrySet())) {
            LabHolder holder = openLabs.remove(entry.getKey());
            if (holder != null && !holder.closingHandled) {
                holder.closingHandled = true;
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null) {
                    returnTrayItems(p, holder);
                    if (p.getOpenInventory().getTopInventory().getHolder() == holder) {
                        p.closeInventory();
                    }
                }
            }
        }
    }

    // ==================== RENDERIZADO ====================

    private void renderLab(Player p, LabHolder holder) {
        Inventory inv = holder.inv;
        inv.clear();
        holder.actions.clear();

        boolean surgeryTab = holder.tab == TabMode.SURGERY;

        // Cabecera (slots 2, 4, 6)
        setButton(holder, PhoneLayoutSpec.BOTANY_TAB_SURGERY_SLOT, ItemUtil.buildGuiIcon(
            null,
            surgeryTab ? Material.LIME_DYE : Material.GRAY_DYE,
            (surgeryTab ? "<#4ADE80><bold>● Cirugía Genética</bold>" : "<#94A3B8>Cirugía Genética"),
            List.of(
                "<#CBD5E1>1 Semilla + Catalizador + S/",
                "<#94A3B8>Debilita bajones, potencia o purifica",
                surgeryTab ? "<#4ADE80>✔ Pestaña activa" : "<#38BDF8>▸ Clic para cambiar a Cirugía"
            )
        ), e -> switchTab(p, holder, TabMode.SURGERY));

        setButton(holder, PhoneLayoutSpec.BOTANY_STATUS_SLOT, buildFarmerStatusIcon(p), null);

        setButton(holder, PhoneLayoutSpec.BOTANY_TAB_CROSS_SLOT, ItemUtil.buildGuiIcon(
            null,
            !surgeryTab ? Material.LIGHT_BLUE_DYE : Material.GRAY_DYE,
            (!surgeryTab ? "<#38BDF8><bold>● Cruce Genético</bold>" : "<#94A3B8>Cruce Genético"),
            List.of(
                "<#CBD5E1>Semilla A + Semilla B + Catalizador",
                "<#94A3B8>Genera Semilla C (reinicia a 0/3)",
                !surgeryTab ? "<#38BDF8>✔ Pestaña activa" : "<#38BDF8>▸ Clic para cambiar a Cruce"
            )
        ), e -> switchTab(p, holder, TabMode.CROSS));

        // Bandejas vacías iniciales
        if (surgeryTab) {
            setPlaceholder(inv, PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT, Material.GREEN_STAINED_GLASS_PANE,
                "<#4ADE80><bold>Bandeja: Semilla</bold>",
                List.of("<#CBD5E1>Haz clic en tu <#4ADE80>Semilla <#CBD5E1>abajo", "<#94A3B8>para insertarla aquí."));
            setPlaceholder(inv, PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT, Material.CYAN_STAINED_GLASS_PANE,
                "<#38BDF8><bold>Bandeja: Catalizador</bold>",
                List.of("<#CBD5E1>Haz clic abajo en un catalizador:", "<#94A3B8>Diamante, Cobalto, Titanio, Netherita,", "<#94A3B8>Tungsteno, Osmio o Iridio."));
        } else {
            setPlaceholder(inv, PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT, Material.GREEN_STAINED_GLASS_PANE,
                "<#4ADE80><bold>Bandeja: Semilla A</bold>",
                List.of("<#CBD5E1>Haz clic en la primera <#4ADE80>Semilla", "<#94A3B8>en tu inventario inferior."));
            setPlaceholder(inv, PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT, Material.CYAN_STAINED_GLASS_PANE,
                "<#38BDF8><bold>Catalizador (Opcional)</bold>",
                List.of("<#CBD5E1>Mejora la probabilidad de cepa Pura:", "<#94A3B8>Diamante, Cobalto, Titanio, Netherita,", "<#94A3B8>Osmio o Iridio."));
            setPlaceholder(inv, PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT, Material.GREEN_STAINED_GLASS_PANE,
                "<#4ADE80><bold>Bandeja: Semilla B</bold>",
                List.of("<#CBD5E1>Haz clic en la segunda <#4ADE80>Semilla", "<#94A3B8>en tu inventario inferior."));
        }

        // Dock persistente (47, 49, 51) devolviendo bandejas antes de navegar
        plugin.phoneGui().mountExternalNavBar(
            inv,
            holder.actions,
            p,
            PhoneLayoutSpec.PhoneScreen.BOTANY_LAB,
            () -> {
                if (!holder.closingHandled) {
                    holder.closingHandled = true;
                    openLabs.remove(p.getUniqueId(), holder);
                    returnTrayItems(p, holder);
                }
            }
        );

        refreshDynamicPanels(p, holder);
    }

    private void refreshDynamicPanels(Player p, LabHolder holder) {
        Inventory inv = holder.inv;
        EconomyConfig eco = plugin.economyConfig();
        int farmerLevel = plugin.jobs().getJobLevel(p.getUniqueId(), BotanyService.FARMER_JOB_ID);
        int minLevel = eco != null ? eco.botanyMinLevelForLab() : 1;
        boolean enabled = eco != null && eco.botanyEnabled();
        double balance = plugin.eco().getBalance(p);

        setButton(holder, PhoneLayoutSpec.BOTANY_STATUS_SLOT, buildFarmerStatusIcon(p), null);

        if (holder.tab == TabMode.SURGERY) {
            ItemStack seedItem = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT));
            ItemStack catItem = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT));

            BotanyGenome seed = seedItem != null ? BotanyMetadata.readGenome(seedItem).orElse(null) : null;
            Optional<BotanyCatalyst.Surgery> catOpt = catItem != null
                ? BotanyService.resolveSurgeryCatalyst(ItemUtil.getCustomId(catItem), catItem.getType().name())
                : Optional.empty();

            BotanyCatalyst.Surgery cat = catOpt.orElse(null);
            int catAmt = catItem != null ? catItem.getAmount() : 0;
            double baseCost = (eco != null && cat != null) ? eco.botanySurgeryCost(cat) : (cat != null ? cat.defaultCostSoles() : 0.0);
            int maxEdits = eco != null ? eco.botanyMaxSurgeriesPerSeed() : BotanyGenome.MAX_EDITS;

            SurgeryPlan plan = BotanyService.evaluateSurgeryPlan(
                enabled, farmerLevel, minLevel, seed, p.getUniqueId(), cat, catAmt, maxEdits, baseCost, balance
            );

            setButton(holder, PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT, ItemUtil.buildGuiIcon(
                null,
                plan.valid() ? Material.BOOK : Material.PAPER,
                "<#FACC15><bold>Vista Previa — Cirugía</bold>",
                plan.previewLines()
            ), null);

            List<String> ctaLore = new ArrayList<>();
            if (plan.valid()) {
                ctaLore.add("<#4ADE80>✔ Todo listo para operar");
                ctaLore.add("<#CBD5E1>Costo final: <#FACC15>" + PhoneLayoutSpec.formatSolesPlain(plan.finalCostSoles()));
                ctaLore.add("<#4ADE80>▸ Clic para ejecutar Cirugía");
            } else {
                ctaLore.add("<#F87171>✖ " + plan.message());
            }
            setButton(holder, PhoneLayoutSpec.BOTANY_SURGERY_CTA_SLOT, ItemUtil.buildGuiIcon(
                null,
                plan.valid() ? Material.NETHER_STAR : Material.RED_CONCRETE,
                plan.valid() ? "<#4ADE80><bold>Ejecutar Cirugía</bold>" : "<#F87171><bold>No Disponible</bold>",
                ctaLore
            ), e -> handleSurgeryClick(p, holder));
            return;
        }

        // Pestaña Cruce
        ItemStack seedItemA = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT));
        ItemStack catItem = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT));
        ItemStack seedItemB = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT));

        BotanyGenome genA = seedItemA != null ? BotanyMetadata.readGenome(seedItemA).orElse(null) : null;
        BotanyGenome genB = seedItemB != null ? BotanyMetadata.readGenome(seedItemB).orElse(null) : null;
        BotanyCatalyst.Cross cat = BotanyCatalyst.Cross.NONE;
        int catAmt = 0;
        if (catItem != null) {
            Optional<BotanyCatalyst.Cross> resolved = BotanyService.resolveCrossCatalyst(
                ItemUtil.getCustomId(catItem), catItem.getType().name()
            );
            if (resolved.isPresent()) {
                cat = resolved.get();
                catAmt = catItem.getAmount();
            }
        }
        double baseCost = eco != null ? eco.botanyCrossCost(cat) : cat.defaultCostSoles();
        double mutChance = eco != null ? eco.botanyWildMutationChance() : BotanyGeneticsMath.DEFAULT_WILD_MUTATION_CHANCE;

        CrossPlan plan = BotanyService.evaluateCrossPlan(
            enabled, farmerLevel, minLevel, genA, genB, p.getUniqueId(), cat, catAmt, baseCost, mutChance, balance
        );

        setButton(holder, PhoneLayoutSpec.BOTANY_CROSS_PREVIEW_SLOT, ItemUtil.buildGuiIcon(
            null,
            plan.valid() ? Material.BOOK : Material.PAPER,
            "<#38BDF8><bold>Vista Previa — Cruce</bold>",
            plan.previewLines()
        ), null);

        List<String> ctaLore = new ArrayList<>();
        if (plan.valid()) {
            ctaLore.add("<#4ADE80>✔ Cepas listas para cruzar");
            ctaLore.add("<#CBD5E1>Costo final: <#FACC15>" + PhoneLayoutSpec.formatSolesPlain(plan.finalCostSoles()));
            ctaLore.add("<#4ADE80>▸ Clic para cruzar Semillas");
        } else {
            ctaLore.add("<#F87171>✖ " + plan.message());
        }
        setButton(holder, PhoneLayoutSpec.BOTANY_CROSS_CTA_SLOT, ItemUtil.buildGuiIcon(
            null,
            plan.valid() ? Material.NETHER_STAR : Material.RED_CONCRETE,
            plan.valid() ? "<#38BDF8><bold>Cruzar Semillas</bold>" : "<#F87171><bold>No Disponible</bold>",
            ctaLore
        ), e -> handleCrossClick(p, holder));
    }

    // ==================== ACCIONES ====================

    private void switchTab(Player p, LabHolder holder, TabMode target) {
        plugin.phoneGui().tapSound(p);
        if (holder.tab == target) {
            return;
        }
        returnTrayItems(p, holder);
        holder.tab = target;
        renderLab(p, holder);
    }

    private void handleSurgeryClick(Player p, LabHolder holder) {
        Inventory inv = holder.inv;
        ItemStack seedItem = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT));
        ItemStack catItem = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT));

        OperationResult res = service.executeSurgery(p, seedItem, catItem);
        if (!res.success()) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendActionBar(TextUtil.mm("<#F87171>" + res.message()));
            refreshDynamicPanels(p, holder);
            return;
        }

        syncConsumedTraySlot(inv, PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT, seedItem, true, TabMode.SURGERY);
        syncConsumedTraySlot(inv, PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT, catItem, false, TabMode.SURGERY);

        playOperationFeedback(p, res);
        refreshDynamicPanels(p, holder);
    }

    private void handleCrossClick(Player p, LabHolder holder) {
        Inventory inv = holder.inv;
        ItemStack seedA = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT));
        ItemStack catItem = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT));
        ItemStack seedB = getRealTrayItem(inv.getItem(PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT));

        OperationResult res = service.executeCross(p, seedA, seedB, catItem);
        if (!res.success()) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            p.sendActionBar(TextUtil.mm("<#F87171>" + res.message()));
            refreshDynamicPanels(p, holder);
            return;
        }

        syncConsumedTraySlot(inv, PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT, seedA, true, TabMode.CROSS);
        syncConsumedTraySlot(inv, PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT, catItem, false, TabMode.CROSS);
        syncConsumedTraySlot(inv, PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT, seedB, true, TabMode.CROSS);

        playOperationFeedback(p, res);
        refreshDynamicPanels(p, holder);
    }

    private void playOperationFeedback(Player p, OperationResult res) {
        p.sendMessage(TextUtil.msg(res.message()));
        BotanyVisualTier tier = res.newTier();
        if (tier == BotanyVisualTier.PREMIUM || tier == BotanyVisualTier.PURE_RELIC) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.25f);
        } else if (tier == BotanyVisualTier.WITHERED || res.crossOutcome() == CrossOutcome.CURSED) {
            p.playSound(p.getLocation(), Sound.BLOCK_NETHER_WART_BREAK, 0.9f, 0.7f);
        } else {
            p.playSound(p.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.85f, 1.15f);
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
        }
    }

    // ==================== EVENTOS INVENTARIO (ANTI-DUPE) ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof LabHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p) || !p.getUniqueId().equals(holder.playerUuid)) {
            return;
        }

        int raw = event.getRawSlot();
        Inventory top = holder.inv;

        // Clic en inventario inferior del jugador: insertar semilla o catalizador
        if (raw >= PhoneLayoutSpec.INVENTORY_SIZE) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) {
                return;
            }
            handleBottomInventoryClick(p, holder, event, clicked);
            return;
        }

        if (raw < 0) {
            return;
        }

        // Clic en bandeja superior con ítem real: devolver al jugador
        if (isTraySlotForTab(raw, holder.tab)) {
            ItemStack inTray = getRealTrayItem(top.getItem(raw));
            if (inTray != null) {
                resetTraySlotToPlaceholder(top, raw, holder.tab);
                ItemUtil.giveOrDrop(p, inTray);
                plugin.phoneGui().tapSound(p);
                refreshDynamicPanels(p, holder);
                return;
            }
        }

        Consumer<InventoryClickEvent> action = holder.actions.get(raw);
        if (action != null) {
            action.accept(event);
        }
    }

    private void handleBottomInventoryClick(Player p, LabHolder holder, InventoryClickEvent event, ItemStack clicked) {
        Inventory top = holder.inv;
        if (BotanyCropManager.isSeedItem(clicked)) {
            Optional<BotanyGenome> genOpt = BotanyMetadata.readGenome(clicked);
            if (genOpt.isEmpty()) {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
                p.sendActionBar(TextUtil.mm("<#F87171>Semilla sin datos genéticos válidos."));
                return;
            }
            if (!BotanyService.isOwnedByOrWild(genOpt.get(), p.getUniqueId())) {
                String owner = genOpt.get().breederName().isBlank() ? "otro cultivador" : genOpt.get().breederName();
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
                p.sendActionBar(TextUtil.mm("<#F87171>Genética desconocida: solo <#FACC15>" + owner + " <#F87171>puede manipular esta cepa."));
                return;
            }

            int targetSlot = -1;
            if (getRealTrayItem(top.getItem(PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT)) == null) {
                targetSlot = PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT;
            } else if (holder.tab == TabMode.CROSS
                && getRealTrayItem(top.getItem(PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT)) == null) {
                targetSlot = PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT;
            }

            if (targetSlot < 0) {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
                p.sendActionBar(TextUtil.mm("<#FACC15>La bandeja de semillas ya está ocupada."));
                return;
            }

            ItemStack single = clicked.clone();
            single.setAmount(1);
            top.setItem(targetSlot, single);
            decrementOrClearBottomSlot(event, clicked, 1);
            plugin.phoneGui().tapSound(p);
            refreshDynamicPanels(p, holder);
            return;
        }

        String customId = ItemUtil.getCustomId(clicked);
        String matName = clicked.getType().name();
        boolean validCatalyst = holder.tab == TabMode.SURGERY
            ? BotanyService.resolveSurgeryCatalyst(customId, matName).isPresent()
            : BotanyService.resolveCrossCatalyst(customId, matName).isPresent();
        if (!validCatalyst) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
            p.sendActionBar(TextUtil.mm("<#F87171>Solo puedes insertar semillas o catalizadores válidos."));
            return;
        }

        ItemStack existingCat = getRealTrayItem(top.getItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT));
        if (existingCat == null) {
            top.setItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT, clicked.clone());
            event.setCurrentItem(null);
            plugin.phoneGui().tapSound(p);
            refreshDynamicPanels(p, holder);
            return;
        }

        if (existingCat.isSimilar(clicked) && existingCat.getAmount() < existingCat.getMaxStackSize()) {
            int space = existingCat.getMaxStackSize() - existingCat.getAmount();
            int move = Math.min(space, clicked.getAmount());
            existingCat.setAmount(existingCat.getAmount() + move);
            top.setItem(PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT, existingCat);
            decrementOrClearBottomSlot(event, clicked, move);
            plugin.phoneGui().tapSound(p);
            refreshDynamicPanels(p, holder);
            return;
        }

        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.75f, 1.0f);
        p.sendActionBar(TextUtil.mm("<#FACC15>Ya hay otro catalizador en la bandeja."));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof LabHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof LabHolder holder)) {
            return;
        }
        if (holder.closingHandled) {
            return;
        }
        holder.closingHandled = true;
        openLabs.remove(holder.playerUuid, holder);
        if (event.getPlayer() instanceof Player p) {
            returnTrayItems(p, holder);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        onPlayerQuit(event.getPlayer().getUniqueId());
    }

    // ==================== HELPERS INTERNOS ====================

    private ItemStack buildFarmerStatusIcon(Player p) {
        EconomyConfig eco = plugin.economyConfig();
        int farmerLevel = plugin.jobs().getJobLevel(p.getUniqueId(), BotanyService.FARMER_JOB_ID);
        int activeCrops = plugin.botanyRepo() != null ? plugin.botanyRepo().countActiveGeneticCrops(p.getUniqueId()) : 0;
        int maxCrops = eco != null
            ? BotanyGeneticsMath.maxActiveCropsForFarmerLevel(
                farmerLevel,
                eco.botanySlotsBase(),
                eco.botanySlotsPerLevel(),
                eco.botanyLevel10BonusSlots(),
                eco.botanyMaxActiveCropsCap()
            )
            : BotanyGeneticsMath.maxActiveCropsForFarmerLevel(farmerLevel);
        boolean discount = BotanyGeneticsMath.labDiscountRateForFarmerLevel(farmerLevel) > 0.0;

        return ItemUtil.buildGuiIcon("ctm:app_botany", Material.FERN,
            "<#4ADE80><bold>Laboratorio Genético</bold>",
            List.of(
                "<#CBD5E1>Oficio: <#FACC15>Agricultor Nv." + farmerLevel,
                "<#CBD5E1>Plantas genéticas: <#4ADE80>" + activeCrops + " / " + maxCrops,
                "<#CBD5E1>Descuento Lab: " + (discount ? "<#4ADE80>-5% en S/" : "<#94A3B8>0% (Nv.3+ da -5%)"),
                "<#94A3B8>Clic en tu inventario para insertar/retirar."
            ));
    }

    private void returnTrayItems(Player p, LabHolder holder) {
        if (p == null || holder == null || holder.inv == null) {
            return;
        }
        for (int slot : TRAY_SLOTS) {
            ItemStack item = getRealTrayItem(holder.inv.getItem(slot));
            if (item != null) {
                holder.inv.setItem(slot, null);
                ItemUtil.giveOrDrop(p, item);
            }
        }
    }

    private static void decrementOrClearBottomSlot(InventoryClickEvent event, ItemStack clicked, int used) {
        int remaining = clicked.getAmount() - used;
        if (remaining <= 0) {
            event.setCurrentItem(null);
        } else {
            ItemStack updated = clicked.clone();
            updated.setAmount(remaining);
            event.setCurrentItem(updated);
        }
    }

    private void syncConsumedTraySlot(Inventory inv, int slot, ItemStack stack, boolean isSeed, TabMode tab) {
        if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
            resetTraySlotToPlaceholder(inv, slot, tab);
        } else {
            inv.setItem(slot, stack);
        }
    }

    private void resetTraySlotToPlaceholder(Inventory inv, int slot, TabMode tab) {
        if (slot == PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT) {
            setPlaceholder(inv, slot, Material.GREEN_STAINED_GLASS_PANE,
                tab == TabMode.SURGERY ? "<#4ADE80><bold>Bandeja: Semilla</bold>" : "<#4ADE80><bold>Bandeja: Semilla A</bold>",
                List.of("<#CBD5E1>Haz clic en una <#4ADE80>Semilla <#CBD5E1>abajo."));
        } else if (slot == PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT) {
            setPlaceholder(inv, slot, Material.CYAN_STAINED_GLASS_PANE,
                tab == TabMode.SURGERY ? "<#38BDF8><bold>Bandeja: Catalizador</bold>" : "<#38BDF8><bold>Catalizador (Opcional)</bold>",
                List.of("<#CBD5E1>Haz clic en un catalizador abajo."));
        } else if (slot == PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT && tab == TabMode.CROSS) {
            setPlaceholder(inv, slot, Material.GREEN_STAINED_GLASS_PANE,
                "<#4ADE80><bold>Bandeja: Semilla B</bold>",
                List.of("<#CBD5E1>Haz clic en la segunda <#4ADE80>Semilla <#CBD5E1>abajo."));
        }
    }

    private static boolean isTraySlotForTab(int slot, TabMode tab) {
        if (slot == PhoneLayoutSpec.BOTANY_INPUT_LEFT_SLOT || slot == PhoneLayoutSpec.BOTANY_INPUT_CATALYST_SLOT) {
            return true;
        }
        return tab == TabMode.CROSS && slot == PhoneLayoutSpec.BOTANY_INPUT_RIGHT_SLOT;
    }

    private static void setButton(LabHolder holder, int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
        holder.inv.setItem(slot, item);
        if (handler != null) {
            holder.actions.put(slot, handler);
        } else {
            holder.actions.remove(slot);
        }
    }

    private static void setPlaceholder(Inventory inv, int slot, Material mat, String name, List<String> lore) {
        ItemStack icon = ItemUtil.buildGuiIcon(null, mat, name, lore);
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(KEY_UI_PLACEHOLDER, PersistentDataType.BYTE, (byte) 1);
            icon.setItemMeta(meta);
        }
        inv.setItem(slot, icon);
    }

    private static boolean isPlaceholder(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(KEY_UI_PLACEHOLDER, PersistentDataType.BYTE);
    }

    private static ItemStack getRealTrayItem(ItemStack item) {
        if (item == null || item.getType().isAir() || isPlaceholder(item)) {
            return null;
        }
        return item;
    }
}
