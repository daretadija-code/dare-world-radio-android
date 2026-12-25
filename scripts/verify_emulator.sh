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
echo "=== 1a. 3.8.5: clean install on an English (en-US) emulator must show a fully English UI ==="
EMU_LOCALE=$(adb shell getprop persist.sys.locale | tr -d '\r' || true)
[ -z "$EMU_LOCALE" ] && EMU_LOCALE=$(adb shell getprop ro.product.locale | tr -d '\r' || true)
echo "Emulator locale: ${EMU_LOCALE:-unknown}"
UI_DUMP_OK=0
for attempt in 1 2 3; do
  if adb shell uiautomator dump /sdcard/dwr_ui.xml >/dev/null 2>&1; then
    adb shell cat /sdcard/dwr_ui.xml > release-out/clean-install-ui.xml 2>/dev/null || true
    if [ -s release-out/clean-install-ui.xml ]; then UI_DUMP_OK=1; break; fi
  fi
  sleep 3
done
if [ "$UI_DUMP_OK" = "1" ]; then
  case "$EMU_LOCALE" in
    en*|"")
      if grep -q 'Podešavanja\|Omiljene\|Pretraga' release-out/clean-install-ui.xml; then
        echo "ERROR: Serbian UI text found after clean install on an English emulator!"
        exit 1
      fi
      if ! grep -q 'Settings' release-out/clean-install-ui.xml; then
        echo "ERROR: English 'Settings' tab not found after clean install on an English emulator!"
        exit 1
      fi
      echo "OK: clean install follows the English phone language."
      ;;
    *) echo "Emulator is not English (${EMU_LOCALE}); skipping English UI assertion." ;;
  esac
else
  echo "WARNING: uiautomator dump unavailable; language assertion is covered by instrumented tests."
fi
echo "=== 1b. Capturing Full HD (1080x1920) real signed Release APK 3.8.5 screenshots ==="
mkdir -p release-out/android-screenshots
adb shell wm size 1080x1920 || true
adb shell wm density 420 || true
adb shell cmd uimode night yes || true
adb shell am force-stop com.dareworldradio.android || true
adb shell am start -W -n com.dareworldradio.android/.MainActivity
sleep 6
adb exec-out screencap -p > release-out/android-screenshots/01-android-pocetna-tamna.png || true
# Tap Ex-Yu radio stanice card (540, 770)
adb shell input tap 540 770 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/02-android-exyu-stanice.png || true
# Tap Search bottom tab (324, 1815)
adb shell input tap 324 1815 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/03-android-pretraga.png || true
# Tap Favorites bottom tab (540, 1815)
adb shell input tap 540 1815 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/04-android-omiljene.png || true
# Tap Settings bottom tab (972, 1815)
adb shell input tap 972 1815 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/05-android-podesavanja.png || true
# Scroll down in Settings to show About / Community / Accessibility
adb shell input swipe 540 1550 540 350 350 || true
sleep 1
adb shell input swipe 540 1550 540 350 350 || true
sleep 1
adb exec-out screencap -p > release-out/android-screenshots/06-android-podesavanja-o-aplikaciji.png || true
# Switch back to Home tab (108, 1815), tap Random station button in top bar (880, 145) to activate MiniPlayer + Now Playing
adb shell input tap 108 1815 || true
sleep 2
adb shell input tap 880 145 || true
sleep 5
PID_PLAYBACK=$(adb shell pidof com.dareworldradio.android | tr -d '\r' || true)
echo "Live playback PID (showSongMetadata=true): ${PID_PLAYBACK}"
if [ -z "$PID_PLAYBACK" ] || adb logcat -d -s AndroidRuntime:E | grep -q "com.dareworldradio.android"; then
  echo "ERROR: App crashed during live playback with showSongMetadata=true!"
  adb logcat -d -s AndroidRuntime:E || true
  exit 1
fi
adb exec-out screencap -p > release-out/android-screenshots/07-android-plejer-aktivna-stanica.png || true
# Tap MiniPlayer info area (280, 1620) to open Now Playing dialog
adb shell input tap 280 1620 || true
sleep 2
adb exec-out screencap -p > release-out/android-screenshots/08-android-now-playing.png || true
# Close Now Playing dialog, switch to Light mode and capture Light Theme Home
adb shell input keyevent 4 || true
sleep 1
adb shell cmd uimode night no || true
adb shell input tap 108 1815 || true
sleep 3
adb exec-out screencap -p > release-out/android-screenshots/09-android-svetla-tema.png || true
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
echo "=== 4. Collecting real Android 3.8.5 emulator screenshots ==="
mkdir -p release-out/android-screenshots
adb pull /sdcard/Android/data/com.dareworldradio.android/files/dwr_shots/. release-out/android-screenshots/ || true
ls -lh release-out/android-screenshots/ || true
