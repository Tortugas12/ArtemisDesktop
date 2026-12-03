# Artemis Desktop

**A desktop-native remote gaming and remote desktop client for Googlebook OS (Android 17), tuned for Snapdragon X Elite and built to pair with Vibepollo and Apollo.**

Artemis Desktop is a standalone fork of [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android) that keeps its battle-tested streaming engine and virtual display protocol intact while replacing the mobile interface and input pipeline with a ground-up desktop and gamepad experience.

---

## Why Artemis Desktop?

Stock Android streaming clients assume a phone touchscreen and gesture navigation. On a laptop running Googlebook OS, that leads to awkward pointer capture, broken trackpad scrolling, trapped fullscreen windows, and mobile-first menus. Artemis Desktop solves those problems natively:

* **Dual-Mode Streaming (Remote Desktop + Gaming):** Automatically launches desktop sessions in **Desktop Mode** (uncaptured native trackpad gestures, smooth window exit, zero double-cursor lag, automatic two-way clipboard sync) and games in **Gaming Mode** (captured relative mouse/trackpad input and full system-key pass-through)—switchable anytime with `Ctrl+Alt+Shift+M`.
* **Automatic Multi-Device Input Detection:** Seamlessly detects and switches between your built-in **trackpad**, **external USB/Bluetooth mouse & keyboard**, and **USB/Bluetooth/2.4G gamepads** (with live mid-session hot-plugging).
* **Original "Nocturne Glass & Ember" Interface:** A clean, atmospheric desktop + gamepad hybrid UI with a floating collapsible host rail, a quick-resume hero strip, hover quick-actions and right-click menus for mouse users, and an auto-fading gamepad glyph bar that only appears when you pick up a controller.
* **Snapdragon X Elite (`arm64-v8a`) Optimization:** Out-of-the-box defaults for 4K120 hardware decode, AV1/HEVC 10-bit HDR, Qualcomm Ultra-Low Latency (ULL) decoding, and Wi-Fi 7 bitrates.
* **Built for Vibepollo & Apollo:** Full support for automatic Virtual Displays, per-client Server Commands, OTP/PIN pairing, and two-way clipboard sync—plus an instant-exit **Command Island** hover bar and full Moonlight-PC keyboard shortcuts.
* **OdinDeck Ready:** Ships with a clean deep-link launch contract (`artemisdesktop://launch?...`) so external launchers like OdinDeck can launch straight into games and return cleanly on exit.

---

## Documentation

All technical guides, build instructions, and integration specs live in the linked docs below:

* **[Setup, Building & Host Permissions (`docs/SETUP_AND_BUILDING.md`)](docs/SETUP_AND_BUILDING.md)** — Repository setup, local Android SDK/NDK builds, CI release signing, rebranding via `gradle.properties`, and Vibepollo/Apollo client permissions.
* **[Controls, Shortcuts & Remote Desktop Guide (`docs/CONTROLS_AND_SHORTCUTS.md`)](docs/CONTROLS_AND_SHORTCUTS.md)** — Desktop Mode vs. Gaming Mode, trackpad & external mouse behavior, gamepad hot-plugging, Moonlight-PC keyboard chords, and clipboard sync.
* **[OdinDeck & Deep-Link Integration (`docs/ODINDECK_INTEGRATION.md`)](docs/ODINDECK_INTEGRATION.md)** — Frozen `artemisdesktop://launch` URI specification, query parameters, and ADB verification commands.
* **[Architecture & Engineering Contract (`ARCHITECTURE.md`)](ARCHITECTURE.md)** — Layer boundaries, zero-JNI-mutation upstream strategy, state ownership, and UI cohesion invariants.

---

## License

Artemis Desktop is licensed under the **GNU General Public License v3.0 (GPLv3)**, inheriting the license of upstream [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) and [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android). See `LICENSE.txt` for details.
