# Artemis Desktop — Architecture & Engineering Contract

This document defines the architectural invariants for `Tortugas12/ArtemisDesktop`. Every feature, fix, and future update must follow these boundaries.

## 1. Upstream Fork & Zero-JNI-Mutation Boundary

* **Git Remotes:** `origin` points to `Tortugas12/ArtemisDesktop`; `upstream` points to `ClassicOldSong/moonlight-android` (`moonlight-noir` branch).
* **C/JNI Isolation:** Never modify files inside `app/src/main/jni/`. All streaming protocol work (`moonlight-common-c`), hardware decode, and Vibepollo/Apollo extensions remain intact so upstream updates can be merged cleanly.
* **Surgical `Game.java` Hooks:** Keep edits to legacy `com.limelight.Game` small: a hook decides nothing itself and calls straight into the desktop layer. Delegate desktop input, windowing, resize reconnects, clipboard sync, stream errors, and Compose overlay rendering to `DesktopSessionHost`. Never fall through into legacy `handleSpecialKeys()` for non-gamepad keys when `desktopSessionHost != null`. Never modify `LimeLog.java`; attach in-app log capture via `java.util.logging.Logger` in `DesktopLogBuffer`.

## 2. Unidirectional Layer Architecture

All desktop-native code lives under `app/src/main/java/dev/tortugas/artemis/desktop/` with strict unidirectional dependencies:

```
desktop/domain  (Pure Kotlin — ZERO android.* or com.limelight.* imports)
       ▲
desktop/bridge  (Android & Artemis adapters: InputManager, Window, Clipboard, ComputerManagerService, DesktopLogBuffer)
       ▲
desktop/ui      (Jetpack Compose "Nocturne Glass & Ember" Studio Split-View, Diagnostics/Logs modals & session overlay)
```

* **File-Size Cap:** Keep Kotlin files at or below **300 lines**. Split any file that mixes I/O or Android system callbacks with UI composables (for example, `DisplaySettingsTab.kt` is split from `SettingsTabs.kt`).
* **Single-Point Rebranding:** App display name, `applicationId`, and deep-link URI scheme are configured exclusively in `gradle.properties` (`ARTEMIS_DESKTOP_APP_NAME`, `ARTEMIS_DESKTOP_APP_ID`, `ARTEMIS_DESKTOP_SCHEME`) and exposed via `BuildConfig` and manifest placeholders.

## 3. Windowing, Display Scaling, Input, Trackpad & Meta Key Invariants

* **Unified Display Resolution, Aspect Ratio & Per-Window-Mode Desktop Scaling (`DisplayResolutionCalculator`):** Both initial launch (`DesktopPrefsRepository.syncToLegacyPrefs`) and live window-resize / Command Island reconnects (`DesktopWindowController` / `DesktopSessionHost`) compute target Virtual Display dimensions exclusively through pure-Kotlin `DisplayResolutionCalculator.compute()`.
  * **Separate Fullscreen & Windowed Desktop Scaling Profiles:** `DesktopPreferences` stores independent Fullscreen and Windowed Desktop scaling profiles (`DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI` vs. `DesktopScalingStrategy.INTEGER_SCALING` with `1x`/`2x`/`3x`).
    * **`VIBEPOLLO_NATIVE_DPI`:** Streams 1:1 native/preset pixels so Vibepollo's EDID Virtual Display Scale (or host Windows DPI / `SetDpi` Server Commands) renders razor-sharp vector UI at any percentage (`125%`/`150%`/`175%`/`200%`).
    * **`INTEGER_SCALING` (`1x`, `2x`, `3x`):** Divides display/window bounds by an exact integer factor (`evenFloor(base / factor)`), stepping down (`3 → 2 → 1`) if a small window would fall below `640×360`—preventing fractional sub-pixel blur.
    * **Gaming Mode Bypass:** `InputMode.GAMING_CAPTURED` always streams at `1:1` preset resolution regardless of Desktop scaling settings.
  * **Aspect Ratio & Zero-Stretch Rendering:** `AspectRatioMode` (`FIT_TO_WINDOW`, `16:9`, `16:10`, `4:3`, `21:9`, `32:9`) computes real-monitor dimensions for fixed height tiers (`1080p`, `1440p`, `4K`) or inscribes locked ratios inside panel/window bounds for `AUTO_MATCH_DISPLAY` / `MATCH_WINDOW_SIZE`. Legacy `list_video_scale_mode` is always synced as `"fit"` so `StreamContainer` letterboxes/pillarboxes cleanly without stretching.
