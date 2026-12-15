package io.github.skydynamic.dontcrash.early;

import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;

import io.github.skydynamic.dontcrash.util.DcLog;

// Loader and Mixin resolve hook classes through the system loader, not Knot.
public final class SystemSide {
    private static volatile Class<?> registryClass;
    private static volatile Method record;
    private static volatile Method snapshot;
    private static volatile Method setActive;
    private static volatile Method isActive;
    private static volatile Method setStatus;
    private static volatile Method statusSnapshot;
    private static volatile Method increment;

    private SystemSide() {
    }

    static void install(Instrumentation instrumentation) throws Exception {
        if (instrumentation == null) {
            throw new IllegalStateException("no Instrumentation");
        }

        publishHookClasses(instrumentation);

        ClassLoader system = ClassLoader.getSystemClassLoader();
        Class<?> registry = Class.forName("io.github.skydynamic.dontcrash.hook.Registry", true, system);

        record = registry.getMethod("record", String.class, String.class, String.class, Throwable.class);
        snapshot = registry.getMethod("snapshot");
        setActive = registry.getMethod("setActive", boolean.class);
        isActive = registry.getMethod("isActive");
        setStatus = registry.getMethod("setStatus", String.class, String.class);
        statusSnapshot = registry.getMethod("statusSnapshot");
        increment = registry.getMethod("increment", String.class);

        setActive.invoke(null, Boolean.TRUE);
        registryClass = registry;
        DcLog.info("Cross-loader registry ready (system side)");
    }

    private static void publishHookClasses(Instrumentation instrumentation) throws Exception {
        if (AgentAccess.active()) {
            DcLog.info("Agent jar is already available to the system class loader");
            return;
        }

        Path location = selfLocation();

        if (Files.isRegularFile(location)) {
            instrumentation.appendToSystemClassLoaderSearch(new JarFile(location.toFile()));
            DcLog.info("Published " + location.getFileName() + " to the system class loader");
            return;
        }

        openJavaLang(instrumentation);
        for (String className : io.github.skydynamic.dontcrash.hook.HookClasses.ALL) {
            defineIntoSystem(className);
        }
        DcLog.info("Defined " + io.github.skydynamic.dontcrash.hook.HookClasses.ALL.size()
                + " hook class(es) into the system class loader (development layout)");
    }

    private static void openJavaLang(Instrumentation instrumentation) throws Exception {
        Module javaBase = ModuleLayer.boot().findModule("java.base")
                .orElseThrow(() -> new IllegalStateException("java.base module not found"));
        instrumentation.redefineModule(javaBase, Set.of(), Map.of(),
                Map.of("java.lang", Set.of(SystemSide.class.getModule())), Set.of(), Map.of());
    }

    private static Class<?> defineIntoSystem(String className) throws Exception {
        ClassLoader system = ClassLoader.getSystemClassLoader();
        try {
            return Class.forName(className, false, system);
        } catch (ClassNotFoundException notYetDefined) {
        }

        byte[] bytes;
        try (InputStream in = SystemSide.class.getClassLoader()
                .getResourceAsStream(className.replace('.', '/') + ".class")) {
            if (in == null) {
                throw new IllegalStateException("hook class resource missing: " + className);
            }
            bytes = in.readAllBytes();
        }

        Method defineClass = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class,
                int.class, int.class);
        defineClass.setAccessible(true);
        return (Class<?>) defineClass.invoke(system, className, bytes, 0, bytes.length);
    }

    private static Path selfLocation() throws Exception {
        URI location = SystemSide.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        return Paths.get(location).toAbsolutePath().normalize();
    }

    public static boolean ready() {
        return registryClass != null;
    }

    public static void record(String phase, String modId, String detail, Throwable failure) {
        Method m = record;
        if (m == null) {
            return;
        }
        try {
            m.invoke(null, phase, modId, detail, failure);
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("unchecked")
    public static List<Object[]> snapshot() {
        Method m = snapshot;
        if (m == null) {
            return List.of();
        }
        try {
            return (List<Object[]>) m.invoke(null);
        } catch (Throwable t) {
            return List.of();
        }
    }

    public static void setStatus(String key, String value) {        Method m = setStatus;
        if (m == null) {
            return;
        }
        try {
            m.invoke(null, key, value);
        } catch (Throwable ignored) {
        }
    }

    public static String status(String key) {
        Method m = statusSnapshot;
        if (m == null) {
            return null;
        }
        try {
            String[] pairs = (String[]) m.invoke(null);
            for (int i = 0; i + 1 < pairs.length; i += 2) {
                if (key.equals(pairs[i])) {
                    return pairs[i + 1];
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void increment(String key) {
        Method m = increment;
        if (m == null) {
            return;
        }
        try {
            m.invoke(null, key);
        } catch (Throwable ignored) {
        }
    }

    public static boolean active() {
        Method m = isActive;
        if (m == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(m.invoke(null));
        } catch (Throwable t) {
            return false;
        }
    }
}
