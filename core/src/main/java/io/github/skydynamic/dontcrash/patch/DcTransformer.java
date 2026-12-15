package io.github.skydynamic.dontcrash.patch;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.skydynamic.dontcrash.util.DcLog;

final class DcTransformer implements ClassFileTransformer {
    private final Map<String, PatchTarget> byClass = new HashMap<>();
    private final Set<String> applied = Collections.synchronizedSet(new HashSet<>());

    DcTransformer(List<PatchTarget> targets) {
        for (PatchTarget target : targets) {
            byClass.put(target.internalName(), target);
        }
    }

    boolean applied(String internalName) {
        return applied.contains(internalName);
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (className == null) {
            return null;
        }

        PatchTarget target = byClass.get(className);
        if (target == null) {
            return null;
        }

        try {
            MethodWrapper.Result result = MethodWrapper.wrap(classfileBuffer, target.methodName(),
                    target.methodDesc(), PatchTargets.HOOK_OWNER, target.hookName(), target.hookDesc(),
                    target.pushedSlots());

            if (result == null) {
                DcLog.warn("Patch '" + target.label() + "' skipped: " + target.methodName()
                        + target.methodDesc() + " not found or not safely patchable in " + className);
                return null;
            }

            if (result.alreadyPatched) {
                applied.add(className);
                return null;
            }

            if (Boolean.getBoolean("dontcrash.debug.dumpPatched")) {
                PatchDumps.write(className, result.bytes);
            }

            DcLog.info("Patch '" + target.label() + "' applied to " + className + "#" + target.methodName());
            applied.add(className);
            return result.bytes;
        } catch (Throwable t) {
            DcLog.error("Patch '" + target.label() + "' failed for " + className, t);
            return null;
        }
    }
}
