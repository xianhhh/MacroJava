package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import java.util.*;
import java.util.function.Function;

/** Conservative call-graph effect proof; unknown operations always remain at runtime. */
final class InstanceEffectAnalyzer {
    enum Effect { PURE, READ_SELF, WRITE_SELF, UNKNOWN }
    private final Function<String, ClassNode> classes;
    private final Set<String> active = new HashSet<>();
    private final Map<String, Effect> cache = new HashMap<>();
    InstanceEffectAnalyzer(Function<String, ClassNode> classes) { this.classes = classes; }

    Effect analyze(ClassNode owner, MethodNode method) {
        if (owner == null || method == null) return Effect.UNKNOWN;
        String key = owner.name + method.name + method.desc;
        if (cache.containsKey(key)) return cache.get(key);
        if (active.size() >= 32 || !active.add(key)) return Effect.UNKNOWN;
        Effect result;
        try { result = inspect(owner, method); } finally { active.remove(key); }
        cache.put(key, result);
        return result;
    }
    private Effect inspect(ClassNode owner, MethodNode method) {
        if ((method.access & (Opcodes.ACC_NATIVE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SYNCHRONIZED)) != 0
                || method.instructions.size() > 512 || !method.tryCatchBlocks.isEmpty()) return Effect.UNKNOWN;
        Frame<SourceValue>[] frames;
        try { frames = new Analyzer<>(new SourceInterpreter(Opcodes.ASM9) {
            @Override public SourceValue copyOperation(AbstractInsnNode insn, SourceValue value) {
                return insn.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) insn).var == 0
                        && (method.access & Opcodes.ACC_STATIC) == 0 ? super.copyOperation(insn, value) : value;
            }
        }).analyze(owner.name, method); }
        catch (AnalyzerException error) { return Effect.UNKNOWN; }
        Effect result = Effect.PURE;
        int position = 0;
        for (AbstractInsnNode instruction : method.instructions) {
            Frame<SourceValue> frame = frames[position++];
            if (frame == null) continue;
            int opcode = instruction.getOpcode();
            if (instruction instanceof FieldInsnNode) {
                FieldInsnNode field = (FieldInsnNode) instruction;
                if (opcode != Opcodes.GETFIELD && opcode != Opcodes.PUTFIELD) return Effect.UNKNOWN;
                ClassNode declaration = classes.apply(field.owner);
                FieldNode definition = null;
                if (declaration != null) for (FieldNode item : declaration.fields)
                    if (item.name.equals(field.name) && item.desc.equals(field.desc)) definition = item;
                if (definition == null || (definition.access & Opcodes.ACC_VOLATILE) != 0) return Effect.UNKNOWN;
                SourceValue receiver = frame.getStack(frame.getStackSize() - (opcode == Opcodes.PUTFIELD ? 2 : 1));
                if (!isThis(receiver) && !isFresh(receiver)) return Effect.UNKNOWN;
                if (isThis(receiver)) result = merge(result, opcode == Opcodes.PUTFIELD ? Effect.WRITE_SELF : Effect.READ_SELF);
            } else if (instruction instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) instruction;
                if (call.owner.equals("java/lang/Object") && call.name.equals("<init>") && call.desc.equals("()V")) continue;
                ClassNode target = classes.apply(call.owner);
                if (target == null || call.owner.startsWith("java/")) return Effect.UNKNOWN;
                MethodNode body = null;
                for (MethodNode candidate : target.methods)
                    if (candidate.name.equals(call.name) && candidate.desc.equals(call.desc)) body = candidate;
                if (body == null) return Effect.UNKNOWN;
                if (opcode != Opcodes.INVOKESTATIC) {
                    SourceValue receiver = frame.getStack(frame.getStackSize() - Type.getArgumentTypes(call.desc).length - 1);
                    if (!isThis(receiver) && !isFresh(receiver)) return Effect.UNKNOWN;
                    if (opcode != Opcodes.INVOKESPECIAL && (body.access & (Opcodes.ACC_FINAL | Opcodes.ACC_PRIVATE)) == 0
                            && (target.access & Opcodes.ACC_FINAL) == 0) return Effect.UNKNOWN;
                } else {
                    // Static helper initialization must not introduce hidden effects.
                    if (!target.name.equals(owner.name)) return Effect.UNKNOWN;
                }
                Effect nested = analyze(target, body);
                if (nested == Effect.UNKNOWN || opcode == Opcodes.INVOKESTATIC && nested != Effect.PURE) return Effect.UNKNOWN;
                result = merge(result, nested);
            } else if (opcode == Opcodes.NEW) {
                ClassNode allocated = classes.apply(((TypeInsnNode) instruction).desc);
                if (allocated == null || !"java/lang/Object".equals(allocated.superName)
                        || !allocated.interfaces.isEmpty() || allocated.methods.stream().anyMatch(m ->
                        m.name.equals("<clinit>") || m.name.equals("finalize"))) return Effect.UNKNOWN;
            } else if (opcode == Opcodes.NEWARRAY || opcode == Opcodes.ANEWARRAY) {
                // Fresh arrays are private to this evaluation until returned or stored on this.
            } else if (opcode == Opcodes.ARRAYLENGTH || opcode >= Opcodes.IALOAD && opcode <= Opcodes.SALOAD
                    || opcode >= Opcodes.IASTORE && opcode <= Opcodes.SASTORE) {
                int offset = opcode == Opcodes.ARRAYLENGTH ? 1 : opcode <= Opcodes.SALOAD ? 2 : 3;
                if (!isFresh(frame.getStack(frame.getStackSize() - offset))) return Effect.UNKNOWN;
            } else if (instruction instanceof TypeInsnNode || instruction instanceof InvokeDynamicInsnNode
                    || instruction instanceof MultiANewArrayInsnNode
                    || opcode == Opcodes.MONITORENTER || opcode == Opcodes.MONITOREXIT || opcode == Opcodes.ATHROW)
                return Effect.UNKNOWN;
        }
        return result;
    }
    private static boolean isFresh(SourceValue value) {
        if (value.insns.size() != 1) return false;
        int opcode = value.insns.iterator().next().getOpcode();
        return opcode == Opcodes.NEW || opcode == Opcodes.NEWARRAY || opcode == Opcodes.ANEWARRAY;
    }
    private static boolean isThis(SourceValue value) {
        if (value.insns.size() != 1) return false;
        AbstractInsnNode source = value.insns.iterator().next();
        return source instanceof VarInsnNode && source.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) source).var == 0;
    }
    private static Effect merge(Effect first, Effect second) {
        return first.ordinal() >= second.ordinal() ? first : second;
    }
}
