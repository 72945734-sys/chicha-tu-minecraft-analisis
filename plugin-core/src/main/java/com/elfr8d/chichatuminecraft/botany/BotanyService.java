package com.elfr8d.chichatuminecraft.botany;

import com.elfr8d.chichatuminecraft.ChichaTuMinecraftCore;
import com.elfr8d.chichatuminecraft.botany.BotanyGeneticsMath.CrossOutcome;
import com.elfr8d.chichatuminecraft.botany.BotanyGeneticsMath.CrossResult;
import com.elfr8d.chichatuminecraft.botany.BotanyGeneticsMath.SurgeryOutcome;
import com.elfr8d.chichatuminecraft.botany.BotanyGeneticsMath.SurgeryResult;
import com.elfr8d.chichatuminecraft.economy.EconomyConfig;
import com.elfr8d.chichatuminecraft.phone.PhoneLayoutSpec;
import com.elfr8d.chichatuminecraft.util.AuthBridge;
import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Servicio transaccional y helpers puros del Laboratorio Genético (Cirugía y Cruce).
 * Los métodos estáticos son 100% puros (sin Bukkit) para pruebas unitarias en JUnit 5.
 */
public final class BotanyService {

    public static final String FARMER_JOB_ID = "farmer";

    public enum LabDenyReason {
        NONE,
        DISABLED,
        UNAUTHENTICATED,
        FARMER_LEVEL_TOO_LOW,
        MISSING_SEED,
        INVALID_SEED,
        FOREIGN_SEED,
        WITHERED_SEED,
        MAX_EDITS_REACHED,
        MISSING_CATALYST,
        INVALID_CATALYST,
        INSUFFICIENT_CATALYST_AMOUNT,
        IDENTICAL_CROSS_SLOTS,
        INSUFFICIENT_SOLES
    }

    public record SurgeryPlan(
        boolean valid,
        LabDenyReason denyReason,
        String message,
        BotanyCatalyst.Surgery catalyst,
        double baseCostSoles,
        double finalCostSoles,
        int farmerLevel,
        int maxEdits,
        List<String> previewLines
    ) {}

    public record CrossPlan(
        boolean valid,
        LabDenyReason denyReason,
        String message,
        BotanyCatalyst.Cross catalyst,
        double baseCostSoles,
        double finalCostSoles,
        int farmerLevel,
        double wildMutationChance,
        List<String> previewLines
    ) {}

    public record OperationResult(
        boolean success,
        LabDenyReason denyReason,
        String message,
        BotanyGenome resultGenome,
        ItemStack resultItem,
        SurgeryOutcome surgeryOutcome,
        CrossOutcome crossOutcome,
        boolean wildMutation,
        BotanyVisualTier previousTier,
        BotanyVisualTier newTier,
        double chargedSoles
    ) {
        public static OperationResult failure(LabDenyReason reason, String message) {
            return new OperationResult(false, reason, message, null, null, null, null, false, null, null, 0.0);
        }
    }

    private final ChichaTuMinecraftCore plugin;

    public BotanyService(ChichaTuMinecraftCore plugin) {
        this.plugin = plugin;
    }

    // ==================== HELPERS PUROS (SIN BUKKIT) ====================

    public static boolean hasLabAccess(int farmerLevel, int minLevelForLab) {
        return farmerLevel >= Math.max(1, minLevelForLab);
    }

    public static boolean isOwnedByOrWild(BotanyGenome genome, UUID playerUuid) {
        if (genome == null) {
            return false;
        }
        return isOwnedByOrWild(genome.breederUuid(), playerUuid);
    }

    public static boolean isOwnedByOrWild(String breederUuid, UUID playerUuid) {
        if (breederUuid == null || breederUuid.isBlank()) {
            return true;
        }
        if (playerUuid == null) {
            return false;
        }
        return breederUuid.trim().equalsIgnoreCase(playerUuid.toString());
    }

