package dev.tortugas.artemis.desktop.bridge

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.limelight.Game
import com.limelight.binding.input.KeyboardTranslator
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.http.NvHTTP
import com.limelight.ui.StreamContainer
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.ConnectionPhaseGate
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
import dev.tortugas.artemis.desktop.domain.SavedWindow
import dev.tortugas.artemis.desktop.domain.SessionHudState
import dev.tortugas.artemis.desktop.domain.SessionStatsSnapshot
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.SessionOverlayRoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class DesktopSessionHost(private val game: Game) : DesktopOverlayCallbacks {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefsRepo = DesktopPrefsRepository.getInstance(game)
    private val hardwareMonitor = HardwareDeviceMonitor(game)
    private val windowController = DesktopWindowController(game)
    private val clipboardBridge = ApolloClipboardBridge(game.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager, scope)

    private var httpConn: NvHTTP? = null
    private var inputController: DesktopInputController? = null
    private var overlayView: ComposeView? = null
    private var streamContainerRef: StreamContainer? = null
    private var returnPackage: String? = null
    private var statusBannerRunnable: Runnable? = null
    private var phase = ConnectionPhaseGate()
    private val settleTimeout = Runnable { onGate(phase.onWindowSettled()) }
    private var lastRequestedResize: Pair<Int, Int>? = null
    private var sessionRegistered = false
    private var isConnected = false; private var startBanner: String? = null // shown once the "connecting" box is gone
    private val failures = SessionFailurePresenter(game, { _hudState.value.hostName }) { reconnectAfterHidden(false) }

    private val _hudState = MutableStateFlow(SessionHudState())
    val hudState: StateFlow<SessionHudState> = _hudState.asStateFlow()
    private val display = SessionDisplayController(
        game, prefsRepo, _hudState, container = { streamContainerRef }, closeIsland = { setCommandIslandVisible(visible = false, openQuick = false) },
        toast = { msg, ms -> showStatusToast(msg, ms) }, reconnect = ::triggerResizeReconnect,
        keepCurrent = { w, h -> phase.requestResolution(w, h) }
    )

    fun attach(container: StreamContainer, connection: NvConnection?, translator: KeyboardTranslator?, http: NvHTTP?) {
        httpConn = http; streamContainerRef = container; phase = ConnectionPhaseGate(); lastRequestedResize = null
        if (!sessionRegistered) { sessionRegistered = true; DesktopSessionRegistry.onSessionAttached() }
        val prefs = prefsRepo.current; val isResizeReconnect = game.intent.getBooleanExtra(EXTRA_IS_RESIZE_RECONNECT, false)
        game.intent.removeExtra(EXTRA_IS_RESIZE_RECONNECT)
        clipboardBridge.onSessionStarted(isResizeReconnect)
        val initialInputMode = parseEnumExtra(EXTRA_DESKTOP_MODE, InputMode.DESKTOP_ABSOLUTE)
        val initialWindowMode = parseEnumExtra(EXTRA_WINDOW_MODE, prefs.windowMode)
        val actuallyWindowed = game.isInMultiWindowMode; val actualInitialWindow = if (actuallyWindowed) WindowMode.WINDOWED else initialWindowMode
        returnPackage = game.intent.getStringExtra(EXTRA_RETURN_PACKAGE)
        val cmds = (game.serverCmds ?: emptyList()).mapIndexed { idx, name -> ServerCommandEntry(idx.toString(), name) }
        _hudState.value = SessionHudState(
            hostName = game.intent.getStringExtra(Game.EXTRA_PC_NAME) ?: "Remote Host",
            appName = game.intent.getStringExtra(Game.EXTRA_APP_NAME) ?: "Stream",
            inputMode = initialInputMode, windowMode = actualInitialWindow, serverCommands = cmds,
            activeScalingStrategy = prefs.activeScalingStrategy(actualInitialWindow), activeIntegerScale = prefs.activeIntegerScale(actualInitialWindow),
            activeNativeDpiPercent = prefs.activeNativeDpiPercent(actualInitialWindow), aspectRatio = prefs.aspectRatio
        )
        startBanner = game.intent.getStringExtra(EXTRA_BANNER) ?: if (prefs.showShortcutHintsOnStart && !isResizeReconnect) "Ctrl+Alt+Shift+M Mode • Ctrl+Alt+Shift+X Island" else null
        game.intent.removeExtra(EXTRA_BANNER)
        hardwareMonitor.start()
        scope.launch { hardwareMonitor.state.collect { hw -> _hudState.value = _hudState.value.copy(activeInputSource = hw.activeSource, connectedGamepadCount = hw.gamepadCount) } }
        if (initialWindowMode != WindowMode.WINDOWED && actuallyWindowed && !isResizeReconnect) {
            container.post { windowController.applyWindowMode(initialWindowMode, fromUserInput = true) { entered, _ ->
                _hudState.value = _hudState.value.copy(windowMode = if (entered) initialWindowMode else WindowMode.WINDOWED)
                container.post { onGate(phase.onWindowSettled()) }
            } }
            mainHandler.postDelayed(settleTimeout, WINDOW_SETTLE_TIMEOUT_MS)
        } else { windowController.applyWindowMode(actualInitialWindow); phase.onWindowSettled() }
        inputController = DesktopInputController(
            game = game, streamContainer = container, conn = connection, keyboardTranslator = translator,
            hardwareMonitor = hardwareMonitor, windowController = windowController, onShortcutAction = ::handleShortcut, onGamepadActivity = { },
            onCaptureStateChanged = { captured -> _hudState.value = _hudState.value.copy(isPointerCaptured = captured) },
            onPointerRecapturedByClick = { showStatusToast("Pointer Captured") }
        ).also { it.applyMode(initialInputMode, prefs) }
        container.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (phase.isOpen) checkWindowSize(r - l, b - t) else phase.onSizeWhileClosed(r - l, b - t)
        }
        attachNonFocusableOverlay()
    }

    private fun checkWindowSize(width: Int, height: Int) {
        windowController.onSurfaceSizeChanged(width, height, game.streamWidth, game.streamHeight, _hudState.value.windowMode, prefsRepo.current, _hudState.value.inputMode) { suggested ->
            if (suggested == null) { _hudState.value = _hudState.value.copy(resizePromptSize = null); return@onSurfaceSizeChanged }
            if (suggested == lastRequestedResize) return@onSurfaceSizeChanged
            if (prefsRepo.current.autoResizeOnWindowChange) triggerResizeReconnect(suggested.first, suggested.second)
            else _hudState.value = _hudState.value.copy(resizePromptSize = suggested)
        }
    }

    private fun onGate(result: ConnectionPhaseGate.OnOpen) = when (result) {
        ConnectionPhaseGate.OnOpen.NOTHING -> Unit
        ConnectionPhaseGate.OnOpen.CHECK_WINDOW_SIZE -> streamContainerRef?.let { checkWindowSize(it.width, it.height) } ?: Unit
        ConnectionPhaseGate.OnOpen.RECONNECT -> phase.pendingResolution
            ?.takeIf { it != (game.streamWidth to game.streamHeight) }
            ?.let { triggerResizeReconnect(it.first, it.second) } ?: Unit
    }

    private fun attachNonFocusableOverlay() {
        val root = game.findViewById<ViewGroup>(android.R.id.content) ?: return
        val compose = ComposeView(game).apply {
            isFocusable = false; isFocusableInTouchMode = false
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { SessionOverlayRoot(hudState, this@DesktopSessionHost) }
        }
        root.addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlayView = compose
    }

    fun onGenericMotion(event: MotionEvent): Boolean = inputController?.handleGenericMotion(event, prefsRepo.current) ?: false
    fun onTouch(view: View, event: MotionEvent): Boolean = inputController?.handleTouch(view, event) ?: false
    fun onCapturedPointer(event: MotionEvent): Boolean = inputController?.handleCapturedPointer(event, prefsRepo.current) ?: false
    fun onKeyEvent(event: KeyEvent): Boolean = inputController?.handleKeyEvent(event, prefsRepo.current) ?: false

    fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        val actual = if (isInMultiWindowMode) WindowMode.WINDOWED else WindowMode.BORDERLESS_FULLSCREEN
        val prefs = prefsRepo.current
        _hudState.value = _hudState.value.copy(
            windowMode = actual, activeScalingStrategy = prefs.activeScalingStrategy(actual),
            activeIntegerScale = prefs.activeIntegerScale(actual), activeNativeDpiPercent = prefs.activeNativeDpiPercent(actual)
        )
        if (isInMultiWindowMode) windowController.applyWindowMode(WindowMode.WINDOWED, fromUserInput = false)
        if (_hudState.value.inputMode == InputMode.DESKTOP_ABSOLUTE && phase.isOpen) {
            if (!display.applyLiveChange(prefs, _hudState.value.inputMode, actual, if (isInMultiWindowMode) "Windowed" else "Fullscreen")) {
                display.scheduleAutoDpiCommand(delayMs = 150L)
            }
        }
    }

    fun onConnectionStarted() {
        isConnected = true; startBanner?.let { showStatusToast(it, 3000L) }; startBanner = null
        inputController?.reapplyAfterConnect(prefsRepo.current)
        if (game.hasWindowFocus()) syncClipboard(hasFocus = true)
        onGate(phase.onConnected())
        display.scheduleAutoDpiCommand(delayMs = 350L)
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        val prefs = prefsRepo.current
        inputController?.onWindowFocusChanged(hasFocus, prefs)
        game.setStreamMuted(!hasFocus && prefs.muteWhenUnfocused)
        syncClipboard(hasFocus)
    }

    private fun syncClipboard(hasFocus: Boolean) {
        if (!isConnected) return
        val enabled = prefsRepo.current.clipboardSyncEnabled
        if (hasFocus) clipboardBridge.onWindowFocusGained(httpConn, enabled, ::showClipboardStatus)
        else clipboardBridge.onWindowFocusLost(httpConn, enabled, ::showClipboardStatus)
    }
    private fun showClipboardStatus(text: String) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = text) }

    fun onStreamStats(fps: Float, decodeTimeMs: Float, codec: String) {
        val next = SessionStatsSnapshot(fps.roundToInt(), decodeTimeMs, codec, "${game.streamWidth}x${game.streamHeight}")
        if (next != _hudState.value.stats) _hudState.value = _hudState.value.copy(stats = next)
    }

    fun onStartFailed(stage: String, portFlags: Int, errorCode: Int) { unregisterSession(); failures.startFailed(stage, portFlags, errorCode) }
    fun onConnectionLost(errorCode: Int) { isConnected = false; unregisterSession(); failures.connectionLost(errorCode) }
    fun islandOwnsGamepad(event: MotionEvent): Boolean = inputController?.islandOwnsGamepad(event) ?: false

    private fun unregisterSession() { if (sessionRegistered) { sessionRegistered = false; DesktopSessionRegistry.onSessionDetached() } }

    /** The window was minimised or covered. The stream has stopped; the window comes back with [reconnectAfterHidden]. */
    fun onStreamHidden() { isConnected = false; phase = ConnectionPhaseGate(); display.cancelPending(); unregisterSession() }

    /** Restores the stream the way the user left it, or opens the app that was launched in the meantime. */
    fun reconnectAfterHidden(launchedSomethingElse: Boolean) {
        if (!launchedSomethingElse) {
            DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, game.streamWidth, game.streamHeight, commitSync = true)
            markReconnect()
        }
        game.reconnectForDesktopResize()
    }

    private fun markReconnect() {
        game.intent.putExtra(EXTRA_WINDOW_MODE, _hudState.value.windowMode.name); game.intent.putExtra(EXTRA_DESKTOP_MODE, _hudState.value.inputMode.name)
        game.intent.putExtra(EXTRA_IS_RESIZE_RECONNECT, true)
    }

    fun detach() {
        failures.dismiss()
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }; statusBannerRunnable = null
        display.cancelPending()
        mainHandler.removeCallbacks(settleTimeout)
        unregisterSession()
        hardwareMonitor.stop(); windowController.destroy(); scope.cancel(); overlayView = null; streamContainerRef = null
    }

    private fun handleShortcut(action: DesktopShortcutAction) = when (action) {
        DesktopShortcutAction.QUIT_SESSION -> onDisconnect(quitHostApp = false)
        DesktopShortcutAction.TOGGLE_INPUT_GRAB -> onToggleInputGrab()
        DesktopShortcutAction.TOGGLE_INPUT_MODE -> onToggleInputMode()
        DesktopShortcutAction.TOGGLE_FULLSCREEN -> onToggleWindowMode()
        DesktopShortcutAction.TOGGLE_STATS_HUD -> onToggleStatsHud()
        DesktopShortcutAction.OPEN_QUICK_MENU -> { val next = !_hudState.value.commandIslandVisible; setCommandIslandVisible(next, openQuick = next) }
    }

    private fun setCommandIslandVisible(visible: Boolean, openQuick: Boolean) {
        overlayView?.apply { isFocusable = visible; isFocusableInTouchMode = visible }
        if (visible) overlayView?.requestFocus() else streamContainerRef?.requestFocus()
        inputController?.onOverlayVisibilityChanged(visible, prefsRepo.current)
        _hudState.value = _hudState.value.copy(commandIslandVisible = visible, quickMenuVisible = visible && openQuick)
    }

    private fun showStatusToast(message: String, durationMs: Long = 1800L) {
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        _hudState.value = _hudState.value.copy(statusBanner = message)
        val runnable = Runnable { _hudState.value = _hudState.value.copy(statusBanner = null); statusBannerRunnable = null }
        statusBannerRunnable = runnable; mainHandler.postDelayed(runnable, durationMs)
    }

    override fun onToggleInputMode() {
        val next = if (_hudState.value.inputMode == InputMode.DESKTOP_ABSOLUTE) InputMode.GAMING_CAPTURED else InputMode.DESKTOP_ABSOLUTE
        val prefs = prefsRepo.current; inputController?.applyMode(next, prefs); _hudState.value = _hudState.value.copy(inputMode = next)
        val reconnected = display.applyLiveChange(prefs, next, _hudState.value.windowMode, if (next == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode")
        if (!reconnected && next == InputMode.DESKTOP_ABSOLUTE) display.scheduleAutoDpiCommand(delayMs = 100L)
    }
    override fun onSetScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int) = display.setScalingProfile(strategy, integerScale)
    override fun onSetNativeDpiPercent(dpiPercent: Int) = display.setNativeDpiPercent(dpiPercent)
    override fun onSetAspectRatio(aspectRatio: AspectRatioMode) = display.setAspectRatio(aspectRatio)
    override fun onToggleWindowMode() {
        val currentlyWindowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) game.isInMultiWindowMode else _hudState.value.windowMode == WindowMode.WINDOWED
        val next = if (currentlyWindowed) WindowMode.BORDERLESS_FULLSCREEN else WindowMode.WINDOWED
        windowController.applyWindowMode(next, fromUserInput = true) { entered, msg ->
            _hudState.value = _hudState.value.copy(windowMode = if (entered) WindowMode.BORDERLESS_FULLSCREEN else WindowMode.WINDOWED); msg?.let { showStatusToast(it) }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            _hudState.value = _hudState.value.copy(windowMode = next); showStatusToast(if (next == WindowMode.WINDOWED) "Windowed Mode" else "Fullscreen Mode")
        }
    }
    override fun onToggleInputGrab() { val c = inputController ?: return; showStatusToast(if (c.toggleUserPointerRelease(prefsRepo.current)) "Pointer Released" else "Pointer Captured") }
    override fun onToggleStatsHud() { _hudState.value = _hudState.value.copy(statsHudVisible = !_hudState.value.statsHudVisible) }
    override fun onToggleQuickMenu(open: Boolean) = setCommandIslandVisible(open || _hudState.value.commandIslandVisible, openQuick = open)
    override fun onSendCtrlAltDel() = game.sendKeys(shortArrayOf(0xA2.toShort(), 0xA4.toShort(), 0x2E.toShort()))
    override fun onSendWinKey() = game.sendKeys(shortArrayOf(KeyboardTranslator.VK_LWIN.toShort()))
    override fun onSyncClipboardFromHost() = clipboardBridge.pullFromHost(httpConn, ::showClipboardStatus)
    override fun onSyncClipboardToHost() = clipboardBridge.pushToHost(httpConn, onStatus = ::showClipboardStatus)
    override fun onExecServerCommand(cmdId: Int) = game.sendExecServerCmd(cmdId)
    override fun onDisconnect(quitHostApp: Boolean) {
        game.disconnectForDesktop(quitHostApp)
        returnPackage?.takeIf { it.isNotBlank() && prefsRepo.current.returnToCallerOnExit }?.let { game.packageManager.getLaunchIntentForPackage(it)?.let { i -> game.startActivity(i) } }
    }
    override fun onResizeNow(width: Int, height: Int) = triggerResizeReconnect(width, height)
    override fun onSaveSizeForNextLaunch(width: Int, height: Int) {
        val window = game.window.decorView
        prefsRepo.update { it.copy(savedWindow = SavedWindow(width, height, window.width, window.height)) }
        onDismissResizePrompt(); showStatusToast("Saved ${width}x${height} for the next launch")
    }
    private fun triggerResizeReconnect(width: Int, height: Int, label: String = "Display") {
        if (!phase.requestResolution(width, height)) return; val (savedW, savedH) = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, width, height, commitSync = true)
        lastRequestedResize = savedW to savedH; _hudState.value = _hudState.value.copy(resizePromptSize = null)
        markReconnect(); game.intent.putExtra(EXTRA_BANNER, "$label (${savedW}x$savedH)"); game.reconnectForDesktopResize()
    }
    override fun onDismissResizePrompt() { _hudState.value = _hudState.value.copy(resizePromptSize = null) }
    override fun onDismissCommandIsland() = setCommandIslandVisible(visible = false, openQuick = false)
    private inline fun <reified T : Enum<T>> parseEnumExtra(key: String, fallback: T): T =
        game.intent.getStringExtra(key)?.let { raw -> enumValues<T>().firstOrNull { it.name == raw } } ?: fallback
    companion object {
        private const val WINDOW_SETTLE_TIMEOUT_MS = 8000L
        const val EXTRA_DESKTOP_MODE = "dev.tortugas.artemis.desktop.EXTRA_DESKTOP_MODE"
        const val EXTRA_WINDOW_MODE = "dev.tortugas.artemis.desktop.EXTRA_WINDOW_MODE"
        private const val EXTRA_BANNER = "dev.tortugas.artemis.desktop.EXTRA_BANNER" // shown once after a reconnect
        const val EXTRA_FPS = "dev.tortugas.artemis.desktop.EXTRA_FPS"
        const val EXTRA_RETURN_PACKAGE = "dev.tortugas.artemis.desktop.EXTRA_RETURN_PACKAGE"
        const val EXTRA_IS_RESIZE_RECONNECT = "dev.tortugas.artemis.desktop.EXTRA_IS_RESIZE_RECONNECT"
    }
}
