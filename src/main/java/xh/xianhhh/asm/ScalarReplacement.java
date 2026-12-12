package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import java.util.*;
import java.util.function.Function;

/** Field locals for fresh objects whose identity never reaches an observable operation. */
final class ScalarReplacement {
    private final Function<String, ClassNode> classes;
    private final ConstExprMethodEvaluator evaluator;
    ScalarReplacement(Function<String, ClassNode> classes, ConstExprMethodEvaluator evaluator) {
        this.classes = classes; this.evaluator = evaluator;
    }
    int apply(String owner, MethodNode method) {
        // A bytecode allocation inside a loop can represent several live runtime objects.
        // Until loop-sensitive allocation identities are modeled, retain those objects.
        for (AbstractInsnNode instruction : method.instructions) {
            int position = method.instructions.indexOf(instruction);
            if (instruction instanceof JumpInsnNode
                    && method.instructions.indexOf(((JumpInsnNode) instruction).label) <= position) return 0;
            if (instruction instanceof TableSwitchInsnNode || instruction instanceof LookupSwitchInsnNode) return 0;
        }
        Uses uses = new Uses();
        Frame<SourceValue>[] frames;
        AbstractInsnNode[] original = method.instructions.toArray();
        try { frames = new Analyzer<>(uses).analyze(owner, method); }
        catch (AnalyzerException error) { return 0; }
        int replaced = 0;
        for (AbstractInsnNode instruction : original) {
            if (!(instruction instanceof TypeInsnNode) || instruction.getOpcode() != Opcodes.NEW) continue;
            TypeInsnNode allocation = (TypeInsnNode) instruction;
            if (uses.escaped.contains(allocation)) continue;
            ClassNode type = classes.apply(allocation.desc);
            if (type == null || !"java/lang/Object".equals(type.superName)
                    || !InstanceClassSafety.removable(type, classes)) continue;
            List<AbstractInsnNode> accesses = uses.operations.get(allocation);
            if (accesses == null) continue;
            MethodInsnNode constructor = null;
            boolean valid = true;
            for (AbstractInsnNode access : accesses) {
                if (access instanceof MethodInsnNode) {
                    if (constructor != null) { valid = false; break; }
                    constructor = (MethodInsnNode) access;
                } else if (access instanceof FieldInsnNode) {
                    FieldInsnNode field = (FieldInsnNode) access;
                    FieldNode declaration = null;
                    for (FieldNode declared : type.fields)
                        if (declared.name.equals(field.name) && declared.desc.equals(field.desc)) declaration = declared;
                    if (!field.owner.equals(type.name) || declaration == null
                            || (declaration.access & Opcodes.ACC_VOLATILE) != 0
                            || Type.getType(field.desc).getSort() == Type.OBJECT
                            || Type.getType(field.desc).getSort() == Type.ARRAY) { valid = false; break; }
                }
            }
            if (!valid || constructor == null || !constructor.owner.equals(type.name)) continue;
            MethodNode body = null;
            for (MethodNode candidate : type.methods)
                if (candidate.name.equals("<init>") && candidate.desc.equals(constructor.desc)) body = candidate;
            if (body == null || !InlinePolicy.enabled(type, body)
                    || new InstanceEffectAnalyzer(classes).analyze(type, body) == InstanceEffectAnalyzer.Effect.UNKNOWN) continue;
            Type[] argumentTypes = Type.getArgumentTypes(constructor.desc);
            AbstractInsnNode cursor = previous(constructor.getPrevious());
            List<ConstExprValue> arguments = new ArrayList<>(Collections.nCopies(argumentTypes.length, null));
            for (int i = argumentTypes.length - 1; i >= 0; i--) {
                ConstExprValue value = scalar(cursor, argumentTypes[i]);
                if (value == null) { valid = false; break; }
                arguments.set(i, value); cursor = previous(cursor.getPrevious());
            }
            if (!valid) continue;
            ConstExprHeapObject object = new ConstExprHeapObject(type.name);
            try { evaluator.newInlineSession().invoke(constructor,
                    new ConstExprValue("L" + type.name + ";", object), arguments); }
            catch (RuntimeException failure) { continue; }
            Map<String, Integer> slots = new LinkedHashMap<>();
            Map<String, String> descriptors = new LinkedHashMap<>();
            for (AbstractInsnNode access : accesses) if (access instanceof FieldInsnNode) {
                FieldInsnNode field = (FieldInsnNode) access;
                String key = ConstExprTransformer.key(field.owner, field.name, field.desc);
                if (!slots.containsKey(key)) {
                    slots.put(key, method.maxLocals); descriptors.put(key, field.desc);
                    method.maxLocals += Type.getType(field.desc).getSize();
                }
            }
            // No identity uses remain: allocation and constructor can now disappear.
            method.instructions.set(allocation, new InsnNode(Opcodes.ACONST_NULL));
            InsnList initialization = new InsnList();
            for (int i = argumentTypes.length - 1; i >= 0; i--)
                initialization.add(new InsnNode(argumentTypes[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            initialization.add(new InsnNode(Opcodes.POP));
            for (Map.Entry<String, Integer> entry : slots.entrySet()) {
                Type fieldType = Type.getType(descriptors.get(entry.getKey()));
                ConstExprValue value = object.fields.get(entry.getKey());
                if (value == null) value = new ConstExprValue(fieldType.getDescriptor(), zero(fieldType));
                value.push(initialization);
                initialization.add(new VarInsnNode(fieldType.getOpcode(Opcodes.ISTORE), entry.getValue()));
            }
            method.instructions.insertBefore(constructor, initialization);
            method.instructions.remove(constructor);
            for (AbstractInsnNode access : accesses) if (access instanceof FieldInsnNode) {
                FieldInsnNode field = (FieldInsnNode) access;
                int slot = slots.get(ConstExprTransformer.key(field.owner, field.name, field.desc));
                Type fieldType = Type.getType(field.desc);
                InsnList replacement = new InsnList();
                if (field.getOpcode() == Opcodes.GETFIELD) {
                    replacement.add(new InsnNode(Opcodes.POP));
                    replacement.add(new VarInsnNode(fieldType.getOpcode(Opcodes.ILOAD), slot));
                } else {
                    if (fieldType.getSort() == Type.BYTE) replacement.add(new InsnNode(Opcodes.I2B));
                    else if (fieldType.getSort() == Type.SHORT) replacement.add(new InsnNode(Opcodes.I2S));
                    else if (fieldType.getSort() == Type.CHAR) replacement.add(new InsnNode(Opcodes.I2C));
                    else if (fieldType.getSort() == Type.BOOLEAN) {
                        replacement.add(new InsnNode(Opcodes.ICONST_1));
                        replacement.add(new InsnNode(Opcodes.IAND));
                    }
                    replacement.add(new VarInsnNode(fieldType.getOpcode(Opcodes.ISTORE), slot));
                    replacement.add(new InsnNode(Opcodes.POP));
                }
                method.instructions.insertBefore(field, replacement);
                method.instructions.remove(field);
            }
            method.maxStack = Math.max(method.maxStack, 2);
            replaced++;
        }
        return replaced;
    }
    private static Object zero(Type type) {
        switch (type.getSort()) {
            case Type.LONG: return 0L;
            case Type.FLOAT: return 0F;
            case Type.DOUBLE: return 0D;
            default: return 0;
        }
    }
    private static AbstractInsnNode previous(AbstractInsnNode node) {
        while (node != null && node.getOpcode() < 0) node = node.getPrevious();
        return node;
    }
    private static ConstExprValue scalar(AbstractInsnNode node, Type type) {
        if (node == null) return null;
        Object value = null;
        int opcode = node.getOpcode();
        if (node instanceof LdcInsnNode) value = ((LdcInsnNode) node).cst;
        else if (node instanceof IntInsnNode) value = ((IntInsnNode) node).operand;
        else if (opcode >= Opcodes.ICONST_M1 && opcode <= Opcodes.ICONST_5) value = opcode - Opcodes.ICONST_0;
        else if (opcode == Opcodes.LCONST_0 || opcode == Opcodes.LCONST_1) value = (long) (opcode - Opcodes.LCONST_0);
        else if (opcode >= Opcodes.FCONST_0 && opcode <= Opcodes.FCONST_2) value = (float) (opcode - Opcodes.FCONST_0);
        else if (opcode == Opcodes.DCONST_0 || opcode == Opcodes.DCONST_1) value = (double) (opcode - Opcodes.DCONST_0);
        if (value == null) return null;
        if (type.getSort() <= Type.INT && value instanceof Integer || type.getSort() == Type.LONG && value instanceof Long
                || type.getSort() == Type.FLOAT && value instanceof Float || type.getSort() == Type.DOUBLE && value instanceof Double)
            return new ConstExprValue(type.getDescriptor(), value);
        return null;
    }
    private static final class Uses extends SourceInterpreter {
        final Set<AbstractInsnNode> escaped = Collections.newSetFromMap(new IdentityHashMap<>());
        final Map<AbstractInsnNode, List<AbstractInsnNode>> operations = new IdentityHashMap<>();
        Uses() { super(Opcodes.ASM9); }
        @Override public SourceValue copyOperation(AbstractInsnNode instruction, SourceValue value) { return value; }
        private void use(AbstractInsnNode instruction, SourceValue value, boolean allowed) {
            for (AbstractInsnNode source : value.insns) if (source.getOpcode() == Opcodes.NEW) {
                if (!allowed || value.insns.size() != 1) escaped.add(source);
                else {
                    List<AbstractInsnNode> list = operations.computeIfAbsent(source, ignored -> new ArrayList<>());
                    if (!list.contains(instruction)) list.add(instruction);
                }
            }
        }
        @Override public SourceValue unaryOperation(AbstractInsnNode instruction, SourceValue value) {
            use(instruction, value, instruction.getOpcode() == Opcodes.GETFIELD);
            return super.unaryOperation(instruction, value);
        }
        @Override public SourceValue binaryOperation(AbstractInsnNode instruction, SourceValue left, SourceValue right) {
            use(instruction, left, instruction.getOpcode() == Opcodes.PUTFIELD);
            use(instruction, right, false);
            return super.binaryOperation(instruction, left, right);
        }
        @Override public SourceValue ternaryOperation(AbstractInsnNode instruction, SourceValue a, SourceValue b, SourceValue c) {
            use(instruction, a, false); use(instruction, b, false); use(instruction, c, false);
            return super.ternaryOperation(instruction, a, b, c);
        }
        @Override public SourceValue naryOperation(AbstractInsnNode instruction, List<? extends SourceValue> values) {
            for (int i = 0; i < values.size(); i++) use(instruction, values.get(i), i == 0
                    && instruction instanceof MethodInsnNode && instruction.getOpcode() == Opcodes.INVOKESPECIAL
                    && ((MethodInsnNode) instruction).name.equals("<init>"));
            return super.naryOperation(instruction, values);
        }
        @Override public void returnOperation(AbstractInsnNode instruction, SourceValue value, SourceValue expected) {
            use(instruction, value, false);
        }
    }
}