    /**
     * Resuelve el ID canónico del catalizador a partir de {@code ItemUtil.getCustomId(item)} y
     * el nombre del Material vanilla. Previene que ítems custom con material DIAMOND/NETHERITE_INGOT
     * se hagan pasar por catalizadores vanilla.
     */
    public static String resolveCatalystItemId(String customId, String vanillaMaterialName) {
        if (customId != null && !customId.isBlank()) {
            return customId.trim().toLowerCase(Locale.ROOT);
        }
        if (vanillaMaterialName == null || vanillaMaterialName.isBlank()) {
            return null;
        }
        return switch (vanillaMaterialName.trim().toUpperCase(Locale.ROOT)) {
            case "DIAMOND" -> BotanyCatalyst.ITEM_DIAMOND;
            case "NETHERITE_INGOT" -> BotanyCatalyst.ITEM_NETHERITE_INGOT;
            default -> null;
        };
    }

    public static Optional<BotanyCatalyst.Surgery> resolveSurgeryCatalyst(String customId, String vanillaMaterialName) {
        String id = resolveCatalystItemId(customId, vanillaMaterialName);
        if (id == null) {
            return Optional.empty();
        }
        for (BotanyCatalyst.Surgery cat : BotanyCatalyst.Surgery.values()) {
            if (cat.acceptsItemId(id)) {
                return Optional.of(cat);
            }
        }
        return Optional.empty();
    }

    public static Optional<BotanyCatalyst.Cross> resolveCrossCatalyst(String customId, String vanillaMaterialName) {
        String id = resolveCatalystItemId(customId, vanillaMaterialName);
        if (id == null) {
            return Optional.empty();
        }
        for (BotanyCatalyst.Cross cat : BotanyCatalyst.Cross.values()) {
            if (cat != BotanyCatalyst.Cross.NONE && cat.acceptsItemId(id)) {
                return Optional.of(cat);
            }
        }
        return Optional.empty();
    }

