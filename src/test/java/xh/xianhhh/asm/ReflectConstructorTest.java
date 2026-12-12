package xh.xianhhh.asm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

import javax.tools.ToolProvider;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Runtime behavior and bytecode checks for explicit constructor markers. */
final class ReflectConstructorTest {
    static void verify() throws Exception {
        Path dir = Files.createTempDirectory("reflect-constructors");
        Path file = dir.resolve("ConstructorFixture.java");
        String source = "import xh.xianhhh.macro.*; public class ConstructorFixture {"
                + " public static int constructed,order; public long count; public String label;"
                + " public ConstructorFixture() { label=\"empty\"; constructed++; }"
                + " private ConstructorFixture(long n,String s) { count=n; label=s; constructed++; }"
                + " public ConstructorFixture(boolean fail) { constructed++; if(fail) throw new IllegalStateException(\"ctor\"); }"
                + " public static ConstructorFixture empty(Object[] a) { return ReflectCall.newInstance(ConstructorFixture.class,\"()V\",a); }"
                + " public static ConstructorFixture values(Object[] a) { return ReflectCall.newInstance(ConstructorFixture.class,\"(JLjava/lang/String;)V\",a); }"
                + " public static ConstructorFixture fail() { return ReflectCall.newInstance(ConstructorFixture.class,\"(Z)V\",true); }"
                + " private static Object first() { order=order*10+1; return (byte)8; }"
                + " private static Object second() { order=order*10+2; return \"ordered\"; }"
                + " public static ConstructorFixture ordered() { order=0; return ReflectCall.newInstance(ConstructorFixture.class,\"(JLjava/lang/String;)V\",first(),second()); }"
                + " public static String array(char[] a) { return ReflectCall.newInstance(String.class,\"([C)V\",(Object)a); }"
                + " public static StringBuilder jdk(String s) { return ReflectCall.newInstance(StringBuilder.class,\"(Ljava/lang/String;)V\",s); }"
                + " public static class Pure { public final int value; public Pure(int v) { value=v; } }"
                + " @ConstExpr public static int constant() { Pure p=ReflectCall.newInstance(Pure.class,\"(I)V\",23); return p.value; }"
                + " public static int folded() { return constant(); }"
                + "}";
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
        compile(dir, file);
        Map<String, byte[]> inputs = readClasses(dir);
        ConstExprTransformer.preScan(new ArrayList<>(inputs.values()));
        Map<String, byte[]> outputs = new HashMap<>();
        try {
            for (Map.Entry<String, byte[]> entry : inputs.entrySet())
                outputs.put(entry.getKey(), new ConstExprTransformer().transform(entry.getValue()));
        } finally { ConstExprTransformer.clear(); }
        ClassNode node = new ClassNode();
        new ClassReader(outputs.get("ConstructorFixture")).accept(node, 0);
        boolean allocation = false, constructor = false;
        for (MethodNode method : node.methods) for (AbstractInsnNode insn : method.instructions) {
            if (method.name.equals("values") && insn.getOpcode() == Opcodes.NEW) allocation = true;
            if (!(insn instanceof MethodInsnNode)) continue;
            MethodInsnNode call = (MethodInsnNode) insn;
            if (call.owner.equals("xh/xianhhh/macro/ReflectCall")) throw new AssertionError("constructor marker survived");
            if (method.name.equals("values") && call.name.equals("<init>") && call.getOpcode() == Opcodes.INVOKESPECIAL)
                constructor = true;
            if (method.name.equals("folded") && call.name.equals("constant")) throw new AssertionError("constructor constexpr did not fold");
        }
        if (!allocation || !constructor) throw new AssertionError("missing NEW/INVOKESPECIAL");
        exercise(load(outputs));
        ConstExprTransformer.preScan(new ArrayList<>(outputs.values()));
        Map<String, byte[]> second = new HashMap<>();
        try {
            for (Map.Entry<String, byte[]> entry : outputs.entrySet())
                second.put(entry.getKey(), new ConstExprTransformer().transform(entry.getValue()));
        } finally { ConstExprTransformer.clear(); }
        exercise(load(second));
        if ("SMART".equals(System.getProperty("xh.xianhhh.constexpr.mode"))) {
            Path raw = dir.resolve("raw"), parallel = dir.resolve("parallel");
            Files.createDirectories(raw);
            for (Map.Entry<String, byte[]> entry : inputs.entrySet())
                Files.write(raw.resolve(entry.getKey() + ".class"), entry.getValue());
            ConstExprBuildProcessor.main(new String[]{raw.toString(), parallel.toString(), "--workers=2"});
            exercise(load(readClasses(parallel)));
        }
        rejectInvalid(dir);
        System.out.println("ReflectCall constructors: OK (allocation, widening, access, exceptions, constexpr, reprocessing)");
    }

