package xh.xianhhh.macro;

import java.lang.annotation.*;

/** Preserves runtime method bodies from optional instance inlining. */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface KeepJava {  }