    public static SurgeryPlan evaluateSurgeryPlan(
        boolean botanyEnabled,
        int farmerLevel,
        int minLevelForLab,
        BotanyGenome seed,
        UUID playerUuid,
        BotanyCatalyst.Surgery catalyst,
        int availableCatalystAmount,
        int maxEdits,
        double baseCostSoles,
        double playerBalance
    ) {
        if (!botanyEnabled) {
            return new SurgeryPlan(false, LabDenyReason.DISABLED,
                "El Laboratorio Genético está deshabilitado.", catalyst, 0.0, 0.0, farmerLevel, maxEdits,
                List.of("<#F87171>Sistema deshabilitado temporalmente."));
        }
        if (!hasLabAccess(farmerLevel, minLevelForLab)) {
            return new SurgeryPlan(false, LabDenyReason.FARMER_LEVEL_TOO_LOW,
                "Requiere el oficio Agricultor Nv." + Math.max(1, minLevelForLab) + ".",
                catalyst, 0.0, 0.0, farmerLevel, maxEdits,
                List.of("<#F87171>🔒 Requiere Agricultor Nv." + Math.max(1, minLevelForLab) + "."));
        }
        if (seed == null) {
            return new SurgeryPlan(false, LabDenyReason.MISSING_SEED,
                "Coloca una semilla en la bandeja izquierda.",
                catalyst, 0.0, 0.0, farmerLevel, maxEdits,
                List.of("<#94A3B8>1. Coloca tu semilla en la bandeja izquierda.", "<#94A3B8>2. Coloca un catalizador en el centro."));
        }
        if (!isOwnedByOrWild(seed, playerUuid)) {
            String owner = seed.breederName().isBlank() ? "otro cultivador" : seed.breederName();
            return new SurgeryPlan(false, LabDenyReason.FOREIGN_SEED,
                "Genética desconocida: solo su cultivador original (" + owner + ") puede manipular esta cepa.",
                catalyst, 0.0, 0.0, farmerLevel, maxEdits,
                List.of("<#F87171>✖ Cepa firmada por: <#FACC15>" + owner, "<#94A3B8>Solo el cultivador original puede operarla."));
        }
        if (seed.positives().isEmpty() && seed.negatives().isEmpty()) {
            return new SurgeryPlan(false, LabDenyReason.WITHERED_SEED,
                "No se puede operar una semilla sin efectos.",
                catalyst, 0.0, 0.0, farmerLevel, maxEdits,
                List.of("<#F87171>✖ Esta semilla no tiene efectos que editar."));
        }
        int effectiveMaxEdits = Math.max(1, maxEdits);
        if (seed.edits() >= effectiveMaxEdits) {
            return new SurgeryPlan(false, LabDenyReason.MAX_EDITS_REACHED,
                "Límite de estabilidad alcanzado (" + seed.edits() + "/" + effectiveMaxEdits + " cirugías).",
                catalyst, 0.0, 0.0, farmerLevel, effectiveMaxEdits,
                List.of("<#F87171>✖ Límite de cirugías: " + seed.edits() + "/" + effectiveMaxEdits, "<#94A3B8>Úsala en Cruce Genético para reiniciar a 0/3."));
        }
        if (catalyst == null) {
            return new SurgeryPlan(false, LabDenyReason.MISSING_CATALYST,
                "Coloca un catalizador válido en la bandeja central.",
                null, 0.0, 0.0, farmerLevel, effectiveMaxEdits,
                List.of(
                    "<#CBD5E1>Cirugías actuales: <#FACC15>" + seed.edits() + "/" + effectiveMaxEdits,
                    "<#94A3B8>Catalizadores: Diamante, Cobalto/Titanio,",
                    "<#94A3B8>Netherita, Tungsteno/Osmio o Iridio."
                ));
        }

        double finalCost = BotanyGeneticsMath.applyLabDiscount(baseCostSoles, farmerLevel);
        List<String> preview = buildSurgeryPreviewLines(seed, catalyst, availableCatalystAmount, farmerLevel, effectiveMaxEdits, baseCostSoles, finalCost, playerBalance);

        if (availableCatalystAmount < catalyst.itemAmount()) {
            return new SurgeryPlan(false, LabDenyReason.INSUFFICIENT_CATALYST_AMOUNT,
                "Requiere " + catalyst.itemAmount() + "x " + catalyst.displayName() + ".",
                catalyst, baseCostSoles, finalCost, farmerLevel, effectiveMaxEdits, preview);
        }
        if (playerBalance + 1e-9 < finalCost) {
            return new SurgeryPlan(false, LabDenyReason.INSUFFICIENT_SOLES,
                "Saldo insuficiente (requiere " + PhoneLayoutSpec.formatSolesPlain(finalCost) + ").",
                catalyst, baseCostSoles, finalCost, farmerLevel, effectiveMaxEdits, preview);
        }

        return new SurgeryPlan(true, LabDenyReason.NONE, "Lista para ejecutar Cirugía.",
            catalyst, baseCostSoles, finalCost, farmerLevel, effectiveMaxEdits, preview);
    }

