package io.github.skydynamic.dontcrash.report;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.skydynamic.dontcrash.analysis.CrashCategory;
import io.github.skydynamic.dontcrash.analysis.CrashClassifier;
import io.github.skydynamic.dontcrash.analysis.ModIndex;
import io.github.skydynamic.dontcrash.util.DcLog;

public final class ReportPipeline {
    private ReportPipeline() {
    }

    public static List<Report> build(List<CapturedFailure> failures, ModIndex index) {
        List<Report> reports = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int sequence = 0;

        for (CapturedFailure failure : split(failures)) {
            try {
                Report report = buildOne(failure, index, sequence++);
                String fingerprint = report.phase() + '|' + report.primaryModId() + '|'
                        + report.category().id() + '|' + report.summary();
                if (seen.add(fingerprint)) {
                    reports.add(report);
                }
            } catch (Throwable t) {
                DcLog.error("Could not build a report from a captured failure", t);
            }
        }

        return reports;
    }

    static List<CapturedFailure> split(List<CapturedFailure> failures) {
        List<CapturedFailure> out = new ArrayList<>();
        for (CapturedFailure failure : failures) {
            Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            collect(failure, failure.throwable(), seen, out);
        }
        return out;
    }

    private static void collect(CapturedFailure origin, Throwable throwable, Set<Throwable> seen,
            List<CapturedFailure> out) {
        if (throwable == null || !seen.add(throwable)) {
            return;
        }

        String[] provider = CrashClassifier.providerOf(throwable);
        out.add(new CapturedFailure(origin.phase(),
                provider != null ? provider[0] : null,
                provider != null ? provider[1] : origin.detail(),
                throwable,
                origin.time()));

        for (Throwable suppressed : throwable.getSuppressed()) {
            collect(origin, suppressed, seen, out);
        }
    }

    private static Report buildOne(CapturedFailure failure, ModIndex index, int sequence) {
        CrashClassifier.Analysis analysis = CrashClassifier.classify(
                failure.throwable(), failure.phase(), failure.detail(), index);

        Report report = new Report()
                .id("r" + failure.time() + "-" + sequence)
                .timestamp(failure.time())
                .phase(failure.phase())
                .category(analysis.category())
                .summary(analysis.summary())
                .detail(analysis.detail())
                .primaryModId(analysis.primaryModId())
                .fatal(analysis.category() == CrashCategory.FATAL);
        String primary = failure.modId() != null && !failure.modId().isEmpty()
                ? failure.modId()
                : analysis.primaryModId();

        Set<String> involved = new LinkedHashSet<>();
        if (!primary.isEmpty()) {
            involved.add(primary);
        }
        involved.addAll(analysis.involvedMods());

        for (String modId : involved) {
            ModIndex.ModEntry entry = index.mod(modId);
            String role = modId.equals(primary) ? Report.ROLE_PRIMARY : Report.ROLE_INVOLVED;
            report.addMod(new Report.ModRef(
                    modId,
                    entry != null ? entry.name() : modId,
                    entry != null ? entry.version() : "?",
                    entry != null ? entry.jarPath() : "",
                    role));
        }

        if (involved.size() >= 2) {
            if (report.category() != CrashCategory.FATAL) {
                report.category(CrashCategory.CONFLICT);
            }
            List<String> sorted = new ArrayList<>(involved);
            sorted.sort(String::compareTo);
            report.conflictGroupId(String.join("+", sorted));
            report.primaryModId(primary.isEmpty() ? sorted.get(0) : primary);
        }

        report.chain().add(ThrowableCapture.of(failure.throwable()));
        return report;
    }
}
