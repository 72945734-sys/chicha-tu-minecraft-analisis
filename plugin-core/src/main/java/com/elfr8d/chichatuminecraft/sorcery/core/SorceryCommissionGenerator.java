package com.elfr8d.chichatuminecraft.sorcery.core;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generador determinista de Encargos Diarios Arcanos (SPEC_SORCERY Fase 3).
 * Produce 4 encargos diarios por fecha America/Lima (Reactivo, Runa, Esencia/Sello, Pergamino Compilado).
 * Cero dependencias de Bukkit/Paper para pruebas unitarias puras.
 */
public final class SorceryCommissionGenerator {

    public static final ZoneId LIMA_ZONE = ZoneId.of("America/Lima");

    public enum CommissionKind {
        ITEM,
        RUNE,
        ESSENCE,
        MANA_SEAL,
        COMPILED_SCROLL
    }

    public record SorceryCommission(
        String id,
        String title,
        String description,
        CommissionKind kind,
        String targetId,
        int requiredTier,
        int requiredAmount,
        int minScrollRunes,
        RuneType requiredScrollRune,
        int minSorcererLevel,
        double rewardSoles,
        double rewardXp
    ) {}

    private record ReagentCandidate(String id, String name, int amount, double soles, double xp) {}

    private static final List<ReagentCandidate> REAGENT_POOL = List.of(
        new ReagentCandidate(SorceryRecipeCatalog.MANA_POTION_MINOR, "Poción de Maná Menor", 3, 650.0, 28.0),
        new ReagentCandidate(SorceryRecipeCatalog.ARCANE_INK, "Tinta Arcana", 4, 600.0, 26.0),
        new ReagentCandidate(SorceryRecipeCatalog.CHARGED_AMETHYST, "Amatista Cargada", 4, 700.0, 30.0),
        new ReagentCandidate(SorceryRecipeCatalog.GOLDEN_NETHER_WART, "Verruga del Nether Dorada", 3, 850.0, 34.0),
        new ReagentCandidate(SorceryRecipeCatalog.MEDITATION_INCENSE, "Incienso de Meditación", 2, 900.0, 36.0),
        new ReagentCandidate(SorceryRecipeCatalog.MANA_ELIXIR_REFINED, "Elixir de Maná Refinado", 2, 1100.0, 42.0)
    );

    private static final List<RuneType> RUNE_POOL = List.of(
        RuneType.MIRAR, RuneType.PROYECTIL, RuneType.DANO_FUEGO, RuneType.DANO_HIELO,
        RuneType.DANO_RAYO, RuneType.DANO_ARCANO, RuneType.EXPLOSION, RuneType.IMPULSAR,
        RuneType.APOYO, RuneType.SI, RuneType.REPETIR, RuneType.MULTICAST, RuneType.EFICIENCIA
    );

    private static final List<RuneType> SCROLL_REQUIRED_RUNES = List.of(
        RuneType.DANO_FUEGO, RuneType.DANO_HIELO, RuneType.DANO_RAYO,
        RuneType.APOYO, RuneType.PROYECTIL, RuneType.SI, RuneType.IMPULSAR
    );

    private SorceryCommissionGenerator() {}

    public static String todayDayKey() {
        return LocalDate.now(LIMA_ZONE).toString();
    }

