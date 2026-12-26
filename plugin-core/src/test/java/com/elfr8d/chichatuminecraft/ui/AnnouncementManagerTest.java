package com.elfr8d.chichatuminecraft.ui;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AnnouncementManagerTest {

    private static final long MIN_MS = 60_000L;

    @Test
    void defaultMessagesIncludeServerMechanicsAndExploitBounty() {
        List<String> msgs = AnnouncementManager.DEFAULT_MESSAGES;
        assertTrue(msgs.size() >= 6);

        assertTrue(msgs.stream().anyMatch(m -> m.contains("La Rinconada") && m.contains("Gran Recompensa")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("/mercado") && m.toLowerCase().contains("privadas")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("/tienda") && m.contains("Construcción")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("/jobs") && m.contains("Clandestinos")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("/cel")));
        assertTrue(msgs.stream().anyMatch(m -> m.contains("Amuleto Apu Anti-Boss")));
        assertTrue(msgs.stream().anyMatch(m -> m.toLowerCase().contains("exploit") && m.contains("S/")));
    }

    @Test
    void rotationAdvancesSequentiallyAndWrapsCleanly() {
        assertEquals(-1, AnnouncementManager.nextRotationIndex(0, 0));
        assertEquals(1, AnnouncementManager.nextRotationIndex(0, 3));
        assertEquals(2, AnnouncementManager.nextRotationIndex(1, 3));
        assertEquals(0, AnnouncementManager.nextRotationIndex(2, 3));
        assertEquals(0, AnnouncementManager.nextRotationIndex(99, 3));

        long start = 1_000_000L;
        var coord = new AnnouncementManager.Coordinator(
            true, 30 * MIN_MS, 5 * MIN_MS, List.of("Tip A", "Tip B", "Tip C"), start
        );

        // Before 30m: no tip
        assertTrue(coord.pollRotatingTip(start + 29 * MIN_MS).isEmpty());
        // At 30m: Tip A
        assertEquals(Optional.of("Tip A"), coord.pollRotatingTip(start + 30 * MIN_MS));
        // At 60m: Tip B
        assertEquals(Optional.of("Tip B"), coord.pollRotatingTip(start + 60 * MIN_MS));
        // At 90m: Tip C
        assertEquals(Optional.of("Tip C"), coord.pollRotatingTip(start + 90 * MIN_MS));
        // At 120m: wraps back to Tip A
        assertEquals(Optional.of("Tip A"), coord.pollRotatingTip(start + 120 * MIN_MS));
    }

    @Test
    void antiOverlapBreathingWindowCoordinatesTipsTinkaAndRoulette() {
        long start = 10_000_000L;
        var coord = new AnnouncementManager.Coordinator(
            true, 30 * MIN_MS, 5 * MIN_MS, List.of("Tip 1", "Tip 2"), start
        );

        // Tinka broadcasts at minute 28 -> allowed
        var tinkaAt28 = coord.tryExternalBroadcast(
            AnnouncementManager.AnnouncementChannel.TINKA, "Tinka en 10 min", start + 28 * MIN_MS
        );
        assertTrue(tinkaAt28.allowed());
        assertEquals(0L, tinkaAt28.deferDelayMs());

        // Rotating tip due at minute 30 -> held back because only 2m elapsed since Tinka (needs 5m gap)
        assertTrue(coord.pollRotatingTip(start + 30 * MIN_MS).isEmpty());
        assertEquals(0, coord.nextIndex(), "Tip index must not be skipped when deferred by gap");

        // At minute 32 (4m after Tinka): still blocked
        assertTrue(coord.pollRotatingTip(start + 32 * MIN_MS).isEmpty());

        // At minute 33 (5m after Tinka): Tip 1 fires cleanly!
        assertEquals(Optional.of("Tip 1"), coord.pollRotatingTip(start + 33 * MIN_MS));
        assertEquals(1, coord.nextIndex());

        // Hourly Roulette tries to fire at minute 35 (only 2m after Tip 1) -> blocked with 3m defer delay
        var rouletteAt35 = coord.tryExternalBroadcast(
            AnnouncementManager.AnnouncementChannel.ROULETTE, "¡Gira la Ruleta!", start + 35 * MIN_MS
        );
        assertFalse(rouletteAt35.allowed());
        assertEquals(3 * MIN_MS, rouletteAt35.deferDelayMs());

        // Deferred Roulette retries at minute 38 (5m after Tip 1) -> allowed!
        var rouletteAt38 = coord.tryExternalBroadcast(
            AnnouncementManager.AnnouncementChannel.ROULETTE, "¡Gira la Ruleta!", start + 38 * MIN_MS
        );
        assertTrue(rouletteAt38.allowed());
        assertEquals(0L, rouletteAt38.deferDelayMs());

        // External alert (e.g. Rinconada warning) at minute 61 holds back Tip 2 (due at 63) until minute 66
        coord.recordExternalBroadcast(start + 61 * MIN_MS);
        assertTrue(coord.pollRotatingTip(start + 63 * MIN_MS).isEmpty());
        assertEquals(Optional.of("Tip 2"), coord.pollRotatingTip(start + 66 * MIN_MS));
    }
}
