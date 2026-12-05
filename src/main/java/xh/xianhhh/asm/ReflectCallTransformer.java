package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Same-class reflection fast paths. Lookup and unsupported cases retain JDK semantics. */
final class ReflectCallTransformer implements Opcodes {
    private ReflectCallTransformer() { }

    static void rewrite(ClassNode owner) {
        // Interface private/static invocation rules differ from class invocation rules.
        if ((owner.access & ACC_INTERFACE) != 0) return;
        Map<String, MethodNode> bridges = new LinkedHashMap<>();
        for (MethodNode method : new ArrayList<>(owner.methods)) {
            if (method.name.startsWith("$macroJava$reflect$")) continue;
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.getOpcode() != INVOKEVIRTUAL || !supported(call)) continue;
                String key = call.owner + "." + call.name + call.desc;
                MethodNode bridge = bridges.get(key);
                if (bridge == null) {
                    String name = "$macroJava$reflect$" + bridges.size();
                    while (hasName(owner, name)) name += "$";
                    bridge = bridge(owner, name, call);
                    bridges.put(key, bridge);
                    owner.methods.add(bridge);
                }
                method.instructions.set(call, new MethodInsnNode(INVOKESTATIC, owner.name,
                        bridge.name, bridge.desc, false));
            }
        }
    }

    private static boolean hasName(ClassNode owner, String name) {
        for (MethodNode method : owner.methods) if (method.name.equals(name)) return true;
        return false;
    }

    private static boolean supported(MethodInsnNode call) {
        if (call.owner.equals("java/lang/reflect/Method"))
            return call.name.equals("invoke") && call.desc.equals(
                    "(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;");
        if (!call.owner.equals("java/lang/reflect/Field")) return false;
        if (call.name.equals("get") && call.desc.equals("(Ljava/lang/Object;)Ljava/lang/Object;")) return true;
        if (call.name.equals("set") && call.desc.equals("(Ljava/lang/Object;Ljava/lang/Object;)V")) return true;
        String[] suffixes = {"Boolean", "Byte", "Char", "Short", "Int", "Long", "Float", "Double"};
        String[] descriptors = {"Z", "B", "C", "S", "I", "J", "F", "D"};
        for (int i = 0; i < suffixes.length; i++) {
            if (call.name.equals("get" + suffixes[i])
                    && call.desc.equals("(Ljava/lang/Object;)" + descriptors[i])) return true;
            if (call.name.equals("set" + suffixes[i])
                    && call.desc.equals("(Ljava/lang/Object;" + descriptors[i] + ")V")) return true;
        }
        return false;
    }

    private static MethodNode bridge(ClassNode owner, String name, MethodInsnNode call) {
        MethodNode result = new MethodNode(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, name,
                "(L" + call.owner + ";" + call.desc.substring(1), null, null);
        InsnList code = result.instructions;
        LabelNode fallback = new LabelNode();
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new JumpInsnNode(IFNULL, fallback));
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, call.owner, "getDeclaringClass", "()Ljava/lang/Class;", false));
        code.add(new LdcInsnNode(Type.getObjectType(owner.name)));
        code.add(new JumpInsnNode(IF_ACMPNE, fallback));
        boolean invoke = call.owner.equals("java/lang/reflect/Method");
        int count = 0;
        if (invoke) {
            for (MethodNode target : new ArrayList<>(owner.methods)) {
                if (count >= 32) break;
                if (target.name.startsWith("<") || target.name.startsWith("$macroJava$")) continue;
                if (Type.getArgumentTypes(target.desc).length > 16) continue;
                methodCase(owner, result, call, target);
                count++;
            }
        } else {
            for (FieldNode target : owner.fields) {
                if (count >= 64) break;
                if (fieldCase(owner, result, call, target)) count++;
            }
        }
        code.add(fallback);
        code.add(new VarInsnNode(ALOAD, 0));
        int slot = 1;
        for (Type arg : Type.getArgumentTypes(call.desc)) {
            code.add(new VarInsnNode(arg.getOpcode(ILOAD), slot));
            slot += arg.getSize();
        }
        code.add(new MethodInsnNode(INVOKEVIRTUAL, call.owner, call.name, call.desc, false));
        code.add(new InsnNode(Type.getReturnType(call.desc).getOpcode(IRETURN)));
        return result;
    }

    private static void nameCheck(InsnList code, MethodInsnNode call, String name, LabelNode next) {
        code.add(new LdcInsnNode(name));
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, call.owner, "getName", "()Ljava/lang/String;", false));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(IFEQ, next));
    }

    private static void receiverCheck(InsnList code, ClassNode owner, MethodInsnNode call,
                                      boolean isStatic, LabelNode next) {
        if (!isStatic) {
            code.add(new VarInsnNode(ALOAD, 1));
            code.add(new TypeInsnNode(INSTANCEOF, owner.name));
            code.add(new JumpInsnNode(IFEQ, next));
        }
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(isStatic ? new InsnNode(ACONST_NULL) : new VarInsnNode(ALOAD, 1));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, call.owner, "canAccess", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(IFEQ, next));
    }

    private static void receiver(InsnList code, ClassNode owner, boolean isStatic) {
        if (isStatic) return;
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(new TypeInsnNode(CHECKCAST, owner.name));
    }

    private static boolean fieldCase(ClassNode owner, MethodNode bridge, MethodInsnNode call, FieldNode field) {
        boolean set = call.name.startsWith("set");
        if (set && (field.access & ACC_FINAL) != 0) return false;
        Type fieldType = Type.getType(field.desc);
        Type valueType = set ? Type.getArgumentTypes(call.desc)[1] : Type.getReturnType(call.desc);
        boolean generic = valueType.equals(Type.getType(Object.class));
        if (!generic && !(set ? widens(valueType, fieldType) : widens(fieldType, valueType))) return false;
        InsnList code = bridge.instructions;
        LabelNode next = new LabelNode();
        nameCheck(code, call, field.name, next);
        boolean isStatic = (field.access & ACC_STATIC) != 0;
        receiverCheck(code, owner, call, isStatic, next);
        if (set && generic) checkValue(code, fieldType, 2, next);
        receiver(code, owner, isStatic);
        if (set) {
            if (generic) loadValue(code, fieldType, 2);
            else {
                code.add(new VarInsnNode(valueType.getOpcode(ILOAD), 2));
                convert(code, valueType, fieldType);
            }
            code.add(new FieldInsnNode(isStatic ? PUTSTATIC : PUTFIELD, owner.name, field.name, field.desc));
            code.add(new InsnNode(RETURN));
        } else {
            code.add(new FieldInsnNode(isStatic ? GETSTATIC : GETFIELD, owner.name, field.name, field.desc));
            if (generic) box(code, fieldType);
            else convert(code, fieldType, valueType);
            code.add(new InsnNode(valueType.getOpcode(IRETURN)));
        }
        code.add(next);
        return true;
    }

    private static void methodCase(ClassNode owner, MethodNode bridge, MethodInsnNode call, MethodNode target) {
        InsnList code = bridge.instructions;
        LabelNode next = new LabelNode();
        nameCheck(code, call, target.name, next);
        // Return type participates in Method identity (including compiler-generated bridges).
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, call.owner, "getReturnType", "()Ljava/lang/Class;", false));
        classLiteral(code, Type.getReturnType(target.desc));
        code.add(new JumpInsnNode(IF_ACMPNE, next));
        Type[] args = Type.getArgumentTypes(target.desc);
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, call.owner, "getParameterTypes", "()[Ljava/lang/Class;", false));
        code.add(new VarInsnNode(ASTORE, 3));
        code.add(new VarInsnNode(ALOAD, 3));
        code.add(new InsnNode(ARRAYLENGTH));
        code.add(new LdcInsnNode(args.length));
        code.add(new JumpInsnNode(IF_ICMPNE, next));
        for (int i = 0; i < args.length; i++) {
            code.add(new VarInsnNode(ALOAD, 3));
            code.add(new LdcInsnNode(i));
            code.add(new InsnNode(AALOAD));
            classLiteral(code, args[i]);
            code.add(new JumpInsnNode(IF_ACMPNE, next));
        }
        boolean isStatic = (target.access & ACC_STATIC) != 0;
        receiverCheck(code, owner, call, isStatic, next);
        LabelNode argumentsReady = new LabelNode();
        code.add(new VarInsnNode(ALOAD, 2));
        code.add(new JumpInsnNode(IFNULL, args.length == 0 ? argumentsReady : next));
        code.add(new VarInsnNode(ALOAD, 2));
        code.add(new InsnNode(ARRAYLENGTH));
        code.add(new LdcInsnNode(args.length));
        code.add(new JumpInsnNode(IF_ICMPNE, next));
        code.add(argumentsReady);
        for (int i = 0; i < args.length; i++) {
            code.add(new VarInsnNode(ALOAD, 2));
            code.add(new LdcInsnNode(i));
            code.add(new InsnNode(AALOAD));
            code.add(new VarInsnNode(ASTORE, 4 + i));
            checkValue(code, args[i], 4 + i, next);
        }
        receiver(code, owner, isStatic);
        for (int i = 0; i < args.length; i++) loadValue(code, args[i], 4 + i);
        LabelNode start = new LabelNode();
        LabelNode end = new LabelNode();
        LabelNode handler = new LabelNode();
        code.add(start);
        code.add(new MethodInsnNode(isStatic ? INVOKESTATIC : INVOKEVIRTUAL, owner.name, target.name, target.desc, false));
        code.add(end);
        Type returns = Type.getReturnType(target.desc);
        if (returns.getSort() == Type.VOID) code.add(new InsnNode(ACONST_NULL));
        else box(code, returns);
        code.add(new InsnNode(ARETURN));
        code.add(handler);
        code.add(new VarInsnNode(ASTORE, 3));
        code.add(new TypeInsnNode(NEW, "java/lang/reflect/InvocationTargetException"));
        code.add(new InsnNode(DUP));
        code.add(new VarInsnNode(ALOAD, 3));
        code.add(new MethodInsnNode(INVOKESPECIAL, "java/lang/reflect/InvocationTargetException", "<init>", "(Ljava/lang/Throwable;)V", false));
        code.add(new InsnNode(ATHROW));
        bridge.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        code.add(next);
    }

    private static boolean primitive(Type type) { return type.getSort() >= Type.BOOLEAN && type.getSort() <= Type.DOUBLE; }

    private static String wrapper(Type type) {
        switch (type.getSort()) {
            case Type.BOOLEAN: return "java/lang/Boolean";
            case Type.BYTE: return "java/lang/Byte";
            case Type.CHAR: return "java/lang/Character";
            case Type.SHORT: return "java/lang/Short";
            case Type.INT: return "java/lang/Integer";
            case Type.LONG: return "java/lang/Long";
            case Type.FLOAT: return "java/lang/Float";
            case Type.DOUBLE: return "java/lang/Double";
            default: throw new IllegalArgumentException(type.toString());
        }
    }

    private static boolean widens(Type from, Type to) {
        if (from.equals(to)) return true;
        if (!primitive(from) || !primitive(to) || from.getSort() == Type.BOOLEAN || to.getSort() == Type.BOOLEAN) return false;
        String allowed;
        switch (from.getSort()) {
            case Type.BYTE: allowed = "SIJFD"; break;
            case Type.SHORT: case Type.CHAR: allowed = "IJFD"; break;
            case Type.INT: allowed = "JFD"; break;
            case Type.LONG: allowed = "FD"; break;
            case Type.FLOAT: allowed = "D"; break;
            default: allowed = "";
        }
        return allowed.contains(to.getDescriptor());
    }

    static void checkValue(InsnList code, Type type, int slot, LabelNode next) {
        LabelNode ok = new LabelNode();
        if (!primitive(type)) {
            code.add(new VarInsnNode(ALOAD, slot));
            code.add(new JumpInsnNode(IFNULL, ok));
            code.add(new VarInsnNode(ALOAD, slot));
            code.add(new TypeInsnNode(INSTANCEOF, type.getInternalName()));
            code.add(new JumpInsnNode(IFEQ, next));
        } else {
            for (Type from : new Type[] {Type.BOOLEAN_TYPE, Type.BYTE_TYPE, Type.CHAR_TYPE, Type.SHORT_TYPE,
                    Type.INT_TYPE, Type.LONG_TYPE, Type.FLOAT_TYPE, Type.DOUBLE_TYPE}) {
                if (!widens(from, type)) continue;
                code.add(new VarInsnNode(ALOAD, slot));
                code.add(new TypeInsnNode(INSTANCEOF, wrapper(from)));
                code.add(new JumpInsnNode(IFNE, ok));
            }
            code.add(new JumpInsnNode(GOTO, next));
        }
        code.add(ok);
    }

    static void loadValue(InsnList code, Type type, int slot) {
        code.add(new VarInsnNode(ALOAD, slot));
        if (!primitive(type)) {
            code.add(new TypeInsnNode(CHECKCAST, type.getInternalName()));
            return;
        }
        if (type.getSort() != Type.BOOLEAN && type.getSort() != Type.CHAR && type.getSort() != Type.BYTE) {
            // Character is not a Number, but can widen to int/long/float/double.
            LabelNode number = new LabelNode();
            LabelNode done = new LabelNode();
            code.add(new TypeInsnNode(INSTANCEOF, "java/lang/Character"));
            code.add(new JumpInsnNode(IFEQ, number));
            code.add(new VarInsnNode(ALOAD, slot));
            code.add(new TypeInsnNode(CHECKCAST, "java/lang/Character"));
            code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Character", "charValue", "()C", false));
            convert(code, Type.CHAR_TYPE, type);
            code.add(new JumpInsnNode(GOTO, done));
            code.add(number);
            code.add(new VarInsnNode(ALOAD, slot));
            code.add(new TypeInsnNode(CHECKCAST, "java/lang/Number"));
            code.add(new MethodInsnNode(INVOKEVIRTUAL, "java/lang/Number", type.getClassName() + "Value", "()" + type.getDescriptor(), false));
            code.add(done);
        } else {
            String wrapper = wrapper(type);
            code.add(new TypeInsnNode(CHECKCAST, wrapper));
            code.add(new MethodInsnNode(INVOKEVIRTUAL, wrapper, type.getClassName() + "Value", "()" + type.getDescriptor(), false));
        }
    }

    private static void convert(InsnList code, Type from, Type to) {
        int f = from.getSort(), t = to.getSort();
        if (f <= Type.INT && t <= Type.INT || f == t) return;
        int opcode = f <= Type.INT ? (t == Type.LONG ? I2L : t == Type.FLOAT ? I2F : I2D)
                : f == Type.LONG ? (t == Type.FLOAT ? L2F : L2D) : F2D;
        code.add(new InsnNode(opcode));
    }

    static void box(InsnList code, Type type) {
        if (!primitive(type)) return;
        String wrapper = wrapper(type);
        code.add(new MethodInsnNode(INVOKESTATIC, wrapper, "valueOf", "(" + type.getDescriptor() + ")L" + wrapper + ";", false));
    }

    private static void classLiteral(InsnList code, Type type) {
        if (primitive(type) || type.getSort() == Type.VOID) {
            code.add(new FieldInsnNode(GETSTATIC, type.getSort() == Type.VOID ? "java/lang/Void" : wrapper(type), "TYPE", "Ljava/lang/Class;"));
        } else code.add(new LdcInsnNode(type));
    }
}
