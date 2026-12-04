# 4. Windowing, Auto-Resize & Virtual Display

This guide explains how Artemis Desktop's separate stream windows, native Android Desktop Windowing fullscreen toggle, automatic Virtual Display resize reconnects, per-app defaults, and Snapdragon X Elite video settings work—plus how to test and troubleshoot them.

---

## 1. How Separate Stream Windows Work

* The main library (`DesktopMainActivity`) and the active stream (`Game`) run in **separate OS tasks** (`android:taskAffinity="${applicationId}.stream"`, `FLAG_ACTIVITY_NEW_TASK`).
* **Closing the stream window (`X`)** ends only the stream task (`quitOnStop = false`), leaving both the main Artemis Desktop library and your remote host app running.
* **Resizing or toggling fullscreen** never loops back into fullscreen because `DesktopSessionHost` syncs live `isInMultiWindowMode` state and commits even-aligned window pixel dimensions synchronously before reconnecting.

---

## 2. Step-by-Step Setup

### Step A: Configure Display & Window Defaults
1. Open **Artemis Desktop → Settings → Display**.
2. Set your preferred defaults:
   * **Window Mode:** `Borderless` (default fullscreen), `Fullscreen`, or `Windowed`.
   * **Use Vibepollo / Apollo Virtual Display:** **On** (recommended—lets Windows match your exact Googlebook window/panel dimensions and 120 Hz refresh rate).
   * **Auto-adjust resolution on window resize:** **On** (recommended—waits `550ms` after you finish dragging a window edge, then performs a ~1-second reconnect so Windows matches the new window pixels 1:1). Turn **Off** if you prefer a manual on-screen resize prompt instead.
   * **Resolution / DPI Preset:** `Auto Match Display` (recommended) or `Match Window Size`.
   * **Refresh Rate:** `120 Hz` (or `Auto`).
   * **Video Scale Mode:** `Fit (Preserve Aspect Ratio)` (recommended) or `Fill Window`.

### Step B: Configure Snapdragon X Elite Video Tuning
1. Open **Settings → Video**.
2. Recommended HP Googlebook 14 defaults:
   * **Video Codec:** `Auto (AV1 -> HEVC -> H.264)` (or force `AV1` / `HEVC` if your host GPU supports hardware encoding).
   * **Qualcomm Ultra-Low Latency (ULL) Decoder:** **On** (minimizes MediaCodec frame queue latency).
   * **HDR 10-bit Output:** **On** (if your host and display support HDR).
   * **Target Bitrate:** `100–150 Mbps` on Wi-Fi 6E/7 (`30–60 Mbps` over remote/Tailscale links).

### Step C: Save Per-App Launch Defaults
1. Click any app card in the Library to open the right-side **Launch Inspector**.
2. Select **Input Mode** (`Desktop` or `Gaming`), **Window** (`New Window` or `Fullscreen`), and **Virtual Display** (`On` or `Off`).
3. Check **Save as default for this app** and click **Launch**.

---

## 3. Testing & Verification

1. **Test First-Press Fullscreen Toggle:** Launch a stream in Windowed mode → press **`Ctrl + Alt + Shift + F`**.
   * **Expected:** Enters fullscreen immediately on the first press (no double-tap needed). Press `Ctrl+Alt+Shift+F` again → exits cleanly back to Windowed mode.
2. **Test Auto-Resize Virtual Display:** In Windowed mode with *Auto-adjust resolution on window resize* enabled, drag a window corner to resize the window by more than 32 pixels and release.
   * **Expected:** After ~`550ms`, a brief bottom banner says *"Adjusting display to `<W>x<H>`…"* and the stream reconnects ~1 second later at the exact even-aligned window resolution (`>= 640x360`).
3. **Test Live Performance Stats HUD:** Press **`Ctrl + Alt + Shift + S`**.
   * **Expected:** Compact HUD displays live FPS, decode latency (`ms`), codec (`AV1`/`HEVC`), and stream resolution.

---

## 4. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Exiting fullscreen leaves tiny black bars or blurry text | *Auto-adjust resolution on window resize* is Off, or Virtual Display is disabled on the host | Enable **Auto-adjust resolution on window resize** in *Settings → Display* and confirm **Virtual Display** is enabled for your client in Vibepollo. |
| Stream reconnects repeatedly while dragging a window | Window layout changing >32px rapidly | Drag to your target size and release; the `550ms` debounce and `1500ms` post-connect cooldown prevent resize loops. If you resize frequently, turn **Auto-adjust** Off to use the manual resize prompt. |
| High decode latency or stutter | Host GPU encoding AV1 in software, or bitrate exceeds Wi-Fi bandwidth | Press `Ctrl+Alt+Shift+S` to inspect decode latency; switch codec from `AV1` to `HEVC (H.265)` or lower bitrate in *Settings → Video*. |
| Stream window closes the whole app | Running an outdated build prior to `rev_02` | Verify you installed the latest `rev_05` APK from GitHub Actions. |
