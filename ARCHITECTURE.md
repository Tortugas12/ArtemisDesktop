# Artemis Desktop — Architecture & Engineering Contract

This document defines the architectural invariants for `Tortugas12/ArtemisDesktop`. Every feature, fix, and future update must follow these boundaries.

## 1. Upstream Fork & Zero-JNI-Mutation Boundary

* **Git Remotes:** `origin` points to `Tortugas12/ArtemisDesktop`; `upstream` points to `ClassicOldSong/moonlight-android` (`moonlight-noir` branch).
* **C/JNI Isolation:** Never modify files inside `app/src/main/jni/`. All streaming protocol work (`moonlight-common-c`), hardware decode, and Vibepollo/Apollo extensions remain intact so upstream updates can be merged cleanly.
* **Surgical `Game.java` Hooks:** Keep edits to legacy `com.limelight.Game` minimal (<40 lines), delegating desktop input, windowing, resize reconnects, clipboard sync, and Compose overlay rendering to `DesktopSessionHost`.

## 2. Unidirectional Layer Architecture

All desktop-native code lives under `app/src/main/java/dev/tortugas/artemis/desktop/` with strict unidirectional dependencies:

```
desktop/domain  (Pure Kotlin — ZERO android.* or com.limelight.* imports)
       ▲
desktop/bridge  (Android & Artemis adapters: InputManager, Window, Clipboard, ComputerManagerService)
       ▲
desktop/ui      (Jetpack Compose "Nocturne Glass & Ember" Studio Split-View & session overlay)
```

* **File-Size Cap:** Keep Kotlin files at or below **300 lines**. Split any file that mixes I/O or Android system callbacks with UI composables.
* **Single-Point Rebranding:** App display name, `applicationId`, and deep-link URI scheme are configured exclusively in `gradle.properties` (`ARTEMIS_DESKTOP_APP_NAME`, `ARTEMIS_DESKTOP_APP_ID`, `ARTEMIS_DESKTOP_SCHEME`) and exposed via `BuildConfig` and manifest placeholders.

## 3. Windowing, Input & Pointer Scaling Invariants

* **Separate Stream Window:** `Game` declares `android:taskAffinity="${applicationId}.stream"` with `android:launchMode="singleTask"` and is launched with `Intent.FLAG_ACTIVITY_NEW_TASK` (both from the library and from `DesktopLaunchTrampolineActivity`), while `<application>` declares `PROPERTY_SUPPORTS_MULTI_INSTANCE_SYSTEM_UI`. Closing the stream window (`X`) terminates only the stream task (`quitOnStop = false`), leaving the library window open and the host app running until explicitly quit.
* **Disable Touch Translation:** `AndroidManifest.xml` declares `<uses-feature android:name="android.hardware.type.pc" android:required="false" />` and `android:resizeableActivity="true"`.
* **Real Fullscreen Toggle (API 34+):** `DesktopWindowController.applyWindowMode` uses `Activity.requestFullscreenMode(FULLSCREEN_MODE_REQUEST_ENTER / EXIT)` (guarded by `Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE`) alongside `WindowInsetsControllerCompat` so freeform windows enter and exit true fullscreen on Googlebook OS.
* **Constant 1:1 Pointer Scaling (`PointerScaler`):**
  * *Desktop Mode (`DESKTOP_ABSOLUTE`):* Uncaptured by default; `PointerIcon.TYPE_NULL` prevents double cursors; debounced (`550ms`) window resize automatically saves even-aligned window pixel dimensions and triggers `reconnectForDesktopResize()` (guarded by a `1500ms` startup cooldown and `>32px` delta threshold) so Vibepollo's Virtual Display matches the window 1:1.
  * *Captured / Gaming Mode:* `PointerScaler.scaleRelativeDelta` normalizes relative mouse and touchpad deltas by `1 / displayDensity` before applying `trackpadSensitivity` (`0.15x..3.0x`) so cursor speed never accelerates on high-DPI displays or smaller windows.
* **Modifier-Safe Chords:** `DesktopInputController` flushes `KEY_UP` packets for Left/Right Ctrl, Alt, and Shift before executing any `DesktopShortcutAction`, supports `Ctrl+Alt+Shift+Z` grab toggling in both Desktop and Gaming modes, and surfaces an auto-fading HUD confirmation pill in `SessionOverlayCompose`.
* **Uninterrupted Gamepad Routing:** `SOURCE_GAMEPAD` and `SOURCE_JOYSTICK` events always route to Artemis's `ControllerHandler` in both modes with live hot-plugging.

## 4. State Ownership, Concurrency & Error Handling

* **Live Active-Session State:** App cards and the `LaunchInspectorPanel` derive active state from `app.isRunning || (host.runningAppId != 0 && app.appId == host.runningAppId)`, and `DesktopMainActivity` triggers `refreshSelectedHostState()` on focus/resume.
* **Single-Flight Connect Guard:** Duplicate clicks/activations cannot spawn overlapping `Game` stream instances.
* **Clipboard Echo-Loop Prevention:** `ApolloClipboardBridge` hashes synced clipboard text (SHA-256) so incoming remote clipboard updates never echo back to the host on focus gain.
* **Structured Errors & Banned Anti-Patterns:** All failures use `DesktopError` (`Retryable`, `UserActionable`, `Fatal`). Zero `android.*`/`com.limelight.*` imports in `desktop/domain/`, zero silent `catch (_: Exception) {}` blocks, zero mock-theater tests, and zero keystores, `.env*`, or `*_modifications_rev_*.md` files committed to Git.
