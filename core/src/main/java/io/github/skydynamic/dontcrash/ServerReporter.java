package io.github.skydynamic.dontcrash;

import java.nio.file.Path;
import java.util.List;

import io.github.skydynamic.dontcrash.early.Early;
import io.github.skydynamic.dontcrash.report.Report;
import io.github.skydynamic.dontcrash.report.Reporting;

public final class ServerReporter {
    private ServerReporter() {
    }

    public static void report(Path gameDir) {
        try {
            List<Report> reports = Reporting.refresh(gameDir, 50);
            if (reports.isEmpty()) {
                return;
            }
            Reporting.logAll(reports);
        } catch (Throwable t) {
            io.github.skydynamic.dontcrash.util.DcLog.error("Server reporting failed", t);
        }
    }

    public static void installShutdownHook() {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Path gameDir = Early.gameDir();
                    if (gameDir != null) {
                        report(gameDir);
                    }
                } catch (Throwable ignored) {
                }
            }, "dontcrash-shutdown-report"));
        } catch (Throwable ignored) {
        }
    }
}
