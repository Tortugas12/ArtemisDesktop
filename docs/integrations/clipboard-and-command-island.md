# 5. Two-Way Clipboard, Command Island & Diagnostics

This guide covers configuring and testing **loop-safe two-way clipboard sync**, using the shortcut-triggered **Command Island** (including live **Fullscreen / Windowed Scaling** and **Aspect Ratio** switching plus **Vibepollo Server Commands**), and using the built-in **Diagnostics** and **Logs** tools to troubleshoot issues.

---

## 1. Automatic Two-Way Clipboard Sync

Artemis Desktop synchronizes plain-text clipboards between Googlebook OS and your Windows host automatically whenever the stream window gains or loses focus, using **SHA-256 content hashing** so incoming text from Windows never echoes back in a loop. Each copied text is sent once.

### Step-by-Step Setup
1. Open **Artemis Desktop → Settings → Remote Desktop**.
2. Ensure **Automatic Two-Way Clipboard Sync** is toggled **On** (default).
3. Ensure your host is running **Vibepollo** or **Apollo** (standard Sunshine without Apollo clipboard endpoints does not support HTTPS clipboard sync).

### How to Test
1. **Googlebook → Windows:** Copy a sentence in a Googlebook app (like Chrome) → click into your Artemis Desktop stream window → press `Ctrl+V` in Windows Notepad.
   * **Expected:** The copied text pastes cleanly on your PC.
2. **Windows → Googlebook:** Copy different text in Windows (`Ctrl+C`) → click outside the stream window into a Googlebook app → paste (`Ctrl+V`).
   * **Expected:** The Windows text pastes cleanly on your Googlebook.
3. **Manual Sync:** Open the **Command Island** (`Ctrl+Alt+Shift+X`) and click **Clipboard -> Host** or **Host -> Clipboard** anytime without switching windows.

---

## 2. Shortcut-Only Command Island & Server Commands

The **Command Island** is a frosted glass control bar docked at the top-center of your stream window. It **never auto-appears on mouse hover**—so sweeping to the top edge of your screen to click browser tabs or window controls will never trigger it accidentally.

### How to Open & Close It
* **Keyboard:** Press **`Ctrl + Alt + Shift + X`** to open the Command Island and Quick Commands popover (press again to close).
* **Gamepad:** Press **`Start + Select`** together to toggle the Command Island. Move with the D-pad or stick, press **A** to choose and **B** to close. The PC doesn't receive these presses.
* **Mouse Dismissal:** Click the **Close** button on the right end of the Command Island bar to dismiss it and immediately re-capture the pointer.

### Available Quick Actions
* **Mode Toggle:** Switch Desktop Mode ↔ Gaming Mode *(automatically updates resolution when Desktop integer scaling is active)*.
* **Window Toggle:** Switch Fullscreen ↔ Windowed *(automatically switches between your Fullscreen and Windowed Desktop scaling profiles)*.
* **Stats HUD:** Toggle FPS, decode latency, resolution, active scaling badge (`1:1 DPI`, `1x`, `2x`, `3x`), and Aspect Ratio readout.
* **Commands:** Expand or collapse the Quick Commands popover.
* **FS Scale / Win Scale (`Vibepollo DPI`, `1x`, `2x`, `3x`):** Live-adjust Desktop scaling for the active window state (saves automatically and reconnects).
* **Aspect Ratio (`Fit`, `16:9`, `16:10`, `4:3`, `21:9`, `32:9`):** Live-switch Virtual Display aspect ratio without leaving the session.
* **Quick Host Keys:** Send **`Ctrl+Alt+Del`** (for Windows lock screen / Task Manager) or **`Win Key`** directly.
* **Clipboard Pull / Push:** Force immediate clipboard sync.
* **Vibepollo Server Commands:** Any custom Server Commands configured on your Vibepollo host (such as `SetDpi` presets) appear automatically in the expanded Quick Menu for one-click execution.
* **Disconnect / Quit:** Disconnect cleanly or close the running host app.

---

## 3. Built-In Diagnostics & In-App Logs

Whenever something behaves unexpectedly, you don't need ADB or a PC to inspect what happened:

1. **Diagnostics Modal** (left sidebar → **Diagnostics**):
   * Shows active host status (`ONLINE`/`OFFLINE`, HTTPS port, `Running ID`).
   * Shows native display probe (`Width × Height @ Hz`), preferred preset, **Fullscreen & Windowed Desktop Scaling / Aspect Ratio**, and Auto-Resize mode.
   * Shows video codec, bitrate, HDR10, Qualcomm ULL, Virtual Display status, connected input devices, and live **System Key Capture (Meta)** status (`Active`, `Enabled (Not Bound)`, or `Setup Required`).
2. **Logs Modal** (left sidebar → **Logs**):
   * Live ring buffer (`DesktopLogBuffer`) capturing `LimeLog` events with routine background poll noise filtered out.
   * Click **Copy Logs** to copy logs straight to your clipboard for bug reports, or **Clear** before reproducing an issue.

---

## 4. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Clipboard doesn't sync between Googlebook and Windows | Feature disabled, host is legacy Sunshine (no Apollo clipboard API), or stream window didn't change focus | Enable **Automatic Two-Way Clipboard Sync** in *Settings → Remote Desktop*, or use **Clipboard -> Host / Host -> Clipboard** inside the Command Island (`Ctrl+Alt+Shift+X`). |
| Command Island doesn't open when hovering at the top of the screen | By design—Command Island is shortcut-only so top-edge browser tabs and title bars are never blocked | Press **`Ctrl + Alt + Shift + X`** on your keyboard or **`Start + Select`** on a controller to toggle the Command Island. |
| Vibepollo Server Commands don't appear in Quick Menu | No Server Commands defined on host, or client lacks Server Command permission | Add Server Commands in Vibepollo Web UI and enable **Server Commands** permission for your `Googlebook 14` client, then reconnect. |
