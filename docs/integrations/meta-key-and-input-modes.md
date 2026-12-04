# 3. Trackpad, Input Modes & Meta Key Setup

This guide covers setting up Googlebook OS's Accessibility Service for deterministic **Meta (Windows/Launcher) key routing**, configuring **Desktop Mode** vs. **Gaming Mode**, verifying **two-finger trackpad scrolling** and **real-time dragging**, and troubleshooting external mice and gamepads.

---

## 1. One-Time Setup: Enabling Meta Key Capture on Googlebook OS

By default, Googlebook OS (Android 17) intercepts the physical **Meta / Search / Launcher** key inside `PhoneWindowManager` *before* any app receives it. Artemis Desktop bundles a focus-gated `KeyboardAccessibilityService` (`FLAG_REQUEST_FILTER_KEY_EVENTS`) that intercepts Meta only when an active stream window has focus—never stealing keys when you're using other apps.

### Step-by-Step Setup
1. Open **Artemis Desktop**.
2. In the left sidebar, click **Settings** → open the **Input** tab.
3. Find the **System Key Capture (Meta Key)** card. If it shows **Setup Required** (amber), click **Enable in Accessibility Settings**.
4. Googlebook OS opens **Settings → Accessibility**.
5. Scroll to **Downloaded apps** (or **Installed services**) and select **Artemis Desktop Keyboard**.
6. Toggle **Use Artemis Desktop Keyboard** to **On**, then confirm **Allow** on the system prompt.
   * *Note:* If Android blocks the toggle with *"Restricted setting"*, open **Android Settings → Apps → Artemis Desktop → ⋮ (top-right menu) → Allow restricted settings**, then return to Accessibility and toggle **Artemis Desktop Keyboard** on.
7. Return to **Artemis Desktop**.
   * **Pass check:** The **System Key Capture (Meta Key)** badge in *Settings → Input* (and in *Diagnostics*) automatically flips to **Enabled** (green).

---

## 2. Exact Meta Key Routing Matrix (`MetaKeyPolicy`)

Once **Artemis Desktop Keyboard** is enabled, the Meta key (and every Meta+key combo like `Win+D`, `Win+E`, `Win+V`, `Win+Shift+S`) follows these exact rules:

| Stream State | Solo Meta Key | Meta + Key (e.g., `Win+D`) | Destination |
| :--- | :--- | :--- | :--- |
| **Gaming Mode** (Windowed or Fullscreen, focused) | Locked out (swallowed) | Locked out (swallowed) | **Neither** Googlebook OS nor Host |
| **Desktop Mode — Fullscreen** | Sent as `VK_LWIN` / `VK_RWIN` | Sent with `MODIFIER_META` | **Host PC** (never Googlebook OS) |
| **Desktop Mode — Pointer Captured** | Sent as `VK_LWIN` / `VK_RWIN` | Sent with `MODIFIER_META` | **Host PC** (never Googlebook OS) |
| **Desktop Mode — Windowed (Mouse Active)** | Sent as `VK_LWIN` / `VK_RWIN` | Sent with `MODIFIER_META` | **Host PC** (never Googlebook OS) |
| **Desktop Mode — Windowed (Mouse Released via `Ctrl+Alt+Shift+Z`)** | Passed through | Passed through | **Googlebook OS** |
| **Stream Unfocused** or **Command Island Quick Menu Open** | Passed through | Passed through | **Googlebook OS** |

---

## 3. Desktop Mode vs. Gaming Mode & Trackpad Pipeline

Switch modes anytime with **`Ctrl + Alt + Shift + M`** or from the **Command Island**.

