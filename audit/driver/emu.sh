#!/usr/bin/env bash
# Installs, creates and boots the emulator. IMAGE may list fallbacks, separated by spaces.
set -uo pipefail
OUT=${OUT:-/tmp/audit-out}; mkdir -p "$OUT"
IMAGES=${IMAGES:-"system-images;android-37.0;android-desktop;x86_64 system-images;android-36;google_apis;x86_64"}
export ANDROID_AVD_HOME=${ANDROID_AVD_HOME:-$HOME/.android/avd}; mkdir -p "$ANDROID_AVD_HOME"
T=$ANDROID_HOME/cmdline-tools/latest/bin
export PATH=$PATH:$ANDROID_HOME/platform-tools
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules >/dev/null
sudo udevadm control --reload-rules; sudo udevadm trigger --name-match=kvm; sleep 1; ls -l /dev/kvm
yes | $T/sdkmanager --licenses >/dev/null 2>&1
$T/sdkmanager --install "cmdline-tools;latest" >"$OUT/sdk0.log" 2>&1
[ -d $ANDROID_HOME/cmdline-tools/latest-2 ] && T=$ANDROID_HOME/cmdline-tools/latest-2/bin
$T/sdkmanager --install emulator platform-tools >"$OUT/sdk.log" 2>&1
command -v adb >/dev/null || { echo "no adb"; exit 2; }
for IMG in $IMAGES; do
  echo "== trying $IMG"
  $T/sdkmanager --channel=2 --install "$IMG" >>"$OUT/sdk.log" 2>&1 || { tail -c 600 "$OUT/sdk.log"; continue; }
  $T/avdmanager delete avd -n audit >/dev/null 2>&1
  $T/avdmanager list device -c > "$OUT/devices.txt" 2>/dev/null
  DEV=$(grep -m1 -E '^desktop_medium' "$OUT/devices.txt" || echo pixel_tablet)
  echo no | $T/avdmanager create avd -n audit -k "$IMG" -d "$DEV" --force 2>&1 | tail -2
  CFG=$ANDROID_AVD_HOME/audit.avd/config.ini
  { echo "hw.lcd.width=${LCD_W:-1920}"; echo "hw.lcd.height=${LCD_H:-1080}"; echo "hw.lcd.density=${LCD_D:-160}"
    echo "hw.ramSize=4096"; echo "hw.cpu.ncore=4"; echo "hw.keyboard=yes"; echo "disk.dataPartition.size=6G"; } >> "$CFG"
  nohup $ANDROID_HOME/emulator/emulator -avd audit -no-window -no-audio -no-boot-anim -no-snapshot \
     -gpu ${GPU:-swiftshader_indirect} -accel on -memory 4096 -cores 4 >"$OUT/emulator.log" 2>&1 &
  EPID=$!; t0=$(date +%s)
  while [ $(( $(date +%s) - t0 )) -lt 480 ]; do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    kill -0 $EPID 2>/dev/null || { echo "emulator exited"; tail -20 "$OUT/emulator.log"; break; }
    sleep 3
  done
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then
    echo "booted $IMG on $DEV in $(( $(date +%s) - t0 ))s"; echo "$IMG" > "$OUT/image.txt"
    for i in $(seq 30); do adb shell pm path android >/dev/null 2>&1 && break; sleep 2; done
    adb root; sleep 3; adb wait-for-device
    adb shell settings put global window_animation_scale 0
    adb shell settings put global transition_animation_scale 0
    adb shell settings put system screen_off_timeout 2147483647
    adb shell settings put global stay_on_while_plugged_in 7
    adb shell settings put secure immersive_mode_confirmations confirmed
    exit 0
  fi
  kill $EPID 2>/dev/null; sleep 5; kill -9 $EPID 2>/dev/null
done
exit 1
