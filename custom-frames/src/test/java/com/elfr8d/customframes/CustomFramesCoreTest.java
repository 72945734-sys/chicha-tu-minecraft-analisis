package com.elfr8d.customframes;

import com.elfr8d.customframes.db.FrameDatabase;
import com.elfr8d.customframes.media.MapColorQuantizer;
import com.elfr8d.customframes.media.MediaProcessor;
import com.elfr8d.customframes.media.SafeHttpFetcher;
import com.elfr8d.customframes.model.FrameRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomFramesCoreTest {

    @Test
    void blocksPrivateAndLoopbackIpsAntiSsrf() throws Exception {
        assertTrue(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("127.0.0.1")));
        assertTrue(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("10.0.0.1")));
        assertTrue(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("192.168.1.10")));
        assertTrue(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("172.16.5.2")));
        assertTrue(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("169.254.169.254")));
        assertTrue(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("::1")));
        assertFalse(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("8.8.8.8")));
        assertFalse(SafeHttpFetcher.isPrivateOrUnsafeAddress(InetAddress.getByName("1.1.1.1")));
    }

    @Test
    void rejectsNonHttpSchemesAndInvalidMagicBytes() {
        assertThrows(IOException.class, () -> SafeHttpFetcher.validateAndParseUri("file:///etc/passwd", true));
        assertThrows(IOException.class, () -> SafeHttpFetcher.sniffMagicBytes("<html>not an image</html>".getBytes()));
        assertThrows(IOException.class, () -> SafeHttpFetcher.sniffMagicBytes(new byte[]{1, 2, 3}));
    }

    @Test
    void quantizesSlicesAndCachesStaticPng(@TempDir Path tempDir) throws Exception {
        BufferedImage img = new BufferedImage(320, 200, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(240, 180, 40));
        g.fillRect(0, 0, 160, 200);
        g.setColor(new Color(56, 189, 248));
        g.fillRect(160, 0, 160, 200);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        byte[] pngBytes = baos.toByteArray();

        assertEquals(SafeHttpFetcher.DetectedMime.PNG, SafeHttpFetcher.sniffMagicBytes(pngBytes));

        MediaProcessor.ProcessedMedia processed = MediaProcessor.process(
            pngBytes, SafeHttpFetcher.DetectedMime.PNG, 2, 2, 4096, 15, 150, true);
        assertEquals(FrameRecord.MediaType.IMAGE, processed.type());
        assertEquals(1, processed.frames().length);
        assertEquals(4, processed.frames()[0].length);
        assertEquals(16384, processed.frames()[0][0].length);
        assertNotEquals(0, processed.frames()[0][0][0]);

        File cacheFile = tempDir.resolve("test.cfbin.gz").toFile();
        MediaProcessor.writeCache(cacheFile, processed.frames());
        byte[][][] loaded = MediaProcessor.readCache(cacheFile);
        assertEquals(1, loaded.length);
        assertEquals(4, loaded[0].length);
        assertArrayEquals(processed.frames()[0][0], loaded[0][0]);
        assertArrayEquals(processed.frames()[0][3], loaded[0][3]);
    }

    @Test
    void sqlitePersistenceRoundTrip(@TempDir Path tempDir) throws Exception {
        File dbFile = tempDir.resolve("customframes.db").toFile();
        UUID owner = UUID.randomUUID();
        UUID ent1 = UUID.randomUUID();
        UUID ent2 = UUID.randomUUID();

        FrameRecord rec = new FrameRecord(
            "abc123def456", owner, "elfr8d", "mi_banner", "world",
            10, 70, -5, "NORTH", 2, 1, FrameRecord.MediaType.GIF,
            "https://example.com/test.gif", 2400.0, 2,
            new int[]{100, 100}, new int[]{50, 51}, List.of(ent1, ent2), System.currentTimeMillis()
        );

        try (FrameDatabase db = new FrameDatabase(dbFile)) {
            db.save(rec);
            List<FrameRecord> owned = db.findByOwner(owner);
            assertEquals(1, owned.size());
            assertEquals("mi_banner", owned.get(0).name());
            assertEquals(FrameRecord.MediaType.GIF, owned.get(0).type());
            assertArrayEquals(new int[]{50, 51}, owned.get(0).mapIds());
            assertEquals(List.of(ent1, ent2), owned.get(0).entityUuids());

            assertTrue(db.deleteById(rec.id()));
            assertTrue(db.findByOwner(owner).isEmpty());
        }
    }

    @Test
    void quantizerMatchesDistinctColors() {
        byte red = MapColorQuantizer.matchRgb(250, 10, 10);
        byte blue = MapColorQuantizer.matchRgb(20, 40, 240);
        byte white = MapColorQuantizer.matchRgb(255, 255, 255);
        assertNotEquals(red, blue);
        assertNotEquals(blue, white);
        assertNotEquals(0, red);
    }
}
