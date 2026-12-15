package io.github.skydynamic.dontcrash.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.skydynamic.dontcrash.analysis.CrashCategory;
import io.github.skydynamic.dontcrash.analysis.ModIndex;

class ReportPipelineTest {

    private static RuntimeException aggregate() {
        RuntimeException alpha = new RuntimeException(
                "Could not execute entrypoint stage 'main' due to errors, provided by 'alpha' at 'com.example.Alpha'!",
                new ExceptionInInitializerError(new IllegalStateException("alpha <clinit> boom")));
        RuntimeException beta = new RuntimeException(
                "Could not execute entrypoint stage 'main' due to errors, provided by 'beta' at 'com.example.Beta'!",
                new NoClassDefFoundError("com/example/provider/Api"));
        alpha.addSuppressed(beta);
        return alpha;
    }

    @Test
    void aggregateIsSplitIntoOneFailurePerMod() {
        List<CapturedFailure> split = ReportPipeline.split(List.of(
                new CapturedFailure("entrypoint:main", null, "main", aggregate(), 1L)));

        assertEquals(2, split.size(), "each mod gets its own failure");
        assertEquals("alpha", split.get(0).modId());
        assertEquals("beta", split.get(1).modId());
        assertEquals("com.example.Alpha", split.get(0).detail());
    }

    @Test
    void nonAggregatedFailureIsKeptIntact() {
        List<CapturedFailure> split = ReportPipeline.split(List.of(
                new CapturedFailure("mixin-apply", null, "config=x.mixins.json", new IllegalStateException("bad"), 2L)));

        assertEquals(1, split.size());
        assertEquals("mixin-apply", split.get(0).phase());
        assertEquals(null, split.get(0).modId());
    }

    @Test
    void buildsOneReportPerSplitFailureWithItsOwnCategory(@TempDir Path tmp) throws IOException {
        Path jar = tmp.resolve("alpha.jar");
        java.nio.file.Files.write(jar, new byte[] {1});
        ModIndex index = ModIndex.build(List.of(
                new ModIndex.ModEntry("alpha", "Alpha Mod", "1.0", jar.toString()),
                new ModIndex.ModEntry("beta", "Beta Mod", "2.0", jar.toString())));

        List<Report> reports = ReportPipeline.build(List.of(
                new CapturedFailure("entrypoint:main", null, "main", aggregate(), 3L)), index);

        assertEquals(2, reports.size(), reports.toString());
        Report alphaReport = reports.stream().filter(r -> r.primaryModId().equals("alpha")).findFirst().orElseThrow();
        Report betaReport = reports.stream().filter(r -> r.primaryModId().equals("beta")).findFirst().orElseThrow();

        assertEquals(CrashCategory.INIT_FAULT, alphaReport.category());
        assertEquals(CrashCategory.MISSING_CLASS, betaReport.category());
        assertTrue(alphaReport.summary().contains("静态初始化"), alphaReport.summary());
        assertTrue(betaReport.summary().contains("Api"), betaReport.summary());
        assertEquals("Alpha Mod", alphaReport.primaryMod().name());
    }
}
