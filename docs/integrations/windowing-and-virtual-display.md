# 4. Windowing, Desktop Scaling, Aspect Ratio & Virtual Display

This guide explains how Artemis Desktop's separate stream windows, **per-window-mode Desktop Scaling** (**Integer Scaling `1x`/`2x`/`3x`** vs. **Vibepollo Native DPI `1:1`**), **Aspect Ratio** presets (`Fit to Window`, `16:9`, `16:10`, `4:3`, `21:9`, `32:9`), automatic Virtual Display resize reconnects, and Snapdragon X Elite video settings work—plus how to test and troubleshoot them.

---

## 1. Crisp Desktop Scaling: Integer Scaling vs. Vibepollo Native DPI

Fractional client-side resolution scaling (`125%`, `150%`, `175%`) stretches 1 streamed pixel across non-integer physical pixels, softening thin text. Artemis Desktop avoids fractional blur by giving you **two crisp scaling modes—configured independently for Fullscreen and Windowed mode**:

* **Vibepollo Native DPI (`1:1`):** Streams at exact `1:1` native/preset pixels so **Vibepollo's EDID Virtual Display Scale** (or host Windows DPI / `SetDpi` Server Commands) renders razor-sharp vector text at `125%`, `150%`, `175%`, or `200%`. Ideal for **Fullscreen** work on high-DPI panels like the HP Googlebook 14 (`2880×1800`).
* **Integer Scaling (`1x`, `2x`, `3x`):** Divides your display or window resolution by an exact integer (`1x` = `100%`, `2x` = `200%`, `3x` = `300%`) so every streamed pixel maps cleanly onto `1×1`, `2×2`, or `3×3` physical pixels with zero fractional shimmer. If a window is shrunk too small for `2x` or `3x` to stay above `640×360`, Artemis Desktop steps the ratio down (`3x → 2x → 1x`) automatically instead of falling back to a blurry fractional ratio. Ideal for **Windowed Mode**!
* **Gaming Mode Always Stays `1:1`:** Switching to Gaming Mode automatically ignores Desktop scaling and streams at full preset resolution.

### Aspect Ratio Presets
Choose **Fit to Window** (zero black bars; matches your display or window shape) or lock to **16:9**, **16:10**, **4:3**, **21:9**, or **32:9**:
* With **Auto Match Display** or **Match Window Size**, locked aspect ratios are inscribed inside your display/window bounds with clean letterboxing/pillarboxing and zero stretching.
* With fixed presets (**1080p**, **1440p**, **4K**), the preset sets the vertical height tier like a real monitor:
  * **1080p:** `16:9` (`1920×1080`), `16:10` (`1728×1080`), `4:3` (`1440×1080`), `21:9` (`2560×1080`), `32:9` (`3840×1080`)
  * **1440p:** `16:9` (`2560×1440`), `16:10` (`2304×1440`), `4:3` (`1920×1440`), `21:9` (`3440×1440`), `32:9` (`5120×1440`)
  * **4K:** `16:9` (`3840×2160`), `16:10` (`3456×2160`), `4:3` (`2880×2160`), `21:9` (`5120×2160`), `32:9` (`7680×2160`)

---

## 2. Step-by-Step Setup

### Step A: Configure Fullscreen & Windowed Scaling Profiles
1. Open **Artemis Desktop → Settings → Display**.
2. Choose **Resolution Preset** (`Auto Match Display` or `Match Window Size` recommended) and **Aspect Ratio** (`Fit to Window`, `16:9`, `16:10`, `4:3`, `21:9`, or `32:9`).
3. Configure **Fullscreen Desktop Scaling**:
   * Pick **Vibepollo Native DPI (1:1)** for razor-sharp native Windows scaling, **or** **Integer Scaling** (`1x`, `2x`, `3x` — e.g., `2x` on `2880×1800` outputs exact `1440×900`).
4. Configure **Windowed Desktop Scaling** independently (for example, **Integer Scaling → `2x`** for smaller desktop windows).
5. Check the **Effective Virtual Display Output** card at the bottom of the tab to confirm exact Fullscreen Desktop, Windowed Desktop, and Gaming Mode resolutions.

### Step B: Switch Scaling or Aspect Ratio Mid-Session
1. Press **`Ctrl + Alt + Shift + X`** (or gamepad `Start + Select`) to open the **Command Island**.
2. In the expanded Quick Commands popover, use the **FS Scale** / **Win Scale** row (`Vibepollo DPI`, `1x`, `2x`, `3x`) and **Aspect** row (`Fit`, `16:9`, `16:10`, `4:3`, `21:9`, `32:9`).
3. Changes save to the active window mode (Fullscreen or Windowed) and reconnect.

### Step C: Resize a Window
* **Auto-adjust on** (*Settings → Display*): the stream reconnects at the new size once you stop dragging.
* **Auto-adjust off:** a prompt offers **Resize Now** (reconnects at the new size) or **Save for Next Launch** (changes nothing now; the next windowed launch opens at this size). A saved size is forgotten when you change the preset, aspect ratio or windowed scaling.

### Step D: Minimise and Come Back
Minimising the window, or covering it by going Home, disconnects the stream. Bring the window back and it reconnects with the same mode and size. The app on the PC keeps running the whole time. If the PC was turned off meanwhile, a message offers **Reconnect** or **Close**.

---

## 3. Testing & Verification

1. **Fullscreen vs. Windowed Profile Auto-Switch:** Set **Fullscreen Desktop Scaling** to `Vibepollo Native DPI (1:1)` and **Windowed Desktop Scaling** to `Integer Scaling (2x)`. Launch in Fullscreen (`2880×1800`), then press `Ctrl+Alt+Shift+F` to exit to Windowed → **Expected:** Stream automatically applies the Windowed `2x` integer scale (and returns to `1:1` when toggling back to Fullscreen).
2. **Gaming Mode Unscaled:** Press `Ctrl+Alt+Shift+M` to switch to Gaming Mode → **Expected:** Stats HUD (`Ctrl+Alt+Shift+S`) shows `1:1` preset resolution regardless of Desktop scaling.
3. **Small-Window Auto Step-Down:** In Windowed mode at `2x`, drag the window below `1280×720` (e.g., `1000×700`) → **Expected:** Steps cleanly down to `1x` (`1000×700`) with zero fractional blur or resize loops.

---

## 4. Troubleshooting

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| `2x` integer scale shows `1x` in a small window | Half of the window width/height would fall below `640×360` | By design—Artemis Desktop steps down (`3x → 2x → 1x`) to avoid blurry fractional ratios. Enlarge the window past `1280×720` or use **Vibepollo Native DPI**. |
| Text looks tiny in `Vibepollo Native DPI (1:1)` mode | Host virtual display DPI is still at `100%` | Set your preferred Virtual Display scale in the **Vibepollo Web UI** (per-client settings) or trigger a `SetDpi` Server Command from the Command Island. |
| Quality drops on a phone hotspot | **Reduce Quality on Metered Networks** is on, and Android marks the network as metered | Turn it off in *Settings → Video*. It is off unless you turn it on, and a message appears whenever it applies. |
| Black bars appear around the stream | A locked Aspect Ratio (`16:9`, `21:9`, `4:3`, etc.) is active | Switch **Aspect Ratio** back to **Fit to Window** in *Settings → Display* or the Command Island (`Ctrl+Alt+Shift+X`). |
