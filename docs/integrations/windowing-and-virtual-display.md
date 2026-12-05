# 4. Windowing, UI Scaling, Aspect Ratio & Virtual Display

This guide explains how Artemis Desktop's separate stream windows, **Desktop UI Scaling (`100%`–`225%`)**, **Aspect Ratio** presets (`Fit to Window`, `16:9`, `16:10`, `4:3`, `21:9`, `32:9`), automatic Virtual Display resize reconnects, and Snapdragon X Elite video settings work—plus how to test and troubleshoot them.

---

## 1. How Separate Stream Windows, UI Scaling & Aspect Ratio Work

* **Independent Stream Windows:** The main library (`DesktopMainActivity`) and the active stream (`Game`) run in separate OS tasks (`android:taskAffinity="${applicationId}.stream"`, `FLAG_ACTIVITY_NEW_TASK`). Closing the stream window (`X`) ends only the stream task (`quitOnStop = false`).
* **Desktop-Only UI Scaling (`100%`–`225%`):** Windows often locks or greys out its Display Settings scale dropdown on virtual display drivers (SudoVDA). Artemis Desktop replicates Windows UI scaling on the client side by dividing the requested Virtual Display resolution by your chosen percentage (`100%`, `125%`, `150%`, `175%`, `200%`, `225%`) whenever **Desktop Mode** is active—making text, menus, and small windows crisp and comfortable while reducing host encode load. **Gaming Mode** always ignores UI Scaling and stays at `100%` preset resolution.
* **Aspect Ratio Presets:** Choose **Fit to Window** (zero black bars; matches your display or window shape) or lock to **16:9**, **16:10**, **4:3**, **21:9**, or **32:9**.
  * With **Auto Match Display** or **Match Window Size**, locked aspect ratios are inscribed inside your display or window bounds with clean letterboxing/pillarboxing and zero stretching.
  * With fixed presets (**1080p**, **1440p**, **4K**), the preset sets the vertical height tier just like a real monitor:
    * **1080p:** `16:9` (`1920×1080`), `16:10` (`1728×1080`), `4:3` (`1440×1080`), `21:9` (`2560×1080`), `32:9` (`3840×1080`)
    * **1440p:** `16:9` (`2560×1440`), `16:10` (`2304×1440`), `4:3` (`1920×1440`), `21:9` (`3440×1440`), `32:9` (`5120×1440`)
    * **4K:** `16:9` (`3840×2160`), `16:10` (`3456×2160`), `4:3` (`2880×2160`), `21:9` (`5120×2160`), `32:9` (`7680×2160`)

---

## 2. Step-by-Step Setup

### Step A: Configure Display, UI Scaling & Aspect Ratio
1. Open **Artemis Desktop → Settings → Display**.
2. Set your preferred defaults:
   * **Window Mode:** `Borderless` (default fullscreen), `Fullscreen`, or `Windowed`.
   * **Use Vibepollo / Apollo Virtual Display:** **On** (required so Windows dynamically matches your computed resolution and 120 Hz refresh rate).
   * **Auto-adjust resolution on window resize:** **On** (waits `550ms` after dragging a window edge, then reconnects in ~1 second using your current UI Scale & Aspect Ratio).
   * **Resolution Preset:** `Auto Match Display` (recommended), `Match Window Size`, `1080p`, `1440p`, or `4K`.
   * **Desktop UI Scale (Desktop Mode Only):** `100%`, `125%`, `150%`, `175%`, `200%`, or `225%` (for a 14" `2880×1800` Googlebook screen, **`150%`** → `1920×1200` or **`125%`** → `2304×1440` is a great starting point).
   * **Aspect Ratio:** `Fit to Window` (recommended), `16:9`, `16:10`, `4:3`, `21:9`, or `32:9`.
   * **Refresh Rate:** `120 Hz` (or `Auto`).
3. Check the **Effective Virtual Display Output** card at the bottom of the Display tab to verify the exact Desktop Mode and Gaming Mode resolutions before launching.

### Step B: Change UI Scale or Aspect Ratio Mid-Session
1. While streaming, press **`Ctrl + Alt + Shift + X`** (or gamepad `Start + Select`) to open the **Command Island**.
2. In the expanded Quick Commands popover, click any **UI Scale** (`100%`–`225%`) or **Aspect** (`Fit`, `16:9`, `16:10`, `4:3`, `21:9`, `32:9`) chip.
3. The choice is saved immediately and the stream refreshes in ~1 second at the new resolution.

### Step C: Configure Snapdragon X Elite Video Tuning
1. Open **Settings → Video**.
2. Recommended HP Googlebook 14 defaults:
   * **Video Codec:** `Auto (AV1 -> HEVC -> H.264)` (or force `HEVC` on Snapdragon X Elite if AV1 isn't exposed).
   * **Qualcomm Ultra-Low Latency (ULL) Decoder:** **On**.
   * **HDR 10-bit Output:** **On** (if supported by host and display).
   * **Target Bitrate:** `100–150 Mbps` on Wi-Fi 6E/7 (`30–60 Mbps` over remote/Tailscale links).

---

## 3. Testing & Verification

1. **Verify Desktop UI Scale vs. Gaming Mode:**
   * Set **Desktop UI Scale** to `150%` in *Settings → Display*.
   * Launch **Virtual Desktop** (Desktop Mode) and press `Ctrl+Alt+Shift+S` → **Expected:** Stats HUD shows the scaled resolution (e.g., `1920x1200 (150% • Fit)` on a `2880×1800` panel) and Windows text is visibly larger.
   * Press `Ctrl+Alt+Shift+M` to switch to **Gaming Mode** → **Expected:** Stream refreshes to `100%` preset resolution (e.g., `2880x1800 (100% • Fit)`).
2. **Verify Aspect Ratio Presets:**
   * Open the Command Island (`Ctrl+Alt+Shift+X`) and tap **`21:9`** → **Expected:** Stream reconnects to a true `21:9` virtual display with clean top/bottom letterboxing and zero image distortion.
3. **Verify Small-Window Auto-Resize Floor:**
   * In Windowed mode with `200%` UI Scale, drag the window very small → **Expected:** Resolution clamps cleanly at `>= 640×360` while preserving your chosen aspect ratio with no resize loops.

---

## 4. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Changing UI Scale in Command Island says *"Saved for Desktop Mode"* without reconnecting | You are currently in **Gaming Mode**, which always uses `100%` preset resolution | Press `Ctrl+Alt+Shift+M` to switch to **Desktop Mode**; the saved UI scale applies automatically. |
| Black bars appear on top/bottom or sides of the window | A locked Aspect Ratio (`16:9`, `21:9`, `4:3`, etc.) is selected instead of `Fit to Window` | Select **Fit to Window** in *Settings → Display* or the Command Island (`Ctrl+Alt+Shift+X`). |
| Exiting fullscreen leaves blurry text | *Auto-adjust resolution on window resize* is Off, or Virtual Display is disabled on the host | Enable **Auto-adjust resolution on window resize** in *Settings → Display* and confirm **Virtual Display** is enabled in Vibepollo. |
| Stream reconnects repeatedly while dragging a window | Window layout changing >32px rapidly | Drag to your target size and release; the `550ms` debounce and `1500ms` post-connect cooldown prevent resize loops. |
