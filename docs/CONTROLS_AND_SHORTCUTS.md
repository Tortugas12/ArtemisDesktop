# Controls, Shortcuts & Remote Desktop Guide

## 1. Dual Input Modes (Desktop Mode vs. Gaming Mode)

Artemis Desktop automatically picks the right input mode for what you launch—and lets you switch anytime mid-session with **`Ctrl + Alt + Shift + M`** or the top **Command Island** bar.

| Feature | Desktop Mode (`DESKTOP_ABSOLUTE`) | Gaming Mode (`GAMING_CAPTURED`) |
| :--- | :--- | :--- |
| **Default For** | `Virtual Desktop`, `Desktop` | Playnite, Steam Big Picture, PC games |
| **Pointer Capture** | Off (cursor moves freely out of windowed streams) | On (`requestPointerCapture()` for 3D/FPS mouselook) |
| **Cursor Rendering** | Local OS cursor hidden over stream surface (zero double-cursor lag) | Host game cursor / raw relative movement |
| **Laptop Trackpad** | Native Googlebook OS two-finger scroll, right-click, drag & palm rejection | Relative delta tracking (`AXIS_RELATIVE_X`/`Y`) + two-finger scroll |
| **External Mouse** | Absolute pointer + scroll wheel + Back/Forward side buttons (X1/X2) | Raw relative movement + Back/Forward side buttons (X1/X2) |
| **System Keys** | `Alt+Tab` / `Meta` stay on Googlebook OS | `Alt+Tab` / `Meta` / `Esc` forwarded to host PC |
| **Gamepad** | Fully active (always routed directly to host) | Fully active (always routed directly to host) |

## 2. Automatic Device Detection & Adaptive UI

* **Mouse / Trackpad / Keyboard:** Hovering any library card reveals quick-launch buttons (`Launch`, `Desktop`, `Windowed`, `⋯`), and right-clicking opens the full context menu.
* **Gamepad (USB / Bluetooth / 2.4G):** Connect or press any button on a controller at any time—the library switches focus to a luminous amber ring and fades in the bottom **Gamepad Glyph Bar** (`A Launch • X Mode • Y Options • LB/RB Host • Start Settings`). Moving your mouse or trackpad automatically hides the gamepad bar.
* **Hot-Plugging:** Controllers, external mice, and keyboards can be plugged in or connected mid-stream without restarting your session.

## 3. Moonlight-PC Keyboard Shortcuts

| Shortcut | Action |
| :--- | :--- |
| `Ctrl + Alt + Shift + Q` | Disconnect / Quit active stream cleanly |
| `Ctrl + Alt + Shift + Z` | Release or re-grab mouse & keyboard capture |
| `Ctrl + Alt + Shift + M` | Toggle **Desktop Mode ↔ Gaming Mode** |
| `Ctrl + Alt + Shift + F` | Toggle **Fullscreen ↔ Windowed** |
| `Ctrl + Alt + Shift + S` | Toggle compact Snapdragon X Elite performance stats HUD |
| `Ctrl + Alt + Shift + X` | Open **Command Island** (`Ctrl+Alt+Del`, Win key, Vibepollo/Apollo Server Commands) |

## 4. In-Session Command Island & Remote Desktop Tips

* **Hover to Exit / Control:** In fullscreen, move your pointer to the **top-center edge** of the screen (default `350ms`) or press `Start + Select` on a gamepad to slide down the floating **Command Island** bar.
* **Two-Way Clipboard Sync:** When enabled in *Settings → Remote Desktop & Clipboard*, copying text on your Googlebook automatically syncs to your Windows host when the stream window gains focus (and vice versa) with echo-loop protection.
* **Window Resizing:** Drag-resizing a windowed stream never disconnects you. After `400ms`, a non-blocking banner offers a one-click **"Fit Virtual Display to Window"** reconnect if you want Windows to match the new window size.
