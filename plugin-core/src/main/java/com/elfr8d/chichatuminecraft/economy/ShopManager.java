package com.elfr8d.chichatuminecraft.economy;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.fishing.FishItemFactory;
import com.elfr8d.chichatuminecraft.fishing.FishingMath;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import com.elfr8d.chichatuminecraft.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Official Server Shop (/tienda) strictly limited to 2 purchase branches + anti-farm /vender (Spec 04 §2):
 *   - Branch 1: DECORATIVOS (custom Peruvian 3D furniture & utility items)
 *   - Branch 2: CONSTRUCCION (buy-only Peruvian + vanilla architectural blocks, zero redstone/farm items)
 *   - /vender: 5,000 S/ personal daily cap + persistent dynamic pricing (-5% per step, 40% floor,
 *     +25% gap recovery toward base price every 24h surviving restarts).
 */
public final class ShopManager {

    public enum Branch { DECORATIVOS, CONSTRUCCION }

    public record ShopEntry(String itemId, String displayName, Branch branch, int unitAmount, double priceSoles) {}
    public record SellEntry(Material material, String displayName, double basePricePerItem) {}
    public record DynamicSaleResult(double newMultiplier, int newPendingItems, int stepsTriggered) {}

    public static final double SELL_DAILY_CAP = 5000.0;
    public static final int DYNAMIC_STEP_ITEMS = 640; // 10 stacks
    public static final double DYNAMIC_DROP_PER_STEP = 0.05;
    public static final double DYNAMIC_FLOOR = 0.40;
    public static final double DYNAMIC_CEILING = 1.00;
    public static final double DYNAMIC_RECOVERY_RATE = 0.25;
    public static final int DYNAMIC_RECOVERY_HOURS = 24;
    public static final long DYNAMIC_RECOVERY_INTERVAL_MS = DYNAMIC_RECOVERY_HOURS * 3_600_000L;
    public static final int MAX_RECOVERY_CATCHUP_CYCLES = 30;
    public static final String KV_LAST_RECOVERY_MS = "shop_dynamic_last_recovery_ms";
    public static final double CONFIRM_THRESHOLD = 15000.0;

    private static final double RECOVERY_SNAP_EPSILON = 1e-4;

    private static final Set<String> FORBIDDEN_CONSTRUCTION_EXACT = Set.of(
        "redstone", "redstone_wire", "redstone_block", "redstone_torch", "redstone_wall_torch", "redstone_lamp",
        "hopper", "piston", "sticky_piston", "piston_head", "moving_piston",
        "observer", "dispenser", "dropper", "repeater", "comparator", "crafter",
        "lever", "daylight_detector", "target", "tripwire", "tripwire_hook",
        "sculk_sensor", "calibrated_sculk_sensor", "trapped_chest", "lectern",
        "slime_block", "slime_ball", "honey_block", "honey_bottle",
        "tnt", "spawner", "trial_spawner", "vault", "command_block", "chain_command_block", "repeating_command_block",
        "structure_block", "jigsaw", "barrier", "beacon", "conduit",
        "bell", "lightning_rod", "note_block", "jukebox", "magma_block", "soul_sand",
        "water_bucket", "lava_bucket", "farmland", "bone_meal", "activator_rail", "detector_rail", "powered_rail", "rail"
    );

    private static final List<String> FORBIDDEN_CONSTRUCTION_TOKENS = List.of(
        "redstone", "hopper", "piston", "observer", "dispenser", "dropper",
        "repeater", "comparator", "slime", "honey_block", "minecart", "rail",
        "pressure_plate", "button", "shulker_box", "sculk_sensor", "command_block", "spawner"
    );