    public static CrossPlan evaluateCrossPlan(
        boolean botanyEnabled,
        int farmerLevel,
        int minLevelForLab,
        BotanyGenome seedA,
        BotanyGenome seedB,
        UUID playerUuid,
        BotanyCatalyst.Cross catalyst,
        int availableCatalystAmount,
        double baseCostSoles,
        double wildMutationChance,
        double playerBalance
    ) {
        BotanyCatalyst.Cross effectiveCatalyst = catalyst != null ? catalyst : BotanyCatalyst.Cross.NONE;
        if (!botanyEnabled) {
            return new CrossPlan(false, LabDenyReason.DISABLED,
                "El Laboratorio Genético está deshabilitado.", effectiveCatalyst, 0.0, 0.0, farmerLevel, wildMutationChance,
                List.of("<#F87171>Sistema deshabilitado temporalmente."));
        }
        if (!hasLabAccess(farmerLevel, minLevelForLab)) {
            return new CrossPlan(false, LabDenyReason.FARMER_LEVEL_TOO_LOW,
                "Requiere el oficio Agricultor Nv." + Math.max(1, minLevelForLab) + ".",
                effectiveCatalyst, 0.0, 0.0, farmerLevel, wildMutationChance,
                List.of("<#F87171>🔒 Requiere Agricultor Nv." + Math.max(1, minLevelForLab) + "."));
        }
        if (seedA == null || seedB == null) {
            return new CrossPlan(false, LabDenyReason.MISSING_SEED,
                "Coloca Semilla A (izq.) y Semilla B (der.) para cruzar.",
                effectiveCatalyst, 0.0, 0.0, farmerLevel, wildMutationChance,
                List.of("<#94A3B8>1. Coloca Semilla A y Semilla B.", "<#94A3B8>2. Catalizador central opcional."));
        }
        if (!isOwnedByOrWild(seedA, playerUuid) || !isOwnedByOrWild(seedB, playerUuid)) {
            return new CrossPlan(false, LabDenyReason.FOREIGN_SEED,
                "Genética desconocida: ambas cepas deben ser tuyas o silvestres.",
                effectiveCatalyst, 0.0, 0.0, farmerLevel, wildMutationChance,
                List.of("<#F87171>✖ No puedes cruzar semillas firmadas por otro jugador."));
        }

        double finalCost = BotanyGeneticsMath.applyLabDiscount(baseCostSoles, farmerLevel);
        List<String> preview = buildCrossPreviewLines(
            seedA, seedB, effectiveCatalyst, availableCatalystAmount, farmerLevel, wildMutationChance, baseCostSoles, finalCost, playerBalance
        );

        if (availableCatalystAmount < effectiveCatalyst.itemAmount()) {
            return new CrossPlan(false, LabDenyReason.INSUFFICIENT_CATALYST_AMOUNT,
                "Este catalizador requiere " + effectiveCatalyst.itemAmount() + "x " + effectiveCatalyst.displayName() + ".",
                effectiveCatalyst, baseCostSoles, finalCost, farmerLevel, wildMutationChance, preview);
        }
        if (playerBalance + 1e-9 < finalCost) {
            return new CrossPlan(false, LabDenyReason.INSUFFICIENT_SOLES,
                "Saldo insuficiente (requiere " + PhoneLayoutSpec.formatSolesPlain(finalCost) + ").",
                effectiveCatalyst, baseCostSoles, finalCost, farmerLevel, wildMutationChance, preview);
        }

        return new CrossPlan(true, LabDenyReason.NONE, "Lista para Cruce Genético.",
            effectiveCatalyst, baseCostSoles, finalCost, farmerLevel, wildMutationChance, preview);
    }

