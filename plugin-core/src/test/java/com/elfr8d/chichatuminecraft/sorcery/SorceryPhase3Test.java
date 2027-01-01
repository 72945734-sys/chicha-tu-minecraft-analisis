package com.elfr8d.chichatuminecraft.sorcery;

import com.elfr8d.chichatuminecraft.db.DatabaseManager;
import com.elfr8d.chichatuminecraft.economy.MarketCatalogIndex;
import com.elfr8d.chichatuminecraft.economy.MarketManager;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneInstruction;
import com.elfr8d.chichatuminecraft.sorcery.core.RuneType;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCommissionGenerator;
import com.elfr8d.chichatuminecraft.sorcery.core.SorceryCompiler;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellMode;
import com.elfr8d.chichatuminecraft.sorcery.core.SpellProgram;
import com.elfr8d.chichatuminecraft.sorcery.db.SorceryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit 5 verification suite for Sorcery Phase 3:
 * - Deterministic daily Sorcery Commissions & compiled scroll matching
 * - SQLite idempotent claims in sorcery_commission_claims
 * - /mercado integration (internal magic_circle exclusion, rare hints, pristine Sorcery items)
 */
class SorceryPhase3Test {

    @Test
    void dailyCommissionsAreDeterministicAndMatchCompiledScrolls() {
        var dayA1 = SorceryCommissionGenerator.generateForDay("2026-12-28");
        var dayA2 = SorceryCommissionGenerator.generateForDay("2026-12-28");
        var dayB = SorceryCommissionGenerator.generateForDay("2026-12-29");

        assertEquals(4, dayA1.size());
        assertEquals(dayA1, dayA2);
        assertNotEquals(dayA1.get(0).id(), dayB.get(0).id());

        var scrollComm = dayA1.stream()
            .filter(c -> c.kind() == SorceryCommissionGenerator.CommissionKind.COMPILED_SCROLL)
            .findFirst().orElseThrow();
        assertNotNull(scrollComm.requiredScrollRune());
        assertTrue(scrollComm.minScrollRunes() >= 3);

        List<RuneInstruction> validTape = new ArrayList<>();
        validTape.add(RuneInstruction.defaultFor(RuneType.MIRAR, 1));
        validTape.add(RuneInstruction.defaultFor(scrollComm.requiredScrollRune(), 1));
        if (scrollComm.requiredScrollRune() == RuneType.SI) {
            validTape.add(RuneInstruction.defaultFor(RuneType.DANO_ARCANO, 1));
            validTape.add(RuneInstruction.defaultFor(RuneType.FIN, 1));
        }
        while (validTape.size() < scrollComm.minScrollRunes()) {
            validTape.add(RuneInstruction.defaultFor(RuneType.EFICIENCIA, 1));
        }
        var lim = SorceryCompiler.CompileLimits.unlimitedForDeserialization();
        SpellProgram validProg = SorceryCompiler.compile(validTape, SpellMode.RUN_ONCE, 0, null, lim).program();
        assertNotNull(validProg);
        assertTrue(SorceryCommissionGenerator.matchesCompiledScroll(scrollComm, validProg));

        // Too short scroll must NOT match
        SpellProgram shortProg = SorceryCompiler.compile(
            List.of(RuneInstruction.defaultFor(RuneType.DANO_ARCANO, 1)),
            SpellMode.RUN_ONCE, 0, null, lim
        ).program();
        assertFalse(SorceryCommissionGenerator.matchesCompiledScroll(scrollComm, shortProg));
    }

    @Test
    void commissionClaimsPersistIdempotentlyInSqlite(@TempDir Path tmp) throws Exception {
        DatabaseManager db = new DatabaseManager(tmp.resolve("ctm.db").toFile(), Logger.getLogger("SorceryP3Test"));
        db.init();
        try {
            SorceryRepository repo = new SorceryRepository(db, Logger.getLogger("SorceryP3Test"));
            UUID u = UUID.randomUUID();
            assertTrue(repo.getClaimedCommissionIds("2026-12-28", u).isEmpty());
            assertTrue(repo.tryRecordCommissionClaim("2026-12-28", u, "sorc_reagent_2026-12-28", 650.0, 28.0));
            assertFalse(repo.tryRecordCommissionClaim("2026-12-28", u, "sorc_reagent_2026-12-28", 650.0, 28.0));
            assertTrue(repo.getClaimedCommissionIds("2026-12-28", u).contains("sorc_reagent_2026-12-28"));
            assertTrue(repo.getClaimedCommissionIds("2026-12-29", u).isEmpty());
        } finally {
            db.close();
        }
    }

    @Test
    void marketHandlesSorceryInternalRareAndPristineRules() {
        assertTrue(MarketCatalogIndex.isInternalCtm("ctm:magic_circle_fire"));
        assertTrue(MarketCatalogIndex.isInternalCtm("ctm:magic_circle_umbra"));
        assertFalse(MarketCatalogIndex.isInternalCtm("ctm:spell_scroll"));
        assertFalse(MarketCatalogIndex.isInternalCtm("ctm:rune_dmg_fire"));

        assertTrue(MarketManager.isRareItem("ctm:algarrobo_wand"));
        assertTrue(MarketManager.isRareItem("ctm:grimoire_eclipse_iridium"));
        assertTrue(MarketManager.isRareItem("ctm:frame_amaru_staff"));
        assertTrue(MarketManager.isRareItem("ctm:osmium_rune_plate"));
        assertTrue(MarketManager.isRareItem("ctm:muki_scepter"));
        assertTrue(MarketManager.isRareItem("ctm:arcane_altar"));
        assertTrue(MarketManager.isRareItem("ctm:resonant_echo_core"));

        assertTrue(MarketManager.isPristineData("PAPER", "ctm:rune_dmg_fire", "ctm:rune_dmg_fire", false, true, 0, false));
        assertTrue(MarketManager.isPristineData("PAPER", "ctm:essence_fire", "ctm:essence_fire", false, true, 0, false));
        assertTrue(MarketManager.isPristineData("PAPER", "ctm:mana_seal", "ctm:mana_seal", false, true, 0, false));
        assertTrue(MarketManager.isPristineData("PAPER", "ctm:spell_scroll", "ctm:spell_scroll", false, true, 0, false));
        assertFalse(MarketManager.isPristineData("PAPER", "ctm:spell_scroll", "ctm:spell_scroll", true, true, 0, false));
        assertFalse(MarketManager.isPristineData("DIAMOND", null, "minecraft:diamond", false, true, 0, false));
    }
}
