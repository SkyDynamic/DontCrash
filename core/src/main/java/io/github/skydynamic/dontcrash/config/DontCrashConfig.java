package io.github.skydynamic.dontcrash.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.skydynamic.dontcrash.util.AtomicFiles;
import io.github.skydynamic.dontcrash.util.DcLog;
import io.github.skydynamic.dontcrash.util.Json;

public final class DontCrashConfig {
    public enum OnCrash {
        ASK, CONTINUE, STOP
    }

    public record Config(OnCrash onCrash) {
    }

    private static final Config DEFAULTS = new Config(OnCrash.ASK);

    private DontCrashConfig() {
    }

    public static Path file(Path gameDir) {
        return gameDir.resolve("config").resolve("dontcrash").resolve("config.json");
    }

    public static Config load(Path gameDir) {
        Path file = file(gameDir);
        if (!Files.isRegularFile(file)) {
            writeDefaults(file);
            return DEFAULTS;
        }
        try {
            Map<String, Object> root = Json.readObject(Files.readString(file, StandardCharsets.UTF_8));
            Object server = root.get("server");
            if (!(server instanceof Map<?, ?> serverMap)) {
                return DEFAULTS;
            }
            Object raw = serverMap.get("onCrash");
            if (raw == null) {
                return DEFAULTS;
            }
            try {
                return new Config(OnCrash.valueOf(String.valueOf(raw).trim().toUpperCase()));
            } catch (IllegalArgumentException invalid) {
                DcLog.warn("Unknown server.onCrash value '" + raw + "' in " + file + "; using ask");
                return DEFAULTS;
            }
        } catch (Throwable t) {
            DcLog.warn("Could not read " + file + ": " + t);
            return DEFAULTS;
        }
    }

    private static void writeDefaults(Path file) {
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("onCrash", "ask");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("server", server);
        try {
            AtomicFiles.write(file, Json.write(root));
        } catch (Throwable t) {
            DcLog.warn("Could not write default config " + file + ": " + t);
        }
    }
}
