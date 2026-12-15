package io.github.skydynamic.dontcrash.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

// setup() runs before Fabric discovers mod jars, so a rename here changes this launch.
final class LoaderSetupTransformer implements ClassFileTransformer {
    private static final String TARGET = "net/fabricmc/loader/impl/FabricLoaderImpl";
    private static final String BRIDGE = "io/github/skydynamic/dontcrash/agent/AgentBridge";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        if (!TARGET.equals(className)) {
            return null;
        }
        try {
            byte[] injected = inject(classfileBuffer);
            if (injected != null) {
                AgentBridge.log("Loader setup hook installed");
            }
            return injected;
        } catch (Throwable t) {
            AgentBridge.log("Loader setup hook failed: " + t);
            return null;
        }
    }

    static byte[] inject(byte[] classfileBuffer) {
        ClassNode classNode = new ClassNode();
        new ClassReader(classfileBuffer).accept(classNode, 0);
        for (MethodNode method : classNode.methods) {
            if (!method.name.equals("setup") || !method.desc.equals("()V")) {
                continue;
            }
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call
                        && call.owner.equals(BRIDGE) && call.name.equals("onLoaderSetup")) {
                    return null;
                }
            }
            InsnList call = new InsnList();
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BRIDGE, "onLoaderSetup",
                    "(Ljava/lang/Object;)V", false));
            method.instructions.insert(call);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            classNode.accept(writer);
            return writer.toByteArray();
        }
        return null;
    }
}
