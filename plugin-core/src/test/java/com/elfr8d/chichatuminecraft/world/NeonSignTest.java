package com.elfr8d.chichatuminecraft.world;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NeonSignTest {

    @Test
    void parseSignLinesSplitsLimitsAndEscapesTags() {
        List<String> lines = NeonSignManager.parseSignLines("  Chicha | Tu <red>Minecraft</red> | Línea 3 | Ignorada  ");
        assertEquals(3, lines.size());
        assertEquals("Chicha", lines.get(0));
        assertTrue(lines.get(1).contains("\\<red>"), "MiniMessage tags must be escaped: " + lines.get(1));
        assertEquals("Línea 3", lines.get(2));

        List<String> clipped = NeonSignManager.parseSignLines("1234567890123456789012345678901234567890");
        assertEquals(1, clipped.size());
        assertEquals(NeonSignManager.MAX_CHARS_PER_LINE, clipped.get(0).length());

        assertTrue(NeonSignManager.parseSignLines("   ").isEmpty());
    }

    @Test
    void dyesMapToVibrantNeonHexAndOffsetsDifferByVariant() {
        assertEquals("#F472B6", NeonSignManager.resolveNeonHexForDye("PINK_DYE").orElseThrow());
        assertEquals("#22D3EE", NeonSignManager.resolveNeonHexForDye("CYAN_DYE").orElseThrow());
        assertEquals("#FACC15", NeonSignManager.resolveNeonHexForDye("YELLOW_DYE").orElseThrow());
        assertTrue(NeonSignManager.resolveNeonHexForDye("STICK").isEmpty());

        float[] wall = NeonSignManager.computeTextDisplayLocalOffset("wall");
        float[] ground = NeonSignManager.computeTextDisplayLocalOffset("ground");
        assertNotEquals(wall[2], ground[2]);

        String mm = NeonSignManager.formatNeonDisplayMm(List.of("TIENDA", "ABIERTA"), "#22D3EE", true);
        assertTrue(mm.contains("<#22D3EE><bold>TIENDA</bold>\n<#22D3EE><bold>ABIERTA</bold>"));
    }
}
