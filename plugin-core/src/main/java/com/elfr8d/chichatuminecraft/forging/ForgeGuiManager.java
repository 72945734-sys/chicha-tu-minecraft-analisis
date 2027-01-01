package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.JobPerksManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * RPG Forge Station (/forja & Shift+Right-Click Anvil), Reforge Tab, and Public Recipe Viewer (/recetas).
 *
 * - Blacksmiths (level >= 1) can forge & reforge custom catalog equipment.
 * - Non-Blacksmiths opening /forja receive a clear notice + direct shortcut to /recetas and /jobs.
 * - All players can freely browse /recetas by Tier and Category.
 */
public final class ForgeGuiManager implements Listener {

    private static final int[] FORGE_GRID = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    private static final int[] VIEWER_GRID = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    private static final int[] REFORGE_PICKER_SLOTS = {10, 11, 12, 13, 14, 15, 16};

    private final ChichaTuMinecraftCore plugin;
    private final ForgeService forgeService;

    public ForgeGuiManager(ChichaTuMinecraftCore plugin, ForgeService forgeService) {
        this.plugin = plugin;
        this.forgeService = forgeService;
    }

    // ==================== PURE HELPERS (JUNIT 5 TESTABLE) ====================

    public static boolean isAnvilMaterialName(String materialName) {
        if (materialName == null) return false;
        String upper = materialName.toUpperCase(Locale.ROOT);
        return "ANVIL".equals(upper) || "CHIPPED_ANVIL".equals(upper) || "DAMAGED_ANVIL".equals(upper);
    }

    public static String formatPercent(double probability) {
        return String.format(Locale.US, "%.1f%%", Math.max(0.0, probability * 100.0));
    }

    // ==================== GUI CHASSIS ====================

    private static final class ForgeHolder implements InventoryHolder {
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }

