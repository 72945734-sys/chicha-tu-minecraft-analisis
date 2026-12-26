package com.elfr8d.chichatuminecraft.forging;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BlacksmithCommissionsTest {

    @Test
    void dailyGenerationEnforcesOrderingCustomTopTierNoOverchargeAndNoConflictsAcross60Days() {
        BlacksmithCommissionGenerator.GeneratorConfig cfg = BlacksmithCommissionGenerator.GeneratorConfig.defaults();
        LocalDate start = LocalDate.of(2026, 1, 1);

        List<BlacksmithCommission> day1A = BlacksmithCommissionGenerator.generateForDay("2026-01-01", cfg);
        List<BlacksmithCommission> day1B = BlacksmithCommissionGenerator.generateForDay("2026-01-01", cfg);
        assertEquals(day1A, day1B, "Same dayKey must generate deterministic commissions");

        int midTopCount = 0;
        int lateTopCount = 0;
        for (int d = 0; d < 60; d++) {
            String dayKey = start.plusDays(d).toString();
            List<BlacksmithCommission> list = BlacksmithCommissionGenerator.generateForDay(dayKey, cfg);
            assertEquals(5, list.size(), "Expected 5 daily commissions on " + dayKey);

            // Strict descending reward order (#0 Maestro -> #4 Básico)
            for (int i = 0; i < list.size(); i++) {
                BlacksmithCommission c = list.get(i);
                assertEquals(i, c.slotIndex());
                assertTrue(c.fullRewardSoles() >= cfg.minRewardSoles(), "Below min reward: " + c);
                assertTrue(c.fullRewardSoles() <= cfg.maxRewardSoles(), "Above max reward: " + c);
                if (i > 0) {
                    assertTrue(list.get(i - 1).fullRewardSoles() >= c.fullRewardSoles(),
                        "Commissions must be sorted highest -> lowest on " + dayKey);
                }

                // Enchantments must NEVER exceed vanilla max level and NEVER conflict
                List<String> keys = new ArrayList<>(c.requiredEnchantments().keySet());
                assertFalse(keys.isEmpty(), "Commission must require at least 1 enchantment: " + c);
                for (Map.Entry<String, Integer> ench : c.requiredEnchantments().entrySet()) {
                    int vanillaMax = BlacksmithCommissionGenerator.vanillaMaxLevel(ench.getKey());
                    assertTrue(ench.getValue() >= 1 && ench.getValue() <= vanillaMax,
                        "Overcharged or invalid enchant level in " + c + ": " + ench);
                }
                for (int a = 0; a < keys.size(); a++) {
                    for (int b = a + 1; b < keys.size(); b++) {
                        assertFalse(BlacksmithCommissionGenerator.areMutuallyIncompatible(keys.get(a), keys.get(b)),
                            "Incompatible enchant pair on " + dayKey + ": " + keys.get(a) + " & " + keys.get(b));
                    }
                }

                // ONLY slot 0 (most expensive) requires a ForgeEffect RPG trait and MUST be MID or LATE custom
                if (i == 0) {
                    assertTrue(c.customItem(), "Top commission must be custom Blacksmith item on " + dayKey);
                    ForgeRecipe recipe = ForgeRecipeCatalog.findByResultCustomId(c.itemId()).orElseThrow();
                    assertTrue(recipe.tier() == ForgeTier.MID || recipe.tier() == ForgeTier.LATE,
                        "Top commission must be MID or LATE custom, got " + recipe.tier());
                    if (recipe.tier() == ForgeTier.MID) midTopCount++;
                    if (recipe.tier() == ForgeTier.LATE) lateTopCount++;
                    assertTrue(c.requiresForgeEffect(), "Top commission must require a ForgeEffect on " + dayKey);
                    assertTrue(c.requiredForgeEffect().isCompatibleWith(c.equipmentKind().forgeCategory()),
                        "ForgeEffect must match piece category on " + dayKey);
                    assertTrue(c.requiredForgeEffectMinTier() >= 1 && c.requiredForgeEffectMinTier() <= 2);
                } else {
                    assertFalse(c.requiresForgeEffect(), "Non-top commissions must NOT require ForgeEffect: " + c);
                }
            }
        }
        assertTrue(midTopCount > 0 && lateTopCount > 0, "Across 60 days both MID and LATE custom top orders should appear");
    }

    @Test
    void matcherAcceptsHigherEnchantLevelsExtrasAndScalesPayoutByDurability() {
        BlacksmithCommission vanillaOrder = new BlacksmithCommission(
            3, "2026-12-26#3:minecraft:diamond_sword", "2026-12-26",
            BlacksmithCommission.DifficultyTier.INTERMEDIO,
            "minecraft:diamond_sword", "Espada de Diamante", "DIAMOND_SWORD",
            false, BlacksmithCommission.EquipmentKind.SWORD,
            Map.of("sharpness", 3, "unbreaking", 2),
            null, 0, 4000.0, 48.0, false
        );

        // Sharpness V (and even VI overcharged) + Unbreaking III + extra Looting III at 100% durability -> 100% pay
        var perfectHigher = new BlacksmithCommissionMatcher.ItemSnapshot(
            "DIAMOND_SWORD", null,
            Map.of("sharpness", 5, "unbreaking", 3, "looting", 3),
            null, 0, 0, 1561
        );
        var resFull = BlacksmithCommissionMatcher.evaluate(vanillaOrder, perfectHigher, 0.05);
        assertTrue(resFull.matches());
        assertEquals(1.0, resFull.durabilityRatio(), 1e-6);
        assertEquals(4000.0, resFull.adjustedPayout(), 0.01);

        // Same item at 50% durability -> 50% pay (2000 S/)
        var halfDur = new BlacksmithCommissionMatcher.ItemSnapshot(
            "DIAMOND_SWORD", null,
            Map.of("sharpness", 6, "unbreaking", 2),
            null, 0, 500, 1000
        );
        var resHalf = BlacksmithCommissionMatcher.evaluate(vanillaOrder, halfDur, 0.05);
        assertTrue(resHalf.matches());
        assertEquals(0.50, resHalf.durabilityRatio(), 1e-6);
        assertEquals(2000.0, resHalf.adjustedPayout(), 0.01);

        // Sharpness II (below required III) -> rejected
        var tooLow = new BlacksmithCommissionMatcher.ItemSnapshot(
            "DIAMOND_SWORD", null,
            Map.of("sharpness", 2, "unbreaking", 3),
            null, 0, 0, 1561
        );
        assertFalse(BlacksmithCommissionMatcher.evaluate(vanillaOrder, tooLow, 0.05).matches());

        // Custom item masquerading as vanilla diamond sword -> rejected
        var customSpoof = new BlacksmithCommissionMatcher.ItemSnapshot(
            "DIAMOND_SWORD", "ctm:cobalt_staff",
            Map.of("sharpness", 5, "unbreaking", 3),
            null, 0, 0, 1850
        );
        assertFalse(BlacksmithCommissionMatcher.evaluate(vanillaOrder, customSpoof, 0.05).matches());
    }

    @Test
    void matcherValidatesCustomForgeEffectTierAndCustomMaxDurability() {
        BlacksmithCommission customTopOrder = new BlacksmithCommission(
            0, "2026-12-26#0:ctm:muki_pickaxe", "2026-12-26",
            BlacksmithCommission.DifficultyTier.MAESTRO,
            "ctm:muki_pickaxe", "Pico del Muki", "NETHERITE_PICKAXE",
            true, BlacksmithCommission.EquipmentKind.PICKAXE,
            Map.of("efficiency", 4, "fortune", 3, "unbreaking", 3),
            ForgeEffect.VETA_FERTIL, 1, 28000.0, 336.0, false
        );

        // Tier III (Único) satisfies minTier 1 (Raro+), with custom max_damage 2800 at 75% durability -> 21,000 S/
        var validCustom = new BlacksmithCommissionMatcher.ItemSnapshot(
            "NETHERITE_PICKAXE", "ctm:muki_pickaxe",
            Map.of("efficiency", 5, "fortune", 3, "unbreaking", 3, "mending", 1),
            ForgeEffect.VETA_FERTIL, 3, 700, 2800
        );
        var ok = BlacksmithCommissionMatcher.evaluate(customTopOrder, validCustom, 0.05);
        assertTrue(ok.matches());
        assertEquals(0.75, ok.durabilityRatio(), 1e-6);
        assertEquals(21000.0, ok.adjustedPayout(), 0.01);

        // Wrong ForgeEffect -> rejected
        var wrongEffect = new BlacksmithCommissionMatcher.ItemSnapshot(
            "NETHERITE_PICKAXE", "ctm:muki_pickaxe",
            Map.of("efficiency", 5, "fortune", 3, "unbreaking", 3),
            ForgeEffect.TEMPLADO, 3, 0, 2800
        );
        assertFalse(BlacksmithCommissionMatcher.evaluate(customTopOrder, wrongEffect, 0.05).matches());
    }

    @Test
    void sqlitePersistsPerJobDailyCapsAndAtomicCommissionClaims(@TempDir Path tmp) throws Exception {
        File dbFile = tmp.resolve("commissions_jobs.db").toFile();
        DatabaseManager db = new DatabaseManager(dbFile, Logger.getLogger("test"));
        db.init();

        UUID player = UUID.randomUUID();
        db.ensurePlayer(player, "HerreroTest");

        // 1. Per-job daily earned isolation
        db.savePlayerJob(player, "miner", 5, 100.0, 50);
        db.savePlayerJob(player, "woodcutter", 2, 40.0, 20);
        db.savePlayerJobDailyEarned(player, "miner", "2026-12-26", 3500.0);
        db.savePlayerJobDailyEarned(player, "woodcutter", "2026-12-26", 900.0);

        Map<String, DatabaseManager.JobData> jobs = db.getPlayerJobs(player);
        assertEquals(3500.0, jobs.get("miner").earnedForDay("2026-12-26"), 0.001);
        assertEquals(900.0, jobs.get("woodcutter").earnedForDay("2026-12-26"), 0.001);
        assertEquals(0.0, jobs.get("miner").earnedForDay("2026-12-27"), 0.001);

        // Reset clears all per-job daily earned
        db.resetAllDailyCaps("2026-12-27");
        Map<String, DatabaseManager.JobData> resetJobs = db.getPlayerJobs(player);
        assertEquals(0.0, resetJobs.get("miner").earnedForDay("2026-12-27"), 0.001);
        assertEquals(0.0, resetJobs.get("woodcutter").earnedForDay("2026-12-27"), 0.001);

        // 2. Atomic Blacksmith Commission claim (no duplicate claims per day/slot)
        assertTrue(db.claimBlacksmithCommissionSlot(player, "2026-12-26", 0, "id0", 28000.0, 1.0, 1000L));
        assertFalse(db.claimBlacksmithCommissionSlot(player, "2026-12-26", 0, "id0", 28000.0, 1.0, 2000L));
        assertTrue(db.claimBlacksmithCommissionSlot(player, "2026-12-26", 4, "id4", 1500.0, 0.5, 3000L));
        assertEquals(Set.of(0, 4), db.getClaimedBlacksmithCommissionSlots(player, "2026-12-26"));
        // Next day is clean
        assertTrue(db.getClaimedBlacksmithCommissionSlots(player, "2026-12-27").isEmpty());

        db.close();
    }
}
