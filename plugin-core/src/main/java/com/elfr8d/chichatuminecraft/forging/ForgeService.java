package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.economy.JobPerksManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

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
        Map.entry("NETHERITE_PICKAXE", "Pico de Netherita")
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

    /**
     * Computes the reduced S/ cost for reforging an existing forged catalog piece (40% of base cost).
     */
    public static double computeReforgeCost(ForgeRecipe recipe) {
        if (recipe == null) {
            throw new IllegalArgumentException("ForgeRecipe must not be null");
        }
        return computeReforgeCost(recipe.costSoles());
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
        return computeReforgeBaseXp(recipe.forgeXpReward());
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
        if (!recipe.canCraftAtLevel(blacksmithLevel)) {
            return Optional.of("Requiere Herrero Nv." + recipe.minBlacksmithLevel()
                + " para reforjar esta pieza.");
        }
        if (useCatalyst && recipe.hasCatalyst() && availableCatalystCount < 1) {
            return Optional.of("Falta catalizador: " + friendlyItemName(recipe.catalystId()) + " (0/1).");
        }
        double cost = computeReforgeCost(recipe);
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
        return item.getType().name().equalsIgnoreCase(baseVanillaMaterialName);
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
        if (customId == null) {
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
        boolean applyCatalyst = useCatalyst && recipe.hasCatalyst();
        int baseSlot = findBasePieceSlot(player, recipe.baseVanillaMaterialName());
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
            // 1. Consume exact vanilla base piece from baseSlot
            ItemStack baseStack = (baseSlot >= 0 && baseSlot < workingStorage.length) ? workingStorage[baseSlot] : null;
            if (!isVanillaBasePiece(baseStack, recipe.baseVanillaMaterialName())) {
                rollbackTransaction(player, backupStorage, recipe.costSoles());
                rolledBack = true;
                return ForgeOutcome.failure("La pieza base vanilla cambió durante la forja. Operación cancelada.");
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

            // 4. Roll rarity & compatible special effect, then write PDC + title + lore
            double catalystBonus = applyCatalyst ? recipe.catalystRarityBonus() : 0.0;
            ForgeRarity rolledRarity = JobPerksManager.rollBlacksmithRarity(
                blacksmithLevel, catalystBonus, ThreadLocalRandom.current().nextDouble()
            );
            ForgeEffect rolledEffect = ForgeEffect.rollForCategoryAndRarity(
                recipe.category(), rolledRarity, ThreadLocalRandom.current().nextDouble()
            ).orElse(null);
            int effectTier = ForgeMetadata.effectTierForRarity(rolledRarity);

            ForgeMetadata.applyForgeMetadata(built, recipe.displayName(), rolledRarity, rolledEffect);

            // 5. Commit consumed inventory atomically
            player.getInventory().setStorageContents(workingStorage);

            // 6. Deliver forged piece to inventory; overflow goes safely to /recompensas
            boolean sentToMailbox = false;
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(built);
            if (!overflow.isEmpty()) {
                for (ItemStack left : overflow.values()) {
                    plugin.db().addPendingReward(
                        player.getUniqueId(),
                        "Forja (" + recipe.displayName() + ")",
                        recipe.resultCustomId(),
                        left.getAmount(),
                        ItemUtil.serializeBase64(left)
                    );
                }
                sentToMailbox = true;
            }

            // 7. Credit Blacksmith Forge XP
            double xpGranted = plugin.jobs().grantBlacksmithForgeXp(player, recipe.forgeXpReward(), recipe.costSoles());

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

        int blacksmithLevel = plugin.jobs().getJobLevel(player.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        boolean applyCatalyst = useCatalyst && recipe.hasCatalyst();
        int catalystCount = applyCatalyst ? countIngredientInStorage(player, recipe.catalystId(), targetSlot) : 0;
        double balance = plugin.eco().getBalance(player);

        Optional<String> validationError = validateReforgeEligibility(
            blacksmithLevel, recipe, applyCatalyst, catalystCount, balance
        );
        if (validationError.isPresent()) {
            return ForgeOutcome.failure(validationError.get());
        }

        double reforgeCost = computeReforgeCost(recipe);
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
                if (!consumeFromWorkingStorage(workingStorage, recipe.catalystId(), 1, targetSlot)) {
                    rollbackTransaction(player, backupStorage, reforgeCost);
                    rolledBack = true;
                    return ForgeOutcome.failure("Faltó el catalizador al confirmar la reforja. Todo reembolsado.");
                }
            }

            // Clone target so all enchantments (+1 included), durability, and CraftEngine data remain intact
            ItemStack reforged = workingTarget.clone();
            int preservedEnchants = reforged.getEnchantments().size();

            double catalystBonus = applyCatalyst ? recipe.catalystRarityBonus() : 0.0;
            ForgeRarity newRarity = JobPerksManager.rollBlacksmithRarity(
                blacksmithLevel, catalystBonus, ThreadLocalRandom.current().nextDouble()
            );
            ForgeEffect newEffect = ForgeEffect.rollForCategoryAndRarity(
                recipe.category(), newRarity, ThreadLocalRandom.current().nextDouble()
            ).orElse(null);
            int newTier = ForgeMetadata.effectTierForRarity(newRarity);

            ForgeMetadata.applyForgeMetadata(reforged, recipe.displayName(), newRarity, newEffect);

            workingStorage[targetSlot] = reforged;
            player.getInventory().setStorageContents(workingStorage);

            double reforgeBaseXp = computeReforgeBaseXp(recipe);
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
