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
mkdir -p release-out/android-screenshots
adb exec-out screencap -p > release-out/android-screenshots/00-android-pokretanje-release.png || true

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
