package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import java.util.*;
import java.util.function.Function;

/** Expands a proven exact receiver without evaluating or removing its runtime effects. */
final class KnownReceiverInliner {
    private final Function<String, ClassNode> classes;
    KnownReceiverInliner(Function<String, ClassNode> classes) { this.classes = classes; }

    String expand(ClassNode callerOwner, MethodNode caller, MethodInsnNode call, int remainingGrowth) {
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter(Opcodes.ASM9) {
                @Override public SourceValue copyOperation(AbstractInsnNode insn, SourceValue value) { return value; }
            }).analyze(callerOwner.name, caller);
        } catch (AnalyzerException failure) { return "receiver dataflow could not be verified"; }
        Frame<SourceValue> frame = frames[caller.instructions.indexOf(call)];
        Type[] arguments = Type.getArgumentTypes(call.desc);
        if (frame == null || frame.getStackSize() != arguments.length + 1)
            return "call has an enclosing operand stack or is unreachable";
        SourceValue receiver = frame.getStack(0);
        if (receiver.insns.size() != 1) return "receiver has multiple possible allocations";
        AbstractInsnNode allocation = receiver.insns.iterator().next();
        if (!(allocation instanceof TypeInsnNode) || allocation.getOpcode() != Opcodes.NEW)
            return "receiver is not a proven non-null exact allocation";
        String actual = ((TypeInsnNode) allocation).desc;
        ClassNode type = classes.apply(actual);
        if (type == null) return "receiver class is unavailable";
        Set<String> visited = new HashSet<>();
        Resolved resolved = resolve(type, call.name, call.desc, visited);
        if (resolved == null) return "dynamic target could not be uniquely resolved";
        MethodNode body = resolved.method;
        if (!InlinePolicy.enabled(resolved.owner, body)) return "target excluded by inline policy";
        if ((body.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_STATIC)) != 0)
            return "target requires unsupported dispatch or monitor semantics";
        int budget = InlinePolicy.maxBodyInstructions();
        if (body.instructions.size() > budget || body.instructions.size() + arguments.length + 8 > remainingGrowth)
            return "inline instruction growth budget exceeded";
        if (!accessible(callerOwner, resolved.owner, body.access)) return "target is inaccessible from caller";
        for (AbstractInsnNode instruction : body.instructions) {
            if (instruction instanceof InvokeDynamicInsnNode || instruction instanceof LdcInsnNode
                    && (((LdcInsnNode) instruction).cst instanceof org.objectweb.asm.Handle
                    || ((LdcInsnNode) instruction).cst instanceof org.objectweb.asm.ConstantDynamic))
                return "caller-sensitive bootstrap is not movable";
            if (instruction instanceof MethodInsnNode) {
                MethodInsnNode invoked = (MethodInsnNode) instruction;
                if (invoked.getOpcode() == Opcodes.INVOKESPECIAL) return "special invocation cannot move to caller";
                ClassNode declaring = classes.apply(invoked.owner);
                MethodNode target = null;
                if (declaring != null && !declaring.name.startsWith("java/"))
                    for (MethodNode item : declaring.methods)
                        if (item.name.equals(invoked.name) && item.desc.equals(invoked.desc)) target = item;
                if (target == null || !accessible(callerOwner, declaring, target.access)
                        || new InstanceEffectAnalyzer(classes).analyze(declaring, target) == InstanceEffectAnalyzer.Effect.UNKNOWN)
                    return "nested call access or caller sensitivity cannot be proven";
            }
            if (instruction instanceof FieldInsnNode) {
                FieldInsnNode field = (FieldInsnNode) instruction;
                ClassNode declaring = classes.apply(field.owner);
                FieldNode definition = null;
                if (declaring != null) for (FieldNode candidate : declaring.fields)
                    if (candidate.name.equals(field.name) && candidate.desc.equals(field.desc)) definition = candidate;
                if (definition == null || !accessible(callerOwner, declaring, definition.access))
                    return "field access cannot move to caller";
            }
            if (instruction instanceof TypeInsnNode) {
                ClassNode referenced = classes.apply(((TypeInsnNode) instruction).desc);
                if (referenced == null || !accessible(callerOwner, referenced, Opcodes.ACC_PUBLIC))
                    return "type access cannot move to caller";
            }
        }
        if (body.tryCatchBlocks != null && !body.tryCatchBlocks.isEmpty())
            return "exception handler relocation is not yet supported";
        int base = caller.maxLocals;
        InsnList expansion = new InsnList();
        int[] slots = new int[arguments.length];
        int next = 1;
        for (int i = 0; i < arguments.length; i++) { slots[i] = next; next += arguments[i].getSize(); }
        for (int i = arguments.length - 1; i >= 0; i--)
            expansion.add(new VarInsnNode(arguments[i].getOpcode(Opcodes.ISTORE), base + slots[i]));
        expansion.add(new VarInsnNode(Opcodes.ASTORE, base));
        Map<LabelNode, LabelNode> labels = new IdentityHashMap<>();
        for (AbstractInsnNode instruction : body.instructions)
            if (instruction instanceof LabelNode) labels.put((LabelNode) instruction, new LabelNode());
        LabelNode end = new LabelNode();
        Type result = Type.getReturnType(body.desc);
        int resultSlot = base + Math.max(next, body.maxLocals);
        for (AbstractInsnNode instruction : body.instructions) {
            int opcode = instruction.getOpcode();
            if (instruction instanceof FrameNode || instruction instanceof LineNumberNode) continue;
            if (opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN) {
                if (opcode != Opcodes.RETURN)
                    expansion.add(new VarInsnNode(result.getOpcode(Opcodes.ISTORE), resultSlot));
                expansion.add(new JumpInsnNode(Opcodes.GOTO, end));
            } else {
                AbstractInsnNode copy = instruction.clone(labels);
                if (copy instanceof VarInsnNode) ((VarInsnNode) copy).var += base;
                else if (copy instanceof IincInsnNode) ((IincInsnNode) copy).var += base;
                expansion.add(copy);
            }
        }
        expansion.add(end);
        if (result.getSort() != Type.VOID)
            expansion.add(new VarInsnNode(result.getOpcode(Opcodes.ILOAD), resultSlot));
        caller.instructions.insertBefore(call, expansion);
        caller.instructions.remove(call);
        caller.maxLocals = resultSlot + Math.max(1, result.getSize());
        caller.maxStack = Math.max(caller.maxStack, body.maxStack + 2);
        return null;
    }

    private Resolved resolve(ClassNode type, String name, String descriptor, Set<String> visited) {
        if (type == null || !visited.add(type.name)) return null;
        for (MethodNode method : type.methods)
            if (method.name.equals(name) && method.desc.equals(descriptor)) return new Resolved(type, method);
        Resolved parent = resolve(classes.apply(type.superName), name, descriptor, visited);
        if (parent != null) return parent;
        Resolved match = null;
        for (String iface : type.interfaces) {
            Resolved candidate = resolve(classes.apply(iface), name, descriptor, visited);
            if (candidate != null) {
                if (match != null && !match.owner.name.equals(candidate.owner.name)) return null;
                match = candidate;
            }
        }
        return match;
    }
    private static boolean accessible(ClassNode caller, ClassNode target, int memberAccess) {
        if (caller.name.equals(target.name)) return true;
        boolean samePackage = packageName(caller.name).equals(packageName(target.name));
        if ((target.access & Opcodes.ACC_PUBLIC) == 0 && !samePackage) return false;
        if ((memberAccess & Opcodes.ACC_PRIVATE) != 0) return false;
        return (memberAccess & Opcodes.ACC_PUBLIC) != 0 || samePackage;
    }
    private static String packageName(String name) {
        int slash = name.lastIndexOf('/'); return slash < 0 ? "" : name.substring(0, slash);
    }
    private static final class Resolved {
        final ClassNode owner; final MethodNode method;
        Resolved(ClassNode owner, MethodNode method) { this.owner = owner; this.method = method; }
    }
}
