package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Compilador del Lenguaje Rúnico: cinta plana (0..23) -> AST con bloques implícitos cerrados en FIN o EOF.
 * Emite exactamente los códigos de error de SPEC_SORCERY §3.3 y genera pseudocódigo indentado.
 * Cero dependencias de Bukkit/Paper.
 */
public final class SorceryCompiler {

    public static final String ERR_EMPTY_PROGRAM = "ERR_EMPTY_PROGRAM";
    public static final String ERR_SLOTS_EXCEEDED = "ERR_SLOTS_EXCEEDED";
    public static final String ERR_UNEXPECTED_ELSE = "ERR_UNEXPECTED_ELSE";
    public static final String ERR_UNEXPECTED_END = "ERR_UNEXPECTED_END";
    public static final String ERR_MISSING_PROJECTILE_FOR_ON_HIT = "ERR_MISSING_PROJECTILE_FOR_ON_HIT";
    public static final String ERR_MAX_DEPTH = "ERR_MAX_DEPTH";
    public static final String ERR_REQUIRES_REGISTER = "ERR_REQUIRES_REGISTER";
    public static final String ERR_LOOP_NOT_ALLOWED = "ERR_LOOP_NOT_ALLOWED";
    public static final String ERR_IMBUE_TRIGGER_INVALID = "ERR_IMBUE_TRIGGER_INVALID";

    public record CompileLimits(
        int maxSlots,
        int maxOps,
        int maxRegisters,
        boolean allowLoop,
        boolean targetIsScroll,
        double staffPowerBonus,
        double staffCostReduction
    ) {
        public CompileLimits(int maxSlots, int maxOps, int maxRegisters, boolean allowLoop, boolean targetIsScroll) {
            this(maxSlots, maxOps, maxRegisters, allowLoop, targetIsScroll, 0.0, 0.0);
        }

        public static CompileLimits unlimitedForDeserialization() {
            return new CompileLimits(24, SorceryMath.ABSOLUTE_OPS_LIMIT, 3, true, true, 0.0, 0.0);
        }
    }

    public record CompileResult(
        boolean ok,
        SpellProgram program,
        List<SpellAstNode> ast,
        String errorCode,
        int errorSlot,
        String errorMessage,
        List<String> warnings
    ) {
        public CompileResult {
            ast = ast == null ? List.of() : List.copyOf(ast);
            warnings = warnings == null ? List.of() : List.copyOf(warnings);
        }

        public static CompileResult fail(String code, int slot, String message) {
            return new CompileResult(false, null, List.of(), code, slot, message, List.of());
        }
    }

    private enum FrameKind { ROOT, IF_THEN, IF_ELSE, REPEAT, FOREACH, ON_HIT }

    private static final class Frame {
        final FrameKind kind;
        final int slotIndex;
        final RuneInstruction instruction;
        final RuneCondition condition;
        final int countOrMax;
        final List<SpellAstNode> listA = new ArrayList<>();
        final List<SpellAstNode> listB = new ArrayList<>();
        boolean inElse = false;

        Frame(FrameKind kind, int slotIndex, RuneInstruction instruction, RuneCondition condition, int countOrMax) {
            this.kind = kind;
            this.slotIndex = slotIndex;
            this.instruction = instruction;
            this.condition = condition;
            this.countOrMax = countOrMax;
        }

        List<SpellAstNode> activeList() {
            return (kind == FrameKind.IF_THEN && inElse) ? listB : listA;
        }

        SpellAstNode toNode() {
            return switch (kind) {
                case IF_THEN -> new SpellAstNode.IfNode(slotIndex, instruction, condition, listA, listB);
                case REPEAT -> new SpellAstNode.RepeatNode(slotIndex, instruction, countOrMax, listA);
                case FOREACH -> new SpellAstNode.ForEachNode(slotIndex, instruction, countOrMax, listA);
                case ON_HIT -> new SpellAstNode.OnHitNode(slotIndex, instruction, listA);
                default -> throw new IllegalStateException("Unexpected frame: " + kind);
            };
        }
    }

    private SorceryCompiler() {}

