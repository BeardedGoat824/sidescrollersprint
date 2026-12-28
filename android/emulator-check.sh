#!/bin/sh
# Runs the on-device tests, then checks that the finished APK opens and stays open.
set -e
APP=com.beardedgoat.sidescrollersprint
OUT=app/build/emulator
mkdir -p $OUT

# Android explains full screen apps once, in front of the app, which would pause the game in the tests.
adb shell settings put secure immersive_mode_confirmations confirmed
./gradlew connectedDebugAndroidTest

adb uninstall $APP || true
adb install app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell settings put global animator_duration_scale 1 # off during the tests; the menu needs it to move
adb shell am start -W -n $APP/.MainActivity
sleep 5
adb exec-out screencap -p > $OUT/release-menu.png
adb logcat -d > $OUT/logcat.txt
# Time the moving menu for five seconds, leaving out the slow first frames.
adb shell dumpsys gfxinfo $APP reset > /dev/null
sleep 5
echo "How smoothly the menu ran (emulators are much slower than phones):"
adb shell dumpsys gfxinfo $APP | grep -E 'Total frames|Janky frames:|percentile' | head -6 || true
if ! adb shell pidof $APP; then
    echo "The release app crashed:"
    grep -A30 "FATAL EXCEPTION" $OUT/logcat.txt
    exit 1
fi

# Needs a song in app/src/main/assets/music/ whose name starts with "menu-".
PID=$(adb shell pidof $APP)
players() { adb shell dumpsys audio | grep AudioPlaybackConfiguration | grep "/$PID "; }
echo "Music on the menu, then after leaving the app:"
players
players | grep -q state:started || { echo "The menu music isn't playing"; exit 1; }
adb shell input keyevent KEYCODE_HOME
sleep 2
players || true
if players | grep -q state:started; then echo "The music kept playing after leaving the app"; exit 1; fi
