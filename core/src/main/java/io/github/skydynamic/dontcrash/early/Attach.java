package io.github.skydynamic.dontcrash.early;

import java.lang.instrument.Instrumentation;

import io.github.skydynamic.dontcrash.util.DcLog;

final class Attach {
    private static volatile Instrumentation instrumentation;
    private static volatile Throwable failure;

    private Attach() {
    }

    static Instrumentation acquire() {
        Instrumentation existing = instrumentation;
        if (existing != null) {
            return existing;
        }

        try {
            Class<?> agent = Class.forName("net.bytebuddy.agent.ByteBuddyAgent", true, Attach.class.getClassLoader());
            Object result = agent.getMethod("install").invoke(null);
            if (result instanceof Instrumentation) {
                instrumentation = (Instrumentation) result;
                return instrumentation;
            }
            failure = new IllegalStateException("ByteBuddyAgent.install() returned " + result);
        } catch (Throwable t) {
            failure = t;
            DcLog.error("Instrumentation unavailable", t);
        }

        return null;
    }

    static Instrumentation instrumentation() {
        return instrumentation;
    }

    static Throwable failure() {
        return failure;
    }
}
