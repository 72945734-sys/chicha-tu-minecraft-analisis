package com.elfr8d.chichatuminecraft.roulette;

import com.elfr8d.chichatuminecraft.util.TextUtil;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Pure, server-independent domain logic for the Daily Roulette / Pooled Jackpot (Bloque 4B)
 * and Overcharged Enchantment Books (+1).
 *
 * All helpers here are static and Paper-registry-free so they can be verified directly in JUnit 5.
 */
public final class RouletteLogic {

    public static final ZoneId LIMA_ZONE = ZoneId.of("America/Lima");
    public static final LocalTime OPEN_TIME = LocalTime.of(12, 0);
    public static final LocalTime LOCK_TIME = LocalTime.of(21, 30);
    public static final LocalTime DRAW_TIME = LocalTime.of(22, 0);

    public static final double DEFAULT_MIN_BET = 500.0;
    public static final double DEFAULT_HOUSE_FEE_RATE = 0.05;
    public static final int DEFAULT_MIN_PARTICIPANTS = 2;

    public static final List<Double> QUICK_BET_AMOUNTS = List.of(500.0, 1000.0, 5000.0, 10000.0);

    public static final String PRIZE_TYPE_ITEM = "ITEM";
    public static final String PRIZE_TYPE_SOLES = "SOLES";
    public static final String PRIZE_TYPE_OVERCHARGED_BOOK = "OVERCHARGED_BOOK";

    public static final Set<String> EXCLUDED_OVERCHARGE_KEYS = Set.of(
        "mending",
        "silk_touch",
        "infinity",
        "flame",
        "channeling",
        "aqua_affinity",
        "multishot",
        "binding_curse",
        "vanishing_curse"
    );

    private RouletteLogic() {}

    public enum RoundStatus {
        OPEN,
        LOCKED,
        DRAWN,
        REFUNDED
    }

    public enum SchedulePhase {
        BEFORE_OPEN,
        OPEN,
        LOCKED,
        AFTER_DRAW
    }

    public record ParticipantStake(UUID uuid, String name, double amount) {}

    public record PayoutBreakdown(double totalPot, double feeAmount, double winnerPayout) {}

    public record ResolutionPlan(
        RoundStatus outcome,
        ParticipantStake winner,
        PayoutBreakdown payout,
        List<ParticipantStake> refunds
    ) {}

    public record PrizeSpec(
        String key,
        String type,
        String itemId,
        int amount,
        double solesBonus,
        double weight,
        String label
    ) {
        public boolean isValid() {
            if (key == null || key.isBlank() || label == null || label.isBlank()) return false;
            if (!Double.isFinite(weight) || weight <= 0.0) return false;
            if (type == null || type.isBlank()) return false;
            return switch (type.toUpperCase(Locale.ROOT)) {
                case PRIZE_TYPE_ITEM -> itemId != null && !itemId.isBlank() && amount > 0;
                case PRIZE_TYPE_SOLES -> Double.isFinite(solesBonus) && solesBonus > 0.0;
                case PRIZE_TYPE_OVERCHARGED_BOOK -> true;
                default -> false;
            };
        }
    }

    public record EnchantmentDef(String key, int vanillaMaxLevel, boolean cursed, Set<String> conflicts) {
        public boolean conflictsWith(String otherNormalizedKey) {
            if (otherNormalizedKey == null || conflicts == null || conflicts.isEmpty()) return false;
            return conflicts.contains(normalizeEnchantKey(otherNormalizedKey));
        }
    }

    public record AnvilMergeResult(
        Map<String, Integer> mergedEnchantments,
        int appliedOverchargedCount,
        boolean changed
    ) {}

