# Artemis Desktop

**Your Windows PC, right inside a window on your Googlebook—fast enough for 120 Hz gaming, natural enough to forget it's streaming.**

Most remote streaming apps on Android feel like phone apps stretched onto a laptop screen. You fight mobile menus, wrestle with double cursors, accidentally trigger OS bars at the top of your screen, or watch your desktop stretch awkwardly every time you resize a window.

**Artemis Desktop** is built to feel like a native desktop app from the moment you open it. Forked from the rock-solid streaming engine of [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android) and tuned for the **HP Googlebook 14 (Googlebook OS / Android 17, Snapdragon X Elite)** paired with **Vibepollo** or **Apollo**, it strips away the mobile clutter and gives you a quiet, glass-styled desktop studio that gets out of your way.

---

## What It Feels Like to Use

* **Every stream gets its own window.** Launch your Windows desktop or a game and it opens in its own independent window. You can resize it, snap it to half your screen, or close it with **X** without closing the Artemis Desktop library.
* **Resizing actually resizes Windows.** Drag the stream window to a new size or pop out of fullscreen, pause for half a second, and Artemis Desktop quietly reconnects Vibepollo's Virtual Display to match your window pixel-for-pixel—no tiny blurry text or black bars.
* **Desktop work feels like a real laptop.** Your cursor stays cleanly captured inside the stream window (so sweeping to the top edge in fullscreen never drops down the Googlebook OS bar), two-finger trackpad scrolling stays smooth with zero cursor drift, and copying text on your Googlebook lets you paste it straight into Windows (and back again).
* **Gaming mode stays locked in.** Switch to Gaming Mode and your mouse locks in for 3D camera control, your trackpad and mouse speed stay consistent at any display scale, and the Meta/Search key is completely locked out so a stray thumb never kicks you out of a match.
* **Built for mouse, keyboard, *and* controller.** Browse your library with a trackpad (including hover quick-actions and right-click menus) or pick up a controller and watch the bottom glyph bar appear automatically.

---

## Handy Tips & Everyday Controls

A few small habits make Artemis Desktop feel effortless right out of the box:

* **Closing a window doesn't quit your game.** Clicking **X** on the stream window (or pressing `Ctrl+Alt+Shift+Q`) only disconnects your screen—your app keeps running safely on your PC. Back in the library, you'll see a glowing **Running** badge where you can click **Resume** to jump straight back in, or **Quit Active Session** to actually close it on the host.
* **Release and re-capture your cursor on demand.** Press `Ctrl+Alt+Shift+Z` anytime to pop your cursor back to Googlebook OS. When you're ready to jump back into Windows, just click anywhere inside the stream window (or press `Ctrl+Alt+Shift+Z` again). You can turn click-to-recapture off anytime under **Settings → Input**.
* **Summon the Command Island only when you ask for it.** The floating **Command Island** stays completely out of your way—never popping down when you reach for browser tabs or window buttons. Press `Ctrl+Alt+Shift+X` (or `Start + Select` on a controller) whenever you want one-click Mode switching, Fullscreen, `Ctrl+Alt+Del`, `Win Key`, Clipboard sync, or Vibepollo Server Commands, then press the shortcut again or click **Close**.
* **Save your favorite launch setup per app.** Click any app card to open the **Launch Inspector** on the right, pick Desktop or Gaming mode, New Window or Fullscreen, and Virtual Display On/Off, then tick **Save as default for this app**. Next time, just double-click the card.
* **One-time 10-second setup for the Meta key.** To stop Googlebook OS from hijacking your Meta/Launcher key, open **Settings → Input** and tap **Enable in Accessibility Settings** to turn on **Artemis Desktop Keyboard** (the badge will switch to **Active**). After that:
  * **Gaming Mode:** Meta (and combos like `Win+D`) are completely locked out—neither Googlebook OS nor Windows will pop a menu.
  * **Desktop Mode (Fullscreen or Pointer Captured):** Meta goes straight to Windows (Start menu, `Win+E`, `Win+Shift+S`, etc.).
  * **Desktop Mode (Windowed after pressing `Ctrl+Alt+Shift+Z`):** Meta opens your Googlebook OS launcher as usual.

### Essential Keyboard Shortcuts

Every shortcut automatically releases any held modifier keys on your PC so nothing ever gets stuck.

| Shortcut | What It Does |
| :--- | :--- |
| **`Ctrl + Alt + Shift + M`** | Switch between **Desktop Mode** and **Gaming Mode** |
| **`Ctrl + Alt + Shift + F`** | Toggle **Fullscreen** ↔ **Windowed** |
| **`Ctrl + Alt + Shift + Z`** | Release your cursor back to Googlebook OS (click stream or press again to re-capture) |
| **`Ctrl + Alt + Shift + X`** | Toggle the floating **Command Island** *(shortcut-only)* |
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
| **[4. Windowing, Auto-Resize & Virtual Display](docs/integrations/windowing-and-virtual-display.md)** | Separate stream windows, native Fullscreen toggling, 550ms auto-resize reconnects, per-app defaults, and Snapdragon X Elite AV1/HEVC/HDR10 tuning. |
| **[5. Two-Way Clipboard, Command Island & Logs](docs/integrations/clipboard-and-command-island.md)** | Automatic SHA-256 loop-safe clipboard sync, shortcut-only Command Island, Server Commands, and using Diagnostics & Logs to troubleshoot issues. |
| **[6. OdinDeck & Deep-Link Integration](docs/integrations/odindeck-deep-links.md)** | Frozen `artemisdesktop://launch?...` URI specification, query parameters, copy-paste ADB test commands, and returning focus to your launcher. |
| **[Quick Controls & Shortcuts Reference](docs/CONTROLS_AND_SHORTCUTS.md)** | Compact single-page cheat sheet for all modes, gestures, and keyboard chords. |
| **[Architecture & Engineering Contract](ARCHITECTURE.md)** | Layer boundaries, zero-JNI upstream fork strategy, and technical invariants for contributors. |

---

## License

Artemis Desktop is open-source software licensed under the **GNU General Public License v3.0 (GPLv3)**, inheriting the license of upstream [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) and [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android). See [`LICENSE.txt`](LICENSE.txt) for the full text.