        void set(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
            if (slot < 0 || slot >= inv.getSize()) return;
            inv.setItem(slot, item);
            if (handler != null) {
                actions.put(slot, handler);
            }
        }
    }

    private ForgeHolder createGui(int size, String titleMm) {
        ForgeHolder holder = new ForgeHolder();
        holder.inv = Bukkit.createInventory(holder, size, TextUtil.mm(titleMm));
        ItemStack filler = createFiller(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < size; i++) {
            holder.inv.setItem(i, filler);
        }
        return holder;
    }

    private static ItemStack createFiller(Material material) {
        ItemStack pane = new ItemStack(material);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.mm(" "));
            pane.setItemMeta(meta);
        }
        return pane;
    }

    private static ItemStack withGlint(ItemStack item, boolean glint) {
        if (item == null || item.getType().isAir()) return item;
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setEnchantmentGlintOverride(glint);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void tapSound(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.25f);
    }

    private void errSound(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
    }

    // ==================== EVENTS ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ForgeHolder holder)) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getInventory().getSize()) return;
        Consumer<InventoryClickEvent> action = holder.actions.get(event.getRawSlot());
        if (action != null) {
            action.accept(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ForgeHolder) {
            event.setCancelled(true);
        }
    }

    /**
     * Shift + Right-Click on any Anvil (ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL) opens the Forge Station.
     * Deliberately omits ignoreCancelled = true per Paper 26.3 rules and guards via AuthBridge.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvilShiftRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null || !isAnvilMaterialName(block.getType().name())) return;

        Player player = event.getPlayer();
        if (!player.isSneaking()) return;
        if (!AuthBridge.isAuthenticated(player)) return;

        event.setCancelled(true);
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_PLACE, 0.55f, 1.25f);
        openForgeHome(player);
    }

    // ==================== ENTRY POINTS ====================

    public void openForgeHome(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (lvl <= 0) {
            openBlacksmithLockedScreen(p);
        } else {
            openForgeStation(p, ForgeTier.EARLY);
        }
    }

    public void openForgeReforgeEntry(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (lvl <= 0) {
            openBlacksmithLockedScreen(p);
        } else {
            openReforgeMenu(p, null, false);
        }
    }

    public void openForgeCommissionsEntry(Player p) {
        int lvl = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (lvl <= 0) {
            openBlacksmithLockedScreen(p);
        } else {
            openCommissionsMenu(p, null);
        }
    }

    // ==================== NON-BLACKSMITH LOCKED SCREEN ====================

    private void openBlacksmithLockedScreen(Player p) {
        ForgeHolder gui = createGui(27, "<#FACC15><bold>⚒ Estación de Forja RPG</bold>");
        Map<String, DatabaseManager.JobData> jobs = plugin.db().getPlayerJobs(p.getUniqueId());
        long basicAt3 = JobManager.countBasicJobsAtLevel(jobs, JobManager.BLACKSMITH_REQUIRED_BASIC_LEVEL);
        boolean canUnlock = JobManager.canUnlockBlacksmith(jobs);

        gui.set(11, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8><bold>📖 Visor de Recetas (/recetas)</bold>",
            List.of(
                "<#CBD5E1>Consulta todas las armas, armaduras",
                "<#CBD5E1>y herramientas forjables, materiales,",
                "<#CBD5E1>tarifas en S/ y efectos posibles.",
                "",
                "<#4ADE80>▸ Clic para abrir /recetas"
            )),
            e -> { tapSound(p); openRecipeViewer(p, null, null, 0); });

        gui.set(13, ItemUtil.buildGuiIcon(null, Material.ANVIL,
            "<#F87171><bold>✖ Oficio Herrero Requerido</bold>",
            List.of(
                "<#CBD5E1>Solo jugadores con el oficio <#FACC15>Herrero",
                "<#CBD5E1>pueden ejecutar forjas y reforjas.",
                "",
                "<#94A3B8>Requisito para desbloquear Herrero:",
                "<#CBD5E1>• " + JobManager.BLACKSMITH_REQUIRED_BASIC_JOBS + " oficios base en Nv."
                    + JobManager.BLACKSMITH_REQUIRED_BASIC_LEVEL + ": "
                    + (canUnlock ? "<#4ADE80>" : "<#F87171>") + basicAt3 + "/" + JobManager.BLACKSMITH_REQUIRED_BASIC_JOBS,
                "<#CBD5E1>• Desbloqueo inicial: <#FACC15>1,500 S/",
                "",
                "<#94A3B8>Cualquier jugador puede usar equipo",
                "<#94A3B8>forjado y consultar <#38BDF8>/recetas<#94A3B8>."
            )), null);

        gui.set(15, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.IRON_PICKAXE,
            "<#FACC15><bold>⚒ Ir a Oficios (/jobs)</bold>",
            List.of(
                "<#CBD5E1>Desbloquea o sube de nivel tus",
                "<#CBD5E1>oficios para convertirte en Herrero.",
                "",
                "<#4ADE80>▸ Clic para abrir /jobs"
            )),
            e -> { tapSound(p); plugin.gui().openJobs(p); });

        gui.set(22, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 1. ESTACIÓN DE FORJA (POR TIER) ====================

    public void openForgeStation(Player p, ForgeTier selectedTier) {
        int blacksmithLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (blacksmithLevel <= 0) {
            openBlacksmithLockedScreen(p);
            return;
        }
        ForgeTier tier = selectedTier != null ? selectedTier : ForgeTier.EARLY;
        ForgeHolder gui = createGui(54, "<#FACC15><bold>⚒ Estación de Forja</bold> <#94A3B8>· " + tier.colorTag() + tier.displayName());

        Map<ForgeRarity, Double> baseOdds = JobPerksManager.computeBlacksmithRarityOdds(blacksmithLevel, 0.0);
        String balanceStr = TextUtil.formatSoles(plugin.eco().getBalance(p));

        // Slot 0: Blacksmith profile summary
        gui.set(0, ItemUtil.buildGuiIcon(null, Material.SMITHING_TABLE,
            "<#FACC15><bold>Herrero Nv." + blacksmithLevel + "</bold>",
            List.of(
                "<#CBD5E1>Saldo actual: <#4ADE80>" + balanceStr,
                "",
                "<#94A3B8>Probabilidades base (sin catalizador):",
                rarityOddsLine(ForgeRarity.COMUN, baseOdds),
                rarityOddsLine(ForgeRarity.RARO, baseOdds),
                rarityOddsLine(ForgeRarity.EPICO, baseOdds),
                rarityOddsLine(ForgeRarity.UNICO, baseOdds)
            )), null);

        // Slots 2, 3, 4: Tier tabs
        mountTierTab(gui, 2, ForgeTier.EARLY, Material.IRON_INGOT, tier == ForgeTier.EARLY, p);
        mountTierTab(gui, 3, ForgeTier.MID, Material.DIAMOND, tier == ForgeTier.MID, p);
        mountTierTab(gui, 4, ForgeTier.LATE, Material.NETHERITE_INGOT, tier == ForgeTier.LATE, p);

        // Slot 5: Armor Trims Evolution & Transfer Station
        gui.set(5, ItemUtil.buildGuiIcon(null, Material.AMETHYST_CLUSTER,
            "<#E879F9><bold>✦ Trims Arcanos</bold>",
            List.of(
                "<#CBD5E1>Evoluciona tus Armor Trims para ganar",
                "<#CBD5E1>hasta <#4ADE80>+48% Resistencia Mágica <#CBD5E1>y",
                "<#CBD5E1>activar <#E879F9>runas brillantes flotantes<#CBD5E1>.",
                "<#94A3B8>También traspasa Trims desde Netherite.",
                "<#38BDF8>▸ Clic para abrir Trims Arcanos"
            )),
            e -> { tapSound(p); if (plugin.armorTrims() != null) plugin.armorTrims().openTrimMenu(p, tier); });

        // Slot 6: Reforge Mode button
        List<ForgeService.ReforgablePiece> reforgables = forgeService.detectReforgablePieces(p);
        gui.set(6, withGlint(ItemUtil.buildGuiIcon(null, Material.ANVIL,
            "<#C084FC><bold>✦ Modo Reforja</bold>",
            List.of(
                "<#CBD5E1>Vuelve a sortear rareza y efecto",
                "<#CBD5E1>de tus piezas <#FACC15>ctm: <#CBD5E1>al <#4ADE80>40% <#CBD5E1>del costo.",
                "<#94A3B8>Conserva 100% de encantamientos (+1).",
                "",
                "<#CBD5E1>Piezas detectadas: " + (reforgables.isEmpty() ? "<#94A3B8>0" : "<#4ADE80>" + reforgables.size()),
                "<#38BDF8>▸ Clic para abrir Reforja"
            )), !reforgables.isEmpty()),
            e -> { tapSound(p); openReforgeMenu(p, null, false); });

        // Slot 7: Daily Blacksmith Commissions shortcut
        if (plugin.blacksmithCommissions() != null && plugin.economyConfig().blacksmithCommissionsEnabled()) {
            var dailyComms = plugin.blacksmithCommissions().getDailyCommissions();
            var claimedSlots = plugin.blacksmithCommissions().getClaimedSlots(p.getUniqueId());
            int readyCount = 0;
            for (BlacksmithCommission c : dailyComms) {
                if (!claimedSlots.contains(c.slotIndex())
                    && plugin.blacksmithCommissions().findBestMatchingCandidate(p, c).isPresent()) {
                    readyCount++;
                }
            }
            gui.set(7, withGlint(ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK,
                "<#FACC15><bold>📜 Encargos Diarios</bold>",
                List.of(
                    "<#CBD5E1>Completados hoy: <#4ADE80>" + claimedSlots.size() + " <#64748B>/ <#FACC15>" + dailyComms.size(),
                    "<#CBD5E1>Listos para entregar: " + (readyCount > 0 ? "<#4ADE80>" + readyCount : "<#94A3B8>0"),
                    "<#94A3B8>5 pedidos ordenados de mayor a menor pago",
                    "<#94A3B8>Encantos ≥ pedidos · Pago según durabilidad",
                    "<#4ADE80>▸ Clic para abrir /forja encargos"
                )), readyCount > 0),
                e -> { tapSound(p); openCommissionsMenu(p, null); });
        }

        // Slot 8: Public Recipe Viewer shortcut
        gui.set(8, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8><bold>📖 Visor de Recetas</bold>",
            List.of(
                "<#CBD5E1>Consulta el catálogo completo,",
                "<#CBD5E1>filtros por categoría y efectos.",
                "<#4ADE80>▸ Clic para abrir /recetas"
            )),
            e -> { tapSound(p); openRecipeViewer(p, tier, null, 0); });

        // Clear grid inner slots before populating recipes
        ItemStack innerBg = createFiller(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot : FORGE_GRID) {
            gui.inv.setItem(slot, innerBg);
        }

        List<ForgeRecipe> recipes = ForgeRecipeCatalog.byTier(tier);
        for (int i = 0; i < Math.min(FORGE_GRID.length, recipes.size()); i++) {
            ForgeRecipe recipe = recipes.get(i);
            boolean levelOk = recipe.canCraftAtLevel(blacksmithLevel);
            boolean hasBase = forgeService.findBasePieceSlot(p, recipe) >= 0;
            boolean hasMoney = plugin.eco().has(p, recipe.costSoles());

            List<String> lore = new ArrayList<>();
            lore.add("<#94A3B8>" + recipe.tier().displayName() + " · " + recipe.category().displayName() + " · " + recipe.roleTag());
            lore.add("");
            lore.add((levelOk ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Herrero Nv." + recipe.minBlacksmithLevel());
            lore.add((hasBase ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Base: <#CBD5E1>" + ForgeService.friendlyItemName(recipe.requiredBaseItemId()));
            lore.add((hasMoney ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Tarifa: <#FACC15>" + TextUtil.formatSoles(recipe.costSoles()));
            if (recipe.isStyleConversion()) {
                lore.add("<#C084FC>✦ Cambio de estilo Eclipse (sin materiales extra)");
                lore.add("<#94A3B8>Conserva encantamientos, rareza y clase.");
            } else if (recipe.hasCatalyst()) {
                lore.add("<#38BDF8>✦ Catalizador opc.: <#CBD5E1>" + ForgeService.friendlyItemName(recipe.catalystId())
                    + " (+" + formatPercent(recipe.catalystRarityBonus()) + ")");
            }
            lore.add("");
            lore.add(recipe.isStyleConversion() ? "<#C084FC>▸ Clic para convertir estilo" : "<#FACC15>▸ Clic para ver detalles y forjar");

            ItemStack icon = ItemUtil.buildGuiIcon(
                recipe.resultCustomId(),
                fallbackMaterialFor(recipe),
                (levelOk ? tier.colorTag() : "<#F87171>") + "<bold>" + recipe.displayName() + "</bold>",
                lore
            );
            gui.set(FORGE_GRID[i], icon, e -> { tapSound(p); openForgeDetail(p, recipe, false); });
        }

        // Footer bar
        gui.set(45, ItemUtil.buildGuiIcon(null, Material.ENCHANTED_BOOK,
            "<#38BDF8><bold>ℹ Encantamientos & Yunque</bold>",
            List.of(
                "<#CBD5E1>Todos los encantamientos de la pieza",
                "<#CBD5E1>base vanilla (incluyendo <#FACC15>+1 sobrecargados<#CBD5E1>)",
                "<#CBD5E1>se transfieren intactos al forjar.",
                "",
                "<#94A3B8>Atajo: Shift + Clic Der. en cualquier Yunque."
            )), null);

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        int pending = plugin.db().getPendingRewards(p.getUniqueId()).size();
        gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_boss", Material.ENDER_CHEST,
            "<#FACC15><bold>Buzón (/recompensas)</bold>",
            List.of(
                "<#CBD5E1>Si tu inventario está lleno al forjar,",
                "<#CBD5E1>la pieza se guarda aquí sin perderse.",
                "<#94A3B8>Pendientes: <#FACC15>" + pending
            )),
            e -> { tapSound(p); plugin.gui().openRecompensas(p); });

        p.openInventory(gui.inv);
    }

    private void mountTierTab(ForgeHolder gui, int slot, ForgeTier tabTier, Material mat, boolean active, Player p) {
        int count = ForgeRecipeCatalog.byTier(tabTier).size();
        ItemStack icon = withGlint(ItemUtil.buildGuiIcon(null, mat,
            tabTier.colorTag() + "<bold>Tier " + tabTier.displayName() + "</bold>" + (active ? " <#4ADE80>(Activo)" : ""),
            List.of(
                "<#CBD5E1>" + tabTier.ladderLabel(),
                "<#94A3B8>Recetas: <#FACC15>" + count + " <#94A3B8>· Rec. Nv." + tabTier.recommendedMinLevel() + "+",
                active ? "<#4ADE80>✓ Seleccionado" : "<#38BDF8>▸ Clic para ver Tier " + tabTier.displayName()
            )), active);
        gui.set(slot, icon, e -> { tapSound(p); openForgeStation(p, tabTier); });
    }

    // ==================== 2. DETALLE DE RECETA Y EJECUCIÓN DE FORJA ====================

    public void openForgeDetail(Player p, ForgeRecipe recipe, boolean useCatalyst) {
        int blacksmithLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (blacksmithLevel <= 0) {
            openBlacksmithLockedScreen(p);
            return;
        }
        boolean activeCatalyst = useCatalyst && recipe.hasCatalyst();
        ForgeHolder gui = createGui(54, "<#FACC15><bold>⚒ Forjar:</bold> " + recipe.tier().colorTag() + recipe.displayName());

        // Slot 4: Target piece preview
        gui.set(4, ItemUtil.buildGuiIcon(recipe.resultCustomId(), fallbackMaterialFor(recipe),
            recipe.tier().colorTag() + "<bold>" + recipe.displayName() + "</bold>",
            List.of(
                "<#94A3B8>" + recipe.tier().displayName() + " · " + recipe.category().displayName() + " · " + recipe.roleTag(),
                "<#CBD5E1>Nivel requerido: " + (recipe.canCraftAtLevel(blacksmithLevel) ? "<#4ADE80>" : "<#F87171>")
                    + "Herrero Nv." + recipe.minBlacksmithLevel() + " <#94A3B8>(tienes Nv." + blacksmithLevel + ")",
                "<#CBD5E1>XP base de Forja: <#38BDF8>+" + String.format(Locale.US, "%.0f", recipe.forgeXpReward()) + " XP",
                "<#94A3B8>ID CraftEngine: " + recipe.resultCustomId()
            )), null);

        // Slot 19: Base piece inspection (Iridium custom piece for style conversion, or vanilla base)
        int baseSlot = forgeService.findBasePieceSlot(p, recipe);
        List<String> baseLore = new ArrayList<>();
        baseLore.add("<#CBD5E1>Requerido: <#FACC15>" + ForgeService.friendlyItemName(recipe.requiredBaseItemId()));
        if (baseSlot >= 0) {
            ItemStack baseItem = p.getInventory().getStorageContents()[baseSlot];
            boolean inHand = baseSlot == p.getInventory().getHeldItemSlot();
            baseLore.add("<#4ADE80>✔ Detectada <#94A3B8>(" + (inHand ? "Mano Principal" : "Inventario #" + (baseSlot + 1)) + ")");
            if (recipe.isStyleConversion() && baseItem != null) {
                var rOpt = ForgeMetadata.getRarity(baseItem);
                var fxOpt = ForgeMetadata.getEffect(baseItem);
                int fxTier = ForgeMetadata.getEffectTier(baseItem);
                if (rOpt.isPresent()) {
                    baseLore.add("<#CBD5E1>Rareza a conservar: " + rOpt.get().colorTag() + rOpt.get().displayName());
                }
                if (fxOpt.isPresent() && fxTier > 0) {
                    baseLore.add("<#CBD5E1>Efecto a conservar: <#38BDF8>" + fxOpt.get().displayName() + " " + ForgeEffect.romanTier(fxTier));
                }
            }
            if (baseItem != null && !baseItem.getEnchantments().isEmpty()) {
                baseLore.add("");
                baseLore.add("<#38BDF8>Encantamientos a conservar (" + baseItem.getEnchantments().size() + "):");
                if (ForgeService.hasOverchargedEnchantment(baseItem)) {
                    baseLore.add("<#FACC15>★ Incluye sobrecargados (+1) — ¡100% preservados!");
                }
                int shown = 0;
                for (Map.Entry<Enchantment, Integer> en : baseItem.getEnchantments().entrySet()) {
                    if (shown++ >= 5) {
                        baseLore.add("<#94A3B8>  ... y " + (baseItem.getEnchantments().size() - 5) + " más");
                        break;
                    }
                    boolean over = en.getValue() > en.getKey().getMaxLevel();
                    baseLore.add((over ? "<#FACC15>• " : "<#CBD5E1>• ")
                        + formatEnchantKey(en.getKey()) + " " + en.getValue() + (over ? " (+1)" : ""));
                }
            } else {
                baseLore.add("<#94A3B8>Sin encantamientos (puedes encantarla antes).");
            }
            baseLore.add("");
            baseLore.add("<#94A3B8>Tip: sostén en tu mano principal la pieza");
            baseLore.add("<#94A3B8>exacta que deseas " + (recipe.isStyleConversion() ? "convertir." : "mejorar."));
        } else {
            baseLore.add("<#F87171>✖ No encontrada en tu inventario.");
            baseLore.add(recipe.hasCustomBase()
                ? "<#94A3B8>Debe ser: <#CBD5E1>" + ForgeService.friendlyItemName(recipe.requiredBaseItemId()) + "."
                : "<#94A3B8>Debe ser una pieza vanilla (no custom).");
        }
        Material basePreviewMat = Material.matchMaterial(recipe.baseVanillaMaterialName());
        gui.set(19, ItemUtil.buildGuiIcon(
            recipe.hasCustomBase() ? recipe.baseCustomId() : null,
            basePreviewMat != null ? basePreviewMat : Material.IRON_SWORD,
            (baseSlot >= 0 ? "<#4ADE80>" : "<#F87171>") + (recipe.hasCustomBase() ? "<bold>1. Pieza Base (Custom)</bold>" : "<bold>1. Pieza Base Vanilla</bold>"),
            baseLore), null);

        // Slot 21: Ingredients & S/ Cost
        Map<String, Integer> required = ForgeService.totalRequiredIngredients(recipe, activeCatalyst);
        Map<String, Integer> available = forgeService.snapshotAvailableCounts(p, recipe, activeCatalyst);
        double balance = plugin.eco().getBalance(p);
        boolean allIngredientsOk = true;
        List<String> ingLore = new ArrayList<>();
        if (required.isEmpty()) {
            ingLore.add("<#4ADE80>✔ Sin materiales extra");
            ingLore.add("<#94A3B8>(solo tarifa de cambio de estilo)");
        } else {
            ingLore.add("<#94A3B8>Materiales requeridos" + (activeCatalyst ? " (incl. catalizador)" : "") + ":");
            for (Map.Entry<String, Integer> req : required.entrySet()) {
                int have = available.getOrDefault(req.getKey(), 0);
                boolean ok = have >= req.getValue();
                if (!ok) allIngredientsOk = false;
                ingLore.add((ok ? "<#4ADE80>✔ " : "<#F87171>✖ ")
                    + ForgeService.friendlyItemName(req.getKey())
                    + " <#94A3B8>(" + have + "/" + req.getValue() + ")");
            }
        }
        boolean moneyOk = balance + 1e-6 >= recipe.costSoles();
        ingLore.add("");
        ingLore.add((moneyOk ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Tarifa: <#FACC15>" + TextUtil.formatSoles(recipe.costSoles()));
        ingLore.add("<#94A3B8>Tu saldo: <#CBD5E1>" + TextUtil.formatSoles(balance));

        gui.set(21, ItemUtil.buildGuiIcon(null, allIngredientsOk && moneyOk ? Material.CHEST : Material.HOPPER,
            (allIngredientsOk && moneyOk ? "<#4ADE80>" : "<#F87171>") + "<bold>2. Ingredientes y Tarifa</bold>",
            ingLore), null);

        // Slot 23: Optional Catalyst Toggle
        boolean isPreservingUpgrade = recipe.isStyleConversion()
            || (recipe.isCustomUpgrade() && ExpandedShulkerMath.tierForCustomId(recipe.resultCustomId()) == 0);
        if (isPreservingUpgrade) {
            gui.set(23, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>3. Sin Catalizador",
                List.of(
                    recipe.isStyleConversion()
                        ? "<#CBD5E1>El cambio de estilo Eclipse"
                        : "<#CBD5E1>Este upgrade directo (ej. Elitras)",
                    "<#CBD5E1>no re-rollea la rareza ni el efecto."
                )), null);
        } else if (recipe.hasCatalyst()) {
            int catHave = forgeService.countIngredientInStorage(p, recipe.catalystId());
            int catNeededIfOn = ForgeService.totalRequiredIngredients(recipe, true).getOrDefault(recipe.catalystId(), 1);
            boolean hasCatalystAvailable = catHave >= catNeededIfOn;
            List<String> catLore = new ArrayList<>();
            catLore.add("<#CBD5E1>Catalizador: <#FACC15>" + ForgeService.friendlyItemName(recipe.catalystId()));
            catLore.add("<#CBD5E1>Estado: " + (activeCatalyst
                ? "<#4ADE80><bold>ACTIVADO</bold>"
                : "<#94A3B8>DESACTIVADO <#4ADE80>(Opcional — no requerido)"));
            catLore.add("<#CBD5E1>Impulso de calidad: <#38BDF8>+" + formatPercent(recipe.catalystRarityBonus()));
            catLore.add("<#94A3B8>En tu inventario: " + (hasCatalystAvailable ? "<#4ADE80>" : "<#94A3B8>")
                + catHave + "/" + catNeededIfOn);
            if (!activeCatalyst && !hasCatalystAvailable) {
                catLore.add("<#94A3B8>Puedes forjar sin catalizador.");
            }
            catLore.add("");
            if (activeCatalyst) {
                catLore.add("<#FACC15>▸ Clic para desactivar catalizador");
            } else if (hasCatalystAvailable) {
                catLore.add("<#FACC15>▸ Clic para activar catalizador");
            } else {
                catLore.add("<#94A3B8>(Necesitas 1× para activarlo)");
            }

            gui.set(23, withGlint(ItemUtil.buildGuiIcon(recipe.catalystId(), Material.AMETHYST_SHARD,
                "<#38BDF8><bold>3. Catalizador Opcional</bold>",
                catLore), activeCatalyst),
                e -> {
                    if (!activeCatalyst && !hasCatalystAvailable) {
                        errSound(p);
                        p.sendMessage(TextUtil.msg("<#38BDF8>ℹ No tienes "
                            + ForgeService.friendlyItemName(recipe.catalystId())
                            + " en tu inventario (" + catHave + "/" + catNeededIfOn
                            + "). Es opcional: puedes forjar sin activarlo."));
                        return;
                    }
                    tapSound(p);
                    openForgeDetail(p, recipe, !activeCatalyst);
                });
        } else {
            gui.set(23, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>3. Sin Catalizador",
                List.of("<#94A3B8>Esta receta no admite catalizador.")), null);
        }

        // Slot 25: Live Rarity Odds OR Preservation Guarantee
        if (isPreservingUpgrade) {
            gui.set(25, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#C084FC><bold>4. Preservación 100%</bold>",
                List.of(
                    "<#4ADE80>✔ Encantamientos (+1 incluidos)",
                    "<#4ADE80>✔ Rareza y efecto de forja (ej. Espinas del Apu)",
                    "<#4ADE80>✔ Clase heredada (Ligera/Pesada/Mágica)",
                    "<#4ADE80>✔ Armor Trim + Evolución e Imbuiciones Arcanas",
                    "<#4ADE80>✔ Durabilidad actual",
                    "",
                    recipe.isStyleConversion()
                        ? "<#94A3B8>Solo cambia el aspecto a Eclipse."
                        : "<#94A3B8>Conserva todo intacto y añade la mejora."
                )), null);
        } else {
            double appliedBonus = activeCatalyst ? recipe.catalystRarityBonus() : 0.0;
            Map<ForgeRarity, Double> liveOdds = JobPerksManager.computeBlacksmithRarityOdds(blacksmithLevel, appliedBonus);
            List<String> oddsLore = new ArrayList<>();
            oddsLore.add("<#94A3B8>Herrero Nv." + blacksmithLevel + (activeCatalyst ? " <#38BDF8>+ Catalizador" : ""));
            oddsLore.add(rarityOddsLine(ForgeRarity.COMUN, liveOdds) + " <#64748B>(Sin efecto)");
            oddsLore.add(rarityOddsLine(ForgeRarity.RARO, liveOdds) + " <#64748B>(Efecto Nv.1)");
            oddsLore.add(rarityOddsLine(ForgeRarity.EPICO, liveOdds) + " <#64748B>(Efecto Nv.2)");
            oddsLore.add(rarityOddsLine(ForgeRarity.UNICO, liveOdds) + " <#FACC15>(Nv.3 · Dorado)");
            oddsLore.add("");
            oddsLore.add("<#FACC15>Efectos posibles (" + recipe.category().displayName() + "):");
            for (ForgeEffect fx : ForgeEffect.forCategory(recipe.category())) {
                oddsLore.add("<#CBD5E1>• <#38BDF8>" + fx.displayName() + " <#94A3B8>- " + fx.description());
            }
            gui.set(25, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#FACC15><bold>4. Rarezas y Efectos en Vivo</bold>",
                oddsLore), null);
        }

        // Slot 40: Primary CTA FORGE / CONVERT
        var eligibilityErr = ForgeService.validateForgeEligibility(
            blacksmithLevel, recipe, baseSlot >= 0, available, activeCatalyst, balance
        );
        if (eligibilityErr.isEmpty()) {
            String ctaTitle = recipe.isStyleConversion()
                ? "<#C084FC><bold>✦ CONVERTIR A " + recipe.displayName().toUpperCase(Locale.ROOT) + "</bold>"
                : "<#4ADE80><bold>⚒ FORJAR " + recipe.displayName().toUpperCase(Locale.ROOT) + "</bold>";
            List<String> ctaLore = recipe.isStyleConversion()
                ? List.of(
                    "<#CBD5E1>Tarifa: <#FACC15>" + TextUtil.formatSoles(recipe.costSoles()),
                    "<#4ADE80>✔ Sin materiales extra.",
                    "<#4ADE80>✔ Conserva 100% atributos, encantamientos y rareza.",
                    "",
                    "<#C084FC>▸ Clic para aplicar estilo Eclipse"
                )
                : List.of(
                    "<#CBD5E1>Tarifa: <#FACC15>" + TextUtil.formatSoles(recipe.costSoles()),
                    "<#CBD5E1>Catalizador: " + (activeCatalyst ? "<#4ADE80>SÍ" : "<#94A3B8>NO"),
                    "<#94A3B8>Preserva 100% encantamientos (+1 incluidos).",
                    "",
                    "<#4ADE80>▸ Clic para ejecutar la forja"
                );
            gui.set(40, withGlint(ItemUtil.buildGuiIcon("ctm:icon_confirm",
                recipe.isStyleConversion() ? Material.AMETHYST_BLOCK : Material.EMERALD_BLOCK,
                ctaTitle, ctaLore), true),
                e -> handleExecuteForge(p, recipe, activeCatalyst));
        } else {
            gui.set(40, ItemUtil.buildGuiIcon(null, Material.RED_CONCRETE,
                "<#F87171><bold>✖ No puedes forjar aún</bold>",
                List.of(
                    "<#F87171>" + eligibilityErr.get(),
                    "",
                    "<#94A3B8>Reúne los requisitos y vuelve a intentar."
                )),
                e -> {
                    errSound(p);
                    p.sendMessage(TextUtil.msg("<#F87171>" + eligibilityErr.get()));
                });
        }

        // Bottom navigation
        gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#CBD5E1>← Volver a Tier " + recipe.tier().displayName(), List.of()),
            e -> { tapSound(p); openForgeStation(p, recipe.tier()); });

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        gui.set(53, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8>Ver en /recetas", List.of("<#94A3B8>Abrir ficha pública de la receta")),
            e -> { tapSound(p); openRecipeViewerDetail(p, recipe, recipe.tier(), null); });

        p.openInventory(gui.inv);
    }

    private void handleExecuteForge(Player p, ForgeRecipe recipe, boolean useCatalyst) {
        ForgeService.ForgeOutcome outcome = forgeService.forge(p, recipe, useCatalyst);
        if (!outcome.success()) {
            errSound(p);
            p.sendMessage(TextUtil.msg("<#F87171>✖ " + outcome.errorMessage()));
            openForgeDetail(p, recipe, useCatalyst);
            return;
        }

        playForgeFanfare(p, outcome.rarity());
        if (recipe.isStyleConversion()) {
            String enchPart = outcome.preservedEnchantments() > 0
                ? " <#38BDF8>(" + outcome.preservedEnchantments() + " encantamiento(s) conservados)"
                : "";
            p.sendMessage(TextUtil.msg("<#C084FC>✦ ¡Convertiste tu pieza a <#FACC15>" + outcome.finalDisplayTitle()
                + "<#C084FC>! <#4ADE80>(100% atributos, rareza y clase preservados)" + enchPart
                + " <#94A3B8>· -" + TextUtil.formatSoles(outcome.solesSpent())));
        } else {
            String rarityText = outcome.rarity().colorTag()
                + (outcome.rarity() == ForgeRarity.UNICO ? "<bold>" : "")
                + outcome.rarity().displayName()
                + (outcome.rarity() == ForgeRarity.UNICO ? "</bold>" : "");
            String effectPart = outcome.effect() != null
                ? " <#94A3B8>· Efecto: " + outcome.rarity().colorTag() + outcome.effect().displayName()
                    + " " + ForgeEffect.romanTier(outcome.effectTier())
                : " <#94A3B8>· Stats base limpios";
            String enchPart = outcome.preservedEnchantments() > 0
                ? " <#38BDF8>(" + outcome.preservedEnchantments() + " encantamiento(s) conservados)"
                : "";

            p.sendMessage(TextUtil.msg("<#4ADE80>⚒ ¡Forjaste <#FACC15>" + outcome.finalDisplayTitle()
                + "<#4ADE80>! <#94A3B8>Rareza: " + rarityText + effectPart + enchPart
                + " <#94A3B8>· -" + TextUtil.formatSoles(outcome.solesSpent())));
        }

        if (outcome.sentToMailbox()) {
            p.sendMessage(TextUtil.msg("<#FACC15>⚠ Tu inventario estaba lleno; tu pieza forjada quedó segura en <#38BDF8>/recompensas<#FACC15>."));
        }
        openForgeDetail(p, recipe, false);
    }

    // ==================== 3. MODO REFORJA ====================

    public void openReforgeMenu(Player p, Integer selectedSlot, boolean useCatalyst) {
        int blacksmithLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (blacksmithLevel <= 0) {
            openBlacksmithLockedScreen(p);
            return;
        }
        ForgeHolder gui = createGui(54, "<#C084FC><bold>✦ Estación de Reforja RPG</bold>");

        gui.set(0, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#CBD5E1>← Volver a Forja", List.of("<#94A3B8>Regresar a las recetas de forja")),
            e -> { tapSound(p); openForgeStation(p, ForgeTier.EARLY); });

        gui.set(4, ItemUtil.buildGuiIcon(null, Material.ANVIL,
            "<#C084FC><bold>Reforja de Equipo ctm:</bold>",
            List.of(
                "<#CBD5E1>Tarifa reducida: <#4ADE80>40% <#CBD5E1>del costo base en S/.",
                "<#CBD5E1>Conserva <#FACC15>100% <#CBD5E1>de encantamientos (+1 incluidos).",
                "<#94A3B8>Reemplaza título y bloque de lore limpiamente.",
                "<#94A3B8>Acredita XP proporcional de Herrero."
            )), null);

        gui.set(8, ItemUtil.buildGuiIcon(null, Material.BOOK,
            "<#38BDF8><bold>📖 /recetas</bold>", List.of("<#94A3B8>Consultar efectos posibles")),
            e -> { tapSound(p); openRecipeViewer(p, null, null, 0); });

        List<ForgeService.ReforgablePiece> detected = forgeService.detectReforgablePieces(p);
        if (detected.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.BARRIER,
                "<#CBD5E1><bold>Sin piezas forjables detectadas</bold>",
                List.of(
                    "<#94A3B8>Lleva una pieza <#FACC15>ctm: <#94A3B8>del catálogo",
                    "<#94A3B8>en tu mano principal o inventario (no equipada)",
                    "<#94A3B8>para poder reforjar su rareza y efecto.",
                    "",
                    "<#38BDF8>▸ Clic para volver a la Estación de Forja"
                )),
                e -> { tapSound(p); openForgeStation(p, ForgeTier.EARLY); });

            gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
                "<#F87171><bold>✕ Cerrar</bold>", List.of()),
                e -> { tapSound(p); p.closeInventory(); });
            p.openInventory(gui.inv);
            return;
        }

        // Resolve selected piece (prefer selectedSlot if still present, else first detected which prioritizes main hand)
        ForgeService.ReforgablePiece selected = detected.get(0);
        if (selectedSlot != null) {
            for (ForgeService.ReforgablePiece candidate : detected) {
                if (candidate.slot() == selectedSlot) {
                    selected = candidate;
                    break;
                }
            }
        }

        // Picker strip (slots 10..16)
        for (int i = 0; i < Math.min(REFORGE_PICKER_SLOTS.length, detected.size()); i++) {
            ForgeService.ReforgablePiece piece = detected.get(i);
            boolean isSelected = piece.slot() == selected.slot();
            String curRarityLabel = piece.currentRarity()
                .map(r -> r.colorTag() + r.displayName())
                .orElse("<#94A3B8>Sin forjar");
            String curEffectLabel = piece.currentEffect()
                .map(fx -> fx.displayName() + " " + ForgeEffect.romanTier(piece.currentTier()))
                .orElse("Ninguno");

            List<String> pLore = new ArrayList<>();
            pLore.add(piece.inMainHand() ? "<#4ADE80>★ Mano Principal" : "<#94A3B8>Inventario #" + (piece.slot() + 1));
            pLore.add("<#CBD5E1>Rareza actual: " + curRarityLabel);
            pLore.add("<#CBD5E1>Efecto actual: <#38BDF8>" + curEffectLabel);
            pLore.add("<#CBD5E1>Encantamientos: <#FACC15>" + piece.enchantCount()
                + (piece.hasOverchargedEnchant() ? " (+1)" : ""));
            pLore.add("");
            pLore.add(isSelected ? "<#4ADE80>✓ Seleccionada para reforjar" : "<#38BDF8>▸ Clic para seleccionar");

            ItemStack pickIcon = withGlint(ItemUtil.buildGuiIcon(
                piece.recipe().resultCustomId(),
                fallbackMaterialFor(piece.recipe()),
                (isSelected ? "<#FACC15><bold>▸ " : piece.recipe().tier().colorTag()) + piece.recipe().displayName()
                    + (isSelected ? "</bold>" : ""),
                pLore
            ), isSelected);

            int targetSlot = piece.slot();
            gui.set(REFORGE_PICKER_SLOTS[i], pickIcon, e -> { tapSound(p); openReforgeMenu(p, targetSlot, false); });
        }

        // Detail row for selected piece (use reforgeBasis for style-converted items!)
        ForgeRecipe recipe = selected.recipe();
        ForgeRecipe reforgeBasis = ForgeService.resolveReforgeBasis(recipe);
        boolean activeCatalyst = useCatalyst && reforgeBasis.hasCatalyst();
        double reforgeCost = ForgeService.computeReforgeCost(reforgeBasis);
        double reforgeBaseXp = ForgeService.computeReforgeBaseXp(reforgeBasis);
        double balance = plugin.eco().getBalance(p);
        int catalystHave = reforgeBasis.hasCatalyst()
            ? forgeService.countIngredientInStorage(p, reforgeBasis.catalystId(), selected.slot())
            : 0;

        // Slot 28: Selected piece summary
        int selectedEffectTier = selected.currentTier();
        gui.set(28, ItemUtil.buildGuiIcon(recipe.resultCustomId(), fallbackMaterialFor(recipe),
            recipe.tier().colorTag() + "<bold>" + recipe.displayName() + "</bold>",
            List.of(
                selected.inMainHand() ? "<#4ADE80>★ En Mano Principal" : "<#94A3B8>En Inventario #" + (selected.slot() + 1),
                "<#CBD5E1>Rareza actual: " + selected.currentRarity().map(r -> r.colorTag() + r.displayName()).orElse("<#94A3B8>Sin rareza"),
                "<#CBD5E1>Efecto actual: <#38BDF8>" + selected.currentEffect()
                    .map(fx -> fx.displayName() + " " + ForgeEffect.romanTier(selectedEffectTier))
                    .orElse("Ninguno"),
                "<#CBD5E1>Encantamientos conservados: <#FACC15>" + selected.enchantCount()
                    + (selected.hasOverchargedEnchant() ? " (incluye +1)" : "")
            )), null);

        // Slot 30: Cost & Level check
        boolean lvlOk = reforgeBasis.canCraftAtLevel(blacksmithLevel);
        boolean moneyOk = balance + 1e-6 >= reforgeCost;
        gui.set(30, ItemUtil.buildGuiIcon(null, Material.GOLD_INGOT,
            "<#FACC15><bold>Tarifa de Reforja (40%)</bold>",
            List.of(
                (lvlOk ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Herrero Nv." + reforgeBasis.minBlacksmithLevel()
                    + " <#94A3B8>(tienes Nv." + blacksmithLevel + ")",
                (moneyOk ? "<#4ADE80>✔ " : "<#F87171>✖ ") + "Costo: <#FACC15>" + TextUtil.formatSoles(reforgeCost)
                    + " <#94A3B8>(base " + TextUtil.formatSoles(reforgeBasis.costSoles()) + ")",
                "<#94A3B8>Tu saldo: <#CBD5E1>" + TextUtil.formatSoles(balance),
                "<#38BDF8>XP proporcional: +" + String.format(Locale.US, "%.1f", reforgeBaseXp) + " XP base"
            )), null);

        // Slot 32: Catalyst toggle
        int finalSelectedSlot = selected.slot();
        if (reforgeBasis.hasCatalyst()) {
            boolean hasCat = catalystHave >= 1;
            List<String> catLore = new ArrayList<>();
            catLore.add("<#CBD5E1>Ítem: <#FACC15>" + ForgeService.friendlyItemName(reforgeBasis.catalystId()));
            catLore.add("<#CBD5E1>Estado: " + (activeCatalyst
                ? "<#4ADE80><bold>ACTIVADO</bold>"
                : "<#94A3B8>DESACTIVADO <#4ADE80>(Opcional — no requerido)"));
            catLore.add("<#CBD5E1>Impulso: <#38BDF8>+" + formatPercent(reforgeBasis.catalystRarityBonus()));
            catLore.add("<#94A3B8>Disponible: " + (hasCat ? "<#4ADE80>" : "<#94A3B8>") + catalystHave + "/1");
            if (!activeCatalyst && !hasCat) {
                catLore.add("<#94A3B8>Puedes reforjar sin catalizador.");
            }
            catLore.add("");
            if (activeCatalyst) {
                catLore.add("<#FACC15>▸ Clic para desactivar");
            } else if (hasCat) {
                catLore.add("<#FACC15>▸ Clic para activar");
            } else {
                catLore.add("<#94A3B8>(Necesitas 1× para activarlo)");
            }

            gui.set(32, withGlint(ItemUtil.buildGuiIcon(reforgeBasis.catalystId(), Material.AMETHYST_SHARD,
                "<#38BDF8><bold>Catalizador Opcional</bold>",
                catLore), activeCatalyst),
                e -> {
                    if (!activeCatalyst && !hasCat) {
                        errSound(p);
                        p.sendMessage(TextUtil.msg("<#38BDF8>ℹ No tienes "
                            + ForgeService.friendlyItemName(reforgeBasis.catalystId())
                            + " en tu inventario (" + catalystHave + "/1). Es opcional: puedes reforjar sin activarlo."));
                        return;
                    }
                    tapSound(p);
                    openReforgeMenu(p, finalSelectedSlot, !activeCatalyst);
                });
        } else {
            gui.set(32, ItemUtil.buildGuiIcon(null, Material.GRAY_DYE,
                "<#94A3B8>Sin Catalizador", List.of()), null);
        }

        // Slot 34: Live odds preview
        double bonus = activeCatalyst ? reforgeBasis.catalystRarityBonus() : 0.0;
        Map<ForgeRarity, Double> odds = JobPerksManager.computeBlacksmithRarityOdds(blacksmithLevel, bonus);
        List<String> oddsLore = new ArrayList<>();
        oddsLore.add("<#94A3B8>Herrero Nv." + blacksmithLevel + (activeCatalyst ? " <#38BDF8>+ Catalizador" : ""));
        oddsLore.add(rarityOddsLine(ForgeRarity.COMUN, odds));
        oddsLore.add(rarityOddsLine(ForgeRarity.RARO, odds));
        oddsLore.add(rarityOddsLine(ForgeRarity.EPICO, odds));
        oddsLore.add(rarityOddsLine(ForgeRarity.UNICO, odds));
        oddsLore.add("");
        oddsLore.add("<#FACC15>Efectos posibles (" + recipe.category().displayName() + "):");
        for (ForgeEffect fx : ForgeEffect.forCategory(recipe.category())) {
            oddsLore.add("<#CBD5E1>• <#38BDF8>" + fx.displayName());
        }
        gui.set(34, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
            "<#FACC15><bold>Probabilidades en Vivo</bold>", oddsLore), null);

        // Slot 40: Execute Reforge CTA
        var reforgeErr = ForgeService.validateReforgeEligibility(
            blacksmithLevel, recipe, activeCatalyst, catalystHave, balance
        );
        if (reforgeErr.isEmpty()) {
            gui.set(40, withGlint(ItemUtil.buildGuiIcon("ctm:icon_confirm", Material.AMETHYST_BLOCK,
                "<#C084FC><bold>✦ REFORJAR PIEZA</bold>",
                List.of(
                    "<#CBD5E1>Pieza: " + recipe.tier().colorTag() + recipe.displayName(),
                    "<#CBD5E1>Tarifa: <#FACC15>" + TextUtil.formatSoles(reforgeCost),
                    "<#CBD5E1>Catalizador: " + (activeCatalyst ? "<#4ADE80>SÍ" : "<#94A3B8>NO"),
                    "<#4ADE80>✔ Conserva encantamientos (+1 incluidos).",
                    "",
                    "<#FACC15>▸ Clic para reforjar ahora"
                )), true),
                e -> handleExecuteReforge(p, finalSelectedSlot, activeCatalyst));
        } else {
            gui.set(40, ItemUtil.buildGuiIcon(null, Material.RED_CONCRETE,
                "<#F87171><bold>✖ No puedes reforjar</bold>",
                List.of("<#F87171>" + reforgeErr.get())),
                e -> {
                    errSound(p);
                    p.sendMessage(TextUtil.msg("<#F87171>" + reforgeErr.get()));
                });
        }

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    private void handleExecuteReforge(Player p, int slot, boolean useCatalyst) {
        ForgeService.ForgeOutcome outcome = forgeService.reforge(p, slot, useCatalyst);
        if (!outcome.success()) {
            errSound(p);
            p.sendMessage(TextUtil.msg("<#F87171>✖ " + outcome.errorMessage()));
            openReforgeMenu(p, slot, useCatalyst);
            return;
        }

        playForgeFanfare(p, outcome.rarity());
        String rarityText = outcome.rarity().colorTag()
            + (outcome.rarity() == ForgeRarity.UNICO ? "<bold>" : "")
            + outcome.rarity().displayName()
            + (outcome.rarity() == ForgeRarity.UNICO ? "</bold>" : "");
        String effectPart = outcome.effect() != null
            ? " <#94A3B8>· Nuevo efecto: " + outcome.rarity().colorTag() + outcome.effect().displayName()
                + " " + ForgeEffect.romanTier(outcome.effectTier())
            : " <#94A3B8>· Stats base limpios";
        p.sendMessage(TextUtil.msg("<#C084FC>✦ ¡Reforjaste <#FACC15>" + outcome.finalDisplayTitle()
            + "<#C084FC>! <#94A3B8>Rareza: " + rarityText + effectPart
            + " <#94A3B8>· -" + TextUtil.formatSoles(outcome.solesSpent())));

        openReforgeMenu(p, slot, false);
    }

    // ==================== 4. VISOR PÚBLICO DE RECETAS (/recetas) ====================

    public void openRecipeViewer(Player p, ForgeTier filterTier, ForgeCategory filterCategory, int page) {
        String tierLabel = filterTier != null ? filterTier.displayName() : "Todos";
        String catLabel = filterCategory != null ? filterCategory.displayName() : "Todas";
        ForgeHolder gui = createGui(54, "<#38BDF8><bold>📖 Recetas RPG</bold> <#94A3B8>· " + tierLabel + " / " + catLabel);

        // Top row: Tier filters (slots 0..3)
        mountViewerTierFilter(gui, 0, null, "Todos los Tiers", Material.NETHER_STAR, filterTier == null, p, filterCategory);
        mountViewerTierFilter(gui, 1, ForgeTier.EARLY, "Early (Titanio)", Material.IRON_INGOT, filterTier == ForgeTier.EARLY, p, filterCategory);
        mountViewerTierFilter(gui, 2, ForgeTier.MID, "Mid (Cobalto/Tung.)", Material.DIAMOND, filterTier == ForgeTier.MID, p, filterCategory);
        mountViewerTierFilter(gui, 3, ForgeTier.LATE, "Late (Osmio/Iridio)", Material.NETHERITE_INGOT, filterTier == ForgeTier.LATE, p, filterCategory);

        // Top row: Category filters (slots 5..8)
        mountViewerCatFilter(gui, 5, null, "Todas Categorías", Material.COMPASS, filterCategory == null, p, filterTier);
        mountViewerCatFilter(gui, 6, ForgeCategory.ARMOR, "Armaduras", Material.DIAMOND_CHESTPLATE, filterCategory == ForgeCategory.ARMOR, p, filterTier);
        mountViewerCatFilter(gui, 7, ForgeCategory.WEAPON, "Armas", Material.DIAMOND_SWORD, filterCategory == ForgeCategory.WEAPON, p, filterTier);
        mountViewerCatFilter(gui, 8, ForgeCategory.TOOL, "Herramientas", Material.NETHERITE_PICKAXE, filterCategory == ForgeCategory.TOOL, p, filterTier);

        List<ForgeRecipe> filtered = ForgeRecipeCatalog.allRecipes().stream()
            .filter(r -> filterTier == null || r.tier() == filterTier)
            .filter(r -> filterCategory == null || r.category() == filterCategory)
            .toList();

        int perPage = VIEWER_GRID.length;
        int maxPage = Math.max(0, (filtered.size() - 1) / perPage);
        int clampedPage = Math.max(0, Math.min(page, maxPage));
        int start = clampedPage * perPage;

        ItemStack innerBg = createFiller(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot : VIEWER_GRID) {
            gui.inv.setItem(slot, innerBg);
        }

        if (filtered.isEmpty()) {
            gui.set(22, ItemUtil.buildGuiIcon(null, Material.PAPER,
                "<#CBD5E1>Sin recetas con ese filtro",
                List.of("<#94A3B8>Prueba otra combinación de Tier y Categoría.")), null);
        } else {
            for (int i = 0; i < perPage && (start + i) < filtered.size(); i++) {
                ForgeRecipe r = filtered.get(start + i);
                List<String> lore = new ArrayList<>();
                lore.add("<#94A3B8>" + r.tier().displayName() + " · " + r.category().displayName() + " · " + r.roleTag());
                lore.add("");
                lore.add("<#CBD5E1>Pieza base: <#FACC15>" + ForgeService.friendlyItemName(r.requiredBaseItemId()));
                if (r.isStyleConversion()) {
                    lore.add("<#4ADE80>Sin materiales extra (solo " + TextUtil.formatSoles(r.costSoles()) + ")");
                    lore.add("<#C084FC>Cambio de estilo — conserva 100%");
                } else {
                    lore.add("<#CBD5E1>Ingredientes:");
                    for (Map.Entry<String, Integer> ing : r.ingredients().entrySet()) {
                        lore.add("<#94A3B8>  • " + ing.getValue() + "× " + ForgeService.friendlyItemName(ing.getKey()));
                    }
                    lore.add("<#CBD5E1>Tarifa: <#FACC15>" + TextUtil.formatSoles(r.costSoles())
                        + " <#94A3B8>· Herrero Nv." + r.minBlacksmithLevel());
                }
                lore.add("");
                lore.add("<#38BDF8>▸ Clic para ver rarezas y efectos posibles");

                gui.set(VIEWER_GRID[i], ItemUtil.buildGuiIcon(
                    r.resultCustomId(),
                    fallbackMaterialFor(r),
                    r.tier().colorTag() + "<bold>" + r.displayName() + "</bold>",
                    lore
                ), e -> { tapSound(p); openRecipeViewerDetail(p, r, filterTier, filterCategory); });
            }
        }

        // Bottom bar
        if (clampedPage > 0) {
            gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
                "<#CBD5E1>← Página " + clampedPage, List.of()),
                e -> { tapSound(p); openRecipeViewer(p, filterTier, filterCategory, clampedPage - 1); });
        }

        int bsLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (bsLevel > 0) {
            gui.set(47, ItemUtil.buildGuiIcon(null, Material.ANVIL,
                "<#FACC15><bold>⚒ Ir a Estación de Forja</bold>",
                List.of("<#CBD5E1>Herrero Nv." + bsLevel, "<#4ADE80>▸ Clic para abrir /forja")),
                e -> { tapSound(p); openForgeStation(p, filterTier != null ? filterTier : ForgeTier.EARLY); });
        } else {
            gui.set(47, ItemUtil.buildGuiIcon("ctm:icon_jobs", Material.ANVIL,
                "<#FACC15><bold>⚒ ¿Quieres Forjar?</bold>",
                List.of(
                    "<#CBD5E1>Desbloquea el oficio <#FACC15>Herrero <#CBD5E1>en /jobs",
                    "<#94A3B8>(Req: 2 oficios base Nv.3 + 1,500 S/)",
                    "<#38BDF8>▸ Clic para abrir /jobs"
                )),
                e -> { tapSound(p); plugin.gui().openJobs(p); });
        }

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        gui.set(51, ItemUtil.buildGuiIcon(null, Material.ENCHANTED_BOOK,
            "<#FACC15><bold>Escala de Rarezas RPG</bold>",
            List.of(
                "<#CBD5E1>• Común: <#94A3B8>Stats base limpios (sin efecto)",
                "<#38BDF8>• Raro: <#CBD5E1>Efecto especial Nv. 1",
                "<#C084FC>• Épico: <#CBD5E1>Efecto especial Nv. 2",
                "<#FACC15>• Único: <#CBD5E1>Efecto especial Nv. 3 + Título Dorado",
                "",
                "<#94A3B8>Forjar conserva encantamientos (+1)."
            )), null);

        if (clampedPage < maxPage) {
            gui.set(53, ItemUtil.buildGuiIcon("ctm:icon_next", Material.ARROW,
                "<#CBD5E1>Página " + (clampedPage + 2) + " →", List.of()),
                e -> { tapSound(p); openRecipeViewer(p, filterTier, filterCategory, clampedPage + 1); });
        }

        p.openInventory(gui.inv);
    }

    private void mountViewerTierFilter(
        ForgeHolder gui, int slot, ForgeTier target, String label, Material mat,
        boolean active, Player p, ForgeCategory currentCat
    ) {
        gui.set(slot, withGlint(ItemUtil.buildGuiIcon(null, mat,
            (active ? "<#4ADE80><bold>✓ " : "<#CBD5E1>") + label + (active ? "</bold>" : ""),
            List.of(active ? "<#4ADE80>Filtro activo" : "<#38BDF8>▸ Clic para filtrar")), active),
            e -> { tapSound(p); openRecipeViewer(p, target, currentCat, 0); });
    }

    private void mountViewerCatFilter(
        ForgeHolder gui, int slot, ForgeCategory target, String label, Material mat,
        boolean active, Player p, ForgeTier currentTier
    ) {
        gui.set(slot, withGlint(ItemUtil.buildGuiIcon(null, mat,
            (active ? "<#4ADE80><bold>✓ " : "<#CBD5E1>") + label + (active ? "</bold>" : ""),
            List.of(active ? "<#4ADE80>Filtro activo" : "<#38BDF8>▸ Clic para filtrar")), active),
            e -> { tapSound(p); openRecipeViewer(p, currentTier, target, 0); });
    }

    public void openRecipeViewerDetail(Player p, ForgeRecipe recipe, ForgeTier backTier, ForgeCategory backCategory) {
        ForgeHolder gui = createGui(54, "<#38BDF8><bold>📖 Receta:</bold> " + recipe.tier().colorTag() + recipe.displayName());

        gui.set(4, ItemUtil.buildGuiIcon(recipe.resultCustomId(), fallbackMaterialFor(recipe),
            recipe.tier().colorTag() + "<bold>" + recipe.displayName() + "</bold>",
            List.of(
                "<#94A3B8>" + recipe.tier().displayName() + " · " + recipe.category().displayName() + " · " + recipe.roleTag(),
                "<#CBD5E1>Nivel requerido: <#FACC15>Herrero Nv." + recipe.minBlacksmithLevel(),
                "<#CBD5E1>Tarifa Forja: <#FACC15>" + TextUtil.formatSoles(recipe.costSoles()),
                "<#CBD5E1>Tarifa Reforja (40%): <#C084FC>" + TextUtil.formatSoles(ForgeService.computeReforgeCost(recipe))
            )), null);

        Material baseMat = Material.matchMaterial(recipe.baseVanillaMaterialName());
        gui.set(19, ItemUtil.buildGuiIcon(
            recipe.hasCustomBase() ? recipe.baseCustomId() : null,
            baseMat != null ? baseMat : Material.IRON_SWORD,
            recipe.hasCustomBase() ? "<#C084FC><bold>Pieza Base (Custom)</bold>" : "<#FACC15><bold>Pieza Base Vanilla</bold>",
            recipe.hasCustomBase()
                ? List.of(
                    "<#CBD5E1>Requiere: <#4ADE80>" + ForgeService.friendlyItemName(recipe.requiredBaseItemId()),
                    recipe.isStyleConversion()
                        ? "<#94A3B8>Conversión de estilo — conserva 100%"
                        : "<#94A3B8>Mejora directa — conserva 100%",
                    "<#38BDF8>✔ Encantamientos (+1), rareza, efecto y trims."
                )
                : List.of(
                    "<#CBD5E1>Requiere: <#4ADE80>" + ForgeService.friendlyItemName(recipe.baseVanillaMaterialName()),
                    "<#94A3B8>Debe ser ítem vanilla sin modificar.",
                    "<#38BDF8>✔ Conserva todos sus encantamientos",
                    "<#38BDF8>  (incluyendo +1 sobrecargados)."
                )), null);

        List<String> ingLore = new ArrayList<>();
        if (recipe.isStyleConversion()) {
            ingLore.add("<#4ADE80>✔ Sin materiales extra");
            ingLore.add("<#CBD5E1>Costo único: <#FACC15>" + TextUtil.formatSoles(recipe.costSoles()));
        } else {
            for (Map.Entry<String, Integer> entry : recipe.ingredients().entrySet()) {
                ingLore.add("<#CBD5E1>• <#FACC15>" + entry.getValue() + "× <#CBD5E1>" + ForgeService.friendlyItemName(entry.getKey()));
            }
            if (recipe.hasCatalyst()) {
                ingLore.add("");
                ingLore.add("<#38BDF8>Catalizador opcional (1×):");
                ingLore.add("<#CBD5E1>• " + ForgeService.friendlyItemName(recipe.catalystId())
                    + " <#4ADE80>(+" + formatPercent(recipe.catalystRarityBonus()) + " calidad)");
            }
        }
        gui.set(21, ItemUtil.buildGuiIcon(null, Material.CHEST,
            "<#4ADE80><bold>Ingredientes y Tarifa</bold>", ingLore), null);

        int bsLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (recipe.isStyleConversion()) {
            gui.set(23, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#C084FC><bold>Preservación 100%</bold>",
                List.of(
                    "<#4ADE80>✔ Encantamientos (+1 incluidos)",
                    "<#4ADE80>✔ Rareza y efecto de forja",
                    "<#4ADE80>✔ Clase heredada (Ligera/Pesada/Mágica)",
                    "<#4ADE80>✔ Durabilidad actual"
                )), null);
            gui.set(25, ItemUtil.buildGuiIcon(null, Material.ENCHANTED_BOOK,
                "<#C084FC><bold>Solo Cambio de Estilo</bold>",
                List.of(
                    "<#CBD5E1>No requiere materiales extra.",
                    "<#CBD5E1>No re-rollea rareza ni efecto.",
                    "<#94A3B8>Yelmo cerrado + Obsidiana-Iridio + Oro."
                )), null);
        } else {
            List<String> rarityLore = new ArrayList<>();
            rarityLore.add("<#CBD5E1>• Común: <#94A3B8>Sin efecto (Tier 0, stats limpios)");
            rarityLore.add("<#38BDF8>• Raro: <#CBD5E1>Efecto Nv. 1");
            rarityLore.add("<#C084FC>• Épico: <#CBD5E1>Efecto Nv. 2");
            rarityLore.add("<#FACC15>• Único: <#CBD5E1>Efecto Nv. 3 + Título Dorado");
            rarityLore.add("");
            if (bsLevel > 0) {
                Map<ForgeRarity, Double> odds = JobPerksManager.computeBlacksmithRarityOdds(bsLevel, 0.0);
                rarityLore.add("<#94A3B8>Tus odds actuales (Herrero Nv." + bsLevel + "):");
                rarityLore.add(rarityOddsLine(ForgeRarity.COMUN, odds) + " · " + rarityOddsLine(ForgeRarity.RARO, odds));
                rarityLore.add(rarityOddsLine(ForgeRarity.EPICO, odds) + " · " + rarityOddsLine(ForgeRarity.UNICO, odds));
            } else {
                rarityLore.add("<#94A3B8>Sube Herrero (Nv.1→10) y usa catalizador");
                rarityLore.add("<#94A3B8>para aumentar las probabilidades.");
            }
            gui.set(23, ItemUtil.buildGuiIcon(null, Material.NETHER_STAR,
                "<#FACC15><bold>Rarezas Posibles</bold>", rarityLore), null);

            List<String> effectsLore = new ArrayList<>();
            effectsLore.add("<#94A3B8>Categoría: <#FACC15>" + recipe.category().displayName());
            effectsLore.add("");
            for (ForgeEffect fx : ForgeEffect.forCategory(recipe.category())) {
                effectsLore.add("<#38BDF8>• " + fx.displayName());
                effectsLore.add("<#94A3B8>  " + fx.description());
            }
            gui.set(25, ItemUtil.buildGuiIcon(null, Material.ENCHANTED_BOOK,
                "<#C084FC><bold>Efectos Posibles</bold>", effectsLore), null);
        }

        if (bsLevel > 0) {
            gui.set(40, withGlint(ItemUtil.buildGuiIcon(null, Material.ANVIL,
                "<#4ADE80><bold>⚒ Abrir en Estación de Forja</bold>",
                List.of(
                    "<#CBD5E1>Ir directamente a forjar esta pieza.",
                    "<#4ADE80>▸ Clic para abrir"
                )), true),
                e -> { tapSound(p); openForgeDetail(p, recipe, false); });
        } else {
            gui.set(40, ItemUtil.buildGuiIcon(null, Material.ANVIL,
                "<#FACC15><bold>Solo Herreros pueden forjar</bold>",
                List.of(
                    "<#CBD5E1>Requiere un Herrero Nv." + recipe.minBlacksmithLevel() + ".",
                    "<#94A3B8>Puedes equipar y usar esta pieza sin ser Herrero."
                )), null);
        }

        gui.set(45, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#CBD5E1>← Volver a /recetas", List.of()),
            e -> { tapSound(p); openRecipeViewer(p, backTier, backCategory, 0); });

        gui.set(49, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== 5. ENCARGOS DIARIOS DE HERRERO ====================

    public void openCommissionsMenu(Player p, Integer confirmSlotIndex) {
        int blacksmithLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (blacksmithLevel <= 0) {
            openBlacksmithLockedScreen(p);
            return;
        }
        BlacksmithCommissionManager mgr = plugin.blacksmithCommissions();
        if (mgr == null || !plugin.economyConfig().blacksmithCommissionsEnabled()) {
            errSound(p);
            p.sendMessage(TextUtil.msg("<#F87171>Los Encargos Diarios de Herrero están deshabilitados temporalmente."));
            return;
        }

        List<BlacksmithCommission> commissions = mgr.getDailyCommissions();
        java.util.Set<Integer> claimed = mgr.getClaimedSlots(p.getUniqueId());
        String dayKey = plugin.currentDayKey();

        ForgeHolder gui = createGui(45, "<#FACC15><bold>📜 Encargos Diarios</bold> <#94A3B8>· Herrero");

        // Header summary (slot 4)
        gui.set(4, ItemUtil.buildGuiIcon(null, Material.WRITABLE_BOOK,
            "<#FACC15><bold>Tablón de Encargos Diarios</bold>",
            List.of(
                "<#CBD5E1>Día: <#38BDF8>" + dayKey + " <#64748B>· <#CBD5E1>Completados: <#4ADE80>" + claimed.size() + "/" + commissions.size(),
                "<#CBD5E1>Ordenados del <#FACC15>más caro (#1) <#CBD5E1>al <#CBD5E1>más barato (#" + commissions.size() + ")",
                "<#94A3B8>• Se aceptan encantamientos iguales o superiores (ej. Filo V por Filo III)",
                "<#94A3B8>• Pago proporcional a la durabilidad (100% = pago completo, 50% = mitad)",
                "<#94A3B8>• Los encargos NO consumen tu tope diario de Jobs"
            )), null);

        int[] cardSlots = {11, 12, 13, 14, 15};
        int[] statusSlots = {20, 21, 22, 23, 24};
        ItemStack heldItem = p.getInventory().getItemInMainHand();
        BlacksmithCommissionMatcher.ItemSnapshot heldSnap = (heldItem != null && !heldItem.getType().isAir())
            ? BlacksmithCommissionMatcher.snapshotFromItemStack(heldItem)
            : null;
        double minDur = plugin.economyConfig().blacksmithCommissionsMinDurabilityRatio();

        for (int i = 0; i < commissions.size() && i < cardSlots.length; i++) {
            BlacksmithCommission comm = commissions.get(i);
            boolean isClaimed = claimed.contains(comm.slotIndex());
            var candOpt = isClaimed ? java.util.Optional.<BlacksmithCommissionManager.InventoryCandidate>empty()
                : mgr.findBestMatchingCandidate(p, comm);
            boolean isConfirming = !isClaimed && candOpt.isPresent()
                && confirmSlotIndex != null && confirmSlotIndex == comm.slotIndex();

            List<String> lore = new ArrayList<>();
            lore.add("<#94A3B8>Categoría: " + (comm.customItem()
                ? "<#FACC15>Forja Custom (ctm:)"
                : "<#CBD5E1>Equipo Vanilla")
                + (comm.specialRoll() ? " <#38BDF8>★ Especial" : ""));
            lore.add("<#CBD5E1>Pago al 100%: <#FACC15><bold>" + TextUtil.formatSoles(comm.fullRewardSoles()) + "</bold>"
                + " <#94A3B8>(+" + String.format("%.0f", comm.forgeXpReward()) + " XP)");
            lore.add("");
            lore.add("<#38BDF8>Requisitos mínimos (acepta ≥):");
            for (Map.Entry<String, Integer> req : comm.requiredEnchantments().entrySet()) {
                String label = BlacksmithCommission.formatEnchantLabel(req.getKey(), req.getValue());
                lore.add("  <#CBD5E1>▸ <#F8FAFC>" + label + "+");
            }
            if (comm.requiresForgeEffect()) {
                lore.add("  <#FACC15>★ Efecto Forja: <#FDE047>"
                    + BlacksmithCommission.formatForgeEffectRequirement(
                        comm.requiredForgeEffect(), comm.requiredForgeEffectMinTier()));
            }
            lore.add("");

            Material statusPane;
            String statusTitle;
            List<String> statusLore;
            Consumer<InventoryClickEvent> action;

            if (isClaimed) {
                lore.add("<#4ADE80><bold>✔ COMPLETADO HOY</bold>");
                lore.add("<#94A3B8>Se renueva con el próximo día (America/Lima).");
                statusPane = Material.LIME_STAINED_GLASS_PANE;
                statusTitle = "<#4ADE80><bold>✔ Entregado</bold>";
                statusLore = List.of("<#94A3B8>Encargo #" + (i + 1) + " ya completado hoy.");
                action = null;
            } else if (candOpt.isPresent()) {
                var cand = candOpt.get();
                int durPct = (int) Math.round(cand.match().durabilityRatio() * 100.0);
                double adjPay = cand.match().adjustedPayout();
                lore.add("<#4ADE80>✔ Pieza lista detectada (" + (cand.mainHand() ? "Mano principal" : "Inventario") + ")");
                lore.add("<#CBD5E1>Durabilidad: <#38BDF8>" + durPct + "% <#64748B>→ <#FACC15>Pago real: " + TextUtil.formatSoles(adjPay));
                if (durPct < 100) {
                    lore.add("<#FACC15>⚠ Está desgastada: repárala para cobrar el 100%.");
                }
                if (isConfirming) {
                    lore.add("<#FACC15><bold>▸ CLIC DE NUEVO PARA CONFIRMAR ENTREGA</bold>");
                    statusPane = Material.YELLOW_STAINED_GLASS_PANE;
                    statusTitle = "<#FACC15><bold>⚠ Confirmar Entrega</bold>";
                    statusLore = List.of(
                        "<#CBD5E1>Entregarás tu <#F8FAFC>" + comm.itemDisplayName(),
                        "<#CBD5E1>Cobrarás: <#4ADE80>" + TextUtil.formatSoles(adjPay) + " <#94A3B8>(" + durPct + "% dur.)",
                        "<#FACC15>▸ Clic para entregar ahora"
                    );
                    int targetIdx = comm.slotIndex();
                    action = e -> {
                        var outcome = mgr.deliverCommission(p, targetIdx);
                        if (!outcome.success()) {
                            errSound(p);
                            p.sendMessage(TextUtil.msg("<#F87171>" + outcome.errorMessage()));
                        }
                        openCommissionsMenu(p, null);
                    };
                } else {
                    lore.add("<#4ADE80>▸ Clic para preparar entrega");
                    statusPane = Material.LIGHT_BLUE_STAINED_GLASS_PANE;
                    statusTitle = "<#4ADE80><bold>✔ Listo para Entregar</bold>";
                    statusLore = List.of(
                        "<#CBD5E1>Pago calculado: <#FACC15>" + TextUtil.formatSoles(adjPay) + " <#94A3B8>(" + durPct + "%)",
                        "<#4ADE80>▸ Clic para confirmar entrega"
                    );
                    int targetIdx = comm.slotIndex();
                    action = e -> {
                        tapSound(p);
                        openCommissionsMenu(p, targetIdx);
                    };
                }
            } else {
                lore.add("<#F87171>✗ No llevas una pieza compatible.");
                if (heldSnap != null) {
                    var heldEval = BlacksmithCommissionMatcher.evaluate(comm, heldSnap, minDur);
                    if (!heldEval.missingReasons().isEmpty()) {
                        lore.add("<#94A3B8>Mano principal: <#FCA5A5>" + heldEval.missingReasons().get(0));
                    }
                }
                statusPane = Material.GRAY_STAINED_GLASS_PANE;
                statusTitle = "<#94A3B8>Falta Pieza";
                statusLore = List.of(
                    "<#94A3B8>Lleva la pieza con los requisitos",
                    "<#94A3B8>en tu inventario y haz clic aquí."
                );
                action = e -> {
                    errSound(p);
                    p.sendMessage(TextUtil.msg("<#F87171>No llevas una pieza que cumpla el encargo #" + (comm.slotIndex() + 1)
                        + " (<#F8FAFC>" + comm.itemDisplayName() + "<#F87171>)."));
                };
            }

            Material fallbackMat = Material.matchMaterial(comm.fallbackMaterialName());
            if (fallbackMat == null) fallbackMat = Material.IRON_PICKAXE;
            String title = comm.difficulty().colorTag() + "<bold>#" + (i + 1) + " " + comm.difficulty().displayName()
                + "</bold> <#F8FAFC>· " + comm.itemDisplayName();
            ItemStack cardIcon = withGlint(
                ItemUtil.buildGuiIcon(comm.customItem() ? comm.itemId() : null, fallbackMat, title, lore),
                !isClaimed && candOpt.isPresent()
            );
            gui.set(cardSlots[i], cardIcon, action);
            gui.set(statusSlots[i], ItemUtil.buildGuiIcon(null, statusPane, statusTitle, statusLore), action);
        }

        // Bottom navigation row
        gui.set(36, ItemUtil.buildGuiIcon("ctm:icon_prev", Material.ARROW,
            "<#CBD5E1>← Volver a /forja", List.of()),
            e -> { tapSound(p); openForgeStation(p, ForgeTier.EARLY); });

        gui.set(40, ItemUtil.buildGuiIcon(null, Material.CLOCK,
            "<#38BDF8>↻ Actualizar Inventario",
            List.of("<#94A3B8>Vuelve a escanear tus piezas listas.")),
            e -> { tapSound(p); openCommissionsMenu(p, null); });

        gui.set(44, ItemUtil.buildGuiIcon("ctm:icon_close", Material.BARRIER,
            "<#F87171><bold>✕ Cerrar</bold>", List.of()),
            e -> { tapSound(p); p.closeInventory(); });

        p.openInventory(gui.inv);
    }

    // ==================== VISUAL / AUDIO HELPERS ====================

    private static String rarityOddsLine(ForgeRarity rarity, Map<ForgeRarity, Double> odds) {
        return rarity.colorTag() + rarity.displayName() + ": <#F8FAFC>" + formatPercent(odds.getOrDefault(rarity, 0.0));
    }

    private static Material fallbackMaterialFor(ForgeRecipe recipe) {
        Material base = Material.matchMaterial(recipe.baseVanillaMaterialName());
        if (base != null) return base;
        return switch (recipe.category()) {
            case ARMOR -> Material.IRON_CHESTPLATE;
            case WEAPON -> Material.IRON_SWORD;
            case TOOL -> Material.NETHERITE_PICKAXE;
        };
    }

    private static String formatEnchantKey(Enchantment ench) {
        String key = ench.getKey().getKey();
        String[] parts = key.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private void playForgeFanfare(Player p, ForgeRarity rarity) {
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.9f, 1.05f);
        if (rarity == ForgeRarity.UNICO) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
        } else if (rarity == ForgeRarity.EPICO) {
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.25f);
        } else if (rarity == ForgeRarity.RARO) {
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
        }
    }
}