    private static List<String> buildSurgeryPreviewLines(
        BotanyGenome seed,
        BotanyCatalyst.Surgery catalyst,
        int availableAmount,
        int farmerLevel,
        int maxEdits,
        double baseCost,
        double finalCost,
        double balance
    ) {
        List<String> lines = new ArrayList<>();
        lines.add("<#CBD5E1>Catalizador: <#FACC15>" + catalyst.displayName() + " (" + availableAmount + "/" + catalyst.itemAmount() + ")");
        lines.add("<#94A3B8>" + catalyst.summary());

        int negPct = (int) Math.round(catalyst.negativeChance() * 100.0);
        int posPct = (int) Math.round(catalyst.positiveChance() * 100.0);
        int specPct = (int) Math.round(catalyst.specialChance() * 100.0);

        if (seed.positives().isEmpty()) {
            if (catalyst == BotanyCatalyst.Surgery.COBALT_TITANIUM) {
                lines.add("<#C084FC>• Cepa Solo Bajón: <#F87171>Potenciar Negativo 90% <#64748B>| <#38BDF8>Mutar Negativo 10%");
            } else {
                String negVerb = catalyst == BotanyCatalyst.Surgery.DIAMOND ? "Debilitar/Quitar Negativo" : "Eliminar Negativo";
                lines.add("<#C084FC>• Cepa Solo Bajón: <#4ADE80>" + negVerb + " " + negPct + "%");
                if (specPct > 0) {
                    lines.add("<#94A3B8>• Sin cambios: " + specPct + "%");
                }
                if (seed.negatives().size() <= 1) {
                    lines.add("<#FB923C>⚠ Protección: no se eliminará el último efecto restante.");
                }
            }
        } else if (catalyst == BotanyCatalyst.Surgery.COBALT_TITANIUM) {
            lines.add("<#4ADE80>• Potenciar Positivo: " + posPct + "% <#64748B>| <#F87171>Negativo: " + negPct + "%");
            lines.add("<#38BDF8>• Mutar mismo Tier: " + specPct + "%");
        } else {
            String negVerb = catalyst == BotanyCatalyst.Surgery.DIAMOND ? "Debilitar/Quitar Negativo" : "Eliminar Negativo";
            String posVerb = catalyst == BotanyCatalyst.Surgery.DIAMOND ? "Debilitar/Quitar Positivo" : "Eliminar Positivo";
            lines.add("<#4ADE80>• " + negVerb + ": " + negPct + "%");
            lines.add("<#F87171>• " + posVerb + ": " + posPct + "%");
            if (specPct > 0) {
                lines.add("<#94A3B8>• Sin cambios: " + specPct + "%");
            }
        }

        if (seed.positives().size() == 1 && catalyst != BotanyCatalyst.Surgery.COBALT_TITANIUM) {
            lines.add("<#FB923C>⚠ Riesgo: perder el único positivo degrada a Marchita.");
        }
        lines.add("<#CBD5E1>Cirugías: <#FACC15>" + seed.edits() + "/" + maxEdits + " <#94A3B8>→ " + (seed.edits() + 1) + "/" + maxEdits);
        lines.add(formatCostLine(baseCost, finalCost, farmerLevel, balance));
        return List.copyOf(lines);
    }

    private static List<String> buildCrossPreviewLines(
        BotanyGenome seedA,
        BotanyGenome seedB,
        BotanyCatalyst.Cross catalyst,
        int availableAmount,
        int farmerLevel,
        double wildMutationChance,
        double baseCost,
        double finalCost,
        double balance
    ) {
        List<String> lines = new ArrayList<>();
        int nextGen = Math.max(seedA.generation(), seedB.generation()) + 1;
        String catText = catalyst == BotanyCatalyst.Cross.NONE
            ? "Sin catalizador"
            : catalyst.displayName() + " (" + availableAmount + "/" + catalyst.itemAmount() + ")";
        lines.add("<#CBD5E1>Catalizador: <#FACC15>" + catText);
        lines.add("<#4ADE80>• Pura: " + Math.round(catalyst.pureChance() * 100.0)
            + "% <#64748B>| <#38BDF8>Híbrida: " + Math.round(catalyst.hybridChance() * 100.0) + "%");
        lines.add("<#FACC15>• Dominante: " + Math.round(catalyst.dominantChance() * 100.0)
            + "% <#64748B>| <#F87171>Maldita: " + Math.round(catalyst.cursedChance() * 100.0) + "%");
        lines.add("<#C084FC>• Mutación Silvestre: +" + Math.round(wildMutationChance * 100.0) + "% sorpresa");
        lines.add("<#CBD5E1>Hija: <#F8FAFC>Gen " + nextGen + " <#94A3B8>· Cirugías: <#4ADE80>0/3");
        lines.add(formatCostLine(baseCost, finalCost, farmerLevel, balance));
        return List.copyOf(lines);
    }

    private static String formatCostLine(double baseCost, double finalCost, int farmerLevel, double balance) {
        String discountNote = BotanyGeneticsMath.labDiscountRateForFarmerLevel(farmerLevel) > 0.0
            ? " <#4ADE80>(-5% Nv." + farmerLevel + ")"
            : "";
        String color = (balance + 1e-9 >= finalCost) ? "<#FACC15>" : "<#F87171>";
        return "<#CBD5E1>Costo: " + color + PhoneLayoutSpec.formatSolesPlain(finalCost) + discountNote;
    }

    // ==================== EJECUCIÓN TRANSACCIONAL ====================

