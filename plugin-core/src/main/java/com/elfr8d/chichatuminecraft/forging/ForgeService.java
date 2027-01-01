package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.combat.ArmorSetManager;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.JobPerksManager;
import com.elfr8d.chichatuminecraft.economy.MarketManager;
import com.elfr8d.chichatuminecraft.sorcery.runtime.SorceryMetadata;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Atomic Blacksmith Forge & Reforge engine (Block 5B).
 *
 * - Validates Blacksmith unlock/level, vanilla base piece, custom/vanilla ingredients, optional catalyst, and S/ balance
 *   before touching inventory or balance.
 * - Rolls back inventory and S/ atomically if any step fails mid-transaction (anti-dupe / anti-loss).
 * - Copies ALL enchantments (including Block 4B overcharged +1 levels) via addUnsafeEnchantment(...).
 * - Routes overflow forged items safely into /recompensas (SQLite Base64 mailbox).
 * - Supports Reforge on catalog ctm: equipment at reduced S/ cost and proportional XP, preserving all enchantments.
 */
public final class ForgeService {

    /** Reforge costs 40% of the recipe's base Soles cost. */
    public static final double REFORGE_COST_RATIO = 0.40;
    /** Reforge grants 40% of the recipe's base forge XP (proportional to S/ invested). */
    public static final double REFORGE_XP_RATIO = 0.40;
    public static final double MIN_REFORGE_COST = 50.0;
    public static final double MIN_REFORGE_BASE_XP = 5.0;

    private static final Map<String, String> FRIENDLY_ITEM_NAMES = Map.ofEntries(
        Map.entry("ctm:titanium_ingot", "Lingote de Titanio"),
        Map.entry("ctm:cobalt_ingot", "Lingote de Cobalto"),
        Map.entry("ctm:tungsten_ingot", "Lingote de Tungsteno"),
        Map.entry("ctm:osmium_ingot", "Lingote de Osmio"),
        Map.entry("ctm:iridium_ingot", "Lingote de Iridio"),
        Map.entry("ctm:muki_osmium_heart", "Corazón de Osmio del Muki"),
        Map.entry("ctm:tunche_whistling_soul", "Alma Silbante del Tunche"),
        Map.entry("ctm:amaru_scale", "Escama de Amaru"),
        Map.entry("ctm:sulfur_catalyst", "Catalizador de Azufre"),
        Map.entry("ctm:smithing_template_andino", "Molde de Herrería Andino"),
        Map.entry("minecraft:stick", "Palo"),
        Map.entry("minecraft:blue_ice", "Hielo Azul"),
        Map.entry("minecraft:amethyst_shard", "Fragmento de Amatista"),
        Map.entry("minecraft:blaze_rod", "Vara de Blaze"),
        Map.entry("minecraft:blaze_powder", "Polvo de Blaze"),
        Map.entry("IRON_HELMET", "Casco de Hierro"),
        Map.entry("IRON_CHESTPLATE", "Pechera de Hierro"),
        Map.entry("IRON_LEGGINGS", "Grebas de Hierro"),
        Map.entry("IRON_BOOTS", "Botas de Hierro"),
        Map.entry("IRON_SWORD", "Espada de Hierro"),
        Map.entry("DIAMOND_HELMET", "Casco de Diamante"),
        Map.entry("DIAMOND_CHESTPLATE", "Pechera de Diamante"),
        Map.entry("DIAMOND_LEGGINGS", "Grebas de Diamante"),
        Map.entry("DIAMOND_BOOTS", "Botas de Diamante"),
        Map.entry("DIAMOND_SWORD", "Espada de Diamante"),
        Map.entry("NETHERITE_HELMET", "Casco de Netherita"),
        Map.entry("NETHERITE_CHESTPLATE", "Pechera de Netherita"),
        Map.entry("NETHERITE_LEGGINGS", "Grebas de Netherita"),
        Map.entry("NETHERITE_BOOTS", "Botas de Netherita"),
        Map.entry("NETHERITE_SWORD", "Espada de Netherita"),
        Map.entry("NETHERITE_PICKAXE", "Pico de Netherita"),
        Map.entry("FISHING_ROD", "Caña de Pescar"),
        Map.entry("minecraft:netherite_ingot", "Lingote de Netherita"),
        Map.entry("minecraft:magma_cream", "Crema de Magma"),
        Map.entry("minecraft:diamond", "Diamante"),
        Map.entry("minecraft:elytra", "Elitras"),
        Map.entry("minecraft:shulker_shell", "Caparazón de Shulker"),
        Map.entry("SHULKER_BOX", "Shulker Box (vacía)"),
        Map.entry("ctm:osmium_rune_plate", "Placa Rúnica de Osmio"),
        Map.entry("ctm:iridium_rune_plate", "Placa Rúnica de Iridio"),
        Map.entry("ctm:netherite_fishing_rod", "Caña de Pescar de Netherite")
    );

