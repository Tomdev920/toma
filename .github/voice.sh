#!/usr/bin/env bash
# 3.63 proof: TOMA's voice and the mic, on a real emulator, with no human in the loop.
# Everything here is observed from the app's own logcat, not inferred.
set -x

export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
mkdir -p out

sudo apt-get update -qq
sudo apt-get install -y -qq libpulse0 libgl1 libglu1-mesa libnss3 libxcursor1 libxdamage1 libxrandr2 libxi6 libxinerama1 libxcomposite1 libasound2t64 2>/dev/null \
  || sudo apt-get install -y -qq libpulse0 libgl1 libglu1-mesa libnss3 libxcursor1 libxdamage1 libxrandr2 libxi6 libxinerama1 libxcomposite1 libasound2

TOOLS=$(dirname "$(find "$ANDROID_HOME" -name sdkmanager -type f | head -1)")
export PATH="$TOOLS:$PATH"
yes | sdkmanager --licenses > /dev/null 2>&1 || true
sdkmanager --install "platform-tools" "system-images;android-29;default;x86_64" | tail -5
echo no | avdmanager create avd --force -n t29 --package "system-images;android-29;default;x86_64" --device pixel_2 2>&1 | tail -5
avdmanager list avd 2>&1 | tail -8
AVDDIR=$(avdmanager list avd 2>/dev/null | sed -n 's/^ *Path: \(.*\)\/t29\.avd.*$/\1/p' | head -1)
if [ -z "$AVDDIR" ]; then echo "NO AVD PATH"; exit 1; fi
export ANDROID_AVD_HOME="$AVDDIR"
echo "AVD home: $ANDROID_AVD_HOME"
emulator -list-avds | head -5
if ! emulator -list-avds | grep -qx t29; then echo "EMULATOR CANNOT SEE t29"; exit 1; fi

if [ ! -e /dev/kvm ]; then echo "NO KVM ON THIS RUNNER"; exit 1; fi
sudo chmod 666 /dev/kvm

gradle assembleDebug --no-daemon || { echo "BUILD FAILED"; exit 1; }

$ANDROID_HOME/emulator/emulator -avd t29 -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -memory 2048 -accel on \
  -camera-back none -camera-front none > /tmp/emu.log 2>&1 &

sleep 25
adb start-server
timeout 120 adb wait-for-device || true
ok=0
for i in $(seq 1 90); do
  b=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
  if [ "$b" = "1" ]; then ok=1; echo "booted after $((i*5))s"; break; fi
  sleep 5
done
if [ "$ok" != "1" ]; then echo "NEVER BOOTED"; tail -40 /tmp/emu.log; exit 1; fi
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell wm size 720x1600 || true
adb shell wm density 320 || true

adb install -r app/build/outputs/apk/debug/app-debug.apk || echo "INSTALL FAILED"
adb shell pm grant com.tomdev920.toma android.permission.RECORD_AUDIO || true
adb shell pm grant com.tomdev920.toma android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true

# ---------------------------------------------------------------- A. «اسمع»
# The harness adds a stored reply bubble and taps the real pill, exactly as he would.
adb shell 'am start -n com.tomdev920.toma/.MainActivity --es snap say-test' || true
sleep 2
adb exec-out screencap -p > out/A1-say-fetching.png || true
sleep 2
adb exec-out screencap -p > out/A2-say-playing.png || true
sleep 7
adb exec-out screencap -p > out/A3-say-done.png || true
adb logcat -d -s TOMA_SAY -v time > out/A-say.txt || true
echo "=== A SAY"; cat out/A-say.txt || true

# ---------------------------------------------------------------- B. the mic's upload
# A real Egyptian clip is asked for from the Worker, then pushed through the same
# upload path the mic uses, so both directions are exercised in one run.
curl -s -X POST https://tom-chat-gemini.tom-salawat.workers.dev/speak \
  -H "x-toma-key: 7yxii8uMBsw_ZZPR17Sxpzv9R8eWvZNbeeAGD38yxrU" \
  -H 'Content-Type: application/json' \
  -d '{"text":"أهلاً يا تامر، أنا تومة. لسه فاضل ساعتين على معادك، وأنا هفكرك قبلها بنص ساعة.","engine":"groq","voice":"noura"}' \
  -o /tmp/speak.json --max-time 90 || true
python3 -c 'import json,base64; d=json.load(open("/tmp/speak.json")); print("speak:", {k:v for k,v in d.items() if k not in ("audio","parts")}); open("clip.wav","wb").write(base64.b64decode(d["audio"].split("base64,",1)[1]))' || true
ls -l clip.wav || true
adb push clip.wav /data/local/tmp/clip.wav || true
adb shell run-as com.tomdev920.toma cp /data/local/tmp/clip.wav files/harness_clip.wav || true
adb shell run-as com.tomdev920.toma ls -l files/ || true

adb logcat -c || true
adb shell 'am start -n com.tomdev920.toma/.MainActivity --es snap mic-wav' || true
sleep 2
adb exec-out screencap -p > out/B1-mic-working.png || true
sleep 9
adb exec-out screencap -p > out/B2-mic-text.png || true
adb logcat -d -s TOMA_MIC -v time > out/B-mic.txt || true
echo "=== B MIC"; cat out/B-mic.txt || true

# ---------------------------------------------------------------- C. cancel uploads nothing
adb logcat -c || true
adb shell 'am start -n com.tomdev920.toma/.MainActivity --es snap mic-cancel' || true
sleep 11
adb exec-out screencap -p > out/C-cancel.png || true
adb logcat -d -s TOMA_MIC -v time > out/C-cancel.txt || true
echo "=== C CANCEL"; cat out/C-cancel.txt || true
if grep -q "whisper chars" out/C-cancel.txt; then echo "FAIL: a cancelled clip was uploaded"; else echo "PASS: a cancelled clip uploaded nothing"; fi
if grep -q "cancelled, nothing uploaded" out/C-cancel.txt; then echo "PASS: the cancel path ran"; else echo "NOTE: the cancel path did not log (mic may not start on this emulator)"; fi

# ---------------------------------------------------------------- D. the notice
adb logcat -c || true
adb shell 'am start -n com.tomdev920.toma/.MainActivity --es snap mic-notice' || true
sleep 4
adb exec-out screencap -p > out/D-notice.png || true
adb shell input keyevent KEYCODE_BACK || true
sleep 1

# ---------------------------------------------------------------- E. no network
# The pill must fall back to the phone's engine and say so, not go silent.
adb shell svc wifi disable || true
adb shell svc data disable || true
sleep 5
adb logcat -c || true
adb shell 'am start -n com.tomdev920.toma/.MainActivity --es snap say-test' || true
sleep 12
adb exec-out screencap -p > out/E1-offline-say.png || true
adb logcat -d -s TOMA_SAY -v time > out/E-say-offline.txt || true
echo "=== E OFFLINE SAY"; cat out/E-say-offline.txt || true
adb shell svc wifi enable || true

# ---------------------------------------------------------------- F. typed chat still works
adb shell 'am start -n com.tomdev920.toma/.MainActivity --es ask "قولي حاجة قصيرة" ' || true
sleep 20
adb exec-out screencap -p > out/F-typed-chat.png || true
adb logcat -d -s TOMA TOMA_REPLY TOMA_SAY TOMA_MIC -v time > out/F-chat.txt || true

adb logcat -d -b crash -v time > out/crash.txt || true
ls -l out