    public OperationResult executeSurgery(Player player, ItemStack seedItem, ItemStack catalystItem) {
        if (player == null || !AuthBridge.isAuthenticated(player)) {
            return OperationResult.failure(LabDenyReason.UNAUTHENTICATED, "Debes iniciar sesión antes de operar.");
        }
        if (seedItem == null || seedItem.getType().isAir()) {
            return OperationResult.failure(LabDenyReason.MISSING_SEED, "Coloca una semilla en la bandeja.");
        }
        if (!BotanyCropManager.isSeedItem(seedItem)) {
            return OperationResult.failure(LabDenyReason.INVALID_SEED, "El ítem izquierdo no es una Semilla Botánica.");
        }
        Optional<BotanyGenome> genomeOpt = BotanyMetadata.readGenome(seedItem);
        if (genomeOpt.isEmpty()) {
            return OperationResult.failure(LabDenyReason.INVALID_SEED, "La semilla no contiene genética legible.");
        }
        if (catalystItem == null || catalystItem.getType().isAir()) {
            return OperationResult.failure(LabDenyReason.MISSING_CATALYST, "Coloca un catalizador en la bandeja central.");
        }
        Optional<BotanyCatalyst.Surgery> catOpt = resolveSurgeryCatalyst(
            ItemUtil.getCustomId(catalystItem), catalystItem.getType().name()
        );
        if (catOpt.isEmpty()) {
            return OperationResult.failure(LabDenyReason.INVALID_CATALYST, "Ese ítem no es un catalizador válido de Cirugía.");
        }

        EconomyConfig eco = plugin.economyConfig();
        int farmerLevel = plugin.jobs().getJobLevel(player.getUniqueId(), FARMER_JOB_ID);
        BotanyCatalyst.Surgery catalyst = catOpt.get();
        double baseCost = eco != null ? eco.botanySurgeryCost(catalyst) : catalyst.defaultCostSoles();
        int maxEdits = eco != null ? eco.botanyMaxSurgeriesPerSeed() : BotanyGenome.MAX_EDITS;
        int minLabLevel = eco != null ? eco.botanyMinLevelForLab() : 1;
        boolean enabled = eco != null && eco.botanyEnabled();
        double balance = plugin.eco().getBalance(player);

        SurgeryPlan plan = evaluateSurgeryPlan(
            enabled, farmerLevel, minLabLevel, genomeOpt.get(), player.getUniqueId(),
            catalyst, catalystItem.getAmount(), maxEdits, baseCost, balance
        );
        if (!plan.valid()) {
            return OperationResult.failure(plan.denyReason(), plan.message());
        }

        // 1. Verificar cantidades exactas y cobrar Soles ANTES de generar resultado
        if (seedItem.getAmount() < 1 || catalystItem.getAmount() < catalyst.itemAmount()) {
            return OperationResult.failure(LabDenyReason.INSUFFICIENT_CATALYST_AMOUNT, "Faltan insumos en la bandeja.");
        }
        double cost = plan.finalCostSoles();
        if (cost > 0.0 && !plugin.eco().withdraw(player, cost)) {
            return OperationResult.failure(LabDenyReason.INSUFFICIENT_SOLES,
                "No tienes suficientes Soles (" + PhoneLayoutSpec.formatSolesPlain(cost) + ").");
        }

        // 2. Consumir insumos ANTES de generar resultado
        seedItem.setAmount(seedItem.getAmount() - 1);
        catalystItem.setAmount(catalystItem.getAmount() - catalyst.itemAmount());

        // 3. Ejecutar cirugía, firmar al cultivador y entregar semilla resultante
        SurgeryResult sr = BotanyGeneticsMath.applySurgery(
            genomeOpt.get(), catalyst, maxEdits, ThreadLocalRandom.current()
        );
        BotanyGenome signed = sr.genome().withBreeder(player.getUniqueId(), player.getName());
        ItemStack resultItem = BotanyCropManager.buildSeedItem(signed);
        ItemUtil.giveOrDrop(player, resultItem);

        String summary = formatSurgeryOutcomeMessage(sr, cost);
        return new OperationResult(
            true, LabDenyReason.NONE, summary, signed, resultItem,
            sr.outcome(), null, false, sr.previousTier(), sr.newTier(), cost
        );
    }

