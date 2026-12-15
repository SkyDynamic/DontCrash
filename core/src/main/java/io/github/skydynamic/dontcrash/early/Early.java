package io.github.skydynamic.dontcrash.early;

import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import io.github.skydynamic.dontcrash.mixin.MixinErrorHandlers;
import io.github.skydynamic.dontcrash.patch.Patcher;
import io.github.skydynamic.dontcrash.util.DcLog;

public final class Early {
    private static final String ID = "dontcrash";

    private static volatile boolean bootstrapped;
    private static volatile boolean instrumented;
    private static volatile boolean patched;
    private static volatile boolean agent;
    private static volatile String agentArgument;
    private static volatile Path gameDir;
    private static volatile String loaderVersion = "unknown";
    private static final List<String> STAGE_FAILURES = new ArrayList<>();

    private Early() {
    }

    public static synchronized void bootstrap() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;

        try {
            gameDir = resolveGameDir();
            DcLog.setLogFile(gameDir.resolve("logs").resolve(ID).resolve("early.log"));
        } catch (Throwable t) {
            STAGE_FAILURES.add("log-setup: " + t);
        }

        agent = AgentAccess.active();
        Path ownJar = FabricLoaderFacade.ownJar();
        agentArgument = ownJar == null ? null : io.github.skydynamic.dontcrash.agent.AgentArgument.of(ownJar);
        if (!agent && gameDir != null) {
            io.github.skydynamic.dontcrash.config.RuntimeState.recordStartup(gameDir, List.of());
        }
        DcLog.info("Early injection reached (loader " + resolveLoaderVersion() + ")");
        logCodeSources();
        logAgentStatus();

        try {
            LoaderAccess.unlockGameLibraries();
        } catch (Throwable t) {
            stageFailure("knot-unlock", t);
        }

        try {
            MixinErrorHandlers.register();
        } catch (Throwable t) {
            stageFailure("mixin-error-handler", t);
        }

        Instrumentation instrumentation = null;
        try {
            instrumentation = AgentAccess.instrumentation();
            if (instrumentation == null) {
                instrumentation = Attach.acquire();
            }
            instrumented = instrumentation != null;
            if (instrumentation == null && Attach.failure() != null) {
                stageFailure("attach", Attach.failure());
            }
        } catch (Throwable t) {
            stageFailure("attach", t);
        }

        if (instrumentation != null) {
            try {
                SystemSide.install(instrumentation);
            } catch (Throwable t) {
                stageFailure("system-side", t);
            }
        }

        if (SystemSide.ready()) {
            try {
                Patcher.install(instrumentation);
                patched = true;
            } catch (Throwable t) {
                stageFailure("patcher", t);
            }
            SystemSide.setStatus("loaderVersion", loaderVersion);
            SystemSide.setStatus("patchTargets", String.valueOf(Patcher.patchedTargetCount()));
            SystemSide.setStatus("active", String.valueOf(Patcher.isActive()));
            SystemSide.setStatus("agentMode", String.valueOf(agent));
        }

        if (!patched) {
            DcLog.warn("Protections are degraded: " + describeFailures());
        }

        DcLog.info("Early bootstrap finished; stage failures=" + STAGE_FAILURES.size());
    }

    private static void stageFailure(String stage, Throwable t) {
        STAGE_FAILURES.add(stage + ": " + t);
        DcLog.error("Early stage '" + stage + "' failed", t);
    }

    private static void logAgentStatus() {
        if (agent) {
            DcLog.info("Running with -javaagent");
            return;
        }
        if (agentArgument != null) {
            DcLog.warn("DontCrash is running without -javaagent. Mods that are missing a prerequisite, declare breaks, "
                    + "or share a mod id can stop the game before DontCrash handles them. Add this to the launcher's "
                    + "JVM arguments: " + agentArgument);
        } else {
            DcLog.warn("DontCrash is running without -javaagent. Launch the built mod jar with -javaagent:<path> "
                    + "to handle load conflicts before Fabric resolves mods.");
        }
    }

    private static void logCodeSources() {
        try {
            var container = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("dontcrash");
            container.ifPresent(mod -> {
                DcLog.info("mod origin paths: " + mod.getOrigin().getPaths());
                DcLog.info("mod root paths: " + mod.getRootPaths());
            });
            ClassLoader own = Early.class.getClassLoader();
            DcLog.info("bytebuddy visible from early hook: "
                    + (own.getResource("net/bytebuddy/agent/ByteBuddyAgent.class") != null));
            DcLog.info("asm visible from early hook: "
                    + (own.getResource("org/objectweb/asm/ClassReader.class") != null));
        } catch (Throwable t) {
            DcLog.debug("code source diagnostics failed: " + t);
        }
    }

    private static String describeFailures() {
        if (STAGE_FAILURES.isEmpty()) {
            return "no instrumentation";
        }
        return String.join("; ", STAGE_FAILURES);
    }

    public static void reportBootstrapFailure(Throwable t) {
        try {
            DcLog.error("Early bootstrap failed", t);
        } catch (Throwable ignored) {
        }
    }

    static Path resolveGameDir() {
        try {
            Object dir = FabricLoaderFacade.gameDir();
            if (dir instanceof Path) {
                return (Path) dir;
            }
        } catch (Throwable ignored) {
        }
        return Paths.get(".").toAbsolutePath().normalize();
    }

    private static String resolveLoaderVersion() {
        try {
            loaderVersion = FabricLoaderFacade.loaderVersion();
        } catch (Throwable ignored) {
        }
        return loaderVersion;
    }

    public static Path gameDir() {
        return gameDir;
    }

    public static String loaderVersion() {
        return loaderVersion;
    }

    public static boolean instrumented() {
        return instrumented;
    }

    public static boolean agentActive() {
        return agent;
    }

    public static String agentArgument() {
        return agentArgument;
    }

    public static boolean patched() {
        return patched;
    }

    public static List<String> stageFailures() {
        return new ArrayList<>(STAGE_FAILURES);
    }
}
