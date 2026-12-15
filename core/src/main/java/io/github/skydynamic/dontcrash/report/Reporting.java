package io.github.skydynamic.dontcrash.report;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.skydynamic.dontcrash.analysis.ModIndex;
import io.github.skydynamic.dontcrash.early.EventReader;
import io.github.skydynamic.dontcrash.early.SystemSide;
import io.github.skydynamic.dontcrash.util.DcLog;

public final class Reporting {
    private static final Set<String> WRITTEN = new HashSet<>();
    private static final Set<String> LOGGED = new HashSet<>();
    private static final List<Report> REPORTS = new ArrayList<>();
    private static volatile boolean reporterStarted;
    private static ModIndex index;
    private static ReportStore store;

    private Reporting() {
    }

    public static synchronized List<Report> refresh(Path gameDir, int keepReports) {
        List<Report> fresh = ReportPipeline.build(EventReader.read(), index(gameDir));

        ReportStore reportStore = store(gameDir);
        for (Report report : fresh) {
            if (WRITTEN.add(report.id())) {
                try {
                    reportStore.write(report);
                } catch (Throwable t) {
                    DcLog.warn("Could not persist report " + report.id() + ": " + t);
                }
            }
        }

        if (reportStore != null && fresh.size() > 0) {
            reportStore.prune(Math.max(10, keepReports));
        }

        return merged(fresh);
    }

    private static List<Report> merged(List<Report> fresh) {
        List<Report> result = new ArrayList<>(REPORTS);
        for (Report report : fresh) {
            boolean present = result.stream().anyMatch(existing -> existing.id().equals(report.id()));
            if (!present) {
                result.add(report);
            }
        }
        REPORTS.clear();
        REPORTS.addAll(result);
        return result;
    }

    public static synchronized List<Report> current() {
        return List.copyOf(REPORTS);
    }

    public static synchronized ModIndex index(Path gameDir) {
        if (index == null) {
            index = ModIndex.forCurrentLoader();
        }
        return index;
    }

    public static synchronized ReportStore store(Path gameDir) {
        if (store == null) {
            store = new ReportStore(gameDir);
        }
        return store;
    }

    public static void logAll(List<Report> reports) {
        if (reports.isEmpty()) {
            return;
        }
        DcLog.info("=== DontCrash: " + reports.size() + " mod load failure(s) intercepted ===");
        for (Report report : reports) {
            Report.ModRef primary = report.primaryMod();
            String who = primary == null ? "(未归因)" : primary.name() + " (" + primary.id() + ")";
            DcLog.info("[" + report.category().id() + "] " + who + ": " + report.summary()
                    + (report.isConflict() ? "  conflict=" + report.conflictGroupId() : ""));
        }
        String degradation = SystemSide.status("patchTargets");
        if (degradation != null) {
            DcLog.info("patch targets armed: " + degradation);
        }
    }

    public static synchronized void startBackgroundReporter(Path gameDir, long intervalMillis) {
        if (reporterStarted || gameDir == null) {
            return;
        }
        reporterStarted = true;

        Thread reporter = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(Math.max(1000L, intervalMillis));
                    List<Report> reports = refresh(gameDir, 50);
                    for (Report report : reports) {
                        if (!LOGGED.add(report.id())) {
                            continue;
                        }
                        Report.ModRef primary = report.primaryMod();
                        String who = primary == null ? "(未归因)" : primary.name() + " (" + primary.id() + ")";
                        DcLog.info("拦截 [" + report.category().id() + "] " + who + ": " + report.summary()
                                + (report.isConflict() ? "  conflict=" + report.conflictGroupId() : ""));
                    }
                } catch (InterruptedException interrupted) {
                    return;
                } catch (Throwable t) {
                    DcLog.warn("Report flush failed: " + t);
                }
            }
        }, "dontcrash-reporter");
        reporter.setDaemon(true);
        reporter.start();
        DcLog.info("Background reporter started (every " + intervalMillis + "ms)");
    }

    public static synchronized boolean hasReports() {
        return !REPORTS.isEmpty();
    }
}
