# 第三方组件

- [Gamepad Emu / GKME](https://github.com/RobertPiers/gkme-controller-mouse/tree/4585fd904d52e5d8cf4f6a49fb8ebacfb21f7387)（4zyz4，GPL-3.0-or-later）。虚拟键鼠驱动及 JNI 接口的对应源码在本仓库，不需要发布者的签名密钥。
- [libadb-android 3.1.1](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1)（Muntashir Al-Islam，GPL-3.0-or-later 或 Apache-2.0）。
- [SPAKE2 Java 2.2.1](https://github.com/MuntashirAkon/spake2-java/tree/2.2.1)（Muntashir Al-Islam，LGPL-3.0，含 CC0 的 EdDSA 派生部分）。可用 `build-local.sh` 和自己的签名密钥重建并测试替换依赖，不需发布者的密钥。
- [Conscrypt 2.5.3](https://github.com/google/conscrypt/tree/2.5.3)（Apache-2.0 及其第三方许可，见上游 LICENSE）。
- [Bouncy Castle 1.81](https://github.com/bcgit/bc-java/tree/r1rv81)（[Bouncy Castle 许可](https://www.bouncycastle.org/about/license/)）。
- [Kotlin 2.1.20](https://github.com/JetBrains/kotlin/tree/v2.1.20)（Apache-2.0）。

版本锁定和二进制校验见 `dependencies.txt`。APK 的签名和 Android 无障碍授权不随源码分发。

