#!/usr/bin/env bash
# Called in the same workspace as android/build.sh, after the phone APK.
set -euo pipefail
root=$PWD
bt=$ANDROID_HOME/build-tools/35.0.0
api=$ANDROID_HOME/platforms/android-36/android.jar
ndk=$(find "$ANDROID_HOME/ndk" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
cc="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
repo=$HOME/.m2/repository/com/badlogicgames/gdx
core=$repo/gdx/1.13.1/gdx-1.13.1.jar
loader=$(find "$repo/gdx-jnigen-loader" -name 'gdx-jnigen-loader-[0-9]*.jar' ! -name '*-sources.jar' |sort -V|tail -1)
mkdir -p target/quest
cd target/quest
rm -rf lib jni dex classes prefab
rm -f vr.apk aligned.apk
mkdir -p lib/arm64-v8a dex classes
curl -fsSL --retry 3 https://repo.maven.apache.org/maven2/org/khronos/openxr/openxr_loader_for_android/1.1.49/openxr_loader_for_android-1.1.49.aar -o xr.aar
echo '9a731db8a21bfc5c4be47c8862a508a2e4db3d7167062dc65683cedf7563f0cd  xr.aar' | sha256sum -c -
unzip -qo xr.aar 'prefab/modules/headers/include/*' 'jni/arm64-v8a/*'
cp jni/arm64-v8a/libopenxr_loader.so ../android/lib/arm64-v8a/libgdx.so lib/arm64-v8a/
"$cc" -std=c11 -O2 -fPIC -shared -Wl,-z,max-page-size=16384 -Wl,--no-undefined -Iprefab/modules/headers/include "$root/quest/openxr.c" -Llib/arm64-v8a -lopenxr_loader -lEGL -lGLESv3 -llog -lm -o lib/arm64-v8a/libride_xr.so
"$bt/aapt2" link -I "$api" -A "$root/assets" --manifest "$root/quest/AndroidManifest.xml" --version-code "${GITHUB_RUN_NUMBER:-1}" -o vr.apk ../android/res.zip
cp -R ../android/classes/. classes/
rm -f classes/org/rogarolik/AndroidGame.class
javac -encoding UTF-8 -source 11 -target 11 -proc:none -cp "classes:$core:$loader:$api" -d classes "$root/quest/QuestGame.java"
jar cf game.jar -C classes .
"$bt/d8" --min-api 29 --lib "$api" --output dex game.jar "$core" "$loader"
zip -q vr.apk lib/arm64-v8a/*.so
zip -qj vr.apk dex/classes*.dex
"$bt/zipalign" -f -P 16 4 vr.apk aligned.apk
apk="$root/target/site/rogarolik-quest.apk"
"$bt/apksigner" sign --ks ../android/sign.p12 --ks-pass env:ANDROID_PASS --out "$apk" aligned.apk
rm -f "$apk.idsig"
"$bt/apksigner" verify --verbose "$apk"
"$bt/aapt" dump badging "$apk" >badging
grep -E '^(package:|native-code:|launchable-activity:)' badging
grep -q "launchable-activity: name='org.rogarolik.quest.QuestGame'" badging
