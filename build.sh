#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to your Android SDK}"
bt="$ANDROID_SDK_ROOT/build-tools/35.0.0"
platform="$ANDROID_SDK_ROOT/platforms/android-35/android.jar"
rm -rf build
mkdir -p build/classes build/generated build/dex build/test-classes
"$bt/aapt2" compile --dir res -o build/resources.zip
"$bt/aapt2" link -I "$platform" --manifest AndroidManifest.xml --java build/generated \
    --min-sdk-version 30 --target-sdk-version 35 -o build/resources.apk build/resources.zip
mapfile -t sources < <(find src build/generated -name '*.java' -print | sort)
java com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -bootclasspath "$platform" -d build/classes "${sources[@]}"
java com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -d build/test-classes \
    src/com/felix/shortsguard/{FrameGate,SetupChecks,VisualMatcher,VisualTemplates}.java tests/{LogicTest,VisualTest,ReportTest,SponsoredTest}.java
java -cp build/test-classes LogicTest
java -cp build/test-classes com.felix.shortsguard.SponsoredTest
python3 -m unittest discover -s tests -p 'test_*.py' -v
if [[ -n "${SHORTS_GUARD_SHORTS_SAMPLE:-}" && -n "${SHORTS_GUARD_NORMAL_SAMPLE:-}" ]]; then
    java -Djava.awt.headless=true -cp build/test-classes VisualTest "$SHORTS_GUARD_SHORTS_SAMPLE" "$SHORTS_GUARD_NORMAL_SAMPLE" "${SHORTS_GUARD_REPORT_SAMPLE:-}"
fi
if [[ -n "${SHORTS_GUARD_REPORTS_DIR:-}" ]]; then
    report_frames=()
    for label in 1 2 3 4 commercial video; do
        report_frames+=("$SHORTS_GUARD_REPORTS_DIR/shorts-guard-report-$label/screen.png")
    done
    java -Djava.awt.headless=true -cp build/test-classes ReportTest "${report_frames[@]}"
fi
mapfile -t classes < <(find build/classes -name '*.class' -print | sort)
java -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --lib "$platform" --min-api 30 --output build/dex "${classes[@]}"
cp build/resources.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$bt/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
key_path="${SHORTS_GUARD_KEYSTORE:-$PWD/.signing/guard.keystore}"
if [[ ! -f "$key_path" ]]; then
    mkdir -p -- "$(dirname -- "$key_path")"
    keytool -genkeypair -keystore "$key_path" -storepass android -keypass android -alias shorts-guard \
        -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Shorts Guard Local Development' -noprompt
    chmod 600 "$key_path"
fi
"$bt/apksigner" sign --ks "$key_path" --ks-key-alias shorts-guard --ks-pass pass:android --key-pass pass:android \
    --out ShortsGuard-0.3.5.apk build/aligned.apk
"$bt/apksigner" verify --verbose --print-certs ShortsGuard-0.3.5.apk
sha256sum ShortsGuard-0.3.5.apk > ShortsGuard-0.3.5.apk.sha256
echo 'Built ShortsGuard-0.3.5.apk'
