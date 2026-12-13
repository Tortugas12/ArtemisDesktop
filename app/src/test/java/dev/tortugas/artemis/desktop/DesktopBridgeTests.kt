package dev.tortugas.artemis.desktop

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.limelight.KeyboardAccessibilityService
import com.limelight.computers.ComputerManagerListener
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.input.MouseButtonPacket
import dev.tortugas.artemis.desktop.bridge.ComputerServiceBridge
import dev.tortugas.artemis.desktop.bridge.DesktopSessionHost
import dev.tortugas.artemis.desktop.bridge.HardwareDeviceMonitor
import dev.tortugas.artemis.desktop.bridge.PointerDispatchHelper
import dev.tortugas.artemis.desktop.bridge.SystemKeyCaptureHelper
import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferencesCodec
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.InputMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.mockito.ArgumentMatchers
import org.mockito.Mockito
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import dev.tortugas.artemis.desktop.bridge.ApolloClipboardBridge
import com.limelight.LimeLog
import dev.tortugas.artemis.desktop.bridge.DesktopLogBuffer
import dev.tortugas.artemis.desktop.bridge.DesktopPrefsRepository
import dev.tortugas.artemis.desktop.bridge.DesktopSessionRegistry
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.AudioChannelConfig
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.VideoCodecPref
import dev.tortugas.artemis.desktop.domain.WindowMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class DesktopBridgeTests {

    @Test
    fun `clipboard sha256 produces deterministic distinct digests`() {
        val h1 = ApolloClipboardBridge.sha256("hello desktop")
        val h2 = ApolloClipboardBridge.sha256("hello desktop")
        val h3 = ApolloClipboardBridge.sha256("hello desktop!")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun `syncToLegacyPrefs writes Snapdragon X Elite defaults and disables mobile OSC`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DesktopPreferences(
            windowMode = WindowMode.WINDOWED,
            displayPreset = DisplayPreset.QHD_1440P,
            preferredRefreshRate = 120,
            videoCodec = VideoCodecPref.AV1,
            qualcommUllDecoder = true,
            hdr10BitEnabled = true,
            bitrateMbps = 220,
            audioConfig = AudioChannelConfig.SURROUND_51,
            clipboardSyncEnabled = true
        )

        DesktopPrefsRepository.syncToLegacyPrefs(context, prefs)
        val legacy = PreferenceManager.getDefaultSharedPreferences(context)

        assertEquals("2560x1440", legacy.getString("list_resolution", null))
        assertEquals("120", legacy.getString("list_fps", null))
        assertEquals(220_000, legacy.getInt("seekbar_bitrate_kbps", 0))
        assertEquals("forceav1", legacy.getString("video_format", null))
        assertEquals("51", legacy.getString("list_audio_config", null))
        assertTrue(legacy.getBoolean("checkbox_ultra_low_latency", false))
        assertTrue(legacy.getBoolean("checkbox_enable_hdr", false))
        assertTrue(legacy.getBoolean("checkbox_unlock_fps", false))
        assertTrue(legacy.getBoolean("checkbox_mouse_nav_buttons", false))
        assertFalse(legacy.getBoolean("checkbox_full_screen", true))
        assertFalse(legacy.getBoolean("checkbox_show_onscreen_controls", true))
        assertFalse(legacy.getBoolean("checkbox_enable_floating_button", true))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `computerServiceBridge waits for binder readiness before starting polling`() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dispatcher = StandardTestDispatcher(testScheduler)
        var prewarmed = false
        val mockBinder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)
        val bridge = ComputerServiceBridge(
            context = context,
            scope = this,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            prewarmCrypto = { prewarmed = true }
        )

        bridge.bindAndStart()
        bridge.onServiceBinderConnected(mockBinder)
        advanceUntilIdle()

        val inOrder = Mockito.inOrder(mockBinder)
        inOrder.verify(mockBinder).waitForReady()
        inOrder.verify(mockBinder).startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))
        assertTrue(prewarmed)
        assertTrue(bridge.state.value.isScanning)
        bridge.stopAndUnbind()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `computerServiceBridge stopAndUnbind cancels pending waitForReady without calling startPolling`() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mockBinder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)
        val bridge = ComputerServiceBridge(
            context = context,
            scope = this,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            prewarmCrypto = { }
        )

        bridge.bindAndStart()
        bridge.onServiceBinderConnected(mockBinder)
        bridge.stopAndUnbind()
        advanceUntilIdle()

        Mockito.verify(mockBinder, Mockito.never())
            .startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))
        assertFalse(bridge.state.value.isScanning)
    }

    @Test
    fun `desktop preferences codec round-trips all serializable enums cleanly`() {
        val original = DesktopPreferences(
            windowMode = WindowMode.EXCLUSIVE_FULLSCREEN,
            displayPreset = DisplayPreset.UHD_4K,
            defaultDesktopAppMode = InputMode.DESKTOP_ABSOLUTE,
            defaultGameMode = InputMode.GAMING_CAPTURED,
            videoCodec = VideoCodecPref.HEVC,
            audioConfig = AudioChannelConfig.SURROUND_71
        )
        val encoded = DesktopPreferencesCodec.encode(original)
        val decoded = DesktopPreferencesCodec.decode(encoded)
        assertTrue(decoded is DesktopResult.Success)
        assertEquals(original, (decoded as DesktopResult.Success).value)
    }

    @Test
    fun `saveWindowResolutionForNextLaunch clamps odd dimensions to even and enforces minimum 640x360`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val legacy = PreferenceManager.getDefaultSharedPreferences(context)

        val clamped = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(context, 1921, 1081)
        assertEquals(1920 to 1080, clamped)
        assertEquals("1920x1080", legacy.getString("list_resolution", null))

        val minimum = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(context, 320, 200)
        assertEquals(640 to 360, minimum)
        assertEquals("640x360", legacy.getString("list_resolution", null))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `computerServiceBridge cancelPairing no-ops when idle and restarts polling when active`() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mockBinder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)
        val details = ComputerDetails().apply {
            uuid = "host-1"
            name = "Vibepollo PC"
            activeAddress = ComputerDetails.AddressTuple("192.168.1.50", 47989)
        }
        Mockito.`when`(mockBinder.getComputer("host-1")).thenReturn(details)

        val bridge = ComputerServiceBridge(
            context = context,
            scope = this,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            prewarmCrypto = { }
        )

        // Safe no-op when idle and unbound
        bridge.cancelPairing()
        assertFalse(bridge.state.value.isScanning)

        bridge.bindAndStart()
        bridge.onServiceBinderConnected(mockBinder)
        advanceUntilIdle()
        Mockito.verify(mockBinder, Mockito.times(1)).startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))

        // Safe no-op when bound & polling but no pairing job is active
        bridge.cancelPairing()
        Mockito.verify(mockBinder, Mockito.times(1)).startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))

        var callbackInvoked = false
        bridge.pairHost("host-1", "1234", null) { callbackInvoked = true }
        runCurrent()

        Mockito.verify(mockBinder, Mockito.times(1)).stopPolling()
        assertFalse(bridge.state.value.isScanning)

        bridge.cancelPairing()
        advanceUntilIdle()

        Mockito.verify(mockBinder, Mockito.times(2)).startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))
        assertTrue(bridge.state.value.isScanning)
        assertFalse(callbackInvoked)
        bridge.stopAndUnbind()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `computerServiceBridge launchApp adds FLAG_ACTIVITY_NEW_TASK and refreshSelectedHostState invalidates selected host`() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mockBinder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)
        val details = ComputerDetails().apply {
            uuid = "host-1"
            name = "Vibepollo PC"
            pairState = com.limelight.nvstream.http.PairingManager.PairState.PAIRED
            activeAddress = ComputerDetails.AddressTuple("192.168.1.50", 47989)
            httpsPort = 47984
        }
        Mockito.`when`(mockBinder.uniqueId).thenReturn("0123456789abcdef")
        Mockito.`when`(mockBinder.getComputer("host-1")).thenReturn(details)

        var capturedVd: Boolean? = null
        val bridge = ComputerServiceBridge(
            context = activity,
            scope = this,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            prewarmCrypto = { },
            createStartIntent = { act, _, _, _, vd ->
                capturedVd = vd
                Intent(act, com.limelight.Game::class.java)
            }
        )

        // Safe no-op before binding / host selection
        bridge.refreshSelectedHostState()
        Mockito.verify(mockBinder, Mockito.never()).invalidateStateForComputer(ArgumentMatchers.anyString())

        bridge.bindAndStart()
        bridge.onServiceBinderConnected(mockBinder)
        advanceUntilIdle()

        bridge.selectHost("host-1")
        bridge.refreshSelectedHostState()
        advanceUntilIdle()
        Mockito.verify(mockBinder, Mockito.times(1)).invalidateStateForComputer("host-1")

        val app = AppEntry(appId = 101, name = "Desktop", hostUuid = "host-1")
        val prefs = DesktopPreferences().withAppDefaults(
            app = app,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            targetWindowMode = WindowMode.WINDOWED,
            virtualDisplay = true
        )
        val res = bridge.launchApp(activity, app, prefs)
        assertTrue(res is DesktopResult.Success)

        val launched = Shadows.shadowOf(activity).nextStartedActivity
        assertEquals(true, capturedVd)
        assertTrue((launched.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertEquals(InputMode.DESKTOP_ABSOLUTE.name, launched.getStringExtra(DesktopSessionHost.EXTRA_DESKTOP_MODE))
        assertEquals(WindowMode.WINDOWED.name, launched.getStringExtra(DesktopSessionHost.EXTRA_WINDOW_MODE))

        bridge.stopAndUnbind()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `computerServiceBridge quitRunningApp clears running state on success and surfaces error on failure`() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mockBinder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)
        val details = ComputerDetails().apply {
            uuid = "host-1"
            name = "Vibepollo PC"
            pairState = com.limelight.nvstream.http.PairingManager.PairState.PAIRED
            state = ComputerDetails.State.ONLINE
            activeAddress = ComputerDetails.AddressTuple("192.168.1.50", 47989)
            httpsPort = 47984
            runningGameId = 101
            rawAppList = "<root status_code=\"200\"><App><ID>101</ID><AppTitle>Desktop</AppTitle></App></root>"
        }
        Mockito.`when`(mockBinder.uniqueId).thenReturn("0123456789abcdef")
        Mockito.`when`(mockBinder.getComputer("host-1")).thenReturn(details)

        var shouldFail = false
        val bridge = ComputerServiceBridge(
            context = activity,
            scope = this,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            prewarmCrypto = { },
            quitAppOp = { _, _, _ ->
                if (shouldFail) DesktopResult.Failure(DesktopError.UserActionable("Owned by another client"))
                else DesktopResult.Success(Unit)
            }
        )

        bridge.bindAndStart()
        bridge.onServiceBinderConnected(mockBinder)
        advanceUntilIdle()

        // Seed host details via reflection-free path: test failure first
        val upsert = ComputerServiceBridge::class.java.getDeclaredMethod("upsertComputerDetails", ComputerDetails::class.java)
        upsert.isAccessible = true
        upsert.invoke(bridge, details)
        assertEquals(101, bridge.state.value.hosts.first().runningAppId)
        assertTrue(bridge.state.value.appsByHost["host-1"]?.first()?.isRunning == true)

        shouldFail = true
        bridge.quitRunningApp("host-1")
        advanceUntilIdle()
        assertFalse(bridge.state.value.isQuittingSession)
        assertTrue(bridge.state.value.error is DesktopError.UserActionable)
        assertEquals(101, bridge.state.value.hosts.first().runningAppId)

        shouldFail = false
        bridge.quitRunningApp("host-1")
        advanceUntilIdle()
        assertFalse(bridge.state.value.isQuittingSession)
        assertEquals(null, bridge.state.value.error)
        assertEquals(0, bridge.state.value.hosts.first().runningAppId)
        assertFalse(bridge.state.value.appsByHost["host-1"]?.first()?.isRunning == true)

        bridge.stopAndUnbind()
    }

    @Test
    fun `saveWindowResolutionForNextLaunch with commitSync persists immediately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (w, h) = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(context, 1921, 1081, commitSync = true)
        assertEquals(1920, w)
        assertEquals(1080, h)
        val saved = PreferenceManager.getDefaultSharedPreferences(context).getString("list_resolution", null)
        assertEquals("1920x1080", saved)
    }

    @Test
    fun `desktopLogBuffer captures LimeLog entries enforces capacity and clears`() {
        DesktopLogBuffer.clear()
        DesktopLogBuffer.install()
        LimeLog.info("rev_03 test info entry")
        LimeLog.warning("rev_03 test warn entry")
        val entries = DesktopLogBuffer.entries.value
        assertTrue(entries.any { it.level == "INFO" && it.message.contains("rev_03 test info entry") })
        assertTrue(entries.any { it.level == "WARNING" && it.message.contains("rev_03 test warn entry") })
        assertTrue(DesktopLogBuffer.formatAll().contains("rev_03 test warn entry"))

        for (i in 0..(DesktopLogBuffer.MAX_ENTRIES + 10)) {
            DesktopLogBuffer.append(dev.tortugas.artemis.desktop.bridge.DesktopLogEntry(i.toLong(), "INFO", "msg-$i"))
        }
        assertEquals(DesktopLogBuffer.MAX_ENTRIES, DesktopLogBuffer.entries.value.size)
        DesktopLogBuffer.clear()
        assertTrue(DesktopLogBuffer.entries.value.isEmpty())
    }

    @Test
    fun `desktopLogBuffer filters routine poll INFO noise while preserving null-address and warnings`() {
        DesktopLogBuffer.clear()
        DesktopLogBuffer.install()
        LimeLog.info("Starting parallel poll for Robs_Desktop (192.168.50.40)")
        LimeLog.info("Parallel poll for Robs_Desktop returned address: 192.168.50.40:47989")
        LimeLog.info("Parallel poll for null returned address: null")
        LimeLog.warning("Parallel poll for Robs_Desktop returned address: 192.168.50.40:47989")

        val entries = DesktopLogBuffer.entries.value
        assertFalse(entries.any { it.message.contains("Starting parallel poll for Robs_Desktop") })
        assertFalse(entries.any { it.level == "INFO" && it.message.contains("192.168.50.40:47989") })
        assertTrue(entries.any { it.level == "INFO" && it.message == "Parallel poll for null returned address: null" })
        assertTrue(entries.any { it.level == "WARNING" && it.message.contains("192.168.50.40:47989") })
        DesktopLogBuffer.clear()
    }

    @Test
    fun `desktopSessionRegistry refCounts overlapping sessions and clamps detach`() {
        DesktopSessionRegistry.resetForTest()
        assertFalse(DesktopSessionRegistry.isSessionActive.value)

        DesktopSessionRegistry.onSessionAttached()
        assertTrue(DesktopSessionRegistry.isSessionActive.value)

        DesktopSessionRegistry.onSessionAttached()
        DesktopSessionRegistry.onSessionDetached()
        assertTrue(DesktopSessionRegistry.isSessionActive.value)

        DesktopSessionRegistry.onSessionDetached()
        assertFalse(DesktopSessionRegistry.isSessionActive.value)

        // Extra detach must clamp at 0 and not underflow
        DesktopSessionRegistry.onSessionDetached()
        assertFalse(DesktopSessionRegistry.isSessionActive.value)
        DesktopSessionRegistry.onSessionAttached()
        assertTrue(DesktopSessionRegistry.isSessionActive.value)
        DesktopSessionRegistry.resetForTest()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `computerServiceBridge setPollingPaused stops polling keeps binder usable and blocks binder reconnect start`() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mockBinder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)

        val bridge = ComputerServiceBridge(
            context = context,
            scope = this,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            prewarmCrypto = { }
        )

        bridge.setPollingPaused(true)
        bridge.bindAndStart()
        bridge.onServiceBinderConnected(mockBinder)
        advanceUntilIdle()

        // Binder connected while paused must not start polling
        Mockito.verify(mockBinder, Mockito.never()).startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))
        assertFalse(bridge.state.value.isScanning)

        // Unpausing starts polling
        bridge.setPollingPaused(false)
        Mockito.verify(mockBinder, Mockito.times(1)).startPolling(ArgumentMatchers.any(ComputerManagerListener::class.java))
        assertTrue(bridge.state.value.isScanning)

        // Pausing stops polling while keeping binder usable
        bridge.setPollingPaused(true)
        Mockito.verify(mockBinder, Mockito.times(1)).stopPolling()
        assertFalse(bridge.state.value.isScanning)

        bridge.selectHost("host-1")
        bridge.refreshSelectedHostState()
        advanceUntilIdle()
        Mockito.verify(mockBinder, Mockito.times(1)).invalidateStateForComputer("host-1")

        bridge.stopAndUnbind()
    }

    @Test
    fun `systemKeyCaptureHelper detects enabled keyboard accessibility service across full and short component formats`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val resolver = context.contentResolver
        val component = ComponentName(context, KeyboardAccessibilityService::class.java)

        Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        assertFalse(SystemKeyCaptureHelper.isKeyboardServiceEnabled(context))

        Settings.Secure.putString(
            resolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.example.other/com.example.other.OtherService"
        )
        assertFalse(SystemKeyCaptureHelper.isKeyboardServiceEnabled(context))

        Settings.Secure.putString(
            resolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.example.other/com.example.other.OtherService:${component.flattenToString()}"
        )
        assertTrue(SystemKeyCaptureHelper.isKeyboardServiceEnabled(context))

        Settings.Secure.putString(
            resolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            component.flattenToShortString()
        )
        assertTrue(SystemKeyCaptureHelper.isKeyboardServiceEnabled(context))
    }

    @Test
    fun `pointerDispatchHelper tracks button transitions, dispatches two-finger swipes, and clears state on reset`() {
        val conn = Mockito.mock(NvConnection::class.java)
        val helper = PointerDispatchHelper()

        // Left Down -> Right Down -> Left Up
        helper.dispatchButtons(conn, MotionEvent.BUTTON_PRIMARY)
        helper.dispatchButtons(conn, MotionEvent.BUTTON_PRIMARY or MotionEvent.BUTTON_SECONDARY)
        helper.dispatchButtons(conn, MotionEvent.BUTTON_SECONDARY)

        val inOrder = Mockito.inOrder(conn)
        inOrder.verify(conn).sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT)
        inOrder.verify(conn).sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT)
        inOrder.verify(conn).sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT)

        // reset() clears lastButtonState so re-pressing Left after reconnect emits Left Down again
        helper.reset()
        helper.dispatchButtons(conn, MotionEvent.BUTTON_PRIMARY)
        Mockito.verify(conn, Mockito.times(2)).sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT)

        // Two-finger swipe emits high-res scroll honoring naturalScroll and resets cleanly on ACTION_UP / reset()
        val prefsNatural = DesktopPreferences(naturalScroll = true)
        val down = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        val move1 = MotionEvent.obtain(0L, 20L, MotionEvent.ACTION_MOVE, 100f, 110f, 0)
        val up = MotionEvent.obtain(0L, 30L, MotionEvent.ACTION_UP, 100f, 110f, 0)
        try {
            helper.dispatchTwoFingerSwipe(conn, down, prefsNatural, displayDensity = 2f)
            helper.dispatchTwoFingerSwipe(conn, move1, prefsNatural, displayDensity = 2f)
            // dy = +10, density = 2 -> (10 / 2) * 12 = +60
            Mockito.verify(conn).sendMouseHighResScroll(60.toShort())

            helper.dispatchTwoFingerSwipe(conn, up, prefsNatural, displayDensity = 2f)
            helper.reset()

            // After ACTION_UP / reset(), next move at distant coords re-anchors without jumping
            val moveAfterReset = MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_MOVE, 500f, 500f, 0)
            try {
                helper.dispatchTwoFingerSwipe(conn, moveAfterReset, prefsNatural, displayDensity = 2f)
                Mockito.verifyNoMoreInteractions(conn)
            } finally {
                moveAfterReset.recycle()
            }
        } finally {
            down.recycle()
            move1.recycle()
            up.recycle()
        }
    }

    @Test
    fun `hardwareDeviceMonitor detects source changes and clears hot-path cache on refreshDevices and stop`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val monitor = HardwareDeviceMonitor(context)
        monitor.start()

        val keyEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A).apply {
            source = InputDevice.SOURCE_KEYBOARD
        }
        monitor.reportInputEvent(keyEvent)
        assertEquals(ActiveInputSource.KEYBOARD, monitor.state.value.activeSource)

        monitor.refreshDevices()

        val mouseEvent = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_HOVER_MOVE, 10f, 10f, 0).apply {
            source = InputDevice.SOURCE_MOUSE
        }
        try {
            monitor.reportInputEvent(mouseEvent)
            assertEquals(ActiveInputSource.MOUSE, monitor.state.value.activeSource)

            // Same event hits fast-path cache without changing state; stop() resets cache cleanly
            monitor.stop()
            monitor.reportInputEvent(keyEvent)
            assertEquals(ActiveInputSource.KEYBOARD, monitor.state.value.activeSource)
        } finally {
            mouseEvent.recycle()
        }
    }

    @Test
    fun `pointerDispatchHelper dispatchCaptured isolates ACTION_SCROLL without calling sendMouseMove`() {
        val conn = Mockito.mock(NvConnection::class.java)
        val helper = PointerDispatchHelper()
        val prefs = DesktopPreferences(trackpadSensitivity = 1.0f)

        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            x = 123f
            y = 456f
            setAxisValue(MotionEvent.AXIS_VSCROLL, 1.5f)
            setAxisValue(MotionEvent.AXIS_HSCROLL, -0.5f)
        })
        val scrollEvent = MotionEvent.obtain(
            0L, 10L, MotionEvent.ACTION_SCROLL, 1, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE_RELATIVE, 0
        )
        try {
            helper.dispatchCaptured(conn, scrollEvent, prefs, displayDensity = 1f)
            Mockito.verify(conn, Mockito.never()).sendMouseMove(ArgumentMatchers.anyShort(), ArgumentMatchers.anyShort())
            Mockito.verify(conn).sendMouseHighResScroll(180.toShort())
            Mockito.verify(conn).sendMouseHighResHScroll((-60).toShort())
            Mockito.verifyNoMoreInteractions(conn)
        } finally {
            scrollEvent.recycle()
        }
    }

    @Test
    fun `systemKeyCaptureHelper isKeyboardServiceConnected reflects live service state`() {
        val previous = KeyboardAccessibilityService.isServiceConnected
        try {
            KeyboardAccessibilityService.isServiceConnected = false
            assertFalse(SystemKeyCaptureHelper.isKeyboardServiceConnected())

            KeyboardAccessibilityService.isServiceConnected = true
            assertTrue(SystemKeyCaptureHelper.isKeyboardServiceConnected())
        } finally {
            KeyboardAccessibilityService.isServiceConnected = previous
        }
    }

    @Test
    fun `syncToLegacyPrefs applies per-window-mode scaling only in Desktop Mode and locks legacy video scale mode to fit`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DesktopPreferences(
            displayPreset = DisplayPreset.QHD_1440P,
            aspectRatio = AspectRatioMode.RATIO_21_9,
            fullscreenScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
            fullscreenIntegerScale = 2,
            windowedScalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            windowedIntegerScale = 2
        )

        val legacy = PreferenceManager.getDefaultSharedPreferences(context)

        // Fullscreen Desktop -> VIBEPOLLO_NATIVE_DPI (1:1 -> 3440x1440)
        DesktopPrefsRepository.syncToLegacyPrefs(
            context,
            prefs,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            windowMode = WindowMode.BORDERLESS_FULLSCREEN
        )
        assertEquals("3440x1440", legacy.getString("list_resolution", null))
        assertEquals("fit", legacy.getString("list_video_scale_mode", null))

        // Windowed Desktop -> INTEGER_SCALING 2x (1720x720)
        DesktopPrefsRepository.syncToLegacyPrefs(
            context,
            prefs,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            windowMode = WindowMode.WINDOWED
        )
        assertEquals("1720x720", legacy.getString("list_resolution", null))
        assertEquals("fit", legacy.getString("list_video_scale_mode", null))

        // Gaming Mode -> always 1:1 preset (3440x1440) even in Windowed mode
        DesktopPrefsRepository.syncToLegacyPrefs(
            context,
            prefs,
            inputMode = InputMode.GAMING_CAPTURED,
            windowMode = WindowMode.WINDOWED
        )
        assertEquals("3440x1440", legacy.getString("list_resolution", null))
        assertEquals("fit", legacy.getString("list_video_scale_mode", null))
    }

    @Test
    fun `desktopSessionHost structured perf updates gate on statsHudVisible and toggle decoder telemetry`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val mockGame = Mockito.mock(com.limelight.Game::class.java)
        Mockito.`when`(mockGame.applicationContext).thenReturn(context)
        Mockito.`when`(mockGame.getSystemService(Context.CLIPBOARD_SERVICE))
            .thenReturn(context.getSystemService(Context.CLIPBOARD_SERVICE))
        Mockito.`when`(mockGame.getSystemService(Context.INPUT_SERVICE))
            .thenReturn(context.getSystemService(Context.INPUT_SERVICE))
        Mockito.`when`(mockGame.streamWidth).thenReturn(2560)
        Mockito.`when`(mockGame.streamHeight).thenReturn(1440)

        val host = DesktopSessionHost(mockGame)

        // Hidden HUD -> early-return without mutating stats
        host.onStructuredPerfUpdate(fps = 119.6f, decodeLatencyMs = 2.4f, width = 2560, height = 1440)
        assertFalse(host.hudState.value.statsHudVisible)
        assertEquals(0, host.hudState.value.stats.fps)
        assertEquals("", host.hudState.value.stats.resolutionLabel)

        // Toggle HUD on -> enables decoder telemetry and accepts structured updates
        host.onToggleStatsHud()
        Mockito.verify(mockGame).setDesktopPerfStatsEnabled(true)
        assertTrue(host.hudState.value.statsHudVisible)

        host.onStructuredPerfUpdate(fps = 119.6f, decodeLatencyMs = 2.4f, width = 2880, height = 1800)
        assertEquals(119, host.hudState.value.stats.fps)
        assertEquals(2.4f, host.hudState.value.stats.decodeLatencyMs, 0.001f)
        assertEquals("2880x1800", host.hudState.value.stats.resolutionLabel)

        // Fallback to game.streamWidth/Height when width/height <= 0
        host.onStructuredPerfUpdate(fps = 60.0f, decodeLatencyMs = 4.1f, width = 0, height = 0)
        assertEquals(60, host.hudState.value.stats.fps)
        assertEquals("2560x1440", host.hudState.value.stats.resolutionLabel)

        // Detach disables decoder telemetry cleanly
        host.detach()
        Mockito.verify(mockGame).setDesktopPerfStatsEnabled(false)
    }

    @Test
    fun `displayResolutionCalculator computes wider resize dimensions when content root expands past 16x9`() {
        val expanded = dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator.compute(
            preset = DisplayPreset.MATCH_WINDOW_SIZE,
            aspectRatio = AspectRatioMode.FIT_TO_WINDOW,
            scalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
            integerScale = 1,
            inputMode = InputMode.DESKTOP_ABSOLUTE,
            panelWidth = 2880,
            panelHeight = 1800,
            windowWidth = 2400,
            windowHeight = 1000
        )
        assertEquals(2400 to 1000, expanded.width to expanded.height)
    }

    @Test
    fun `clipboard sha256 normalizes CRLF to LF for cross-platform echo prevention`() {
        val windowsText = "line1\r\nline2\r\nline3"
        val unixText = "line1\nline2\nline3"
        assertEquals(ApolloClipboardBridge.sha256(unixText), ApolloClipboardBridge.sha256(windowsText))
    }

    @Test
    fun `pointerDispatchHelper dispatchCaptured isolates SOURCE_TOUCHPAD ACTION_SCROLL before touchpad tracking`() {
        val conn = Mockito.mock(NvConnection::class.java)
        val helper = PointerDispatchHelper()
        val prefs = DesktopPreferences(trackpadSensitivity = 1.0f)

        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_FINGER
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            x = 200f
            y = 300f
            setAxisValue(MotionEvent.AXIS_VSCROLL, 1.0f)
            setAxisValue(MotionEvent.AXIS_HSCROLL, -0.5f)
        })
        val touchpadScroll = MotionEvent.obtain(
            0L, 10L, MotionEvent.ACTION_SCROLL, 1, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHPAD, 0
        )
        try {
            helper.dispatchCaptured(conn, touchpadScroll, prefs, displayDensity = 1f)
            Mockito.verify(conn, Mockito.never()).sendMouseMove(ArgumentMatchers.anyShort(), ArgumentMatchers.anyShort())
            Mockito.verify(conn).sendMouseHighResScroll(120.toShort())
            Mockito.verify(conn).sendMouseHighResHScroll((-60).toShort())
            Mockito.verifyNoMoreInteractions(conn)
        } finally {
            touchpadScroll.recycle()
        }
    }

    @Test
    fun `pointerDispatchHelper dispatchCaptured accumulates sub-pixel relative mouse deltas across events`() {
        val conn = Mockito.mock(NvConnection::class.java)
        val helper = PointerDispatchHelper()
        val prefs = DesktopPreferences(trackpadSensitivity = 1.0f)

        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords1 = arrayOf(MotionEvent.PointerCoords().apply {
            setAxisValue(MotionEvent.AXIS_RELATIVE_X, 0.6f)
            setAxisValue(MotionEvent.AXIS_RELATIVE_Y, 0.6f)
        })
        val coords2 = arrayOf(MotionEvent.PointerCoords().apply {
            setAxisValue(MotionEvent.AXIS_RELATIVE_X, 0.6f)
            setAxisValue(MotionEvent.AXIS_RELATIVE_Y, 0.6f)
        })
        val move1 = MotionEvent.obtain(
            0L, 10L, MotionEvent.ACTION_MOVE, 1, props, coords1,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE_RELATIVE, 0
        )
        val move2 = MotionEvent.obtain(
            0L, 20L, MotionEvent.ACTION_MOVE, 1, props, coords2,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE_RELATIVE, 0
        )
        try {
            // First 0.6f delta stays in remainder (0 emitted)
            helper.dispatchCaptured(conn, move1, prefs, displayDensity = 1f)
            Mockito.verify(conn, Mockito.never()).sendMouseMove(ArgumentMatchers.anyShort(), ArgumentMatchers.anyShort())

            // Second 0.6f delta carries to 1.2f -> emits (1, 1), leaves 0.2f remainder
            helper.dispatchCaptured(conn, move2, prefs, displayDensity = 1f)
            Mockito.verify(conn, Mockito.times(1)).sendMouseMove(1.toShort(), 1.toShort())
        } finally {
            move1.recycle()
            move2.recycle()
        }
    }

    @Test
    fun `syncToLegacyPrefs disables legacy smart clipboard sync and honors windowMode and fpsOverride`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DesktopPreferences(
            windowMode = WindowMode.WINDOWED,
            preferredRefreshRate = 60,
            clipboardSyncEnabled = true
        )

        DesktopPrefsRepository.syncToLegacyPrefs(
            context,
            prefs,
            windowMode = WindowMode.BORDERLESS_FULLSCREEN,
            fpsOverride = 120
        )
        val legacy = PreferenceManager.getDefaultSharedPreferences(context)
        assertFalse(legacy.getBoolean("checkbox_smart_clipboard_sync", true))
        assertTrue(legacy.getBoolean("checkbox_full_screen", false))
        assertEquals("120", legacy.getString("list_fps", null))
        assertTrue(legacy.getBoolean("checkbox_unlock_fps", false))
    }
}