### Desktop Mode (`DESKTOP_ABSOLUTE`)
* **Default for:** `Virtual Desktop`, `Desktop`, `Windows Desktop`, `Explorer`, `mstsc`.
* **Pointer:** Uncaptured 1:1 absolute cursor (`PointerIcon.TYPE_NULL` hides the local Android cursor over the stream so you never see double cursors).
* **Click-and-Drag (Scrollbars & Text Selection):** Uses unbuffered touch dispatch (`requestUnbufferedDispatch`) on `ACTION_DOWN` and translates `backgroundTouchView` coordinates into `streamContainer` space, streaming every `ACTION_MOVE` at up to 120 Hz with zero freeze-until-release.
* **Two-Finger Trackpad Scroll:** Intercepts Android 14–17 `MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE` streams (and `ACTION_SCROLL` wheel events) through `DesktopScrollTracker` with a fractional high-res wheel accumulator, honoring **Settings → Input → Natural Trackpad Scrolling**.
* **True Pointer Release:** Press **`Ctrl + Alt + Shift + Z`** to restore the local Googlebook arrow cursor, pause remote mouse forwarding, and return Meta to Googlebook OS (in windowed mode). Press it again to resume.

### Gaming Mode (`GAMING_CAPTURED`)
* **Default for:** Games, Playnite, Steam Big Picture.
* **Pointer:** Calls `requestPointerCapture()` for infinite 3D/FPS mouselook. Relative deltas are normalized by `1 / displayDensity` before applying **Trackpad & Mouse Sensitivity** (`0.15x–2.50x` in *Settings → Input*).
* **Two-Finger Scroll & Buttons:** Full two-finger scrolling via `TouchpadCaptureTracker`, plus external mouse scroll wheel and Back/Forward side buttons (`X1`/`X2`).

### Gamepad Support
* USB, Bluetooth, and 2.4 GHz controllers are hot-plugged automatically and always routed directly to the host regardless of Desktop/Gaming mode.
* Press **`Start + Select`** simultaneously on any controller to open the **Command Island**.

---

## 4. Step-by-Step Verification Tests

1. **Test Desktop 2-Finger Scroll:** Launch `Virtual Desktop` in **Desktop Mode** → open a long webpage in a browser on your host → swipe two fingers up/down and left/right on the Googlebook trackpad.
   * **Expected:** Smooth continuous scrolling; toggling *Natural Trackpad Scrolling* in *Settings → Input* reverses scroll direction.
2. **Test Desktop Drag & Text Highlight:** In the same browser, click-and-drag the vertical scrollbar and click-and-drag across a paragraph of text.
   * **Expected:** The scrollbar and blue text highlight track your finger smoothly in real time before you lift off the trackpad.
3. **Test Gaming Mode Meta Lockout:** Press `Ctrl+Alt+Shift+M` (HUD shows **Gaming Mode**) → tap the Meta key and press `Meta+D`.
   * **Expected:** Nothing opens on Googlebook OS and nothing opens or minimizes on Windows.
4. **Test Desktop Mode Meta Routing:** Press `Ctrl+Alt+Shift+M` back to **Desktop Mode**:
   * In **Fullscreen** (and in **Windowed** while active): tap Meta → Windows Start menu opens; press `Meta+E` → Windows File Explorer opens.
   * In **Windowed**, press `Ctrl+Alt+Shift+Z` (HUD shows **Pointer Released**) → tap Meta → Googlebook OS app launcher opens.

---

## 5. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Pressing Meta still opens Googlebook OS launcher in Desktop/Gaming Mode | **Artemis Desktop Keyboard** Accessibility Service is off | Open *Settings → Input* → verify **System Key Capture (Meta Key)** says **Enabled**; if not, tap **Enable in Accessibility Settings**. |
| Android greys out the Accessibility toggle ("Restricted setting") | Sideloaded APK restriction on Android 13–17 | Open Android *Settings → Apps → Artemis Desktop → ⋮ (top-right) → Allow restricted settings*, then re-enable the Accessibility Service. |
| Trackpad scrolling goes the wrong way | Natural scrolling preference inverted | Open *Settings → Input* and toggle **Natural Trackpad Scrolling**. |
| Mouse feels too fast or too slow in Gaming Mode | Sensitivity slider needs tuning | Adjust **Trackpad & Mouse Sensitivity** (`0.15x–2.50x`) in *Settings → Input*. |
| Cursor is stuck inside a game and won't reach Googlebook OS | Pointer is captured | Press **`Ctrl + Alt + Shift + Z`** to release pointer capture back to Googlebook OS. |
| Seeing two cursors in Desktop Mode | Local cursor hiding disabled | Open *Settings → Input* and enable **Hide Local Cursor in Desktop Mode**. |
