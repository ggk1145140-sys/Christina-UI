#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
[ -n "$SDK" ] || { echo "Set ANDROID_SDK_ROOT to an Android SDK"; exit 2; }
BT="${ANDROID_BUILD_TOOLS:-$SDK/build-tools/34.0.0}"
API="$SDK/platforms/android-35/android.jar"
J="${JAVA_HOME:+$JAVA_HOME/bin/}"
B="$ROOT/build/local"
mkdir -p "$B"
TEMP="$(mktemp -d "$B/compile.XXXXXX")"
trap 'rm -rf "$TEMP"' EXIT
mkdir -p "$TEMP"/{gen,classes,dex}
"$BT/aapt2" compile --dir app/src/main/res -o "$TEMP/res.zip"
"$BT/aapt2" link -I "$API" --manifest app/src/main/AndroidManifest.xml --java "$TEMP/gen" --min-sdk-version 31 --target-sdk-version 35 --version-code 100 --version-name 1.0 --auto-add-overlay -A app/src/main/assets -o "$TEMP/resources.apk" "$TEMP/res.zip"
find app/src/main/java "$TEMP/gen" -type f -name '*.java' | sort >"$TEMP/sources"
"${J}javac" -encoding UTF-8 --release 17 -classpath "$API" -d "$TEMP/classes" @"$TEMP/sources"
"${J}jar" --create --file "$TEMP/classes.jar" -C "$TEMP/classes" .
"$BT/d8" --min-api 31 --lib "$API" --output "$TEMP/dex" "$TEMP/classes.jar"
(cd "$TEMP/dex"; zip -q -0 "$TEMP/resources.apk" classes*.dex)
"$BT/zipalign" -f 4 "$TEMP/resources.apk" "$TEMP/aligned.apk"
: "${CHRISTINA_KEYSTORE:?CHRISTINA_KEYSTORE must be set}"
: "${CHRISTINA_KEYSTORE_PASS:?CHRISTINA_KEYSTORE_PASS must be set}"
"$BT/apksigner" sign --ks "$CHRISTINA_KEYSTORE" --ks-key-alias "${CHRISTINA_KEY_ALIAS:-christina}" --ks-pass env:CHRISTINA_KEYSTORE_PASS --v4-signing-enabled false --out "$TEMP/Christina_UI_V1.0.apk" "$TEMP/aligned.apk"
chmod 0644 "$TEMP/Christina_UI_V1.0.apk"
mv -f "$TEMP/Christina_UI_V1.0.apk" "$B/Christina_UI_V1.0.apk"
"$BT/apksigner" verify --verbose --print-certs "$B/Christina_UI_V1.0.apk"
if [ "${1:-}" = "--with-test" ]; then
  mkdir -p "$TEMP"/{testclasses,testdex}
  cat >"$TEMP/testmanifest.xml" <<'MANIFEST'
<manifest package="studio.guoug.christina.test" xmlns:android="http://schemas.android.com/apk/res/android">
 <application android:debuggable="true" android:label="Christina UI test"/>
 <instrumentation android:name="studio.guoug.christina.ChristinaSmokeInstrumentation" android:targetPackage="studio.guoug.christina"/>
</manifest>
MANIFEST
  mkdir -p app/src/androidTest/assets
  "$BT/aapt2" link -I "$API" -A app/src/androidTest/assets --manifest "$TEMP/testmanifest.xml" --min-sdk-version 31 --target-sdk-version 35 --version-code 100 --version-name 1.0 -o "$TEMP/test.apk"
  find app/src/androidTest/java -type f -name '*.java' | sort >"$TEMP/testsources"
  "${J}javac" -encoding UTF-8 --release 17 -classpath "$API:$TEMP/classes" -d "$TEMP/testclasses" @"$TEMP/testsources"
  "${J}jar" --create --file "$TEMP/testclasses.jar" -C "$TEMP/testclasses" .
  "$BT/d8" --min-api 31 --lib "$API" --classpath "$TEMP/classes.jar" --output "$TEMP/testdex" "$TEMP/testclasses.jar"
  (cd "$TEMP/testdex"; zip -q -0 "$TEMP/test.apk" classes*.dex)
  "$BT/zipalign" -f 4 "$TEMP/test.apk" "$TEMP/testaligned.apk"
  "$BT/apksigner" sign --ks "$CHRISTINA_KEYSTORE" --ks-key-alias "${CHRISTINA_KEY_ALIAS:-christina}" --ks-pass env:CHRISTINA_KEYSTORE_PASS --v4-signing-enabled false --out "$TEMP/Christina_Smoke.apk" "$TEMP/testaligned.apk"
  chmod 0644 "$TEMP/Christina_Smoke.apk"
  mv -f "$TEMP/Christina_Smoke.apk" "$B/Christina_Smoke.apk"
  "$BT/apksigner" verify "$B/Christina_Smoke.apk"
fi
"$BT/zipalign" -c 4 "$B/Christina_UI_V1.0.apk"
