#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?}" "${JAVA_HOME:?}" "${GRADLE_LIB:?}"
A="$ANDROID_HOME/platforms/android-36/android.jar"
BT="$ANDROID_HOME/build-tools/36.0.0"
CC="$ANDROID_HOME/ndk/30.0.16248370/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android34-clang"
K="$(find "$GRADLE_LIB" -maxdepth 1 -name 'kotlin-stdlib-[0-9]*.jar' | head -1)"
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p out/kotlin out/java out/dex out/package/lib/arm64-v8a
cp deps/arm64-v8a/*.so out/package/lib/arm64-v8a/
java -cp "$GRADLE_LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -classpath "$K" -jvm-target 1.8 -d out/kotlin src/PadMapperProfile.kt
javac --release 8 -cp "$A:$K:out/kotlin:deps/*" -d out/java $(find src -name '*.java')
jar cf out/java.jar -C out/java .
jar cf out/kotlin.jar -C out/kotlin .
"$BT/d8" --release --min-api 34 --lib "$A" --output out/dex out/{java,kotlin}.jar deps/*.jar "$K"
"$CC" -O2 -fPIC -shared -Wl,-z,max-page-size=16384 native/uinput_gamepad.c -o out/package/lib/arm64-v8a/libgkme_uinput.so
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link -I "$A" --manifest AndroidManifest.xml -o out/base.apk out/res.zip
cp out/dex/classes*.dex out/package/
cp out/base.apk out/unsigned.apk
(cd out/package && zip -q -r ../unsigned.apk .)
"$BT/zipalign" -f 4 out/unsigned.apk out/aligned.apk
"$BT/apksigner" sign --ks "$PAD_KEYSTORE" --ks-pass env:PAD_KEYSTORE_PASS --out ../PadMapper-v0.12-standalone-arm64.apk out/aligned.apk
"$BT/apksigner" verify --verbose ../PadMapper-v0.12-standalone-arm64.apk
"$BT/aapt" dump badging ../PadMapper-v0.12-standalone-arm64.apk | sed -n '1,12p'
