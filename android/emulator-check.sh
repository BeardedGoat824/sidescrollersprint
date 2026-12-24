#!/bin/sh
# Runs the on-device tests, then checks that the finished APK opens and stays open.
set -e
APP=com.beardedgoat.sidescrollersprint
OUT=app/build/emulator
mkdir -p $OUT

./gradlew connectedDebugAndroidTest

adb uninstall $APP || true
adb install app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n $APP/.MainActivity
sleep 5
adb exec-out screencap -p > $OUT/release-menu.png
adb logcat -d > $OUT/logcat.txt
echo "How smoothly the menu ran (emulators are much slower than phones):"
adb shell dumpsys gfxinfo $APP | grep -E 'Total frames|Janky frames:|percentile' | head -6 || true
if ! adb shell pidof $APP; then
    echo "The release app crashed:"
    grep -A30 "FATAL EXCEPTION" $OUT/logcat.txt
    exit 1
fi