    public static List<PrizeSpec> defaultBasePrizes() {
        return List.of(
            new PrizeSpec("ctm_iridium_ingots", PRIZE_TYPE_ITEM, "ctm:iridium_ingot", 3, 0.0, 16.0, "3x Lingote de Iridio"),
            new PrizeSpec("ctm_osmium_ingots", PRIZE_TYPE_ITEM, "ctm:osmium_ingot", 4, 0.0, 18.0, "4x Lingote de Osmio"),
            new PrizeSpec("ctm_tungsten_ingots", PRIZE_TYPE_ITEM, "ctm:tungsten_ingot", 6, 0.0, 18.0, "6x Lingote de Tungsteno"),
            new PrizeSpec("ctm_smithing_template", PRIZE_TYPE_ITEM, "ctm:smithing_template_andino", 1, 0.0, 12.0, "Molde de Herrería Andino"),
            new PrizeSpec("ctm_ceviche_pack", PRIZE_TYPE_ITEM, "ctm:ceviche", 8, 0.0, 14.0, "8x Ceviche Mixto"),
            new PrizeSpec("netherite_ingot", PRIZE_TYPE_ITEM, "NETHERITE_INGOT", 2, 0.0, 12.0, "2x Lingote de Netherita"),
            new PrizeSpec("soles_jackpot_bonus", PRIZE_TYPE_SOLES, "", 0, 5000.0, 15.0, "Bono Extra S/ 5,000"),
            new PrizeSpec("overcharged_book_plus1", PRIZE_TYPE_OVERCHARGED_BOOK, "", 1, 0.0, 8.0, "Libro Encantado Sobrecargado (+1)")
        );
    }

    // ==================== SCHEDULE & WINDOW (America/Lima) ====================

    public static SchedulePhase phaseAt(ZonedDateTime now) {
        ZonedDateTime lima = now.withZoneSameInstant(LIMA_ZONE);
        LocalTime t = lima.toLocalTime();
        if (t.isBefore(OPEN_TIME)) {
            return SchedulePhase.BEFORE_OPEN;
        }
        if (t.isBefore(LOCK_TIME)) {
            return SchedulePhase.OPEN;
        }
        if (t.isBefore(DRAW_TIME)) {
            return SchedulePhase.LOCKED;
        }
        return SchedulePhase.AFTER_DRAW;
    }

    public static String roundIdFor(LocalDate limaDate) {
        return limaDate.toString();
    }

    public static String roundIdFor(ZonedDateTime now) {
        return now.withZoneSameInstant(LIMA_ZONE).toLocalDate().toString();
    }

    public static boolean shouldOpenTodayRound(ZonedDateTime now) {
        return phaseAt(now) == SchedulePhase.OPEN;
    }

    public static boolean isRoundDueForLock(String roundId, ZonedDateTime now) {
        LocalDate roundDate = parseRoundDate(roundId);
        if (roundDate == null) return false;
        ZonedDateTime lima = now.withZoneSameInstant(LIMA_ZONE);
        if (!roundDate.isEqual(lima.toLocalDate())) return false;
        LocalTime t = lima.toLocalTime();
        return !t.isBefore(LOCK_TIME) && t.isBefore(DRAW_TIME);
    }

    /**
     * Returns true when a round is past or at its 22:00 America/Lima draw time,
     * covering both the live 22:00 draw and startup catch-up for prior unfinished days.
     */
    public static boolean isRoundDueForResolution(String roundId, ZonedDateTime now) {
        LocalDate roundDate = parseRoundDate(roundId);
        if (roundDate == null) return false;
        ZonedDateTime lima = now.withZoneSameInstant(LIMA_ZONE);
        LocalDate today = lima.toLocalDate();
        if (roundDate.isBefore(today)) {
            return true;
        }
        return roundDate.isEqual(today) && !lima.toLocalTime().isBefore(DRAW_TIME);
    }

    /**
     * Hourly announcement window: 12:00..22:00 America/Lima while the round is still active (unresolved).
     * Emits a unique hourly slot key ("YYYY-MM-DD-HH") for hours 12..21 (and 22 only before resolution).
     */
    public static Optional<String> hourlyNoticeKey(ZonedDateTime now, boolean roundResolved) {
        if (roundResolved) return Optional.empty();
        ZonedDateTime lima = now.withZoneSameInstant(LIMA_ZONE);
        int hour = lima.getHour();
        if (hour < OPEN_TIME.getHour() || hour > DRAW_TIME.getHour()) {
            return Optional.empty();
        }
        if (hour == DRAW_TIME.getHour() && lima.getMinute() > 0) {
            return Optional.empty();
        }
        return Optional.of(String.format("%s-%02d", lima.toLocalDate(), hour));
    }

