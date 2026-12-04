#!/usr/bin/env bash
set -euo pipefail

APK_PATH="release-out/${APK_NAME}"

if [ ! -f "$APK_PATH" ]; then
  echo "ERROR: Expected APK not found at $APK_PATH"
  exit 1
fi

if [ "${IS_TAG:-false}" != "true" ]; then
  echo "=== 1. Diagnostic reproduction of v2.6.1 crash in Logcat ==="
  if curl -fsSL "https://github.com/daretadija-code/dare-world-radio-android/releases/download/v2.6.1/Dare-World-Radio-2.6.1-Android.apk" -o /tmp/dwr-2.6.1.apk; then
    adb uninstall com.dareworldradio.android >/dev/null 2>&1 || true
    adb logcat -c
    adb install -r /tmp/dwr-2.6.1.apk
    adb shell am start -W -n com.dareworldradio.android/.MainActivity || true
    sleep 5
    echo "--- v2.6.1 AndroidRuntime Logcat ---"
    adb logcat -d -s AndroidRuntime:E || true
    echo "--- end v2.6.1 Logcat ---"
    PID_261=$(adb shell pidof com.dareworldradio.android | tr -d '\r' || true)
    echo "v2.6.1 PID after 5s (empty means crashed): '${PID_261}'"
  fi
fi

echo "=== 2. Testing in-place upgrade install of ${APK_NAME} ==="
adb logcat -c
adb install -r "$APK_PATH"
adb shell am start -W -n com.dareworldradio.android/.MainActivity
sleep 10
PID_UPGRADE=$(adb shell pidof com.dareworldradio.android | tr -d '\r' || true)
echo "Upgrade launch PID: ${PID_UPGRADE}"
if [ -z "$PID_UPGRADE" ]; then
  echo "ERROR: App process died after upgrade launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
if adb logcat -d -s AndroidRuntime:E | grep -q "com.dareworldradio.android"; then
  echo "ERROR: FATAL EXCEPTION detected in Logcat after upgrade launch!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi

echo "=== 3. Testing clean install of ${APK_NAME} ==="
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
adb logcat -d > release-out/emulator-launch-logcat.txt || true

echo "=== 4. Running Android Instrumented UI, Catalog, Media3 & TalkBack Tests ==="
adb uninstall com.dareworldradio.android >/dev/null 2>&1 || true
gradle connectedDebugAndroidTest --stacktrace
