package io.github.skydynamic.dontcrash.disable;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import io.github.skydynamic.dontcrash.util.DcLog;

public final class ModDisabler {
    public static final String SUFFIX = ".disable";
    private static final String LEGACY_DIR = ".dontcrash-disabled";

    private final Path modsDir;

    public ModDisabler(Path gameDir) {
        this.modsDir = gameDir.resolve("mods").toAbsolutePath().normalize();
    }

    public Path modsDir() {
        return modsDir;
    }

    public synchronized boolean disable(Path jar) {
        Path source = jar.toAbsolutePath().normalize();
        if (!insideMods(source) || !Files.isRegularFile(source)
                || !source.getFileName().toString().endsWith(".jar")) {
            return false;
        }
        Path target = source.resolveSibling(source.getFileName() + SUFFIX);
        if (Files.exists(target)) {
            return false;
        }
        try {
            move(source, target);
            return true;
        } catch (Throwable t) {
            DcLog.warn("Could not disable " + source + ": " + t);
            return false;
        }
    }

    public synchronized boolean enable(Path disabled) {
        Path source = disabled.toAbsolutePath().normalize();
        String name = source.getFileName().toString();
        if (!insideMods(source) || !Files.isRegularFile(source) || !name.endsWith(".jar" + SUFFIX)) {
            return false;
        }
        Path target = source.resolveSibling(name.substring(0, name.length() - SUFFIX.length()));
        if (Files.exists(target)) {
            return false;
        }
        try {
            move(source, target);
            return true;
        } catch (Throwable t) {
            DcLog.warn("Could not enable " + source + ": " + t);
            return false;
        }
    }

    public List<Path> disabled() {
        if (!Files.isDirectory(modsDir)) {
            return List.of();
        }
        try (var stream = Files.walk(modsDir, 3)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar" + SUFFIX))
                    .filter(path -> !path.toString().contains(LEGACY_DIR))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        } catch (Throwable t) {
            DcLog.warn("Could not list disabled mods in " + modsDir + ": " + t);
            return List.of();
        }
    }

    public synchronized int migrateLegacy() {
        Path legacy = modsDir.resolve(LEGACY_DIR);
        if (!Files.isDirectory(legacy)) {
            return 0;
        }
        int moved = 0;
        try (var stream = Files.list(legacy)) {
            List<Path> jars = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .toList();
            for (Path jar : jars) {
                String original = stripTimestampPrefix(jar.getFileName().toString());
                Path target = modsDir.resolve(original + SUFFIX);
                if (Files.exists(target)) {
                    DcLog.warn("Could not migrate " + jar + ": " + target + " already exists");
                    continue;
                }
                try {
                    move(jar, target);
                    moved++;
                } catch (Throwable t) {
                    DcLog.warn("Could not migrate " + jar + ": " + t);
                }
            }
        } catch (Throwable t) {
            DcLog.warn("Could not inspect legacy disabled mods in " + legacy + ": " + t);
        }
        try {
            Files.deleteIfExists(legacy.resolve("manifest.json"));
            try (var left = Files.list(legacy)) {
                if (left.findAny().isEmpty()) {
                    Files.deleteIfExists(legacy);
                }
            }
        } catch (Throwable t) {
            DcLog.warn("Could not clean up " + legacy + ": " + t);
        }
        return moved;
    }

    private boolean insideMods(Path path) {
        return path.startsWith(modsDir) && !path.equals(modsDir);
    }

    private static void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(source, target);
        }
    }

    private static String stripTimestampPrefix(String name) {
        int dash = name.indexOf('-');
        if (dash > 0 && name.substring(0, dash).matches("\\d+")) {
            return name.substring(dash + 1);
        }
        return name;
    }
}