* **Separate Stream Window & Safe Resize Reconnect:** `Game` declares `android:taskAffinity="${applicationId}.stream"` with `android:launchMode="singleTask"`, includes `density` in `configChanges` (without `android:noHistory="true"`), and is launched with `Intent.FLAG_ACTIVITY_NEW_TASK`. Closing the stream window (`X`) terminates only the stream task (`quitOnStop = false`). During `reconnectForDesktopResize()`, `Game.onStop()` skips `finish()` while `reconnectingForDesktopResize || isChangingConfigurations()`, and `DesktopSessionHost` commits the even-aligned window resolution synchronously (`commitSync = true`) and updates `game.intent` extras before recreating so fullscreen-exit reconnects never loop back into fullscreen.
* **One Reconnect, Only Once Settled (`ConnectionPhaseGate`):** Size changes are only noted until the stream is connected and the window mode has settled; then at most one resize reconnect follows. Never gate this on a fixed delay.
* **Hidden Streams Disconnect:** When the window is minimised or covered (`Game.onStop`), the stream disconnects and the window is kept. Coming back (`Game.onStart`) reconnects with the same mode and window. Closing with `X`, Disconnect, or Quit ends it. The app on the PC keeps running.
* **One Native Connection (`ConnectionPermit`):** The native streaming library allows one connection per process. Each `NvConnection` releases the shared lock exactly once, and only if it took it. A cancelled connection never starts.
* **Disable Touch Translation:** `AndroidManifest.xml` declares `<uses-feature android:name="android.hardware.type.pc" android:required="false" />` and `android:resizeableActivity="true"`.
* **OS-Synced Fullscreen Toggle (API 34+):** `DesktopWindowController.applyWindowMode` uses `Activity.requestFullscreenMode(FULLSCREEN_MODE_REQUEST_ENTER / EXIT)` and reports the real OS outcome; `Game.onMultiWindowModeChanged()` syncs `isInMultiWindowMode` back to `DesktopSessionHost`, and `Ctrl+Alt+Shift+F` always toggles against live OS window state.
* **Exclusive Desktop Pointer Ownership, True Release (`Ctrl+Alt+Shift+Z`) & Click-to-Recapture:** When `desktopSessionHost != null`, legacy `Game.setInputGrabState()` never enables `AndroidNativePointerCaptureProvider` (preventing its `InputDeviceListener` from re-capturing on touchpad `onInputDeviceChanged()`). `DesktopInputController` owns pointer capture across both `DESKTOP_ABSOLUTE` and `GAMING_CAPTURED`, ensures `streamContainer.requestFocus()` before `requestPointerCapture()` (with a focus-settling `post` retry), and exposes `pointerReleasedByUser`: pressing `Ctrl+Alt+Shift+Z` releases capture, restores the visible local arrow cursor, and pauses remote mouse forwarding until toggled back or clicked inside the stream (when `clickToRecapturePointer` is enabled).
* **Shortcut-Only Command Island:** Command Island never auto-shows on top-center mouse hover. It opens exclusively via `Ctrl+Alt+Shift+X` or gamepad `Start+Select` and closes via the same shortcut or `onDismissCommandIsland()`. Whenever `commandIslandVisible` is true, `overlayView` is focusable pointer capture is released, and keyboard or controller focus moves to its first button. It wraps and scrolls so every control stays reachable in small windows and with large text.
* **Captured Scroll Isolation & Unbuffered Trackpad Drags:**
  * `PointerDispatchHelper.dispatchCaptured()` intercepts `MotionEvent.ACTION_SCROLL` before reading relative `x`/`y` deltas and routes fractional scroll axes through pure-Kotlin `HighResScrollAccumulator`, adding up batched events and carrying fractions forward, preventing stray cursor jumps on Android 17 `POINTER_CAPTURE_MODE_RELATIVE` trackpads.
  * `Game.onTouch()` calls `view.requestUnbufferedDispatch(event)` on `ACTION_DOWN` *before* delegating to `DesktopSessionHost.onTouch()`. Uncaptured fallback drags and `CLASSIFICATION_TWO_FINGER_SWIPE` events continue routing through `DesktopScrollTracker`.
  * *Captured / Gaming Mode:* `PointerScaler.scaleRelativeDelta` normalizes relative mouse and touchpad deltas by `1 / displayDensity` before applying `trackpadSensitivity` (`0.15x..3.0x`).
