# Artemis Desktop

**Your Windows PC, right inside a window on your Googlebook—fast enough for 120 Hz gaming, natural enough to forget it's streaming.**

Most remote streaming apps on Android feel like phone apps stretched onto a laptop screen. You fight mobile menus, squint at microscopic Windows text on high-DPI panels, wrestle with double cursors, or watch your desktop stretch awkwardly every time you resize a window.

**Artemis Desktop** is built to feel like a native desktop app from the moment you open it. Forked from the rock-solid streaming engine of [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android) and tuned for the **HP Googlebook 14 (Googlebook OS / Android 17, Snapdragon X Elite)** paired with **Vibepollo** or **Apollo**, it strips away the mobile clutter and gives you a quiet, glass-styled desktop studio that gets out of your way.

---

## What It Feels Like to Use

* **Every stream gets its own window.** Launch your Windows desktop or a game and it opens in its own independent window. You can resize it, snap it to half your screen, or close it with **X** without closing the Artemis Desktop library.
* **Razor-sharp scaling for both Fullscreen and Windowed mode.** Configure **Fullscreen Desktop Scaling** and **Windowed Desktop Scaling** independently: pick **Vibepollo Native DPI (`1:1`)** for native Windows vector scaling at full panel resolution, or **Integer Scaling (`1x`, `2x`, `3x`)** for exact pixel-grid division with zero fractional blur—plus Aspect Ratio presets (**Fit to Window, 16:9, 16:10, 4:3, 21:9, 32:9**).
* **Resizing actually resizes Windows.** Drag the stream window to a new size or toggle Fullscreen ↔ Windowed (`Ctrl+Alt+Shift+F`), and Artemis Desktop reconnects Vibepollo's Virtual Display using the matching scaling profile and aspect ratio.
* **Desktop work feels like a real laptop.** Your cursor stays cleanly captured inside the stream window (so sweeping to the top edge in fullscreen never drops down the Googlebook OS bar), two-finger trackpad scrolling stays smooth with zero cursor drift, and copying text on your Googlebook lets you paste it straight into Windows (and back again).
* **Gaming mode stays locked in at full preset resolution.** Switch to Gaming Mode and Desktop scaling automatically steps aside (`1:1` preset resolution) while your mouse locks in for 3D camera control and the Meta/Search key is locked out so a stray thumb never kicks you out of a match.
* **Built for mouse, keyboard, *and* controller.** Browse your library with a trackpad (including hover quick-actions and right-click menus) or pick up a controller and watch the bottom glyph bar appear automatically.

---

## Handy Tips & Everyday Controls

A few small habits make Artemis Desktop feel effortless right out of the box:

* **Mix and match Fullscreen vs. Windowed scaling.** Use **Vibepollo Native DPI (`1:1`)** in Fullscreen for razor-sharp native Windows text, and **Integer Scaling (`2x`)** in Windowed mode so smaller windows stay crisp and readable. Press **`Ctrl + Alt + Shift + X`** anytime to switch the active window's scaling (`Vibepollo DPI`, `1x`, `2x`, `3x`) or Aspect Ratio mid-session.
* **Closing a window doesn't quit your game.** Clicking **X** on the stream window (or pressing `Ctrl+Alt+Shift+Q`) only disconnects your screen—your app keeps running safely on your PC. Back in the library, you'll see a glowing **Running** badge where you can click **Resume** to jump straight back in, or **Quit Active Session** to actually close it on the host.
* **Minimising pauses the stream.** When you minimise the window or go Home, Artemis Desktop disconnects so it doesn't use data and battery in the background. Bring the window back and it reconnects by itself, the way you left it. Your apps on the PC keep running.
* **Release and re-capture your cursor on demand.** Press `Ctrl+Alt+Shift+Z` anytime to pop your cursor back to Googlebook OS. When you're ready to jump back into Windows, just click anywhere inside the stream window (or press `Ctrl+Alt+Shift+Z` again). You can turn click-to-recapture off anytime under **Settings → Input**.
* **Summon the Command Island only when you ask for it.** The floating **Command Island** stays completely out of your way—never popping down when you reach for browser tabs or window buttons. Press `Ctrl+Alt+Shift+X` (or `Start + Select` on a controller) whenever you want one-click Mode switching, Fullscreen, Desktop Scaling, Aspect Ratio, `Ctrl+Alt+Del`, `Win Key`, Clipboard sync, or Vibepollo Server Commands, then press the shortcut again or click **Close**.
* **Save your favorite launch setup per app.** Click any app card to open the **Launch Inspector** on the right, pick Desktop or Gaming mode, New Window or Fullscreen, and Virtual Display On/Off, then tick **Save as default for this app**. Next time, just double-click the card. When you resize a window with auto-adjust off, you can also **Save for Next Launch**, which keeps that size without reconnecting.
* **One-time 10-second setup for the Meta key.** To stop Googlebook OS from hijacking your Meta/Launcher key, open **Settings → Input** and tap **Enable in Accessibility Settings** to turn on **Artemis Desktop Keyboard** (the badge will switch to **Active**). After that:
  * **Gaming Mode:** Meta (and combos like `Win+D`) are completely locked out—neither Googlebook OS nor Windows will pop a menu.
  * **Desktop Mode (Fullscreen or Pointer Captured):** Meta goes straight to Windows (Start menu, `Win+E`, `Win+Shift+S`, etc.).
  * **Desktop Mode (Windowed after pressing `Ctrl+Alt+Shift+Z`):** Meta opens your Googlebook OS launcher as usual.

