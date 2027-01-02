#!/bin/sh
# Builds and tests without Gradle, using only the Android SDK and a JDK.
# APK: app/build/outputs/apk/debug/app-debug.apk
set -eu
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
TOOLS="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
PKG=com.example.carmedia
OUT=app/build/manual
APK=app/build/outputs/apk/debug/app-debug.apk
RUN="$OUT/$(date +%s)"
mkdir -p "$RUN/res" "$RUN/gen" "$RUN/classes" "$RUN/test" "$RUN/dex" "$(dirname "$APK")"

"$TOOLS/aapt2" compile --dir app/src/main/res -o "$RUN/res/res.zip"
sed "s|<manifest |<manifest package=\"$PKG\" |" app/src/main/AndroidManifest.xml > "$RUN/AndroidManifest.xml"
"$TOOLS/aapt2" link -I "$JAR" --manifest "$RUN/AndroidManifest.xml" --java "$RUN/gen" \
    --min-sdk-version 35 --target-sdk-version 36 --version-code 5 --version-name 0.1.0 \
    --debug-mode -o "$RUN/app.apk" "$RUN/res/res.zip"
javac -Xlint:-options -source 17 -target 17 -classpath "$JAR" -d "$RUN/classes" \
    $(find app/src/main/java "$RUN/gen" -name '*.java')

JUNIT=$(find "$HOME/.gradle" "$HOME/.m2" "/Applications/Android Studio.app/Contents" \
    -name 'junit-4*.jar' 2>/dev/null | head -1)
HAMCREST=$(find "$HOME/.gradle" "$HOME/.m2" "/Applications/Android Studio.app/Contents" \
    -name 'hamcrest*.jar' 2>/dev/null | head -1)
if [ -n "$JUNIT" ]; then
    CP="$RUN/classes:$JUNIT:$HAMCREST"
    javac -classpath "$CP" -d "$RUN/test" app/src/test/java/com/example/carmedia/*.java
    java -classpath "$CP:$RUN/test" org.junit.runner.JUnitCore $PKG.ParkGateTest $PKG.WebTest
else
    echo "JUnit not found: tests skipped"
fi

"$TOOLS/d8" --lib "$JAR" --min-api 35 --output "$RUN/dex" $(find "$RUN/classes" -name '*.class')
(cd "$RUN/dex" && zip -q "../app.apk" classes.dex)
"$TOOLS/zipalign" -f 4 "$RUN/app.apk" "$RUN/aligned.apk"
"$TOOLS/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android \
    --out "$APK" "$RUN/aligned.apk"
echo "Built $APK"
