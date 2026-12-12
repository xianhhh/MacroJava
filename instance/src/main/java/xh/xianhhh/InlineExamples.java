package xh.xianhhh;

import xh.xianhhh.macro.Inline;
import xh.xianhhh.macro.KeepJava;

/** Run with: gradlew run --args=inline. Inspect build/reports/macrojava/main-inline.tsv. */
@Inline
public final class InlineExamples {
    static final class Calculator {
        int base;
        Calculator(int base) { this.base = base; }
        int add(int value) { return base + value; }
    }

    // Dynamic arguments need method expansion, not compile-time evaluation of x.
    public static int dynamic(int x) { return new Calculator(3).add(x); }

    // Both branches refer to the same allocation. Field mutations become local stores.
    public static int aliases(int x, boolean change) {
        Calculator original = new Calculator(3);
        Calculator alias;
        if (change) alias = original;
        else alias = original;
        if (change) alias.base = x;
        return alias.add(4);
    }

    public interface Increment { default int apply(int x) { return x + 1; } }
    public static final class Incrementer implements Increment {}
    public static int defaultMethod(int x) {
        Increment receiver = new Incrementer();
        return receiver.apply(x);
    }

    // Object identity is observable, so this allocation remains at runtime.
    public static Object escapes() { return new Calculator(3); }

    @KeepJava
    public static int kept(int x) { return new Calculator(3).add(x); }

    public static void main(String[] args) {
        if (dynamic(9) != 12 || aliases(9, true) != 13 || aliases(9, false) != 7
                || defaultMethod(9) != 10 || kept(9) != 12 || escapes() == escapes())
            throw new AssertionError("instance inline changed runtime behavior");
        System.out.println("Inline: dynamic=12, aliases=13/7, default=10, escaped identity preserved");
    }
}
