package io.github.skydynamic.dontcrash.hook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Called from patched Loader classes and loaded by the system class loader. Keep it JDK-only.
public final class Registry {

    public static final int FIELD_COUNT = 5;

    private static final List<Object[]> EVENTS = Collections.synchronizedList(new ArrayList<>());
    private static final Map<String, String> STATUS = Collections.synchronizedMap(new HashMap<>());
    private static volatile boolean active;

    private Registry() {
    }

    public static void setActive(boolean value) {
        active = value;
    }

    public static boolean isActive() {
        return active;
    }

    public static void setStatus(String key, String value) {
        try {
            STATUS.put(key, String.valueOf(value));
        } catch (Throwable ignored) {
        }
    }

    public static void record(String phase, String modId, String detail, Throwable failure) {
        try {
            EVENTS.add(new Object[] {phase, modId, detail, failure, System.currentTimeMillis()});
        } catch (Throwable ignored) {
        }
    }

    public static void onEntrypointStageFailure(Throwable failure, String stageKey) {
        String phase = "entrypoint:" + stageKey;
        record(phase, null, stageKey, failure);
        notifyAgent(phase, stageKey, failure);
    }

    public static void onMixinBootstrapFailure(Throwable failure) {
        record("mixin-bootstrap", null, null, failure);
        notifyAgent("mixin-bootstrap", null, failure);
    }

    private static void notifyAgent(String phase, String detail, Throwable failure) {
        try {
            Class<?> bridge = Class.forName("io.github.skydynamic.dontcrash.agent.AgentBridge", false,
                    ClassLoader.getSystemClassLoader());
            if (!Boolean.TRUE.equals(bridge.getMethod("active").invoke(null))) {
                return;
            }
            bridge.getMethod("onCapturedFailure", String.class, String.class, Throwable.class)
                    .invoke(null, phase, detail, failure);
        } catch (Throwable ignored) {
        }
    }

    public static List<Object[]> snapshot() {
        synchronized (EVENTS) {
            return new ArrayList<>(EVENTS);
        }
    }

    public static int size() {
        return EVENTS.size();
    }

    public static String getStatus(String key) {
        return STATUS.get(key);
    }

    private static final Map<String, java.util.concurrent.atomic.AtomicLong> COUNTERS =
            Collections.synchronizedMap(new HashMap<>());

    public static void increment(String key) {
        try {
            COUNTERS.computeIfAbsent(key, k -> new java.util.concurrent.atomic.AtomicLong()).incrementAndGet();
        } catch (Throwable ignored) {
        }
    }

    public static long counter(String key) {
        java.util.concurrent.atomic.AtomicLong value = COUNTERS.get(key);
        return value == null ? 0L : value.get();
    }

    public static String[] statusSnapshot() {
        synchronized (STATUS) {
            String[] out = new String[STATUS.size() * 2];
            int i = 0;
            for (Map.Entry<String, String> e : STATUS.entrySet()) {
                out[i++] = e.getKey();
                out[i++] = e.getValue();
            }
            return out;
        }
    }
}
