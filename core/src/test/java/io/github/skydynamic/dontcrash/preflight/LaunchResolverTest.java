package io.github.skydynamic.dontcrash.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LaunchResolverTest {
    private static Path mod(Path dir, String file, String id, String depends, String breaks) throws IOException {
        String metadata = "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"version\":\"1.0.0\",\"name\":\"" + id
                + "\",\"depends\":" + depends + ",\"breaks\":" + breaks + "}";
        Path jar = dir.resolve(file);
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
            zip.write(metadata.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    @Test
    void missingDependencyDisablesDependentAndThenItsDependents(@TempDir Path dir) throws IOException {
        mod(dir, "a.jar", "a", "{\"missing\":\"*\"}", "{}");
        mod(dir, "b.jar", "b", "{\"a\":\"*\"}", "{}");
        mod(dir, "c.jar", "c", "{}", "{}");

        LaunchResolver.Plan plan = LaunchResolver.resolve(ModScan.scan(dir), (conflict, active) -> {
            throw new AssertionError("no break prompt expected");
        });

        assertFalse(plan.aborted(), plan.message());
        assertEquals(List.of("a", "b"), plan.disable().stream().map(LaunchResolver.Action::modId).toList());
        assertEquals(List.of("c"), plan.remaining().stream().map(ModScan.FoundMod::id).toList());
    }

    @Test
    void duplicateKeepsSortedFirstJar(@TempDir Path dir) throws IOException {
        Path second = mod(dir, "z.jar", "dup", "{}", "{}");
        Path first = mod(dir, "a.jar", "dup", "{}", "{}");

        LaunchResolver.Plan plan = LaunchResolver.resolve(ModScan.scan(dir), (conflict, active) -> null);

        assertFalse(plan.aborted(), plan.message());
        assertEquals(1, plan.disable().size());
        assertEquals(second, plan.disable().get(0).jar());
        assertTrue(Files.exists(first));
    }

    @Test
    void breakPromptChooseKeepAndResolveOtherGroups(@TempDir Path dir) throws IOException {
        mod(dir, "a.jar", "a", "{}", "{\"b\":\"*\",\"c\":\"*\"}");
        mod(dir, "b.jar", "b", "{}", "{}");
        mod(dir, "c.jar", "c", "{}", "{}");

        Deque<String> answers = new java.util.ArrayDeque<>(List.of("b", "c"));
        LaunchResolver.Plan plan = LaunchResolver.resolve(ModScan.scan(dir),
                (conflict, active) -> answers.removeFirst());

        assertFalse(plan.aborted(), plan.message());
        assertEquals(List.of("a"), plan.disable().stream().map(LaunchResolver.Action::modId).toList());
    }

    @Test
    void abortOnUnansweredBreakStopsBeforeAnyAction(@TempDir Path dir) throws IOException {
        mod(dir, "a.jar", "a", "{}", "{\"b\":\"*\"}");
        mod(dir, "b.jar", "b", "{}", "{}");
        mod(dir, "broken.jar", "dependent", "{\"missing\":\"*\"}", "{}");

        LaunchResolver.Plan plan = LaunchResolver.resolve(ModScan.scan(dir), (conflict, active) -> null);

        assertTrue(plan.aborted());
        assertTrue(plan.disable().isEmpty(), "aborting must not leave partial decisions");
        assertTrue(plan.message().contains("冲突"));
    }

    @Test
    void neverDisablesDontCrash(@TempDir Path dir) throws IOException {
        mod(dir, "dc.jar", "dontcrash", "{\"missing\":\"*\"}", "{}");
        mod(dir, "a.jar", "a", "{}", "{}");

        LaunchResolver.Plan plan = LaunchResolver.resolve(ModScan.scan(dir), (conflict, active) -> null);

        assertTrue(plan.aborted());
        assertTrue(plan.disable().isEmpty());
    }
}
