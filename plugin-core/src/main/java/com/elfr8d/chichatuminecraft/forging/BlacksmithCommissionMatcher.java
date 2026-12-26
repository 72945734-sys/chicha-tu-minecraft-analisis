package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure validator and durability-proportional payout calculator for Blacksmith Commissions.
 *
 * Rules:
 * - Vanilla items must have matching Material AND NO custom_id.
 * - Custom items (ctm:) must match exact ItemUtil.getCustomId().
 * - Every required vanilla enchantment is accepted if itemLevel >= requiredLevel
 *   (including overcharged +1 levels if the player chooses to submit them); extra enchants allowed.
 * - If a ForgeEffect is required (top commission), item must carry that effect at tier >= minTier.
 * - Payout scales proportionally with remaining durability (100% -> 100%, 50% -> 50%).
 */
public final class BlacksmithCommissionMatcher {

    public record ItemSnapshot(
        String materialName,
        String customId,
        Map<String, Integer> enchantments,
        ForgeEffect forgeEffect,
        int forgeEffectTier,
        int damage,
        int maxDamage
    ) {}

    public record MatchResult(
        boolean matches,
        List<String> missingReasons,
        double durabilityRatio,
        double adjustedPayout
    ) {}

    private BlacksmithCommissionMatcher() {}

    public static MatchResult evaluate(BlacksmithCommission commission, ItemSnapshot item, double minDurabilityRatio) {
        if (commission == null || item == null) {
            return new MatchResult(false, List.of("Ítem inválido"), 0.0, 0.0);
        }
        List<String> reasons = new ArrayList<>();

        // 1. Validate item identity
        if (commission.customItem()) {
            if (item.customId() == null || !commission.itemId().equalsIgnoreCase(item.customId())) {
                reasons.add("Requiere ítem custom: " + commission.itemDisplayName());
            }
        } else {
            if (item.customId() != null && !item.customId().isBlank()) {
                reasons.add("Debe ser " + commission.itemDisplayName() + " vanilla (no custom)");
            } else if (item.materialName() == null || !commission.fallbackMaterialName().equalsIgnoreCase(item.materialName())) {
                reasons.add("Requiere: " + commission.itemDisplayName());
            }
        }

        // 2. Validate required vanilla enchantments (level >= requiredLevel; extras allowed)
        Map<String, Integer> enchMap = item.enchantments() != null ? item.enchantments() : Map.of();
        for (Map.Entry<String, Integer> req : commission.requiredEnchantments().entrySet()) {
            String normKey = BlacksmithCommission.normalizeEnchantKey(req.getKey());
            int reqLvl = req.getValue();
            int actualLvl = enchMap.getOrDefault(normKey, 0);
            if (actualLvl < reqLvl) {
                reasons.add("Falta " + BlacksmithCommission.formatEnchantLabel(normKey, reqLvl)
                    + (actualLvl > 0 ? " (tiene Nv." + actualLvl + ")" : ""));
            }
        }

        // 3. Validate required ForgeEffect RPG trait (only on top commission)
        if (commission.requiresForgeEffect()) {
            if (item.forgeEffect() != commission.requiredForgeEffect()
                || item.forgeEffectTier() < commission.requiredForgeEffectMinTier()) {
                reasons.add("Falta efecto Forja: " + BlacksmithCommission.formatForgeEffectRequirement(
                    commission.requiredForgeEffect(), commission.requiredForgeEffectMinTier()));
            }
        }

        // 4. Compute remaining durability ratio
        double ratio = computeDurabilityRatio(item.damage(), item.maxDamage());
        double minRatio = Math.max(0.0, Math.min(1.0, minDurabilityRatio));
        if (ratio < minRatio) {
            int minPct = (int) Math.round(minRatio * 100.0);
            reasons.add("Durabilidad demasiado baja (mínimo " + minPct + "%)");
        }

        boolean ok = reasons.isEmpty();
        double payout = ok ? commission.payoutForDurabilityRatio(ratio) : 0.0;
        return new MatchResult(ok, List.copyOf(reasons), ratio, payout);
    }

    public static double computeDurabilityRatio(int damage, int maxDamage) {
        if (maxDamage <= 0) {
            return 1.0;
        }
        int safeDamage = Math.max(0, damage);
        int remaining = Math.max(0, maxDamage - safeDamage);
        return Math.max(0.0, Math.min(1.0, (double) remaining / maxDamage));
    }

    /**
     * Extracts a pure ItemSnapshot from a live Paper 26.3 ItemStack (including CraftEngine custom max_damage).
     */
    public static ItemSnapshot snapshotFromItemStack(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        String matName = item.getType().name();
        String customId = ItemUtil.getCustomId(item);

        Map<String, Integer> enchants = new LinkedHashMap<>();
        for (Map.Entry<Enchantment, Integer> entry : item.getEnchantments().entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) continue;
            String key = BlacksmithCommission.normalizeEnchantKey(entry.getKey().getKey().getKey());
            enchants.merge(key, entry.getValue(), Math::max);
        }

        ForgeEffect effect = ForgeMetadata.getEffect(item).orElse(null);
        int effectTier = ForgeMetadata.getEffectTier(item);

        int damage = 0;
        int maxDamage = item.getType().getMaxDurability();
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof Damageable dmg) {
            damage = Math.max(0, dmg.getDamage());
            if (dmg.hasMaxDamage()) {
                maxDamage = Math.max(1, dmg.getMaxDamage());
            }
        }
        return new ItemSnapshot(matName, customId, enchants, effect, effectTier, damage, maxDamage);
    }
}