    public record ForgeOutcome(
        boolean success,
        String errorMessage,
        ForgeRecipe recipe,
        ForgeRarity rarity,
        ForgeEffect effect,
        int effectTier,
        int preservedEnchantments,
        double solesSpent,
        double xpGranted,
        boolean usedCatalyst,
        boolean sentToMailbox,
        String finalDisplayTitle
    ) {
        public static ForgeOutcome failure(String reason) {
            return new ForgeOutcome(false, reason, null, null, null, 0, 0, 0.0, 0.0, false, false, "");
        }
    }

    public record ReforgablePiece(
        int slot,
        ForgeRecipe recipe,
        boolean inMainHand,
        Optional<ForgeRarity> currentRarity,
        Optional<ForgeEffect> currentEffect,
        int currentTier,
        int enchantCount,
        boolean hasOverchargedEnchant,
        ItemStack snapshot
    ) {}

    private final ChichaTuMinecraftCore plugin;

    public ForgeService(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    // ==================== PURE HELPERS (JUNIT 5 TESTABLE) ====================

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    /**
     * Resolves the underlying progression recipe used for Reforge cost, level, XP, and catalyst
     * so style-converted items (e.g. ctm:iridium_dark_*) reforge with normal Iridium LATE values.
     */
    public static ForgeRecipe resolveReforgeBasis(ForgeRecipe recipe) {
        if (recipe != null && recipe.isStyleConversion()) {
            return ForgeRecipeCatalog.findByResultCustomId(recipe.baseCustomId()).orElse(recipe);
        }
        return recipe;
    }

    /**
     * Computes the reduced S/ cost for reforging an existing forged catalog piece (40% of base cost).
     */
    public static double computeReforgeCost(ForgeRecipe recipe) {
        if (recipe == null) {
            throw new IllegalArgumentException("ForgeRecipe must not be null");
        }
        return computeReforgeCost(resolveReforgeBasis(recipe).costSoles());
    }

    public static double computeReforgeCost(double baseCostSoles) {
        if (!Double.isFinite(baseCostSoles) || baseCostSoles <= 0.0) {
            return MIN_REFORGE_COST;
        }
        double scaled = Math.round(baseCostSoles * REFORGE_COST_RATIO);
        return Math.max(MIN_REFORGE_COST, scaled);
    }

    /**
     * Computes proportional reduced base forge XP for reforging (40% of recipe forgeXpReward).
     */
    public static double computeReforgeBaseXp(ForgeRecipe recipe) {
        if (recipe == null) {
            throw new IllegalArgumentException("ForgeRecipe must not be null");
        }
        return computeReforgeBaseXp(resolveReforgeBasis(recipe).forgeXpReward());
    }

    public static double computeReforgeBaseXp(double baseForgeXp) {
        if (!Double.isFinite(baseForgeXp) || baseForgeXp <= 0.0) {
            return MIN_REFORGE_BASE_XP;
        }
        double scaled = Math.round(baseForgeXp * REFORGE_XP_RATIO * 10.0) / 10.0;
        return Math.max(MIN_REFORGE_BASE_XP, scaled);
    }

    /**
     * Merges recipe ingredients with the optional catalyst (+1) when enabled.
     * Critical for Late recipes where the catalyst item is also a base ingredient (e.g. ctm:amaru_scale).
     */
    public static Map<String, Integer> totalRequiredIngredients(ForgeRecipe recipe, boolean useCatalyst) {
        if (recipe == null) {
            return Map.of();
        }
        Map<String, Integer> merged = new LinkedHashMap<>(recipe.ingredients());
        if (useCatalyst && recipe.hasCatalyst()) {
            merged.merge(recipe.catalystId(), 1, Integer::sum);
        }
        return Collections.unmodifiableMap(merged);
    }

    /**
     * Pure enchantment preservation mapper (JUnit 5 testable):
     * preserves EVERY enchantment and level >= 1 without clamping to vanilla max levels
     * (so Block 4B overcharged +1 levels such as Sharpness 6 or Efficiency 6 remain intact).
     */
    public static Map<String, Integer> preserveAllEnchantments(Map<String, Integer> sourceEnchants) {
        if (sourceEnchants == null || sourceEnchants.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> preserved = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : sourceEnchants.entrySet()) {
            String key = entry.getKey();
            Integer lvl = entry.getValue();
            if (key != null && !key.isBlank() && lvl != null && lvl > 0) {
                preserved.put(key, lvl);
            }
        }
        return Collections.unmodifiableMap(preserved);
    }

    /**
     * Pure pre-validation for Forge requirements (useful for both GUI indicators and JUnit 5).
     * Returns empty Optional if all requirements are met, or an error description otherwise.
     */
    public static Optional<String> validateForgeEligibility(
        int blacksmithLevel,
        ForgeRecipe recipe,
        boolean hasBasePiece,
        Map<String, Integer> availableCounts,
        boolean useCatalyst,
        double playerBalanceSoles
    ) {
        if (recipe == null) {
            return Optional.of("Receta inválida.");
        }
        if (blacksmithLevel <= 0) {
            return Optional.of("Debes desbloquear el oficio Herrero en /jobs.");
        }
        if (!recipe.canCraftAtLevel(blacksmithLevel)) {
            return Optional.of("Requiere Herrero Nv." + recipe.minBlacksmithLevel()
                + " (tienes Nv." + blacksmithLevel + ").");
        }
        if (!hasBasePiece) {
            if (recipe.hasCustomBase()) {
                return Optional.of("Falta pieza base: " + friendlyItemName(recipe.requiredBaseItemId()) + ".");
            }
            return Optional.of("Falta pieza base vanilla: " + friendlyItemName(recipe.baseVanillaMaterialName()) + ".");
        }
        Map<String, Integer> needed = totalRequiredIngredients(recipe, useCatalyst);
        for (Map.Entry<String, Integer> req : needed.entrySet()) {
            int have = availableCounts != null ? availableCounts.getOrDefault(req.getKey(), 0) : 0;
            if (have < req.getValue()) {
                return Optional.of("Faltan materiales: " + friendlyItemName(req.getKey())
                    + " (" + have + "/" + req.getValue() + ").");
            }
        }
        if (playerBalanceSoles + 1e-6 < recipe.costSoles()) {
            return Optional.of("Saldo insuficiente: necesitas " + TextUtil.formatSoles(recipe.costSoles()) + ".");
        }
        return Optional.empty();
    }

    /**
     * Pure pre-validation for Reforge requirements.
     */
    public static Optional<String> validateReforgeEligibility(
        int blacksmithLevel,
        ForgeRecipe recipe,
        boolean useCatalyst,
        int availableCatalystCount,
        double playerBalanceSoles
    ) {
        if (recipe == null) {
            return Optional.of("La pieza no pertenece al catálogo de forja.");
        }
        if (blacksmithLevel <= 0) {
            return Optional.of("Debes desbloquear el oficio Herrero en /jobs.");
        }
        ForgeRecipe basis = resolveReforgeBasis(recipe);
        if (!basis.canCraftAtLevel(blacksmithLevel)) {
            return Optional.of("Requiere Herrero Nv." + basis.minBlacksmithLevel()
                + " para reforjar esta pieza.");
        }
        if (useCatalyst && basis.hasCatalyst() && availableCatalystCount < 1) {
            return Optional.of("Falta catalizador: " + friendlyItemName(basis.catalystId()) + " (0/1).");
        }
        double cost = computeReforgeCost(basis);
        if (playerBalanceSoles + 1e-6 < cost) {
            return Optional.of("Saldo insuficiente para reforjar: necesitas " + TextUtil.formatSoles(cost) + ".");
        }
        return Optional.empty();
    }

    public static String friendlyItemName(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return "Ítem";
        }
        String direct = FRIENDLY_ITEM_NAMES.get(itemId);
        if (direct != null) {
            return direct;
        }
        String upper = itemId.toUpperCase(Locale.ROOT);
        String byUpper = FRIENDLY_ITEM_NAMES.get(upper);
        if (byUpper != null) {
            return byUpper;
        }
        Optional<ForgeRecipe> recipe = ForgeRecipeCatalog.findByResultCustomId(itemId);
        if (recipe.isPresent()) {
            return recipe.get().displayName();
        }
        String stripped = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        String[] parts = stripped.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? itemId : sb.toString();
    }

