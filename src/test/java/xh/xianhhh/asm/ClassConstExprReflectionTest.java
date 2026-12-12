package xh.xianhhh.asm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import javax.tools.ToolProvider;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** The class marker must fold constants read through a shared reflection helper. */
final class ClassConstExprReflectionTest {
    static void verify() throws Exception {
        Path dir = Files.createTempDirectory("class-constexpr-reflection");
        Path constants = dir.resolve("ReflectionConstants.java");
        Path source = dir.resolve("ClassReflection.java");
        Path initialized = dir.resolve("InitializedConstants.java");
        Files.write(initialized, ("public class InitializedConstants { public static final int VALUE=7;"
                + " static { System.setProperty(\"macrojava.must.not.initialize\",\"initialized\"); } }")
                .getBytes(StandardCharsets.UTF_8));
        Files.write(constants, ("public class ReflectionConstants {"
                + " private static final double PI=3.141592653589793;"
                + " private static final int COUNT=42; private static final long BIG=12345678901L;"
                + " private static final byte SMALL=7; private static final String TEXT=\"constant\";"
                + " private static int mutable; }")
                .getBytes(StandardCharsets.UTF_8));
        Files.write(source, ("import xh.xianhhh.macro.ConstExpr; import java.lang.reflect.Field;"
                + " @ConstExpr public class ClassReflection {"
                + " private static Field field(String name) { try { Field f=ReflectionConstants.class.getDeclaredField(name); f.setAccessible(true); return f; } catch(NoSuchFieldException e) { throw new RuntimeException(e); } }"
                + " public static double pi() { try { return field(\"PI\").getDouble(null); } catch(IllegalAccessException e) { throw new RuntimeException(e); } }"
                + " public static int count() { try { return field(\"COUNT\").getInt(null); } catch(IllegalAccessException e) { throw new RuntimeException(e); } }"
                + " public static long big() { try { return field(\"BIG\").getLong(null); } catch(IllegalAccessException e) { throw new RuntimeException(e); } }"
                + " public static double widened() { try { return field(\"SMALL\").getDouble(null); } catch(IllegalAccessException e) { throw new RuntimeException(e); } }"
                + " public static String text() { try { return (String)field(\"TEXT\").get(null); } catch(IllegalAccessException e) { throw new RuntimeException(e); } }"
                + " public static int mutable() { try { return field(\"mutable\").getInt(null); } catch(IllegalAccessException e) { throw new RuntimeException(e); } }"
                + " public static int denied() throws Exception { return ReflectionConstants.class.getDeclaredField(\"COUNT\").getInt(null); }"
                + " public static byte narrowing() throws Exception { return field(\"COUNT\").getByte(null); }"
                + " public static int initialization() throws Exception { return InitializedConstants.class.getField(\"VALUE\").getInt(null); }"
                + " public static int run() { return count()+(int)widened(); }"
                + " public static double runPi() { return pi(); }"
                + " public static long runBig() { return big(); }"
                + " public static String runText() { return text(); } }").getBytes(StandardCharsets.UTF_8));
        int status=ToolProvider.getSystemJavaCompiler().run(null,null,null,"-proc:none","-classpath",
                System.getProperty("java.class.path"),"-d",dir.toString(),constants.toString(),source.toString(),initialized.toString());
        if(status!=0) throw new AssertionError("class reflection fixture compilation failed");
        byte[] input=Files.readAllBytes(dir.resolve("ClassReflection.class"));
        byte[] fields=Files.readAllBytes(dir.resolve("ReflectionConstants.class"));
        byte[] initializedBytes=Files.readAllBytes(dir.resolve("InitializedConstants.class"));
        String oldMode=System.getProperty("xh.xianhhh.constexpr.mode");
        String oldCheck=System.getProperty("xh.xianhhh.constexpr.checkLegit");
        try {
            for(String check:new String[]{"true","false"}) {
                System.setProperty("xh.xianhhh.constexpr.mode","TAG");
                System.setProperty("xh.xianhhh.constexpr.checkLegit",check);
                ConstExprTransformer.preScan(Arrays.asList(input,fields,initializedBytes),Collections.<Path>emptyList(),Boolean.parseBoolean(check));
                byte[] output=new ConstExprTransformer().transform(input);
                ClassNode node=new ClassNode(); new ClassReader(output).accept(node,0);
                for(MethodNode method:node.methods) {
                    if(!method.name.startsWith("run")) continue;
                    for(AbstractInsnNode instruction:method.instructions)
                        if(instruction instanceof MethodInsnNode)
                            throw new AssertionError("class @ConstExpr retained reflection helper call: "+((MethodInsnNode)instruction).name);
                }
                Class<?> fixture=new ClassLoader(ClassConstExprReflectionTest.class.getClassLoader()) {
                    Class<?> define(){ return defineClass("ClassReflection",output,0,output.length); }
                }.define();
                if(!Integer.valueOf(49).equals(fixture.getMethod("run").invoke(null))) throw new AssertionError("class reflection result");
                if(!Double.valueOf(Math.PI).equals(fixture.getMethod("runPi").invoke(null))) throw new AssertionError("pi did not fold");
                if(!Long.valueOf(12345678901L).equals(fixture.getMethod("runBig").invoke(null))) throw new AssertionError("long did not fold");
                if(!"constant".equals(fixture.getMethod("runText").invoke(null))) throw new AssertionError("reference did not fold");
                for(String name:new String[]{"mutable","denied","narrowing","initialization"}) {
                    boolean retained=false;
                    for(MethodNode method:node.methods) if(method.name.equals(name))
                        for(AbstractInsnNode instruction:method.instructions) retained|=instruction instanceof MethodInsnNode;
                    if(!retained) throw new AssertionError("unsafe reflection folded: "+name);
                }
                ConstExprTransformer.clear();
                if(System.getProperty("macrojava.must.not.initialize") != null)
                    throw new AssertionError("constant owner was initialized during transformation");
            }
        } finally {
            if(oldMode==null) System.clearProperty("xh.xianhhh.constexpr.mode"); else System.setProperty("xh.xianhhh.constexpr.mode",oldMode);
            if(oldCheck==null) System.clearProperty("xh.xianhhh.constexpr.checkLegit"); else System.setProperty("xh.xianhhh.constexpr.checkLegit",oldCheck);
            ConstExprTransformer.clear();
        }
        System.out.println("Class @ConstExpr reflection constants: OK (strict/non-strict; no target initialization)");
    }
}
