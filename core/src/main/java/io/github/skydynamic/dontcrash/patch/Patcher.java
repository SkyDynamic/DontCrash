package io.github.skydynamic.dontcrash.patch;

import java.lang.instrument.Instrumentation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.skydynamic.dontcrash.util.DcLog;

public final class Patcher {
    private static volatile boolean active;
    private static volatile int armedTargets;
    private static volatile List<String> skipped = List.of();

    private Patcher() {
    }

    public static void install(Instrumentation instrumentation) {
        List<PatchTarget> targets = PatchTargets.all();
        DcTransformer transformer = new DcTransformer(targets);
        instrumentation.addTransformer(transformer, true);

        Set<String> loadedClasses = new HashSet<>();
        for (Class<?> loaded : instrumentation.getAllLoadedClasses()) {
            loadedClasses.add(loaded.getName().replace('.', '/'));
        }

        int armed = 0;
        List<String> problems = new ArrayList<>();

        for (PatchTarget target : targets) {
            try {
                if (loadedClasses.contains(target.internalName())) {
                    Class<?> cls = Class.forName(target.internalName().replace('/', '.'), false,
                            ClassLoader.getSystemClassLoader());

                    if (!instrumentation.isModifiableClass(cls)) {
                        problems.add(target.label() + ":unmodifiable");
                        continue;
                    }

                    instrumentation.retransformClasses(cls);

                    if (transformer.applied(target.internalName())) {
                        armed++;
                    } else {
                        problems.add(target.label() + ":not-applied");
                    }
                } else {
                    armed++;
                    DcLog.info("Patch '" + target.label() + "' armed for " + target.internalName());
                }
            } catch (Throwable t) {
                problems.add(target.label() + ":" + t.getClass().getSimpleName());
                DcLog.error("Patch '" + target.label() + "' failed", t);
                revert(instrumentation, transformer, target);
            }
        }

        armedTargets = armed;
        skipped = List.copyOf(problems);
        active = armed > 0;

        DcLog.info("Patcher: " + armed + "/" + targets.size() + " targets armed"
                + (problems.isEmpty() ? "" : " (" + String.join(", ", problems) + ")"));
    }

    private static void revert(Instrumentation instrumentation, DcTransformer transformer, PatchTarget target) {
        try {
            instrumentation.removeTransformer(transformer);
            Class<?> cls = Class.forName(target.internalName().replace('/', '.'), false,
                    ClassLoader.getSystemClassLoader());
            instrumentation.retransformClasses(cls);
            DcLog.warn("Reverted patch '" + target.label() + "'");
        } catch (Throwable t) {
            DcLog.warn("Could not revert patch '" + target.label() + "': " + t);
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static int patchedTargetCount() {
        return armedTargets;
    }

    public static List<String> skippedTargets() {
        return skipped;
    }
}