    private static void exercise(Class<?> type) throws Exception {
        Object empty = type.getMethod("empty", Object[].class).invoke(null, (Object) null);
        equal("empty", type.getField("label").get(empty));
        Object a = type.getMethod("values", Object[].class).invoke(null, (Object)new Object[]{'A', "hello"});
        Object b = type.getMethod("values", Object[].class).invoke(null, (Object)new Object[]{(byte) 2, null});
        if (a == b) throw new AssertionError("constructor reused instance");
        equal(65L, type.getField("count").get(a));
        equal("hello", type.getField("label").get(a));
        equal(2L, type.getField("count").get(b));
        equal(null, type.getField("label").get(b));
        int before = type.getField("constructed").getInt(null);
        for (Object[] args : new Object[][]{null, {}, {1}, {1, "x", 2}, {1.5, "x"}, {null, "x"}, {1, 2}})
            expect(IllegalArgumentException.class, () -> type.getMethod("values", Object[].class).invoke(null, (Object) args));
        expect(IllegalArgumentException.class, () -> type.getMethod("empty", Object[].class).invoke(null, (Object)new Object[]{1}));
        equal(before, type.getField("constructed").getInt(null));
        Object ordered = type.getMethod("ordered").invoke(null);
        equal(12, type.getField("order").getInt(null));
        equal(8L, type.getField("count").get(ordered));
        equal("ordered", type.getField("label").get(ordered));
        expect(IllegalStateException.class, () -> type.getMethod("fail").invoke(null));
        equal(before + 2, type.getField("constructed").getInt(null));
        equal("array", type.getMethod("array", char[].class).invoke(null, (Object) "array".toCharArray()));
        equal("jdk", type.getMethod("jdk", String.class).invoke(null, "jdk").toString());
        equal(23, type.getMethod("folded").invoke(null));
    }

    private static void rejectInvalid(Path dir) throws Exception {
        String[] expressions = {
                "ReflectCall.newInstance(InvalidConstructor.class,\"(I)V\",1)",
                "ReflectCall.newInstance(InvalidConstructor.class,\"()I\")",
                "ReflectCall.newInstance(InvalidConstructor.class,descriptor)",
                "ReflectCall.newInstance(AbstractTarget.class,\"()V\")",
                "ReflectCall.newInstance(Runnable.class,\"()V\")",
                "ReflectCall.newInstance(Thread.State.class,\"()V\")",
                "ReflectCall.newInstance(PrivateTarget.class,\"()V\")"
        };
        String[] messages = {"unresolved member", "must return void", "direct literals", "cannot construct",
                "cannot construct", "cannot construct", "not accessible"};
        for (int i = 0; i < expressions.length; i++) {
            Path source = dir.resolve("InvalidConstructor.java");
            Files.write(source, ("import xh.xianhhh.macro.ReflectCall; class ParentTarget { public ParentTarget(int i) {} }"
                    + " abstract class AbstractTarget {} class PrivateTarget { private PrivateTarget() {} }"
                    + " public class InvalidConstructor extends ParentTarget { public InvalidConstructor() { super(1); }"
                    + " public static Object run(String descriptor) { return " + expressions[i] + "; } }")
                    .getBytes(StandardCharsets.UTF_8));
            compile(dir, source);
            Map<String, byte[]> classes = readClasses(dir);
            try {
                ConstExprTransformer.preScan(new ArrayList<>(classes.values()));
                throw new AssertionError("invalid constructor accepted: " + expressions[i]);
            } catch (ConstExprException expected) {
                if (!expected.getMessage().contains(messages[i])) throw expected;
            } finally { ConstExprTransformer.clear(); }
            if (i == expressions.length - 1) {
                String property = "xh.xianhhh.constexpr.checkAccessible";
                String previous = System.getProperty(property);
                try {
                    System.setProperty(property, "false");
                    ConstExprTransformer.preScan(new ArrayList<>(classes.values()));
                    byte[] bytes = new ConstExprTransformer().transform(classes.get("InvalidConstructor"));
                    ClassNode node = new ClassNode();
                    new ClassReader(bytes).accept(node, 0);
                    boolean found = false;
                    for (MethodNode method : node.methods) for (AbstractInsnNode insn : method.instructions)
                        if (insn instanceof MethodInsnNode) {
                            MethodInsnNode call = (MethodInsnNode) insn;
                            found |= call.owner.equals("PrivateTarget") && call.name.equals("<init>")
                                    && call.getOpcode() == Opcodes.INVOKESPECIAL;
                        }
                    if (!found) throw new AssertionError("unchecked constructor was not emitted");
                } finally {
                    if (previous == null) System.clearProperty(property); else System.setProperty(property, previous);
                    ConstExprTransformer.clear();
                }
            }
        }
    }

    private static Map<String, byte[]> readClasses(Path dir) throws Exception {
        Map<String, byte[]> result = new HashMap<>();
        try (DirectoryStream<Path> paths = Files.newDirectoryStream(dir, "*.class")) {
            for (Path path : paths) result.put(path.getFileName().toString().replace(".class", ""), Files.readAllBytes(path));
        }
        return result;
    }

    private static void compile(Path dir, Path file) {
        int exit = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-classpath",
                System.getProperty("java.class.path"), "-d", dir.toString(), file.toString());
        if (exit != 0) throw new AssertionError("constructor fixture compile: " + exit);
    }

    private static Class<?> load(Map<String, byte[]> classes) throws Exception {
        return new ClassLoader(ReflectConstructorTest.class.getClassLoader()) {
            @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = classes.get(name);
                if (bytes == null) return super.findClass(name);
                return defineClass(name, bytes, 0, bytes.length);
            }
        }.loadClass("ConstructorFixture");
    }

    private interface Checked { void run() throws Exception; }
    private static void expect(Class<? extends Throwable> expected, Checked action) throws Exception {
        try { action.run(); }
        catch (java.lang.reflect.InvocationTargetException error) {
            if (expected.isInstance(error.getCause())) return;
            throw error;
        }
        throw new AssertionError("expected " + expected.getName());
    }
    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected " + expected + ", got " + actual);
    }
}
