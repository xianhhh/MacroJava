package xh.xianhhh.macro;

/**
 * Explicit bytecode call markers. Class, member name and JVM method descriptor must
 * be literals. macroJava replaces these calls with ordinary JVM member instructions.
 * Access follows Java bytecode access rules; these markers do not bypass access checks.
 */
public final class ReflectCall {
    private ReflectCall() { }

    /** Invoke a static method. The descriptor includes parameters and return type, e.g. {@code (I)J}. */
    public static <T> T invokeStaticMethod(Class<?> owner, String name, String descriptor, Object... arguments) {
        throw untransformed();
    }

    /** Invoke an instance method, preserving virtual/interface dispatch. */
    public static <T> T invokeMethod(Class<?> owner, Object receiver, String name, String descriptor, Object... arguments) {
        throw untransformed();
    }

    /** Read a static field; primitive values are boxed for the generic result. */
    public static <T> T getStaticFieldValue(Class<?> owner, String name) {
        throw untransformed();
    }

    /** Read an instance field. */
    public static <T> T getFieldValue(Class<?> owner, Object receiver, String name) {
        throw untransformed();
    }

    private static IllegalStateException untransformed() {
        return new IllegalStateException("ReflectCall requires the macroJava bytecode transformation and literal member metadata");
    }
}
