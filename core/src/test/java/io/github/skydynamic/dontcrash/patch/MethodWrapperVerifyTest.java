package io.github.skydynamic.dontcrash.patch;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MethodWrapperVerifyTest {
    private static final String TARGET_CLASS = "net.fabricmc.loader.impl.FabricLoaderImpl";

    @Test
    void patchedLoaderClassPassesJvmVerification(@TempDir Path tmp) throws Exception {
        byte[] original = readClassBytes(TARGET_CLASS);

        MethodWrapper.Result result = MethodWrapper.wrap(original,
                "invokeEntrypoints",
                "(Ljava/lang/String;Ljava/lang/Class;Ljava/util/function/Consumer;)V",
                "io/github/skydynamic/dontcrash/hook/Registry",
                "onEntrypointStageFailure",
                "(Ljava/lang/Throwable;Ljava/lang/String;)V",
                new int[] {1});

        assertNotNull(result, "target method should be found in the loader jar");
        if (result.alreadyPatched) {
            return;
        }
        Files.write(tmp.resolve("patched.bin"), result.bytes);

        ClassLoader parent = getClass().getClassLoader();
        ClassLoader shadowing = new ClassLoader(parent) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!TARGET_CLASS.equals(name)) {
                    return super.loadClass(name, resolve);
                }
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    byte[] bytes = result.bytes;
                    loaded = defineClass(name, bytes, 0, bytes.length);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        };

        try {
            Class<?> patched = Class.forName(TARGET_CLASS, false, shadowing);
            patched.getDeclaredMethods();
        } catch (VerifyError error) {
            fail("patched FabricLoaderImpl fails verification: " + error.getMessage());
        }
    }

    private static byte[] readClassBytes(String internalName) throws Exception {
        String resource = internalName.replace('.', '/') + ".class";
        try (InputStream in = MethodWrapperVerifyTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "loader class resource not found: " + resource);
            return in.readAllBytes();
        }
    }
}