    public static LocalDate parseRoundDate(String roundId) {
        if (roundId == null || roundId.isBlank()) return null;
        try {
            return LocalDate.parse(roundId.trim());
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    // ==================== ECONOMY, PROBABILITY & RESOLUTION ====================

    public static boolean isValidBetAmount(double amount, double minBet) {
        double safeMin = (Double.isFinite(minBet) && minBet > 0.0) ? minBet : DEFAULT_MIN_BET;
        return Double.isFinite(amount) && amount >= safeMin;
    }

    public static PayoutBreakdown computePayout(double totalPot, double houseFeeRate) {
        if (!Double.isFinite(totalPot) || totalPot <= 0.0) {
            return new PayoutBreakdown(0.0, 0.0, 0.0);
        }
        double clampedRate = (!Double.isFinite(houseFeeRate))
            ? DEFAULT_HOUSE_FEE_RATE
            : Math.max(0.0, Math.min(1.0, houseFeeRate));
        double roundedPot = round2(totalPot);
        double fee = round2(roundedPot * clampedRate);
        double payout = round2(Math.max(0.0, roundedPot - fee));
        return new PayoutBreakdown(roundedPot, fee, payout);
    }

    public static double computeWinChancePercent(double playerAmount, double totalPot) {
        if (!Double.isFinite(playerAmount) || !Double.isFinite(totalPot) || playerAmount <= 0.0 || totalPot <= 0.0) {
            return 0.0;
        }
        return (playerAmount / totalPot) * 100.0;
    }

    /**
     * Strictly proportional weighted selection (stake / totalPot).
     */
    public static ParticipantStake selectWeightedWinner(List<ParticipantStake> entries, double roll01) {
        if (entries == null || entries.isEmpty()) return null;
        List<ParticipantStake> valid = entries.stream()
            .filter(e -> e != null && e.uuid() != null && Double.isFinite(e.amount()) && e.amount() > 0.0)
            .toList();
        if (valid.isEmpty()) return null;
        double total = valid.stream().mapToDouble(ParticipantStake::amount).sum();
        if (total <= 0.0) return valid.get(0);

        double clampedRoll = clamp01(roll01);
        double target = clampedRoll * total;
        double cumulative = 0.0;
        for (ParticipantStake entry : valid) {
            cumulative += entry.amount();
            if (target < cumulative) {
                return entry;
            }
        }
        return valid.get(valid.size() - 1);
    }

    /**
     * Plans atomic round resolution:
     * - < minParticipants distinct positive contributors => REFUNDED (100% refund of each stake, 0% fee).
     * - >= minParticipants => DRAWN (proportional winner receives 1 - houseFeeRate of totalPot, default 95%).
     */
    public static ResolutionPlan planResolution(
        List<ParticipantStake> entries,
        double houseFeeRate,
        int minParticipants,
        double roll01
    ) {
        int required = Math.max(1, minParticipants);
        Map<UUID, ParticipantStake> aggregated = new LinkedHashMap<>();
        if (entries != null) {
            for (ParticipantStake entry : entries) {
                if (entry == null || entry.uuid() == null || !Double.isFinite(entry.amount()) || entry.amount() <= 0.0) {
                    continue;
                }
                aggregated.merge(
                    entry.uuid(),
                    entry,
                    (prev, curr) -> new ParticipantStake(prev.uuid(), curr.name(), round2(prev.amount() + curr.amount()))
                );
            }
        }
        List<ParticipantStake> valid = new ArrayList<>(aggregated.values());
        valid.sort(Comparator.comparingDouble(ParticipantStake::amount).reversed().thenComparing(ParticipantStake::name));

        double totalPot = round2(valid.stream().mapToDouble(ParticipantStake::amount).sum());
        if (valid.size() < required) {
            return new ResolutionPlan(
                RoundStatus.REFUNDED,
                null,
                new PayoutBreakdown(totalPot, 0.0, 0.0),
                List.copyOf(valid)
            );
        }

        ParticipantStake winner = selectWeightedWinner(valid, roll01);
        PayoutBreakdown breakdown = computePayout(totalPot, houseFeeRate);
        return new ResolutionPlan(RoundStatus.DRAWN, winner, breakdown, List.of());
    }

    public static PrizeSpec selectWeightedBasePrize(List<PrizeSpec> catalog, double roll01) {
        List<PrizeSpec> source = (catalog == null || catalog.isEmpty()) ? defaultBasePrizes() : catalog;
        List<PrizeSpec> valid = source.stream().filter(p -> p != null && p.isValid()).toList();
        if (valid.isEmpty()) {
            valid = defaultBasePrizes();
        }
        double totalWeight = valid.stream().mapToDouble(PrizeSpec::weight).sum();
        if (totalWeight <= 0.0) {
            return valid.get(0);
        }
        double target = clamp01(roll01) * totalWeight;
        double cumulative = 0.0;
        for (PrizeSpec spec : valid) {
            cumulative += spec.weight();
            if (target < cumulative) {
                return spec;
            }
        }
        return valid.get(valid.size() - 1);
    }

    /**
     * Builds a proportional horizontal spin reel for the case-style animation GUI,
     * guaranteeing that index {@code stopIndex} is the true pre-determined winner.
     */
    public static List<ParticipantStake> buildSpinReel(
        List<ParticipantStake> entries,
        ParticipantStake winner,
        int reelLength,
        int stopIndex,
        Random rng
    ) {
        int len = Math.max(9, reelLength);
        int safeStop = Math.max(0, Math.min(len - 1, stopIndex));
        Random random = rng != null ? rng : new Random();
        List<ParticipantStake> out = new ArrayList<>(len);
        for (int i = 0; i < len; i++) {
            if (i == safeStop && winner != null) {
                out.add(winner);
            } else {
                ParticipantStake pick = selectWeightedWinner(entries, random.nextDouble());
                out.add(pick != null ? pick : winner);
            }
        }
        return out;
    }

    public static String formatHourlyAnnouncement(
        String status,
        String basePrizeLabel,
        double totalPot,
        List<ParticipantStake> entries,
        int maxListedPlayers
    ) {
        String stateTag = "LOCKED".equalsIgnoreCase(status)
            ? "<#FACC15>CERRADA (sorteo 22:00)"
            : "<#4ADE80>ABIERTA (cierra 21:30 · sorteo 22:00)";
        String prize = (basePrizeLabel == null || basePrizeLabel.isBlank()) ? "Premio sorpresa" : basePrizeLabel;
        StringBuilder sb = new StringBuilder();
        sb.append("<#FACC15><bold>Ruleta Diaria:</bold> ")
            .append(stateTag)
            .append(" <#94A3B8>| <#CBD5E1>Premio base: <#FACC15>").append(prize)
            .append(" <#94A3B8>| <#CBD5E1>Pozo: <#4ADE80>").append(TextUtil.formatSoles(totalPot));

        if (entries == null || entries.isEmpty()) {
            sb.append(" <#94A3B8>| <#CBD5E1>Participantes: <#94A3B8>ninguno aún (mín. 2)");
        } else {
            int limit = Math.max(1, maxListedPlayers);
            sb.append(" <#94A3B8>| <#CBD5E1>Participantes (").append(entries.size()).append("): ");
            int shown = Math.min(entries.size(), limit);
            for (int i = 0; i < shown; i++) {
                ParticipantStake p = entries.get(i);
                if (i > 0) sb.append("<#94A3B8>, ");
                sb.append("<#F8FAFC>").append(p.name())
                    .append(" <#4ADE80>(").append(TextUtil.formatSoles(p.amount())).append(")");
            }
            if (entries.size() > shown) {
                sb.append(" <#94A3B8>y +").append(entries.size() - shown).append(" más");
            }
        }
        sb.append(" <#38BDF8><click:run_command:'/ruleta'>[Abrir /ruleta]</click>");
        return sb.toString();
    }

    // ==================== OVERCHARGED BOOKS (+1) & ANVIL RULES ====================

    public static String normalizeEnchantKey(String rawKey) {
        if (rawKey == null) return "";
        String k = rawKey.trim().toLowerCase(Locale.ROOT);
        int colon = k.indexOf(':');
        return colon >= 0 ? k.substring(colon + 1) : k;
    }

    /**
     * Only scalable enchantments (vanilla maxLevel >= 2), excluding curses and fixed-level / forbidden keys:
     * MENDING, SILK_TOUCH, INFINITY, FLAME, CHANNELING, AQUA_AFFINITY, MULTISHOT.
     */
    public static boolean isEligibleForOvercharge(String rawKey, int vanillaMaxLevel, boolean cursed) {
        String key = normalizeEnchantKey(rawKey);
        if (key.isEmpty() || cursed || vanillaMaxLevel < 2) {
            return false;
        }
        return !EXCLUDED_OVERCHARGE_KEYS.contains(key);
    }

    public static int overchargedLevel(int vanillaMaxLevel) {
        return Math.max(2, vanillaMaxLevel) + 1;
    }

    /**
     * Pure anvil enchantment merge when applying an Overcharged Book (+1) onto a target item:
     * - Verifies item compatibility via {@code canEnchantTarget}.
     * - Respects mutual conflicts against existing enchantments on the target.
     * - Preserves {@code maxLevel + 1} instead of vanilla clamping, without allowing stacking above bookLevel.
     */
    public static AnvilMergeResult mergeOverchargedAnvil(
        Map<String, Integer> targetEnchants,
        Map<String, Integer> bookEnchants,
        Map<String, EnchantmentDef> catalog,
        Predicate<String> canEnchantTarget
    ) {
        Map<String, Integer> merged = new LinkedHashMap<>();
        if (targetEnchants != null) {
            for (var e : targetEnchants.entrySet()) {
                String k = normalizeEnchantKey(e.getKey());
                if (!k.isEmpty() && e.getValue() != null && e.getValue() > 0) {
                    merged.put(k, e.getValue());
                }
            }
        }
        if (bookEnchants == null || bookEnchants.isEmpty()) {
            return new AnvilMergeResult(merged, 0, false);
        }

        int appliedOvercharged = 0;
        boolean changed = false;

        for (var entry : bookEnchants.entrySet()) {
            String bookKey = normalizeEnchantKey(entry.getKey());
            Integer rawLevel = entry.getValue();
            if (bookKey.isEmpty() || rawLevel == null || rawLevel <= 0) continue;
            if (canEnchantTarget != null && !canEnchantTarget.test(bookKey)) continue;

            EnchantmentDef def = catalog != null ? catalog.get(bookKey) : null;

            boolean hasConflict = false;
            for (String existingKey : merged.keySet()) {
                if (existingKey.equals(bookKey)) continue;
                EnchantmentDef existingDef = catalog != null ? catalog.get(existingKey) : null;
                if ((def != null && def.conflictsWith(existingKey))
                    || (existingDef != null && existingDef.conflictsWith(bookKey))) {
                    hasConflict = true;
                    break;
                }
            }
            if (hasConflict) continue;

            int cap = (def != null && isEligibleForOvercharge(bookKey, def.vanillaMaxLevel(), def.cursed()))
                ? overchargedLevel(def.vanillaMaxLevel())
                : (def != null ? Math.max(1, def.vanillaMaxLevel()) : rawLevel);
            int targetLevel = Math.min(rawLevel, cap);

            int current = merged.getOrDefault(bookKey, 0);
            int nextLevel;
            if (current == targetLevel && def != null && current < def.vanillaMaxLevel()) {
                nextLevel = current + 1;
            } else {
                nextLevel = Math.max(current, targetLevel);
            }

            if (nextLevel > current) {
                merged.put(bookKey, nextLevel);
                changed = true;
                if (def != null && nextLevel > def.vanillaMaxLevel()) {
                    appliedOvercharged++;
                }
            }
        }

        return new AnvilMergeResult(merged, appliedOvercharged, changed);
    }

    /**
     * Preserves any existing overcharged level (> vanilla max) from the left item when vanilla anvil
     * repair/combine tries to clamp it down back to vanilla maxLevel.
     */
    public static Map<String, Integer> preserveExistingOvercharges(
        Map<String, Integer> originalLeftEnchants,
        Map<String, Integer> vanillaResultEnchants,
        Map<String, EnchantmentDef> catalog
    ) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (vanillaResultEnchants != null) {
            for (var e : vanillaResultEnchants.entrySet()) {
                String k = normalizeEnchantKey(e.getKey());
                if (!k.isEmpty() && e.getValue() != null && e.getValue() > 0) {
                    out.put(k, e.getValue());
                }
            }
        }
        if (originalLeftEnchants == null || originalLeftEnchants.isEmpty()) {
            return out;
        }
        for (var e : originalLeftEnchants.entrySet()) {
            String k = normalizeEnchantKey(e.getKey());
            int leftLvl = e.getValue() != null ? e.getValue() : 0;
            EnchantmentDef def = catalog != null ? catalog.get(k) : null;
            if (def != null && leftLvl > def.vanillaMaxLevel()) {
                int cap = overchargedLevel(def.vanillaMaxLevel());
                int restored = Math.min(leftLvl, cap);
                int curr = out.getOrDefault(k, 0);
                if (curr > 0 && restored > curr) {
                    out.put(k, restored);
                }
            }
        }
        return out;
    }

    public static String formatRomanLevel(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(level);
        };
    }

    private static double clamp01(double v) {
        if (!Double.isFinite(v) || v <= 0.0) return 0.0;
        if (v >= 1.0) return Math.nextDown(1.0);
        return v;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
