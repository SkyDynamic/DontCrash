package io.github.skydynamic.dontcrash.agent;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.skydynamic.dontcrash.config.DontCrashConfig;
import io.github.skydynamic.dontcrash.config.RuntimeState;
import io.github.skydynamic.dontcrash.console.ConsolePrompts;
import io.github.skydynamic.dontcrash.console.ConsoleBuffer;
import io.github.skydynamic.dontcrash.console.ServerConsole;
import io.github.skydynamic.dontcrash.disable.ModDisabler;
import io.github.skydynamic.dontcrash.preflight.LaunchResolver;
import io.github.skydynamic.dontcrash.preflight.ModScan;
import io.github.skydynamic.dontcrash.util.AtomicFiles;
import io.github.skydynamic.dontcrash.util.DcLog;

public final class AgentBridge {
    private static final AtomicBoolean SETUP = new AtomicBoolean();
    private static final AtomicBoolean CRASH_ASKED = new AtomicBoolean();
    private static final double CRASH_TIMEOUT_SECONDS = 10.0;

    private static volatile Instrumentation instrumentation;
    private static volatile boolean active;
    private static volatile boolean server;
    private static volatile Path gameDir;
    private static volatile DontCrashConfig.OnCrash onCrash = DontCrashConfig.OnCrash.ASK;

    private AgentBridge() {
    }

    public static void install(Instrumentation installed) {
        instrumentation = installed;
        active = installed != null;
    }

    public static boolean active() {
        return active;
    }

    public static Instrumentation instrumentation() {
        return instrumentation;
    }

    public static void log(String message) {
        System.err.println("[DontCrash] " + message);
    }

    public static void onLoaderSetup(Object loader) {
        if (!active || !SETUP.compareAndSet(false, true)) {
            return;
        }
        try {
            gameDir = gameDir(loader);
            server = isServer(loader);
            if (gameDir == null) {
                log("Loader game directory is unavailable; skipping pre-launch conflict handling");
                return;
            }
            DcLog.setLogFile(gameDir.resolve("logs").resolve("dontcrash").resolve("agent.log"));
            onCrash = DontCrashConfig.load(gameDir).onCrash();
            int migrated = new ModDisabler(gameDir).migrateLegacy();
            if (migrated > 0) {
                DcLog.info("Migrated " + migrated + " old disabled mod(s) to .disable names");
            }
            if (server) {
                ServerConsole.install();
            }
            runPreflight();
        } catch (RuntimeException stop) {
            throw stop;
        } catch (Throwable t) {
            DcLog.error("Pre-launch conflict handling failed; Loader will continue normally", t);
        }
    }

    private static void runPreflight() {
        ModDisabler disabler = new ModDisabler(gameDir);
        List<ModScan.FoundMod> mods = ModScan.scan(disabler.modsDir());
        LaunchResolver.Plan plan = LaunchResolver.resolve(mods, (conflict, remaining) -> {
            if (server) {
                ConsoleBuffer input = ServerConsole.buffer();
                return input == null ? null : ConsolePrompts.chooseBreak(input, System.out, conflict, remaining);
            }
            return SwingBreakPrompt.choose(conflict, remaining);
        });

        if (plan.aborted()) {
            DcLog.error("Startup stopped: " + plan.message(), null);
            throw new IllegalStateException("DontCrash: " + plan.message());
        }

        List<Path> disabled = new ArrayList<>();
        for (LaunchResolver.Action action : plan.disable()) {
            if (!disabler.disable(action.jar())) {
                for (int i = disabled.size() - 1; i >= 0; i--) {
                    disabler.enable(disabled.get(i).resolveSibling(disabled.get(i).getFileName() + ModDisabler.SUFFIX));
                }
                String message = "could not rename " + action.jar().getFileName() + " to .disable";
                DcLog.error("Startup stopped: " + message, null);
                throw new IllegalStateException("DontCrash: " + message);
            }
            disabled.add(action.jar());
            DcLog.info("Disabled " + action.jar().getFileName() + " (" + action.modId() + "): " + action.reason());
        }

        List<RuntimeState.Action> recorded = new ArrayList<>();
        for (LaunchResolver.Action action : plan.disable()) {
            recorded.add(new RuntimeState.Action(action.modId(), action.jar().getFileName() + ModDisabler.SUFFIX,
                    action.reason(), "disable"));
        }
        RuntimeState.recordStartup(gameDir, recorded);
        if (!recorded.isEmpty()) {
            DcLog.info("Applied " + recorded.size() + " pre-launch mod change(s)");
        }
    }

    public static void onCapturedFailure(String phase, String detail, Throwable failure) {
        if (!active || !server || gameDir == null) {
            return;
        }
        DontCrashConfig.OnCrash action = onCrash;
        if (action == DontCrashConfig.OnCrash.CONTINUE) {
            return;
        }
        if (action == DontCrashConfig.OnCrash.STOP) {
            saveStopReport(phase, detail, failure);
            System.exit(1);
            return;
        }
        if (!CRASH_ASKED.compareAndSet(false, true)) {
            return;
        }
        ConsoleBuffer input = ServerConsole.buffer();
        if (input == null) {
            DcLog.warn("Server console is unavailable; continuing after " + phase + " failure");
            return;
        }
        ConsolePrompts.CrashChoice choice = ConsolePrompts.askContinue(input, System.out, phase,
                CRASH_TIMEOUT_SECONDS);
        if (choice == ConsolePrompts.CrashChoice.STOP) {
            saveStopReport(phase, detail, failure);
            System.exit(1);
        } else {
            DcLog.info("Continuing server after " + phase + " failure");
        }
    }

    private static void saveStopReport(String phase, String detail, Throwable failure) {
        try {
            Path file = gameDir.resolve("config").resolve("dontcrash").resolve("reports")
                    .resolve("agent-stop-" + System.currentTimeMillis() + ".txt");
            StringBuilder text = new StringBuilder();
            text.append("phase: ").append(phase).append('\n');
            if (detail != null) {
                text.append("detail: ").append(detail).append('\n');
            }
            if (failure != null) {
                StringWriter writer = new StringWriter();
                failure.printStackTrace(new PrintWriter(writer));
                text.append(writer);
            }
            AtomicFiles.write(file, text.toString());
            DcLog.error("Server stopped after " + phase + " failure; report written to " + file, null);
        } catch (Throwable t) {
            DcLog.error("Could not write the stop report", t);
        }
    }

    private static Path gameDir(Object loader) throws Exception {
        Method method = findMethod(loader.getClass(), "getGameDir");
        if (method == null) {
            return null;
        }
        Object value = method.invoke(loader);
        if (value instanceof Path path) {
            return path.toAbsolutePath().normalize();
        }
        return null;
    }

    private static boolean isServer(Object loader) {
        try {
            Method method = findMethod(loader.getClass(), "getEnvironmentType");
            if (method == null) {
                return false;
            }
            Object env = method.invoke(loader);
            return env != null && "SERVER".equals(String.valueOf(env));
        } catch (Throwable t) {
            return false;
        }
    }

    private static Method findMethod(Class<?> owner, String name) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(name);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }
}
