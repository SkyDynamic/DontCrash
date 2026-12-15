package io.github.skydynamic.dontcrash.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DontCrashConfigTest {
    @Test
    void writesDefaultsWhenMissing(@TempDir Path gameDir) throws Exception {
        DontCrashConfig.Config config = DontCrashConfig.load(gameDir);

        assertEquals(DontCrashConfig.OnCrash.ASK, config.onCrash());
        Path file = DontCrashConfig.file(gameDir);
        assertTrue(Files.isRegularFile(file));
        assertTrue(Files.readString(file).contains("\"onCrash\": \"ask\""));
    }

    @Test
    void readsEachSupportedAction(@TempDir Path gameDir) throws Exception {
        Path file = DontCrashConfig.file(gameDir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"server\":{\"onCrash\":\"stop\"}}");
        assertEquals(DontCrashConfig.OnCrash.STOP, DontCrashConfig.load(gameDir).onCrash());

        Files.writeString(file, "{\"server\":{\"onCrash\":\"continue\"}}");
        assertEquals(DontCrashConfig.OnCrash.CONTINUE, DontCrashConfig.load(gameDir).onCrash());
    }

    @Test
    void keepsMalformedFileAndFallsBackToAsk(@TempDir Path gameDir) throws Exception {
        Path file = DontCrashConfig.file(gameDir);
        Files.createDirectories(file.getParent());
        String broken = "{not json";
        Files.writeString(file, broken);

        assertEquals(DontCrashConfig.OnCrash.ASK, DontCrashConfig.load(gameDir).onCrash());
        assertEquals(broken, Files.readString(file));
    }

    @Test
    void stateRoundTripsAndPreservesNoticeFlag(@TempDir Path gameDir) throws Exception {
        RuntimeState.Action action = new RuntimeState.Action("mod-a", "mod-a.jar.disable", "缺少前置", "disable");
        RuntimeState.save(gameDir, new RuntimeState.State(false, List.of(action)));

        RuntimeState.State loaded = RuntimeState.load(gameDir);
        assertEquals(1, loaded.startupActions().size());
        assertEquals("mod-a", loaded.startupActions().get(0).modId());

        RuntimeState.markAgentNoticeShown(gameDir);
        RuntimeState.State afterNotice = RuntimeState.load(gameDir);
        assertTrue(afterNotice.agentNoticeShown());
        assertEquals(1, afterNotice.startupActions().size());

        RuntimeState.recordStartup(gameDir, List.of());
        RuntimeState.State afterStartup = RuntimeState.load(gameDir);
        assertTrue(afterStartup.agentNoticeShown());
        assertTrue(afterStartup.startupActions().isEmpty());
    }
}
