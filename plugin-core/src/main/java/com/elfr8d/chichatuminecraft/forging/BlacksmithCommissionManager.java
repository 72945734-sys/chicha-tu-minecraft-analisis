package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.economy.JobManager;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Runtime service for Daily Blacksmith Commissions (Encargos Diarios de Herrero).
 * Handles daily rotation cache, inventory piece scanning, atomic SQLite claim persistence,
 * durability-proportional uncapped S/ payouts, and Blacksmith XP rewards.
 */
public final class BlacksmithCommissionManager {

    public record InventoryCandidate(
        int inventorySlot,
        boolean mainHand,
        BlacksmithCommissionMatcher.MatchResult match
    ) {}

    public record DeliveryOutcome(
        boolean success,
        String errorMessage,
        double paidSoles,
        double xpGranted,
        double durabilityRatio
    ) {}

    private final ChichaTuMinecraftCore plugin;
    private volatile String cachedDayKey = "";
    private volatile List<BlacksmithCommission> cachedCommissions = List.of();

    public BlacksmithCommissionManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void invalidateCache() {
        this.cachedDayKey = "";
        this.cachedCommissions = List.of();
    }

    public List<BlacksmithCommission> getDailyCommissions() {
        String today = plugin.currentDayKey();
        if (today.equals(cachedDayKey) && !cachedCommissions.isEmpty()) {
            return cachedCommissions;
        }
        var eco = plugin.economyConfig();
        BlacksmithCommissionGenerator.GeneratorConfig cfg = new BlacksmithCommissionGenerator.GeneratorConfig(
            eco.blacksmithCommissionsDailyCount(),
            eco.blacksmithCommissionsMinReward(),
            eco.blacksmithCommissionsMaxReward(),
            eco.blacksmithCommissionsRewardMultiplier(),
            eco.blacksmithCommissionsXpPer1000Soles(),
            eco.blacksmithCommissionsAllowEpicEffect()
        );
        List<BlacksmithCommission> fresh = BlacksmithCommissionGenerator.generateForDay(today, cfg);
        this.cachedDayKey = today;
        this.cachedCommissions = fresh;
        return fresh;
    }

    public Optional<BlacksmithCommission> getCommission(int slotIndex) {
        List<BlacksmithCommission> all = getDailyCommissions();
        if (slotIndex < 0 || slotIndex >= all.size()) {
            return Optional.empty();
        }
        return Optional.of(all.get(slotIndex));
    }

    public Set<Integer> getClaimedSlots(UUID uuid) {
        return plugin.db().getClaimedBlacksmithCommissionSlots(uuid, plugin.currentDayKey());
    }

    public boolean hasClaimed(UUID uuid, int slotIndex) {
        return getClaimedSlots(uuid).contains(slotIndex);
    }

    /**
     * Scans the player's storage inventory for the best matching item for a commission.
     * Prioritizes the main hand if it matches, otherwise picks the highest remaining durability ratio
     * so the player receives the best payout automatically.
     */
    public Optional<InventoryCandidate> findBestMatchingCandidate(Player p, BlacksmithCommission commission) {
        if (p == null || commission == null) {
            return Optional.empty();
        }
        PlayerInventory inv = p.getInventory();
        int mainSlot = inv.getHeldItemSlot();
        double minDur = plugin.economyConfig().blacksmithCommissionsMinDurabilityRatio();

        InventoryCandidate best = null;
        ItemStack[] contents = inv.getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.getType().isAir() || item.getAmount() != 1) continue;
            BlacksmithCommissionMatcher.ItemSnapshot snap = BlacksmithCommissionMatcher.snapshotFromItemStack(item);
            BlacksmithCommissionMatcher.MatchResult res = BlacksmithCommissionMatcher.evaluate(commission, snap, minDur);
            if (!res.matches()) continue;

