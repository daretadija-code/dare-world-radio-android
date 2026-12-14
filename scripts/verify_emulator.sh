#!/usr/bin/env bash
# Dare World Radio — Original software by Darko Tadić – Dare
# Copyright (C) 2026 Darko Tadić – Dare
# SPDX-License-Identifier: GPL-3.0-only
# Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

set -euo pipefail

APK_PATH="release-out/${APK_NAME}"

if [ ! -f "$APK_PATH" ]; then
  echo "ERROR: Expected APK not found at $APK_PATH"
  exit 1
fi

echo "=== 1. Testing clean install & cold launch of signed ${APK_NAME} ==="
adb uninstall com.dareworldradio.android >/dev/null 2>&1 || true
adb logcat -c
adb install "$APK_PATH"
adb shell am start -W -n com.dareworldradio.android/.MainActivity
sleep 10
PID_CLEAN=$(adb shell pidof com.dareworldradio.android | tr -d '\r' || true)
echo "Clean launch PID: ${PID_CLEAN}"
if [ -z "$PID_CLEAN" ]; then
  echo "ERROR: App process died after clean launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
if adb logcat -d -s AndroidRuntime:E | grep -q "com.dareworldradio.android"; then
  echo "ERROR: FATAL EXCEPTION detected in Logcat after clean launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
echo "--- Top resumed Activity ---"
adb shell dumpsys activity top | grep -E "ACTIVITY com.dareworldradio.android|mResumed=" | head -n 10 || true
echo "=== 1b. Capturing Full HD (1080x2400) real signed Release APK 3.8.4 screenshots ==="
mkdir -p release-out/android-screenshots
adb shell wm size 1080x2400 || true
adb shell wm density 420 || true
adb shell cmd uimode night yes || true
adb shell am force-stop com.dareworldradio.android || true
adb shell am start -W -n com.dareworldradio.android/.MainActivity
sleep 5
adb exec-out screencap -p > release-out/android-screenshots/01-android-pocetna-tamna.png || true
# Tap Search bottom tab (tab 2 of 5)
adb shell input tap 324 2280 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/02-android-pretraga.png || true
# Tap Favorites bottom tab (tab 3 of 5)
adb shell input tap 540 2280 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/03-android-omiljene.png || true
# Tap Settings bottom tab (tab 5 of 5)
adb shell input tap 972 2280 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/04-android-podesavanja.png || true
# Scroll down in Settings and tap O aplikaciji (bottom area)
adb shell input swipe 540 1900 540 500 350 || true
sleep 1
adb shell input swipe 540 1900 540 500 350 || true
sleep 1
adb exec-out screencap -p > release-out/android-screenshots/05-android-podesavanja-donji-deo.png || true
# Switch to Light mode and return to Home tab (tab 1 of 5)
adb shell cmd uimode night no || true
adb shell input tap 108 2280 || true
sleep 3
adb exec-out screencap -p > release-out/android-screenshots/06-android-svetla-tema.png || true
# Reset display geometry before instrumented tests
adb shell wm size reset || true
adb shell wm density reset || true
ls -lh release-out/android-screenshots/ || true

echo "=== 2. Testing in-place reinstall/upgrade & relaunch of ${APK_NAME} ==="
adb logcat -c
adb install -r "$APK_PATH"
adb shell am start -W -n com.dareworldradio.android/.MainActivity
sleep 6
PID_UPGRADE=$(adb shell pidof com.dareworldradio.android | tr -d '\r' || true)
echo "Reinstall launch PID: ${PID_UPGRADE}"
if [ -z "$PID_UPGRADE" ]; then
  echo "ERROR: App process died after reinstall launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
if adb logcat -d -s AndroidRuntime:E | grep -q "com.dareworldradio.android"; then
  echo "ERROR: FATAL EXCEPTION detected in Logcat after reinstall launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
adb logcat -d > release-out/emulator-launch-logcat.txt || true

echo "=== 3. Running Android Instrumented UI, Catalog, Media3 & TalkBack Tests ==="
adb uninstall com.dareworldradio.android >/dev/null 2>&1 || true
adb logcat -c
if ! gradle connectedDebugAndroidTest --stacktrace; then
  echo "--- Diagnostic Logcat on Instrumented Test Failure ---"
  adb logcat -d -s BundledCatalogInstaller:E RadioViewModel:E AndroidRuntime:E TestRunner:I || true
  exit 1
fi
echo "=== 4. Collecting real Android 3.8.4 emulator screenshots ==="
mkdir -p release-out/android-screenshots
adb pull /sdcard/Android/data/com.dareworldradio.android/files/dwr_shots/. release-out/android-screenshots/ || true
ls -lh release-out/android-screenshots/ || true