    public static final List<ShopEntry> DECORATIVES = List.of(
        new ShopEntry("ctm:miner_lantern", "Farol Minero de Bronce", Branch.DECORATIVOS, 1, 650.0),
        new ShopEntry("ctm:chicheria_table", "Mesa de Chichería", Branch.DECORATIVOS, 1, 900.0),
        new ShopEntry("ctm:algarrobo_bench", "Banca de Algarrobo", Branch.DECORATIVOS, 1, 750.0),
        new ShopEntry("ctm:cabeza_clava", "Estela Chavín (Cabeza Clava)", Branch.DECORATIVOS, 1, 1800.0),
        new ShopEntry("ctm:bandera_peru", "Bandera del Perú (3D)", Branch.DECORATIVOS, 1, 1200.0),
        new ShopEntry("ctm:jaba_chicha", "Cajón de Cerveza / Chicha", Branch.DECORATIVOS, 1, 850.0),
        new ShopEntry("ctm:neon_sign_chicha", "Cartel Neón Chicha tu Minecraft", Branch.DECORATIVOS, 1, 2500.0),
        new ShopEntry("ctm:retablo_ayacuchano", "Retablo Ayacuchano", Branch.DECORATIVOS, 1, 2200.0),
        new ShopEntry("ctm:bandera_peru_xl", "Bandera del Perú Extra Grande (3D)", Branch.DECORATIVOS, 1, 2600.0),
        new ShopEntry("ctm:silla_algarrobo", "Silla de Algarrobo", Branch.DECORATIVOS, 1, 550.0),
        new ShopEntry("ctm:torito_pucara", "Torito de Pucará", Branch.DECORATIVOS, 1, 950.0),
        new ShopEntry("ctm:ekeko_abundancia", "Ekeko de la Abundancia", Branch.DECORATIVOS, 1, 1300.0),
        new ShopEntry("ctm:tumi_dorado", "Tumi Ceremonial de Oro", Branch.DECORATIVOS, 1, 1900.0),
        new ShopEntry("ctm:cajon_peruano", "Cajón Peruano", Branch.DECORATIVOS, 1, 800.0),
        new ShopEntry("ctm:parrilla_anticuchos", "Parrilla de Anticuchos", Branch.DECORATIVOS, 1, 1600.0),
        new ShopEntry("ctm:vasija_nazca", "Huaco / Vasija Precolombina", Branch.DECORATIVOS, 1, 900.0),
        new ShopEntry("ctm:barril_chicha", "Barril de Chicha de Jora", Branch.DECORATIVOS, 1, 1100.0),
        new ShopEntry("ctm:poste_colonial", "Farol Colonial de Pie", Branch.DECORATIVOS, 1, 1250.0),
        new ShopEntry("ctm:alfombra_aguayo", "Tapete Textil Aguayo", Branch.DECORATIVOS, 1, 700.0),
        new ShopEntry("ctm:orbital_display_pedestal", "Expositor Giratorio Arcano", Branch.DECORATIVOS, 1, 3500.0),
        new ShopEntry("ctm:penicilina", "Inyección de Penicilina (Cura Cucardas)", Branch.DECORATIVOS, 1, 2000.0),
        new ShopEntry("ctm:proteccion_cucardas", "Protección Premium (0% Contagio)", Branch.DECORATIVOS, 1, 500.0),
        new ShopEntry(ItemUtil.ANTI_BOSS_AMULET_ID, "Amuleto Apu Anti-Boss", Branch.DECORATIVOS, 1, 3500.0),
        new ShopEntry(ItemUtil.CHORO_LOCKPICK_ID, "Ganzúa de Choro", Branch.DECORATIVOS, 1, 1500.0),
        new ShopEntry(ItemUtil.ASSASSIN_DAGGER_ID, "Daga de Asesino", Branch.DECORATIVOS, 1, 3500.0),
        new ShopEntry(ItemUtil.LAW_SAN_MARTIN_ID, "San Martín de Rondero", Branch.DECORATIVOS, 1, 2500.0),
        new ShopEntry(ItemUtil.LAW_MACANA_ID, "Macana de Policía", Branch.DECORATIVOS, 1, 2500.0)
    );

