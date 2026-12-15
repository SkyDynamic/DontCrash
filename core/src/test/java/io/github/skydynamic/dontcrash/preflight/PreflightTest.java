package io.github.skydynamic.dontcrash.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreflightTest {
    private static Path mod(Path dir, String file, String id, String version, String depends, String breaks)
            throws IOException {
        String metadata = "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"version\":\"" + version
                + "\",\"name\":\"" + id + "\",\"depends\":" + depends + ",\"breaks\":" + breaks + "}";
        Path jar = dir.resolve(file);
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
            zip.write(metadata.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    @Test
    void detectsDeclaredBreaksConflict(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "a.jar", "mod-a", "1.0.0", "{}", "{\"mod-b\":\">=1.0.0\"}");
        mod(mods, "b.jar", "mod-b", "1.2.0", "{}", "{}");

        List<ResolutionCheck.Conflict> conflicts = ResolutionCheck.check(ModScan.scan(mods));

        assertEquals(1, conflicts.size(), conflicts.toString());
        ResolutionCheck.Conflict conflict = conflicts.get(0);
        assertEquals(ResolutionCheck.Kind.BREAK, conflict.kind());
        assertTrue(conflict.hasChoice());
        assertEquals(List.of("mod-a", "mod-b"), conflict.choices());
    }

    @Test
    void noConflictWhenBreaksRangeDoesNotMatch(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "a.jar", "mod-a", "1.0.0", "{}", "{\"mod-b\":\"<1.0.0\"}");
        mod(mods, "b.jar", "mod-b", "1.2.0", "{}", "{}");

        assertTrue(ResolutionCheck.check(ModScan.scan(mods)).isEmpty());
    }

    @Test
    void detectsMissingDependencyAndBadVersion(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "a.jar", "mod-a", "1.0.0",
                "{\"mod-b\":\">=2.0.0\",\"mod-c\":\"*\",\"fabricloader\":\">=0.16.0\"}", "{}");
        mod(mods, "b.jar", "mod-b", "1.0.0", "{}", "{}");

        List<ResolutionCheck.Conflict> conflicts = ResolutionCheck.check(ModScan.scan(mods));

        assertEquals(2, conflicts.size(), conflicts.toString());
        assertTrue(conflicts.stream().anyMatch(c -> c.kind() == ResolutionCheck.Kind.DEPENDENCY_VERSION));
        assertTrue(conflicts.stream().anyMatch(c -> c.kind() == ResolutionCheck.Kind.MISSING_DEPENDENCY
                && c.otherId().equals("mod-c")));
        assertTrue(conflicts.stream().noneMatch(c -> c.otherId().equals("fabricloader")));
    }

    @Test
    void detectsDuplicateIds(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "one.jar", "dup", "1.0.0", "{}", "{}");
        mod(mods, "two.jar", "dup", "1.0.1", "{}", "{}");

        List<ResolutionCheck.Conflict> conflicts = ResolutionCheck.check(ModScan.scan(mods));

        assertEquals(1, conflicts.size());
        assertEquals(ResolutionCheck.Kind.DUPLICATE_ID, conflicts.get(0).kind());
    }

    @Test
    void jsonOutputListsConflicts(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "a.jar", "mod-a", "1.0.0", "{}", "{\"mod-b\":\"*\"}");
        mod(mods, "b.jar", "mod-b", "1.0.0", "{}", "{}");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Preflight.run(new String[] {"--mods", mods.toString(), "--json"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));

        assertEquals(1, code, "conflicts found must exit with 1");
        String json = out.toString(StandardCharsets.UTF_8);
        assertTrue(json.contains("\"kind\": \"break\""), json);
        assertTrue(json.contains("mod-a"), json);
    }

    @Test
    void cleanSetupExitsZero(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "a.jar", "mod-a", "1.0.0", "{}", "{}");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int code = Preflight.run(new String[] {"--mods", mods.toString()},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

        assertEquals(0, code);
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("no conflicts"));
    }

    @Test
    void applyDisablesTheOtherSideOfTheConflict(@TempDir Path dir) throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        mod(mods, "a.jar", "mod-a", "1.0.0", "{}", "{\"mod-b\":\"*\"}");
        mod(mods, "b.jar", "mod-b", "1.0.0", "{}", "{}");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int code = Preflight.run(new String[] {"--mods", mods.toString(), "--keep", "mod-a", "--apply"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

        assertEquals(2, code, "resolved conflicts exit with 2: " + out.toString(StandardCharsets.UTF_8));
        assertFalse(Files.exists(mods.resolve("b.jar")), "conflicting mod must be disabled");
        assertTrue(Files.exists(mods.resolve("a.jar")));
        assertTrue(Files.exists(mods.resolve("b.jar.disable")));
    }

    @Test
    void versionPredicatesCoverCommonFabricSyntax() {
        assertTrue(VersionPredicate.test("1.21.1", ">=1.20.1"));
        assertFalse(VersionPredicate.test("1.19.4", ">=1.20.1"));
        assertTrue(VersionPredicate.test("1.20.4", "1.20.x"));
        assertTrue(VersionPredicate.test("2.0.0", "^2.0.0"));
        assertFalse(VersionPredicate.test("3.0.0", "^2.0.0"));
        assertTrue(VersionPredicate.test("1.20.6", ">=1.20.1 <1.21"));
        assertFalse(VersionPredicate.test("1.21.1", ">=1.20.1 <1.21"));
        assertTrue(VersionPredicate.test("1.0.0", "1.0.0 || 2.0.0"));
        assertTrue(VersionPredicate.test("1.2.0", "~1.2"));
    }
}
