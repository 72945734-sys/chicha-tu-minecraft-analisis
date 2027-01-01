package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Suite JUnit 5 pura (sin Bukkit runtime / sin RegistryAccess) para Genética Botánica (Bloque B1).
 */
class BotanyGeneticsTest {

    private static final class ScriptedRandom extends Random {
        private final Queue<Double> doubles = new ArrayDeque<>();
        private final Queue<Integer> ints = new ArrayDeque<>();
        private final Queue<Boolean> booleans = new ArrayDeque<>();

        ScriptedRandom withDoubles(double... vals) {
            for (double v : vals) doubles.add(v);
            return this;
        }

        ScriptedRandom withInts(int... vals) {
            for (int v : vals) ints.add(v);
            return this;
        }

        ScriptedRandom withBooleans(boolean... vals) {
            for (boolean v : vals) booleans.add(v);
            return this;
        }

        @Override
        public double nextDouble() {
            return doubles.isEmpty() ? 0.0 : doubles.poll();
        }

        @Override
        public int nextInt(int bound) {
            if (ints.isEmpty()) return 0;
            return Math.floorMod(ints.poll(), bound);
        }

        @Override
        public boolean nextBoolean() {
            return booleans.isEmpty() ? true : booleans.poll();
        }
    }

    @Test
    void catalogHasExact10PositivesAnd8NegativesWithCorrectTiers() {
        List<BotanyEffect> positives = BotanyEffect.positives();
        List<BotanyEffect> negatives = BotanyEffect.negatives();

        assertEquals(10, positives.size());
        assertEquals(8, negatives.size());
        assertEquals(18, BotanyEffect.values().length);

        assertEquals(Set.of(BotanyEffect.FISHER_LUCK, BotanyEffect.FLOATY, BotanyEffect.HOT_HANDS),
            Set.copyOf(BotanyEffect.byTier(true, BotanyTier.T1)));
        assertEquals(Set.of(BotanyEffect.XP_SURGE, BotanyEffect.MEGA_FORTUNE, BotanyEffect.MEGA_LOOTING, BotanyEffect.BLOOD_THIRST),
            Set.copyOf(BotanyEffect.byTier(true, BotanyTier.T2)));
        assertEquals(Set.of(BotanyEffect.MANA_OVERFLOW, BotanyEffect.CRIT_FURY, BotanyEffect.UNTOUCHABLE),
            Set.copyOf(BotanyEffect.byTier(true, BotanyTier.T3)));

        assertEquals(Set.of(BotanyEffect.CLASSIC_MUNCHIES, BotanyEffect.PARANOIA),
            Set.copyOf(BotanyEffect.byTier(false, BotanyTier.T1)));
        assertEquals(Set.of(BotanyEffect.EMPTY_STOMACH, BotanyEffect.LEAD_BODY, BotanyEffect.MANA_BLACKOUT),
            Set.copyOf(BotanyEffect.byTier(false, BotanyTier.T2)));
        assertEquals(Set.of(BotanyEffect.FAST_POISON, BotanyEffect.GLASS_BONES, BotanyEffect.ACUTE_SOROCHE),
            Set.copyOf(BotanyEffect.byTier(false, BotanyTier.T3)));

        for (BotanyEffect effect : BotanyEffect.values()) {
            assertEquals(3, effect.maxLevel());
        }
    }

