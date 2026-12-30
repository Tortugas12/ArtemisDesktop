#!/usr/bin/env bash
# Starts Xvfb + test pattern + tone + Sunshine + stand-in on a Linux runner.
set -uo pipefail
OUT=${OUT:-/tmp/audit-out}; mkdir -p "$OUT"; HERE=$(cd "$(dirname "$0")" && pwd)
SUN_VER=${SUN_VER:-v2025.924.154138}
sudo ip addr add 192.168.77.2/32 dev lo 2>/dev/null; sudo ip addr add 192.168.77.3/32 dev lo 2>/dev/null
sudo modprobe uinput || echo "WARN: no uinput module"
ls -l /dev/uinput && sudo chmod 666 /dev/uinput
if ! command -v sunshine >/dev/null; then
  curl -fsSL -o /tmp/sunshine.deb "https://github.com/LizardByte/Sunshine/releases/download/$SUN_VER/sunshine-ubuntu-24.04-amd64.deb" || exit 11
  sudo apt-get update -qq
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq /tmp/sunshine.deb xvfb ffmpeg pulseaudio x11-utils xclip python3-evdev >"$OUT/apt.log" 2>&1 || { tail -20 "$OUT/apt.log"; exit 12; }
fi
export DISPLAY=:77 XDG_RUNTIME_DIR=/tmp/xdg-audit; mkdir -p $XDG_RUNTIME_DIR; chmod 700 $XDG_RUNTIME_DIR
Xvfb :77 -screen 0 ${XVFB_SIZE:-1280x720}x24 +extension RANDR +extension XTEST >"$OUT/xvfb.log" 2>&1 &
sleep 2
pulseaudio --start --exit-idle-time=-1 2>"$OUT/pulse.log"
pactl load-module module-null-sink sink_name=audit >/dev/null; pactl set-default-sink audit
ffplay -loglevel error -noborder -f lavfi -i "testsrc2=size=1280x720:rate=60" >"$OUT/ffplay.log" 2>&1 &
ffmpeg -loglevel error -re -f lavfi -i "sine=frequency=440" -f pulse audit >"$OUT/tone.log" 2>&1 &
mkdir -p ~/.config/sunshine
cat > ~/.config/sunshine/sunshine.conf <<CONF
port = 48989
capture = x11
encoder = software
sw_preset = ultrafast
sw_tune = zerolatency
hevc_mode = 1
av1_mode = 1
upnp = disabled
min_log_level = info
origin_web_ui_allowed = lan
log_path = $OUT/sunshine.log
CONF
echo '{"env":{},"apps":[{"name":"Desktop"}]}' > ~/.config/sunshine/apps.json
# The host injects keys for real: the island's Ctrl+Alt+Del button rebooted the runner in runs 5 and 6.
sudo systemctl mask ctrl-alt-del.target; sudo systemctl daemon-reload
sudo udevadm settle; sudo setfacl -b /dev/uinput 2>/dev/null; sudo chmod 666 /dev/uinput; ls -l /dev/uinput   # the package's udev rule resets this
sunshine --creds audit audit >"$OUT/creds.log" 2>&1
# Sunshine's PulseAudio capture sometimes aborts between sessions, so bring it back and leave a mark the suites can report.
( while true; do sunshine >>"$OUT/sunshine-stdout.log" 2>&1; echo "$(date +%s) sunshine exited $?" >>"$OUT/host-crashes.txt"; sleep 2; done ) </dev/null >/dev/null 2>&1 &   # detached, or the CI step waits for it forever
for i in $(seq 40); do curl -s -o /dev/null http://127.0.0.1:48989/serverinfo && break; sleep 1; done
curl -s http://127.0.0.1:48989/serverinfo | head -c 900; echo
python3 -c "import cryptography" 2>/dev/null || pip install -q --break-system-packages cryptography
python3 "$HERE/standin.py" --selftest || exit 13
nohup python3 "$HERE/standin.py" --sunshine 127.0.0.1:48989 >"$OUT/standin.log" 2>&1 &
for i in $(seq 40); do grep -q "stand-in ready" "$OUT/standin.log" && break; sleep 1; done
cat "$OUT/standin.log"; grep -q "stand-in ready" "$OUT/standin.log" || { tail -40 "$OUT/sunshine.log"; exit 14; }
sudo nohup python3 "$HERE/inputlog.py" "$OUT/host-input.jsonl" >"$OUT/inputlog.log" 2>&1 &

python3 - <<'PY' || echo "WARN: this user cannot create input devices, input checks will fail"
import os; os.close(os.open("/dev/uinput", os.O_RDWR))
PY
