package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

import java.util.*;

/** Mandatory build assertions, independent of call-site optimization selection. */
final class CompileAssertSupport {
    static final String DESC = "Lxh/xianhhh/macro/CompileAssert;";

    private CompileAssertSupport() { }

    static void verify(List<ClassNode> classes, Map<String, ConstExprValue> fields, ConstExprMethodEvaluator methods) {
        boolean found = false;
        for (ClassNode owner : classes) for (MethodNode method : owner.methods)
            found |= annotation(method) != null;
        if (!found) return;

        // Keep assertion call caches separate from optimization call caches.
        ConstExprMethodEvaluator evaluator = methods.newEvaluationSession();

        List<String> failures = new ArrayList<>();
        for (ClassNode owner : classes) for (MethodNode method : owner.methods) {
            AnnotationNode marker = annotation(method);
            if (marker == null) continue;
            String prefix = location(owner, method) + ": error: @CompileAssert "
                    + owner.name.replace('/', '.') + "." + method.name + method.desc + ": ";
            if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE | Opcodes.ACC_ABSTRACT)) != Opcodes.ACC_STATIC
                    || !"()Z".equals(method.desc)) {
                failures.add(prefix + "requires a concrete static boolean method with no parameters");
                continue;
            }
            String message = message(marker);
            try {
                // Execute the actual assertion body, even if it also has a ConstExpr value.
                ConstExprValue result = new ConstExprInterpreter(new HashMap<>(fields), evaluator::invoke)
                        .execute(owner.name, method, null, Collections.emptyList());
                Object value = result == null ? null : result.value;
                if (!(value instanceof Boolean) && !(value instanceof Number)) {
                    failures.add(prefix + message + " (result is not a boolean)");
                } else if (!(Boolean.TRUE.equals(value) || value instanceof Number && ((Number) value).intValue() != 0)) {
                    failures.add(prefix + message + " (returned false)");
                }
            } catch (RuntimeException error) {
                failures.add(prefix + message + " (could not evaluate: " + error.getMessage() + ")");
            }
        }
        if (!failures.isEmpty()) throw new ConstExprException(String.join("\n", failures));
    }

    private static AnnotationNode annotation(MethodNode method) {
        for (List<AnnotationNode> annotations : Arrays.asList(method.visibleAnnotations, method.invisibleAnnotations))
            if (annotations != null) for (AnnotationNode annotation : annotations)
                if (DESC.equals(annotation.desc)) return annotation;
        return null;
    }

    private static String message(AnnotationNode marker) {
        if (marker.values != null) for (int i = 0; i < marker.values.size(); i += 2)
            if ("message".equals(marker.values.get(i))) return (String) marker.values.get(i + 1);
        return "Compile-time assertion failed";
    }

    private static String location(ClassNode owner, MethodNode method) {
        String source = owner.sourceFile == null ? owner.name.replace('/', '.') : owner.sourceFile;
        if (owner.sourceFile != null && owner.name.contains("/"))
            source = owner.name.substring(0, owner.name.lastIndexOf('/') + 1) + source;
        for (AbstractInsnNode instruction : method.instructions)
            if (instruction instanceof LineNumberNode) return source + ":" + ((LineNumberNode) instruction).line;
        return source;
    }
}
