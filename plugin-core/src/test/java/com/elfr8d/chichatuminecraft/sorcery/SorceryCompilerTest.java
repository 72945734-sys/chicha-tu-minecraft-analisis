package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.sorcery.core.RuneCondition;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellAstNode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SorceryCompilerTest {

    @Test
    void compilesBasicAndAutoClosesImplicitBlocks() {
        List<RuneInstruction> tape = List.of(
            RuneInstruction.defaultFor(RuneType.MIRAR, 1),
            new RuneInstruction(RuneType.SI, 1, RuneCondition.EN_EL_AIRE.name(), ""),
            RuneInstruction.defaultFor(RuneType.DANO_RAYO, 2)
        );
        var res = SorceryCompiler.compile(tape, SpellMode.RUN_ONCE, 0, null,
            new SorceryCompiler.CompileLimits(6, 16, 0, false, false));
        assertTrue(res.ok(), () -> "Expected ok, got " + res.errorCode() + ": " + res.errorMessage());
        assertEquals(2, res.ast().size());
        assertInstanceOf(SpellAstNode.IfNode.class, res.ast().get(1));
        assertFalse(res.warnings().isEmpty(), "Expected auto-close warning");
        assertTrue(res.program().pseudocodeLines().stream().anyMatch(l -> l.contains("si (en_el_aire)")));

        // Round-trip serialization
        SpellProgram decoded = SpellProgram.deserialize(res.program().serialize(), null);
        assertNotNull(decoded);
        assertEquals(res.program().programHash(), decoded.programHash());
        assertEquals(res.program().instructions().size(), decoded.instructions().size());
    }

    @Test
    void handlesIfElseFinCorrectly() {
        List<RuneInstruction> tape = List.of(
            new RuneInstruction(RuneType.SI, 1, RuneCondition.DE_NOCHE.name(), ""),
            RuneInstruction.defaultFor(RuneType.DANO_FUEGO, 1),
            RuneInstruction.defaultFor(RuneType.SINO, 1),
            RuneInstruction.defaultFor(RuneType.APOYO, 1),
            RuneInstruction.defaultFor(RuneType.FIN, 1)
        );
        var res = SorceryCompiler.compile(tape, SpellMode.RUN_ONCE, 0, null,
            SorceryCompiler.CompileLimits.unlimitedForDeserialization());
        assertTrue(res.ok());
        assertTrue(res.warnings().isEmpty());
        SpellAstNode.IfNode iff = assertInstanceOf(SpellAstNode.IfNode.class, res.ast().get(0));
        assertEquals(1, iff.thenBranch().size());
        assertEquals(1, iff.elseBranch().size());
    }

    @Test
    void emitsAllExpectedCompilerErrors() {
        var lim = new SorceryCompiler.CompileLimits(6, 16, 0, false, false);

        assertEquals(SorceryCompiler.ERR_EMPTY_PROGRAM,
            SorceryCompiler.compile(List.of(), SpellMode.RUN_ONCE, 0, null, lim).errorCode());

        assertEquals(SorceryCompiler.ERR_SLOTS_EXCEEDED,
            SorceryCompiler.compile(List.of(
                RuneInstruction.defaultFor(RuneType.YO, 1),
                RuneInstruction.defaultFor(RuneType.YO, 1)
            ), SpellMode.RUN_ONCE, 0, null, new SorceryCompiler.CompileLimits(1, 16, 0, false, false)).errorCode());

        assertEquals(SorceryCompiler.ERR_UNEXPECTED_ELSE,
            SorceryCompiler.compile(List.of(RuneInstruction.defaultFor(RuneType.SINO, 1)),
                SpellMode.RUN_ONCE, 0, null, lim).errorCode());

        assertEquals(SorceryCompiler.ERR_UNEXPECTED_END,
            SorceryCompiler.compile(List.of(RuneInstruction.defaultFor(RuneType.FIN, 1)),
                SpellMode.RUN_ONCE, 0, null, lim).errorCode());

        assertEquals(SorceryCompiler.ERR_MISSING_PROJECTILE_FOR_ON_HIT,
            SorceryCompiler.compile(List.of(RuneInstruction.defaultFor(RuneType.AL_IMPACTAR, 1)),
                SpellMode.RUN_ONCE, 0, null, lim).errorCode());

        assertEquals(SorceryCompiler.ERR_MAX_DEPTH,
            SorceryCompiler.compile(List.of(
                RuneInstruction.defaultFor(RuneType.PROYECTIL, 1),
                RuneInstruction.defaultFor(RuneType.AL_IMPACTAR, 1),
                RuneInstruction.defaultFor(RuneType.PROYECTIL, 1),
                RuneInstruction.defaultFor(RuneType.AL_IMPACTAR, 1),
                RuneInstruction.defaultFor(RuneType.PROYECTIL, 1),
                RuneInstruction.defaultFor(RuneType.AL_IMPACTAR, 1)
            ), SpellMode.RUN_ONCE, 0, null, SorceryCompiler.CompileLimits.unlimitedForDeserialization()).errorCode());

        assertEquals(SorceryCompiler.ERR_REQUIRES_REGISTER,
            SorceryCompiler.compile(List.of(RuneInstruction.defaultFor(RuneType.GUARDAR_MEM, 1)),
                SpellMode.RUN_ONCE, 0, null, lim).errorCode());

        assertEquals(SorceryCompiler.ERR_LOOP_NOT_ALLOWED,
            SorceryCompiler.compile(List.of(RuneInstruction.defaultFor(RuneType.DANO_FUEGO, 1)),
                SpellMode.LOOP, 20, null, lim).errorCode());

        assertEquals(SorceryCompiler.ERR_IMBUE_TRIGGER_INVALID,
            SorceryCompiler.compile(List.of(RuneInstruction.defaultFor(RuneType.DANO_FUEGO, 1)),
                SpellMode.IMBUE_TRIGGER, 0, SpellMode.ImbueTrigger.ON_HIT, lim).errorCode());
    }
}
