# Controls, Shortcuts & Remote Desktop Guide

## 1. Separate Stream Windows & Active Sessions

* **Independent Stream Window:** Launching any app opens the stream in its own desktop window so you can resize, snap, or close it with **X** without closing Artemis Desktop.
* **Closing vs. Quitting:** Clicking **X** on the stream window disconnects your client stream while leaving the app running on your host PC. In the main library, the running app displays a live glowing **Running** chip—click **Resume** to jump right back in or **Quit Active Session** to close the app on the host (with instant status feedback and error reporting if Vibepollo denies cancel).

## 2. Studio Split-View, Sidebar & Launch Inspector

* **Left Sidebar:** Switch between hosts, add a host manually, or open **Library**, **Settings**, **Diagnostics** (live display/codec/hardware readout), and **Logs** (in-app `LimeLog` viewer with Copy & Clear).
* **3-Column Artwork Grid & Launch Inspector:** Click any app card to inspect it on the right-side **Launch Inspector** (or double-click a card to launch immediately). Choose **Input Mode** (`Desktop` or `Gaming`), **Window** (`New Window` or `Fullscreen`), and **Virtual Display** (`On` or `Off`), optionally check **Save as default for this app**, and click the primary **Launch / Resume** button.

## 3. Dual Input Modes & Constant 1:1 Mouse Speed

Switch input modes anytime mid-session with **`Ctrl + Alt + Shift + M`** or the top **Command Island** bar.

| Feature | Desktop Mode (`DESKTOP_ABSOLUTE`) | Gaming Mode (`GAMING_CAPTURED`) |
| :--- | :--- | :--- |
| **Default For** | `Virtual Desktop`, `Desktop` | Playnite, Steam Big Picture, PC games |
| **Pointer Capture** | Off by default (`Ctrl+Alt+Shift+Z` releases/resumes local cursor) | On (`requestPointerCapture()` for 3D/FPS mouselook; `Ctrl+Alt+Shift+Z` releases to OS) |
| **Mouse Scaling** | 1:1 with Virtual Display resolution (auto-adjusts on window resize) | Density-normalized relative deltas (`0.15x–3.0x` sensitivity) |
| **Laptop Trackpad** | Native Googlebook OS two-finger scroll, right-click & palm rejection | Relative delta tracking (`AXIS_RELATIVE_X`/`Y`) + two-finger scroll |
| **External Mouse** | Absolute pointer + scroll wheel + Back/Forward side buttons (X1/X2) | Raw relative movement + Back/Forward side buttons (X1/X2) |
| **System Keys** | `Alt+Tab` / `Meta` stay on Googlebook OS | `Alt+Tab` / `Meta` / `Esc` forwarded to host PC |
| **Gamepad** | Fully active (always routed directly to host) | Fully active (always routed directly to host) |

## 4. Moonlight-PC Keyboard Shortcuts

Every shortcut automatically releases held modifier keys to the host and shows a brief bottom HUD confirmation pill.

| Shortcut | Action |
| :--- | :--- |
| `Ctrl + Alt + Shift + Q` | Disconnect active stream cleanly (leaves host app running) |
| `Ctrl + Alt + Shift + Z` | Release pointer cleanly to Googlebook OS / resume capture (Desktop & Gaming modes) |
| `Ctrl + Alt + Shift + M` | Toggle **Desktop Mode ↔ Gaming Mode** |
| `Ctrl + Alt + Shift + F` | Toggle **Fullscreen ↔ Windowed** (OS-synced Android Desktop Windowing API) |
| `Ctrl + Alt + Shift + S` | Toggle compact Snapdragon X Elite performance stats HUD |
| `Ctrl + Alt + Shift + X` | Open **Command Island** (`Ctrl+Alt+Del`, Win key, Vibepollo/Apollo Server Commands) |

## 5. Window Resizing & Two-Way Clipboard Sync

* **Auto-Adjust Resolution on Resize:** When enabled in *Settings → Display* (on by default), exiting fullscreen to windowed mode or drag-resizing a stream window waits `550ms` after layout settles and performs a ~1-second reconnect so Vibepollo's Virtual Display matches the new window dimensions 1:1. Turn it off if you prefer a manual one-click resize prompt instead.
* **Two-Way Clipboard Sync:** Automatically syncs copied text between Googlebook OS and Windows on window focus with SHA-256 echo-loop protection.
