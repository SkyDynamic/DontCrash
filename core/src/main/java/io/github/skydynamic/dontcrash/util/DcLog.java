package io.github.skydynamic.dontcrash.util;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DcLog {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static final AtomicBoolean STDOUT = new AtomicBoolean(true);
    private static volatile Path logFile;
    private static volatile boolean fileFailed;

    private DcLog() {
    }

    public static void setLogFile(Path path) {
        logFile = path;
        try {
            if (path != null && path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
        } catch (Throwable ignored) {
            fileFailed = true;
        }
    }

    public static void setStdout(boolean enabled) {
        STDOUT.set(enabled);
    }

    public static void info(String message) {
        write("INFO ", message, null, false);
    }

    public static void warn(String message) {
        write("WARN ", message, null, false);
    }

    public static void error(String message, Throwable t) {
        write("ERROR", message, t, true);
    }

    public static void debug(String message) {
        if (Boolean.getBoolean("dontcrash.debug")) {
            write("DEBUG", message, null, false);
        }
    }

    private static void write(String level, String message, Throwable t, boolean stderr) {
        try {
            String line = "[" + TS.format(LocalDateTime.now()) + "] [" + level + "] " + message;
            if (STDOUT.get()) {
                (stderr ? System.err : System.out).println("[DontCrash] " + message);
            }
            Path file = logFile;
            if (file != null && !fileFailed) {
                StringBuilder sb = new StringBuilder(line).append(System.lineSeparator());
                if (t != null) {
                    StringWriter sw = new StringWriter();
                    t.printStackTrace(new PrintWriter(sw));
                    sb.append(sw);
                }
                synchronized (DcLog.class) {
                    Files.write(file, sb.toString().getBytes(StandardCharsets.UTF_8),
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                }
            }
        } catch (Throwable ignored) {
            fileFailed = true;
        }
    }
}
