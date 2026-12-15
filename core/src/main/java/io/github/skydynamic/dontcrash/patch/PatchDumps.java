package io.github.skydynamic.dontcrash.patch;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import io.github.skydynamic.dontcrash.util.DcLog;

final class PatchDumps {
    private PatchDumps() {
    }

    static void write(String internalName, byte[] bytes) {
        try {
            Path path = Paths.get(".dontcrash", "dumps", internalName + ".class");
            Files.createDirectories(path.getParent());
            Files.write(path, bytes);
        } catch (Throwable t) {
            DcLog.warn("Could not dump patched class " + internalName + ": " + t);
        }
    }
}
