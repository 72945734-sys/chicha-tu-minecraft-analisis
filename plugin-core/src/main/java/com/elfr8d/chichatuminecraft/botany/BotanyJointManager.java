package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages crafting and smoke visuals for the Botanical Joint (ctm:weed_joint).
 *
 * Crafting: 1x vanilla PAPER + 1x ctm:weed_bud_dried -> 1x ctm:weed_joint (3/3 puffs)
 * preserving 100% of the bud's BotanyGenome PDC, color tint, quality tier, and breeder signature.
 */
public final class BotanyJointManager implements Listener {

    public record CraftSlotSnapshot(String materialName, String customId, boolean hasValidGenome) {}

    private final ChichaTuMinecraftCore plugin;
    private final NamespacedKey recipeKey;
    private final ConcurrentHashMap<UUID, Long> lastFreshHintMs = new ConcurrentHashMap<>();
    private BukkitTask smokeTask;

    public BotanyJointManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
        this.recipeKey = new NamespacedKey(plugin, "craft_weed_joint");
    }

    public void start() {
        registerCraftingRecipe();
        if (smokeTask != null) {
            smokeTask.cancel();
        }
        // Lightweight passive smoke loop (every 12 ticks = 0.6s)
        this.smokeTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPassiveSmoke, 40L, 12L);
    }

    public void stop() {
        if (smokeTask != null) {
            smokeTask.cancel();
            smokeTask = null;
        }
        Bukkit.removeRecipe(recipeKey);
    }

    private void registerCraftingRecipe() {
        Bukkit.removeRecipe(recipeKey);
        ItemStack placeholder = ItemUtil.buildItem(BotanyCropRules.WEED_JOINT_ID, 1);
        ShapelessRecipe recipe = new ShapelessRecipe(recipeKey, placeholder);
        // Both vanilla PAPER and ctm:weed_bud use Material.PAPER as base material;
        // PrepareItemCraftEvent enforces exact 1 vanilla PAPER + 1 valid ctm:weed_bud.
        recipe.addIngredient(2, Material.PAPER);
        Bukkit.addRecipe(recipe);
    }

    /**
     * Pure helper (JUnit 5 testable): validates that a crafting matrix contains
     * strictly 1 vanilla PAPER and 1 valid ctm:weed_bud_dried (with genome) and nothing else.
     */
    public static boolean isValidJointCraftingMatrix(List<CraftSlotSnapshot> nonEmptySlots) {
        if (nonEmptySlots == null || nonEmptySlots.size() != 2) {
            return false;
        }
        int vanillaPaperCount = 0;
        int validDriedBudCount = 0;
        for (CraftSlotSnapshot slot : nonEmptySlots) {
            if (slot == null) return false;
            if (BotanyCropRules.WEED_BUD_DRIED_ID.equalsIgnoreCase(slot.customId())) {
                if (!slot.hasValidGenome()) return false;
                validDriedBudCount++;
            } else if ("PAPER".equalsIgnoreCase(slot.materialName())
                && (slot.customId() == null || slot.customId().isBlank())) {
                vanillaPaperCount++;
            } else {
                return false;
            }
        }
        return vanillaPaperCount == 1 && validDriedBudCount == 1;
    }

    /**
     * Pure helper: detects when a player tries to roll a joint with a fresh (undried) bud.
     */
    public static boolean isFreshBudAttemptMatrix(List<CraftSlotSnapshot> nonEmptySlots) {
        if (nonEmptySlots == null || nonEmptySlots.size() != 2) {
            return false;
        }
        int vanillaPaperCount = 0;
        int freshBudCount = 0;
        for (CraftSlotSnapshot slot : nonEmptySlots) {
            if (slot == null) return false;
            if (BotanyCropRules.WEED_BUD_ID.equalsIgnoreCase(slot.customId())) {
                freshBudCount++;
            } else if ("PAPER".equalsIgnoreCase(slot.materialName())
                && (slot.customId() == null || slot.customId().isBlank())) {
                vanillaPaperCount++;
            } else {
                return false;
            }
        }
        return vanillaPaperCount == 1 && freshBudCount == 1;
    }

    private boolean isJointRecipe(Recipe recipe) {
        return recipe instanceof ShapelessRecipe sr && recipeKey.equals(sr.getKey());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        CraftingInventory inv = event.getInventory();
        Recipe recipe = event.getRecipe();
        if (!isJointRecipe(recipe)) {
            return;
        }
        var eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            inv.setResult(null);
            return;
        }
        Optional<BotanyGenome> budGenome = extractValidBudGenomeFromMatrix(inv.getMatrix());
        if (budGenome.isEmpty()) {
            inv.setResult(null);
            if (isFreshBudAttempt(inv.getMatrix()) && event.getView().getPlayer() instanceof Player viewer) {
                long now = System.currentTimeMillis();
                Long prev = lastFreshHintMs.get(viewer.getUniqueId());
                if (prev == null || now - prev >= 3_000L) {
                    lastFreshHintMs.put(viewer.getUniqueId(), now);
                    viewer.sendActionBar(TextUtil.mm("<#FACC15>🔥 Seca el cogollo primero en un <#D97706>Soporte de Pociones<#FACC15> antes de liar el porro."));
                }
            }
            return;
        }
        int maxPuffs = eco.botanyJointMaxPuffs();
        ItemStack joint = ItemUtil.buildItem(BotanyCropRules.WEED_JOINT_ID, 1);
        BotanyMetadata.applyJointMetadata(joint, budGenome.get(), maxPuffs, maxPuffs);
        inv.setResult(joint);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!isJointRecipe(event.getRecipe())) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player p)) {
            event.setCancelled(true);
            return;
        }
        if (!AuthBridge.isAuthenticated(p)) {
            event.setCancelled(true);
            return;
        }
        var eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled()) {
            event.setCancelled(true);
            return;
        }
        Optional<BotanyGenome> budGenome = extractValidBudGenomeFromMatrix(event.getInventory().getMatrix());
        if (budGenome.isEmpty()) {
            event.setCancelled(true);
            return;
        }
        // Refresh exact genetic result right before craft completion
        int maxPuffs = eco.botanyJointMaxPuffs();
        ItemStack joint = ItemUtil.buildItem(BotanyCropRules.WEED_JOINT_ID, 1);
        BotanyMetadata.applyJointMetadata(joint, budGenome.get(), maxPuffs, maxPuffs);
        event.getInventory().setResult(joint);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, SoundCategory.PLAYERS, 0.8f, 1.15f);
        p.sendActionBar(TextUtil.mm("<#4ADE80>🌿 Armaste un Porro Botánico <#FACC15>(" + maxPuffs + "/" + maxPuffs + " caladas)"));
    }

    private Optional<BotanyGenome> extractValidBudGenomeFromMatrix(ItemStack[] matrix) {
        if (matrix == null) return Optional.empty();
        List<CraftSlotSnapshot> snapshots = new ArrayList<>();
        BotanyGenome foundGenome = null;
        for (ItemStack it : matrix) {
            if (it == null || it.getType().isAir()) continue;
            String customId = ItemUtil.getCustomId(it);
            Optional<BotanyGenome> genome = BotanyCropRules.WEED_BUD_DRIED_ID.equalsIgnoreCase(customId)
                ? BotanyMetadata.readGenome(it)
                : Optional.empty();
            if (genome.isPresent()) {
                foundGenome = genome.get();
            }
            snapshots.add(new CraftSlotSnapshot(it.getType().name(), customId, genome.isPresent()));
        }
        if (!isValidJointCraftingMatrix(snapshots) || foundGenome == null) {
            return Optional.empty();
        }
        return Optional.of(foundGenome);
    }

    private boolean isFreshBudAttempt(ItemStack[] matrix) {
        if (matrix == null) return false;
        List<CraftSlotSnapshot> snapshots = new ArrayList<>();
        for (ItemStack it : matrix) {
            if (it == null || it.getType().isAir()) continue;
            String customId = ItemUtil.getCustomId(it);
            snapshots.add(new CraftSlotSnapshot(it.getType().name(), customId, false));
        }
        return isFreshBudAttemptMatrix(snapshots);
    }

    /**
     * Plays directional exhalation smoke cloud in front of the player's face when taking a puff.
     */
    public void playSmokeExhale(Player p, boolean finalPuff) {
        if (p == null || !p.isOnline()) return;
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        for (int i = 1; i <= 3; i++) {
            Location puffLoc = eye.clone().add(dir.clone().multiply(0.35 * i)).add(0.0, -0.08, 0.0);
            spawnSmokeForViewers(p, puffLoc, Particle.CAMPFIRE_COSY_SMOKE, finalPuff ? 4 : 3, 0.14, 0.10, 0.14, 0.015);
            spawnSmokeForViewers(p, puffLoc, Particle.SMOKE, 3, 0.12, 0.08, 0.12, 0.02);
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_BREATH, SoundCategory.PLAYERS, 0.75f, 0.82f);
        if (finalPuff) {
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.35f, 1.45f);
        }
    }

    private void tickPassiveSmoke() {
        var eco = plugin.economyConfig();
        if (eco == null || !eco.botanyEnabled() || !eco.botanyJointPassiveSmokeEnabled()) {
            return;
        }
        int defaultMax = eco.botanyJointMaxPuffs();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isOnline() || p.isDead()) continue;
            ItemStack main = p.getInventory().getItemInMainHand();
            ItemStack off = p.getInventory().getItemInOffHand();

            ItemStack joint = null;
            boolean rightHand = true;
            if (ItemUtil.isCustomId(main, BotanyCropRules.WEED_JOINT_ID)) {
                joint = main;
            } else if (ItemUtil.isCustomId(off, BotanyCropRules.WEED_JOINT_ID)) {
                joint = off;
                rightHand = false;
            }
            if (joint == null) continue;

            int maxPuffs = BotanyMetadata.getJointMaxPuffs(joint, defaultMax);
            int puffs = BotanyMetadata.getJointPuffs(joint, maxPuffs);
            boolean lit = puffs < maxPuffs;

            Location tip = computeHandTipLocation(p, rightHand);
            spawnSmokeForViewers(p, tip, Particle.SMOKE, lit ? 2 : 1, 0.04, 0.05, 0.04, 0.01);
            if (lit) {
                spawnSmokeForViewers(p, tip, Particle.FLAME, 1, 0.01, 0.01, 0.01, 0.0);
            }
        }
    }

    private static Location computeHandTipLocation(Player p, boolean rightHand) {
        Location eye = p.getEyeLocation();
        double yawRad = Math.toRadians(eye.getYaw());
        Vector forward = new Vector(-Math.sin(yawRad), 0.0, Math.cos(yawRad)).normalize();
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();
        double side = rightHand ? 0.32 : -0.32;
        return eye.clone()
            .add(forward.multiply(0.52))
            .add(right.multiply(side))
            .add(0.0, -0.25, 0.0);
    }

    private void spawnSmokeForViewers(
        Player source, Location loc, Particle particle, int count,
        double ox, double oy, double oz, double speed
    ) {
        if (loc.getWorld() == null) return;
        for (Player viewer : loc.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(loc) > 32.0 * 32.0) continue;
            boolean isSelf = viewer.getUniqueId().equals(source.getUniqueId());
            if (!isSelf && plugin.cosmetics() != null
                && plugin.cosmetics().isThirdPartyParticlesHidden(viewer.getUniqueId())) {
                continue;
            }
            viewer.spawnParticle(particle, loc, count, ox, oy, oz, speed);
        }
    }
}