    @Test
    void visualTiersAndPalettesEnforcePlatinumAndPremiumExclusivity() {
        assertEquals(8, BotanyColorPalette.STANDARD_COLORS.size());
        assertEquals(5, BotanyColorPalette.PREMIUM_RESERVED_COLORS.size());
        assertEquals(6, BotanyColorPalette.PURE_RELIC_RESERVED_COLORS.size());

        // Ningún color estándar debe estar en la paleta reservada y viceversa
        for (int std : BotanyColorPalette.STANDARD_COLORS) {
            assertFalse(BotanyColorPalette.isReservedColor(std));
        }
        assertFalse(BotanyColorPalette.isPremiumColor(BotanyColorPalette.PLATINUM_RGB));
        assertTrue(BotanyColorPalette.isReservedColor(BotanyColorPalette.PLATINUM_RGB));

        // Platino jamás sale al pedir color reservado para PREMIUM
        for (int i = 0; i < 50; i++) {
            int c = BotanyColorPalette.randomReservedColor(BotanyVisualTier.PREMIUM, new ScriptedRandom().withInts(i));
            assertNotEquals(BotanyColorPalette.PLATINUM_RGB, c);
            assertTrue(BotanyColorPalette.isPremiumColor(c));
        }
        // Platino sí puede salir para PURE_RELIC
        int plat = BotanyColorPalette.randomReservedColor(
            BotanyVisualTier.PURE_RELIC,
            new ScriptedRandom().withInts(BotanyColorPalette.PURE_RELIC_RESERVED_COLORS.indexOf(BotanyColorPalette.PLATINUM_RGB))
        );
        assertEquals(BotanyColorPalette.PLATINUM_RGB, plat);

        // Los 5 visual tiers
        BotanyGenome withered = new BotanyGenome(Map.of(), Map.of(BotanyEffect.PARANOIA, 1), 0, 1, BotanyColorPalette.WITHERED_RGB, null, "");
        assertEquals(BotanyVisualTier.WITHERED, BotanyGeneticsMath.computeVisualTier(withered));

        BotanyGenome common = new BotanyGenome(Map.of(BotanyEffect.FLOATY, 1), Map.of(BotanyEffect.PARANOIA, 1), 0, 1, BotanyColorPalette.MINT_GREEN, null, "");
        assertEquals(BotanyVisualTier.COMMON, BotanyGeneticsMath.computeVisualTier(common));

        BotanyGenome selecta = new BotanyGenome(Map.of(BotanyEffect.XP_SURGE, 2), Map.of(BotanyEffect.LEAD_BODY, 1), 0, 1, BotanyColorPalette.STEEL_BLUE, null, "");
        assertEquals(BotanyVisualTier.SELECTA, BotanyGeneticsMath.computeVisualTier(selecta));

        BotanyGenome selectaTooManyNegs = new BotanyGenome(Map.of(BotanyEffect.XP_SURGE, 2),
            Map.of(BotanyEffect.LEAD_BODY, 1, BotanyEffect.PARANOIA, 1), 0, 1, BotanyColorPalette.STEEL_BLUE, null, "");
        assertEquals(BotanyVisualTier.COMMON, BotanyGeneticsMath.computeVisualTier(selectaTooManyNegs));

        BotanyGenome premiumT3WithNeg = new BotanyGenome(Map.of(BotanyEffect.UNTOUCHABLE, 1), Map.of(BotanyEffect.FAST_POISON, 1), 0, 1, BotanyColorPalette.SOLAR_GOLD, null, "");
        assertEquals(BotanyVisualTier.PREMIUM, BotanyGeneticsMath.computeVisualTier(premiumT3WithNeg));

        BotanyGenome premiumTwoPosClean = new BotanyGenome(Map.of(BotanyEffect.FLOATY, 1, BotanyEffect.HOT_HANDS, 2), Map.of(), 0, 1, BotanyColorPalette.RUBY_RED, null, "");
        assertEquals(BotanyVisualTier.PREMIUM, BotanyGeneticsMath.computeVisualTier(premiumTwoPosClean));

        BotanyGenome relicT3Clean = new BotanyGenome(Map.of(BotanyEffect.CRIT_FURY, 2), Map.of(), 0, 1, BotanyColorPalette.PLATINUM_RGB, null, "");
        assertEquals(BotanyVisualTier.PURE_RELIC, BotanyGeneticsMath.computeVisualTier(relicT3Clean));

        BotanyGenome relicThreePosClean = new BotanyGenome(
            Map.of(BotanyEffect.FLOATY, 1, BotanyEffect.XP_SURGE, 1, BotanyEffect.BLOOD_THIRST, 1),
            Map.of(), 0, 2, BotanyColorPalette.PLATINUM_RGB, null, "");
        assertEquals(BotanyVisualTier.PURE_RELIC, BotanyGeneticsMath.computeVisualTier(relicThreePosClean));
    }

