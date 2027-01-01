package com.elfr8d.chichatuminecraft.economy;

import java.util.List;
import java.util.Random;

/**
 * Generador puro y determinista de los 5 Encargos Diarios del Leñador (Fase 5).
 * Cero dependencias de Bukkit/Paper.
 */
public final class WoodcutterCommissionGenerator {

    public record WoodcutterCommission(
        String id,
        String title,
        String materialName,
        String itemLabel,
        int amount,
        double baseSoles,
        double xpReward,
        int actionPoints,
        int minLevel,
        boolean vip
    ) {}

    private record Entry(String mat, String label, int amt, double soles, double xp, int acts) {}

    private static final List<Entry> STAIRS_POOL = List.of(
        new Entry("OAK_STAIRS", "Escaleras de Roble", 64, 1400.0, 28.0, 12),
        new Entry("SPRUCE_STAIRS", "Escaleras de Abeto", 64, 1500.0, 30.0, 12),
        new Entry("BIRCH_STAIRS", "Escaleras de Abedul", 64, 1500.0, 30.0, 12),
        new Entry("JUNGLE_STAIRS", "Escaleras de Jungla", 64, 1750.0, 34.0, 14),
        new Entry("ACACIA_STAIRS", "Escaleras de Acacia", 64, 1650.0, 32.0, 14),
        new Entry("DARK_OAK_STAIRS", "Escaleras de Roble Oscuro", 64, 1800.0, 36.0, 14),
        new Entry("MANGROVE_STAIRS", "Escaleras de Mangle", 64, 1900.0, 38.0, 15),
        new Entry("CHERRY_STAIRS", "Escaleras de Cerezo", 64, 1950.0, 40.0, 15)
    );

    private static final List<Entry> FUEL_POOL = List.of(
        new Entry("TORCH", "Antorchas", 128, 1250.0, 24.0, 10),
        new Entry("CHARCOAL", "Carbón Vegetal", 64, 1550.0, 30.0, 12),
        new Entry("CAMPFIRE", "Fogatas", 16, 1750.0, 34.0, 14)
    );

    private static final List<Entry> CARPENTRY_POOL = List.of(
        new Entry("BARREL", "Barriles", 32, 1850.0, 36.0, 14),
        new Entry("BOOKSHELF", "Librerías", 16, 2350.0, 46.0, 18),
        new Entry("OAK_FENCE", "Vallas de Roble", 64, 1600.0, 30.0, 12),
        new Entry("SPRUCE_FENCE", "Vallas de Abeto", 64, 1700.0, 32.0, 12),
        new Entry("CHEST", "Cofres", 32, 2000.0, 38.0, 15)
    );

    private static final List<Entry> SAPLINGS_LOGS_POOL = List.of(
        new Entry("OAK_SAPLING", "Retoños de Roble", 32, 1500.0, 28.0, 10),
        new Entry("SPRUCE_SAPLING", "Retoños de Abeto", 32, 1650.0, 30.0, 12),
        new Entry("BIRCH_SAPLING", "Retoños de Abedul", 32, 1600.0, 30.0, 12),
        new Entry("DARK_OAK_SAPLING", "Retoños de Roble Oscuro", 32, 1950.0, 36.0, 14),
        new Entry("STRIPPED_OAK_LOG", "Troncos de Roble sin corteza", 64, 1850.0, 34.0, 16),
        new Entry("STRIPPED_SPRUCE_LOG", "Troncos de Abeto sin corteza", 64, 1950.0, 36.0, 16)
    );

    private static final List<Entry> VIP_POOL = List.of(
        new Entry("DARK_OAK_STAIRS", "Escaleras de Roble Oscuro", 128, 3600.0, 70.0, 24),
        new Entry("BARREL", "Barriles", 64, 3800.0, 75.0, 26),
        new Entry("BOOKSHELF", "Librerías", 32, 4200.0, 85.0, 30)
    );

    private WoodcutterCommissionGenerator() {}

    public static double computePayoutSoles(double baseSoles, int woodcutterLevel) {
        if (baseSoles <= 0.0) return 0.0;
        return woodcutterLevel >= JobManager.WOODCUTTER_MAX_LEVEL
            ? Math.round(baseSoles * 1.25 * 100.0) / 100.0
            : baseSoles;
    }

    public static List<WoodcutterCommission> generateForDay(String dayKey) {
        long seed = (dayKey == null ? "2026-01-01" : dayKey).hashCode() * 31L + 7919L;
        Random rng = new Random(seed);
        String dk = dayKey == null ? "default" : dayKey;

        Entry s = STAIRS_POOL.get(rng.nextInt(STAIRS_POOL.size()));
        Entry f = FUEL_POOL.get(rng.nextInt(FUEL_POOL.size()));
        Entry c = CARPENTRY_POOL.get(rng.nextInt(CARPENTRY_POOL.size()));
        Entry l = SAPLINGS_LOGS_POOL.get(rng.nextInt(SAPLINGS_LOGS_POOL.size()));
        Entry v = VIP_POOL.get(rng.nextInt(VIP_POOL.size()));

        return List.of(
            new WoodcutterCommission("wc_stairs_" + dk, "Pedido de Escaleras", s.mat(), s.label(), s.amt(), s.soles(), s.xp(), s.acts(), 1, false),
            new WoodcutterCommission("wc_fuel_" + dk, "Suministro de Iluminación", f.mat(), f.label(), f.amt(), f.soles(), f.xp(), f.acts(), 1, false),
            new WoodcutterCommission("wc_carp_" + dk, "Encargo de Carpintería", c.mat(), c.label(), c.amt(), c.soles(), c.xp(), c.acts(), 2, false),
            new WoodcutterCommission("wc_silv_" + dk, "Reforestación y Madera", l.mat(), l.label(), l.amt(), l.soles(), l.xp(), l.acts(), 3, false),
            new WoodcutterCommission("wc_vip_" + dk, "Pedido VIP Maestro Carpintero", v.mat(), v.label(), v.amt(), v.soles(), v.xp(), v.acts(), JobManager.WOODCUTTER_MAX_LEVEL, true)
        );
    }
}
