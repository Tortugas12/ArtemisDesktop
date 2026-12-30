# 3. Trackpad, Input Modes & Meta Key Setup

This guide covers setting up Googlebook OS's Accessibility Service for deterministic **Meta (Windows/Launcher) key routing**, configuring **Desktop Mode** vs. **Gaming Mode** pointer capture, using **Click-to-Recapture**, verifying **two-finger trackpad scrolling**, and troubleshooting external mice and gamepads.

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
   * **Pass check:** The **System Key Capture (Meta Key)** badge in *Settings → Input* (and in *Diagnostics*) automatically flips to **Active** (green). If it shows **Enabled (Re-toggle if needed)**, toggle **Artemis Desktop Keyboard** off and back on once in Accessibility Settings so Android binds the service cleanly.

---

## 2. Exact Meta Key Routing Matrix (`MetaKeyPolicy`)

Once **Artemis Desktop Keyboard** is active, the Meta key (and every Meta+key combo like `Win+D`, `Win+E`, `Win+V`, `Win+Shift+S`) follows these exact rules:

| Stream State | Solo Meta Key | Meta + Key (e.g., `Win+D`) | Destination |
| :--- | :--- | :--- | :--- |
| **Gaming Mode** (Windowed or Fullscreen, focused) | Locked out (swallowed) | Locked out (swallowed) | **Neither** Googlebook OS nor Host |
| **Desktop Mode — Fullscreen** | Sent as `VK_LWIN` / `VK_RWIN` | Sent with `MODIFIER_META` | **Host PC** (never Googlebook OS) |
| **Desktop Mode — Pointer Captured** | Sent as `VK_LWIN` / `VK_RWIN` | Sent with `MODIFIER_META` | **Host PC** (never Googlebook OS) |
| **Desktop Mode — Windowed (Pointer Released via `Ctrl+Alt+Shift+Z`)** | Passed through | Passed through | **Googlebook OS** |
| **Stream Unfocused** or **Command Island Open** | Passed through | Passed through | **Googlebook OS** |

---

## 3. Desktop Mode vs. Gaming Mode & Trackpad Pipeline

Switch modes anytime with **`Ctrl + Alt + Shift + M`** or from the **Command Island** (`Ctrl+Alt+Shift+X`).

### Desktop Mode (`DESKTOP_ABSOLUTE`)
* **Default for:** `Virtual Desktop`, `Desktop`, `Windows Desktop`, `Explorer`, `mstsc`.
* **Pointer Capture (Fullscreen & Windowed):** Captures the pointer natively via Android 17 `requestPointerCapture()` (`POINTER_CAPTURE_MODE_RELATIVE`) so the cursor stays locked inside your Windows desktop—preventing accidental Googlebook OS top-bar drop-downs in fullscreen and edge escapes in windowed mode.
* **Two-Finger Trackpad Scroll:** Captured `ACTION_SCROLL` wheel/trackpad events are isolated from cursor movement and routed through `HighResScrollAccumulator` for smooth, zero-drift scrolling, while pre-Android 17 uncaptured fallbacks continue using `DesktopScrollTracker`. **Settings → Input → Natural Trackpad Scrolling** sets the trackpad's direction. Mouse wheels keep theirs.
* **True Pointer Release & Click-to-Recapture:** Press **`Ctrl + Alt + Shift + Z`** to release pointer capture, restore the local Googlebook arrow cursor, and return Meta to Googlebook OS (in windowed mode). Click anywhere inside the stream window to lock the pointer back in immediately (configurable via **Settings → Input → Click Stream to Re-Capture Pointer**), or press `Ctrl+Alt+Shift+Z` again.

### Gaming Mode (`GAMING_CAPTURED`)
* **Default for:** Games, Playnite, Steam Big Picture.
* **Pointer:** Calls `requestPointerCapture()` for infinite 3D/FPS mouselook. Relative deltas are normalized by `1 / displayDensity` before applying **Trackpad & Mouse Sensitivity** (`0.15x–2.50x` in *Settings → Input*).
* **Two-Finger Scroll & Buttons:** Full two-finger scrolling via `HighResScrollAccumulator` / `TouchpadCaptureTracker`, plus external mouse scroll wheel and Back/Forward side buttons (`X1`/`X2`).

### Gamepad Support
* USB, Bluetooth, and 2.4 GHz controllers are hot-plugged automatically and routed directly to the host in both modes.
* Press **`Start + Select`** simultaneously on any controller to toggle the **Command Island**. While it is open, the controller moves around in it (D-pad or stick, **A** to choose, **B** to close) and the PC receives none of those presses.
* In the library, the D-pad or stick moves between apps, **A** launches, **X** switches Desktop/Gaming mode, **LB/RB** switches PC, and **Start** opens Settings.

---

## 4. Step-by-Step Verification Tests

1. **Test Fullscreen Top-Edge Lock:** Launch `Virtual Desktop` in **Fullscreen Desktop Mode** → sweep your mouse/trackpad aggressively to the top edge and top-right corner.
   * **Expected:** Googlebook OS's top bar never drops down; clicking Windows `X` closes the remote window instead of Artemis Desktop.
2. **Test Windowed Release & Click-to-Recapture:** Switch to **Windowed** (`Ctrl+Alt+Shift+F`) → press **`Ctrl+Alt+Shift+Z`** (HUD shows **Pointer Released**) → move freely to Chrome and tap Meta (Googlebook launcher opens) → click back inside the stream window (HUD shows **Pointer Captured**).
   * **Expected:** Pointer locks back inside Windows immediately (unless *Click Stream to Re-Capture Pointer* is turned Off in *Settings → Input*).
3. **Test Captured 2-Finger Scroll:** With pointer captured in Desktop Mode, open a long webpage in a browser on your host → swipe two fingers up/down and left/right on the Googlebook trackpad.
   * **Expected:** Smooth continuous scrolling with zero cursor drift; toggling *Natural Trackpad Scrolling* reverses direction.
4. **Test Gaming Mode Meta Lockout:** Press `Ctrl+Alt+Shift+M` (HUD shows **Gaming Mode**) → tap the Meta key and press `Meta+D`.
   * **Expected:** Nothing opens on Googlebook OS and nothing opens or minimizes on Windows.

---

## 5. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| Pressing Meta still opens Googlebook OS launcher in Desktop/Gaming Mode | **Artemis Desktop Keyboard** Accessibility Service is off or not bound | Open *Settings → Input* → verify **System Key Capture (Meta Key)** says **Active** (green); if it says *Enabled (Re-toggle if needed)*, toggle the service off and back on in Accessibility Settings. |
| Android greys out the Accessibility toggle ("Restricted setting") | Sideloaded APK restriction on Android 13–17 | Open Android *Settings → Apps → Artemis Desktop → ⋮ (top-right) → Allow restricted settings*, then re-enable the Accessibility Service. |
| Trackpad scrolling goes the wrong way | Natural scrolling preference inverted | Open *Settings → Input* and toggle **Natural Trackpad Scrolling**. |
| Mouse feels too fast or too slow | Sensitivity slider needs tuning | Adjust **Trackpad & Mouse Sensitivity** (`0.15x–2.50x`) in *Settings → Input*. |
| Cursor is stuck inside the stream and won't reach Googlebook OS | Pointer is captured | Press **`Ctrl + Alt + Shift + Z`** to release pointer capture back to Googlebook OS. |
| Clicking back into a released window immediately re-captures when you don't want it to | Click-to-Recapture is enabled by default | Toggle **Click Stream to Re-Capture Pointer** Off in *Settings → Input*. |