    public static CompileResult compile(
        List<RuneInstruction> tape,
        SpellMode mode,
        int loopIntervalTicks,
        SpellMode.ImbueTrigger imbueTrigger,
        CompileLimits limits
    ) {
        SpellMode effMode = mode == null ? SpellMode.RUN_ONCE : mode;
        CompileLimits lim = limits == null ? CompileLimits.unlimitedForDeserialization() : limits;
        List<RuneInstruction> clean = new ArrayList<>();
        if (tape != null) {
            for (RuneInstruction r : tape) {
                if (r != null) clean.add(r);
            }
        }

        if (clean.isEmpty()) {
            return CompileResult.fail(ERR_EMPTY_PROGRAM, 0,
                "La cinta está vacía. Coloca al menos una runa (ej. Mirar + Daño Fuego).");
        }
        if (clean.size() > lim.maxSlots()) {
            return CompileResult.fail(ERR_SLOTS_EXCEEDED, lim.maxSlots(),
                "Excedes los " + lim.maxSlots() + " slots disponibles de tu báculo/nivel (slot #" + (lim.maxSlots() + 1) + ").");
        }
        if (effMode == SpellMode.LOOP && !lim.allowLoop()) {
            return CompileResult.fail(ERR_LOOP_NOT_ALLOWED, 0,
                "El Modo Bucle requiere Hechicero Nv.8 y un báculo compatible (ej. Muki/Amaru).");
        }
        if (effMode == SpellMode.IMBUE_TRIGGER) {
            if (!lim.targetIsScroll() || imbueTrigger == null) {
                return CompileResult.fail(ERR_IMBUE_TRIGGER_INVALID, 0,
                    "Los disparadores de imbuición solo pueden sellarse en Pergaminos (no en Modo Bucle).");
            }
        }

        Deque<Frame> stack = new ArrayDeque<>();
        stack.push(new Frame(FrameKind.ROOT, -1, null, null, 0));
        int onHitDepth = 0;
        boolean prevWasProjectile = false;

        for (int i = 0; i < clean.size(); i++) {
            RuneInstruction instr = clean.get(i);
            RuneType type = instr.type();

            // Validación de registros A/B/C
            String reqReg = requiredRegister(instr);
            if (reqReg != null) {
                int regIdx = switch (reqReg) {
                    case "A" -> 1;
                    case "B" -> 2;
                    case "C" -> 3;
                    default -> 0;
                };
                if (regIdx > lim.maxRegisters()) {
                    int reqLvl = regIdx == 1 ? 3 : (regIdx == 2 ? 5 : 8);
                    return CompileResult.fail(ERR_REQUIRES_REGISTER, i,
                        "Slot #" + (i + 1) + ": El registro " + reqReg + " requiere Hechicero Nv." + reqLvl + " y báculo compatible.");
                }
            }

            switch (type) {
                case SI -> {
                    RuneCondition cond = RuneCondition.fromName(instr.param1());
                    stack.push(new Frame(FrameKind.IF_THEN, i, instr, cond, 0));
                    prevWasProjectile = false;
                }
                case SINO -> {
                    Frame top = stack.peek();
                    if (top == null || top.kind != FrameKind.IF_THEN || top.inElse) {
                        return CompileResult.fail(ERR_UNEXPECTED_ELSE, i,
                            "Slot #" + (i + 1) + ": 'SINO' no tiene un 'SI' abierto antes.");
                    }
                    top.inElse = true;
                    prevWasProjectile = false;
                }
                case REPETIR -> {
                    int count = parseIntSafe(instr.param1(), 2, 1, 8);
                    stack.push(new Frame(FrameKind.REPEAT, i, instr, null, count));
                    prevWasProjectile = false;
                }
                case PARA_CADA -> {
                    int maxEnt = parseIntSafe(instr.param1(), 4, 1, SorceryMath.ABSOLUTE_MAX_TARGETS);
                    stack.push(new Frame(FrameKind.FOREACH, i, instr, null, maxEnt));
                    prevWasProjectile = false;
                }
                case AL_IMPACTAR -> {
                    if (!prevWasProjectile) {
                        return CompileResult.fail(ERR_MISSING_PROJECTILE_FOR_ON_HIT, i,
                            "Slot #" + (i + 1) + ": 'Al Impactar' debe ir justo después de 'Proyectil'.");
                    }
                    if (onHitDepth + 1 > SorceryMath.ABSOLUTE_MAX_DEPTH) {
                        return CompileResult.fail(ERR_MAX_DEPTH, i,
                            "Slot #" + (i + 1) + ": Profundidad máxima (" + SorceryMath.ABSOLUTE_MAX_DEPTH + ") de 'Al Impactar' superada.");
                    }
                    onHitDepth++;
                    stack.push(new Frame(FrameKind.ON_HIT, i, instr, null, 0));
                    prevWasProjectile = false;
                }
                case FIN -> {
                    if (stack.size() <= 1) {
                        return CompileResult.fail(ERR_UNEXPECTED_END, i,
                            "Slot #" + (i + 1) + ": 'FIN' sobra; no hay ningún bloque abierto que cerrar.");
                    }
                    Frame closed = stack.pop();
                    if (closed.kind == FrameKind.ON_HIT) {
                        onHitDepth = Math.max(0, onHitDepth - 1);
                    }
                    stack.peek().activeList().add(closed.toNode());
                    prevWasProjectile = false;
                }
                default -> {
                    stack.peek().activeList().add(new SpellAstNode.SimpleNode(i, instr));
                    prevWasProjectile = (type == RuneType.PROYECTIL);
                }
            }
        }

        List<String> warnings = new ArrayList<>();
        int autoClosed = 0;
        while (stack.size() > 1) {
            Frame closed = stack.pop();
            stack.peek().activeList().add(closed.toNode());
            autoClosed++;
        }
        if (autoClosed > 0) {
            warnings.add(autoClosed + " bloque(s) cerrado(s) automáticamente al final de la cinta.");
        }

        List<SpellAstNode> rootAst = stack.pop().listA;

        // Estimación de ops, maná, daño, multicast y tier máximo
        Estimate est = new Estimate(lim.staffPowerBonus(), lim.staffCostReduction());
        estimateNodes(rootAst, 1, est);

        int maxTier = 1;
        for (RuneInstruction r : clean) {
            if (r.tier() > maxTier) maxTier = r.tier();
        }
        int cappedOps = Math.min(Math.min(SorceryMath.ABSOLUTE_OPS_LIMIT, lim.maxOps()), est.ops);
        if (est.ops > Math.min(SorceryMath.ABSOLUTE_OPS_LIMIT, lim.maxOps())) {
            warnings.add("Estimación (" + est.ops + " ops) supera el tope (" + Math.min(SorceryMath.ABSOLUTE_OPS_LIMIT, lim.maxOps()) + "); se cortará en ejecución.");
        }

        boolean hasDirectDmg = false;
        boolean hasHarmful = false;
        boolean hasTeleport = false;
        for (RuneInstruction r : clean) {
            if (r.type().isDirectDamage()) hasDirectDmg = true;
            if (r.type().isHarmful()) hasHarmful = true;
            if (r.type() == RuneType.TELETRANSPORTAR) hasTeleport = true;
        }
        SorceryMath.SpellCooldownCategory cdCat = hasDirectDmg
            ? SorceryMath.SpellCooldownCategory.OFFENSIVE
            : (hasHarmful ? SorceryMath.SpellCooldownCategory.CONTROL : SorceryMath.SpellCooldownCategory.UTILITY);

        double estPve = Math.min(SorceryMath.MAX_PVE_DAMAGE_PER_CAST_PER_TARGET, Math.round(est.pveDamage * 10.0) / 10.0);
        double estPvp = SorceryMath.computeBalancedPvpDamage(estPve, 0.0, 5, 5, true, 0.0, 0.0, 0.0);
        long estCd = SorceryMath.computeCategoryCooldownMs(cappedOps, maxTier, est.extraMulticast, 0, cdCat, hasTeleport);
        double estMana = Math.round(est.mana * 10.0) / 10.0;

        int normLoopTicks = effMode == SpellMode.LOOP
            ? (loopIntervalTicks == 10 || loopIntervalTicks == 20 || loopIntervalTicks == 30 || loopIntervalTicks == 40 ? loopIntervalTicks : 20)
            : 0;

        List<String> pseudo = new ArrayList<>();
        renderPseudo(rootAst, 0, pseudo);

        MagicCircleSignatureExtractor.CircleSignature sig = MagicCircleSignatureExtractor.extract(clean);
        SpellProgram program = new SpellProgram(
            effMode,
            normLoopTicks,
            effMode == SpellMode.IMBUE_TRIGGER ? imbueTrigger : null,
            clean,
            estMana,
            est.ops,
            estPve,
            estPvp,
            estCd,
            maxTier,
            null,
            pseudo,
            sig
        );
        return new CompileResult(true, program, rootAst, null, -1, null, warnings);
    }

