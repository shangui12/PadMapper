# 构建

准备 Linux、JDK 21、Android SDK 36、Build Tools 36、NDK 30.0.16248370、Kotlin 2.1.20 编译器。将 `dependencies.txt` 列出的依赖校验后放到项目中；将每个 AAR 的 `classes.jar` 用不同文件名放入 `deps/`，原生库放入 `deps/arm64-v8a/`，BC JAR 直接放入 `deps/`。

设置 `ANDROID_HOME`、`JAVA_HOME`、`GRADLE_LIB`（Kotlin 编译器及依赖目录）、`PAD_KEYSTORE` 和 `PAD_KEYSTORE_PASS`，再运行 `bash build-local.sh`。请使用自己的密钥；自行签名的包不能覆盖官方 Release 中不同签名的包。Windows 测试版使用 ECJ 和 D8 构建，重建不保证字节完全相同。

JUnit 4.13.2 单测涵盖默认按键行为、输入时间校验和诊断记录。

