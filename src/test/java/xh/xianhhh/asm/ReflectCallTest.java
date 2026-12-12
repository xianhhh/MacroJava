package xh.xianhhh.asm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import javax.tools.ToolProvider;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Behavioral and structural regression coverage for both reflection APIs. */
public final class ReflectCallTest {
    public static void verify() throws Exception {
        verifyAccessibilityOption();
        rejectInvalidSetters();
        String property = "xh.xianhhh.constexpr.mode";
        String previous = System.getProperty(property);
        String reflectionProperty = "xh.xianhhh.constexpr.replaceReflection";
        String previousReflection = System.getProperty(reflectionProperty);
        try {
            for (String mode : new String[]{"SMART", "TAG"}) {
                System.setProperty(property, mode);
                for (String enabled : new String[]{null, "false", "true"}) {
                    if (enabled == null) System.clearProperty(reflectionProperty);
                    else System.setProperty(reflectionProperty, enabled);
                    verifyMode("true".equals(enabled));
                }
            }
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
            if (previousReflection == null) System.clearProperty(reflectionProperty);
            else System.setProperty(reflectionProperty, previousReflection);
        }
    }

    private static void verifyMode(boolean replaceReflection) throws Exception {
        ReflectConstructorTest.verify();
        Path dir = Files.createTempDirectory("macro-reflect-call");
        String source = "import xh.xianhhh.macro.*; import java.lang.reflect.*;\n"
                + "public class ReflectFixture implements java.util.function.IntUnaryOperator {\n"
                + " public static long number=12; public int value=7; public static final int fixed=4;\n"
                + " private static int hidden=8; public static String text=\"ok\";\n"
                + " public static long sum(long x, int y) { return x+y; }\n"
                + " public String echo(String s) { return s+value; }\n"
                + " public int applyAsInt(int x) { return x+value; }\n"
                + " private int secret(int x) { return x+value; }\n"
                + " public static int fail() { throw new IllegalStateException(\"target\"); }\n"
                + " public static void nothing() { number=19; }\n"
                + " public static Object invoke(Method m,Object o,Object[] a) throws Exception { return m.invoke(o,a); }\n"
                + " public static Object get(Field f,Object o) throws Exception { return f.get(o); }\n"
                + " public static void set(Field f,Object o,Object v) throws Exception { f.set(o,v); }\n"
                + " public static double getDouble(Field f,Object o) throws Exception { return f.getDouble(o); }\n"
                + " public static long literalRead() throws Exception { return ReflectFixture.class.getDeclaredField(\"number\").getLong(null); }\n"
                + " public static Object dynamicRead(String n) throws Exception { Field f=ReflectFixture.class.getDeclaredField(n); f.setAccessible(true); return f.get(null); }\n"
                + " public static void setInt(Field f,Object o,int v) throws Exception { f.setInt(o,v); }\n"
                + " public static Object markerStatic(Object[] a) { return ReflectCall.invokeStaticMethod(ReflectFixture.class,\"sum\",\"(JI)J\",a); }\n"
                + " public static Object markerInstance(Object o) { return ReflectCall.invokeMethod(ReflectFixture.class,o,\"echo\",\"(Ljava/lang/String;)Ljava/lang/String;\",\"v\"); }\n"
                + " public static Object markerPrivate(Object o) { return ReflectCall.invokeMethod(ReflectFixture.class,o,\"secret\",\"(I)I\",2); }\n"
                + " public static Long markerField() { return ReflectCall.<Long>getStaticFieldValue(ReflectFixture.class,\"number\"); }\n"
                + " public static Integer markerInstanceField(Object o) { return ReflectCall.<Integer>getFieldValue(ReflectFixture.class,o,\"value\"); }\n"
                + " public static Integer markerPrivateField() { return ReflectCall.<Integer>getStaticFieldValue(ReflectFixture.class,\"hidden\"); }\n"
                + " public static void markerSetNumber(Object v) { ReflectCall.setStaticFieldValue(ReflectFixture.class,\"number\",v); }\n"
                + " public static void markerSetValue(Object o,Object v) { ReflectCall.setFieldValue(ReflectFixture.class,o,\"value\",v); }\n"
                + " public static void markerSetText(Object v) { ReflectCall.setStaticFieldValue(ReflectFixture.class,\"text\",v); }\n"
                + " public static void markerSetPrivate(Object v) { ReflectCall.setStaticFieldValue(ReflectFixture.class,\"hidden\",v); }\n"
                + " private static int order; private static ReflectFixture receiverEffect(ReflectFixture o) { order=order*10+1; return o; }\n"
                + " private static Object valueEffect() { order=order*10+2; return 31; }\n"
                + " public static int markerOrder(ReflectFixture o) { order=0; ReflectCall.setFieldValue(ReflectFixture.class,receiverEffect(o),\"value\",valueEffect()); return order; }\n"
                + " public static Object markerVoid() { return ReflectCall.invokeStaticMethod(ReflectFixture.class,\"nothing\",\"()V\"); }\n"
                + " public static Object markerThrow() { return ReflectCall.invokeStaticMethod(ReflectFixture.class,\"fail\",\"()I\"); }\n"
                + " public static Object markerInterface(Object o) { return ReflectCall.invokeMethod(java.util.function.IntUnaryOperator.class,o,\"applyAsInt\",\"(I)I\",3); }\n"
                + " public static Object markerJdk(int x) { return ReflectCall.invokeStaticMethod(Math.class,\"abs\",\"(I)I\",x); }\n"
                + " public static Object markerJdkField() { return ReflectCall.getStaticFieldValue(Integer.class,\"MAX_VALUE\"); }\n"
                + " @ConstExpr private static int constTarget(int x) { return x+5; }\n"
                + " @ConstExpr public static int constant() { return ReflectCall.<Integer>invokeStaticMethod(ReflectFixture.class,\"constTarget\",\"(I)I\",3); }\n"
                + " public static int folded() { return constant(); }\n"
                + " @ConstExpr public static int constantWithSet() { ReflectFixture o=new ReflectFixture(); ReflectCall.setFieldValue(ReflectFixture.class,o,\"value\",23); return o.value; }\n"
                + " public static int foldedSet() { return constantWithSet(); }\n"
                + " @ConstExpr private static int arrayTarget(int[] a) { return a[0]+a.length; }\n"
                + " @ConstExpr public static int arrayConstant() { return ReflectCall.<Integer>invokeStaticMethod(ReflectFixture.class,\"arrayTarget\",\"([I)I\",(Object)new int[]{6,7}); }\n"
                + " public static int arrayFolded() { return arrayConstant(); }\n"
                + "}\n";
        String[] types = {"boolean", "byte", "char", "short", "int", "long", "float", "double"};
        String[] suffixes = {"Boolean", "Byte", "Char", "Short", "Int", "Long", "Float", "Double"};
        StringBuilder typed = new StringBuilder(source.substring(0, source.lastIndexOf('}')));
        for (int i = 0; i < types.length; i++) {
            typed.append(" public static ").append(types[i]).append(" typed").append(i).append(";\n");
            typed.append(" public static void markerWrite").append(i)
                    .append("(Object v) { ReflectCall.setStaticFieldValue(ReflectFixture.class,\"typed")
                    .append(i).append("\",v); }\n");
            typed.append(" public ").append(types[i]).append(" instanceTyped").append(i).append(";\n");
            typed.append(" public static void markerInstanceWrite").append(i)
                    .append("(Object o,Object v) { ReflectCall.setFieldValue(ReflectFixture.class,o,\"instanceTyped")
                    .append(i).append("\",v); }\n");
            typed.append(" public static ").append(types[i]).append(" read").append(i)
                    .append("(Field f) throws Exception { return f.get").append(suffixes[i]).append("(null); }\n");
            typed.append(" public static void write").append(i).append("(Field f,").append(types[i])
                    .append(" v) throws Exception { f.set").append(suffixes[i]).append("(null,v); }\n");
        }
        source = typed.append("}\n").toString();
        Path input = dir.resolve("ReflectFixture.java");
        Files.write(input, source.getBytes(StandardCharsets.UTF_8));
        int exit = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-classpath",
                System.getProperty("java.class.path"), "-d", dir.toString(), input.toString());
        if (exit != 0) throw new AssertionError("reflection fixture compile: " + exit);
        byte[] raw = Files.readAllBytes(dir.resolve("ReflectFixture.class"));
        // Exercise the same reflective inputs before and after transformation.
        exercise(load(raw), false);
        ConstExprTransformer.preScan(Collections.singletonList(raw));
        byte[] transformed;
        try {
            transformed = new ConstExprTransformer().transform(raw);
            transformed = ConstExprTransformer.pruneUnusedMethods(Collections.singletonList(transformed)).get(0);
        } finally { ConstExprTransformer.clear(); }
        ClassNode node = new ClassNode();
        new ClassReader(transformed).accept(node, 0);
        boolean directMethod = false, directField = false, staticWrite = false, instanceWrite = false, bridge = false;
        for (MethodNode method : node.methods) {
            bridge |= method.name.startsWith("$macroJava$reflect$");
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.owner.equals("xh/xianhhh/macro/ReflectCall")) throw new AssertionError("marker survived");
                    if (method.name.equals("foldedSet") && call.name.equals("constantWithSet")) throw new AssertionError("local constexpr setter did not fold");
                    if (method.name.equals("markerStatic") && call.owner.equals("ReflectFixture") && call.name.equals("sum")) directMethod = true;
                    if (replaceReflection && method.name.equals("invoke") && call.owner.equals("java/lang/reflect/Method")) throw new AssertionError("invoke site not rewritten");
                }
                if (insn instanceof FieldInsnNode) {
                    staticWrite |= method.name.equals("markerSetNumber") && insn.getOpcode() == org.objectweb.asm.Opcodes.PUTSTATIC;
                    instanceWrite |= method.name.equals("markerSetValue") && insn.getOpcode() == org.objectweb.asm.Opcodes.PUTFIELD;
                }
                if (method.name.equals("markerField") && insn instanceof FieldInsnNode
                        && ((FieldInsnNode) insn).name.equals("number")) directField = true;
            }
        }
        if (!directMethod || !directField || !staticWrite || !instanceWrite || bridge != replaceReflection) throw new AssertionError("direct bytecode or reflection option mismatch");
        if (!replaceReflection) for (MethodNode method : node.methods) {
            if (!method.name.equals("literalRead") && !method.name.equals("dynamicRead")) continue;
            for (AbstractInsnNode insn : method.instructions)
                if (insn instanceof FieldInsnNode) throw new AssertionError("legacy reflection optimization ignored disabled option");
        }
        if (!replaceReflection) {
            for (MethodNode method : node.methods) {
                if (!method.name.equals("invoke")) continue;
                boolean retained = false;
                for (AbstractInsnNode insn : method.instructions)
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals("java/lang/reflect/Method")) retained = true;
                if (!retained) throw new AssertionError("disabled reflection call was replaced");
            }
        }
        exercise(load(transformed), true);
        // Reprocessing does not turn bridge fallback calls into recursive bridges.
        ConstExprTransformer.preScan(Collections.singletonList(transformed));
        try { exercise(load(new ConstExprTransformer().transform(transformed)), true); }
        finally { ConstExprTransformer.clear(); }
        // Workers must receive the option; both ordinary reflection and markers survive the pipeline correctly.
        if (System.getProperty("xh.xianhhh.constexpr.mode").equals("SMART")) {
            Path rawDir = dir.resolve("raw"), parallel = dir.resolve("parallel");
            Files.createDirectories(rawDir);
            Files.write(rawDir.resolve("ReflectFixture.class"), raw);
            Path dummy = dir.resolve("ReflectionDummy.java");
            Files.write(dummy, "public class ReflectionDummy {}".getBytes(StandardCharsets.UTF_8));
            int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-d", rawDir.toString(), dummy.toString());
            if (status != 0) throw new AssertionError("parallel dummy compilation failed");
            ConstExprBuildProcessor.main(new String[]{rawDir.toString(), parallel.toString(), "--workers=2"});
            byte[] bytes = Files.readAllBytes(parallel.resolve("ReflectFixture.class"));
            ClassNode result = new ClassNode();
            new ClassReader(bytes).accept(result, 0);
            boolean found = false;
            for (MethodNode method : result.methods) found |= method.name.startsWith("$macroJava$reflect$");
            if (found != replaceReflection) throw new AssertionError("parallel worker lost reflection option");
            exercise(load(bytes), true);
        }
        rejectDynamicMetadata(dir);
        System.out.println("ReflectCall regression: OK (replaceReflection=" + replaceReflection + ", markers, constexpr, reprocessing)");
    }

    private static Class<?> load(byte[] bytes) {
        return new ClassLoader(ReflectCallTest.class.getClassLoader()) {
            Class<?> define() { return defineClass("ReflectFixture", bytes, 0, bytes.length); }
        }.define();
    }

    private static void exercise(Class<?> c, boolean markers) throws Exception {
        Object o = c.getConstructor().newInstance();
        java.lang.reflect.Method invoke = c.getMethod("invoke", java.lang.reflect.Method.class, Object.class, Object[].class);
        java.lang.reflect.Method sum = c.getMethod("sum", long.class, int.class);
        equal(7L, invoke.invoke(null, sum, new Object(), new Object[]{Byte.valueOf((byte) 3), Character.valueOf((char) 4)}));
        equal("x7", invoke.invoke(null, c.getMethod("echo", String.class), o, new Object[]{"x"}));
        java.lang.reflect.Method secret = c.getDeclaredMethod("secret", int.class);
        equal(9, invoke.invoke(null, secret, o, new Object[]{2}));
        secret.setAccessible(true);
        equal(10, invoke.invoke(null, secret, o, new Object[]{3}));
        expect(java.lang.IllegalArgumentException.class, () -> invoke.invoke(null, sum, null, new Object[]{"bad", 2}));
        expect(java.lang.IllegalArgumentException.class, () -> invoke.invoke(null, sum, null, new Object[]{1}));
        expect(java.lang.NullPointerException.class, () -> invoke.invoke(null, c.getMethod("echo", String.class), null, new Object[]{"x"}));
        try {
            invoke.invoke(null, c.getMethod("fail"), null, (Object) null);
            throw new AssertionError("target exception missing");
        } catch (java.lang.reflect.InvocationTargetException outer) {
            if (!(outer.getCause() instanceof java.lang.reflect.InvocationTargetException)
                    || !(outer.getCause().getCause() instanceof IllegalStateException)) throw outer;
        }
        java.lang.reflect.Field number = c.getField("number"), value = c.getField("value");
        equal(12L, c.getMethod("get", java.lang.reflect.Field.class, Object.class).invoke(null, number, new Object()));
        equal(12L, c.getMethod("literalRead").invoke(null));
        equal(12L, c.getMethod("dynamicRead", String.class).invoke(null, "number"));
        c.getMethod("set", java.lang.reflect.Field.class, Object.class, Object.class).invoke(null, number, null, Character.valueOf((char) 65));
        equal(65L, number.get(null));
        equal(65.0, c.getMethod("getDouble", java.lang.reflect.Field.class, Object.class).invoke(null, number, null));
        c.getMethod("setInt", java.lang.reflect.Field.class, Object.class, int.class).invoke(null, value, o, 21);
        equal(21, value.get(o));
        expect(IllegalArgumentException.class, () -> c.getMethod("set", java.lang.reflect.Field.class, Object.class, Object.class).invoke(null, number, null, Double.valueOf(2)));
        equal("outside", invoke.invoke(null, String.class.getMethod("substring", int.class), "xoutside", new Object[]{1}));
        expect(NullPointerException.class, () -> invoke.invoke(null, null, null, (Object) null));
        expect(IllegalAccessException.class, () -> c.getMethod("get", java.lang.reflect.Field.class, Object.class).invoke(null, String.class.getDeclaredField("value"), "test"));
        expect(IllegalAccessException.class, () -> c.getMethod("set", java.lang.reflect.Field.class, Object.class, Object.class).invoke(null, c.getField("fixed"), null, 9));
        Object[] values = {true, (byte) 3, 'B', (short) 4, 5, 6L, 7F, 8D};
        Class<?>[] types = {boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class};
        for (int i = 0; i < values.length; i++) {
            java.lang.reflect.Field f = c.getField("typed" + i);
            c.getMethod("write" + i, java.lang.reflect.Field.class, types[i]).invoke(null, f, values[i]);
            equal(values[i], c.getMethod("read" + i, java.lang.reflect.Field.class).invoke(null, f));
            equal(values[i], c.getMethod("get", java.lang.reflect.Field.class, Object.class).invoke(null, f, null));
        }
        if (markers) {
            equal(7L, c.getMethod("markerStatic", Object[].class).invoke(null, (Object) new Object[]{3, 4}));
            equal("v21", c.getMethod("markerInstance", Object.class).invoke(null, o));
            equal(23, c.getMethod("markerPrivate", Object.class).invoke(null, o));
            equal(65L, c.getMethod("markerField").invoke(null));
            equal(21, c.getMethod("markerInstanceField", Object.class).invoke(null, o));
            equal(8, c.getMethod("markerPrivateField").invoke(null));
            equal(null, c.getMethod("markerVoid").invoke(null));
            equal(19L, number.get(null));
            equal(8, c.getMethod("folded").invoke(null));
            equal(23, c.getMethod("foldedSet").invoke(null));
            equal(8, c.getMethod("arrayFolded").invoke(null));
            equal(24, c.getMethod("markerInterface", Object.class).invoke(null, o));
            equal(13, c.getMethod("markerJdk", int.class).invoke(null, -13));
            equal(Integer.MAX_VALUE, c.getMethod("markerJdkField").invoke(null));
            expect(IllegalArgumentException.class, () -> c.getMethod("markerStatic", Object[].class).invoke(null, (Object) new Object[]{1}));
            expect(IllegalStateException.class, () -> c.getMethod("markerThrow").invoke(null));
            c.getMethod("markerSetNumber", Object.class).invoke(null, Character.valueOf('A'));
            equal(65L, number.get(null));
            c.getMethod("markerSetPrivate", Object.class).invoke(null, 11);
            equal(11, c.getMethod("markerPrivateField").invoke(null));
            c.getMethod("markerSetValue", Object.class, Object.class).invoke(null, o, Byte.valueOf((byte) 6));
            equal(6, value.get(o));
            c.getMethod("markerSetText", Object.class).invoke(null, "updated");
            equal("updated", c.getField("text").get(null));
            c.getMethod("markerSetText", Object.class).invoke(null, (Object) null);
            equal(null, c.getField("text").get(null));
            expect(IllegalArgumentException.class, () -> c.getMethod("markerSetText", Object.class).invoke(null, 9));
            expect(IllegalArgumentException.class, () -> c.getMethod("markerSetNumber", Object.class).invoke(null, 1.5));
            expect(IllegalArgumentException.class, () -> c.getMethod("markerSetNumber", Object.class).invoke(null, (Object) null));
            expect(NullPointerException.class, () -> c.getMethod("markerSetValue", Object.class, Object.class).invoke(null, null, 1));
            expect(ClassCastException.class, () -> c.getMethod("markerSetValue", Object.class, Object.class).invoke(null, "wrong", 1));
            equal(12, c.getMethod("markerOrder", c).invoke(null, o));
            equal(31, value.get(o));
            for (int i = 0; i < values.length; i++) {
                c.getMethod("markerWrite" + i, Object.class).invoke(null, values[i]);
                equal(values[i], c.getField("typed" + i).get(null));
                c.getMethod("markerInstanceWrite" + i, Object.class, Object.class).invoke(null, o, values[i]);
                equal(values[i], c.getField("instanceTyped" + i).get(o));
                // Compare every primitive source/target pair with reflection's widening rules.
                for (Object candidate : values) {
                    java.lang.reflect.Field staticField = c.getField("typed" + i);
                    java.lang.reflect.Field instanceField = c.getField("instanceTyped" + i);
                    try {
                        staticField.set(null, candidate);
                        instanceField.set(o, candidate);
                    } catch (IllegalArgumentException rejected) {
                        final int index = i;
                        expect(IllegalArgumentException.class, () -> c.getMethod("markerWrite" + index, Object.class).invoke(null, candidate));
                        expect(IllegalArgumentException.class, () -> c.getMethod("markerInstanceWrite" + index, Object.class, Object.class).invoke(null, o, candidate));
                        continue;
                    }
                    Object expected = staticField.get(null);
                    c.getMethod("markerWrite" + i, Object.class).invoke(null, candidate);
                    c.getMethod("markerInstanceWrite" + i, Object.class, Object.class).invoke(null, o, candidate);
                    equal(expected, staticField.get(null));
                    equal(expected, instanceField.get(o));
                }
            }

        }
    }

    private static void rejectInvalidSetters() throws Exception {
        String[] calls = {
                "ReflectCall.setStaticFieldValue(InvalidSetter.class,\"fixed\",1);",
                "ReflectCall.setFieldValue(InvalidSetter.class,o,\"instanceFinal\",1);",
                "ReflectCall.setStaticFieldValue(InvalidSetter.class,\"instance\",1);",
                "ReflectCall.setFieldValue(InvalidSetter.class,o,\"mutable\",1);",
                "ReflectCall.setStaticFieldValue(InvalidSetter.class,name,1);"
        };
        String[] messages = {"final field", "final field", "static/instance mismatch", "static/instance mismatch", "direct literals"};
        Path dir = Files.createTempDirectory("invalid-reflect-setter");
        for (int i = 0; i < calls.length; i++) {
            Path source = dir.resolve("InvalidSetter.java");
            Files.write(source, ("import xh.xianhhh.macro.ReflectCall; public class InvalidSetter {"
                    + " public static final int fixed=1; public final int instanceFinal=2;"
                    + " public static int mutable; public int instance;"
                    + " public static void write(Object o,String name) {" + calls[i] + "} }").getBytes(StandardCharsets.UTF_8));
            int exit = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-classpath",
                    System.getProperty("java.class.path"), "-d", dir.toString(), source.toString());
            if (exit != 0) throw new AssertionError("invalid setter fixture compile");
            try {
                ConstExprTransformer.preScan(Collections.singletonList(Files.readAllBytes(dir.resolve("InvalidSetter.class"))));
                throw new AssertionError("invalid setter accepted: " + calls[i]);
            } catch (ConstExprException expected) {
                if (!expected.getMessage().contains(messages[i])) throw expected;
            } finally { ConstExprTransformer.clear(); }
        }
    }

    private static void rejectDynamicMetadata(Path dir) throws Exception {
        Path file = dir.resolve("DynamicMarker.java");
        Files.write(file, ("import xh.xianhhh.macro.ReflectCall; public class DynamicMarker { public static Object read(String n) { return ReflectCall.getStaticFieldValue(DynamicMarker.class,n); } }").getBytes(StandardCharsets.UTF_8));
        int exit = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-classpath", System.getProperty("java.class.path"), "-d", dir.toString(), file.toString());
        if (exit != 0) throw new AssertionError("dynamic fixture compile: " + exit);
        try {
            ConstExprTransformer.preScan(Collections.singletonList(Files.readAllBytes(dir.resolve("DynamicMarker.class"))));
            throw new AssertionError("dynamic marker metadata accepted");
        } catch (ConstExprException expected) {
            if (!expected.getMessage().contains("direct literals")) throw expected;
        } finally { ConstExprTransformer.clear(); }
    }

    private static void verifyAccessibilityOption() throws Exception {
        xh.xianhhh.gradle.MacroJavaExtension extension = new xh.xianhhh.gradle.MacroJavaExtension();
        if (!extension.isCheckAccessible()) throw new AssertionError("checkAccessible default must be true");
        extension.setCheckAccessible(false);
        if (extension.isCheckAccessible()) throw new AssertionError("checkAccessible setter ignored");
        Path directory = Files.createTempDirectory("reflect-accessible-option");
        Path target = directory.resolve("AccessTarget.java");
        Path caller = directory.resolve("AccessCaller.java");
        Files.write(target, ("public class AccessTarget { private static int secret=7;"
                + " private static int hidden(int x) { return x; } }").getBytes(StandardCharsets.UTF_8));
        Files.write(caller, ("import xh.xianhhh.macro.ReflectCall; public class AccessCaller {"
                + " public static Object field() { return ReflectCall.getStaticFieldValue(AccessTarget.class,\"secret\"); }"
                + " public static void write(int x) { ReflectCall.setStaticFieldValue(AccessTarget.class,\"secret\",x); }"
                + " public static Object method(int x) { return ReflectCall.invokeStaticMethod(AccessTarget.class,\"hidden\",\"(I)I\",x); } }")
                .getBytes(StandardCharsets.UTF_8));
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-classpath",
                System.getProperty("java.class.path"), "-d", directory.toString(), target.toString(), caller.toString());
        if (status != 0) throw new AssertionError("accessibility fixture compilation failed");
        List<byte[]> inputs = Arrays.asList(Files.readAllBytes(directory.resolve("AccessTarget.class")),
                Files.readAllBytes(directory.resolve("AccessCaller.class")));
        String property = "xh.xianhhh.constexpr.checkAccessible";
        String previous = System.getProperty(property);
        try {
            for (String setting : new String[]{null, "true", "false", "invalid"}) {
                if (setting == null) System.clearProperty(property); else System.setProperty(property, setting);
                try {
                    ConstExprTransformer.preScan(inputs);
                    if (!"false".equals(setting)) throw new AssertionError("accessibility check skipped: " + setting);
                    byte[] output = new ConstExprTransformer().transform(inputs.get(1));
                    ClassNode node = new ClassNode();
                    new ClassReader(output).accept(node, 0);
                    boolean field = false, method = false;
                    for (MethodNode m : node.methods) for (AbstractInsnNode insn : m.instructions) {
                        if (insn instanceof FieldInsnNode) {
                            FieldInsnNode f = (FieldInsnNode) insn;
                            field |= f.owner.equals("AccessTarget") && f.name.equals("secret");
                        }
                        if (insn instanceof MethodInsnNode) {
                            MethodInsnNode call = (MethodInsnNode) insn;
                            if (call.owner.equals("xh/xianhhh/macro/ReflectCall")) throw new AssertionError("marker survived");
                            method |= call.owner.equals("AccessTarget") && call.name.equals("hidden");
                        }
                    }
                    if (!field || !method) throw new AssertionError("unchecked direct accesses missing");
                } catch (ConstExprException expected) {
                    if ("false".equals(setting)) throw expected;
                    String message = expected.getMessage();
                    if (!message.contains("not accessible") && !message.contains("must be true or false")) throw expected;
                } finally { ConstExprTransformer.clear(); }
            }
            System.setProperty(property, "false");
            Path parallel = directory.resolve("parallel");
            ConstExprBuildProcessor.main(new String[]{directory.toString(), parallel.toString(), "--workers=2"});
            if (!Files.exists(parallel.resolve("AccessCaller.class")))
                throw new AssertionError("parallel unchecked transform failed");
        } finally {
            if (previous == null) System.clearProperty(property); else System.setProperty(property, previous);
            ConstExprTransformer.clear();
        }
        System.out.println("checkAccessible: default/true reject; false emits direct field/method instructions; parallel propagation OK");
    }

    private interface Checked { void run() throws Exception; }
    private static void expect(Class<? extends Throwable> type, Checked action) throws Exception {
        try { action.run(); }
        catch (java.lang.reflect.InvocationTargetException e) {
            if (type.isInstance(e.getCause())) return;
            throw e;
        }
        throw new AssertionError("expected " + type.getName());
    }
    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected " + expected + ", got " + actual);
    }
}
