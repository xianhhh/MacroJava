package xh.xianhhh.macro;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Evaluate a no-argument static boolean method during bytecode transformation.
 * A false result or an expression that cannot be evaluated fails the build.
 * The method need not be called or also annotated with {@link ConstExpr}.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface CompileAssert {
    /** Description included in a failed assertion's build diagnostic. */
    String message() default "Compile-time assertion failed";
}
