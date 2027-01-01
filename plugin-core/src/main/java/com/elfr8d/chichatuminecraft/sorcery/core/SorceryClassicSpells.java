package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.List;

/**
 * Hechizos clásicos equivalentes precargados al despertar o migrar {@code ctm:cobalt_staff}
 * y {@code ctm:amaru_staff} (SPEC_SORCERY §5.3). Cero dependencias de Bukkit/Paper.
 */
public final class SorceryClassicSpells {

    private SorceryClassicSpells() {}

    public static SpellProgram defaultForStaff(String staffId) {
        if ("ctm:cobalt_staff".equals(staffId)) {
            return cobaltMagneticPulse();
        }
        if ("ctm:amaru_staff".equals(staffId)) {
            return amaruWrathOfTwoWorlds();
        }
        return null;
    }

    public static SpellProgram cobaltMagneticPulse() {
        List<RuneInstruction> tape = List.of(
            new RuneInstruction(RuneType.MIRAR, 3, "14", ""),
            new RuneInstruction(RuneType.BUSCAR_ENTIDADES, 3, "5", "enemigos"),
            new RuneInstruction(RuneType.PARA_CADA, 3, "4", ""),
            RuneInstruction.defaultFor(RuneType.DANO_RAYO, 3),
            new RuneInstruction(RuneType.IMPULSAR, 3, "desde_pos", "0.9"),
            RuneInstruction.defaultFor(RuneType.FIN, 3)
        );
        return SorceryCompiler.compile(
            tape, SpellMode.RUN_ONCE, 0, null, SorceryCompiler.CompileLimits.unlimitedForDeserialization()
        ).program();
    }

    public static SpellProgram amaruWrathOfTwoWorlds() {
        List<RuneInstruction> tape = List.of(
            new RuneInstruction(RuneType.MIRAR, 5, "20", ""),
            new RuneInstruction(RuneType.SELLO_VISUAL, 5, "5", "2:suelo"),
            new RuneInstruction(RuneType.ESPERAR, 5, "1.0", ""),
            new RuneInstruction(RuneType.EXPLOSION, 5, "3.5", "fuego"),
            new RuneInstruction(RuneType.BUSCAR_ENTIDADES, 5, "5", "enemigos"),
            new RuneInstruction(RuneType.PARA_CADA, 5, "4", ""),
            RuneInstruction.defaultFor(RuneType.DANO_RAYO, 5),
            RuneInstruction.defaultFor(RuneType.FIN, 5)
        );
        return SorceryCompiler.compile(
            tape, SpellMode.RUN_ONCE, 0, null, SorceryCompiler.CompileLimits.unlimitedForDeserialization()
        ).program();
    }
}
