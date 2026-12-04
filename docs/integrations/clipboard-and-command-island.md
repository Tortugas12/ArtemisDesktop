# 5. Two-Way Clipboard, Command Island & Diagnostics

This guide covers configuring and testing **loop-safe two-way clipboard sync**, using the floating **Command Island** and **Vibepollo Server Commands**, and using the built-in **Diagnostics** and **Logs** tools to troubleshoot issues.

---

## 1. Automatic Two-Way Clipboard Sync

Artemis Desktop synchronizes plain-text clipboards between Googlebook OS and your Windows host automatically whenever the stream window gains or loses focus, using **SHA-256 content hashing** so incoming text from Windows never echoes back in a loop.

### Step-by-Step Setup
1. Open **Artemis Desktop → Settings → Remote Desktop**.
2. Ensure **Automatic Two-Way Clipboard Sync** is toggled **On** (default).
3. Ensure your host is running **Vibepollo** or **Apollo** (standard Sunshine without Apollo clipboard endpoints does not support HTTPS clipboard sync).

### How to Test
1. **Googlebook → Windows:** Copy a sentence in a Googlebook app (like Chrome) → click into your Artemis Desktop stream window → press `Ctrl+V` in Windows Notepad.
   * **Expected:** The copied text pastes cleanly on your PC.
2. **Windows → Googlebook:** Copy different text in Windows (`Ctrl+C`) → click outside the stream window into a Googlebook app → paste (`Ctrl+V`).
   * **Expected:** The Windows text pastes cleanly on your Googlebook.
3. **Manual Sync:** Open the **Command Island** (`Ctrl+Alt+Shift+X`) and click **Pull Clipboard** or **Push Clipboard** anytime without switching windows.

---

## 2. Floating Command Island & Server Commands

The **Command Island** is a non-focus-stealing frosted glass bar docked at the top-center of your stream window.

### How to Open It
* **Mouse / Trackpad:** Move your cursor to the very top-center edge of the stream window (`12dp` hot-zone) and hover briefly (configurable `200ms`, `350ms`, or `500ms` in *Settings → Remote Desktop*).
* **Keyboard:** Press **`Ctrl + Alt + Shift + X`**.
* **Gamepad:** Press **`Start + Select`** together.

### Available Quick Actions
* **Mode Toggle:** Switch Desktop Mode ↔ Gaming Mode.
* **Window Toggle:** Switch Fullscreen ↔ Windowed.
* **Pointer Release:** Release/capture pointer (`Ctrl+Alt+Shift+Z`).
* **Stats HUD:** Toggle FPS / decode latency readout.
* **Quick Host Keys:** Send **`Ctrl+Alt+Del`** (for Windows lock screen / Task Manager) or **`Win Key`** directly.
* **Clipboard Pull / Push:** Force immediate clipboard sync.
* **Vibepollo Server Commands:** Any custom Server Commands configured on your Vibepollo host appear automatically in the expanded Quick Menu for one-click execution.
* **Disconnect / Quit:** Disconnect cleanly or close the running host app.

---

## 3. Built-In Diagnostics & In-App Logs

Whenever something behaves unexpectedly, you don't need ADB or a PC to inspect what happened:

1. **Diagnostics Modal** (left sidebar → **Diagnostics**):
   * Shows active host status (`ONLINE`/`OFFLINE`, HTTPS port, `Running ID`).
   * Shows native display probe (`Width × Height @ Hz`), preferred preset, and Auto-Resize mode.
   * Shows video codec, bitrate, HDR10, Qualcomm ULL, Virtual Display status, connected input devices, and **System Key Capture (Meta)** status (`Enabled` vs. `Setup Required`).
2. **Logs Modal** (left sidebar → **Logs**):
   * Live ring buffer (`DesktopLogBuffer`) capturing `LimeLog` events with routine background poll noise filtered out.
   * Click **Copy All** to copy logs straight to your clipboard for bug reports, or **Clear** before reproducing an issue.

---

## 4. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Clipboard doesn't sync between Googlebook and Windows | Feature disabled, host is legacy Sunshine (no Apollo clipboard API), or stream window didn't change focus | Enable **Automatic Two-Way Clipboard Sync** in *Settings → Remote Desktop*, or use **Pull / Push Clipboard** inside the Command Island (`Ctrl+Alt+Shift+X`). |
| Command Island pops down too easily when clicking browser tabs | Hover delay is too short (`200ms`) | Increase **Command Island Hover Delay** to `350ms` or `500ms` in *Settings → Remote Desktop*. |
| Vibepollo Server Commands don't appear in Quick Menu | No Server Commands defined on host, or client lacks Server Command permission | Add Server Commands in Vibepollo Web UI and enable **Server Commands** permission for your `Googlebook 14` client, then reconnect. |
