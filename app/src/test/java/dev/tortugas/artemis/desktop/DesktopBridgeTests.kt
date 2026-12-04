package dev.tortugas.artemis.desktop

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.limelight.computers.ComputerManagerListener
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
import dev.tortugas.artemis.desktop.bridge.ComputerServiceBridge
import dev.tortugas.artemis.desktop.bridge.DesktopSessionHost
import dev.tortugas.artemis.desktop.domain.AppEntry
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
        Mockito.verify(mockBinder, Mockito.times(1)).invalidateStateForComputer("host-1")

        bridge.stopAndUnbind()
    }
}
