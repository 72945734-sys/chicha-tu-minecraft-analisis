package com.elfr8d.chichatuminecraft.world;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class NickWhitelistManagerTest {

    @Test
    void caseInsensitiveAddRemoveToggleAndYamlPersistence(@TempDir Path tmp) {
        File wlFile = tmp.resolve("whitelist.yml").toFile();
        NickWhitelistManager wl = new NickWhitelistManager(wlFile, Logger.getLogger("test"));

        assertTrue(wl.isEnabled());
        assertTrue(wl.add("ElFr8d"));
        assertFalse(wl.add("elfr8d")); // already present (case-insensitive)
        assertTrue(wl.isAllowed("ELFR8D"));
        assertTrue(wl.isAllowed("  ElFr8d  "));
        assertFalse(wl.isAllowed("Intruso"));

        assertTrue(wl.add("SaulAdmin"));
        assertEquals(List.of("elfr8d", "sauladmin"), wl.list());

        assertTrue(wl.remove("SAULADMIN"));
        assertFalse(wl.remove("SaulAdmin"));
        assertFalse(wl.isAllowed("sauladmin"));

        wl.setEnabled(false);
        assertFalse(wl.isEnabled());

        // Reload in a brand new instance from YAML on disk
        NickWhitelistManager reloaded = new NickWhitelistManager(wlFile, Logger.getLogger("test"));
        assertFalse(reloaded.isEnabled());
        assertTrue(reloaded.isAllowed("elfr8d"));
        assertFalse(reloaded.isAllowed("sauladmin"));
        assertEquals(List.of("elfr8d"), reloaded.list());
    }
}
