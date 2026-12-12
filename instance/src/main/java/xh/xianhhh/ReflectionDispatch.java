package xh.xianhhh;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Ordinary reflection keeps its results and exception contract after optional ASM dispatch. */
public final class ReflectionDispatch {
    public int value = 7;
    public int add(int amount) { return value + amount; }
    public int fail() { throw new IllegalStateException("example failure"); }

    public static void main(String[] args) throws Exception {
        ReflectionDispatch receiver = new ReflectionDispatch();
        Method add = ReflectionDispatch.class.getMethod("add", int.class);
        Field field = ReflectionDispatch.class.getField("value");
        int before = (Integer) field.get(receiver);
        field.setInt(receiver, 10);
        int result = (Integer) add.invoke(receiver, 5);
        if (before != 7 || field.getInt(receiver) != 10 || result != 15)
            throw new AssertionError("reflection result changed");
        try {
            ReflectionDispatch.class.getMethod("fail").invoke(receiver);
            throw new AssertionError("missing InvocationTargetException");
        } catch (InvocationTargetException expected) {
            if (!(expected.getCause() instanceof IllegalStateException)) throw expected;
        }
        System.out.println("Field.get=7, Field.setInt=10, Method.invoke=15, exception wrapper=OK");
    }
}
