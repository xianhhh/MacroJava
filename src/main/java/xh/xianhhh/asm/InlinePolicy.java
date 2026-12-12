package xh.xianhhh.asm;

import org.objectweb.asm.tree.*;
import java.util.List;

final class InlinePolicy {
    static boolean enabled(ClassNode owner, MethodNode method) {
        if (!Boolean.parseBoolean(System.getProperty("xh.xianhhh.constexpr.inline", "true"))) return false;
        if (excluded(owner.visibleAnnotations) || excluded(owner.invisibleAnnotations)
                || excluded(method.visibleAnnotations) || excluded(method.invisibleAnnotations)) return false;
        String patterns = System.getProperty("xh.xianhhh.constexpr.inlineExclude", "");
        String name = owner.name.replace('/', '.') + "#" + method.name;
        for (String pattern : patterns.split(",")) {
            pattern = pattern.trim();
            if (!pattern.isEmpty() && (name.equals(pattern)
                    || pattern.endsWith("*") && name.startsWith(pattern.substring(0, pattern.length() - 1)))) return false;
        }
        return true;
    }
    static boolean requested(ClassNode owner, MethodNode method) {
        return marked(owner.visibleAnnotations) || marked(owner.invisibleAnnotations)
                || marked(method.visibleAnnotations) || marked(method.invisibleAnnotations);
    }
    private static boolean marked(List<AnnotationNode> annotations) {
        if (annotations != null) for (AnnotationNode annotation : annotations)
            if (annotation.desc.equals("Lxh/xianhhh/macro/Inline;")) return true;
        return false;
    }
    private static boolean excluded(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (AnnotationNode annotation : annotations) {
            if (annotation.desc.equals("Lxh/xianhhh/macro/KeepJava;")) return true;
            if (annotation.desc.equals("Lxh/xianhhh/macro/Inline;") && annotation.values != null)
                for (int i = 0; i < annotation.values.size(); i += 2)
                    if (annotation.values.get(i).equals("enabled") && Boolean.FALSE.equals(annotation.values.get(i + 1))) return true;
        }
        return false;
    }
    static int maxBodyInstructions() { return positive("inlineMaxInstructions", 128); }
    static int maxGrowth() { return positive("inlineMaxGrowth", 1024); }
    private static int positive(String option, int fallback) {
        int value = Integer.getInteger("xh.xianhhh.constexpr." + option, fallback);
        if (value < 1) throw new IllegalArgumentException(option + " must be positive");
        return value;
    }
}