    private static String requiredRegister(RuneInstruction instr) {
        return switch (instr.type()) {
            case GUARDAR_MEM, CARGAR_MEM -> instr.param1();
            case APUNTAR_A -> "YO".equalsIgnoreCase(instr.param1()) ? null : instr.param1();
            default -> null;
        };
    }

    private static final class Estimate {
        final double staffPower;
        final double staffRed;
        int ops = 0;
        double mana = 0.0;
        double pveDamage = 0.0;
        int hitCount = 0;
        int extraMulticast = 0;
        double effBonus = 0.0;
        int effRemaining = 0;

        Estimate(double staffPower, double staffRed) {
            this.staffPower = staffPower;
            this.staffRed = staffRed;
        }
    }

    private static void estimateNodes(List<SpellAstNode> nodes, int mult, Estimate est) {
        int localMulticast = 1;
        for (SpellAstNode node : nodes) {
            RuneInstruction r = node.instruction();
            double red = est.staffRed + (est.effRemaining > 0 ? est.effBonus : 0.0);
            if (r.type() == RuneType.EFICIENCIA) {
                est.effBonus = parseDoubleSafe(r.param1(), 0.10, 0.05, 0.25);
                est.effRemaining = 2;
                continue;
            }
            if (r.type() == RuneType.MULTICAST) {
                int mc = parseIntSafe(r.param1(), 2, 2, 3);
                localMulticast = mc;
                est.extraMulticast += (mc - 1) * mult;
            }
            est.ops += r.type().ops() * mult;
            est.mana += SorceryMath.computeStepManaCost(r.type().baseMana(), r.tier(), red) * mult;
            if (est.effRemaining > 0) {
                est.effRemaining--;
            }

            if (r.type().basePveDamage() > 0.0) {
                int hits = mult * (r.type() == RuneType.EXPLOSION ? 1 : 1);
                for (int h = 0; h < hits; h++) {
                    est.pveDamage += SorceryMath.computePveDamage(
                        r.type().basePveDamage(), r.tier(), est.staffPower, 0.0, 0.0, est.hitCount++, 0.0
                    );
                }
            }

            switch (node) {
                case SpellAstNode.IfNode iff -> {
                    estimateNodes(iff.thenBranch(), mult, est);
                    if (!iff.elseBranch().isEmpty()) {
                        estimateNodes(iff.elseBranch(), mult, est);
                    }
                }
                case SpellAstNode.RepeatNode rep -> estimateNodes(rep.body(), Math.min(8, mult * rep.count()), est);
                case SpellAstNode.ForEachNode fe -> estimateNodes(fe.body(), Math.min(6, mult * Math.min(2, fe.maxEntities())), est);
                case SpellAstNode.OnHitNode oh -> estimateNodes(oh.body(), mult * localMulticast, est);
                case SpellAstNode.SimpleNode s -> {
                    if (s.instruction().type() != RuneType.MULTICAST) {
                        localMulticast = 1;
                    }
                }
            }
        }
    }

