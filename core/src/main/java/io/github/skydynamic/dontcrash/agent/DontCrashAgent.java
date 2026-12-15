package io.github.skydynamic.dontcrash.agent;

import java.lang.instrument.Instrumentation;

public final class DontCrashAgent {
    private DontCrashAgent() {
    }

    public static void premain(String arguments, Instrumentation instrumentation) {
        AgentBridge.install(instrumentation);
        try {
            instrumentation.addTransformer(new LoaderSetupTransformer(), true);
        } catch (Throwable t) {
            AgentBridge.log("Could not register the Loader transformer: " + t);
        }
    }
}
