package io.github.skydynamic.dontcrash.patch;

import java.util.ArrayList;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

final class MethodWrapper {
    private MethodWrapper() {
    }

    static final class Result {
        final byte[] bytes;
        final boolean alreadyPatched;

        Result(byte[] bytes, boolean alreadyPatched) {
            this.bytes = bytes;
            this.alreadyPatched = alreadyPatched;
        }
    }

    static Result wrap(byte[] classBytes, String methodName, String methodDesc,
            String hookOwner, String hookName, String hookDesc, int[] pushedSlots) {
        ClassNode classNode = new ClassNode();
        new ClassReader(classBytes).accept(classNode, 0);

        MethodNode method = null;
        for (MethodNode candidate : classNode.methods) {
            if (candidate.name.equals(methodName) && candidate.desc.equals(methodDesc)) {
                method = candidate;
                break;
            }
        }

        if (method == null) {
            return null;
        }

        if (Type.getReturnType(methodDesc).getSort() != Type.VOID) {
            return null;
        }

        if (method.instructions == null || method.instructions.size() == 0) {
            return null;
        }

        if (isAlreadyPatched(method, hookOwner, hookName)) {
            return new Result(classBytes, true);
        }

        LabelNode start = new LabelNode();
        LabelNode end = new LabelNode();
        LabelNode handler = new LabelNode();

        method.instructions.insert(start);
        method.instructions.add(end);

        method.instructions.add(handler);
        for (int slot : pushedSlots) {
            method.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot));
        }

        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));

        if (method.tryCatchBlocks == null) {
            method.tryCatchBlocks = new ArrayList<>();
        }
        method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        // Retransformation cannot change locals, so the whole body is one protected region.
        // Frames are recomputed because exception edges merge the locals at every instruction.
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return "java/lang/Object";
            }
        };
        classNode.accept(writer);
        return new Result(writer.toByteArray(), false);
    }

    private static boolean isAlreadyPatched(MethodNode method, String hookOwner, String hookName) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call
                    && call.owner.equals(hookOwner) && call.name.equals(hookName)) {
                return true;
            }
        }
        return false;
    }
}
