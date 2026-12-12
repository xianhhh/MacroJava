package xh.xianhhh.asm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.io.InputStream;
import java.io.IOException;

/** Resolves explicit ReflectCall markers without loading or executing target classes. */
final class ReflectCallIntrinsic implements Opcodes {
    private static final String API = "xh/xianhhh/macro/ReflectCall";

    static void rewrite(ClassNode owner, Function<String, ClassNode> resolve) {
        Function<String, ClassNode> lookup = name -> {
            ClassNode node = resolve.apply(name);
            if (node != null) return node;
            // Read platform bytecode as data; never initialize a target class at build time.
            if (!name.startsWith("java/") && !name.startsWith("javax/")) return null;
            try (InputStream stream = ClassLoader.getSystemResourceAsStream(name + ".class")) {
                if (stream == null) return null;
                ClassNode platform = new ClassNode();
                new ClassReader(stream).accept(platform, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return platform;
            } catch (IOException e) { throw new ConstExprException("Cannot read platform class: " + name, e); }
        };
        for (MethodNode method : new ArrayList<>(owner.methods)) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) instruction;
                if (!API.equals(call.owner)) continue;
                rewrite(owner, method, call, lookup);
            }
        }
    }

    private static void rewrite(ClassNode owner, MethodNode method, MethodInsnNode call,
                                Function<String, ClassNode> resolve) {
        boolean construct = call.name.equals("newInstance");
        boolean invoke = construct || call.name.equals("invokeStaticMethod") || call.name.equals("invokeMethod");
        boolean write = call.name.equals("setStaticFieldValue") || call.name.equals("setFieldValue");
        boolean isStatic = construct || call.name.equals("invokeStaticMethod") || call.name.equals("getStaticFieldValue")
                || call.name.equals("setStaticFieldValue");
        String expected = construct ? "(Ljava/lang/Class;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;"
                : invoke ? (isStatic
                ? "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;"
                : "(Ljava/lang/Class;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/Object;")
                : write ? (isStatic ? "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/Object;)V"
                : "(Ljava/lang/Class;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)V")
                : (isStatic ? "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;"
                : "(Ljava/lang/Class;Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;");
        if (!invoke && !write && !call.name.equals("getStaticFieldValue") && !call.name.equals("getFieldValue")
                || call.getOpcode() != INVOKESTATIC || !expected.equals(call.desc))
            throw error(owner, method, "unsupported marker signature: " + call.name + call.desc);
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter()).analyze(owner.name, method);
        } catch (AnalyzerException e) {
            throw error(owner, method, "cannot analyze marker operands: " + e.getMessage());
        }
        Frame<SourceValue> frame = frames[method.instructions.indexOf(call)];
        if (frame == null) return; // Unreachable bytecode cannot execute a marker.
        int base = frame.getStackSize() - Type.getArgumentTypes(call.desc).length;
        LdcInsnNode classNode = literal(frame.getStack(base));
        LdcInsnNode nameNode = construct ? null : literal(frame.getStack(base + (isStatic ? 1 : 2)));
        LdcInsnNode descriptorNode = invoke ? literal(frame.getStack(base + (construct ? 1 : isStatic ? 2 : 3))) : null;
        if (classNode == null || !(classNode.cst instanceof Type)
                || ((Type) classNode.cst).getSort() != Type.OBJECT
                || !construct && (nameNode == null || !(nameNode.cst instanceof String))
                || invoke && (descriptorNode == null || !(descriptorNode.cst instanceof String)))
            throw error(owner, method, "class, name and method descriptor must be direct literals");
        String targetName = ((Type) classNode.cst).getInternalName();
        String name = construct ? "<init>" : (String) nameNode.cst;
        String descriptor = invoke ? (String) descriptorNode.cst : null;
        ClassNode target = targetName.equals(owner.name) ? owner : resolve.apply(targetName);
        if (target == null) throw error(owner, method, "unresolved class: " + targetName);
        if (construct) {
            if (!descriptor.startsWith("(") || !descriptor.endsWith(")V"))
                throw error(owner, method, "constructor descriptor must return void: " + descriptor);
            if ((target.access & (ACC_ABSTRACT | ACC_INTERFACE | ACC_ENUM)) != 0)
                throw error(owner, method, "cannot construct abstract, interface or enum class: " + targetName);
        }
        Member member = find(target, name, descriptor, invoke, resolve, new HashSet<>());
        if (member == null || !construct && name.startsWith("<"))
            throw error(owner, method, "unresolved member: " + targetName + "." + name + (invoke ? descriptor : ""));
        if (!construct && ((member.access & ACC_STATIC) == 0) == isStatic)
            throw error(owner, method, "static/instance mismatch: " + name);
        if (write && (member.access & ACC_FINAL) != 0)
            throw error(owner, method, "cannot write final field: " + member.owner.name + "." + name);
        // Cross-package protected receiver constraints require additional type proof.
        if (checkAccessible() && !accessible(owner, member.owner, member.access))
            throw error(owner, method, "member is not accessible from caller: " + member.owner.name + "." + name);
        if (invoke && (member.owner.access & ACC_INTERFACE) != 0 && (member.access & ACC_PRIVATE) != 0)
            throw error(owner, method, "private interface methods are not supported: " + name);
        InsnList code = new InsnList();
        int argsSlot = method.maxLocals;
        int receiverSlot = argsSlot + 1;
        if (invoke || write) code.add(new VarInsnNode(ASTORE, argsSlot));
        if (!isStatic) code.add(new VarInsnNode(ASTORE, receiverSlot));
        if (invoke) {
            Type[] args = Type.getArgumentTypes(member.desc);
            LabelNode invalid = new LabelNode();
            LabelNode ready = new LabelNode();
            code.add(new VarInsnNode(ALOAD, argsSlot));
            code.add(new JumpInsnNode(IFNULL, args.length == 0 ? ready : invalid));
            code.add(new VarInsnNode(ALOAD, argsSlot));
            code.add(new InsnNode(ARRAYLENGTH));
            code.add(new LdcInsnNode(args.length));
            code.add(new JumpInsnNode(IF_ICMPNE, invalid));
            code.add(ready);
            for (int i = 0; i < args.length; i++) {
                code.add(new VarInsnNode(ALOAD, argsSlot));
                code.add(new LdcInsnNode(i));
                code.add(new InsnNode(AALOAD));
                code.add(new VarInsnNode(ASTORE, receiverSlot + 1 + i));
                ReflectCallTransformer.checkValue(code, args[i], receiverSlot + 1 + i, invalid);
            }
            if (construct) {
                code.add(new TypeInsnNode(NEW, targetName));
                code.add(new InsnNode(DUP));
            } else loadReceiver(code, targetName, receiverSlot, isStatic);
            for (int i = 0; i < args.length; i++)
                ReflectCallTransformer.loadValue(code, args[i], receiverSlot + 1 + i);
            boolean itf = (member.owner.access & ACC_INTERFACE) != 0;
            code.add(new MethodInsnNode(construct ? INVOKESPECIAL : isStatic ? INVOKESTATIC : itf ? INVOKEINTERFACE : INVOKEVIRTUAL,
                    member.owner.name, name, member.desc, itf));
            Type returns = Type.getReturnType(member.desc);
            if (!construct) {
                if (returns.getSort() == Type.VOID) code.add(new InsnNode(ACONST_NULL));
                else ReflectCallTransformer.box(code, returns);
            }
            LabelNode done = new LabelNode();
            code.add(new JumpInsnNode(GOTO, done));
            code.add(invalid);
            code.add(new TypeInsnNode(NEW, "java/lang/IllegalArgumentException"));
            code.add(new InsnNode(DUP));
            code.add(new LdcInsnNode("ReflectCall argument count or type mismatch: " + name));
            code.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>", "(Ljava/lang/String;)V", false));
            code.add(new InsnNode(ATHROW));
            code.add(done);
            method.maxLocals = receiverSlot + 1 + args.length;
        } else if (write) {
            Type fieldType = Type.getType(member.desc);
            LabelNode invalid = new LabelNode();
            LabelNode done = new LabelNode();
            ReflectCallTransformer.checkValue(code, fieldType, argsSlot, invalid);
            loadReceiver(code, targetName, receiverSlot, isStatic);
            ReflectCallTransformer.loadValue(code, fieldType, argsSlot);
            code.add(new FieldInsnNode(isStatic ? PUTSTATIC : PUTFIELD, member.owner.name, name, member.desc));
            code.add(new JumpInsnNode(GOTO, done));
            code.add(invalid);
            code.add(new TypeInsnNode(NEW, "java/lang/IllegalArgumentException"));
            code.add(new InsnNode(DUP));
            code.add(new LdcInsnNode("ReflectCall field value type mismatch: " + name));
            code.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/IllegalArgumentException", "<init>", "(Ljava/lang/String;)V", false));
            code.add(new InsnNode(ATHROW));
            code.add(done);
            method.maxLocals = receiverSlot + 1;
        } else {
            loadReceiver(code, targetName, receiverSlot, isStatic);
            code.add(new FieldInsnNode(isStatic ? GETSTATIC : GETFIELD, member.owner.name, name, member.desc));
            ReflectCallTransformer.box(code, Type.getType(member.desc));
            method.maxLocals = receiverSlot + 1;
        }
        method.instructions.remove(classNode);
        if (nameNode != null) method.instructions.remove(nameNode);
        if (descriptorNode != null) method.instructions.remove(descriptorNode);
        method.instructions.insertBefore(call, code);
        method.instructions.remove(call);
        int argumentSlots = 0;
        if (invoke) for (Type argument : Type.getArgumentTypes(member.desc)) argumentSlots += argument.getSize();
        // A later analyzer runs before COMPUTE_MAXS writes the class.
        method.maxStack += Math.max(16, argumentSlots + 4);
    }

    private static void loadReceiver(InsnList code, String owner, int slot, boolean isStatic) {
        if (isStatic) return;
        code.add(new VarInsnNode(ALOAD, slot));
        code.add(new TypeInsnNode(CHECKCAST, owner));
    }

    private static boolean checkAccessible() {
        String value = System.getProperty("xh.xianhhh.constexpr.checkAccessible");
        if (value == null || value.trim().isEmpty() || "true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new ConstExprException("System property xh.xianhhh.constexpr.checkAccessible must be true or false: " + value);
    }

    private static boolean accessible(ClassNode caller, ClassNode owner, int access) {
        if (caller.name.equals(owner.name)) return true;
        if ((access & ACC_PRIVATE) != 0) return false;
        boolean samePackage = packageName(caller.name).equals(packageName(owner.name));
        return ((owner.access & ACC_PUBLIC) != 0 || samePackage) && ((access & ACC_PUBLIC) != 0 || samePackage);
    }

    private static String packageName(String name) { return name.substring(0, name.lastIndexOf('/') + 1); }

    private static LdcInsnNode literal(SourceValue value) {
        if (value.insns.size() != 1) return null;
        AbstractInsnNode source = value.insns.iterator().next();
        return source instanceof LdcInsnNode ? (LdcInsnNode) source : null;
    }

    private static Member find(ClassNode owner, String name, String desc, boolean method,
                               Function<String, ClassNode> resolve, Set<String> seen) {
        if (!seen.add(owner.name)) return null;
        if (method) {
            for (MethodNode candidate : owner.methods)
                if (candidate.name.equals(name) && candidate.desc.equals(desc))
                    return new Member(owner, candidate.access, candidate.desc);
        } else {
            for (FieldNode candidate : owner.fields)
                if (candidate.name.equals(name)) return new Member(owner, candidate.access, candidate.desc);
        }
        // Constructors belong to their declaring class and are never inherited.
        if (method && name.equals("<init>")) return null;
        ArrayList<String> parents = new ArrayList<>();
        if (!method) parents.addAll(owner.interfaces);
        if (owner.superName != null) parents.add(owner.superName);
        if (method) parents.addAll(owner.interfaces);
        for (String parent : parents) {
            ClassNode node = resolve.apply(parent);
            if (node == null) continue;
            Member found = find(node, name, desc, method, resolve, seen);
            if (found != null) return found;
        }
        return null;
    }

    private static ConstExprException error(ClassNode owner, MethodNode method, String message) {
        return new ConstExprException("ReflectCall in " + owner.name + "." + method.name + ": " + message);
    }

    private static final class Member {
        final ClassNode owner;
        final int access;
        final String desc;
        Member(ClassNode owner, int access, String desc) { this.owner = owner; this.access = access; this.desc = desc; }
    }
}
