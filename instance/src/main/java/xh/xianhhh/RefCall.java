package xh.xianhhh;

import xh.xianhhh.macro.ReflectCall;

/** Explicit markers work even when replaceReflection is false. */
public final class RefCall {
    private static final long BASE = 40L;
    private final int value;

    private RefCall(int value) { this.value = value; }
    private static long add(long left, int right) { return left + right; }
    private String greet(String name) { return name + ": " + value; }

    public static void main(String[] args) {
        RefCall receiver = new RefCall(7);
        // Private members are accessible because the generated instructions are in this class.
        long sum = ReflectCall.<Long>invokeStaticMethod(RefCall.class, "add", "(JI)J", 40L, 2);
        String greeting = ReflectCall.invokeMethod(RefCall.class, receiver, "greet",
                "(Ljava/lang/String;)Ljava/lang/String;", "hello");
        long base = ReflectCall.<Long>getStaticFieldValue(RefCall.class, "BASE");
        int value = ReflectCall.<Integer>getFieldValue(RefCall.class, receiver, "value");
        if (sum != 42 || base != 40 || value != 7 || !"hello: 7".equals(greeting))
            throw new AssertionError("ReflectCall result changed");
        System.out.println("static method=" + sum + ", instance method=" + greeting
                + ", static field=" + base + ", instance field=" + value);
    }
}