    public static final List<ShopEntry> CONSTRUCTION = List.of(
        // 8 Peruvian aesthetic custom blocks (x16)
        new ShopEntry("ctm:sacsayhuaman_stone", "Piedra de Sacsayhuamán", Branch.CONSTRUCCION, 16, 320.0),
        new ShopEntry("ctm:sillar_block", "Sillar Arequipeño", Branch.CONSTRUCCION, 16, 280.0),
        new ShopEntry("ctm:carved_sillar", "Sillar Tallado Colonial", Branch.CONSTRUCCION, 16, 400.0),
        new ShopEntry("ctm:adobe_brick", "Ladrillo de Adobe Andino", Branch.CONSTRUCCION, 16, 220.0),
        new ShopEntry("ctm:andean_roof_tile", "Teja Andina de Arcilla", Branch.CONSTRUCCION, 16, 260.0),
        new ShopEntry("ctm:algarrobo_planks", "Madera de Algarrobo", Branch.CONSTRUCCION, 16, 240.0),
        new ShopEntry("ctm:puno_slate", "Losa de Pizarra de Puno", Branch.CONSTRUCCION, 16, 260.0),
        new ShopEntry("ctm:aguayo_block", "Tapiz Textil Aguayo", Branch.CONSTRUCCION, 16, 380.0),
        // Concretos (x16)
        new ShopEntry("minecraft:white_concrete", "Concreto Blanco", Branch.CONSTRUCCION, 16, 140.0),
        new ShopEntry("minecraft:light_gray_concrete", "Concreto Gris Claro", Branch.CONSTRUCCION, 16, 140.0),
        new ShopEntry("minecraft:gray_concrete", "Concreto Gris", Branch.CONSTRUCCION, 16, 140.0),
        new ShopEntry("minecraft:black_concrete", "Concreto Negro", Branch.CONSTRUCCION, 16, 150.0),
        new ShopEntry("minecraft:red_concrete", "Concreto Rojo", Branch.CONSTRUCCION, 16, 150.0),
        new ShopEntry("minecraft:yellow_concrete", "Concreto Amarillo", Branch.CONSTRUCCION, 16, 150.0),
        // Terracotas (x16)
        new ShopEntry("minecraft:terracotta", "Terracota", Branch.CONSTRUCCION, 16, 120.0),
        new ShopEntry("minecraft:white_terracotta", "Terracota Blanca", Branch.CONSTRUCCION, 16, 130.0),
        new ShopEntry("minecraft:orange_terracotta", "Terracota Naranja", Branch.CONSTRUCCION, 16, 130.0),
        new ShopEntry("minecraft:red_terracotta", "Terracota Roja", Branch.CONSTRUCCION, 16, 130.0),
        // Ladrillos: piedra, deepslate, barro, nether, arcilla, toba, piedra negra (x16)
        new ShopEntry("minecraft:stone_bricks", "Ladrillos de Piedra", Branch.CONSTRUCCION, 16, 130.0),
        new ShopEntry("minecraft:deepslate_bricks", "Ladrillos de Pizarra Profunda", Branch.CONSTRUCCION, 16, 160.0),
        new ShopEntry("minecraft:mud_bricks", "Ladrillos de Barro", Branch.CONSTRUCCION, 16, 140.0),
        new ShopEntry("minecraft:nether_bricks", "Ladrillos del Nether", Branch.CONSTRUCCION, 16, 170.0),
        new ShopEntry("minecraft:bricks", "Ladrillos de Arcilla", Branch.CONSTRUCCION, 16, 150.0),
        new ShopEntry("minecraft:tuff_bricks", "Ladrillos de Toba", Branch.CONSTRUCCION, 16, 150.0),
        new ShopEntry("minecraft:polished_blackstone_bricks", "Ladrillos de Piedra Negra", Branch.CONSTRUCCION, 16, 180.0),
        // Cuarzo, calcita y toba (x16)
        new ShopEntry("minecraft:quartz_block", "Bloque de Cuarzo", Branch.CONSTRUCCION, 16, 220.0),
        new ShopEntry("minecraft:smooth_quartz", "Cuarzo Liso", Branch.CONSTRUCCION, 16, 240.0),
        new ShopEntry("minecraft:calcite", "Calcita", Branch.CONSTRUCCION, 16, 160.0),
        new ShopEntry("minecraft:polished_tuff", "Toba Pulida", Branch.CONSTRUCCION, 16, 140.0),
        // Vidrio / Cristal (x16)
        new ShopEntry("minecraft:glass", "Cristal", Branch.CONSTRUCCION, 16, 120.0),
        new ShopEntry("minecraft:white_stained_glass", "Cristal Blanco", Branch.CONSTRUCCION, 16, 140.0),
        new ShopEntry("minecraft:tinted_glass", "Vidrio Tintado", Branch.CONSTRUCCION, 16, 220.0),
        // Troncos y tablones base (no vendibles en /vender -> cero arbitraje) (x16)
        new ShopEntry("minecraft:birch_log", "Tronco de Abedul", Branch.CONSTRUCCION, 16, 140.0),
        new ShopEntry("minecraft:cherry_log", "Tronco de Cerezo", Branch.CONSTRUCCION, 16, 160.0),
        new ShopEntry("minecraft:stripped_oak_log", "Tronco de Roble Sin Corteza", Branch.CONSTRUCCION, 16, 150.0),
        new ShopEntry("minecraft:stripped_spruce_log", "Tronco de Abeto Sin Corteza", Branch.CONSTRUCCION, 16, 150.0),
        new ShopEntry("minecraft:oak_planks", "Tablones de Roble", Branch.CONSTRUCCION, 16, 90.0),
        new ShopEntry("minecraft:spruce_planks", "Tablones de Abeto", Branch.CONSTRUCCION, 16, 90.0),
        new ShopEntry("minecraft:dark_oak_planks", "Tablones de Roble Oscuro", Branch.CONSTRUCCION, 16, 100.0)
    );

