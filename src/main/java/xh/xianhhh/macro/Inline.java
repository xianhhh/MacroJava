package xh.xianhhh.macro;

import java.lang.annotation.*;

/** Controls optional method-body inlining without requiring compile-time evaluation. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface Inline { boolean enabled() default true; }
