#!/usr/bin/env bash
# Dare World Radio 4.6.1 — Android 11 (API 30) Emulator Verification
set -euo pipefail

APK_PATH="release-out/${APK_NAME}"
if [ ! -f "$APK_PATH" ]; then
  echo "ERROR: Expected APK not found at $APK_PATH"
  exit 1
fi

echo "=== Android 11 (API 30) clean install & cold launch of ${APK_NAME} ==="
adb uninstall com.dareworldradio.android >/dev/null 2>&1 || true
adb logcat -c
adb install "$APK_PATH"
adb shell am start -W -n com.dareworldradio.android/.MainActivity
sleep 10

PID=$(adb shell pidof com.dareworldradio.android | tr -d '\r' || true)
echo "Android 11 (API 30) launch PID: ${PID}"
if [ -z "$PID" ]; then
  echo "ERROR: App process died on Android 11!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
if adb logcat -d -s AndroidRuntime:E | grep -q "com.dareworldradio.android"; then
  echo "ERROR: FATAL EXCEPTION detected on Android 11!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
echo "OK: Android 11 (API 30) clean install & launch verified with 0 crashes!"
