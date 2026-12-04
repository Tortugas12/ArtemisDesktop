# Artemis Desktop

**A desktop-native remote gaming and remote desktop client for Googlebook OS (Android 17), tuned for Snapdragon X Elite and built to pair with Vibepollo and Apollo.**

Artemis Desktop is a standalone fork of [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android) that preserves its battle-tested streaming engine and virtual display protocol while replacing the mobile UI and input pipeline with a ground-up desktop and gamepad experience.

## Why Artemis Desktop?

* **Separate Stream Windows:** Every stream launches in its own independent desktop window so closing a session with **X** never closes the main library window—and active host sessions stay clearly marked with a live **Running** chip for instant Resume or Quit.
* **Resizable Window + Constant 1:1 Mouse Speed:** Drag-resizing a stream window automatically adjusts Vibepollo's Virtual Display resolution after a brief debounce (~550ms) so text stays crisp and mouse speed stays 1:1, while captured relative input is normalized for display density.
* **Dual-Mode Streaming & Real Desktop Shortcuts:** Automatically picks **Desktop Mode** or **Gaming Mode**, supports real Android Desktop Windowing fullscreen toggling (`Ctrl+Alt+Shift+F`), clean pointer grab toggling (`Ctrl+Alt+Shift+Z`) without stuck modifiers, and an auto-fading HUD confirmation pill.
* **Studio Split-View ("Nocturne Glass & Ember"):** A spacious 3-column poster grid paired with a frosted-glass **Launch Inspector** drawer (`Input Mode`, `Window`, `Virtual Display`, per-app defaults, and `Launch / Resume / Quit`), collapsible host rail, and auto-fading gamepad glyph bar.
* **Snapdragon X Elite (`arm64-v8a`) & OdinDeck Ready:** Out-of-the-box 4K120 / AV1 / HEVC 10-bit HDR / Qualcomm ULL defaults and a frozen `artemisdesktop://launch?...` deep-link contract.

## Documentation

* **[Setup, Building & Host Permissions (`docs/SETUP_AND_BUILDING.md`)](docs/SETUP_AND_BUILDING.md)** — Repository setup, unit-test validation, CI release signing, rebranding via `gradle.properties`, and Vibepollo/Apollo client permissions.
* **[Controls, Shortcuts & Remote Desktop Guide (`docs/CONTROLS_AND_SHORTCUTS.md`)](docs/CONTROLS_AND_SHORTCUTS.md)** — Separate stream windows, auto-resize Virtual Display, Desktop vs. Gaming input modes, density-normalized mouse scaling, and Moonlight-PC keyboard chords.
* **[OdinDeck & Deep-Link Integration (`docs/ODINDECK_INTEGRATION.md`)](docs/ODINDECK_INTEGRATION.md)** — Frozen `artemisdesktop://launch` URI specification, query parameters, and ADB verification commands.
* **[Architecture & Engineering Contract (`ARCHITECTURE.md`)](ARCHITECTURE.md)** — Layer boundaries, zero-JNI-mutation upstream strategy, state ownership, and UI cohesion invariants.

## License

Artemis Desktop is licensed under the **GNU General Public License v3.0 (GPLv3)**, inheriting the license of upstream [Moonlight Android](https://github.com/moonlight-stream/moonlight-android) and [Artemis (`ClassicOldSong/moonlight-android`)](https://github.com/ClassicOldSong/moonlight-android). See `LICENSE.txt` for details.