* **Deterministic Meta Key Policy (`MetaKeyPolicy`) & Focus-Gated Accessibility Interception:**
  * `KeyboardAccessibilityService` mutates `getServiceInfo()` in place (never overwriting XML capabilities with `new AccessibilityServiceInfo()`), tracks live `isServiceConnected` state for Settings/Diagnostics, is strictly focus-gated by `Game.instance != null && Game.instance.connected && Game.instance.hasWindowFocus()`, and returns the actual boolean result of `handleKeyDown`/`handleKeyUp` so OS pass-through never gets swallowed.
  * `MetaKeyPolicy.resolve()` enforces: **Gaming Mode** locks out solo Meta and Meta+key combos (`SWALLOW_LOCKOUT`); **Desktop Mode** routes Meta and Meta+key combos to the host (`SEND_TO_HOST`) in Fullscreen or when pointer-captured, and passes through to Googlebook OS (`PASS_TO_OS`) when Windowed + pointer-released (`Ctrl+Alt+Shift+Z`), unfocused, or when Command Island is open.
* **Modifier-Safe Chords & Uninterrupted Gamepad Routing:** `DesktopInputController` flushes `KEY_UP` packets for Left/Right Ctrl, Alt, Shift, and Win before executing any `DesktopShortcutAction`, and `SOURCE_GAMEPAD` / `SOURCE_JOYSTICK` events route to Artemis's `ControllerHandler` with live hot-plugging. The one exception is an open Command Island, which gets every new press; buttons held from before it opened are still released on the host (`IslandGamepadRouter`).

## 4. State Ownership, Concurrency & Error Handling

* **Live Active-Session State & Verified Quit:** App cards and `LaunchInspectorPanel` derive active state from `app.isRunning || (host.runningAppId != 0 && app.appId == host.runningAppId)`. `HostOperationsHelper.quitRunningApp()` validates `NvHTTP.quitApp()`'s boolean return value and HTTP `599`/`403` errors; on success `ComputerServiceBridge` immediately clears `runningGameId` and `isRunning`, invalidates binder cache, and refreshes host apps.
* **Single-Flight Guards:** Duplicate clicks cannot spawn overlapping `Game` stream instances (`isConnecting`) or overlapping quit requests (`isQuittingSession`).
* **Clipboard Echo-Loop Prevention:** `ApolloClipboardBridge` hashes synced clipboard text (SHA-256) so incoming remote clipboard updates never echo back to the host on focus gain. It is the only clipboard sync: the legacy `checkbox_smart_clipboard_sync` is always synced as `false`.
* **Structured Errors & Banned Anti-Patterns:** All failures use `DesktopError` (`Retryable`, `UserActionable`, `Fatal`). Zero `android.*`/`com.limelight.*` imports in `desktop/domain/`, zero silent `catch (_: Exception) {}` blocks, zero mock-theater tests, and zero keystores, `.env*`, `gradle/gradle-daemon-jvm.properties`, or `*_modifications_rev_*.md` files committed to Git.
* **Launch Links Are Untrusted Input (`LaunchLinkPolicy`):** A link starts a stream without asking only when Android names a trusted sender. The prompt comes before any network contact, and unknown hosts, apps or values are refused with a message.
* **Private Data:** User-facing messages never contain request addresses, device IDs or keys. `client.key`, `client.crt` and `uniqueid` stay out of backups. Desktop streams contact only the user's own hosts, never the public Moonlight test server.
* **High-Frequency State & Hot-Path Hygiene:** `HardwareDeviceMonitor.reportInputEvent()` caches `(lastDeviceId, lastEventSource, lastToolType)` so repeated 120 Hz–1000 Hz pointer/key events avoid repeated `InputDevice` lookups, and the decoder reports stream stats once a second as numbers (`PerfOverlayListener.onStreamStats`), never by parsing overlay text.
