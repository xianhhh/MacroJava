# Changelog

## 2.0.1

- Remove all seven MacroJava annotations after transformation: `ConstExpr`, `CompileAssert`, `In`, `Out`, `Ref`, `Inline`, and `KeepJava`. Cover parameter, local-variable, type-use and record-component attributes, including previously generated classes, while preserving unrelated annotations and stack map frames.
- Improve optional inlining diagnostics, isolate evaluation state per method, and preserve runtime behavior when evaluation or bytecode verification fails.
- Bound optional evaluation allocations with `inlineMaxAllocatedElements`; improve primitive field writes and instance result materialization for supported strings, arrays and shared/cyclic object graphs.
- Include eight runnable examples, covering instance inlining and reference parameters, with bytecode and runtime regression checks.

### 更新说明

- 修复全部七种宏注解转换后残留，覆盖参数、局部变量、类型注解、record 组件和已生成的类；保留其他注解及栈映射帧。
- 完善可选内联诊断、方法级求值隔离和失败回退，增加 `inlineMaxAllocatedElements` 分配限制。
- 改进基本类型字段写入和实例返回值物化，支持可安全处理的字符串、数组及共享/循环对象图。
- 补齐八组可运行示例与字节码、运行时回归验证。

## Release verification

With JDK 17 available, run from the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat -p instance clean check
.\gradlew.bat -p instance clean check -PreplaceReflection=false
```

Release artifacts are generated in `build/libs/` with version `2.0.1`.
After reviewing the changes, publish with `./gradlew publishPlugins` (Windows: `.\gradlew.bat publishPlugins`) using your configured Gradle Plugin Portal credentials.
