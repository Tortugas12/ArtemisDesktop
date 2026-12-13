package dev.tortugas.artemis.desktop

import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.AppModeOverride
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopKeyCodes
import dev.tortugas.artemis.desktop.domain.DesktopLaunchContract
import dev.tortugas.artemis.desktop.domain.DesktopLaunchRequest
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopPreferencesCodec
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DesktopScrollTracker
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.HighResScrollAccumulator
import dev.tortugas.artemis.desktop.domain.HighResScrollDelta
import dev.tortugas.artemis.desktop.domain.InputDeviceClassifier
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.InputSourceFlags
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.MetaKeyDisposition
import dev.tortugas.artemis.desktop.domain.MetaKeyPolicy
import dev.tortugas.artemis.desktop.domain.ModifierState
import dev.tortugas.artemis.desktop.domain.PointerScaler
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
import dev.tortugas.artemis.desktop.domain.ShortcutChordDetector
import dev.tortugas.artemis.desktop.domain.TouchpadAction
import dev.tortugas.artemis.desktop.domain.TouchpadCaptureTracker
import dev.tortugas.artemis.desktop.domain.VideoCodecPref
import dev.tortugas.artemis.desktop.domain.WindowMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopDomainTests {

    @Test
    fun `launch URI parses full valid OdinDeck request and ignores unknown params`() {
        val uri = "artemisdesktop://launch?host=100.64.1.12&app=Virtual%20Desktop&mode=desktop&window=windowed&vd=true&width=2560&height=1440&fps=120&returnPackage=dev.tortugas.odindeck&futureParam=42"
        val res = DesktopLaunchContract.parseLaunchUri(uri)
        assertTrue(res is DesktopResult.Success)
        val req = (res as DesktopResult.Success).value
        assertEquals("100.64.1.12", req.hostIdentifier)
        assertEquals("Virtual Desktop", req.appIdentifier)
        assertEquals(LaunchModeHint.DESKTOP, req.modeHint)
        assertEquals(WindowMode.WINDOWED, req.windowMode)
        assertEquals(true, req.useVirtualDisplay)
        assertEquals(2560, req.width)
        assertEquals(1440, req.height)
        assertEquals(120, req.fps)
        assertEquals("dev.tortugas.odindeck", req.returnPackage)
    }

    @Test
    fun `launch URI round-trips cleanly`() {
        val original = DesktopLaunchRequest(
            hostIdentifier = "office-pc-uuid",
            appIdentifier = "Steam Big Picture",
            modeHint = LaunchModeHint.GAMING,
            windowMode = WindowMode.BORDERLESS_FULLSCREEN,
            useVirtualDisplay = false,
            width = 3840,
            height = 2160,
            fps = 120,
            returnPackage = "dev.tortugas.odindeck"
        )
        val built = DesktopLaunchContract.buildLaunchUri(original)
        val parsed = DesktopLaunchContract.parseLaunchUri(built)
        assertEquals(DesktopResult.Success(original), parsed)
    }

    @Test
    fun `launch URI rejects missing required fields and out-of-range dimensions`() {
        val missingApp = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=192.168.1.50")
        assertTrue(missingApp is DesktopResult.Failure)
        assertTrue((missingApp as DesktopResult.Failure).error is DesktopError.UserActionable)

        val badWidth = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=pc&app=Playnite&width=320")
        assertTrue(badWidth is DesktopResult.Failure)

        val badFps = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=pc&app=Playnite&fps=480")
        assertTrue(badFps is DesktopResult.Failure)

        val badScheme = DesktopLaunchContract.parseLaunchUri("other://launch?host=pc&app=Playnite")
        assertTrue(badScheme is DesktopResult.Failure)
    }

    @Test
    fun `launch URI rejects malformed percent-encoding, strips fragments, and preserves literal plus`() {
        val badHex = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=pc&app=Bad%ZZName")
        assertTrue(badHex is DesktopResult.Failure)
        assertTrue((badHex as DesktopResult.Failure).error is DesktopError.UserActionable)

        val trailingPercent = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=pc&app=Trailing%")
        assertTrue(trailingPercent is DesktopResult.Failure)
        assertTrue((trailingPercent as DesktopResult.Failure).error is DesktopError.UserActionable)

        val withFragmentAndPlus = DesktopLaunchContract.parseLaunchUri(
            "artemisdesktop://launch?host=100.64.1.12&app=Notepad++%20IDE&mode=desktop#section-1"
        )
        assertTrue(withFragmentAndPlus is DesktopResult.Success)
        val req = (withFragmentAndPlus as DesktopResult.Success).value
        assertEquals("100.64.1.12", req.hostIdentifier)
        assertEquals("Notepad++ IDE", req.appIdentifier)
        assertEquals(LaunchModeHint.DESKTOP, req.modeHint)
    }

    @Test
    fun `input device classifier prioritizes touchpad, mouse, keyboard, and gamepad bitmasks`() {
        assertEquals(
            ActiveInputSource.TRACKPAD,
            InputDeviceClassifier.classifySource(InputSourceFlags.SOURCE_TOUCHPAD or InputSourceFlags.SOURCE_MOUSE)
        )
        assertEquals(
            ActiveInputSource.MOUSE,
            InputDeviceClassifier.classifySource(InputSourceFlags.SOURCE_MOUSE_RELATIVE, isExternal = true)
        )
        assertEquals(
            ActiveInputSource.GAMEPAD,
            InputDeviceClassifier.classifySource(InputSourceFlags.SOURCE_GAMEPAD or InputSourceFlags.SOURCE_KEYBOARD)
        )
        assertEquals(
            ActiveInputSource.GAMEPAD,
            InputDeviceClassifier.classifySource(InputSourceFlags.SOURCE_JOYSTICK)
        )
        assertEquals(
            ActiveInputSource.KEYBOARD,
            InputDeviceClassifier.classifySource(InputSourceFlags.SOURCE_KEYBOARD)
        )
    }

    @Test
    fun `touchpad capture tracker prevents finger-down and finger-lift cursor jumps`() {
        val tracker = TouchpadCaptureTracker()

        // First finger down must reset and emit None (not jump to 500,300)
        assertEquals(
            TouchpadAction.None,
            tracker.onEvent(
                isDownOrUp = true,
                pointerCount = 1,
                centroidX = 500f,
                centroidY = 300f,
                axisRelX = 0f,
                axisRelY = 0f,
                sensitivity = 1.5f,
                naturalScroll = true
            )
        )

        // First move sample initializes anchor, emits None
        assertEquals(
            TouchpadAction.None,
            tracker.onEvent(
                isDownOrUp = false,
                pointerCount = 1,
                centroidX = 500f,
                centroidY = 300f,
                axisRelX = 0f,
                axisRelY = 0f,
                sensitivity = 1.5f,
                naturalScroll = true
            )
        )

        // Second move sample computes delta (12, -8) * 1.5 = (18, -12)
        assertEquals(
            TouchpadAction.RelativeMove(18f, -12f),
            tracker.onEvent(
                isDownOrUp = false,
                pointerCount = 1,
                centroidX = 512f,
                centroidY = 292f,
                axisRelX = 0f,
                axisRelY = 0f,
                sensitivity = 1.5f,
                naturalScroll = true
            )
        )

        // Adding a second finger switches pointerCount 1 -> 2, must absorb transition (None)
        assertEquals(
            TouchpadAction.None,
            tracker.onEvent(
                isDownOrUp = false,
                pointerCount = 2,
                centroidX = 600f,
                centroidY = 400f,
                axisRelX = 0f,
                axisRelY = 0f,
                sensitivity = 1.5f,
                naturalScroll = true
            )
        )

        // Two-finger move emits scroll
        val scroll = tracker.onEvent(
            isDownOrUp = false,
            pointerCount = 2,
            centroidX = 600f,
            centroidY = 440f,
            axisRelX = 0f,
            axisRelY = 0f,
            sensitivity = 1.5f,
            naturalScroll = false
        )
        assertEquals(TouchpadAction.Scroll(hScroll = -0.0f, vScroll = -2.0f), scroll)

        // Finger lift resets cleanly; next touch at (100, 100) must not jump (-500, -340)
        assertEquals(
            TouchpadAction.None,
            tracker.onEvent(
                isDownOrUp = true,
                pointerCount = 1,
                centroidX = 600f,
                centroidY = 440f,
                axisRelX = 0f,
                axisRelY = 0f,
                sensitivity = 1.5f,
                naturalScroll = true
            )
        )
        assertEquals(
            TouchpadAction.None,
            tracker.onEvent(
                isDownOrUp = false,
                pointerCount = 1,
                centroidX = 100f,
                centroidY = 100f,
                axisRelX = 0f,
                axisRelY = 0f,
                sensitivity = 1.5f,
                naturalScroll = true
            )
        )
    }

    @Test
    fun `shortcut chord detector handles all 6 chords, suppresses repeats, and ignores plain keys`() {
        val allMods = ModifierState(ctrl = true, alt = true, shift = true)
        assertEquals(
            DesktopShortcutAction.QUIT_SESSION,
            ShortcutChordDetector.detect(true, 0, DesktopKeyCodes.KEYCODE_Q, allMods)
        )
        assertEquals(
            DesktopShortcutAction.TOGGLE_INPUT_GRAB,
            ShortcutChordDetector.detect(true, 0, DesktopKeyCodes.KEYCODE_Z, allMods)
        )
        assertEquals(
            DesktopShortcutAction.TOGGLE_INPUT_MODE,
            ShortcutChordDetector.detect(true, 0, DesktopKeyCodes.KEYCODE_M, allMods)
        )
        assertEquals(
            DesktopShortcutAction.TOGGLE_FULLSCREEN,
            ShortcutChordDetector.detect(true, 0, DesktopKeyCodes.KEYCODE_F, allMods)
        )
        assertEquals(
            DesktopShortcutAction.TOGGLE_STATS_HUD,
            ShortcutChordDetector.detect(true, 0, DesktopKeyCodes.KEYCODE_S, allMods)
        )
        assertEquals(
            DesktopShortcutAction.OPEN_QUICK_MENU,
            ShortcutChordDetector.detect(true, 0, DesktopKeyCodes.KEYCODE_X, allMods)
        )

        // Repeat suppression & key-up suppression
        assertNull(ShortcutChordDetector.detect(true, 1, DesktopKeyCodes.KEYCODE_M, allMods))
        assertNull(ShortcutChordDetector.detect(false, 0, DesktopKeyCodes.KEYCODE_M, allMods))

        // Partial modifiers pass through
        assertNull(
            ShortcutChordDetector.detect(
                true,
                0,
                DesktopKeyCodes.KEYCODE_Q,
                ModifierState(ctrl = true, alt = false, shift = true)
            )
        )
    }

    @Test
    fun `preferences codec round-trips and recovers cleanly from corrupt JSON`() {
        val custom = DesktopPreferences(
            windowMode = WindowMode.WINDOWED,
            videoCodec = VideoCodecPref.AV1,
            bitrateMbps = 250,
            naturalScroll = false,
            appModeOverrides = mapOf("host1:42" to AppModeOverride.DESKTOP)
        )
        val encoded = DesktopPreferencesCodec.encode(custom)
        val decoded = DesktopPreferencesCodec.decode(encoded)
        assertEquals(DesktopResult.Success(custom), decoded)

        val corrupt = DesktopPreferencesCodec.decode("{not-valid-json")
        assertTrue(corrupt is DesktopResult.Failure)
        assertTrue((corrupt as DesktopResult.Failure).error is DesktopError.Retryable)

        val desktopApp = AppEntry(appId = 1, name = "Virtual Desktop", hostUuid = "h1")
        val gameApp = AppEntry(appId = 2, name = "Elden Ring", hostUuid = "h1")
        assertTrue(desktopApp.isDesktopApp)
        assertFalse(gameApp.isDesktopApp)
        assertEquals(InputMode.DESKTOP_ABSOLUTE, custom.resolveInputMode(desktopApp))
        assertEquals(InputMode.GAMING_CAPTURED, custom.resolveInputMode(gameApp))
    }

    @Test
    fun `cycleAppModeOverride cycles AUTO to DESKTOP to GAMING to AUTO and AppEntry preserves appUuid`() {
        val app = AppEntry(77, "Steam", "host-uuid-1", appUuid = "11111111-2222-3333-4444-555555555555")
        assertEquals("11111111-2222-3333-4444-555555555555", app.appUuid)
        assertNull(AppEntry(appId = 78, name = "Desktop", hostUuid = "host-uuid-1").appUuid)

        val key = "host-uuid-1:77"
        val step1 = DesktopPreferences().cycleAppModeOverride(app)
        assertEquals(AppModeOverride.DESKTOP, step1.appModeOverrides[key])
        assertEquals(InputMode.DESKTOP_ABSOLUTE, step1.resolveInputMode(app))

        val step2 = step1.cycleAppModeOverride(app)
        assertEquals(AppModeOverride.GAMING, step2.appModeOverrides[key])
        assertEquals(InputMode.GAMING_CAPTURED, step2.resolveInputMode(app))

        val step3 = step2.cycleAppModeOverride(app)
        assertFalse(step3.appModeOverrides.containsKey(key))
    }

    @Test
    fun `pointer scaler normalizes by density and clamps even window resolutions`() {
        assertEquals(5.0f, PointerScaler.scaleRelativeDelta(20f, 2.0f, 0.5f), 0.0001f)
        assertEquals(20.0f, PointerScaler.scaleRelativeDelta(20f, 0.5f, 1.0f), 0.0001f)

        assertEquals(1920 to 1080, PointerScaler.computeEvenWindowResolution(1921, 1081))
        assertEquals(640 to 360, PointerScaler.computeEvenWindowResolution(300, 200))

        assertFalse(PointerScaler.shouldTriggerAutoResize(1920, 1080, 1920, 1080))
        assertFalse(PointerScaler.shouldTriggerAutoResize(1952, 1112, 1920, 1080))
        assertTrue(PointerScaler.shouldTriggerAutoResize(1954, 1080, 1920, 1080))
        assertFalse(PointerScaler.shouldTriggerAutoResize(0, 1080, 1920, 1080))
    }

    @Test
    fun `preferences resolve per-app defaults and decode rev_01 JSON without new fields`() {
        val rev01Json = """{"windowMode":"WINDOWED","trackpadSensitivity":0.18,"bitrateMbps":120}"""
        val decoded = DesktopPreferencesCodec.decode(rev01Json)
        assertTrue(decoded is DesktopResult.Success)
        val prefs = (decoded as DesktopResult.Success).value
        assertTrue(prefs.autoResizeOnWindowChange)
        assertTrue(prefs.appWindowOverrides.isEmpty())
        assertTrue(prefs.appVdOverrides.isEmpty())
        assertEquals(0.18f, prefs.trackpadSensitivity, 0.0001f)

        val app = AppEntry(appId = 10, name = "Cyberpunk", hostUuid = "h-1")
        assertEquals(WindowMode.WINDOWED, prefs.resolveWindowMode(app))
        assertTrue(prefs.resolveVirtualDisplay(app))

        val updated = prefs.withAppDefaults(
            app = app,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            targetWindowMode = WindowMode.BORDERLESS_FULLSCREEN,
            virtualDisplay = false
        )
        assertEquals(InputMode.DESKTOP_ABSOLUTE, updated.resolveInputMode(app))
        assertEquals(WindowMode.BORDERLESS_FULLSCREEN, updated.resolveWindowMode(app))
        assertFalse(updated.resolveVirtualDisplay(app))
        assertEquals(WindowMode.WINDOWED, updated.resolveWindowMode(app, override = WindowMode.WINDOWED))
        assertTrue(updated.resolveVirtualDisplay(app, override = true))
    }

    @Test
    fun `meta key policy enforces gaming lockout, desktop host routing, and windowed released OS passthrough`() {
        // Non-Meta ordinary key returns null
        assertNull(
            MetaKeyPolicy.resolve(
                keyCode = DesktopKeyCodes.KEYCODE_Q,
                isMetaModifierPressed = false,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.GAMING_CAPTURED,
                isFullscreen = true,
                isPointerCaptured = true,
                pointerReleasedByUser = false
            )
        )

        // Unfocused or Command Island open -> PASS_TO_OS regardless of mode
        assertEquals(
            MetaKeyDisposition.PASS_TO_OS,
            MetaKeyPolicy.resolve(
                keyCode = MetaKeyPolicy.KEYCODE_META_LEFT,
                isMetaModifierPressed = false,
                hasWindowFocus = false,
                overlayOpen = false,
                inputMode = InputMode.GAMING_CAPTURED,
                isFullscreen = true,
                isPointerCaptured = true,
                pointerReleasedByUser = false
            )
        )
        assertEquals(
            MetaKeyDisposition.PASS_TO_OS,
            MetaKeyPolicy.resolve(
                keyCode = DesktopKeyCodes.KEYCODE_Q,
                isMetaModifierPressed = true,
                hasWindowFocus = true,
                overlayOpen = true,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                isFullscreen = true,
                isPointerCaptured = false,
                pointerReleasedByUser = false
            )
        )

        // Gaming Mode -> SWALLOW_LOCKOUT for solo Meta and Meta+D combo
        assertEquals(
            MetaKeyDisposition.SWALLOW_LOCKOUT,
            MetaKeyPolicy.resolve(
                keyCode = MetaKeyPolicy.KEYCODE_META_RIGHT,
                isMetaModifierPressed = false,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.GAMING_CAPTURED,
                isFullscreen = true,
                isPointerCaptured = true,
                pointerReleasedByUser = false
            )
        )
        assertEquals(
            MetaKeyDisposition.SWALLOW_LOCKOUT,
            MetaKeyPolicy.resolve(
                keyCode = 32, // KEYCODE_D
                isMetaModifierPressed = true,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.GAMING_CAPTURED,
                isFullscreen = false,
                isPointerCaptured = false,
                pointerReleasedByUser = false
            )
        )

        // Desktop Fullscreen -> SEND_TO_HOST (even if pointerReleasedByUser)
        assertEquals(
            MetaKeyDisposition.SEND_TO_HOST,
            MetaKeyPolicy.resolve(
                keyCode = MetaKeyPolicy.KEYCODE_META_LEFT,
                isMetaModifierPressed = false,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                isFullscreen = true,
                isPointerCaptured = false,
                pointerReleasedByUser = true
            )
        )

        // Desktop Captured -> SEND_TO_HOST
        assertEquals(
            MetaKeyDisposition.SEND_TO_HOST,
            MetaKeyPolicy.resolve(
                keyCode = 33, // KEYCODE_E
                isMetaModifierPressed = true,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                isFullscreen = false,
                isPointerCaptured = true,
                pointerReleasedByUser = false
            )
        )

        // Desktop Windowed Active (pointerReleasedByUser = false) -> SEND_TO_HOST
        assertEquals(
            MetaKeyDisposition.SEND_TO_HOST,
            MetaKeyPolicy.resolve(
                keyCode = MetaKeyPolicy.KEYCODE_META_LEFT,
                isMetaModifierPressed = false,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                isFullscreen = false,
                isPointerCaptured = false,
                pointerReleasedByUser = false
            )
        )

        // Desktop Windowed Released (Ctrl+Alt+Shift+Z) -> PASS_TO_OS
        assertEquals(
            MetaKeyDisposition.PASS_TO_OS,
            MetaKeyPolicy.resolve(
                keyCode = MetaKeyPolicy.KEYCODE_META_LEFT,
                isMetaModifierPressed = false,
                hasWindowFocus = true,
                overlayOpen = false,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                isFullscreen = false,
                isPointerCaptured = false,
                pointerReleasedByUser = true
            )
        )
    }

    @Test
    fun `desktop scroll tracker accumulates high-res deltas, honors naturalScroll, falls back to gesture axes, and resets cleanly`() {
        val tracker = DesktopScrollTracker()

        // ACTION_DOWN sets anchor and emits ZERO
        assertEquals(
            DesktopScrollTracker.ZERO,
            tracker.onSwipeEvent(
                isDown = true,
                isUpOrCancel = false,
                x = 200f,
                y = 300f,
                axisScrollX = 0f,
                axisScrollY = 0f,
                displayDensity = 2f,
                naturalScroll = true
            )
        )

        // Small sub-unit movement accumulates across calls (density=2 -> 6 units/px)
        // dx=0.1 -> +0.6 units (truncates to 0), next dx=0.1 -> total +1.2 -> emits 1, remainder 0.2
        val step1 = tracker.onSwipeEvent(
            isDown = false,
            isUpOrCancel = false,
            x = 200.1f,
            y = 300f,
            axisScrollX = 0f,
            axisScrollY = 0f,
            displayDensity = 2f,
            naturalScroll = true
        )
        assertEquals(DesktopScrollTracker.ZERO, step1)

        val step2 = tracker.onSwipeEvent(
            isDown = false,
            isUpOrCancel = false,
            x = 200.2f,
            y = 300f,
            axisScrollX = 0f,
            axisScrollY = 0f,
            displayDensity = 2f,
            naturalScroll = true
        )
        assertEquals(HighResScrollDelta(hScrollUnits = 1, vScrollUnits = 0), step2)

        // Larger movement with naturalScroll = false inverts sign:
        // dy = +10 -> (10 / 2) * 12 * (-1) = -60
        val inverted = tracker.onSwipeEvent(
            isDown = false,
            isUpOrCancel = false,
            x = 200.2f,
            y = 310f,
            axisScrollX = 0f,
            axisScrollY = 0f,
            displayDensity = 2f,
            naturalScroll = false
        )
        assertEquals(HighResScrollDelta(hScrollUnits = 0, vScrollUnits = -60), inverted)

        // Axis fallback when x/y are stationary: dx = -axisScrollX = +4, dy = -axisScrollY = -2
        // With naturalScroll = true, density = 2: h = (4/2)*12 = +24, v = (-2/2)*12 = -12
        val axisFallback = tracker.onSwipeEvent(
            isDown = false,
            isUpOrCancel = false,
            x = 200.2f,
            y = 310f,
            axisScrollX = -4f,
            axisScrollY = 2f,
            displayDensity = 2f,
            naturalScroll = true
        )
        assertEquals(HighResScrollDelta(hScrollUnits = 24, vScrollUnits = -12), axisFallback)

        // ACTION_UP resets state; next non-down sample re-anchors instead of jumping
        assertEquals(
            DesktopScrollTracker.ZERO,
            tracker.onSwipeEvent(
                isDown = false,
                isUpOrCancel = true,
                x = 200.2f,
                y = 310f,
                axisScrollX = 0f,
                axisScrollY = 0f,
                displayDensity = 2f,
                naturalScroll = true
            )
        )
        assertEquals(
            DesktopScrollTracker.ZERO,
            tracker.onSwipeEvent(
                isDown = false,
                isUpOrCancel = false,
                x = 900f,
                y = 900f,
                axisScrollX = 0f,
                axisScrollY = 0f,
                displayDensity = 2f,
                naturalScroll = true
            )
        )
    }

    @Test
    fun `highResScrollAccumulator preserves fractional scroll deltas across events and resets cleanly`() {
        val acc = HighResScrollAccumulator()

        // 0.004 * 120 = 0.48 -> truncates to 0, remainder 0.48
        assertEquals(HighResScrollDelta(0, 0), acc.accumulate(hAxis = 0f, vAxis = 0.004f))
        // 0.006 * 120 = 0.72 -> total 1.20 -> emits 1, remainder 0.20
        assertEquals(HighResScrollDelta(0, 1), acc.accumulate(hAxis = 0f, vAxis = 0.006f))
        // Negative horizontal fractional accumulation: -0.01 * 120 = -1.20 -> emits -1, remainder -0.20
        assertEquals(HighResScrollDelta(-1, 0), acc.accumulate(hAxis = -0.01f, vAxis = 0f))

        // reset() discards fractional remainders
        acc.reset()
        assertEquals(HighResScrollDelta(0, 0), acc.accumulate(hAxis = -0.004f, vAxis = 0.004f))
    }

    @Test
    fun `preferences codec decodes legacy rev_05 JSON with removed commandIslandHoverDelayMs and defaults clickToRecapturePointer`() {
        val rev05Json = """{"windowMode":"BORDERLESS_FULLSCREEN","commandIslandHoverDelayMs":350,"bitrateMbps":150}"""
        val decoded = DesktopPreferencesCodec.decode(rev05Json)
        assertTrue(decoded is DesktopResult.Success)
        val prefs = (decoded as DesktopResult.Success).value
        assertEquals(WindowMode.BORDERLESS_FULLSCREEN, prefs.windowMode)
        assertEquals(150, prefs.bitrateMbps)
        assertTrue(prefs.clickToRecapturePointer)
    }

    @Test
    fun `displayResolutionCalculator applies exact integer scaling, Vibepollo Native DPI, and Gaming Mode bypass`() {
        val expectedInteger = mapOf(
            1 to (2880 to 1800),
            2 to (1440 to 900),
            3 to (960 to 600)
        )
        expectedInteger.forEach { (factor, expected) ->
            val out = DisplayResolutionCalculator.compute(
                preset = DisplayPreset.AUTO_MATCH_DISPLAY,
                aspectRatio = AspectRatioMode.FIT_TO_WINDOW,
                scalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
                integerScale = factor,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                panelWidth = 2880,
                panelHeight = 1800
            )
            assertEquals(expected.first to expected.second, out.width to out.height)
            assertEquals(DesktopScalingStrategy.INTEGER_SCALING, out.appliedStrategy)
            assertEquals(factor, out.appliedIntegerScale)
        }

        // Vibepollo Native DPI always streams 1:1 native/preset pixels regardless of integerScale
        val vibepolloDpi = DisplayResolutionCalculator.compute(
            preset = DisplayPreset.AUTO_MATCH_DISPLAY,
            aspectRatio = AspectRatioMode.FIT_TO_WINDOW,
            scalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
            integerScale = 3,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            panelWidth = 2880,
            panelHeight = 1800
        )
        assertEquals(2880 to 1800, vibepolloDpi.width to vibepolloDpi.height)
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, vibepolloDpi.appliedStrategy)
        assertEquals(1, vibepolloDpi.appliedIntegerScale)
        assertEquals("1:1 DPI", vibepolloDpi.scaleBadge)

        val gamingAuto = DisplayResolutionCalculator.compute(
            preset = DisplayPreset.AUTO_MATCH_DISPLAY,
            aspectRatio = AspectRatioMode.FIT_TO_WINDOW,
            scalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            integerScale = 3,
            inputMode = InputMode.GAMING_CAPTURED,
            panelWidth = 2880,
            panelHeight = 1800
        )
        assertEquals(2880 to 1800, gamingAuto.width to gamingAuto.height)
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, gamingAuto.appliedStrategy)
        assertEquals(1, gamingAuto.appliedIntegerScale)

        val gamingUltrawide = DisplayResolutionCalculator.compute(
            preset = DisplayPreset.QHD_1440P,
            aspectRatio = AspectRatioMode.RATIO_21_9,
            scalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            integerScale = 2,
            inputMode = InputMode.GAMING_CAPTURED,
            panelWidth = 2880,
            panelHeight = 1800
        )
        assertEquals(3440 to 1440, gamingUltrawide.width to gamingUltrawide.height)
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, gamingUltrawide.appliedStrategy)
        assertEquals(1, gamingUltrawide.appliedIntegerScale)
    }

    @Test
    fun `displayResolutionCalculator computes real-monitor dimensions for fixed presets across all aspect ratios`() {
        val cases = listOf(
            Triple(DisplayPreset.DESKTOP_1080P, AspectRatioMode.RATIO_16_9, 1920 to 1080),
            Triple(DisplayPreset.DESKTOP_1080P, AspectRatioMode.RATIO_16_10, 1728 to 1080),
            Triple(DisplayPreset.DESKTOP_1080P, AspectRatioMode.RATIO_4_3, 1440 to 1080),
            Triple(DisplayPreset.DESKTOP_1080P, AspectRatioMode.RATIO_21_9, 2560 to 1080),
            Triple(DisplayPreset.DESKTOP_1080P, AspectRatioMode.RATIO_32_9, 3840 to 1080),
            Triple(DisplayPreset.QHD_1440P, AspectRatioMode.RATIO_16_9, 2560 to 1440),
            Triple(DisplayPreset.QHD_1440P, AspectRatioMode.RATIO_16_10, 2304 to 1440),
            Triple(DisplayPreset.QHD_1440P, AspectRatioMode.RATIO_4_3, 1920 to 1440),
            Triple(DisplayPreset.QHD_1440P, AspectRatioMode.RATIO_21_9, 3440 to 1440),
            Triple(DisplayPreset.QHD_1440P, AspectRatioMode.RATIO_32_9, 5120 to 1440),
            Triple(DisplayPreset.UHD_4K, AspectRatioMode.RATIO_16_9, 3840 to 2160),
            Triple(DisplayPreset.UHD_4K, AspectRatioMode.RATIO_16_10, 3456 to 2160),
            Triple(DisplayPreset.UHD_4K, AspectRatioMode.RATIO_4_3, 2880 to 2160),
            Triple(DisplayPreset.UHD_4K, AspectRatioMode.RATIO_21_9, 5120 to 2160),
            Triple(DisplayPreset.UHD_4K, AspectRatioMode.RATIO_32_9, 7680 to 2160)
        )
        cases.forEach { (preset, ratio, expected) ->
            val out = DisplayResolutionCalculator.compute(
                preset = preset,
                aspectRatio = ratio,
                scalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
                integerScale = 1,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                panelWidth = 2880,
                panelHeight = 1800
            )
            assertEquals("Mismatch for $preset / $ratio", expected.first to expected.second, out.width to out.height)
        }
    }

    @Test
    fun `displayResolutionCalculator steps down integer scale on small windows without fractional blur`() {
        // 1000x700 @ 2x -> 500x350 is below 640x360, so steps down to 1x (1000x700)
        val steppedDown = DisplayResolutionCalculator.compute(
            preset = DisplayPreset.MATCH_WINDOW_SIZE,
            aspectRatio = AspectRatioMode.FIT_TO_WINDOW,
            scalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            integerScale = 2,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            panelWidth = 2880,
            panelHeight = 1800,
            windowWidth = 1000,
            windowHeight = 700
        )
        assertEquals(1000 to 700, steppedDown.width to steppedDown.height)
        assertEquals(1, steppedDown.appliedIntegerScale)

        // 1920x1200 @ 3x -> 640x400 meets 640x360 floor, stays at 3x
        val exact3x = DisplayResolutionCalculator.compute(
            preset = DisplayPreset.MATCH_WINDOW_SIZE,
            aspectRatio = AspectRatioMode.FIT_TO_WINDOW,
            scalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            integerScale = 3,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            panelWidth = 2880,
            panelHeight = 1800,
            windowWidth = 1920,
            windowHeight = 1200
        )
        assertEquals(640 to 400, exact3x.width to exact3x.height)
        assertEquals(3, exact3x.appliedIntegerScale)

        AspectRatioMode.entries.forEach { ratio ->
            val out = DisplayResolutionCalculator.compute(
                preset = DisplayPreset.MATCH_WINDOW_SIZE,
                aspectRatio = ratio,
                scalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
                integerScale = 3,
                inputMode = InputMode.DESKTOP_ABSOLUTE,
                panelWidth = 2880,
                panelHeight = 1800,
                windowWidth = 1000,
                windowHeight = 700
            )
            assertTrue("Width too small for $ratio: ${out.width}", out.width >= DisplayResolutionCalculator.MIN_WIDTH)
            assertTrue("Height too small for $ratio: ${out.height}", out.height >= DisplayResolutionCalculator.MIN_HEIGHT)
            assertEquals("Width not even for $ratio: ${out.width}", 0, out.width % 2)
            assertEquals("Height not even for $ratio: ${out.height}", 0, out.height % 2)
        }
    }

    @Test
    fun `preferences separate fullscreen and windowed scaling profiles and migrate rev_07 JSON cleanly`() {
        val rev07Json = """{"windowMode":"WINDOWED","videoScaleMode":"FILL","desktopUiScalePercent":150,"bitrateMbps":180}"""
        val decoded = DesktopPreferencesCodec.decode(rev07Json)
        assertTrue(decoded is DesktopResult.Success)
        val prefs = (decoded as DesktopResult.Success).value
        assertEquals(WindowMode.WINDOWED, prefs.windowMode)
        assertEquals(AspectRatioMode.FIT_TO_WINDOW, prefs.aspectRatio)
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, prefs.fullscreenScalingStrategy)
        assertEquals(1, prefs.fullscreenIntegerScale)
        assertEquals(DesktopScalingStrategy.INTEGER_SCALING, prefs.windowedScalingStrategy)
        assertEquals(1, prefs.windowedIntegerScale)
        assertEquals(180, prefs.bitrateMbps)

        val updatedFs = prefs.withScalingForWindowMode(
            WindowMode.BORDERLESS_FULLSCREEN,
            DesktopScalingStrategy.INTEGER_SCALING,
            2
        )
        assertEquals(DesktopScalingStrategy.INTEGER_SCALING, updatedFs.activeScalingStrategy(WindowMode.BORDERLESS_FULLSCREEN))
        assertEquals(2, updatedFs.activeIntegerScale(WindowMode.BORDERLESS_FULLSCREEN))
        assertEquals(1, updatedFs.activeIntegerScale(WindowMode.WINDOWED))

        val updatedWin = updatedFs.withScalingForWindowMode(
            WindowMode.WINDOWED,
            DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
            3
        )
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, updatedWin.activeScalingStrategy(WindowMode.WINDOWED))
        assertEquals(3, updatedWin.activeIntegerScale(WindowMode.WINDOWED))
        assertEquals(2, updatedWin.activeIntegerScale(WindowMode.EXCLUSIVE_FULLSCREEN))
    }

    @Test
    fun `findDpiServerCommandId matches Vibepollo SetDpi command names and rejects non-matches`() {
        val commands = listOf(
            ServerCommandEntry("0", "Launch Playnite"),
            ServerCommandEntry("1", "DPI 150%"),
            ServerCommandEntry("2", "DPI 125"),
            ServerCommandEntry("3", "Set DPI 175%"),
            ServerCommandEntry("4", "200% DPI"),
            ServerCommandEntry("5", "DPI 1500")
        )
        assertEquals(1, DisplayResolutionCalculator.findDpiServerCommandId(commands, 150))
        assertEquals(2, DisplayResolutionCalculator.findDpiServerCommandId(commands, 125))
        assertEquals(3, DisplayResolutionCalculator.findDpiServerCommandId(commands, 175))
        assertEquals(4, DisplayResolutionCalculator.findDpiServerCommandId(commands, 200))
        assertNull(DisplayResolutionCalculator.findDpiServerCommandId(commands, 225))
        assertNull(DisplayResolutionCalculator.findDpiServerCommandId(commands, 0))
    }

    @Test
    fun `withNativeDpiForWindowMode updates Fullscreen and Windowed independently and sanitizes invalid values`() {
        val prefs = DesktopPreferences(
            fullscreenScalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            windowedScalingStrategy = DesktopScalingStrategy.INTEGER_SCALING
        )
        val withFsDpi = prefs.withNativeDpiForWindowMode(WindowMode.BORDERLESS_FULLSCREEN, 150)
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, withFsDpi.fullscreenScalingStrategy)
        assertEquals(150, withFsDpi.activeNativeDpiPercent(WindowMode.BORDERLESS_FULLSCREEN))
        assertEquals(DesktopScalingStrategy.INTEGER_SCALING, withFsDpi.windowedScalingStrategy)
        assertEquals(0, withFsDpi.activeNativeDpiPercent(WindowMode.WINDOWED))

        val withWinInvalid = withFsDpi.withNativeDpiForWindowMode(WindowMode.WINDOWED, 137)
        assertEquals(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, withWinInvalid.windowedScalingStrategy)
        assertEquals(0, withWinInvalid.activeNativeDpiPercent(WindowMode.WINDOWED))
        assertEquals(150, withWinInvalid.activeNativeDpiPercent(WindowMode.EXCLUSIVE_FULLSCREEN))
    }

    @Test
    fun `displayResolutionCalculator preserves locked 32_9 aspect ratio when hitting 640x360 floor`() {
        val out = DisplayResolutionCalculator.compute(
            preset = DisplayPreset.MATCH_WINDOW_SIZE,
            aspectRatio = AspectRatioMode.RATIO_32_9,
            scalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
            integerScale = 1,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            panelWidth = 2880,
            panelHeight = 1800,
            windowWidth = 1000,
            windowHeight = 700
        )
        assertEquals(1280 to 360, out.width to out.height)
        assertEquals(0, out.width % 2)
        assertEquals(0, out.height % 2)
        assertEquals(32.0 / 9.0, out.width.toDouble() / out.height.toDouble(), 0.01)
    }
}
