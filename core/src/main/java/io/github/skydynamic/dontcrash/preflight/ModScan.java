package io.github.skydynamic.dontcrash.preflight;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.skydynamic.dontcrash.util.Json;

public final class ModScan {
    private ModScan() {
    }

    public record FoundMod(String id, String name, String version, Path jar,
            Map<String, String> depends, Map<String, String> breaks, String environment) {
    }

    public static List<FoundMod> scan(Path modsDir) {
        List<FoundMod> mods = new ArrayList<>();
        if (!Files.isDirectory(modsDir)) {
            return mods;
        }
        try (var stream = Files.walk(modsDir, 3)) {
            List<Path> jars = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .filter(path -> !path.toString().contains(".dontcrash-disabled"))
                    .sorted()
                    .toList();
            for (Path jar : jars) {
                FoundMod mod = read(jar);
                if (mod != null) {
                    mods.add(mod);
                }
            }
        } catch (Throwable ignored) {
        }
        return mods;
    }

    static FoundMod read(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry("fabric.mod.json");
            if (entry == null) {
                return null;
            }
            String text;
            try (InputStream in = zip.getInputStream(entry)) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            Map<String, Object> metadata = Json.readObject(text);
            String id = String.valueOf(metadata.getOrDefault("id", ""));
            if (id.isEmpty() || "null".equals(id)) {
                return null;
            }
            String version = String.valueOf(metadata.getOrDefault("version", "0"));
            String name = String.valueOf(metadata.getOrDefault("name", id));
            String environment = String.valueOf(metadata.getOrDefault("environment", "*"));

            return new FoundMod(id, name, version, jar,
                    stringMap(metadata.get("depends")),
                    stringMap(metadata.get("breaks")),
                    environment);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> stringMap(Object value) {
        Map<String, String> out = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object constraint = entry.getValue();
                if (constraint instanceof List<?> list) {
                    out.put(String.valueOf(entry.getKey()),
                            list.isEmpty() ? "*" : String.valueOf(list.get(0)));
                } else {
                    out.put(String.valueOf(entry.getKey()), String.valueOf(constraint));
                }
            }
        }
        return out;
    }
}
