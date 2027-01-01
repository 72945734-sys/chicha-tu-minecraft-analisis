package com.elfr8d.chichatuminecraft.fishing;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Factory and PDC validator for custom fish items with individual weight (kg) pricing.
 */
public final class FishItemFactory {

    public static final NamespacedKey PDC_CUSTOM_ID = new NamespacedKey("ctm", "custom_id");
    public static final NamespacedKey PDC_SPECIES_ID = new NamespacedKey("ctm", "fish_species_id");
    public static final NamespacedKey PDC_WEIGHT_KG = new NamespacedKey("ctm", "fish_weight_kg");

    public record CaughtFishInfo(
        FishSpecies species,
        double weightKg,
        double sellPriceSoles,
        FishingMath.SizeTier sizeTier
    ) {}

    private FishItemFactory() {}

    public static ItemStack buildCustomFish(FishSpecies species, double weightKg) {
        if (species == null) {
            throw new IllegalArgumentException("species must not be null");
        }
        double safeWeight = (Double.isFinite(weightKg) && weightKg > 0.0)
            ? Math.round(weightKg * 100.0) / 100.0
            : species.avgWeightKg();
        double sellPrice = FishingMath.computeWeightSellPrice(species.basePriceSoles(), species.avgWeightKg(), safeWeight);
        FishingMath.SizeTier sizeTier = FishingMath.classifyWeightTier(safeWeight, species.avgWeightKg());

        ItemStack item = ItemUtil.buildItem(species.id(), 1);
        item.setAmount(1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setMaxStackSize(1);
            if (species.rarity().hasGlint()) {
                meta.setEnchantmentGlintOverride(true);
            }
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(PDC_CUSTOM_ID, PersistentDataType.STRING, species.id());
            pdc.set(PDC_SPECIES_ID, PersistentDataType.STRING, species.id());
            pdc.set(PDC_WEIGHT_KG, PersistentDataType.DOUBLE, safeWeight);

            String titlePrefix = species.rarity().hasAnimatedSparkle() ? "<bold>✦ " : (species.rarity().hasGlint() ? "<bold>" : "");
            String titleSuffix = species.rarity().hasAnimatedSparkle() ? " ✦</bold>" : (species.rarity().hasGlint() ? "</bold>" : "");
            meta.displayName(TextUtil.mm("<!i>" + species.rarity().colorTag() + titlePrefix + species.displayName() + titleSuffix));

            List<String> lore = new ArrayList<>();
            lore.add("<#94A3B8>Rareza: " + species.rarity().colorTag() + species.rarity().displayName()
                + " <#64748B>· " + species.dimension().colorTag() + species.dimension().displayName());
            lore.add("<#CBD5E1>Peso: <#F8FAFC>" + formatWeight(safeWeight) + " kg "
                + sizeTier.colorTag() + "(" + sizeTier.displayName() + ")");
            lore.add("<#CBD5E1>Promedio: <#94A3B8>" + formatWeight(species.avgWeightKg()) + " kg");
            lore.add("<#CBD5E1>Valor Pescadería: <#4ADE80>" + TextUtil.formatSoles(sellPrice));
            if (!species.description().isBlank()) {
                lore.add("<#64748B><italic>" + species.description() + "</italic>");
            }
            lore.add("<#FACC15>▸ Véndelo en /tienda → Pescadería Chicha");
            meta.lore(TextUtil.lore(lore.toArray(new String[0])));
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Reads species + PDC weight from an ItemStack. Uses ItemUtil.getCustomId() first
     * so renaming in an anvil cannot spoof or break identification.
     */
    public static Optional<CaughtFishInfo> readFishInfo(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return Optional.empty();
        }
        String customId = ItemUtil.getCustomId(item);
        if (customId == null) {
            return Optional.empty();
        }
        Optional<FishSpecies> speciesOpt = FishCatalog.byId(customId);
        if (speciesOpt.isEmpty()) {
            return Optional.empty();
        }
        FishSpecies species = speciesOpt.get();
        double weightKg = species.avgWeightKg();
        if (item.hasItemMeta()) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                Double stored = meta.getPersistentDataContainer().get(PDC_WEIGHT_KG, PersistentDataType.DOUBLE);
                if (stored != null && Double.isFinite(stored) && stored > 0.0) {
                    weightKg = stored;
                }
            }
        }
        double price = FishingMath.computeWeightSellPrice(species.basePriceSoles(), species.avgWeightKg(), weightKg);
        FishingMath.SizeTier tier = FishingMath.classifyWeightTier(weightKg, species.avgWeightKg());
        return Optional.of(new CaughtFishInfo(species, weightKg, price, tier));
    }

    public static String formatWeight(double kg) {
        return String.format(Locale.US, "%.2f", kg);
    }
}
