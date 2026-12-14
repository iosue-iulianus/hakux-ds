#!/usr/bin/env bash
# Builds the handoff caller (README.md) with the SDK's own tools, no Gradle:
# ds/tools/handoff-caller/build.sh [OUT_DIR] prints the APK's path.
# SDK: $ANDROID_HOME, else android/local.properties' sdk.dir; JDK: $JAVA_HOME.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' "$here/../../../android/local.properties")}
bt=$sdk/build-tools/36.1.0
jar=$sdk/platforms/android-36/android.jar
out=${1:-$here/build}
export PATH="$JAVA_HOME/bin:$PATH" # d8 and apksigner run on it
rm -rf "$out" && mkdir -p "$out/classes"
"$JAVA_HOME/bin/javac" -source 11 -target 11 -nowarn -classpath "$jar" -d "$out/classes" $(find "$here/src" -name '*.java')
"$bt/d8" --min-api 28 --lib "$jar" --output "$out" $(find "$out/classes" -name '*.class')
"$bt/aapt2" link -o "$out/unsigned.apk" -I "$jar" --manifest "$here/AndroidManifest.xml"
(cd "$out" && jar uf unsigned.apk classes.dex)
"$bt/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
"$bt/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android \
  --out "$out/handoff-caller.apk" "$out/aligned.apk"
echo "$out/handoff-caller.apk"
