# 可运行示例 / Runnable examples

在仓库根目录进入 `instance`。需要 JDK 17 或更高版本；此项目通过 `includeBuild('..')` 使用当前源码，不需要先发布插件。

```powershell
cd instance
.\gradlew.bat run --args="list"
.\gradlew.bat run                          # 运行全部示例
.\gradlew.bat run --args="reflect-call"    # 只运行一个示例
.\gradlew.bat check                        # 运行全部示例及结果断言
.\gradlew.bat check -PreplaceReflection=false
```

Linux/macOS 使用 `./gradlew`。默认开启 `checkLegit`、`checkAccessible` 和普通反射替换；最后一条命令关闭普通反射替换，显式 `ReflectCall` 仍然生效。切换开关后 Gradle 会重新生成转换输出。

| 名称 | 源文件 | 看什么 |
| --- | --- | --- |
| `inline` | [InlineExamples.java](src/main/java/xh/xianhhh/InlineExamples.java) | 实例方法内联、动态参数、字段修改及保留运行期行为 |
| `assertions` | [BuildChecks.java](src/main/java/xh/xianhhh/BuildChecks.java) | 无需运行期调用的编译期断言与自定义错误信息 |
| `constexpr` | [ConstExprPipeline.java](src/main/java/xh/xianhhh/ConstExprPipeline.java) | 编译期生成表、数组、常量分支以及运行期编解码验证 |
| `reflect-call` | [RefCall.java](src/main/java/xh/xianhhh/RefCall.java) | 七个显式入口：构造器、静态/实例方法、字段读取及写入 |
| `reflection` | [ReflectionDispatch.java](src/main/java/xh/xianhhh/ReflectionDispatch.java) | 普通 `Method.invoke`、`Field.get/setInt/getInt` 和异常包装 |
| `ref-replace` | [RefReplace.java](src/main/java/xh/xianhhh/RefReplace.java) | 类级 `@ConstExpr`，通过反射辅助方法读取 [Consts](src/main/java/xh/xianhhh/Consts.java)，调用点折叠成常量 |
| `in-out-ref` | [InOutRef.java](src/main/java/xh/xianhhh/InOutRef.java) | `@In` 禁止参数赋值，`@Out`、`@Ref` 回写调用者变量 |
| `goto` | [GOJUMP.java](src/main/java/xh/xianhhh/GOJUMP.java) | 标签跳转和有界循环 |

## 编译期断言示例

```powershell
.\gradlew.bat run --args="assertions"
```

`BuildChecks` 的 `validPort()` 和 `validTable()` 在构建时自动检查，`main` 无需调用它们。将端口常量改为 `70000` 或把数组改为三个元素后，构建会失败并显示文件、行号和 `message`。恢复有效值即可继续构建。

## 建议阅读顺序

先读 `RefCall`（最小的七种调用），再读 `RefReplace`（类级常量求值），最后读 `ConstExprPipeline`（综合示例）。`check` 默认运行全部八组，成功时输出 `Examples OK: all`；任何断言失败都会让构建失败。

`ReflectCall` 会变成普通 JVM 成员指令。示例把私有字段和方法放在调用者自身类中，因此在 `checkAccessible = true` 下合法。关闭检查无法绕过 JVM 访问控制，跨类读取私有字段仍可能报 `IllegalAccessError`。

`RefReplace` 中的反射是在编译期按 class 文件元数据求值，只折叠能确定的常量读取；这与把运行期反射替换成指令是两种处理。未确定的读取保持运行期行为，辅助方法本身也可能保留。不要直接运行未转换的 `ReflectCall` 类。

构造器示例（描述符返回类型必须为 `V`，API 返回新对象）：

```java
RefCall receiver = ReflectCall.newInstance(RefCall.class, "(I)V", 7);
```

`newInstance` 会生成 `NEW`、`DUP` 和 `INVOKESPECIAL <init>`。构造器不会从父类继承；接口、抽象类和枚举不能作为目标。同类私有构造器可用，跨类访问仍受 `checkAccessible` 和 JVM 规则限制。参数自动拆箱并可拓宽；数量或类型不匹配抛出 `IllegalArgumentException`，构造器异常直接传播。数组作为单个参数时需要 `(Object) array`，避免被 Java 的可变参数语法展开。无参构造器可省略实参，或传入 `(Object[]) null`。

字段写入示例：

```java
ReflectCall.setStaticFieldValue(RefCall.class, "total", 42); // int → long
ReflectCall.setFieldValue(RefCall.class, receiver, "value", 9);
```

写入入口返回 `void`。字段必须非 `final`；引用字段接受兼容对象或 `null`，基本类型接受对应包装类及合法拓宽转换，不接受 `null` 或缩窄转换。实例接收者必须非空且类型正确。值与接收者按 Java 求值顺序各执行一次。

## 查看转换结果

在 `instance` 中先运行 `classes`，然后用 JDK 自带的 `javap`：

```powershell
.\gradlew.bat classes
javap -c -p -classpath build/classes/java/main-macrojava xh.xianhhh.RefCall
javap -c -p -classpath build/classes/java/main-macrojava xh.xianhhh.RefReplace
```

`RefCall.main` 应包含目标成员的直接调用/读取，不再调用 `xh.xianhhh.macro.ReflectCall`；`RefReplace.main` 中常量值直接入栈，不再调用 `PI()`、`getDouble()` 等辅助方法。

## English quick start

From `instance`, run `./gradlew run --args="list"` to list examples, `./gradlew run --args="reflect-call"` to run one, or `./gradlew check` to verify all eight. On Windows use `gradlew.bat`. `check -PreplaceReflection=false` verifies the ordinary-reflection fallback while explicit `ReflectCall` markers still transform. The table above links each runnable source. Start with `RefCall`, then `RefReplace`, then `ConstExprPipeline`. Access checks are enabled; direct JVM instructions cannot bypass private access across classes. Use the `javap` commands above to inspect transformed bytecode.

## Instance inline (dev)

Run `gradlew run --args=inline` for `InlineExamples`: dynamic parameters, aliases across branches, field mutation, default interface methods, exclusions and escaping identity. Inspect `build/reports/macrojava/main-inline.tsv`. `@Inline` opts in under TAG; `@KeepJava` excludes a method.