    private static void renderPseudo(List<SpellAstNode> nodes, int indent, List<String> out) {
        String pad = "  ".repeat(indent);
        for (SpellAstNode node : nodes) {
            RuneInstruction r = node.instruction();
            switch (node) {
                case SpellAstNode.SimpleNode s -> out.add(pad + s.instruction().formatShort());
                case SpellAstNode.IfNode iff -> {
                    out.add(pad + "si (" + iff.condition().name().toLowerCase(Locale.ROOT) + ") {");
                    renderPseudo(iff.thenBranch(), indent + 1, out);
                    if (!iff.elseBranch().isEmpty()) {
                        out.add(pad + "} sino {");
                        renderPseudo(iff.elseBranch(), indent + 1, out);
                    }
                    out.add(pad + "}");
                }
                case SpellAstNode.RepeatNode rep -> {
                    out.add(pad + "repetir " + rep.count() + " {");
                    renderPseudo(rep.body(), indent + 1, out);
                    out.add(pad + "}");
                }
                case SpellAstNode.ForEachNode fe -> {
                    out.add(pad + "para_cada (max " + fe.maxEntities() + ") {");
                    renderPseudo(fe.body(), indent + 1, out);
                    out.add(pad + "}");
                }
                case SpellAstNode.OnHitNode oh -> {
                    out.add(pad + "al_impactar {");
                    renderPseudo(oh.body(), indent + 1, out);
                    out.add(pad + "}");
                }
            }
            if (out.size() >= 18) {
                return;
            }
        }
    }

    public static int parseIntSafe(String raw, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(raw.trim())));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    public static double parseDoubleSafe(String raw, double fallback, double min, double max) {
        try {
            return Math.max(min, Math.min(max, Double.parseDouble(raw.trim())));
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
