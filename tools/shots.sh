#!/usr/bin/env bash
# Drives the installed app on the emulator and captures every screen at 390dp/3x.
set -uo pipefail
mkdir -p shots
PKG=com.tomdev920.toma
APK=app/build/outputs/apk/debug/app-debug.apk

adb wait-for-device
for i in $(seq 1 120); do
  b=$(adb shell getprop sys.boot_completed | tr -d '\r')
  [ "$b" = "1" ] && break
  sleep 2
done

# 390 x 844 dp at 3x  ->  1170 x 2532 px, the same viewport the page is shot at.
adb shell wm size 1170x2532
adb shell wm density 480
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 1
adb shell svc power stayon true
sleep 3

adb install -r -t "$APK" || adb install -r "$APK"
adb shell pm list packages | grep -q "$PKG" && echo "installed: $PKG"
adb shell dumpsys package "$PKG" | grep -m1 versionName || true

shot() { timeout 40 adb exec-out screencap -p > "shots/$1.png"; echo "shot $1 $(stat -c%s "shots/$1.png")"; }

launch() {
  adb shell am force-stop "$PKG"
  timeout 60 adb shell am start -W -n "$PKG/.MainActivity" "$@" >/dev/null
  sleep 3
}

tap_text() {
  timeout 40 adb shell uiautomator dump "/sdcard/ui-$1.xml" >/dev/null 2>&1
  adb pull "/sdcard/ui-$1.xml" "shots/ui-$1.xml" >/dev/null 2>&1
  python3 tools/tap_text.py "shots/ui-$1.xml" "$2"
}

# --- home, sleepy (the resting state) ---
adb logcat -c
launch --es snap home-sleepy --ez freeze true
sleep 2
shot app-home
adb logcat -d -s TOMA_RECT > shots/rects-home.txt; cat shots/rects-home.txt >> shots/rects.txt

# --- home, wave (input focused) ---
launch --es snap home-wave --ez freeze true
sleep 2
shot app-home-wave

# --- chat, sleepy ---
launch --es snap chat-sleepy --ez freeze true --ez dump true
sleep 2
shot app-chat-sleepy
adb logcat -d -s TOMA_RECT > shots/rects-chat.txt; cat shots/rects-chat.txt >> shots/rects.txt

# --- chat, wave ---
launch --es snap chat-wave --ez freeze true
sleep 2
shot app-chat-wave

# --- no-internet screen (forced, for the comparison) ---
launch --es snap off
sleep 2
shot app-offline

# --- a real reply from Gemini: tap the first chip and wait for the text ---
adb logcat -c
launch
sleep 4
COORDS=$(tap_text chip "فكرة مشروع")
echo "chip coords: $COORDS"
[ -n "$COORDS" ] && adb shell input tap $COORDS
for i in $(seq 1 45); do
  R=$(adb logcat -d -s TOMA_REPLY | tr -d '\r')
  [ -n "$R" ] && break
  sleep 2
done
sleep 2
shot app-chat-real
adb logcat -d -s TOMA_REPLY | tr -d '\r' > shots/reply.txt
adb logcat -d -s TOMA | tr -d '\r' >> shots/logcat.txt
echo "--- reply ---"; cat shots/reply.txt

# --- the links card: ask for his work so the model hands over a link ---
adb logcat -c
launch --es ask "مين عملك؟"
for i in $(seq 1 45); do
  C=$(adb logcat -d -s TOMA_CARD | tr -d '\r')
  [ -n "$C" ] && break
  sleep 2
done
sleep 2
shot app-chat-links
adb logcat -d -s TOMA_REPLY | tr -d '\r' >> shots/reply.txt
adb logcat -d -s TOMA_CARD | tr -d '\r' >> shots/reply.txt

# --- network up, request blocked: the honest failure, no canned answer ---
adb shell settings put global http_proxy 127.0.0.1:9
adb logcat -c
launch --es ask "عايز فكرة مشروع"
for i in $(seq 1 30); do
  F=$(adb logcat -d -s TOMA | tr -d '\r' | grep -c "gemini failed")
  [ "$F" != "0" ] && break
  sleep 2
done
sleep 2
shot app-chat-fail
adb logcat -d -s TOMA | tr -d '\r' >> shots/logcat.txt
adb shell settings put global http_proxy :0

# --- airplane mode: the app still opens and draws everything from the APK ---
adb shell svc wifi disable || true
adb shell svc data disable || true
adb shell settings put global airplane_mode_on 1 || true
sleep 6
launch
sleep 3
shot app-airplane-start
PILL=$(tap_text pill "رجّعني للشات")
echo "pill coords: $PILL"
[ -n "$PILL" ] && adb shell input tap $PILL
sleep 2
shot app-airplane-chat
adb shell svc wifi enable || true
adb shell svc data enable || true
adb shell settings put global airplane_mode_on 0 || true

ls -la shots/
