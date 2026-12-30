# Quick Controls & Shortcuts Reference

For full setup, testing, and troubleshooting steps, see **[Trackpad, Input Modes & Meta Key Setup](integrations/meta-key-and-input-modes.md)** and **[Windowing, Auto-Resize & Virtual Display](integrations/windowing-and-virtual-display.md)**.

## Desktop Mode vs. Gaming Mode

| Feature | Desktop Mode (`DESKTOP_ABSOLUTE`) | Gaming Mode (`GAMING_CAPTURED`) |
| :--- | :--- | :--- |
| **Default For** | `Virtual Desktop`, `Desktop` | Playnite, Steam Big Picture, PC games |
| **Pointer Capture** | On in Fullscreen & Windowed (`Ctrl+Alt+Shift+Z` releases to OS; click stream to re-capture) | On (`requestPointerCapture()` for 3D/FPS mouselook; `Ctrl+Alt+Shift+Z` releases to OS) |
| **Mouse Scaling** | Captured relative motion + `HighResScrollAccumulator` (falls back to 1:1 absolute when uncaptured) | Density-normalized relative deltas (`0.15x–2.50x` sensitivity) |
| **Laptop Trackpad** | Native Android 17 captured relative movement + isolated two-finger scroll (honors Natural Scroll) | Relative delta tracking (`AXIS_RELATIVE_X`/`Y`) + isolated two-finger scroll |
| **External Mouse** | Captured relative pointer + high-res scroll wheel + Back/Forward side buttons (X1/X2) | Raw relative movement + high-res scroll wheel + Back/Forward side buttons (X1/X2) |
| **Meta / Win Key** | **Fullscreen or Pointer Captured:** sent to host (`Win`, `Win+D`, `Win+E`, `Win+Shift+S`). **Windowed + Pointer Released:** opens Googlebook OS launcher. | **Completely locked out** (both solo Meta and Meta+key combos are swallowed—neither Googlebook OS nor host menu opens). |
| **Gamepad** | Fully active (routed to host, except while the Command Island is open) | Fully active (routed to host, except while the Command Island is open) |

## Keyboard & Gamepad Shortcuts

Every keyboard chord automatically flushes held modifier keys (Ctrl, Alt, Shift, Win) to the host and shows a brief bottom HUD confirmation pill.

| Shortcut | Action |
| :--- | :--- |
| `Ctrl + Alt + Shift + M` | Toggle **Desktop Mode ↔ Gaming Mode** |
| `Ctrl + Alt + Shift + F` | Toggle **Fullscreen ↔ Windowed** (OS-synced Android Desktop Windowing API) |
| `Ctrl + Alt + Shift + Z` | Release pointer cleanly to Googlebook OS / resume capture (Desktop & Gaming modes) |
| `Ctrl + Alt + Shift + X` | Toggle **Command Island** (`Ctrl+Alt+Del`, Win key, Clipboard sync, Vibepollo Server Commands) — *shortcut-only, never auto-shows on hover* |
| `Ctrl + Alt + Shift + S` | Toggle compact Snapdragon X Elite performance stats HUD |
| `Ctrl + Alt + Shift + Q` | Disconnect active stream cleanly (leaves host app running) |
| `Start + Select` *(Gamepad)* | Toggle **Command Island**. Inside it: D-pad or stick to move, `A` to choose, `B` to close |
