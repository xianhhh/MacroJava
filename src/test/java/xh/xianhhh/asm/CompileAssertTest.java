package xh.xianhhh.asm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import javax.tools.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Assertions run without call sites and cannot be disabled by optimization settings. */
final class CompileAssertTest {
    static void verify() throws Exception {
        String mode = System.getProperty("xh.xianhhh.constexpr.mode");
        String config = System.getProperty("macrojava.assert.test");
        Path dir = Files.createTempDirectory("compile-assert");
        String pass = "import xh.xianhhh.macro.*;\n"
                + "public class PassingChecks {\n"
                + " @ConstExpr(\"8080\") static int port;\n"
                + " @ConstExpr(values={\"2\",\"3\",\"5\"}) static int[] table;\n"
                + " @ConstExpr(build=\"System.getProperty(\\\"macrojava.assert.test\\\", \\\"true\\\").equals(\\\"true\\\")\") static boolean configured;\n"
                + " @CompileAssert(message=\"invalid port\") private static boolean portCheck() { return port>0 && port<65536; }\n"
                + " @CompileAssert(message=\"invalid table\") private static boolean tableCheck() { return table.length==3 && sum(table)==10; }\n"
                + " static int sum(int[] a) { int n=0; for(int v:a) n+=v; return n; }\n"
                + " @CompileAssert(message=\"configuration disabled\") private static boolean configCheck() { return configured; }\n"
                + " public static int run() { return 1; }\n} ";
        byte[] passing = compile(dir, "PassingChecks", pass, true);
        String fail = "import xh.xianhhh.macro.*;\npublic class FailedChecks {\n"
                + " @CompileAssert(message=\"port out of range\")\n static boolean portCheck() {\n  return false;\n }\n"
                + " @CompileAssert(message=\"table size mismatch\")\n static boolean tableCheck() { return false; }\n}";
        byte[] failing = compile(dir, "FailedChecks", fail, true);
        byte[] unknown = compile(dir, "UnknownCheck", "import xh.xianhhh.macro.*;\npublic class UnknownCheck {"
                + " static int runtimeValue; @CompileAssert(message=\"requires constant\")"
                + " static boolean check() { return runtimeValue>0; } }", true);
        try {
            System.setProperty("macrojava.assert.test", "true");
            for (String setting : new String[]{"SMART", "TAG"}) {
                System.setProperty("xh.xianhhh.constexpr.mode", setting);
                for (boolean strict : new boolean[]{true, false}) {
                    ConstExprTransformer.preScan(Collections.singletonList(passing), Collections.emptyList(), strict);
                    byte[] output;
                    try { output = new ConstExprTransformer().transform(passing); }
                    finally { ConstExprTransformer.clear(); }
                    ClassNode node = new ClassNode(); new ClassReader(output).accept(node, 0);
                    for (MethodNode method : node.methods) {
                        for (List<AnnotationNode> annotations : Arrays.asList(method.visibleAnnotations, method.invisibleAnnotations))
                            if (annotations != null) for (AnnotationNode marker : annotations)
                                if (CompileAssertSupport.DESC.equals(marker.desc)) throw new AssertionError("assertion marker retained");
                        if (method.name.equals("run")) for (AbstractInsnNode insn : method.instructions)
                            if (insn instanceof MethodInsnNode) throw new AssertionError("runtime assertion call added");
                    }
                    // Reprocessing transformed output must not run the removed assertion marker again.
                    ConstExprTransformer.preScan(Collections.singletonList(output), Collections.emptyList(), strict);
                    ConstExprTransformer.clear();
                    reject(failing, strict, "FailedChecks.java:5", "portCheck()Z", "port out of range", "table size mismatch");
                    reject(unknown, strict, "UnknownCheck.java", "could not evaluate", "requires constant");
                }
            }
            System.setProperty("macrojava.assert.test", "false");
            reject(passing, true, "configuration disabled", "configCheck()Z");
            System.setProperty("macrojava.assert.test", "true");
            byte[] noLines = compile(dir, "FailedChecks", fail, false);
            reject(noLines, true, "FailedChecks", "portCheck()Z", "port out of range");
            byte[] expression = compile(dir, "ExpressionCheck", "import xh.xianhhh.macro.*; public class ExpressionCheck {"
                    + " @ConstExpr(\"n > 0\") static boolean positive(int n) { return false; }"
                    + " @CompileAssert static boolean check() { return positive(1); } }", true);
            ConstExprTransformer.preScan(Collections.singletonList(expression), Collections.emptyList(), false);
            ConstExprTransformer.clear();
            verifyDeclarations(dir);
            verifyBuild(dir, passing, failing);
        } finally {
            restore("xh.xianhhh.constexpr.mode", mode);
            restore("macrojava.assert.test", config);
            ConstExprTransformer.clear();
        }
        System.out.println("CompileAssert: OK (SMART/TAG, strict/non-strict, source diagnostics, processor, workers)");
    }