    @Test
    void wildSeedRollsRespectTierDistributionSameTierNegativeAndStandardPalette() {
        BotanyGenome t1Seed = BotanyGeneticsMath.rollWildSeed(0.10, 0.0, 0.0, 0.50, 0.0);
        assertEquals(1, t1Seed.positives().size());
        assertEquals(1, t1Seed.negatives().size());
        assertEquals(BotanyTier.T1, t1Seed.positives().keySet().iterator().next().tier());
        assertEquals(BotanyTier.T1, t1Seed.negatives().keySet().iterator().next().tier());
        assertEquals(1, t1Seed.positives().values().iterator().next());
        assertEquals(1, t1Seed.negatives().values().iterator().next());
        assertTrue(BotanyColorPalette.isStandardColor(t1Seed.tintRgb()));
        assertEquals(0, t1Seed.edits());
        assertEquals(1, t1Seed.generation());
        assertTrue(t1Seed.isWild());

        BotanyGenome t2Seed = BotanyGeneticsMath.rollWildSeed(0.75, 0.5, 0.5, 0.10, 0.5);
        assertEquals(BotanyTier.T2, t2Seed.positives().keySet().iterator().next().tier());
        assertEquals(BotanyTier.T2, t2Seed.negatives().keySet().iterator().next().tier());
        assertEquals(2, t2Seed.negatives().values().iterator().next());

        BotanyGenome t3Seed = BotanyGeneticsMath.rollWildSeed(0.98, 0.9, 0.9, 0.80, 0.9);
        assertEquals(BotanyTier.T3, t3Seed.positives().keySet().iterator().next().tier());
        assertEquals(BotanyTier.T3, t3Seed.negatives().keySet().iterator().next().tier());
        assertTrue(BotanyColorPalette.isStandardColor(t3Seed.tintRgb()));
    }

