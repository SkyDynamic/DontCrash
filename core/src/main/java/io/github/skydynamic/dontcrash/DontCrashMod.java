package io.github.skydynamic.dontcrash;

import net.fabricmc.api.ModInitializer;

import io.github.skydynamic.dontcrash.early.Early;

public final class DontCrashMod implements ModInitializer {
    @Override
    public void onInitialize() {
        io.github.skydynamic.dontcrash.util.DcLog.info("DontCrash entrypoint: early hook "
                + (Early.patched() ? "armed" : Early.instrumented() ? "instrumented, patches degraded" : "degraded (no Instrumentation)"));
        ServerReporter.installShutdownHook();
        io.github.skydynamic.dontcrash.report.Reporting.startBackgroundReporter(Early.gameDir(), 4000L);
    }
}