            boolean isMain = (slot == mainSlot);
            if (best == null) {
                best = new InventoryCandidate(slot, isMain, res);
            } else if (isMain && !best.mainHand()) {
                best = new InventoryCandidate(slot, true, res);
            } else if (!best.mainHand() && res.durabilityRatio() > best.match().durabilityRatio() + 1e-6) {
                best = new InventoryCandidate(slot, false, res);
            }
        }
        return Optional.ofNullable(best);
    }

    public DeliveryOutcome deliverCommission(Player p, int slotIndex) {
        if (p == null) {
            return new DeliveryOutcome(false, "Jugador inválido.", 0.0, 0.0, 0.0);
        }
        if (!AuthBridge.isAuthenticated(p)) {
            return new DeliveryOutcome(false, "Debes iniciar sesión antes de entregar encargos.", 0.0, 0.0, 0.0);
        }
        var eco = plugin.economyConfig();
        if (!eco.blacksmithCommissionsEnabled()) {
            return new DeliveryOutcome(false, "Los Encargos Diarios de Herrero están deshabilitados temporalmente.", 0.0, 0.0, 0.0);
        }
        int bsLevel = plugin.jobs().getJobLevel(p.getUniqueId(), JobManager.BLACKSMITH_JOB_ID);
        if (bsLevel <= 0) {
            return new DeliveryOutcome(false, "Necesitas el oficio Herrero desbloqueado para entregar encargos.", 0.0, 0.0, 0.0);
        }

        Optional<BlacksmithCommission> commOpt = getCommission(slotIndex);
        if (commOpt.isEmpty()) {
            return new DeliveryOutcome(false, "Este encargo ya no está disponible.", 0.0, 0.0, 0.0);
        }
        BlacksmithCommission comm = commOpt.get();
        String today = plugin.currentDayKey();
        if (!today.equals(comm.dayKey())) {
            invalidateCache();
            return new DeliveryOutcome(false, "Los encargos acaban de renovarse. Reabre el menú.", 0.0, 0.0, 0.0);
        }
        if (hasClaimed(p.getUniqueId(), slotIndex)) {
            return new DeliveryOutcome(false, "Ya completaste este encargo hoy.", 0.0, 0.0, 0.0);
        }

        Optional<InventoryCandidate> candOpt = findBestMatchingCandidate(p, comm);
        if (candOpt.isEmpty()) {
            return new DeliveryOutcome(false, "No llevas una pieza que cumpla todos los requisitos del encargo.", 0.0, 0.0, 0.0);
        }
        InventoryCandidate cand = candOpt.get();
        double payout = cand.match().adjustedPayout();
        double durRatio = cand.match().durabilityRatio();
        if (payout <= 0.0) {
            return new DeliveryOutcome(false, "La pieza está demasiado dañada para ser aceptada.", 0.0, 0.0, durRatio);
        }

        // Atomic SQLite claim before removing item & paying (prevents double-claim exploits)
        boolean claimed = plugin.db().claimBlacksmithCommissionSlot(
            p.getUniqueId(), today, slotIndex, comm.commissionId(), payout, durRatio, System.currentTimeMillis()
        );
        if (!claimed) {
            return new DeliveryOutcome(false, "Este encargo ya fue registrado como completado hoy.", 0.0, 0.0, durRatio);
        }

        // Consume exact piece from inventory
        p.getInventory().setItem(cand.inventorySlot(), null);

        // Pay uncapped Soles (commissions have their own daily limit of 5 orders/day)
        plugin.eco().depositUncapped(p, payout);

        // Award Blacksmith XP proportional to delivered durability
        double xpBase = Math.round(comm.forgeXpReward() * durRatio * 10.0) / 10.0;
        double xpGranted = xpBase > 0.0 ? plugin.jobs().grantBlacksmithForgeXp(p, xpBase, 0.0) : 0.0;

        int durPct = (int) Math.round(durRatio * 100.0);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.75f, 1.15f);
        p.sendMessage(TextUtil.msg("<#4ADE80><bold>✔ ¡Encargo de Herrero completado!</bold> "
            + comm.difficulty().colorTag() + "[" + comm.difficulty().displayName() + "] <#F8FAFC>" + comm.itemDisplayName()
            + " <#CBD5E1>· Durabilidad: <#38BDF8>" + durPct + "% "
            + "<#CBD5E1>· Pago: <#FACC15>" + TextUtil.formatSoles(payout)
            + (xpGranted > 0.0 ? " <#94A3B8>(+" + String.format("%.1f", xpGranted) + " XP Herrero)" : "")));

        return new DeliveryOutcome(true, "", payout, xpGranted, durRatio);
    }
}
