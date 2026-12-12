package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Symbolic reflection over constant field metadata; never loads a target class. */
final class ConstExprReflectiveField {
    static final class Handle {
        final ClassNode owner;
        final FieldNode field;
        boolean accessible;
        Handle(ClassNode owner, FieldNode field) { this.owner = owner; this.field = field; }
    }

    private ConstExprReflectiveField() { }

    static boolean supports(MethodInsnNode call, ConstExprValue receiver) {
        return "java/lang/Class".equals(call.owner) && receiver != null && receiver.value instanceof Type
                && ("getDeclaredField".equals(call.name) || "getField".equals(call.name))
                || receiver != null && receiver.value instanceof Handle;
    }

    static ConstExprValue invoke(MethodInsnNode call, ConstExprValue receiver, List<ConstExprValue> args,
                                 String caller, Function<String, ClassNode> resolve) {
        if (receiver.value instanceof Type) {
            if (!"(Ljava/lang/String;)Ljava/lang/reflect/Field;".equals(call.desc)
                    || args.size() != 1 || !(args.get(0).value instanceof String))
                throw unsupported("nonconstant field name");
            Type type = (Type) receiver.value;
            if (type.getSort() != Type.OBJECT) throw unsupported("non-object class literal");
            Handle handle = find(type.getInternalName(), (String) args.get(0).value,
                    "getField".equals(call.name), resolve, new HashSet<String>());
            if (handle == null) throw unsupported("field metadata unavailable: " + type + "." + args.get(0).value);
            return new ConstExprValue("Ljava/lang/reflect/Field;", handle);
        }
        Handle handle = (Handle) receiver.value;
        if ("setAccessible".equals(call.name) && "(Z)V".equals(call.desc)) {
            Object flag = args.get(0).value;
            handle.accessible = Boolean.TRUE.equals(flag) || flag instanceof Number && ((Number) flag).intValue() != 0;
            return null;
        }
        FieldNode field = handle.field;
        if (!readDescriptor(call.name).equals(call.desc)) throw unsupported("unsupported field operation: " + call.name);
        if (!handle.accessible && !canAccess(handle, caller)) throw unsupported("inaccessible field: " + field.name);
        if ((field.access & (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)) != (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)
                || field.value == null) throw unsupported("field is not a class-file constant: " + field.name);
        if (!safeInitialization(handle.owner, resolve, new HashSet<String>()))
            throw unsupported("field owner has runtime initialization: " + handle.owner.name);
        Type from = Type.getType(field.desc);
        Object value = field.value;
        if ("get".equals(call.name)) {
            switch (field.desc) {
                case "Z": return new ConstExprValue("Ljava/lang/Boolean;", ((Number) value).intValue() != 0);
                case "B": return new ConstExprValue("Ljava/lang/Byte;", ((Number) value).byteValue());
                case "C": return new ConstExprValue("Ljava/lang/Character;", (char) ((Number) value).intValue());
                case "S": return new ConstExprValue("Ljava/lang/Short;", ((Number) value).shortValue());
                case "I": return new ConstExprValue("Ljava/lang/Integer;", value);
                case "J": return new ConstExprValue("Ljava/lang/Long;", value);
                case "F": return new ConstExprValue("Ljava/lang/Float;", value);
                case "D": return new ConstExprValue("Ljava/lang/Double;", value);
                default: return new ConstExprValue(field.desc, value);
            }
        }
        Type to = Type.getReturnType(call.desc);
        if (!widens(from, to)) throw unsupported("invalid primitive field conversion");
        Number number = (Number) value;
        switch (to.getSort()) {
            case Type.LONG: return new ConstExprValue("J", number.longValue());
            case Type.FLOAT: return new ConstExprValue("F", number.floatValue());
            case Type.DOUBLE: return new ConstExprValue("D", number.doubleValue());
            default: return new ConstExprValue(to.getDescriptor(), number.intValue());
        }
    }

    private static String readDescriptor(String name) {
        String suffix;
        switch (name) {
            case "get": suffix = "Ljava/lang/Object;"; break;
            case "getBoolean": suffix = "Z"; break;
            case "getByte": suffix = "B"; break;
            case "getChar": suffix = "C"; break;
            case "getShort": suffix = "S"; break;
            case "getInt": suffix = "I"; break;
            case "getLong": suffix = "J"; break;
            case "getFloat": suffix = "F"; break;
            case "getDouble": suffix = "D"; break;
            default: return "";
        }
        return "(Ljava/lang/Object;)" + suffix;
    }

    private static Handle find(String name, String field, boolean inherited, Function<String, ClassNode> resolve, Set<String> seen) {
        if (!seen.add(name) || name.startsWith("java/") || name.startsWith("javax/")) return null;
        ClassNode node = resolve.apply(name);
        if (node == null) return null;
        for (FieldNode f : node.fields)
            if (field.equals(f.name) && (!inherited || (f.access & Opcodes.ACC_PUBLIC) != 0)) return new Handle(node, f);
        if (!inherited) return null;
        for (String parent : node.interfaces) {
            Handle found = find(parent, field, true, resolve, seen);
            if (found != null) return found;
        }
        return node.superName == null ? null : find(node.superName, field, true, resolve, seen);
    }

    private static boolean safeInitialization(ClassNode owner, Function<String, ClassNode> resolve, Set<String> seen) {
        if (!seen.add(owner.name)) return false;
        for (MethodNode method : owner.methods) if ("<clinit>".equals(method.name)) return false;
        if (owner.superName == null || "java/lang/Object".equals(owner.superName)) return true;
        ClassNode parent = resolve.apply(owner.superName);
        return parent != null && safeInitialization(parent, resolve, seen);
    }

    private static boolean canAccess(Handle handle, String caller) {
        if (handle.owner.name.equals(caller)) return true;
        if ((handle.field.access & Opcodes.ACC_PRIVATE) != 0 || caller == null) return false;
        boolean samePackage = packageName(caller).equals(packageName(handle.owner.name));
        return ((handle.owner.access & Opcodes.ACC_PUBLIC) != 0 || samePackage)
                && ((handle.field.access & Opcodes.ACC_PUBLIC) != 0 || samePackage);
    }

    private static String packageName(String name) { return name.substring(0, name.lastIndexOf('/') + 1); }

    private static boolean widens(Type from, Type to) {
        if (from.equals(to)) return true;
        String allowed;
        switch (from.getSort()) {
            case Type.BYTE: allowed = "SIJFD"; break;
            case Type.SHORT: case Type.CHAR: allowed = "IJFD"; break;
            case Type.INT: allowed = "JFD"; break;
            case Type.LONG: allowed = "FD"; break;
            case Type.FLOAT: allowed = "D"; break;
            default: return false;
        }
        return allowed.contains(to.getDescriptor());
    }

    private static ConstExprException unsupported(String detail) {
        return new ConstExprException("Cannot fold reflective field read: " + detail);
    }
}