    // ==================== BUKKIT INVENTORY INSPECTION HELPERS ====================

    /**
     * Copies ALL enchantments from source onto target using addUnsafeEnchantment(...)
     * so vanilla and Block 4B overcharged (+1) levels are preserved without clamping.
     */
    public static int copyEnchantmentsUnsafe(ItemStack source, ItemStack target) {
        if (source == null || target == null) {
            return 0;
        }
        Map<Enchantment, Integer> enchants = source.getEnchantments();
        int copied = 0;
        for (Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
            Enchantment ench = entry.getKey();
            Integer level = entry.getValue();
            if (ench != null && level != null && level > 0) {
                target.addUnsafeEnchantment(ench, level);
                copied++;
            }
        }
        return copied;
    }

    public static boolean hasOverchargedEnchantment(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        for (Map.Entry<Enchantment, Integer> entry : item.getEnchantments().entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > entry.getKey().getMaxLevel()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Matches a vanilla base equipment piece strictly (rejects any custom ctm: item sharing the base Material).
     */
    public static boolean isVanillaBasePiece(ItemStack item, String baseVanillaMaterialName) {
        if (item == null || item.getType().isAir() || baseVanillaMaterialName == null) {
            return false;
        }
        if (ItemUtil.getCustomId(item) != null) {
            return false;
        }
        String matName = item.getType().name();
        if ("SHULKER_BOX".equalsIgnoreCase(baseVanillaMaterialName)) {
            return ("SHULKER_BOX".equals(matName) || matName.endsWith("_SHULKER_BOX"))
                && MarketManager.isShulkerEmpty(item.getItemMeta());
        }
        return matName.equalsIgnoreCase(baseVanillaMaterialName);
    }

    /**
     * Matches a recipe ingredient:
     * - ctm:* validated strictly via ItemUtil.isCustomId
     * - minecraft:* / vanilla validated by material name AND ensuring ItemUtil.getCustomId(item) == null
     */
    public static boolean matchesIngredient(ItemStack item, String ingredientId) {
        if (item == null || item.getType().isAir() || ingredientId == null || ingredientId.isBlank()) {
            return false;
        }
        if (ingredientId.startsWith("ctm:")) {
            return ItemUtil.isCustomId(item, ingredientId);
        }
        if (ItemUtil.getCustomId(item) != null) {
            return false;
        }
        String matName = ingredientId.contains(":")
            ? ingredientId.substring(ingredientId.indexOf(':') + 1)
            : ingredientId;
        return item.getType().name().equalsIgnoreCase(matName);
    }

    /**
     * Matches the required base piece for a ForgeRecipe:
     * - Style conversion: strict custom ID match (e.g. ctm:iridium_helmet)
     * - Progression recipe: strict vanilla material match (rejects custom ctm: items)
     */
    public static boolean isMatchingBasePiece(ItemStack item, ForgeRecipe recipe) {
        if (item == null || item.getType().isAir() || recipe == null) {
            return false;
        }
        if (recipe.hasCustomBase()) {
            if (!ItemUtil.isCustomId(item, recipe.baseCustomId())) {
                return false;
            }
            if (ExpandedShulkerMath.isExpandedShulkerId(recipe.baseCustomId())) {
                ChichaTuMinecraftCore core = ChichaTuMinecraftCore.get();
                String sid = ExpandedShulkerManager.readShulkerUuid(item);
                if (core != null && core.expandedShulkers() != null && core.expandedShulkers().isShulkerLocked(sid)) {
                    return false;
                }
            }
            return true;
        }
        return isVanillaBasePiece(item, recipe.baseVanillaMaterialName());
    }

    /**
     * Finds the best storage slot (0..35) matching the recipe's required base piece.
     * Prioritizes the player's main hand slot, then the highest-enchanted matching piece in storage.
     */
    public int findBasePieceSlot(Player player, ForgeRecipe recipe) {
        if (player == null || recipe == null) {
            return -1;
        }
        ItemStack[] storage = player.getInventory().getStorageContents();
        int heldSlot = player.getInventory().getHeldItemSlot();
        if (heldSlot >= 0 && heldSlot < storage.length && isMatchingBasePiece(storage[heldSlot], recipe)) {
            return heldSlot;
        }
        int bestSlot = -1;
        int bestScore = -1;
        for (int i = 0; i < storage.length; i++) {
            ItemStack item = storage[i];
            if (isMatchingBasePiece(item, recipe)) {
                int score = item.getEnchantments().size() * 10
                    + (hasOverchargedEnchantment(item) ? 5 : 0)
                    + (ForgeMetadata.getRarity(item).map(r -> r.ordinal() + 1).orElse(0));
                if (bestSlot == -1 || score > bestScore) {
                    bestSlot = i;
                    bestScore = score;
                }
            }
        }
        return bestSlot;
    }

    private static void preserveArmorClassAndLore(ItemStack source, ItemStack target) {
        ItemMeta srcMeta = source.getItemMeta();
        ItemMeta dstMeta = target.getItemMeta();
        if (srcMeta == null || dstMeta == null) return;

        String armorClass = srcMeta.getPersistentDataContainer()
            .get(ArmorSetManager.KEY_ARMOR_CLASS_PDC, PersistentDataType.STRING);
        if (armorClass != null && !armorClass.isBlank()) {
            dstMeta.getPersistentDataContainer().set(ArmorSetManager.KEY_ARMOR_CLASS_PDC, PersistentDataType.STRING, armorClass);
        }

        if (srcMeta.lore() != null) {
            List<Component> dstLore = dstMeta.lore() != null ? new ArrayList<>(dstMeta.lore()) : new ArrayList<>();
            boolean hasInheritedLine = dstLore.stream()
                .anyMatch(c -> PLAIN.serialize(c).contains("Identidad heredada:"));
            if (!hasInheritedLine) {
                for (Component line : srcMeta.lore()) {
                    if (PLAIN.serialize(line).contains("Identidad heredada:")) {
                        dstLore.add(line);
                    }
                }
                dstMeta.lore(dstLore);
            }
        }

        if (srcMeta instanceof Damageable srcDmg && dstMeta instanceof Damageable dstDmg) {
            int maxDmg = target.getType().getMaxDurability();
            if (dstDmg.hasMaxDamage()) {
                maxDmg = dstDmg.getMaxDamage();
            }
            int dmg = Math.max(0, srcDmg.getDamage());
            if (maxDmg > 1) {
                dmg = Math.min(dmg, maxDmg - 1);
            }
            dstDmg.setDamage(dmg);
        }

        target.setItemMeta(dstMeta);
    }

    /**
     * Finds the best storage slot (0..35) containing the vanilla base piece.
     * Prioritizes the player's main hand slot, then the highest-enchanted matching piece in storage.
     */
    public int findBasePieceSlot(Player player, String baseVanillaMaterialName) {
        if (player == null || baseVanillaMaterialName == null) {
            return -1;
        }
        ItemStack[] storage = player.getInventory().getStorageContents();
        int heldSlot = player.getInventory().getHeldItemSlot();
        if (heldSlot >= 0 && heldSlot < storage.length && isVanillaBasePiece(storage[heldSlot], baseVanillaMaterialName)) {
            return heldSlot;
        }
        int bestSlot = -1;
        int bestEnchantScore = -1;
        for (int i = 0; i < storage.length; i++) {
            ItemStack item = storage[i];
            if (isVanillaBasePiece(item, baseVanillaMaterialName)) {
                int score = item.getEnchantments().size() * 10 + (hasOverchargedEnchantment(item) ? 5 : 0);
                if (bestSlot == -1 || score > bestEnchantScore) {
                    bestSlot = i;
                    bestEnchantScore = score;
                }
            }
        }
        return bestSlot;
    }

    public int countIngredientInStorage(Player player, String ingredientId) {
        return countIngredientInStorage(player, ingredientId, -1);
    }

    public int countIngredientInStorage(Player player, String ingredientId, int excludeSlot) {
        if (player == null || ingredientId == null) {
            return 0;
        }
        ItemStack[] storage = player.getInventory().getStorageContents();
        int total = 0;
        for (int i = 0; i < storage.length; i++) {
            if (i == excludeSlot) continue;
            ItemStack item = storage[i];
            if (matchesIngredient(item, ingredientId)) {
                total += item.getAmount();
            }
        }
        return total;
    }

    public Map<String, Integer> snapshotAvailableCounts(Player player, ForgeRecipe recipe, boolean useCatalyst) {
        Map<String, Integer> needed = totalRequiredIngredients(recipe, useCatalyst);
        Map<String, Integer> available = new LinkedHashMap<>();
        for (String id : needed.keySet()) {
            available.put(id, countIngredientInStorage(player, id));
        }
        return available;
    }

    /**
     * Scans main hand and storage (0..35) for catalog ctm: equipment eligible for reforging.
     * Main hand piece (if reforgable) is placed first in the list.
     */
    public List<ReforgablePiece> detectReforgablePieces(Player player) {
        if (player == null) {
            return List.of();
        }
        ItemStack[] storage = player.getInventory().getStorageContents();
        int heldSlot = player.getInventory().getHeldItemSlot();
        List<ReforgablePiece> result = new ArrayList<>();

        if (heldSlot >= 0 && heldSlot < storage.length) {
            buildReforgable(heldSlot, storage[heldSlot], true).ifPresent(result::add);
        }
        for (int i = 0; i < storage.length; i++) {
            if (i == heldSlot) continue;
            buildReforgable(i, storage[i], false).ifPresent(result::add);
        }
        return result;
    }

    private Optional<ReforgablePiece> buildReforgable(int slot, ItemStack item, boolean inMainHand) {
        if (item == null || item.getType().isAir() || item.getAmount() != 1) {
            return Optional.empty();
        }
        String customId = ItemUtil.getCustomId(item);
        if (customId == null || ExpandedShulkerMath.isExpandedShulkerId(customId)) {
            return Optional.empty();
        }
        Optional<ForgeRecipe> recipeOpt = ForgeRecipeCatalog.findByResultCustomId(customId);
        if (recipeOpt.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ReforgablePiece(
            slot,
            recipeOpt.get(),
            inMainHand,
            ForgeMetadata.getRarity(item),
            ForgeMetadata.getEffect(item),
            ForgeMetadata.getEffectTier(item),
            item.getEnchantments().size(),
            hasOverchargedEnchantment(item),
            item.clone()
        ));
    }

    // ==================== ATOMIC FORGE TRANSACTION ====================

    public ForgeOutcome forge(Player player, ForgeRecipe recipe, boolean useCatalyst) {
        if (player == null || !player.isOnline()) {
            return ForgeOutcome.failure("Jugador no disponible.");
        }
        if (!AuthBridge.isAuthenticated(player)) {
            return ForgeOutcome.failure("Debes iniciar sesión antes de forjar.");
        }
        if (recipe == null) {
            return ForgeOutcome.failure("Receta inválida.");
        }

        int blacksmithLevel = plugin.jobs().getJobLevel(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        boolean applyCatalyst = useCatalyst && !recipe.isStyleConversion() && !recipe.isCustomUpgrade() && recipe.hasCatalyst();
        int baseSlot = findBasePieceSlot(player, recipe);
        Map<String, Integer> availableCounts = snapshotAvailableCounts(player, recipe, applyCatalyst);
        double balance = plugin.eco().getBalance(player);

        Optional<String> validationError = validateForgeEligibility(
            blacksmithLevel, recipe, baseSlot >= 0, availableCounts, applyCatalyst, balance
        );
        if (validationError.isPresent()) {
            return ForgeOutcome.failure(validationError.get());
        }

        // Pre-build CraftEngine item BEFORE touching S/ or inventory
        ItemStack built = ItemUtil.buildItem(recipe.resultCustomId(), 1);
        if (built == null || built.getType().isAir() || !ItemUtil.isCustomId(built, recipe.resultCustomId())) {
            plugin.getLogger().warning("ForgeService: CraftEngine no devolvió el ítem custom '" + recipe.resultCustomId() + "'. Abortando forja.");
            return ForgeOutcome.failure("El ítem " + recipe.resultCustomId() + " no está cargado en CraftEngine. Contacta a un admin.");
        }

        ItemStack[] backupStorage = deepCloneStorage(player.getInventory().getStorageContents());
        ItemStack[] workingStorage = deepCloneStorage(backupStorage);

        // Withdraw Soles first; if withdraw fails, nothing was touched
        if (!plugin.eco().withdraw(player, recipe.costSoles())) {
            return ForgeOutcome.failure("No se pudo cobrar " + TextUtil.formatSoles(recipe.costSoles()) + " (saldo insuficiente).");
        }

        boolean rolledBack = false;
        try {
            // 1. Consume exact base piece (custom Iridium for style conversion, or vanilla base) from baseSlot
            ItemStack baseStack = (baseSlot >= 0 && baseSlot < workingStorage.length) ? workingStorage[baseSlot] : null;
            if (!isMatchingBasePiece(baseStack, recipe)) {
                rollbackTransaction(player, backupStorage, recipe.costSoles());
                rolledBack = true;
                return ForgeOutcome.failure("La pieza base cambió durante la operación. Todo cancelado y reembolsado.");
            }
            ItemStack baseSnapshot = baseStack.clone();
            baseSnapshot.setAmount(1);
            if (baseStack.getAmount() > 1) {
                baseStack.setAmount(baseStack.getAmount() - 1);
            } else {
                workingStorage[baseSlot] = null;
            }

            // 2. Consume exact merged ingredients (+ optional catalyst) from workingStorage
            Map<String, Integer> required = totalRequiredIngredients(recipe, applyCatalyst);
            for (Map.Entry<String, Integer> req : required.entrySet()) {
                if (!consumeFromWorkingStorage(workingStorage, req.getKey(), req.getValue(), -1)) {
                    rollbackTransaction(player, backupStorage, recipe.costSoles());
                    rolledBack = true;
                    return ForgeOutcome.failure("Faltaron materiales (" + friendlyItemName(req.getKey()) + ") al confirmar. Todo reembolsado.");
                }
            }

            // 3. Copy ALL enchantments (including +1 overcharged) from base piece to forged item
            int preservedEnchants = copyEnchantmentsUnsafe(baseSnapshot, built);

            // 4. Shulkers expandidas / conversiones / upgrades custom / progresión normal
            ForgeRarity rolledRarity;
            ForgeEffect rolledEffect;
            int effectTier;
            int shulkerTier = ExpandedShulkerMath.tierForCustomId(recipe.resultCustomId());
            if (shulkerTier > 0) {
                rolledRarity = ForgeRarity.COMUN;
                rolledEffect = null;
                effectTier = 0;
                if (plugin.expandedShulkers() != null) {
                    plugin.expandedShulkers().transferOrInitializeOnForge(baseSnapshot, built, shulkerTier);
                }
            } else if (recipe.isStyleConversion()) {
                preserveArmorClassAndLore(baseSnapshot, built);
                Optional<ForgeRarity> existingRarity = ForgeMetadata.getRarity(baseSnapshot);
                rolledRarity = existingRarity.orElse(ForgeRarity.COMUN);
                rolledEffect = ForgeMetadata.getEffect(baseSnapshot).orElse(null);
                effectTier = ForgeMetadata.effectTierForRarity(rolledRarity);
                if (existingRarity.isPresent()) {
                    ForgeMetadata.applyForgeMetadata(built, recipe.displayName(), rolledRarity, rolledEffect);
                }
                SorceryMetadata.preserveImbues(baseSnapshot, built);
            } else if (recipe.isCustomUpgrade()) {
                // Upgrade puro sobre pieza custom (ej. Pechera -> Pechera Alada):
                // NUNCA re-rollea rareza ni efecto de forja; preserva 100% metadatos e imbuiciones.
                preserveArmorClassAndLore(baseSnapshot, built);
                Optional<ForgeRarity> existingRarity = ForgeMetadata.getRarity(baseSnapshot);
                rolledRarity = existingRarity.orElse(ForgeRarity.COMUN);
                rolledEffect = ForgeMetadata.getEffect(baseSnapshot).orElse(null);
                effectTier = ForgeMetadata.effectTierForRarity(rolledRarity);
                if (existingRarity.isPresent()) {
                    ForgeMetadata.applyForgeMetadata(built, recipe.displayName(), rolledRarity, rolledEffect);
                }
                SorceryMetadata.preserveImbues(baseSnapshot, built);
            } else {
                double catalystBonus = applyCatalyst ? recipe.catalystRarityBonus() : 0.0;
                rolledRarity = JobPerksManager.rollBlacksmithRarity(
                    blacksmithLevel, catalystBonus, ThreadLocalRandom.current().nextDouble()
                );
                rolledEffect = ForgeEffect.rollForCategoryAndRarity(
                    recipe.category(), rolledRarity, ThreadLocalRandom.current().nextDouble()
                ).orElse(null);
                effectTier = ForgeMetadata.effectTierForRarity(rolledRarity);

                ForgeMetadata.applyForgeMetadata(built, recipe.displayName(), rolledRarity, rolledEffect);
            }

            if (recipe.category() == ForgeCategory.ARMOR) {
                ArmorTrimService.preserveTrimAndEvolution(baseSnapshot, built);
                if (recipe.resultCustomId().endsWith("_elytra_chestplate")) {
                    try {
                        built.setData(DataComponentTypes.GLIDER);
                    } catch (Throwable ignored) {
                    }
                }
            }

            // 5. Commit consumed inventory atomically
            player.getInventory().setStorageContents(workingStorage);

            // 6. Deliver forged piece to inventory; overflow goes safely to /recompensas
            boolean sentToMailbox = false;
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(built);
            if (!overflow.isEmpty()) {
                for (ItemStack left : overflow.values()) {
                    plugin.db().addPendingReward(
                        player.getUniqueId(),
                        (recipe.isStyleConversion() ? "Estilo (" : "Forja (") + recipe.displayName() + ")",
                        recipe.resultCustomId(),
                        left.getAmount(),
                        ItemUtil.serializeBase64(left)
                    );
                }
                sentToMailbox = true;
            }

            // 7. Credit Blacksmith Forge XP (0 XP for cosmetic style conversions)
            double xpGranted = recipe.forgeXpReward() > 0.0
                ? plugin.jobs().grantBlacksmithForgeXp(player, recipe.forgeXpReward(), recipe.costSoles())
                : 0.0;

            String finalTitle = ForgeMetadata.formatDynamicTitlePlain(recipe.displayName(), rolledRarity, rolledEffect);
            return new ForgeOutcome(
                true,
                "",
                recipe,
                rolledRarity,
                rolledEffect,
                effectTier,
                preservedEnchants,
                recipe.costSoles(),
                xpGranted,
                applyCatalyst,
                sentToMailbox,
                finalTitle
            );
        } catch (Throwable t) {
            if (!rolledBack) {
                rollbackTransaction(player, backupStorage, recipe.costSoles());
            }
            plugin.getLogger().log(Level.WARNING, "ForgeService: error inesperado al forjar " + recipe.id() + " para " + player.getName(), t);
            return ForgeOutcome.failure("Error interno al forjar; tu dinero e ítems fueron restaurados.");
        }
    }

    // ==================== ATOMIC REFORGE TRANSACTION ====================

    public ForgeOutcome reforge(Player player, int targetSlot, boolean useCatalyst) {
        if (player == null || !player.isOnline()) {
            return ForgeOutcome.failure("Jugador no disponible.");
        }
        if (!AuthBridge.isAuthenticated(player)) {
            return ForgeOutcome.failure("Debes iniciar sesión antes de reforjar.");
        }

        ItemStack[] currentStorage = player.getInventory().getStorageContents();
        if (targetSlot < 0 || targetSlot >= currentStorage.length) {
            return ForgeOutcome.failure("Ranura de inventario inválida.");
        }
        ItemStack target = currentStorage[targetSlot];
        if (target == null || target.getType().isAir() || target.getAmount() != 1) {
            return ForgeOutcome.failure("No se encontró una pieza válida en esa ranura.");
        }

        String customId = ItemUtil.getCustomId(target);
        Optional<ForgeRecipe> recipeOpt = ForgeRecipeCatalog.findByResultCustomId(customId);
        if (recipeOpt.isEmpty()) {
            return ForgeOutcome.failure("Esa pieza no es un equipo forjable del catálogo.");
        }
        ForgeRecipe recipe = recipeOpt.get();
        ForgeRecipe reforgeBasis = resolveReforgeBasis(recipe);

        int blacksmithLevel = plugin.jobs().getJobLevel(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        boolean applyCatalyst = useCatalyst && reforgeBasis.hasCatalyst();
        int catalystCount = applyCatalyst ? countIngredientInStorage(player, reforgeBasis.catalystId(), targetSlot) : 0;
        double balance = plugin.eco().getBalance(player);

        Optional<String> validationError = validateReforgeEligibility(
            blacksmithLevel, recipe, applyCatalyst, catalystCount, balance
        );
        if (validationError.isPresent()) {
            return ForgeOutcome.failure(validationError.get());
        }

        double reforgeCost = computeReforgeCost(reforgeBasis);
        ItemStack[] backupStorage = deepCloneStorage(currentStorage);
        ItemStack[] workingStorage = deepCloneStorage(backupStorage);

        if (!plugin.eco().withdraw(player, reforgeCost)) {
            return ForgeOutcome.failure("No se pudo cobrar " + TextUtil.formatSoles(reforgeCost) + " para reforjar.");
        }

        boolean rolledBack = false;
        try {
            ItemStack workingTarget = workingStorage[targetSlot];
            if (workingTarget == null || workingTarget.getAmount() != 1 || !ItemUtil.isCustomId(workingTarget, recipe.resultCustomId())) {
                rollbackTransaction(player, backupStorage, reforgeCost);
                rolledBack = true;
                return ForgeOutcome.failure("La pieza a reforjar cambió. Operación cancelada y reembolsada.");
            }

            if (applyCatalyst) {
                if (!consumeFromWorkingStorage(workingStorage, reforgeBasis.catalystId(), 1, targetSlot)) {
                    rollbackTransaction(player, backupStorage, reforgeCost);
                    rolledBack = true;
                    return ForgeOutcome.failure("Faltó el catalizador al confirmar la reforja. Todo reembolsado.");
                }
            }

            // Clone target so all enchantments (+1 included), durability, and CraftEngine data remain intact
            ItemStack reforged = workingTarget.clone();
            int preservedEnchants = reforged.getEnchantments().size();

            double catalystBonus = applyCatalyst ? reforgeBasis.catalystRarityBonus() : 0.0;
            ForgeRarity newRarity = JobPerksManager.rollBlacksmithRarity(
                blacksmithLevel, catalystBonus, ThreadLocalRandom.current().nextDouble()
            );
            ForgeEffect newEffect = ForgeEffect.rollForCategoryAndRarity(
                recipe.category(), newRarity, ThreadLocalRandom.current().nextDouble()
            ).orElse(null);
            int newTier = ForgeMetadata.effectTierForRarity(newRarity);

            ForgeMetadata.applyForgeMetadata(reforged, recipe.displayName(), newRarity, newEffect);
            if (recipe.category() == ForgeCategory.ARMOR) {
                ArmorTrimService.refreshTrimLoreIfPresent(reforged);
            }

            workingStorage[targetSlot] = reforged;
            player.getInventory().setStorageContents(workingStorage);

            double reforgeBaseXp = computeReforgeBaseXp(reforgeBasis);
            double xpGranted = plugin.jobs().grantBlacksmithForgeXp(player, reforgeBaseXp, reforgeCost);
            String finalTitle = ForgeMetadata.formatDynamicTitlePlain(recipe.displayName(), newRarity, newEffect);

            return new ForgeOutcome(
                true,
                "",
                recipe,
                newRarity,
                newEffect,
                newTier,
                preservedEnchants,
                reforgeCost,
                xpGranted,
                applyCatalyst,
                false,
                finalTitle
            );
        } catch (Throwable t) {
            if (!rolledBack) {
                rollbackTransaction(player, backupStorage, reforgeCost);
            }
            plugin.getLogger().log(Level.WARNING, "ForgeService: error inesperado al reforjar " + recipe.id() + " para " + player.getName(), t);
            return ForgeOutcome.failure("Error interno al reforjar; tu dinero e ítems fueron restaurados.");
        }
    }

    // ==================== INTERNAL TRANSACTION HELPERS ====================

    private static ItemStack[] deepCloneStorage(ItemStack[] source) {
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i] != null ? source[i].clone() : null;
        }
        return copy;
    }

    private static boolean consumeFromWorkingStorage(ItemStack[] storage, String ingredientId, int needed, int excludeSlot) {
        int remaining = needed;
        for (int i = 0; i < storage.length && remaining > 0; i++) {
            if (i == excludeSlot) continue;
            ItemStack item = storage[i];
            if (matchesIngredient(item, ingredientId)) {
                int take = Math.min(remaining, item.getAmount());
                if (item.getAmount() > take) {
                    item.setAmount(item.getAmount() - take);
                } else {
                    storage[i] = null;
                }
                remaining -= take;
            }
        }
        return remaining == 0;
    }

    private void rollbackTransaction(Player player, ItemStack[] backupStorage, double solesToRefund) {
        try {
            player.getInventory().setStorageContents(backupStorage);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "ForgeService: fallo restaurando inventario en rollback para " + player.getName(), t);
        }
        if (solesToRefund > 0.0) {
            plugin.eco().deposit(player, solesToRefund);
        }
    }
}
