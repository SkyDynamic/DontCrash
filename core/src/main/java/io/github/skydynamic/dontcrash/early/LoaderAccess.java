package io.github.skydynamic.dontcrash.early;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

import io.github.skydynamic.dontcrash.util.DcLog;

final class LoaderAccess {
    private LoaderAccess() {
    }

    static void unlockGameLibraries() throws Exception {
        Object delegate = knotDelegate();
        Object provider = gameProvider();
        if (delegate == null || provider == null) {
            throw new IllegalStateException("Knot delegate or game provider unavailable");
        }

        Field miscField = findField(provider.getClass(), "miscGameLibraries");
        if (miscField == null) {
            throw new IllegalStateException("MinecraftGameProvider#miscGameLibraries not found");
        }

        @SuppressWarnings("unchecked")
        List<Path> libraries = (List<Path>) miscField.get(provider);
        if (libraries == null) {
            return;
        }

        Class<?> delegateClass = delegate.getClass();
        Method setAllowedPrefixes = findMethod(delegateClass, "setAllowedPrefixes", Path.class, String[].class);
        Method addCodeSource = findMethod(delegateClass, "addCodeSource", Path.class);
        if (setAllowedPrefixes == null || addCodeSource == null) {
            throw new IllegalStateException("KnotClassDelegate library API not found");
        }

        int unlocked = 0;
        for (Path library : libraries) {
            try {
                setAllowedPrefixes.invoke(delegate, library, (Object) new String[0]);
                addCodeSource.invoke(delegate, library);
                unlocked++;
            } catch (Throwable t) {
                DcLog.debug("Could not unlock library " + library + ": " + t);
            }
        }

        DcLog.info("Unlocked " + unlocked + "/" + libraries.size() + " game libraries on Knot");
    }

    private static Object knotDelegate() throws Exception {
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        if (contextLoader == null) {
            return null;
        }

        Method getDelegate = findMethod(contextLoader.getClass(), "getDelegate");
        if (getDelegate == null) {
            for (ClassLoader candidate = contextLoader; candidate != null; candidate = candidate.getParent()) {
                getDelegate = findMethod(candidate.getClass(), "getDelegate");
                if (getDelegate != null) {
                    contextLoader = candidate;
                    break;
                }
            }
        }

        if (getDelegate == null) {
            return null;
        }

        getDelegate.setAccessible(true);
        return getDelegate.invoke(contextLoader);
    }

    private static Object gameProvider() throws Exception {
        Object loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        Method getGameProvider = findMethod(loader.getClass(), "getGameProvider");
        if (getGameProvider == null) {
            return null;
        }
        getGameProvider.setAccessible(true);
        return getGameProvider.invoke(loader);
    }

    private static Field findField(Class<?> owner, String name) {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                Method method = c.getDeclaredMethod(name, params);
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
