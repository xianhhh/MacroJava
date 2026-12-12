package xh.xianhhh.asm;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Checks annotation removal across class-file attributes and the reprocessing path. */
final class MacroAnnotationCleanupTest {
    private static final String[] MACROS = {
            "ConstExpr", "CompileAssert", "In", "Out", "Ref", "Inline", "KeepJava"
    };
    private static final List<String> kept = new ArrayList<>();

    static void verify() throws Exception {
        ConstExprTransformer.clear();
        try {
            ClassNode normal = base("CleanupNormal");
            normal.invisibleAnnotations = Arrays.asList(new AnnotationNode("Lxh/xianhhh/macro/KeepJava;"));
            normal.methods.get(0).invisibleAnnotations = Arrays.asList(new AnnotationNode("Lxh/xianhhh/macro/Inline;"));
            byte[] result = new ConstExprTransformer().transform(bytes(normal));
            assertNoMacros(result);
            final byte[] executable = result;
            Class<?> type = new ClassLoader(MacroAnnotationCleanupTest.class.getClassLoader()) {
                Class<?> define() { return defineClass(null, executable, 0, executable.length); }
            }.define();
            if (!Integer.valueOf(42).equals(type.getMethod("value").invoke(null)))
                throw new AssertionError("annotation cleanup changed executable code");

            verifyGeneratedFrames();
            kept.clear();
            ClassNode node = base("CleanupGenerated");
            MethodNode method = node.methods.get(0);
            method.name = "$constexpr$probe";
            method.access |= Opcodes.ACC_SYNTHETIC;
            node.visibleAnnotations = annotations();
            node.invisibleAnnotations = annotations();
            node.visibleTypeAnnotations = types(TypeReference.newSuperTypeReference(-1).getValue());
            node.invisibleTypeAnnotations = types(TypeReference.newSuperTypeReference(-1).getValue());
            FieldNode field = new FieldNode(Opcodes.ACC_PUBLIC, "field", "I", null, null);
            field.visibleAnnotations = annotations();
            field.invisibleAnnotations = annotations();
            field.visibleTypeAnnotations = types(TypeReference.newTypeReference(TypeReference.FIELD).getValue());
            field.invisibleTypeAnnotations = types(TypeReference.newTypeReference(TypeReference.FIELD).getValue());
            node.fields.add(field);
            RecordComponentNode component = new RecordComponentNode("component", "I", null);
            component.visibleAnnotations = annotations();
            component.invisibleAnnotations = annotations();
            component.visibleTypeAnnotations = types(TypeReference.newTypeReference(TypeReference.FIELD).getValue());
            component.invisibleTypeAnnotations = types(TypeReference.newTypeReference(TypeReference.FIELD).getValue());
            node.recordComponents = new ArrayList<>(Collections.singletonList(component));
            method.desc = "(I)I";
            method.maxLocals = 2;
            method.visibleAnnotations = annotations();
            method.invisibleAnnotations = annotations();
            method.visibleTypeAnnotations = types(TypeReference.newTypeReference(TypeReference.METHOD_RETURN).getValue());
            method.invisibleTypeAnnotations = types(TypeReference.newTypeReference(TypeReference.METHOD_RETURN).getValue());
            method.visibleParameterAnnotations = parameterAnnotations();
            method.invisibleParameterAnnotations = parameterAnnotations();
            LabelNode start = new LabelNode(), end = new LabelNode(), handler = new LabelNode();
            method.instructions.insert(start);
            method.instructions.add(end);
            method.instructions.add(handler);
            method.instructions.add(new InsnNode(Opcodes.ATHROW));
            TypeInsnNode cast = new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Object");
            cast.visibleTypeAnnotations = types(TypeReference.newTypeArgumentReference(TypeReference.CAST, 0).getValue());
            cast.invisibleTypeAnnotations = types(TypeReference.newTypeArgumentReference(TypeReference.CAST, 0).getValue());
            method.instructions.insert(start, cast);
            method.instructions.insert(start, new InsnNode(Opcodes.ACONST_NULL));
            method.instructions.insert(cast, new InsnNode(Opcodes.POP));
            TryCatchBlockNode block = new TryCatchBlockNode(start, end, handler, "java/lang/Exception");
            block.visibleTypeAnnotations = types(TypeReference.newTryCatchReference(0).getValue());
            block.invisibleTypeAnnotations = types(TypeReference.newTryCatchReference(0).getValue());
            method.tryCatchBlocks.add(block);
            method.visibleLocalVariableAnnotations = locals(start, end);
            method.invisibleLocalVariableAnnotations = locals(start, end);
            result = new ConstExprTransformer().transform(bytes(node));
            assertNoMacros(result);
            String serialized = new String(result, StandardCharsets.ISO_8859_1);
            for (String descriptor : kept)
                if (!serialized.contains(descriptor)) throw new AssertionError("unrelated annotation removed: " + descriptor);
            if (!Arrays.equals(result, new ConstExprTransformer().transform(result)))
                throw new AssertionError("clean generated class must remain byte-identical on reprocessing");
            System.out.println("Macro annotation cleanup: OK (all seven markers, all attributes, generated classes)");
        } finally {
            kept.clear();
            ConstExprTransformer.clear();
        }
    }