    @Test
    void surgeryRespectsMaxEditsTransitionsColorsAndDegradesToWithered() {
        UUID breeder = UUID.randomUUID();
        // Semilla T3 con 1 negativo -> visual PREMIUM con color estándar inicial simulado; al limpiar negativo asciende a PURE_RELIC
        BotanyGenome initial = new BotanyGenome(
            Map.of(BotanyEffect.UNTOUCHABLE, 1),
            Map.of(BotanyEffect.FAST_POISON, 1),
            0, 1, BotanyColorPalette.MINT_GREEN, breeder.toString(), "Elfr8d"
        );
        assertEquals(BotanyVisualTier.PREMIUM, initial.visualTier());

        // Cirugía 1: IRIDIUM elimina el negativo (roll 0.10 < 0.92) -> asciende a PURE_RELIC y toma color reservado (Platino via int index 5)
        BotanyGeneticsMath.SurgeryResult res1 = BotanyGeneticsMath.applySurgery(
            initial,
            BotanyCatalyst.Surgery.IRIDIUM,
            3,
            new ScriptedRandom().withDoubles(0.10).withInts(0, 5)
        );
        assertEquals(BotanyGeneticsMath.SurgeryOutcome.REMOVED_NEGATIVE, res1.outcome());
        assertEquals(1, res1.genome().edits());
        assertEquals(BotanyVisualTier.PURE_RELIC, res1.newTier());
        assertEquals(BotanyColorPalette.PLATINUM_RGB, res1.genome().tintRgb());

        // Cirugía 2: COBALT_TITANIUM potencia positivo (+1 -> Nv II, roll 0.20 < 0.55)
        BotanyGeneticsMath.SurgeryResult res2 = BotanyGeneticsMath.applySurgery(
            res1.genome(),
            BotanyCatalyst.Surgery.COBALT_TITANIUM,
            3,
            new ScriptedRandom().withDoubles(0.20).withInts(0)
        );
        assertEquals(BotanyGeneticsMath.SurgeryOutcome.BOOSTED_POSITIVE, res2.outcome());
        assertEquals(2, res2.genome().edits());
        assertEquals(2, res2.genome().positives().get(BotanyEffect.UNTOUCHABLE));
        assertEquals(BotanyColorPalette.PLATINUM_RGB, res2.genome().tintRgb());

        // Cirugía 3: NETHERITE falla y borra el único positivo (roll 0.90 >= 0.65) -> degrada a WITHERED
        BotanyGeneticsMath.SurgeryResult res3 = BotanyGeneticsMath.applySurgery(
            res2.genome(),
            BotanyCatalyst.Surgery.NETHERITE,
            3,
            new ScriptedRandom().withDoubles(0.90).withInts(0)
        );
        assertEquals(BotanyGeneticsMath.SurgeryOutcome.REMOVED_POSITIVE, res3.outcome());
        assertTrue(res3.degradedToWithered());
        assertEquals(BotanyVisualTier.WITHERED, res3.newTier());
        assertEquals(3, res3.genome().edits());
        assertEquals(BotanyColorPalette.WITHERED_RGB, res3.genome().tintRgb());

        // Tope de 3 cirugías bloqueado
        assertFalse(BotanyGeneticsMath.canApplySurgery(res3.genome(), 3));
        assertThrows(IllegalStateException.class, () ->
            BotanyGeneticsMath.applySurgery(res3.genome(), BotanyCatalyst.Surgery.DIAMOND, 3, new Random(1))
        );

        // Descenso de PREMIUM a COMMON por cirugía mutando/debilitando pierde aspecto Premium
        BotanyGenome twoPosClean = new BotanyGenome(
            Map.of(BotanyEffect.FLOATY, 1, BotanyEffect.HOT_HANDS, 1),
            Map.of(),
            0, 1, BotanyColorPalette.IMPERIAL_PURPLE, breeder.toString(), "Elfr8d"
        );
        assertEquals(BotanyVisualTier.PREMIUM, twoPosClean.visualTier());
        BotanyGeneticsMath.SurgeryResult downgraded = BotanyGeneticsMath.applySurgery(
            twoPosClean,
            BotanyCatalyst.Surgery.DIAMOND,
            3,
            new ScriptedRandom().withDoubles(0.70).withInts(0, 2) // 0.55..0.90 debilita positivo Nv.I -> lo borra -> COMMON
        );
        assertEquals(BotanyVisualTier.COMMON, downgraded.newTier());
        assertTrue(BotanyColorPalette.isStandardColor(downgraded.genome().tintRgb()));
        assertFalse(BotanyColorPalette.isReservedColor(downgraded.genome().tintRgb()));

        // Cirugía en cepa Solo-Bajón (WITHERED con >= 1 negativo) permitida para potenciar/mutar negativos
        BotanyGenome crashOnly = new BotanyGenome(
            Map.of(),
            Map.of(BotanyEffect.FAST_POISON, 1),
            0, 1, BotanyColorPalette.WITHERED_RGB, breeder.toString(), "Elfr8d"
        );
        assertTrue(BotanyGeneticsMath.canApplySurgery(crashOnly, 3));
        BotanyGeneticsMath.SurgeryResult boostedNeg = BotanyGeneticsMath.applySurgery(
            crashOnly,
            BotanyCatalyst.Surgery.COBALT_TITANIUM,
            3,
            new ScriptedRandom().withDoubles(0.20).withInts(0)
        );
        assertEquals(BotanyGeneticsMath.SurgeryOutcome.BOOSTED_NEGATIVE, boostedNeg.outcome());
        assertEquals(2, boostedNeg.genome().negatives().get(BotanyEffect.FAST_POISON));
        assertEquals(BotanyVisualTier.WITHERED, boostedNeg.newTier());

        // Protección: no borrar el último efecto negativo restante si ya no hay positivos
        BotanyGeneticsMath.SurgeryResult protectedNeg = BotanyGeneticsMath.applySurgery(
            crashOnly,
            BotanyCatalyst.Surgery.IRIDIUM,
            3,
            new ScriptedRandom().withDoubles(0.10).withInts(0)
        );
        assertEquals(BotanyGeneticsMath.SurgeryOutcome.NO_CHANGE, protectedNeg.outcome());
        assertEquals(1, protectedNeg.genome().negatives().size());
    }

