package dev.tortugas.artemis.desktop.ui

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.limelight.LimeLog
import com.limelight.R
import dev.tortugas.artemis.desktop.bridge.ComputerServiceBridge
import dev.tortugas.artemis.desktop.bridge.DesktopLogBuffer
import dev.tortugas.artemis.desktop.bridge.DesktopPrefsRepository
import dev.tortugas.artemis.desktop.bridge.DesktopSessionRegistry
import dev.tortugas.artemis.desktop.bridge.HardwareDeviceMonitor
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.theme.ArtemisDesktopTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class DesktopMainActivity : ComponentActivity() {
    private lateinit var prefsRepo: DesktopPrefsRepository
    private lateinit var deviceMonitor: HardwareDeviceMonitor
    private lateinit var computerBridge: ComputerServiceBridge

    private var showSettingsModal by mutableStateOf(false)
    private var showDiagnosticsModal by mutableStateOf(false)
    private var showLogsModal by mutableStateOf(false)
    private var showAddHostModal by mutableStateOf(false)
    private var pairingHost by mutableStateOf<HostSummary?>(null)
    private var modalBusy by mutableStateOf(false)
    private var modalError by mutableStateOf<DesktopError?>(null)
    private val searchFocusRequester = FocusRequester()
    private var lastHostRefreshMs = 0L
    private var sessionObserverJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DesktopLogBuffer.install()
        PreferenceManager.setDefaultValues(this, R.xml.preferences, false)
        prefsRepo = DesktopPrefsRepository.getInstance(this)
        deviceMonitor = HardwareDeviceMonitor(this)
        computerBridge = ComputerServiceBridge(this, lifecycleScope)

        setContent {
            val libraryState by computerBridge.state.collectAsState()
            val devicesState by deviceMonitor.state.collectAsState()
            val prefs by prefsRepo.preferences.collectAsState()
            val settingsNotice by prefsRepo.lastLoadError.collectAsState()
            var searchQuery by remember { mutableStateOf("") }

            ArtemisDesktopTheme {
                BackHandler(enabled = showSettingsModal || showDiagnosticsModal || showLogsModal || showAddHostModal || pairingHost != null) {
                    closeTopModal()
                }
                LibraryScreen(
                    libraryState = settingsNotice?.let { libraryState.copy(error = DesktopError.UserActionable(it)) } ?: libraryState,
                    devicesState = devicesState,
                    prefs = prefs,
                    searchQuery = searchQuery,
                    searchFocusRequester = searchFocusRequester,
                    onSearchQueryChange = { searchQuery = it },
                    onSelectHost = { computerBridge.selectHost(it.uuid) },
                    onRefreshHost = { computerBridge.refreshApps(it.uuid) },
                    onPairHost = { host -> modalError = null; pairingHost = host },
                    onWakeHost = { computerBridge.wakeHost(it.uuid) },
                    onOpenAddHost = { modalError = null; showAddHostModal = true },
                    onOpenSettings = { showSettingsModal = true },
                    onOpenDiagnostics = { showDiagnosticsModal = true },
                    onOpenLogs = { showLogsModal = true },
                    onLaunchApp = { app, modeHint, winOverride, vdOverride ->
                        computerBridge.launchApp(this, app, prefs, modeHint, winOverride, virtualDisplayOverride = vdOverride)
                    },
                    onQuitRunningApp = { computerBridge.quitRunningApp(it.uuid) },
                    onSaveAppDefaults = { app, inputMode, targetWindowMode, virtualDisplay ->
                        prefsRepo.update { current ->
                            current.withAppDefaults(app, inputMode, targetWindowMode, virtualDisplay)
                        }
                    },
                    onCycleAppMode = { app -> prefsRepo.update { it.cycleAppModeOverride(app) } },
                    onDismissError = { prefsRepo.clearLoadError(); computerBridge.clearError() }
                )

                if (showAddHostModal) {
                    AddHostDialog(
                        busy = modalBusy,
                        error = modalError,
                        onAddHost = { addr ->
                            modalBusy = true; modalError = null
                            computerBridge.addManualHost(addr) { res ->
                                modalBusy = false
                                when (res) {
                                    is DesktopResult.Success -> showAddHostModal = false
                                    is DesktopResult.Failure -> modalError = res.error
                                }
                            }
                        },
                        onDismiss = { if (!modalBusy) showAddHostModal = false }
                    )
                }

                pairingHost?.let { host ->
                    PairingDialog(
                        host = host,
                        busy = modalBusy,
                        error = modalError,
                        onPair = { pin, passphrase ->
                            modalBusy = true; modalError = null
                            computerBridge.pairHost(host.uuid, pin, passphrase) { res ->
                                modalBusy = false
                                when (res) {
                                    is DesktopResult.Success -> pairingHost = null
                                    is DesktopResult.Failure -> modalError = res.error
                                }
                            }
                        },
                        onCancelPairing = { computerBridge.cancelPairing(); modalBusy = false },
                        onDismiss = { computerBridge.cancelPairing(); modalBusy = false; modalError = null; pairingHost = null }
                    )
                }

                if (showDiagnosticsModal) {
                    val selectedHost = libraryState.hosts.firstOrNull { it.uuid == libraryState.selectedHostUuid }
                    DiagnosticsModal(selectedHost = selectedHost, prefs = prefs, devicesState = devicesState, onDismiss = { showDiagnosticsModal = false })
                }
                if (showLogsModal) {
                    LogsModal(onDismiss = { showLogsModal = false })
                }
                if (showSettingsModal) {
                    SettingsModal(
                        prefs = prefs,
                        devices = devicesState,
                        onUpdatePrefs = { next -> prefsRepo.update { next } },
                        onResetTabDefaults = { tab -> resetTabToDefaults(tab) },
                        onDismiss = { showSettingsModal = false }
                    )
                }
            }
        }
    }

    private fun resetTabToDefaults(tab: SettingsTab) {
        val def = DesktopPreferences.snapdragonDefaults()
        prefsRepo.update { cur ->
            when (tab) {
                SettingsTab.DISPLAY -> cur.copy(
                    windowMode = def.windowMode, useVirtualDisplay = def.useVirtualDisplay,
                    displayPreset = def.displayPreset, preferredRefreshRate = def.preferredRefreshRate,
                    aspectRatio = def.aspectRatio,
                    fullscreenScalingStrategy = def.fullscreenScalingStrategy,
                    fullscreenIntegerScale = def.fullscreenIntegerScale,
                    fullscreenNativeDpiPercent = def.fullscreenNativeDpiPercent,
                    windowedScalingStrategy = def.windowedScalingStrategy,
                    windowedIntegerScale = def.windowedIntegerScale,
                    windowedNativeDpiPercent = def.windowedNativeDpiPercent,
                    autoResizeOnWindowChange = def.autoResizeOnWindowChange
                )
                SettingsTab.INPUT -> cur.copy(
                    defaultDesktopAppMode = def.defaultDesktopAppMode, defaultGameMode = def.defaultGameMode,
                    trackpadSensitivity = def.trackpadSensitivity, naturalScroll = def.naturalScroll,
                    cursorBehavior = def.cursorBehavior, clickToRecapturePointer = def.clickToRecapturePointer,
                    captureSystemKeysInGaming = def.captureSystemKeysInGaming,
                    gamepadRumbleEnabled = def.gamepadRumbleEnabled, multiControllerEnabled = def.multiControllerEnabled
                )
                SettingsTab.VIDEO -> cur.copy(
                    videoCodec = def.videoCodec, qualcommUllDecoder = def.qualcommUllDecoder,
                    hdr10BitEnabled = def.hdr10BitEnabled, bitrateMbps = def.bitrateMbps,
                    audioConfig = def.audioConfig, muteWhenUnfocused = def.muteWhenUnfocused
                )
                SettingsTab.REMOTE -> cur.copy(
                    clipboardSyncEnabled = def.clipboardSyncEnabled,
                    showShortcutHintsOnStart = def.showShortcutHintsOnStart
                )
                SettingsTab.INTEGRATIONS -> cur.copy(
                    returnToCallerOnExit = def.returnToCallerOnExit, autoWakeOnDeepLink = def.autoWakeOnDeepLink
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        deviceMonitor.start()
        computerBridge.bindAndStart()
        sessionObserverJob?.cancel()
        sessionObserverJob = lifecycleScope.launch {
            var wasActive = DesktopSessionRegistry.isSessionActive.value
            DesktopSessionRegistry.isSessionActive.collect { active ->
                computerBridge.setPollingPaused(active)
                if (wasActive && !active) maybeRefreshSelectedHostState()
                wasActive = active
            }
        }
    }

    override fun onResume() {
        super.onResume()
        computerBridge.resetConnectGuard()
        maybeRefreshSelectedHostState()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) maybeRefreshSelectedHostState()
    }

    private fun maybeRefreshSelectedHostState() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHostRefreshMs < 1000L) return
        lastHostRefreshMs = now
        computerBridge.refreshSelectedHostState()
    }

    override fun onStop() {
        super.onStop()
        sessionObserverJob?.cancel()
        sessionObserverJob = null
        deviceMonitor.stop()
        computerBridge.stopAndUnbind()
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent?): Boolean {
        ev?.let { deviceMonitor.reportInputEvent(it) }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        deviceMonitor.reportInputEvent(event)
        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_COMMA) {
            showSettingsModal = true; return true
        }
        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_F) {
            if (!showSettingsModal && !showDiagnosticsModal && !showLogsModal && !showAddHostModal && pairingHost == null) {
                try {
                    searchFocusRequester.requestFocus()
                } catch (ex: IllegalStateException) {
                    LimeLog.warning("Search focus requester not attached yet: ${ex.message}")
                }
            }
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_START) {
            showSettingsModal = !showSettingsModal; return true
        }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1) {
            cycleHost(forward = keyCode == KeyEvent.KEYCODE_BUTTON_R1); return true
        }
        if (keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_BUTTON_B) {
            if (closeTopModal()) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun cycleHost(forward: Boolean) {
        val st = computerBridge.state.value
        if (st.hosts.isEmpty()) return
        val idx = st.hosts.indexOfFirst { it.uuid == st.selectedHostUuid }.coerceAtLeast(0)
        val nextIdx = if (forward) (idx + 1) % st.hosts.size else (idx - 1 + st.hosts.size) % st.hosts.size
        computerBridge.selectHost(st.hosts[nextIdx].uuid)
    }

    private fun closeTopModal(): Boolean = when {
        showLogsModal -> { showLogsModal = false; true }
        showDiagnosticsModal -> { showDiagnosticsModal = false; true }
        showSettingsModal -> { showSettingsModal = false; true }
        showAddHostModal && !modalBusy -> { showAddHostModal = false; true }
        pairingHost != null -> { computerBridge.cancelPairing(); modalBusy = false; modalError = null; pairingHost = null; true }
        else -> false
    }
}
