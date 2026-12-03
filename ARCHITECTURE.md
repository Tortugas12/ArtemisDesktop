# Artemis Desktop — Architecture & Engineering Contract

This document defines the architectural invariants for `Tortugas12/ArtemisDesktop`. Every feature, fix, and future update must follow these boundaries.

## 1. Upstream Fork & Zero-JNI-Mutation Boundary

* **Git Remotes:** `origin` points to `Tortugas12/ArtemisDesktop`; `upstream` points to `ClassicOldSong/moonlight-android` (`moonlight-noir` branch).
* **C/JNI Isolation:** Never modify files inside `app/src/main/jni/`. All streaming protocol work (`moonlight-common-c`), hardware decode, and Vibepollo/Apollo extensions remain intact so upstream updates can be merged cleanly.
* **Surgical `Game.java` Hooks:** Keep edits to legacy `com.limelight.Game` minimal (<40 lines), delegating desktop input, windowing, clipboard sync, and Compose overlay rendering to `DesktopSessionHost`.

## 2. Unidirectional Layer Architecture

All desktop-native code lives under `app/src/main/java/dev/tortugas/artemis/desktop/` with strict unidirectional dependencies:

```
desktop/domain  (Pure Kotlin — ZERO android.* or com.limelight.* imports)
       ▲
desktop/bridge  (Android & Artemis adapters: InputManager, Window, Clipboard, ComputerManagerService)
       ▲
desktop/ui      (Jetpack Compose "Nocturne Glass & Ember" screens & session overlay)
```

* **File-Size Cap:** Keep Kotlin files at or below **300 lines**. Split any file that mixes I/O or Android system callbacks with UI composables.
* **Single-Point Rebranding:** App display name, `applicationId`, and deep-link URI scheme are configured exclusively in `gradle.properties` (`ARTEMIS_DESKTOP_APP_NAME`, `ARTEMIS_DESKTOP_APP_ID`, `ARTEMIS_DESKTOP_SCHEME`) and exposed via `BuildConfig` and manifest placeholders.

## 3. Input & Windowing Invariants

* **Disable Touch Translation:** `AndroidManifest.xml` must declare `<uses-feature android:name="android.hardware.type.pc" android:required="false" />` and `android:resizeableActivity="true"`.
* **Desktop Mode (`DESKTOP_ABSOLUTE`):** Pointer capture is released; `SOURCE_MOUSE` hover/move maps onto the letterboxed video surface with `PointerIcon.TYPE_NULL` to prevent double cursors; `AXIS_VSCROLL`/`AXIS_HSCROLL` pass through natively; mouse `BUTTON_BACK`/`BUTTON_FORWARD` map to Windows X1/X2 instead of Android `BACK`.
* **Gaming Mode (`GAMING_CAPTURED`):** `requestPointerCapture()` is active; `SOURCE_MOUSE_RELATIVE` reads `event.x`/`event.y`, while `SOURCE_TOUCHPAD` reads `AXIS_RELATIVE_X`/`AXIS_RELATIVE_Y` (with single-finger delta fallback) so laptop trackpads never jump to raw absolute touchpad coordinates.
* **Uninterrupted Gamepad Routing:** `SOURCE_GAMEPAD` and `SOURCE_JOYSTICK` events always route to Artemis's `ControllerHandler` in both Desktop and Gaming modes, with live hot-plugging via `InputManager.InputDeviceListener`.
* **Non-Destructive Resizing:** `Game` declares full `android:configChanges` so dragging or snapping a desktop window never drops the stream. Window resize events debounce for `400ms` before offering an optional Virtual Display resize prompt.

## 4. State Ownership, Concurrency & Error Handling

* **Single-Flight Connect Guard:** Duplicate clicks/activations cannot spawn overlapping `Game` stream instances.
* **Clipboard Echo-Loop Prevention:** `ApolloClipboardBridge` hashes synced clipboard text (SHA-256) so incoming remote clipboard updates never echo back to the host on focus gain.
* **Structured Errors:** All recoverable and user-actionable failures use `DesktopError` (`Retryable`, `UserActionable`, `Fatal`) mapped to plain, jargon-free messages.
* **Banned Anti-Patterns:**
  * Zero `import android.*` or `import com.limelight.*` inside `desktop/domain/`.
  * Zero silent `catch (_: Exception) {}` blocks.
  * Zero mock-theater tests (pure domain logic must be tested with real edge-case fixtures).
  * Zero keystores, `.env*` files, or temporary `*-antigravity-plan.md` files committed to Git.
