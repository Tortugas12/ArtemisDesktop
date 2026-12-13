package dev.tortugas.artemis.desktop.bridge

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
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
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface DesktopOverlayCallbacks {
    fun onToggleInputMode()
    fun onToggleWindowMode()
    fun onToggleInputGrab()
    fun onToggleStatsHud()
    fun onToggleQuickMenu(open: Boolean)
    fun onSendCtrlAltDel()
    fun onSendWinKey()
    fun onSyncClipboardFromHost()
    fun onSyncClipboardToHost()
    fun onExecServerCommand(cmdId: Int)
    fun onDisconnect(quitHostApp: Boolean)
    fun onAcceptResizeToWindow(width: Int, height: Int)
    fun onDismissResizePrompt()
    fun onDismissCommandIsland()
    fun onSetScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int)
    fun onSetNativeDpiPercent(dpiPercent: Int)
    fun onSetAspectRatio(aspectRatio: AspectRatioMode)
}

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
    private var returnPackage: String? = null
    private var statusBannerRunnable: Runnable? = null
    private var sessionRegistered = false

    private val _hudState = MutableStateFlow(SessionHudState())
    val hudState: StateFlow<SessionHudState> = _hudState.asStateFlow()

    private val displayCoordinator = DesktopDisplayCoordinator(
        game = game, prefsRepo = prefsRepo, windowController = windowController, mainHandler = mainHandler,
        hudState = _hudState, setCommandIslandVisible = ::setCommandIslandVisible, showStatusToast = ::showStatusToast
    )

    fun attach(container: StreamContainer, connection: NvConnection?, translator: KeyboardTranslator?, http: NvHTTP?) {
        httpConn = http
        if (!sessionRegistered) { sessionRegistered = true; DesktopSessionRegistry.onSessionAttached() }
        val prefs = prefsRepo.current; val isResizeReconnect = game.intent.getBooleanExtra(EXTRA_IS_RESIZE_RECONNECT, false)
        game.intent.removeExtra(EXTRA_IS_RESIZE_RECONNECT)
        if (game.intent.getBooleanExtra(EXTRA_HAS_ONE_SHOT_OVERRIDES, false)) {
            game.intent.removeExtra(EXTRA_HAS_ONE_SHOT_OVERRIDES)
            DesktopPrefsRepository.syncToLegacyPrefs(game, prefs)
        }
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
            activeNativeDpiPercent = prefs.activeNativeDpiPercent(actualInitialWindow), aspectRatio = prefs.aspectRatio,
            stats = SessionStatsSnapshot(codecLabel = prefs.videoCodec.name, resolutionLabel = "${game.streamWidth}x${game.streamHeight}")
        )
        if (prefs.showShortcutHintsOnStart && !isResizeReconnect) showStatusToast("Ctrl+Alt+Shift+M Mode • Ctrl+Alt+Shift+X Island", 3000L)
        hardwareMonitor.start()
        scope.launch { hardwareMonitor.state.collect { hw -> _hudState.value = _hudState.value.copy(activeInputSource = hw.activeSource, connectedGamepadCount = hw.gamepadCount) } }
        if (initialWindowMode != WindowMode.WINDOWED && actuallyWindowed && !isResizeReconnect) {
            container.post { windowController.applyWindowMode(initialWindowMode, fromUserInput = true) { entered, _ -> _hudState.value = _hudState.value.copy(windowMode = if (entered) initialWindowMode else WindowMode.WINDOWED) } }
        } else windowController.applyWindowMode(actualInitialWindow)
        inputController = DesktopInputController(
            game = game, streamContainer = container, conn = connection, keyboardTranslator = translator,
            hardwareMonitor = hardwareMonitor, windowController = windowController, onShortcutAction = ::handleShortcut, onGamepadActivity = { },
            onCaptureStateChanged = { captured -> _hudState.value = _hudState.value.copy(isPointerCaptured = captured) },
            onPointerRecapturedByClick = { showStatusToast("Pointer Captured") }
        ).also { it.applyMode(initialInputMode, prefs) }
        displayCoordinator.attachLayoutObserver(container)
        attachNonFocusableOverlay()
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
    fun isOverlayOpen(): Boolean = _hudState.value.commandIslandVisible
    fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) = displayCoordinator.onMultiWindowModeChanged(isInMultiWindowMode)

    fun onConnectionStarted() {
        inputController?.reapplyAfterConnect(prefsRepo.current)
        displayCoordinator.scheduleAutoDpiCommand(delayMs = 350L)
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        val prefs = prefsRepo.current
        inputController?.onWindowFocusChanged(hasFocus, prefs)
        if (hasFocus) clipboardBridge.onWindowFocusGained(httpConn, prefs.clipboardSyncEnabled) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
        else clipboardBridge.onWindowFocusLost(httpConn, prefs.clipboardSyncEnabled) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    }

    fun onPerfTextUpdate(@Suppress("UNUSED_PARAMETER") rawText: String) {}
    fun onStructuredPerfUpdate(fps: Float, decodeLatencyMs: Float, width: Int, height: Int) {
        if (!_hudState.value.statsHudVisible) return
        val resW = if (width > 0) width else game.streamWidth
        val resH = if (height > 0) height else game.streamHeight
        _hudState.update { state ->
            if (!state.statsHudVisible) return@update state
            val next = state.stats.copy(fps = fps.toInt(), decodeLatencyMs = decodeLatencyMs, codecLabel = prefsRepo.current.videoCodec.name, resolutionLabel = "${resW}x${resH}")
            if (next == state.stats) state else state.copy(stats = next)
        }
    }

    fun detach() {
        game.setDesktopPerfStatsEnabled(false)
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }; statusBannerRunnable = null
        displayCoordinator.destroy()
        if (sessionRegistered) { sessionRegistered = false; DesktopSessionRegistry.onSessionDetached() }
        hardwareMonitor.stop(); windowController.destroy(); scope.cancel(); overlayView = null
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
        overlayView?.apply { isFocusable = visible; isFocusableInTouchMode = visible; if (visible) post { requestFocus() } }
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
        val reconnected = displayCoordinator.applyLiveDisplayChange(prefs, next, _hudState.value.windowMode, if (next == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode")
        if (!reconnected && next == InputMode.DESKTOP_ABSOLUTE) displayCoordinator.scheduleAutoDpiCommand(delayMs = 100L)
    }

    override fun onSetScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int) = displayCoordinator.onSetScalingProfile(strategy, integerScale)
    override fun onSetNativeDpiPercent(dpiPercent: Int) = displayCoordinator.onSetNativeDpiPercent(dpiPercent)
    override fun onSetAspectRatio(aspectRatio: AspectRatioMode) = displayCoordinator.onSetAspectRatio(aspectRatio)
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
    override fun onToggleStatsHud() { val nextVisible = !_hudState.value.statsHudVisible; _hudState.value = _hudState.value.copy(statsHudVisible = nextVisible); game.setDesktopPerfStatsEnabled(nextVisible) }
    override fun onToggleQuickMenu(open: Boolean) = setCommandIslandVisible(open || _hudState.value.commandIslandVisible, openQuick = open)
    override fun onSendCtrlAltDel() = game.sendKeys(shortArrayOf(0xA2.toShort(), 0xA4.toShort(), 0x2E.toShort()))
    override fun onSendWinKey() = game.sendKeys(shortArrayOf(KeyboardTranslator.VK_LWIN.toShort()))
    override fun onSyncClipboardFromHost() = clipboardBridge.pullFromHost(httpConn) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    override fun onSyncClipboardToHost() = clipboardBridge.pushToHost(httpConn, forcePush = true) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    override fun onExecServerCommand(cmdId: Int) = game.sendExecServerCmd(cmdId)
    override fun onDisconnect(quitHostApp: Boolean) {
        game.disconnectForDesktop(quitHostApp)
        returnPackage?.takeIf { it.isNotBlank() && prefsRepo.current.returnToCallerOnExit }?.let { game.packageManager.getLaunchIntentForPackage(it)?.let { i -> game.startActivity(i) } }
    }
    override fun onAcceptResizeToWindow(width: Int, height: Int) = displayCoordinator.triggerResizeReconnect(width, height)
    override fun onDismissResizePrompt() { _hudState.value = _hudState.value.copy(resizePromptSize = null) }
    override fun onDismissCommandIsland() = setCommandIslandVisible(visible = false, openQuick = false)
    private inline fun <reified T : Enum<T>> parseEnumExtra(key: String, fallback: T): T =
        game.intent.getStringExtra(key)?.let { raw -> enumValues<T>().firstOrNull { it.name == raw } } ?: fallback
    companion object {
        const val EXTRA_DESKTOP_MODE = "dev.tortugas.artemis.desktop.EXTRA_DESKTOP_MODE"
        const val EXTRA_WINDOW_MODE = "dev.tortugas.artemis.desktop.EXTRA_WINDOW_MODE"
        const val EXTRA_RETURN_PACKAGE = "dev.tortugas.artemis.desktop.EXTRA_RETURN_PACKAGE"
        const val EXTRA_IS_RESIZE_RECONNECT = "dev.tortugas.artemis.desktop.EXTRA_IS_RESIZE_RECONNECT"
        const val EXTRA_HAS_ONE_SHOT_OVERRIDES = "dev.tortugas.artemis.desktop.EXTRA_HAS_ONE_SHOT_OVERRIDES"
    }
}