    @Test
    void crossCoversAllFourOutcomesMutation5PercentAndPositiveCaps() {
        BotanyGenome a = new BotanyGenome(
            Map.of(BotanyEffect.XP_SURGE, 2, BotanyEffect.FLOATY, 1),
            Map.of(BotanyEffect.LEAD_BODY, 1),
            2, 2, BotanyColorPalette.STEEL_BLUE, null, ""
        );
        BotanyGenome b = new BotanyGenome(
            Map.of(BotanyEffect.MANA_OVERFLOW, 1, BotanyEffect.BLOOD_THIRST, 2),
            Map.of(BotanyEffect.FAST_POISON, 1, BotanyEffect.PARANOIA, 2),
            3, 4, BotanyColorPalette.SOLAR_GOLD, null, ""
        );

        // 1. PURE sin mutación: máx 2 positivos, 0 negativos, gen = max(2,4)+1 = 5, edits = 0
        BotanyGeneticsMath.CrossResult pure = BotanyGeneticsMath.crossGenomes(
            a, b, BotanyCatalyst.Cross.IRIDIUM, 0.0,
            new ScriptedRandom().withDoubles(0.10).withBooleans(true)
        );
        assertEquals(BotanyGeneticsMath.CrossOutcome.PURE, pure.outcome());
        assertEquals(2, pure.genome().positives().size());
        assertTrue(pure.genome().negatives().isEmpty());
        assertEquals(5, pure.genome().generation());
        assertEquals(0, pure.genome().edits());
        assertFalse(pure.wildMutationTriggered());

        // 2. PURE + IRIDIUM + Mutación silvestre (roll 0.01 < 0.05) permite llegar a 3 positivos!
        BotanyGeneticsMath.CrossResult pureWithMut = BotanyGeneticsMath.crossGenomes(
            a, b, BotanyCatalyst.Cross.IRIDIUM, 0.05,
            new ScriptedRandom().withDoubles(0.10, 0.01).withBooleans(true, true)
        );
        assertEquals(BotanyGeneticsMath.CrossOutcome.PURE, pureWithMut.outcome());
        assertTrue(pureWithMut.wildMutationTriggered());
        assertNotNull(pureWithMut.mutatedEffect());
        assertTrue(pureWithMut.mutatedEffect().isPositive());
        assertEquals(3, pureWithMut.genome().positives().size());
        assertEquals(BotanyVisualTier.PURE_RELIC, pureWithMut.visualTier());

        // 3. Con catalizador != IRIDIUM aunque dispare mutación no supera 2 positivos (añade negativo en su lugar)
        BotanyGeneticsMath.CrossResult nonIridiumMut = BotanyGeneticsMath.crossGenomes(
            a, b, BotanyCatalyst.Cross.OSMIUM, 0.05,
            new ScriptedRandom().withDoubles(0.10, 0.01).withBooleans(true, true)
        );
        assertEquals(2, nonIridiumMut.genome().positives().size());
        assertTrue(nonIridiumMut.wildMutationTriggered());
        assertTrue(nonIridiumMut.mutatedEffect().isNegative());

        // 4. HYBRID (NONE: pure=0.05, hybrid=0.45 -> roll 0.20)
        BotanyGeneticsMath.CrossResult hybrid = BotanyGeneticsMath.crossGenomes(
            a, b, BotanyCatalyst.Cross.NONE, 0.0,
            new ScriptedRandom().withDoubles(0.20).withBooleans(true, false, true, false, true, false, true)
        );
        assertEquals(BotanyGeneticsMath.CrossOutcome.HYBRID, hybrid.outcome());
        assertTrue(hybrid.genome().positives().size() >= 1 && hybrid.genome().positives().size() <= 2);
        assertTrue(hybrid.genome().negatives().size() <= 3);

        // 5. DOMINANT (NONE: 0.05 + 0.45 = 0.50, dom=0.25 -> roll 0.60, booleans true -> A)
        BotanyGeneticsMath.CrossResult dominant = BotanyGeneticsMath.crossGenomes(
            a, b, BotanyCatalyst.Cross.NONE, 0.0,
            new ScriptedRandom().withDoubles(0.60).withBooleans(true)
        );
        assertEquals(BotanyGeneticsMath.CrossOutcome.DOMINANT, dominant.outcome());
        assertEquals(a.positives(), dominant.genome().positives());
        assertEquals(a.negatives(), dominant.genome().negatives());

        // 6. CURSED (NONE: roll 0.90) -> 0 positivos, hasta 3 negativos, WITHERED
        BotanyGeneticsMath.CrossResult cursed = BotanyGeneticsMath.crossGenomes(
            a, b, BotanyCatalyst.Cross.NONE, 0.0,
            new ScriptedRandom().withDoubles(0.90)
        );
        assertEquals(BotanyGeneticsMath.CrossOutcome.CURSED, cursed.outcome());
        assertTrue(cursed.genome().positives().isEmpty());
        assertEquals(3, cursed.genome().negatives().size());
        assertEquals(BotanyVisualTier.WITHERED, cursed.visualTier());
    }

