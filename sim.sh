#!/bin/sh
# Try the app on an Android emulator.
#   sh sim.sh install   install and open the app, landscape
set -eu
cd "$(dirname "$0")"
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
# Only ever talks to an emulator, never a phone that happens to be plugged in.
SERIAL=$("$ADB" devices | awk '/^emulator-.*device$/ {print $1; exit}')
[ -n "$SERIAL" ] || { echo "Start an emulator first."; exit 1; }
adbs() { "$ADB" -s "$SERIAL" "$@"; }

case "${1:-}" in
install)
    adbs install -r app/build/outputs/apk/debug/app-debug.apk
    adbs shell pm grant com.example.carmedia android.permission.ACCESS_COARSE_LOCATION
    adbs shell pm grant com.example.carmedia android.permission.ACCESS_FINE_LOCATION
    adbs shell settings put system accelerometer_rotation 0
    adbs shell settings put system user_rotation 1
    adbs shell am start -n com.example.carmedia/.MainActivity
    ;;
*)
    echo "Usage: sh sim.sh install"; exit 1 ;;
esac
