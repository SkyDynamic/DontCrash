package io.github.skydynamic.dontcrash.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class AgentCoreTest {
    @Test
    void argumentUsesAbsolutePathAndQuotesSpaces() {
        assertEquals("-javaagent:" + Path.of("C:/mods/a.jar").toAbsolutePath().normalize(),
                AgentArgument.of(Path.of("C:/mods/a.jar")));
        String spaced = AgentArgument.of(Path.of("C:/my mods/a.jar"));
        assertTrue(spaced.contains("\""), spaced);
        assertTrue(spaced.startsWith("-javaagent:\""), spaced);
        assertTrue(spaced.endsWith("\""), spaced);
    }

    @Test
    void setupTransformerInsertsBridgeOnlyOnce() {
        byte[] original = fakeLoader();
        byte[] injected = LoaderSetupTransformer.inject(original);

        assertNotNull(injected);
        assertTrue(hasBridgeCall(injected));
        assertNull(LoaderSetupTransformer.inject(injected), "already injected bytes are left alone");
    }

    private static boolean hasBridgeCall(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call
                        && call.owner.equals("io/github/skydynamic/dontcrash/agent/AgentBridge")
                        && call.name.equals("onLoaderSetup")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] fakeLoader() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                "net/fabricmc/loader/impl/FabricLoaderImpl", null, "java/lang/Object", null);
        var method = writer.visitMethod(Opcodes.ACC_PRIVATE, "setup", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
