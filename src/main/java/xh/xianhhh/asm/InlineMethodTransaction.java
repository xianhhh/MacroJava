package xh.xianhhh.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import java.util.function.Consumer;

/** Rewrite a detached method; no failed candidate is installed in its owner. */
final class InlineMethodTransaction {
    static final class Result {
        final MethodNode method;
        final InlineDiagnostics.Outcome failure;
        final String reason;
        Result(MethodNode method, InlineDiagnostics.Outcome failure, String reason) {
            this.method = method; this.failure = failure; this.reason = reason;
        }
    }
    static Result apply(String owner, MethodNode original, Consumer<MethodNode> rewrite) {
        return apply(owner, original, rewrite, candidate -> {});
    }
    static Result apply(String owner, MethodNode original, Consumer<MethodNode> rewrite, Consumer<MethodNode> verify) {
        MethodNode candidate = new MethodNode(Opcodes.ASM9, original.access, original.name,
                original.desc, original.signature, original.exceptions.toArray(new String[0]));
        original.accept(candidate);
        try {
            rewrite.accept(candidate);
        } catch (RuntimeException failure) {
            return new Result(original, InlineDiagnostics.Outcome.GENERATION_FAILED, failure.toString());
        }
        try {
            new Analyzer<>(new BasicVerifier()).analyze(owner, candidate);
            verify.accept(candidate);
            org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
            writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
            candidate.accept(writer);
            writer.visitEnd();
            writer.toByteArray();
        } catch (Exception failure) {
            return new Result(original, InlineDiagnostics.Outcome.VERIFICATION_FAILED, failure.toString());
        }
        return new Result(candidate, null, "");
    }
}
