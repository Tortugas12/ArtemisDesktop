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
import dev.tortugas.artemis.desktop.bridge.PendingLaunch
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.components.HostRailActions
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
    private var removingHost by mutableStateOf<HostSummary?>(null)
    private var modalBusy by mutableStateOf(false)
    private var modalError by mutableStateOf<DesktopError?>(null)
    private val searchFocusRequester = FocusRequester()
    private var lastHostRefreshMs = 0L
    private var sessionObserverJob: Job? = null
    private val pendingLaunch by lazy { PendingLaunch(lifecycleScope, computerBridge::isAwaitingAnswer) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DesktopLogBuffer.install()
        PreferenceManager.setDefaultValues(this, R.xml.preferences, false)
        prefsRepo = DesktopPrefsRepository.getInstance(this)
        deviceMonitor = HardwareDeviceMonitor(this)
        computerBridge = ComputerServiceBridge(
            this, lifecycleScope,
            lastHostUuid = { prefsRepo.current.lastHostUuid },
            onHostChosen = { uuid -> prefsRepo.update { it.copy(lastHostUuid = uuid) } }
        )

        setContent {
            val libraryState by computerBridge.state.collectAsState()
            val devicesState by deviceMonitor.state.collectAsState()
            val prefs by prefsRepo.preferences.collectAsState()
            val launchWaiting by pendingLaunch.waiting.collectAsState()
            val settingsNotice by prefsRepo.lastLoadError.collectAsState()
            var searchQuery by remember { mutableStateOf("") }

            ArtemisDesktopTheme {
                BackHandler(enabled = modalOpen) {
                    closeTopModal()
                }
                LibraryScreen(
                    libraryState = settingsNotice?.let { libraryState.copy(error = DesktopError.UserActionable(it)) } ?: libraryState,
                    devicesState = devicesState,
                    prefs = prefs,
                    launchWaiting = launchWaiting,
                    modalOpen = modalOpen,
                    searchQuery = searchQuery,
                    searchFocusRequester = searchFocusRequester,
                    onSearchQueryChange = { searchQuery = it },
                    hostActions = HostRailActions(
                        onSelect = { computerBridge.selectHost(it.uuid) },
                        onPair = { host -> modalError = null; pairingHost = host },
                        onWake = { computerBridge.wakeHost(it.uuid) },
                        onRemove = { removingHost = it }
                    ),
                    onRefreshHost = { computerBridge.refreshApps(it.uuid) },
                    onOpenAddHost = { modalError = null; showAddHostModal = true },
                    onOpenSettings = { showSettingsModal = true },
                    onOpenDiagnostics = { showDiagnosticsModal = true },
                    onOpenLogs = { showLogsModal = true },
                    onLaunchApp = { app, modeHint, winOverride, vdOverride ->
                        pendingLaunch.launchWhenKnown(app.hostUuid) {
                            val result = computerBridge.launchApp(this, app, prefs, modeHint, winOverride, virtualDisplayOverride = vdOverride)
                            if (result is DesktopResult.Failure) computerBridge.showError(result.error)
                        }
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

                removingHost?.let { host ->
                    RemoveHostDialog(
                        host = host,
                        onRemove = {
                            removingHost = null
                            prefsRepo.update { it.withoutHost(host.uuid) }
                            computerBridge.removeHost(host.uuid)
                        },
                        onDismiss = { removingHost = null }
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
                        onResetTabDefaults = { tab -> prefsRepo.update { it.withTabDefaults(tab) } },
                        onDismiss = { showSettingsModal = false }
                    )
                }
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
        pendingLaunch.cancel()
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
            if (!modalOpen) {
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

    private val modalOpen: Boolean
        get() = showSettingsModal || showDiagnosticsModal || showLogsModal || showAddHostModal || pairingHost != null || removingHost != null

    private fun closeTopModal(): Boolean = when {
        showLogsModal -> { showLogsModal = false; true }
        showDiagnosticsModal -> { showDiagnosticsModal = false; true }
        showSettingsModal -> { showSettingsModal = false; true }
        showAddHostModal && !modalBusy -> { showAddHostModal = false; true }
        removingHost != null -> { removingHost = null; true }
        pairingHost != null -> { computerBridge.cancelPairing(); modalBusy = false; modalError = null; pairingHost = null; true }
        else -> false
    }
}