    private static void verifyGeneratedFrames() throws Exception {
        ClassNode node = base("CleanupFrames");
        MethodNode method = node.methods.get(0);
        method.name = "$constexpr$branch";
        method.desc = "(I)I";
        method.access |= Opcodes.ACC_SYNTHETIC;
        method.invisibleAnnotations = annotations();
        method.instructions.clear();
        LabelNode zero = new LabelNode();
        method.instructions.add(new VarInsnNode(Opcodes.ILOAD, 0));
        method.instructions.add(new JumpInsnNode(Opcodes.IFEQ, zero));
        method.instructions.add(new IntInsnNode(Opcodes.BIPUSH, 42));
        method.instructions.add(new InsnNode(Opcodes.IRETURN));
        method.instructions.add(zero);
        method.instructions.add(new InsnNode(Opcodes.ICONST_0));
        method.instructions.add(new InsnNode(Opcodes.IRETURN));
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(writer);
        final byte[] result = new ConstExprTransformer().transform(writer.toByteArray());
        assertNoMacros(result);
        Class<?> type = new ClassLoader(MacroAnnotationCleanupTest.class.getClassLoader()) {
            Class<?> define() { return defineClass(null, result, 0, result.length); }
        }.define();
        if (!Integer.valueOf(0).equals(type.getMethod("$constexpr$branch", int.class).invoke(null, 0))
                || !Integer.valueOf(42).equals(type.getMethod("$constexpr$branch", int.class).invoke(null, 1)))
            throw new AssertionError("cleanup changed generated bytecode or its stack map frames");
    }

    private static ClassNode base(String name) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = name;
        node.superName = "java/lang/Object";
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "value", "()I", null, null);
        method.instructions.add(new IntInsnNode(Opcodes.BIPUSH, 42));
        method.instructions.add(new InsnNode(Opcodes.IRETURN));
        method.maxStack = 1;
        node.methods.add(method);
        return node;
    }

    private static String keep() {
        String descriptor = "Lbusiness/Keep" + kept.size() + ";";
        kept.add(descriptor);
        return descriptor;
    }

    private static List<AnnotationNode> annotations() {
        List<AnnotationNode> result = new ArrayList<>();
        for (String macro : MACROS) result.add(new AnnotationNode("Lxh/xianhhh/macro/" + macro + ";"));
        result.add(new AnnotationNode(keep()));
        return result;
    }

    @SuppressWarnings("unchecked")
    private static List<AnnotationNode>[] parameterAnnotations() {
        return new List[]{annotations()};
    }

    private static List<TypeAnnotationNode> types(int ref) {
        List<TypeAnnotationNode> result = new ArrayList<>();
        for (String macro : MACROS) result.add(new TypeAnnotationNode(ref, null, "Lxh/xianhhh/macro/" + macro + ";"));
        result.add(new TypeAnnotationNode(ref, null, keep()));
        return result;
    }

    private static List<LocalVariableAnnotationNode> locals(LabelNode start, LabelNode end) {
        List<LocalVariableAnnotationNode> result = new ArrayList<>();
        for (String macro : MACROS) result.add(local(start, end, "Lxh/xianhhh/macro/" + macro + ";"));
        result.add(local(start, end, keep()));
        return result;
    }

    private static LocalVariableAnnotationNode local(LabelNode start, LabelNode end, String descriptor) {
        return new LocalVariableAnnotationNode(TypeReference.newTypeReference(TypeReference.LOCAL_VARIABLE).getValue(),
                null, new LabelNode[]{start}, new LabelNode[]{end}, new int[]{1}, descriptor);
    }

    private static byte[] bytes(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void assertNoMacros(byte[] bytes) {
        String serialized = new String(bytes, StandardCharsets.ISO_8859_1);
        for (String macro : MACROS)
            if (serialized.contains("Lxh/xianhhh/macro/" + macro + ";"))
                throw new AssertionError("macro annotation retained: " + macro);
    }
}