    private static void verifyDeclarations(Path dir) throws Exception {
        String[] methods = {"boolean check() { return true; }", "static boolean check(int n) { return true; }",
                "static int check() { return 1; }", "static native boolean check();"};
        for (String method : methods) {
            String source = "import xh.xianhhh.macro.CompileAssert;\npublic class InvalidCheck {\n @CompileAssert " + method + "\n}";
            byte[] bytes = compile(dir, "InvalidCheck", source, true);
            reject(bytes, false, "requires a concrete static boolean method with no parameters");
            Path file = dir.resolve("InvalidCheck.java");
            DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
            JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
            try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
                Boolean ok = compiler.getTask(null, manager, diagnostics,
                        Arrays.asList("-classpath", System.getProperty("java.class.path"), "-d", dir.toString(),
                                "-processor", "xh.xianhhh.processor.ConstExprAnnotationProcessor"),
                        null, manager.getJavaFileObjects(file.toFile())).call();
                if (Boolean.TRUE.equals(ok)) throw new AssertionError("processor accepted invalid assertion");
                boolean located = false;
                for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics())
                    located |= diagnostic.getKind() == Diagnostic.Kind.ERROR && diagnostic.getLineNumber() == 3
                            && diagnostic.getMessage(Locale.ROOT).contains("@CompileAssert");
                if (!located) throw new AssertionError("processor diagnostic missing source location");
            }
        }
    }

    private static void verifyBuild(Path dir, byte[] passing, byte[] failing) throws Exception {
        Path input = dir.resolve("build-input"), output = dir.resolve("build-output");
        Files.createDirectories(input);
        Files.write(input.resolve("PassingChecks.class"), passing);
        Files.write(input.resolve("Padding.class"), compile(dir, "Padding", "public class Padding {}", true));
        ConstExprBuildProcessor.main(new String[]{input.toString(), output.toString(), "--workers=2"});
        if (!Files.exists(output.resolve("PassingChecks.class"))) throw new AssertionError("assertion build output missing");
        Files.write(input.resolve("FailedChecks.class"), failing);
        Path failedOutput = dir.resolve("failed-output");
        try {
            ConstExprBuildProcessor.main(new String[]{input.toString(), failedOutput.toString(), "--workers=1"});
            throw new AssertionError("failed assertion build succeeded");
        } catch (ConstExprException expected) {
            if (!expected.getMessage().contains("port out of range")) throw expected;
        }
        if (Files.exists(failedOutput.resolve("FailedChecks.class"))) throw new AssertionError("failed class published");
    }

    private static void reject(byte[] bytes, boolean strict, String... parts) {
        try {
            ConstExprTransformer.preScan(Collections.singletonList(bytes), Collections.emptyList(), strict);
            throw new AssertionError("assertion unexpectedly passed");
        } catch (ConstExprException expected) {
            for (String part : parts) if (!expected.getMessage().contains(part))
                throw new AssertionError("missing diagnostic " + part + ": " + expected.getMessage());
        } finally { ConstExprTransformer.clear(); }
    }

    private static byte[] compile(Path dir, String name, String source, boolean debug) throws Exception {
        Path file = dir.resolve(name + ".java");
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
        int exit = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", debug ? "-g" : "-g:none",
                "-classpath", System.getProperty("java.class.path"), "-d", dir.toString(), file.toString());
        if (exit != 0) throw new AssertionError("assertion fixture compilation failed");
        return Files.readAllBytes(dir.resolve(name + ".class"));
    }

    private static void restore(String property, String value) {
        if (value == null) System.clearProperty(property); else System.setProperty(property, value);
    }
}
