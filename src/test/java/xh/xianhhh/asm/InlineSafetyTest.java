package xh.xianhhh.asm;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import javax.tools.ToolProvider;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Runtime equivalence, rollback fault injection and observable effect guards. */
final class InlineSafetyTest {
    static void verify() throws Exception {
        MethodNode original = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "value", "()I", null, null);
        original.instructions.add(new InsnNode(Opcodes.ICONST_3));
        original.instructions.add(new InsnNode(Opcodes.IRETURN));
        original.maxStack = 1;
        InlineMethodTransaction.Result generated = InlineMethodTransaction.apply("Probe", original, candidate -> {
            candidate.instructions.clear();
            throw new IllegalStateException("injected generation failure");
        });
        require(generated.method == original && generated.failure == InlineDiagnostics.Outcome.GENERATION_FAILED,
                "generation rollback");
        InlineMethodTransaction.Result invalid = InlineMethodTransaction.apply("Probe", original,
                candidate -> candidate.instructions.set(candidate.instructions.getFirst(), new InsnNode(Opcodes.ACONST_NULL)));
        require(invalid.method == original && invalid.failure == InlineDiagnostics.Outcome.VERIFICATION_FAILED,
                "verification rollback");
        require(original.instructions.getFirst().getOpcode() == Opcodes.ICONST_3, "original method retained");
        Path directory = Files.createTempDirectory("inline-safety-");
        String source = "public class InlineSafety {\n"
                + "static class Pure { int n; Pure(int n) {this.n=n;} int value(){return 24/n;} }\n"
                + "static class Volatile { volatile int n; Volatile(int n){this.n=n;} int value(){return n;} }\n"
                + "static class Locked { int n; Locked(int n){this.n=n;} synchronized int value(){return n;} }\n"
                + "static class Init { static int mark=init(); static int init(){effects++;return 1;} int value(){return 7;} }\n"
                + "public static int effects;\n"
                + "public static int good(){return new Pure(3).value();}\n"
                + "public static int fail(){return new Pure(0).value();}\n"
                + "public static int volatileRead(){return new Volatile(9).value();}\n"
                + "public static int locked(){return new Locked(6).value();}\n"
                + "public static int initialized(){return new Init().value()+effects;}\n"
                + "public static int nullable(){Pure p=null; return p.value();}\n"
                + "public static int partial(int x){return new Pure(3).n+x;}\n"
                + "public static int mutate(int x, boolean b){Pure p=new Pure(3);if(b)p.n=x;return p.n;}\n"
                + "public static Object escape(){return new Pure(3);}\n"
                + "public static int loop(){Pure prev=null;int sum=0;for(int i=1;i<4;i++){Pure p=new Pure(i);if(prev!=null)sum+=prev.n;prev=p;}return sum;}\n"
                + "public static class Helper { int n; Helper(int n){this.n=n;} private int get(){return n;} int value(){return twice(get());} static int twice(int x){return x*2;} }\n"
                + "public static int helper(){return new Helper(3).value();}\n"
                + "public static class Node { public Node next; public Node other; public int n; public Node(){} }\n"
                + "public static class Results { public Results(){} String text(){return \"ok\";} int[] array(){return new int[]{1,2};} int[] large(){return new int[70000];} Node cycle(){Node n=new Node();n.next=n;n.n=42;return n;} Node shared(){Node root=new Node();Node leaf=new Node();root.next=leaf;root.other=leaf;return root;} }\n"
                + "public static String text(){return new Results().text();}\n"
                + "public static int[] array(){return new Results().array();}\n"
                + "public static int[] large(){return new Results().large();}\n"
                + "public static class ConstantInit { static int n=3; int get(){return 9;} }\n"
                + "public static int constantInit(){return new ConstantInit().get();}\n"
                + "public static int parentChain(){return new Child().add(9);}\n"
                + "public static Node cycle(){return new Results().cycle();}\n"
                + "public static Node shared(){return new Results().shared();}\n"
                + "public interface Add { default int add(int x){return x+4;} }\n"
                + "public static class Parent { public int add(int x){return x+2;} }\n"
                + "public static class Child extends Parent {}\n"
                + "public static class Default implements Add {}\n"
                + "public static int inherited(int x){Parent p=new Child(); return p.add(x);}\n"
                + "public static int defaultCall(int x){Add p=new Default(); return p.add(x);}\n"
                + "public static int aliases(int x, boolean b){Pure p=new Pure(3); Pure a; if(b)a=p;else a=p; return a.value()+x;}\n"
                + "public static int ambiguous(boolean b){Pure p=b?new Pure(3):new Pure(4);return p.value();}\n"
                + "@xh.xianhhh.macro.KeepJava public static int kept(int x){return new Child().add(x);}\n"
                + "@xh.xianhhh.macro.Inline(enabled=false) public static int disabled(int x){return new Child().add(x);}\n"
                + "}\n";
        Path java = directory.resolve("InlineSafety.java");
        Files.write(java, source.getBytes(StandardCharsets.UTF_8));
        require(ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-g", "-classpath", System.getProperty("java.class.path"), "-d",
                directory.toString(), java.toString()) == 0, "fixture compilation");
        List<byte[]> inputs = new ArrayList<>();
        try (java.util.stream.Stream<Path> paths = Files.list(directory)) {
            for (Path path : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".class"))::iterator)
                inputs.add(Files.readAllBytes(path));
        }
        ConstExprTransformer.preScan(inputs);
        Map<String, byte[]> output = new HashMap<>();
        try {
            for (byte[] bytes : inputs) {
                byte[] transformed = new ConstExprTransformer().transform(bytes);
                output.put(new ClassReader(transformed).getClassName(), transformed);
            }
            ClassNode node = new ClassNode();
            new ClassReader(output.get("InlineSafety")).accept(node, 0);
            require(calls(node, "good") == 0, "good method still optimized after another method fails");
            require(calls(node, "fail") == 2, "throwing evaluation retains runtime constructor and call");
            require(calls(node, "volatileRead") == 1 && fields(node, "volatileRead") > 0, "volatile access preserved");
            require(calls(node, "locked") == 2, "monitor preserved");
            require(calls(node, "initialized") == 1, "class initialization allocation preserved");
            require(calls(node, "inherited") == 1, "inherited target expansion");
            require(calls(node, "defaultCall") == 1, "interface default target expansion");
            require(calls(node, "aliases") == 0, "alias across control flow expansion");
            require(calls(node, "ambiguous") == 3, "ambiguous dispatch retained");
            require(calls(node, "kept") == 2 && calls(node, "disabled") == 2, "method policy");
            require(calls(node, "partial") == 0 && fields(node, "partial") == 0, "dynamic scalar replacement");
            require(calls(node, "mutate") == 0 && fields(node, "mutate") == 0, "branch field mutation locals");
            require(calls(node, "escape") == 1, "escaping allocation retained");
            require(calls(node, "loop") == 1, "loop allocation identity retained");
            require(calls(node, "helper") == 0, "interprocedural pure helper folding");
            require(calls(node, "text") == 0, "string result materialization");
            require(calls(node, "array") <= 1, "array result materialization");
            require(calls(node, "cycle") == 1 && calls(node, "shared") == 1, "graph factory materialization");
            require(calls(node, "constantInit") == 0, "constant-only initialization proof");
            require(calls(node, "parentChain") == 0, "pure parent constructor chain");
            require(calls(node, "large") == 2, "allocation budget fallback");
            String report = InlineDiagnostics.report();
            require(report.contains("inline allocation budget exceeded"), "allocation budget diagnostic");
            require(report.contains("EVALUATION_FAILED") && report.contains("INELIGIBLE") && report.contains("SUCCESS"),
                    "classified diagnostics");
            require(report.contains("InlineSafety\tgood()I\t7\t"), "source-located diagnostic");
            ClassLoader loader = new ClassLoader(InlineSafetyTest.class.getClassLoader()) {
                @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
                    byte[] bytes = output.get(name.replace('.', '/'));
                    if (bytes == null) throw new ClassNotFoundException(name);
                    return defineClass(name, bytes, 0, bytes.length);
                }
            };
            Class<?> fixture = loader.loadClass("InlineSafety");
            require(fixture.getMethod("good").invoke(null).equals(8), "folded runtime result");
            require(fixture.getMethod("partial", int.class).invoke(null, 8).equals(11), "partial dynamic result");
            require(fixture.getMethod("mutate", int.class, boolean.class).invoke(null, 8, true).equals(8), "mutated field");
            require(fixture.getMethod("mutate", int.class, boolean.class).invoke(null, 8, false).equals(3), "unmutated field");
            require(fixture.getMethod("escape").invoke(null) != fixture.getMethod("escape").invoke(null), "fresh escaped identity");
            require(fixture.getMethod("loop").invoke(null).equals(3), "loop separate object identities");
            require(fixture.getMethod("helper").invoke(null).equals(6), "pure helper result");
            require(fixture.getMethod("constantInit").invoke(null).equals(9), "constant initialization result");
            require(fixture.getMethod("parentChain").invoke(null).equals(11), "parent constructor result");
            require(fixture.getMethod("text").invoke(null).equals("ok"), "string result");
            int[] first = (int[]) fixture.getMethod("array").invoke(null);
            first[0] = 99;
            require(((int[]) fixture.getMethod("array").invoke(null))[0] == 1, "array result isolation");
            Object cycle = fixture.getMethod("cycle").invoke(null);
            require(cycle.getClass().getField("next").get(cycle) == cycle, "cycle identity");
            require(cycle.getClass().getField("n").getInt(cycle) == 42, "cycle fields");
            Object shared = fixture.getMethod("shared").invoke(null);
            require(shared.getClass().getField("next").get(shared) == shared.getClass().getField("other").get(shared), "shared identity");
            require(shared != fixture.getMethod("shared").invoke(null), "graph result isolation");
            require(fixture.getMethod("inherited", int.class).invoke(null, 9).equals(11), "dynamic inherited argument");
            require(fixture.getMethod("defaultCall", int.class).invoke(null, 9).equals(13), "default interface result");
            require(fixture.getMethod("aliases", int.class, boolean.class).invoke(null, 2, true).equals(10), "alias true");
            require(fixture.getMethod("aliases", int.class, boolean.class).invoke(null, 2, false).equals(10), "alias false");
            require(fixture.getMethod("initialized").invoke(null).equals(8), "initialization effect");
            require(fixture.getMethod("volatileRead").invoke(null).equals(9), "volatile runtime result");
            require(fixture.getMethod("locked").invoke(null).equals(6), "synchronized runtime result");
            for (String method : Arrays.asList("fail", "nullable")) {
                try { fixture.getMethod(method).invoke(null); throw new AssertionError("missing exception"); }
                catch (java.lang.reflect.InvocationTargetException expected) {
                    require(method.equals("fail") ? expected.getCause() instanceof ArithmeticException
                            : expected.getCause() instanceof NullPointerException, "runtime exception preserved");
                }
            }
        } finally { ConstExprTransformer.clear(); }
        Path serial = directory.resolve("serial"), parallel = directory.resolve("parallel");
        ConstExprBuildProcessor.main(new String[] {directory.toString(), serial.toString(), "--workers=1",
                "--report=" + directory.resolve("serial.tsv")});
        // Processor input walks recursively, so remove generated classes before the second scan.
        try (java.util.stream.Stream<Path> paths = Files.walk(serial)) {
            for (Path path : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) Files.delete(path);
        }
        ConstExprBuildProcessor.main(new String[] {directory.toString(), parallel.toString(), "--workers=2",
                "--report=" + directory.resolve("parallel.tsv")});
        require(Arrays.equals(Files.readAllBytes(directory.resolve("serial-inline.tsv")),
                Files.readAllBytes(directory.resolve("parallel-inline.tsv"))), "serial/worker diagnostics parity");
        String previous = System.getProperty("xh.xianhhh.constexpr.inline");
        try {
            System.setProperty("xh.xianhhh.constexpr.inline", "false");
            ConstExprTransformer.preScan(inputs);
            for (byte[] input : inputs) if (new ClassReader(input).getClassName().equals("InlineSafety")) {
                ClassNode disabled = new ClassNode();
                new ClassReader(new ConstExprTransformer().transform(input)).accept(disabled, 0);
                require(calls(disabled, "good") == 2, "global inline switch");
            }
        } finally {
            if (previous == null) System.clearProperty("xh.xianhhh.constexpr.inline");
            else System.setProperty("xh.xianhhh.constexpr.inline", previous);
            ConstExprTransformer.clear();
        }
    }
    private static int fields(ClassNode node, String name) {
        int count = 0;
        for (MethodNode method : node.methods) if (method.name.equals(name))
            for (AbstractInsnNode instruction : method.instructions) if (instruction instanceof FieldInsnNode) count++;
        return count;
    }
    private static int calls(ClassNode node, String name) {
        int count = 0;
        for (MethodNode method : node.methods) if (method.name.equals(name))
            for (AbstractInsnNode instruction : method.instructions) if (instruction instanceof MethodInsnNode) count++;
        return count;
    }
    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
