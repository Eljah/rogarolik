#!/usr/bin/env bash
set -euo pipefail
root=$PWD
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
bt=$sdk/build-tools/35.0.0
api=$sdk/platforms/android-36/android.jar
v=1.13.1
central=https://repo.maven.apache.org/maven2/com/badlogicgames/gdx
out=$root/target/site
mkdir -p "$out" target/android
cd target/android
rm -rf src classes dex res lib
rm -f res.zip aligned.apk raw.apk sign.p12
mkdir -p src classes dex res/drawable
cp "$root/assets/icon.png" res/drawable/icon.png
# Use libGDX's standard Activity keyboard provider. This game has no text
# fields, Fragment or AndroidX view hierarchy.
curl -fsSL --retry 3 "$central/gdx-backend-android/$v/gdx-backend-android-$v-sources.jar" -o backend.jar
echo '8eab75e5a60dfcb359d9a5a7c4cc8d08735986503bc97c7eb45d2e546b5d55a1  backend.jar' | sha256sum -c -
unzip -qo backend.jar '*.java' -x '*AndroidFragmentApplication.java' '*AndroidXKeyboardHeightProvider.java' -d src
sed -i '/^import .*AndroidXKeyboardHeightProvider;/d;s/new AndroidXKeyboardHeightProvider(/new StandardKeyboardHeightProvider(/' src/com/badlogic/gdx/backends/android/AndroidApplication.java
repo=$HOME/.m2/repository/com/badlogicgames/gdx
core=$repo/gdx/$v/gdx-$v.jar
loader=$(find "$repo/gdx-jnigen-loader" -name 'gdx-jnigen-loader-[0-9]*.jar' ! -name '*-sources.jar' |sort -V|tail -1)
test -s "$loader"
curl -fsSL --retry 3 "$central/gdx-backend-android/$v/gdx-backend-android-$v.aar" -o backend.aar
echo '8ec3def7d7c26c0104e0edfdd78ffddefe63f84f84374a9aaa2e11ad4ac2a093  backend.aar' | sha256sum -c -
unzip -qo backend.aar 'res/*'
"$bt/aapt2" compile --dir res -o res.zip
"$bt/aapt2" link -I "$api" -A "$root/assets" --manifest "$root/android/AndroidManifest.xml" --version-code "${GITHUB_RUN_NUMBER:-1}" --java src --extra-packages com.badlogic.gdx.backends.android -o raw.apk res.zip
javac -encoding UTF-8 -source 11 -target 11 -proc:none -cp "$core:$loader:$api" -d classes $(find src "$root/src/main/java/org/rogarolik/game" -name '*.java') "$root/android/AndroidGame.java"
jar cf app.jar -C classes .
"$bt/d8" --min-api 26 --lib "$api" --output dex app.jar "$core" "$loader"
for abi in armeabi-v7a arm64-v8a x86 x86_64; do
 mkdir -p "lib/$abi"
 curl -fsSL --retry 3 "$central/gdx-platform/$v/gdx-platform-$v-natives-$abi.jar" -o "$abi.jar"
done
sha256sum -c - <<'CHECKSUMS'
19c0a883172123518f885e667f867ebc841f6ed5d07d2aff0151d431cf90d38e  armeabi-v7a.jar
e15f8a47932ae1928dbcc68dff012611928d59464afae9c6f239b8d143728a96  arm64-v8a.jar
c0e8c0d2ddc357afdb1890013719c8d095890d09c9053a52de3d186ec803c7ca  x86.jar
4c59353c9e705aeca32c14dcd4e2aa6b957f55d7be2c76e61ad2f999c556914c  x86_64.jar
CHECKSUMS
for abi in armeabi-v7a arm64-v8a x86 x86_64; do
 unzip -p "$abi.jar" libgdx.so >"lib/$abi/libgdx.so"
 test -s "lib/$abi/libgdx.so"
done
zip -q raw.apk lib/*/*.so
zip -qj raw.apk dex/classes*.dex
"$bt/zipalign" -f -P 16 4 raw.apk aligned.apk
umask 077
trap 'rm -f "$root/target/android/sign.p12"' EXIT
if [[ -n "${ANDROID_KEYSTORE_B64:-}" ]]; then
 : "${ANDROID_PASS:?Set ANDROID_PASS together with ANDROID_KEYSTORE_B64}"
 printf '%s' "$ANDROID_KEYSTORE_B64" | base64 -d >sign.p12
else
 export ANDROID_PASS=$(openssl rand -hex 24)
 keytool -genkeypair -alias rogarolik -keyalg RSA -keysize 3072 -validity 10000 -keystore sign.p12 -storepass:env ANDROID_PASS -dname "CN=Rogarolik Android, O=Eljah"
fi
umask 022
apk=$out/rogarolik.apk
"$bt/apksigner" sign --ks sign.p12 --ks-pass env:ANDROID_PASS --out "$apk" aligned.apk
rm -f "$apk.idsig"
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/aapt" dump badging "$apk" >badging
grep -E '^(package:|native-code:|launchable-activity:)' badging
grep -q "launchable-activity: name='org.rogarolik.AndroidGame'" badging
cd "$root"
bash quest/build.sh
cd "$out"
if [[ -f SHA256SUMS ]]; then
 sed -i -E '/  rogarolik(-quest)?\.apk$/d' SHA256SUMS
fi
sha256sum rogarolik.apk rogarolik-quest.apk >>SHA256SUMS