    public static final List<SellEntry> SELLABLES = List.of(
        // Vanilla basic ores/minerals
        new SellEntry(Material.COAL, "Carbón", 1.5),
        new SellEntry(Material.COPPER_INGOT, "Lingote de Cobre", 2.0),
        new SellEntry(Material.IRON_INGOT, "Lingote de Hierro", 4.0),
        new SellEntry(Material.GOLD_INGOT, "Lingote de Oro", 6.0),
        new SellEntry(Material.REDSTONE, "Redstone", 1.2),
        new SellEntry(Material.LAPIS_LAZULI, "Lapislázuli", 2.0),
        new SellEntry(Material.QUARTZ, "Cuarzo del Nether", 2.5),
        new SellEntry(Material.AMETHYST_SHARD, "Fragmento de Amatista", 3.0),
        // Basic logs
        new SellEntry(Material.OAK_LOG, "Tronco de Roble", 1.5),
        new SellEntry(Material.SPRUCE_LOG, "Tronco de Abeto", 1.5),
        new SellEntry(Material.DARK_OAK_LOG, "Tronco de Roble Oscuro", 1.8),
        // Basic crops
        new SellEntry(Material.WHEAT, "Trigo", 1.2),
        new SellEntry(Material.POTATO, "Papa", 1.0),
        new SellEntry(Material.CARROT, "Zanahoria", 1.0),
        new SellEntry(Material.BEETROOT, "Remolacha", 1.2),
        new SellEntry(Material.SUGAR_CANE, "Caña de Azúcar", 0.8),
        new SellEntry(Material.PUMPKIN, "Calabaza", 1.5),
        new SellEntry(Material.MELON_SLICE, "Sandía", 0.5),
        // Raw fish
        new SellEntry(Material.COD, "Bacalao Crudo", 3.0),
        new SellEntry(Material.SALMON, "Salmón Crudo", 3.5)
    );

    private final ChichaTuMinecraftCore plugin;
    private BukkitTask recoveryTask;

