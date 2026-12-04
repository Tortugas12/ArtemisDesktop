# Quick Controls & Shortcuts Reference

For full setup, testing, and troubleshooting steps, see **[Trackpad, Input Modes & Meta Key Setup](integrations/meta-key-and-input-modes.md)** and **[Windowing, Auto-Resize & Virtual Display](integrations/windowing-and-virtual-display.md)**.

## Desktop Mode vs. Gaming Mode

| Feature | Desktop Mode (`DESKTOP_ABSOLUTE`) | Gaming Mode (`GAMING_CAPTURED`) |
| :--- | :--- | :--- |
| **Default For** | `Virtual Desktop`, `Desktop` | Playnite, Steam Big Picture, PC games |
| **Pointer Capture** | Off by default (`Ctrl+Alt+Shift+Z` releases/resumes local cursor) | On (`requestPointerCapture()` for 3D/FPS mouselook; `Ctrl+Alt+Shift+Z` releases to OS) |
| **Mouse Scaling** | 1:1 with Virtual Display resolution (auto-adjusts on window resize) | Density-normalized relative deltas (`0.15x–2.50x` sensitivity) |
| **Laptop Trackpad** | Unbuffered 120 Hz real-time drag + native Android 14–17 two-finger scroll (honors Natural Scroll) | Relative delta tracking (`AXIS_RELATIVE_X`/`Y`) + two-finger scroll |
| **External Mouse** | Absolute pointer + scroll wheel + Back/Forward side buttons (X1/X2) | Raw relative movement + Back/Forward side buttons (X1/X2) |
| **Meta / Win Key** | **Fullscreen, captured, or Windowed (active):** sent to host (`Win`, `Win+D`, `Win+E`, `Win+Shift+S`). **Windowed + Pointer Released:** opens Googlebook OS launcher. | **Completely locked out** (both solo Meta and Meta+key combos are swallowed—neither Googlebook OS nor host menu opens). |
| **Gamepad** | Fully active (always routed directly to host) | Fully active (always routed directly to host) |

## Keyboard & Gamepad Shortcuts

Every keyboard chord automatically flushes held modifier keys (Ctrl, Alt, Shift, Win) to the host and shows a brief bottom HUD confirmation pill.

| Shortcut | Action |
| :--- | :--- |
| `Ctrl + Alt + Shift + M` | Toggle **Desktop Mode ↔ Gaming Mode** |
| `Ctrl + Alt + Shift + F` | Toggle **Fullscreen ↔ Windowed** (OS-synced Android Desktop Windowing API) |
| `Ctrl + Alt + Shift + Z` | Release pointer cleanly to Googlebook OS / resume capture (Desktop & Gaming modes) |
| `Ctrl + Alt + Shift + X` | Open **Command Island** (`Ctrl+Alt+Del`, Win key, Clipboard sync, Vibepollo Server Commands) |
| `Ctrl + Alt + Shift + S` | Toggle compact Snapdragon X Elite performance stats HUD |
| `Ctrl + Alt + Shift + Q` | Disconnect active stream cleanly (leaves host app running) |
| `Start + Select` *(Gamepad)* | Open **Command Island** |