    public OperationResult executeCross(Player player, ItemStack seedItemA, ItemStack seedItemB, ItemStack catalystItem) {
        if (player == null || !AuthBridge.isAuthenticated(player)) {
            return OperationResult.failure(LabDenyReason.UNAUTHENTICATED, "Debes iniciar sesión antes de cruzar.");
        }
        if (seedItemA == null || seedItemA.getType().isAir() || seedItemB == null || seedItemB.getType().isAir()) {
            return OperationResult.failure(LabDenyReason.MISSING_SEED, "Necesitas colocar ambas semillas (A y B).");
        }
        if (!BotanyCropManager.isSeedItem(seedItemA) || !BotanyCropManager.isSeedItem(seedItemB)) {
            return OperationResult.failure(LabDenyReason.INVALID_SEED, "Solo puedes colocar Semillas Botánicas en las bandejas A y B.");
        }
        Optional<BotanyGenome> genA = BotanyMetadata.readGenome(seedItemA);
        Optional<BotanyGenome> genB = BotanyMetadata.readGenome(seedItemB);
        if (genA.isEmpty() || genB.isEmpty()) {
            return OperationResult.failure(LabDenyReason.INVALID_SEED, "Una de las semillas no tiene genética válida.");
        }

        BotanyCatalyst.Cross catalyst = BotanyCatalyst.Cross.NONE;
        int availableCat = 0;
        if (catalystItem != null && !catalystItem.getType().isAir()) {
            Optional<BotanyCatalyst.Cross> catOpt = resolveCrossCatalyst(
                ItemUtil.getCustomId(catalystItem), catalystItem.getType().name()
            );
            if (catOpt.isEmpty()) {
                return OperationResult.failure(LabDenyReason.INVALID_CATALYST, "Ese ítem no es un catalizador válido de Cruce.");
            }
            catalyst = catOpt.get();
            availableCat = catalystItem.getAmount();
        }

        EconomyConfig eco = plugin.economyConfig();
        int farmerLevel = plugin.jobs().getJobLevel(player.getUniqueId(), FARMER_JOB_ID);
        double baseCost = eco != null ? eco.botanyCrossCost(catalyst) : catalyst.defaultCostSoles();
        double mutChance = eco != null ? eco.botanyWildMutationChance() : BotanyGeneticsMath.DEFAULT_WILD_MUTATION_CHANCE;
        int minLabLevel = eco != null ? eco.botanyMinLevelForLab() : 1;
        boolean enabled = eco != null && eco.botanyEnabled();
        double balance = plugin.eco().getBalance(player);

        CrossPlan plan = evaluateCrossPlan(
            enabled, farmerLevel, minLabLevel, genA.get(), genB.get(), player.getUniqueId(),
            catalyst, availableCat, baseCost, mutChance, balance
        );
        if (!plan.valid()) {
            return OperationResult.failure(plan.denyReason(), plan.message());
        }

        if (seedItemA.getAmount() < 1 || seedItemB.getAmount() < 1
            || (catalyst.itemAmount() > 0 && (catalystItem == null || catalystItem.getAmount() < catalyst.itemAmount()))) {
            return OperationResult.failure(LabDenyReason.INSUFFICIENT_CATALYST_AMOUNT, "Faltan insumos en la bandeja.");
        }

        double cost = plan.finalCostSoles();
        if (cost > 0.0 && !plugin.eco().withdraw(player, cost)) {
            return OperationResult.failure(LabDenyReason.INSUFFICIENT_SOLES,
                "No tienes suficientes Soles (" + PhoneLayoutSpec.formatSolesPlain(cost) + ").");
        }

        // Consumir insumos ANTES de generar semilla C
        seedItemA.setAmount(seedItemA.getAmount() - 1);
        seedItemB.setAmount(seedItemB.getAmount() - 1);
        if (catalyst.itemAmount() > 0 && catalystItem != null) {
            catalystItem.setAmount(catalystItem.getAmount() - catalyst.itemAmount());
        }

        CrossResult cr = BotanyGeneticsMath.crossGenomes(
            genA.get(), genB.get(), catalyst, mutChance, ThreadLocalRandom.current()
        );
        BotanyGenome signed = cr.genome().withBreeder(player.getUniqueId(), player.getName());
        ItemStack resultItem = BotanyCropManager.buildSeedItem(signed);
        ItemUtil.giveOrDrop(player, resultItem);

        String summary = formatCrossOutcomeMessage(cr, cost);
        return new OperationResult(
            true, LabDenyReason.NONE, summary, signed, resultItem,
            null, cr.outcome(), cr.wildMutationTriggered(), null, cr.visualTier(), cost
        );
    }