### Essential Keyboard Shortcuts

Every shortcut automatically releases any held modifier keys on your PC so nothing ever gets stuck.

| Shortcut | What It Does |
| :--- | :--- |
| **`Ctrl + Alt + Shift + M`** | Switch between **Desktop Mode** and **Gaming Mode** *(auto-switches between scaled Desktop and `1:1` Gaming)* |
| **`Ctrl + Alt + Shift + F`** | Toggle **Fullscreen** ↔ **Windowed** *(auto-switches between Fullscreen and Windowed scaling profiles)* |
| **`Ctrl + Alt + Shift + Z`** | Release your cursor back to Googlebook OS (click stream or press again to re-capture) |
| **`Ctrl + Alt + Shift + X`** | Toggle the floating **Command Island** *(FS/Win Scaling, Aspect Ratio, Server Commands)* |
| **`Ctrl + Alt + Shift + S`** | Toggle the compact live **Performance Stats HUD** |
| **`Ctrl + Alt + Shift + Q`** | Disconnect the stream cleanly (leaves the app running on your PC) |
| **`Start + Select`** *(Gamepad)* | Toggle the **Command Island** from a controller |

---

## Step-by-Step Setup & Integration Guides

Every feature has its own dedicated, step-by-step setup, testing, and troubleshooting guide under `docs/`:

| Guide | What's Inside |
| :--- | :--- |
| **[1. Installing, Building & Rebranding](docs/integrations/setup-and-building.md)** | Installing the APK on your Googlebook, cloning and testing locally on Windows or Linux, automated GitHub Actions builds, and rebranding via `gradle.properties`. |
| **[2. Pairing & Configuring Vibepollo / Apollo](docs/integrations/vibepollo-host.md)** | First-time PIN/OTP pairing, exact host permissions checklist, Wake-on-LAN (WoL), and verified session Resume/Quit. |
| **[3. Trackpad, Input Modes & Meta Key Setup](docs/integrations/meta-key-and-input-modes.md)** | Enabling the **Artemis Desktop Keyboard** Accessibility Service, Desktop vs. Gaming Mode pointer capture, Click-to-Recapture, 2-finger scroll, external mice, and gamepads. |
| **[4. Windowing, Desktop Scaling, Aspect Ratio & Virtual Display](docs/integrations/windowing-and-virtual-display.md)** | Separate stream windows, independent Fullscreen & Windowed scaling (Integer `1x`/`2x`/`3x` vs. Vibepollo Native DPI `1:1`), Aspect Ratio presets (`Fit to Window` through `32:9`), and Snapdragon X Elite video tuning. |
| **[5. Two-Way Clipboard, Command Island & Logs](docs/integrations/clipboard-and-command-island.md)** | Automatic SHA-256 loop-safe clipboard sync, shortcut-only Command Island (live FS/Win Scaling & Aspect Ratio controls), Server Commands, and Diagnostics & Logs. |
| **[6. OdinDeck & Deep-Link Integration](docs/integrations/odindeck-deep-links.md)** | Frozen `artemisdesktop://launch?...` URI specification, query parameters, copy-paste ADB test commands, and returning focus to your launcher. |
| **[Quick Controls & Shortcuts Reference](docs/CONTROLS_AND_SHORTCUTS.md)** | Compact single-page cheat sheet for all modes, gestures, and keyboard chords. |
| **[Architecture & Engineering Contract](ARCHITECTURE.md)** | Layer boundaries, zero-JNI upstream fork strategy, and technical invariants for contributors. |

---

## License

Artemis Desktop is open-source software licensed under the **GNU General Public License v3.0 (GPLv3)**, inheriting the license of upstream [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) and [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android). See [`LICENSE.txt`](LICENSE.txt) for the full text.
