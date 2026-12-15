package io.github.skydynamic.dontcrash.disable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModDisablerTest {
    @Test
    void appendsSuffixAndRemovesIt(@TempDir Path gameDir) throws Exception {
        Path mods = Files.createDirectories(gameDir.resolve("mods"));
        Path jar = mods.resolve("broken-1.0.jar");
        Files.writeString(jar, "jar bytes");

        ModDisabler disabler = new ModDisabler(gameDir);
        assertTrue(disabler.disable(jar));

        Path disabled = mods.resolve("broken-1.0.jar.disable");
        assertFalse(Files.exists(jar));
        assertTrue(Files.exists(disabled));
        assertEquals(List.of(disabled), disabler.disabled());

        assertTrue(disabler.enable(disabled));
        assertTrue(Files.exists(jar));
        assertFalse(Files.exists(disabled));
    }

    @Test
    void refusesMissingFileAndExistingTarget(@TempDir Path gameDir) throws Exception {
        Path mods = Files.createDirectories(gameDir.resolve("mods"));
        ModDisabler disabler = new ModDisabler(gameDir);
        assertFalse(disabler.disable(mods.resolve("missing.jar")));

        Path jar = mods.resolve("a.jar");
        Files.writeString(jar, "one");
        Files.writeString(mods.resolve("a.jar.disable"), "already there");
        assertFalse(disabler.disable(jar));
        assertTrue(Files.exists(jar));
        assertEquals("already there", Files.readString(mods.resolve("a.jar.disable")));
    }

    @Test
    void refusesJarOutsideModsDirectory(@TempDir Path gameDir) throws Exception {
        Path outside = gameDir.resolve("outside.jar");
        Files.writeString(outside, "x");
        ModDisabler disabler = new ModDisabler(gameDir);
        assertFalse(disabler.disable(outside));
        assertTrue(Files.exists(outside));
        assertTrue(Files.notExists(outside.resolveSibling("outside.jar.disable")));
    }

    @Test
    void migratesLegacyDisabledFolderIntoDisabledSuffix(@TempDir Path gameDir) throws Exception {
        Path mods = Files.createDirectories(gameDir.resolve("mods"));
        Path legacy = Files.createDirectories(mods.resolve(".dontcrash-disabled"));
        String originalName = "stale.jar";
        Files.writeString(legacy.resolve(originalName), "jar");
        Files.writeString(legacy.resolve("manifest.json"), "{}");

        ModDisabler disabler = new ModDisabler(gameDir);
        assertEquals(1, disabler.migrateLegacy());

        assertTrue(Files.exists(mods.resolve("stale.jar.disable")));
        assertFalse(Files.exists(legacy.resolve("stale.jar")));
        assertFalse(Files.exists(legacy.resolve("manifest.json")));
    }

    @Test
    void legacyMigrationKeepsTimestampedNameRestorable(@TempDir Path gameDir) throws Exception {
        Path mods = Files.createDirectories(gameDir.resolve("mods"));
        Path legacy = Files.createDirectories(mods.resolve(".dontcrash-disabled"));
        Files.writeString(legacy.resolve("1700000000000-old.jar"), "jar");

        ModDisabler disabler = new ModDisabler(gameDir);
        assertEquals(1, disabler.migrateLegacy());

        Path disabled = mods.resolve("old.jar.disable");
        assertTrue(Files.exists(disabled), "timestamp prefix is removed");
        assertTrue(disabler.enable(disabled));
        assertTrue(Files.exists(mods.resolve("old.jar")));
    }
}
