package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.sorcery.core.CirclePattern;
import com.elfr8d.chichatuminecraft.sorcery.core.MagicCircleSignatureExtractor;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MagicCircleSignatureExtractorTest {

    @Test
    void ordersLayersByRuneOrderAndAlternatesSpin() {
        var sig = MagicCircleSignatureExtractor.extract(List.of(
            RuneInstruction.defaultFor(RuneType.DANO_FUEGO, 1),
            RuneInstruction.defaultFor(RuneType.DANO_FUEGO, 1), // consecutive duplicate ignored
            RuneInstruction.defaultFor(RuneType.APOYO, 3)
        ));
        assertEquals(2, sig.layers().size());
        assertEquals(CirclePattern.FIRE, sig.layers().get(0).pattern());
        assertEquals(0xEF4444, sig.layers().get(0).rgb());
        assertTrue(sig.layers().get(0).angularSpeedRadPerTick() > 0);

        assertEquals(CirclePattern.LIFE, sig.layers().get(1).pattern());
        assertEquals(0x4ADE80, sig.layers().get(1).rgb());
        assertTrue(sig.layers().get(1).angularSpeedRadPerTick() < 0, "Middle layer must counter-rotate");
        assertEquals(1.20, sig.tierScale(), 1e-6);
    }

    @Test
    void buildsThreeLayersForConditionFireLife() {
        var sig = MagicCircleSignatureExtractor.extract(List.of(
            RuneInstruction.defaultFor(RuneType.SI, 1),
            RuneInstruction.defaultFor(RuneType.DANO_FUEGO, 1),
            RuneInstruction.defaultFor(RuneType.APOYO, 5),
            RuneInstruction.defaultFor(RuneType.DANO_RAYO, 5),
            RuneInstruction.defaultFor(RuneType.FIN, 5)
        ));
        assertEquals(3, sig.layers().size());
        assertEquals(CirclePattern.CONDITION, sig.layers().get(0).pattern());
        assertEquals(CirclePattern.FIRE, sig.layers().get(1).pattern());
        assertEquals(CirclePattern.LIFE, sig.layers().get(2).pattern());
        assertEquals(1.70, sig.tierScale(), 1e-6);
        assertTrue(sig.layers().get(2).yOffset() > sig.layers().get(1).yOffset());
    }
}
