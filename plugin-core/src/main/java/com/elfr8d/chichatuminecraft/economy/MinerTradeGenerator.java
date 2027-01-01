package com.elfr8d.chichatuminecraft.economy;

import java.util.List;
import java.util.Random;

/**
 * Generador puro y determinista del Trueque Diario y Encargos de Minerales del Minero (Fase 5).
 * Cero dependencias de Bukkit/Paper.
 */
public final class MinerTradeGenerator {

    public record TradeItem(String itemId, String label, int amount) {}

    public record MinerTrade(
        String id,
        String title,
        List<TradeItem> inputs,
        TradeItem outputItem,
        double solesReward,
        double xpReward,
        int actionPoints,
        int minLevel,
        boolean vip
    ) {
        public MinerTrade {
            inputs = List.copyOf(inputs);
        }
    }

    private MinerTradeGenerator() {}

    public static List<MinerTrade> generateForDay(String dayKey) {
        String dk = dayKey == null ? "2026-01-01" : dayKey;
        Random rng = new Random(dk.hashCode() * 37L + 104729L);

        // 1. Trueque Early -> Mid (Tungsteno)
        List<MinerTrade> earlyPool = List.of(
            new MinerTrade("mt_early_" + dk, "Trueque: Diamantes → Tungsteno",
                List.of(new TradeItem("minecraft:diamond", "Diamantes", 12)),
                new TradeItem("ctm:tungsten_ingot", "Lingotes de Tungsteno", 2), 0.0, 35.0, 12, 1, false),
            new MinerTrade("mt_early_" + dk, "Trueque: Titanio → Tungsteno",
                List.of(new TradeItem("ctm:titanium_ingot", "Lingotes de Titanio", 10)),
                new TradeItem("ctm:tungsten_ingot", "Lingotes de Tungsteno", 2), 0.0, 35.0, 12, 1, false),
            new MinerTrade("mt_early_" + dk, "Trueque: Cobalto → Tungsteno",
                List.of(new TradeItem("ctm:cobalt_ingot", "Lingotes de Cobalto", 16)),
                new TradeItem("ctm:tungsten_ingot", "Lingotes de Tungsteno", 2), 0.0, 38.0, 14, 1, false)
        );

        // 2. Trueque Mid -> Late (Osmio)
        List<MinerTrade> midPool = List.of(
            new MinerTrade("mt_mid_" + dk, "Trueque: Tungsteno → Osmio",
                List.of(new TradeItem("ctm:tungsten_ingot", "Lingotes de Tungsteno", 5)),
                new TradeItem("ctm:osmium_ingot", "Lingote de Osmio", 1), 0.0, 50.0, 18, 5, false),
            new MinerTrade("mt_mid_" + dk, "Trueque: Aleación → Osmio",
                List.of(
                    new TradeItem("ctm:cobalt_ingot", "Lingotes de Cobalto", 6),
                    new TradeItem("ctm:titanium_ingot", "Lingotes de Titanio", 6)
                ),
                new TradeItem("ctm:osmium_ingot", "Lingote de Osmio", 1), 0.0, 55.0, 20, 5, false),
            new MinerTrade("mt_mid_" + dk, "Trueque: Diamantes + Tungsteno → Osmio",
                List.of(
                    new TradeItem("minecraft:diamond", "Diamantes", 20),
                    new TradeItem("ctm:tungsten_ingot", "Lingotes de Tungsteno", 3)
                ),
                new TradeItem("ctm:osmium_ingot", "Lingote de Osmio", 1), 0.0, 55.0, 20, 5, false)
        );

        // 3. Trueque VIP Nv.11 (Iridio)
        List<MinerTrade> vipPool = List.of(
            new MinerTrade("mt_vip_" + dk, "Trueque VIP: Osmio + Diamantes → Iridio",
                List.of(
                    new TradeItem("ctm:osmium_ingot", "Lingotes de Osmio", 3),
                    new TradeItem("minecraft:diamond", "Diamantes", 8)
                ),
                new TradeItem("ctm:iridium_ingot", "Lingote de Iridio", 1), 0.0, 90.0, 30, JobManager.MINER_MAX_LEVEL, true),
            new MinerTrade("mt_vip_" + dk, "Trueque VIP: Tungsteno + Osmio → Iridio",
                List.of(
                    new TradeItem("ctm:tungsten_ingot", "Lingotes de Tungsteno", 5),
                    new TradeItem("ctm:osmium_ingot", "Lingotes de Osmio", 2)
                ),
                new TradeItem("ctm:iridium_ingot", "Lingote de Iridio", 1), 0.0, 95.0, 30, JobManager.MINER_MAX_LEVEL, true)
        );

        // 4. Encargo de Minerales Comunes -> Soles
        List<MinerTrade> commonOrderPool = List.of(
            new MinerTrade("mt_ord1_" + dk, "Encargo: Lingotes de Hierro",
                List.of(new TradeItem("minecraft:iron_ingot", "Lingotes de Hierro", 64)),
                null, 1650.0, 30.0, 12, 1, false),
            new MinerTrade("mt_ord1_" + dk, "Encargo: Lingotes de Oro",
                List.of(new TradeItem("minecraft:gold_ingot", "Lingotes de Oro", 48)),
                null, 2050.0, 36.0, 14, 1, false),
            new MinerTrade("mt_ord1_" + dk, "Encargo: Polvo de Redstone",
                List.of(new TradeItem("minecraft:redstone", "Redstone", 128)),
                null, 1600.0, 28.0, 10, 1, false),
            new MinerTrade("mt_ord1_" + dk, "Encargo: Lapislázuli",
                List.of(new TradeItem("minecraft:lapis_lazuli", "Lapislázuli", 96)),
                null, 1750.0, 30.0, 12, 1, false)
        );

        // 5. Encargo de Minerales Raros -> Soles
        List<MinerTrade> rareOrderPool = List.of(
            new MinerTrade("mt_ord2_" + dk, "Encargo Raro: Diamantes",
                List.of(new TradeItem("minecraft:diamond", "Diamantes", 16)),
                null, 2800.0, 50.0, 18, 4, false),
            new MinerTrade("mt_ord2_" + dk, "Encargo Raro: Cobalto",
                List.of(new TradeItem("ctm:cobalt_ingot", "Lingotes de Cobalto", 12)),
                null, 2650.0, 48.0, 18, 4, false),
            new MinerTrade("mt_ord2_" + dk, "Encargo Raro: Titanio",
                List.of(new TradeItem("ctm:titanium_ingot", "Lingotes de Titanio", 12)),
                null, 3100.0, 56.0, 20, 4, false),
            new MinerTrade("mt_ord2_" + dk, "Encargo Raro: Esmeraldas",
                List.of(new TradeItem("minecraft:emerald", "Esmeraldas", 64)),
                null, 3400.0, 60.0, 22, 4, false)
        );

        return List.of(
            earlyPool.get(rng.nextInt(earlyPool.size())),
            midPool.get(rng.nextInt(midPool.size())),
            vipPool.get(rng.nextInt(vipPool.size())),
            commonOrderPool.get(rng.nextInt(commonOrderPool.size())),
            rareOrderPool.get(rng.nextInt(rareOrderPool.size()))
        );
    }
}
