package io.github.skydynamic.dontcrash.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import io.github.skydynamic.dontcrash.util.DcLog;

public final class ReportStore {
    private final Path root;

    public ReportStore(Path gameDir) {
        this.root = gameDir.resolve("config").resolve("dontcrash").resolve("reports");
    }

    public Path root() {
        return root;
    }

    public Path write(Report report) throws IOException {
        Files.createDirectories(root);
        String base = report.timestamp() + "-" + sanitise(report.id());
        Path json = root.resolve(base + ".json");
        Path text = root.resolve(base + ".txt");

        Files.writeString(json, report.toJson(), StandardCharsets.UTF_8);
        Files.writeString(text, render(report), StandardCharsets.UTF_8);
        return json;
    }

    public List<Report> loadAll() {
        List<Report> reports = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return reports;
        }
        try (Stream<Path> stream = Files.list(root)) {
            stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            reports.add(Report.fromJson(Files.readString(path, StandardCharsets.UTF_8)));
                        } catch (Throwable t) {
                            DcLog.warn("Skipping unreadable report " + path.getFileName() + ": " + t);
                        }
                    });
        } catch (Throwable t) {
            DcLog.warn("Could not list reports: " + t);
        }
        return reports;
    }

    public void prune(int keep) {
        if (!Files.isDirectory(root)) {
            return;
        }
        try (Stream<Path> stream = Files.list(root)) {
            List<Path> files = stream.sorted(Comparator.reverseOrder()).toList();
            for (int i = keep; i < files.size(); i++) {
                try {
                    Files.deleteIfExists(files.get(i));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static String render(Report report) {
        StringBuilder sb = new StringBuilder();
        sb.append("DontCrash report ").append(report.id()).append('\n');
        sb.append("phase      : ").append(report.phase()).append('\n');
        sb.append("category   : ").append(report.category().id()).append(" (").append(report.category().label()).append(")\n");
        sb.append("summary    : ").append(report.summary()).append('\n');
        if (!report.detail().isEmpty()) {
            sb.append("detail     : ").append(report.detail()).append('\n');
        }
        if (!report.conflictGroupId().isEmpty()) {
            sb.append("conflict   : ").append(report.conflictGroupId()).append('\n');
        }
        sb.append("mods       : ");
        if (report.mods().isEmpty()) {
            sb.append("(unattributed)");
        }
        sb.append('\n');
        for (Report.ModRef ref : report.mods()) {
            sb.append("  - ").append(ref.name()).append(" (").append(ref.id()).append(") ")
                    .append(ref.version()).append(" [").append(ref.role()).append("] ")
                    .append(ref.jar()).append('\n');
        }
        sb.append('\n');
        for (Report.ThrowableInfo info : report.chain()) {
            sb.append(ThrowableCapture.render(info, ""));
        }
        return sb.toString();
    }

    private static String sanitise(String value) {
        String safe = value == null ? "report" : value.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isEmpty() ? "report" : safe;
    }
}
