package io.github.skydynamic.dontcrash.analysis;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class TestJars {
    private TestJars() {
    }

    static Path create(Path dir, String fileName, String metadata, String... classEntries) throws IOException {
        Files.createDirectories(dir);
        Path jar = dir.resolve(fileName);
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            if (metadata != null) {
                zip.putNextEntry(new ZipEntry("fabric.mod.json"));
                zip.write(metadata.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            for (String entry : classEntries) {
                zip.putNextEntry(new ZipEntry(entry.endsWith(".class") ? entry : entry + ".class"));
                zip.write(new byte[] {(byte) 0xCA, (byte) 0xFE});
                zip.closeEntry();
            }
        }
        return jar;
    }

    static String metadata(String id, String name, String... mixinConfigs) {
        StringBuilder mixins = new StringBuilder();
        for (int i = 0; i < mixinConfigs.length; i++) {
            if (i > 0) {
                mixins.append(',');
            }
            mixins.append('"').append(mixinConfigs[i]).append('"');
        }
        return "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"name\":\"" + name
                + "\",\"version\":\"1.0.0\",\"mixins\":[" + mixins + "]}";
    }

    static List<String> strings(String... values) {
        return List.of(values);
    }
}
