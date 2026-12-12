package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import java.util.*;
import java.util.function.Function;

/** Whether suppressing an allocation also suppresses observable initialization/finalization. */
final class InstanceClassSafety {
    static boolean removable(ClassNode type, Function<String, ClassNode> classes) {
        return removable(type, classes, new HashSet<>());
    }
    private static boolean removable(ClassNode type, Function<String, ClassNode> classes, Set<String> visited) {
        if (type == null || !visited.add(type.name) || !type.interfaces.isEmpty()) return false;
        if ((type.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)) != 0) return false;
        for (MethodNode method : type.methods) {
            if (method.name.equals("finalize") && method.desc.equals("()V")) return false;
            if (!method.name.equals("<clinit>")) continue;
            if (!method.tryCatchBlocks.isEmpty()) return false;
            for (AbstractInsnNode instruction : method.instructions) {
                int opcode = instruction.getOpcode();
                if (opcode < 0 || opcode == Opcodes.RETURN || opcode == Opcodes.NOP) continue;
                if (instruction instanceof FieldInsnNode) {
                    FieldInsnNode field = (FieldInsnNode) instruction;
                    if (opcode != Opcodes.PUTSTATIC || !field.owner.equals(type.name)) return false;
                    FieldNode definition = null;
                    for (FieldNode candidate : type.fields)
                        if (candidate.name.equals(field.name) && candidate.desc.equals(field.desc)) definition = candidate;
                    if (definition == null || (definition.access & Opcodes.ACC_VOLATILE) != 0) return false;
                } else if (instruction instanceof LdcInsnNode) {
                    Object value = ((LdcInsnNode) instruction).cst;
                    if (!(value instanceof String || value instanceof Number)) return false;
                } else if (!(opcode >= Opcodes.ACONST_NULL && opcode <= Opcodes.SIPUSH)) {
                    // Reject operations that can throw, allocate, call out or branch.
                    return false;
                }
            }
        }
        if (type.superName == null || type.superName.equals("java/lang/Object")) return true;
        return removable(classes.apply(type.superName), classes, visited);
    }
    static MethodNode method(ClassNode type, String name, String desc, Function<String, ClassNode> classes) {
        Set<String> seen = new HashSet<>();
        while (type != null && seen.add(type.name)) {
            for (MethodNode method : type.methods)
                if (method.name.equals(name) && method.desc.equals(desc)) return method;
            type = classes.apply(type.superName);
        }
        return null;
    }
}