    private static String formatSurgeryOutcomeMessage(SurgeryResult sr, double cost) {
        String costTxt = PhoneLayoutSpec.formatSolesPlain(cost);
        if (sr.degradedToWithered()) {
            return "<#F87171>🍂 ¡La cirugía eliminó el último positivo! La semilla se degradó a Marchita (-" + costTxt + ").";
        }
        String effName = sr.affectedEffect() != null ? sr.affectedEffect().displayName() : "sin cambios";
        return switch (sr.outcome()) {
            case REMOVED_NEGATIVE -> "<#4ADE80>✔ ¡Cirugía exitosa! Se eliminó el bajón <#FACC15>" + effName + " <#4ADE80>(-" + costTxt + ").";
            case WEAKENED_NEGATIVE -> "<#4ADE80>✔ Bajón <#FACC15>" + effName + " <#4ADE80>debilitado (-" + costTxt + ").";
            case BOOSTED_POSITIVE -> "<#4ADE80>✦ ¡Potenciación exitosa! <#FACC15>" + effName + " <#4ADE80>subió de nivel (-" + costTxt + ").";
            case MUTATED_SAME_TIER -> "<#38BDF8>🧬 Mutación genética en <#FACC15>" + effName + " <#38BDF8>(-" + costTxt + ").";
            case WEAKENED_POSITIVE -> "<#FB923C>⚠ El catalizador debilitó el positivo <#FACC15>" + effName + " <#FB923C>(-" + costTxt + ").";
            case REMOVED_POSITIVE -> "<#F87171>⚠ El catalizador borró el positivo <#FACC15>" + effName + " <#F87171>(-" + costTxt + ").";
            case BOOSTED_NEGATIVE -> "<#F87171>⚠ El catalizador empeoró el bajón <#FACC15>" + effName + " <#F87171>(-" + costTxt + ").";
            case NO_CHANGE -> "<#94A3B8>● La cepa resistió la cirugía sin cambios (-" + costTxt + ").";
        };
    }

    private static String formatCrossOutcomeMessage(CrossResult cr, double cost) {
        String costTxt = PhoneLayoutSpec.formatSolesPlain(cost);
        String mutTxt = cr.wildMutationTriggered() && cr.mutatedEffect() != null
            ? " <#C084FC>+ Mutación (" + cr.mutatedEffect().displayName() + ")"
            : "";
        return switch (cr.outcome()) {
            case PURE -> "<#FACC15>★ ¡CRUCE PURO! <#4ADE80>Cepa " + cr.visualTier().displayName() + mutTxt + " <#94A3B8>(-" + costTxt + ").";
            case HYBRID -> "<#38BDF8>🧬 Cruce Híbrido: <#F8FAFC>" + cr.visualTier().displayName() + mutTxt + " <#94A3B8>(-" + costTxt + ").";
            case DOMINANT -> "<#4ADE80>🌿 Cruce Dominante: <#F8FAFC>" + cr.visualTier().displayName() + mutTxt + " <#94A3B8>(-" + costTxt + ").";
            case CURSED -> "<#F87171>💀 Cruce Maldito: solo efectos negativos" + mutTxt + " <#94A3B8>(-" + costTxt + ").";
        };
    }
}