    @Test
    void genomeSerializationIsDeterministicAndPreservesAllFields() {
        UUID breeder = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        BotanyGenome genome = new BotanyGenome(
            Map.of(BotanyEffect.UNTOUCHABLE, 3, BotanyEffect.FISHER_LUCK, 1),
            Map.of(BotanyEffect.GLASS_BONES, 2),
            2,
            4,
            BotanyColorPalette.PLATINUM_RGB,
            breeder.toString(),
            "Don \"Chicha\" \\ Pepe"
        );

        String json1 = genome.serialize();
        String json2 = genome.serialize();
        assertEquals(json1, json2);

        BotanyGenome restored = BotanyGenome.deserialize(json1);
        assertEquals(genome, restored);
        assertEquals(breeder, restored.breederUuidAsUuid().orElseThrow());

        BotanyGenome wild = BotanyGeneticsMath.rollWildSeed(new Random(42));
        assertEquals(wild, BotanyGenome.deserialize(wild.serialize()));
        assertTrue(BotanyGenome.tryDeserialize("not-json").isEmpty());
    }

    @Test
    void loreReplacementIsIdempotentAndDistinguishesSeedVsBudOwnership() {
        UUID breeder = UUID.randomUUID();
        BotanyGenome signed = new BotanyGenome(
            Map.of(BotanyEffect.MEGA_FORTUNE, 2),
            Map.of(BotanyEffect.LEAD_BODY, 1),
            1, 3, BotanyColorPalette.STEEL_BLUE, breeder.toString(), "CultivadorPro"
        );

        List<String> existing = List.of("<!i><#64748B>Línea previa de CraftEngine");
        List<String> once = BotanyMetadata.replaceBotanyLoreLines(existing, signed, false);
        List<String> twice = BotanyMetadata.replaceBotanyLoreLines(once, signed, false);
        assertEquals(once, twice);
        assertTrue(once.get(0).contains("CraftEngine"));

        long headerCount = twice.stream().filter(l -> l.equals(BotanyMetadata.LORE_HEADER_MM)).count();
        assertEquals(1, headerCount);
        assertTrue(twice.stream().anyMatch(l -> l.contains("CultivadorPro") && l.contains("Propiedad exclusiva")));

        List<String> budLore = BotanyMetadata.buildLoreBlockMm(signed, true);
        assertTrue(budLore.stream().anyMatch(l -> l.contains("Cosechado por:") && l.contains("Libre para /mercado")));

        assertEquals("ctm:weed_positives", BotanyMetadata.KEY_WEED_POSITIVES.asString());
        assertEquals("ctm:weed_negatives", BotanyMetadata.KEY_WEED_NEGATIVES.asString());
        assertEquals("ctm:weed_edits", BotanyMetadata.KEY_WEED_EDITS.asString());
        assertEquals("ctm:weed_generation", BotanyMetadata.KEY_WEED_GENERATION.asString());
        assertEquals("ctm:weed_tint_rgb", BotanyMetadata.KEY_WEED_TINT_RGB.asString());
        assertEquals("ctm:weed_visual_tier", BotanyMetadata.KEY_WEED_VISUAL_TIER.asString());
        assertEquals("ctm:weed_breeder_uuid", BotanyMetadata.KEY_WEED_BREEDER_UUID.asString());
        assertEquals("ctm:weed_breeder_name", BotanyMetadata.KEY_WEED_BREEDER_NAME.asString());
    }

