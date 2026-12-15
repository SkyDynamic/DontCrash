package io.github.skydynamic.dontcrash.early;

import java.lang.instrument.Instrumentation;

final class AgentAccess {
    private AgentAccess() {
    }

    private static Class<?> bridge() {
        try {
            return Class.forName("io.github.skydynamic.dontcrash.agent.AgentBridge", false, ClassLoader.getSystemClassLoader());
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean active() {
        Class<?> bridge = bridge();
        if (bridge == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(bridge.getMethod("active").invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }

    static Instrumentation instrumentation() {
        Class<?> bridge = bridge();
        if (bridge == null) {
            return null;
        }
        try {
            if (!Boolean.TRUE.equals(bridge.getMethod("active").invoke(null))) {
                return null;
            }
            Object value = bridge.getMethod("instrumentation").invoke(null);
            return value instanceof Instrumentation instrumentation ? instrumentation : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