    public static List<SorceryCommission> generateForDay(String dayKey) {
        String key = (dayKey == null || dayKey.isBlank()) ? todayDayKey() : dayKey.trim();
        long seed = stableSeed("sorcery-daily:" + key);
        Random rng = new Random(seed);

        List<SorceryCommission> out = new ArrayList<>(4);

        // 1. Encargo de Reactivos / Pociones (Nv.1+)
        ReagentCandidate rc = REAGENT_POOL.get(rng.nextInt(REAGENT_POOL.size()));
        out.add(new SorceryCommission(
            "sorc_reagent_" + key,
            "Suministro Arcano: " + rc.name(),
            "Entrega " + rc.amount() + "× " + rc.name() + " al Gremio Arcano.",
            CommissionKind.ITEM,
            rc.id(),
            0,
            rc.amount(),
            0,
            null,
            1,
            rc.soles(),
            rc.xp()
        ));

        // 2. Encargo de Runa T1 o T2 (Nv.2+)
        RuneType rt = RUNE_POOL.get(rng.nextInt(RUNE_POOL.size()));
        int runeTier = rng.nextBoolean() ? 1 : 2;
        int runeAmt = runeTier == 1 ? 2 : 1;
        out.add(new SorceryCommission(
            "sorc_rune_" + key,
            "Inscripción Rúnica: " + rt.displayName() + " T" + runeTier,
            "Entrega " + runeAmt + "× Runa " + rt.displayName() + " (Tier " + runeTier + ").",
            CommissionKind.RUNE,
            rt.craftEngineId(),
            runeTier,
            runeAmt,
            0,
            null,
            runeTier == 1 ? 1 : 3,
            runeTier == 1 ? 950.0 : 1650.0,
            runeTier == 1 ? 40.0 : 65.0
        ));

        // 3. Encargo de Esencia Elemental o Sello de Maná T1–T2 (Nv.3+)
        if (rng.nextInt(4) == 0) {
            int sealTier = rng.nextBoolean() ? 1 : 2;
            out.add(new SorceryCommission(
                "sorc_imbue_" + key,
                "Sello de Maná T" + sealTier,
                "Transmuta y entrega 1× Sello de Maná (Tier " + sealTier + ").",
                CommissionKind.MANA_SEAL,
                SorceryRecipeCatalog.MANA_SEAL,
                sealTier,
                1,
                0,
                null,
                sealTier == 1 ? 3 : 5,
                sealTier == 1 ? 1400.0 : 2400.0,
                sealTier == 1 ? 55.0 : 85.0
            ));
        } else {
            SorceryElement[] els = SorceryElement.values();
            SorceryElement el = els[rng.nextInt(els.length)];
            int essTier = rng.nextBoolean() ? 1 : 2;
            out.add(new SorceryCommission(
                "sorc_imbue_" + key,
                "Esencia de " + el.displayName() + " T" + essTier,
                "Destila y entrega 1× Esencia de " + el.displayName() + " (Tier " + essTier + ").",
                CommissionKind.ESSENCE,
                el.essenceItemId(),
                essTier,
                1,
                0,
                null,
                essTier == 1 ? 3 : 5,
                essTier == 1 ? 1300.0 : 2250.0,
                essTier == 1 ? 52.0 : 80.0
            ));
        }

        // 4. Encargo Maestro: Pergamino Compilado funcional (Nv.2+)
        RuneType reqRune = SCROLL_REQUIRED_RUNES.get(rng.nextInt(SCROLL_REQUIRED_RUNES.size()));
        int minRunes = 3 + rng.nextInt(3); // 3..5 runas
        out.add(new SorceryCommission(
            "sorc_scroll_" + key,
            "Grimorio de Prueba: " + reqRune.displayName(),
            "Compila y entrega 1× Pergamino Rúnico con ≥" + minRunes + " runas que use " + reqRune.displayName() + ".",
            CommissionKind.COMPILED_SCROLL,
            SorceryRecipeCatalog.SPELL_SCROLL,
            0,
            1,
            minRunes,
            reqRune,
            2,
            1500.0 + (minRunes * 250.0),
            60.0 + (minRunes * 10.0)
        ));

        return List.copyOf(out);
    }

    /** Verifica en lógica pura si un SpellProgram cumple los requisitos de un encargo COMPILED_SCROLL. */
    public static boolean matchesCompiledScroll(SorceryCommission c, SpellProgram program) {
        if (c == null || c.kind() != CommissionKind.COMPILED_SCROLL || program == null) return false;
        if (program.instructions().size() < c.minScrollRunes()) return false;
        if (c.requiredScrollRune() == null) return true;
        for (RuneInstruction r : program.instructions()) {
            if (r.type() == c.requiredScrollRune()) return true;
        }
        return false;
    }

    private static long stableSeed(String input) {
        long h = 1125899906842597L;
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            h = 31L * h + (b & 0xFF);
        }
        return h;
    }
}