    @Test
    void farmerProgressionAndEconomyConfigDefaultsMatchFrozenSpec(@TempDir Path tmp) throws Exception {
        assertEquals(0, BotanyGeneticsMath.maxActiveCropsForFarmerLevel(0));
        for (int lvl = 1; lvl <= 9; lvl++) {
            assertEquals(lvl * 2, BotanyGeneticsMath.maxActiveCropsForFarmerLevel(lvl));
        }
        assertEquals(25, BotanyGeneticsMath.maxActiveCropsForFarmerLevel(10));
        assertEquals(25, BotanyGeneticsMath.maxActiveCropsForFarmerLevel(15));
        assertEquals(0, BotanyGeneticsMath.maxActiveCropsForFarmerLevel(-1));

        assertEquals(1000.0, BotanyGeneticsMath.applyLabDiscount(1000.0, 2), 1e-6);
        assertEquals(950.0, BotanyGeneticsMath.applyLabDiscount(1000.0, 3), 1e-6);

        assertEquals(20.0, BotanyGeneticsMath.computeGrowthMinutes(BotanyTier.T3, 1, 20, 20, 20), 1e-6);
        assertEquals(19.0, BotanyGeneticsMath.computeGrowthMinutes(BotanyTier.T3, 2, 20, 20, 20), 1e-6);
        assertEquals(18.0, BotanyGeneticsMath.computeGrowthMinutes(BotanyTier.T3, 4, 20, 20, 20), 1e-6);

        // Validar carga real desde plugin-core/src/main/resources/economy.yml
        Path sourceYml = Path.of("src/main/resources/economy.yml");
        assertTrue(Files.exists(sourceYml), "economy.yml resource must exist");
        File copied = tmp.resolve("economy.yml").toFile();
        Files.copy(sourceYml, copied.toPath());

        EconomyConfig eco = new EconomyConfig(copied, null, Logger.getLogger("test"));
        assertTrue(eco.botanyEnabled());
        assertEquals(14, eco.botanyTraderEmeraldCost());
        assertEquals(2, eco.botanyTraderMaxUses());
        assertEquals(1, eco.botanyTraderMinOffers());
        assertEquals(3, eco.botanyTraderMaxOffers());
        assertEquals(3, eco.botanyMaxSurgeriesPerSeed());
        assertEquals(0, eco.botanySlotsBase());
        assertEquals(2, eco.botanySlotsPerLevel());
        assertEquals(5, eco.botanyLevel10BonusSlots());
        assertEquals(25, eco.botanyMaxActiveCropsCap());
        assertEquals(5, eco.botanyWateringCanMaxCharges());
        assertEquals(240, eco.botanyToleranceSeconds());
        assertEquals(15, eco.botanyDryingSeconds());
        assertEquals(0.15, eco.botanyConsecutiveCrashPenaltyPerStack(), 1e-6);
        assertFalse(eco.botanyUntouchableAllowedInPvp());
        assertFalse(eco.botanyFastPoisonLethalWither());
        assertTrue(eco.botanyAcuteSorocheIgnoresCoca());
        assertEquals(0.05, eco.botanyWildMutationChance(), 1e-6);
        assertEquals(20, eco.botanyGrowthMinutesTier1());
        assertEquals(20, eco.botanyGrowthMinutesTier2());
        assertEquals(20, eco.botanyGrowthMinutesTier3());
        assertEquals(150.0, eco.botanySurgeryCost(BotanyCatalyst.Surgery.DIAMOND), 1e-6);
        assertEquals(2500.0, eco.botanySurgeryCost(BotanyCatalyst.Surgery.IRIDIUM), 1e-6);
        assertEquals(200.0, eco.botanyCrossCost(BotanyCatalyst.Cross.NONE), 1e-6);
        assertEquals(1500.0, eco.botanyCrossCost(BotanyCatalyst.Cross.OSMIUM), 1e-6);
        assertEquals(3000.0, eco.botanyCrossCost(BotanyCatalyst.Cross.IRIDIUM), 1e-6);
        assertEquals(10, eco.botanyEffectDurationSeconds(BotanyEffect.UNTOUCHABLE, 1));
        assertEquals(20, eco.botanyEffectDurationSeconds(BotanyEffect.UNTOUCHABLE, 3));
        assertEquals(63, eco.botanyEffectDurationSeconds(BotanyEffect.FISHER_LUCK, 1));
        assertEquals(88, eco.botanyEffectDurationSeconds(BotanyEffect.FISHER_LUCK, 3));
        assertEquals(20, eco.botanyEffectDurationSeconds(BotanyEffect.ACUTE_SOROCHE, 3));
    }
}