    public ShopManager(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        int applied = runRecoveryCheckIfDue(System.currentTimeMillis());
        if (applied > 0) {
            plugin.getLogger().info("[Shop] Recuperación dinámica aplicada al iniciar (" + applied + " ciclo(s) de "
                + dynamicRecoveryHours() + "h).");
        }
        // Check every 10 minutes while online so 24h recovery runs even without restarts
        this.recoveryTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int cycles = runRecoveryCheckIfDue(System.currentTimeMillis());
            if (cycles > 0) {
                plugin.getLogger().info("[Shop] Recuperación dinámica programada aplicada (" + cycles + " ciclo(s)).");
            }
        }, 20L * 600L, 20L * 600L);
    }

    public void stop() {
        if (recoveryTask != null) {
            recoveryTask.cancel();
            recoveryTask = null;
        }
    }

    public int runRecoveryCheckIfDue(long nowMs) {
        long intervalMs = Math.max(1, dynamicRecoveryHours()) * 3_600_000L;
        return applyPendingRecovery(
            plugin.db(),
            nowMs,
            dynamicRecoveryRate(),
            dynamicFloor(),
            dynamicCeiling(),
            intervalMs,
            dynamicRecoveryMaxCatchupCycles()
        );
    }

    public double confirmThreshold() {
        return plugin.economyConfig().confirmThreshold();
    }

    public double sellDailyCap() {
        return plugin.economyConfig().sellDailyCap();
    }

    public int dynamicStepItems() {
        return plugin.economyConfig().dynamicStepItems();
    }

    public double dynamicDropPerStep() {
        return plugin.economyConfig().dynamicDropPerStep();
    }

    public double dynamicFloor() {
        return plugin.economyConfig().dynamicFloor();
    }

    public double dynamicCeiling() {
        return plugin.economyConfig().dynamicCeiling();
    }

    public double dynamicRecoveryRate() {
        return plugin.economyConfig().dynamicRecoveryRate();
    }

    public int dynamicRecoveryHours() {
        return plugin.economyConfig().dynamicRecoveryHours();
    }

    public int dynamicRecoveryMaxCatchupCycles() {
        return plugin.economyConfig().dynamicRecoveryMaxCatchupCycles();
    }

    public List<ShopEntry> getDecoratives() {
        return plugin.economyConfig().decoratives();
    }

    public List<ShopEntry> getConstruction() {
        return plugin.economyConfig().construction();
    }

    public List<SellEntry> getSellables() {
        return plugin.economyConfig().sellables();
    }

    /**
     * Pure validator for the Construction branch: allows only architectural blocks and strictly
     * rejects redstone, hoppers, pistons, observers, dispensers, slime, honey, and farm/technical items.
     */
    public static boolean isAllowedConstructionItem(String itemId) {
        if (itemId == null || itemId.isBlank()) return false;
        String normalized = itemId.trim().toLowerCase(Locale.ROOT);
        int colon = normalized.indexOf(':');
        String key = (colon >= 0) ? normalized.substring(colon + 1) : normalized;
        if (key.isBlank()) return false;
        if (FORBIDDEN_CONSTRUCTION_EXACT.contains(key)) return false;
        for (String token : FORBIDDEN_CONSTRUCTION_TOKENS) {
            if (key.contains(token)) return false;
        }
        return true;
    }

    /**
     * Pure arbitrage check: returns true if a shop itemId maps to any vanilla Material sold in /vender.
     */
    public static boolean isSellableItemId(String itemId, List<SellEntry> sellables) {
        if (itemId == null || itemId.isBlank() || sellables == null || sellables.isEmpty()) return false;
        String normalized = itemId.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("ctm:")) return false;
        String key = normalized.startsWith("minecraft:") ? normalized.substring("minecraft:".length()) : normalized;
        String upper = key.toUpperCase(Locale.ROOT);
        for (SellEntry s : sellables) {
            if (s != null && s.material() != null && s.material().name().equals(upper)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Dynamic soft pricing formula (Spec 04 §2.3):
     * Every 10 stacks (640 items) sold globally today lowers price by 5%, floored at 40%.
     */
    public static double computeDynamicMultiplier(int globalItemsSoldToday) {
        return computeDynamicMultiplier(globalItemsSoldToday, DYNAMIC_STEP_ITEMS, DYNAMIC_DROP_PER_STEP, DYNAMIC_FLOOR);
    }

    public static double computeDynamicMultiplier(int globalItemsSoldToday, int stepItems, double dropPerStep, double floor) {
        int steps = Math.max(0, globalItemsSoldToday) / Math.max(1, stepItems);
        double mult = 1.0 - (steps * dropPerStep);
        return Math.max(floor, Math.round(mult * 100.0) / 100.0);
    }

    public static double computeSellPrice(double basePricePerItem, int globalItemsSoldToday) {
        return Math.round(basePricePerItem * computeDynamicMultiplier(globalItemsSoldToday) * 100.0) / 100.0;
    }

    /**
     * Pure single-step dynamic recovery: moves current value toward base by recoveryRate of the gap
     * (actual + (base - actual) * rate), clamped within [floor, ceiling].
     */
    public static double recoverValueStep(double current, double base, double recoveryRate, double floor, double ceiling) {
        double lo = Math.min(floor, ceiling);
        double hi = Math.max(floor, ceiling);
        double rate = Math.max(0.0, Math.min(1.0, recoveryRate));
        double clampedCurrent = Math.max(lo, Math.min(hi, current));
        double next = clampedCurrent + (base - clampedCurrent) * rate;
        next = Math.max(lo, Math.min(hi, next));
        if (Math.abs(base - next) < RECOVERY_SNAP_EPSILON && base >= lo && base <= hi) {
            return base;
        }
        return next;
    }

    public static double recoverValueCycles(double current, double base, double recoveryRate, double floor, double ceiling, int cycles) {
        return recoverValueCycles(current, base, recoveryRate, floor, ceiling, cycles, MAX_RECOVERY_CATCHUP_CYCLES);
    }

    /**
     * Pure multi-cycle recovery with controlled catch-up cap.
     */
    public static double recoverValueCycles(
        double current, double base, double recoveryRate, double floor, double ceiling, int cycles, int maxCycles
    ) {
        double lo = Math.min(floor, ceiling);
        double hi = Math.max(floor, ceiling);
        double val = Math.max(lo, Math.min(hi, current));
        int applied = Math.max(0, Math.min(cycles, Math.max(0, maxCycles)));
        for (int i = 0; i < applied; i++) {
            val = recoverValueStep(val, base, recoveryRate, lo, hi);
            if (Math.abs(val - base) < 1e-9) {
                break;
            }
        }
        return val;
    }

    /**
     * Pure helper: computes how many full 24h recovery cycles elapsed since lastRecoveryMs,
     * capped at maxCycles to survive multi-day server downtime safely.
     */
    public static int computePendingRecoveryCycles(long lastRecoveryMs, long nowMs, long cycleMs, int maxCycles) {
        if (lastRecoveryMs <= 0L || nowMs <= lastRecoveryMs || cycleMs <= 0L || maxCycles <= 0) {
            return 0;
        }
        long elapsed = nowMs - lastRecoveryMs;
        long rawCycles = elapsed / cycleMs;
        if (rawCycles <= 0L) return 0;
        return (int) Math.min(rawCycles, maxCycles);
    }

    /**
     * Pure helper: advances the persisted recovery timestamp without drift during normal operation,
     * or snaps to nowMs if downtime exceeded maxCycles.
     */
    public static long advanceRecoveryTimestamp(long lastRecoveryMs, long nowMs, long cycleMs, int appliedCycles, int maxCycles) {
        if (lastRecoveryMs <= 0L) return nowMs;
        if (appliedCycles <= 0 || cycleMs <= 0L) return lastRecoveryMs;
        long rawCycles = Math.max(0L, (nowMs - lastRecoveryMs) / cycleMs);
        if (maxCycles > 0 && rawCycles > maxCycles) {
            return nowMs;
        }
        return lastRecoveryMs + (appliedCycles * cycleMs);
    }

    /**
     * Pure helper: applies a player sale to the persistent dynamic multiplier + pending volume buffer.
     */
    public static DynamicSaleResult applySaleToDynamicState(
        double currentMultiplier, int pendingItems, int soldQty,
        int stepItems, double dropPerStep, double floor, double ceiling
    ) {
        double lo = Math.min(floor, ceiling);
        double hi = Math.max(floor, ceiling);
        int safeStep = Math.max(1, stepItems);
        int totalPending = Math.max(0, pendingItems) + Math.max(0, soldQty);
        int steps = totalPending / safeStep;
        int rem = totalPending % safeStep;
        double clampedCur = Math.max(lo, Math.min(hi, currentMultiplier));
        double next = Math.max(lo, Math.min(hi, clampedCur - (steps * Math.max(0.0, dropPerStep))));
        next = Math.round(next * 10000.0) / 10000.0;
        if (next <= lo + 1e-9) {
            next = lo;
            rem = 0;
        }
        return new DynamicSaleResult(next, rem, steps);
    }

    /**
     * Applies any pending 24h recovery cycles to all persisted per-player dynamic prices in SQLite and updates server_kv.
     */
    public static int applyPendingRecovery(
        DatabaseManager db, long nowMs, double recoveryRate, double floor, double ceiling, long cycleMs, int maxCycles
    ) {
        if (db == null) return 0;
        long lastRecoveryMs = parseLongOrZero(db.getKv(KV_LAST_RECOVERY_MS).orElse("0"));
        if (lastRecoveryMs <= 0L) {
            db.setKv(KV_LAST_RECOVERY_MS, String.valueOf(nowMs));
            return 0;
        }
        int cycles = computePendingRecoveryCycles(lastRecoveryMs, nowMs, cycleMs, maxCycles);
        if (cycles <= 0) {
            return 0;
        }
        for (DatabaseManager.PlayerDynamicPriceState st : db.listPlayerDynamicPriceStates()) {
            double recovered = recoverValueCycles(st.multiplier(), 1.0, recoveryRate, floor, ceiling, cycles, maxCycles);
            recovered = Math.round(recovered * 10000.0) / 10000.0;
            if (Math.abs(recovered - 1.0) <= RECOVERY_SNAP_EPSILON) {
                db.deletePlayerDynamicPriceState(st.uuid(), st.material());
            } else {
                db.upsertPlayerDynamicPriceState(st.uuid(), st.material(), recovered, 0, nowMs);
            }
        }
        long nextTs = advanceRecoveryTimestamp(lastRecoveryMs, nowMs, cycleMs, cycles, maxCycles);
        db.setKv(KV_LAST_RECOVERY_MS, String.valueOf(nextTs));
        return cycles;
    }

    private static long parseLongOrZero(String raw) {
        if (raw == null || raw.isBlank()) return 0L;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    public double getCurrentUnitSellPrice(java.util.UUID playerUuid, SellEntry entry) {
        double mult = getCurrentMultiplier(playerUuid, entry);
        return Math.round(entry.basePricePerItem() * mult * 100.0) / 100.0;
    }

    public double getCurrentMultiplier(java.util.UUID playerUuid, SellEntry entry) {
        double lo = dynamicFloor();
        double hi = dynamicCeiling();
        double persisted = plugin.db().getPlayerDynamicPriceState(playerUuid, entry.material().name())
            .map(DatabaseManager.PlayerDynamicPriceState::multiplier)
            .orElse(1.0);
        return Math.max(lo, Math.min(hi, persisted));
    }

    public boolean buy(Player p, ShopEntry entry, int multiplier) {
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().denyIfServiceLocked(p)) {
            return false;
        }
        int mult = Math.max(1, multiplier);
        double totalPrice = entry.priceSoles() * mult;
        int totalQty = entry.unitAmount() * mult;

        if (!plugin.eco().has(p, totalPrice)) {
            double missing = totalPrice - plugin.eco().getBalance(p);
            p.sendMessage(TextUtil.msg("<#F87171>Te faltan <#FACC15>" + TextUtil.formatSoles(missing) + " <#F87171>— Usa <#FACC15>/jobs <#F87171>o <#FACC15>/vender<#F87171>."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!plugin.eco().withdraw(p, totalPrice)) return false;

        int rem = totalQty;
        while (rem > 0) {
            ItemStack built = ItemUtil.buildItem(entry.itemId(), rem);
            int given = Math.max(1, built.getAmount());
            ItemUtil.giveOrDrop(p, built);
            rem -= given;
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        p.sendActionBar(TextUtil.mm("<#4ADE80>✔ Compraste ×" + totalQty + " <#F8FAFC>" + entry.displayName()
            + " <#94A3B8>por <#FACC15>" + TextUtil.formatSoles(totalPrice)));
        return true;
    }

    public boolean sell(Player p, SellEntry entry, boolean sellAll) {
        if (plugin.pvpAbuse() != null && plugin.pvpAbuse().denyIfServiceLocked(p)) {
            return false;
        }
        String today = plugin.currentDayKey();
        var profile = plugin.db().getPlayerProfile(p.getUniqueId());
        double earnedToday = today.equals(profile.dailyResetDay()) ? profile.dailySellEarned() : 0.0;
        if (!today.equals(profile.dailyResetDay())) {
            plugin.db().updatePlayerColumn(p.getUniqueId(), "daily_sell_earned", 0.0);
            plugin.db().updatePlayerColumn(p.getUniqueId(), "daily_jobs_earned", 0.0);
            plugin.db().updatePlayerColumn(p.getUniqueId(), "daily_reset_day", today);
            plugin.db().resetPlayerJobDailyEarned(p.getUniqueId(), today);
        }

        double cap = sellDailyCap();
        double remainingCap = cap - earnedToday;
        if (remainingCap <= 0.01) {
            p.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu tope diario de venta (<#FACC15>" + TextUtil.formatSoles(cap) + "<#F87171>). Se reinicia a las 6:00 AM PET."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        int owned = countVanillaMaterial(p, entry.material());
        if (owned <= 0) {
            p.sendMessage(TextUtil.msg("<#F87171>No llevas <#F8FAFC>" + entry.displayName() + " <#F87171>en tu inventario."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        java.util.UUID uid = p.getUniqueId();
        int desired = sellAll ? owned : Math.min(owned, 64);
        double unitPrice = getCurrentUnitSellPrice(uid, entry);
        int maxAffordableQty = (int) Math.floor(remainingCap / Math.max(0.01, unitPrice));
        int qty = Math.min(desired, Math.max(1, maxAffordableQty));
        double payout = Math.min(remainingCap, Math.round(qty * unitPrice * 100.0) / 100.0);

        removeVanillaMaterial(p, entry.material(), qty);
        String matName = entry.material().name();
        long nowMs = System.currentTimeMillis();
        plugin.db().addDailySellVolume(today, matName, qty);
        var curState = plugin.db().getPlayerDynamicPriceState(uid, matName)
            .orElse(new DatabaseManager.PlayerDynamicPriceState(uid, matName, 1.0, 0, nowMs));
        DynamicSaleResult dyn = applySaleToDynamicState(
            curState.multiplier(),
            curState.pendingItems(),
            qty,
            dynamicStepItems(),
            dynamicDropPerStep(),
            dynamicFloor(),
            dynamicCeiling()
        );
        plugin.db().upsertPlayerDynamicPriceState(uid, matName, dyn.newMultiplier(), dyn.newPendingItems(), nowMs);
        plugin.db().updatePlayerColumn(p.getUniqueId(), "daily_sell_earned", earnedToday + payout);
        plugin.eco().deposit(p, payout);

        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
        p.sendActionBar(TextUtil.mm("<#4ADE80>✔ Vendiste ×" + qty + " " + entry.displayName()
            + " por <#FACC15>" + TextUtil.formatSoles(payout)
            + " <#94A3B8>(" + Math.round(earnedToday + payout) + "/" + Math.round(cap) + " S/)"));
        return true;
    }

    private int countVanillaMaterial(Player p, Material mat) {
        int count = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it != null && it.getType() == mat && ItemUtil.getCustomId(it) == null) {
                count += it.getAmount();
            }
        }
        return count;
    }

    private void removeVanillaMaterial(Player p, Material mat, int amount) {
        int rem = amount;
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && rem > 0; i++) {
            ItemStack it = contents[i];
            if (it != null && it.getType() == mat && ItemUtil.getCustomId(it) == null) {
                int take = Math.min(rem, it.getAmount());
                it.setAmount(it.getAmount() - take);
                if (it.getAmount() <= 0) contents[i] = null;
                rem -= take;
            }
        }
        p.getInventory().setStorageContents(contents);
    }

    // ==================== PESCADERÍA CHICHA (Sin saturación · Tope independiente por nivel) ====================

    public record InventoryFishSummary(int count, double totalValueSoles) {}

    public double getFishDailyCap(UUID uuid) {
        int fisherLvl = plugin.jobs() != null ? plugin.jobs().getJobLevel(uuid, JobManager.FISHER_JOB_ID) : 0;
        return FishingMath.computeFishDailyCap(fisherLvl, plugin.economyConfig().fishingShopDailyCaps());
    }

    public double getFishDailyEarned(UUID uuid) {
        return plugin.db().getDailyFishSellEarned(uuid, plugin.currentDayKey());
    }

    public Map<String, InventoryFishSummary> inspectInventoryFish(Player p) {
        Map<String, InventoryFishSummary> map = new HashMap<>();
        if (p == null) return map;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            var infoOpt = FishItemFactory.readFishInfo(it);
            if (infoOpt.isEmpty()) continue;
            var info = infoOpt.get();
            int qty = Math.max(1, it.getAmount());
            double val = info.sellPriceSoles() * qty;
            InventoryFishSummary prev = map.getOrDefault(info.species().id(), new InventoryFishSummary(0, 0.0));
            map.put(info.species().id(), new InventoryFishSummary(prev.count() + qty, Math.round((prev.totalValueSoles() + val) * 100.0) / 100.0));
        }
        return map;
    }

    public InventoryFishSummary inspectTotalInventoryFish(Player p) {
        int count = 0;
        double total = 0.0;
        for (InventoryFishSummary s : inspectInventoryFish(p).values()) {
            count += s.count();
            total += s.totalValueSoles();
        }
        return new InventoryFishSummary(count, Math.round(total * 100.0) / 100.0);
    }

    public boolean sellFishBySpecies(Player p, String speciesId) {
        return sellCustomFishInternal(p, speciesId);
    }

    public boolean sellAllCustomFish(Player p) {
        return sellCustomFishInternal(p, null);
    }

    private boolean sellCustomFishInternal(Player p, String onlySpeciesId) {
        UUID uid = p.getUniqueId();
        String today = plugin.currentDayKey();
        double cap = getFishDailyCap(uid);
        double earnedToday = plugin.db().getDailyFishSellEarned(uid, today);
        double remaining = cap - earnedToday;

        if (remaining <= 0.01) {
            p.sendMessage(TextUtil.msg("<#F87171>Alcanzaste tu tope diario de Pescadería (<#FACC15>" + TextUtil.formatSoles(cap)
                + "<#F87171>). Sube tu nivel de Pescador para ampliarlo (máx. 20,000 S/)."));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        ItemStack[] contents = p.getInventory().getStorageContents();
        int soldCount = 0;
        int skippedForCap = 0;
        double payout = 0.0;

        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            var infoOpt = FishItemFactory.readFishInfo(it);
            if (infoOpt.isEmpty()) continue;
            var info = infoOpt.get();
            if (onlySpeciesId != null && !onlySpeciesId.equals(info.species().id())) continue;

            int stackAmount = Math.max(1, it.getAmount());
            double unitPrice = info.sellPriceSoles();
            int kept = stackAmount;
            for (int u = 0; u < stackAmount; u++) {
                if (payout + unitPrice <= remaining + 0.005) {
                    payout += unitPrice;
                    soldCount++;
                    kept--;
                } else {
                    skippedForCap++;
                }
            }
            if (kept <= 0) {
                contents[i] = null;
            } else if (kept != stackAmount) {
                it.setAmount(kept);
            }
        }

        if (soldCount == 0) {
            if (skippedForCap > 0) {
                p.sendMessage(TextUtil.msg("<#F87171>Tu tope restante de hoy (<#FACC15>" + TextUtil.formatSoles(remaining)
                    + "<#F87171>) no alcanza para vender los peces seleccionados sin perder valor."));
            } else {
                p.sendMessage(TextUtil.msg("<#F87171>No llevas peces custom "
                    + (onlySpeciesId != null ? "de esta especie " : "") + "en tu inventario."));
            }
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }

        payout = Math.round(payout * 100.0) / 100.0;
        p.getInventory().setStorageContents(contents);
        plugin.db().addDailyFishSellEarned(uid, today, payout);
        plugin.eco().deposit(p, payout);

        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.85f, 1.35f);
        String extra = skippedForCap > 0 ? " <#FACC15>(" + skippedForCap + " retenidos por tope diario)" : "";
        p.sendActionBar(TextUtil.mm("<#38BDF8>🐟 Vendiste ×" + soldCount + " pez(ces) por <#4ADE80>" + TextUtil.formatSoles(payout)
            + " <#94A3B8>(" + Math.round(earnedToday + payout) + "/" + Math.round(cap) + " S/)" + extra));
        return true;
    }
}
