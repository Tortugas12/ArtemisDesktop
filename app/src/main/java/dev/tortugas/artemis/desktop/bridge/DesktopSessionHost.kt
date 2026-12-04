package dev.tortugas.artemis.desktop.bridge

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.os.SystemClock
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
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
import dev.tortugas.artemis.desktop.domain.SessionHudState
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
    fun onHoverStateChanged(pointerInsideOverlay: Boolean)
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
    private var pointerInsideOverlay = false
    private var hoverShowRunnable: Runnable? = null
    private var autoHideRunnable: Runnable? = null
    private var statusBannerRunnable: Runnable? = null
    private var attachTimestampMs = 0L
    private var lastRequestedResize: Pair<Int, Int>? = null
    private var sessionRegistered = false

    private val _hudState = MutableStateFlow(SessionHudState())
    val hudState: StateFlow<SessionHudState> = _hudState.asStateFlow()

    fun attach(container: StreamContainer, connection: NvConnection?, translator: KeyboardTranslator?, http: NvHTTP?) {
        httpConn = http
        attachTimestampMs = SystemClock.elapsedRealtime()
        lastRequestedResize = null
        if (!sessionRegistered) { sessionRegistered = true; DesktopSessionRegistry.onSessionAttached() }
        val prefs = prefsRepo.current
        val isResizeReconnect = game.intent.getBooleanExtra(EXTRA_IS_RESIZE_RECONNECT, false)
        game.intent.removeExtra(EXTRA_IS_RESIZE_RECONNECT)
        val initialInputMode = parseEnumExtra(EXTRA_DESKTOP_MODE, InputMode.DESKTOP_ABSOLUTE)
        val initialWindowMode = parseEnumExtra(EXTRA_WINDOW_MODE, prefs.windowMode)
        val actuallyWindowed = game.isInMultiWindowMode
        val actualInitialWindow = if (actuallyWindowed) WindowMode.WINDOWED else initialWindowMode
        returnPackage = game.intent.getStringExtra(EXTRA_RETURN_PACKAGE)
        val cmds = (game.serverCmds ?: emptyList()).mapIndexed { idx, name -> ServerCommandEntry(idx.toString(), name) }

        _hudState.value = SessionHudState(
            hostName = game.intent.getStringExtra(Game.EXTRA_PC_NAME) ?: "Remote Host",
            appName = game.intent.getStringExtra(Game.EXTRA_APP_NAME) ?: "Stream",
            inputMode = initialInputMode, windowMode = actualInitialWindow, serverCommands = cmds
        )
        if (prefs.showShortcutHintsOnStart && !isResizeReconnect) showStatusToast("Ctrl+Alt+Shift+M Mode • Ctrl+Alt+Shift+X Island", 3000L)

        hardwareMonitor.start()
        scope.launch { hardwareMonitor.state.collect { hw -> _hudState.value = _hudState.value.copy(activeInputSource = hw.activeSource, connectedGamepadCount = hw.gamepadCount) } }
        if (initialWindowMode != WindowMode.WINDOWED && actuallyWindowed && !isResizeReconnect) {
            container.post {
                windowController.applyWindowMode(initialWindowMode, fromUserInput = true) { entered, _ ->
                    _hudState.value = _hudState.value.copy(windowMode = if (entered) initialWindowMode else WindowMode.WINDOWED)
                }
            }
        } else {
            windowController.applyWindowMode(actualInitialWindow)
        }

        inputController = DesktopInputController(
            game = game, streamContainer = container, conn = connection, keyboardTranslator = translator,
            hardwareMonitor = hardwareMonitor, windowController = windowController,
            onShortcutAction = ::handleShortcut, onTopCenterHoverChanged = ::handleTopCenterHover,
            onGamepadActivity = { },
            onCaptureStateChanged = { captured -> _hudState.value = _hudState.value.copy(isPointerCaptured = captured) }
        ).also { it.applyMode(initialInputMode, prefs) }

        container.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (SystemClock.elapsedRealtime() - attachTimestampMs < 1500L) return@addOnLayoutChangeListener
            windowController.onSurfaceSizeChanged(r - l, b - t, game.streamWidth, game.streamHeight, _hudState.value.windowMode) { suggested ->
                if (suggested == null) { _hudState.value = _hudState.value.copy(resizePromptSize = null); return@onSurfaceSizeChanged }
                if (suggested == lastRequestedResize) return@onSurfaceSizeChanged
                if (prefsRepo.current.autoResizeOnWindowChange) triggerResizeReconnect(suggested.first, suggested.second)
                else _hudState.value = _hudState.value.copy(resizePromptSize = suggested)
            }
        }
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

    fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        val actual = if (isInMultiWindowMode) WindowMode.WINDOWED else WindowMode.BORDERLESS_FULLSCREEN
        _hudState.value = _hudState.value.copy(windowMode = actual)
        if (isInMultiWindowMode) windowController.applyWindowMode(WindowMode.WINDOWED, fromUserInput = false)
    }

    fun onConnectionStarted() {
        inputController?.reapplyAfterConnect(prefsRepo.current)
    }

    fun onWindowFocusChanged(hasFocus: Boolean) {
        val prefs = prefsRepo.current
        inputController?.onWindowFocusChanged(hasFocus, prefs)
        if (hasFocus) clipboardBridge.onWindowFocusGained(httpConn, prefs.clipboardSyncEnabled) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
        else clipboardBridge.onWindowFocusLost(httpConn, prefs.clipboardSyncEnabled) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    }

    fun onPerfTextUpdate(rawText: String) {
        if (!_hudState.value.statsHudVisible) return
        val fps = Regex("FPS[:\\s]+(\\d+)", RegexOption.IGNORE_CASE).find(rawText)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val dec = Regex("(\\d+(?:\\.\\d+)?)\\s*ms", RegexOption.IGNORE_CASE).find(rawText)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val cur = _hudState.value.stats
        val next = cur.copy(fps = fps ?: cur.fps, decodeLatencyMs = dec ?: cur.decodeLatencyMs, codecLabel = prefsRepo.current.videoCodec.name, resolutionLabel = "${game.streamWidth}x${game.streamHeight}")
        if (next != cur) _hudState.value = _hudState.value.copy(stats = next)
    }

    fun detach() {
        hoverShowRunnable?.let { mainHandler.removeCallbacks(it) }
        autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        statusBannerRunnable = null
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

    private fun handleTopCenterHover(inZone: Boolean) {
        hoverShowRunnable?.let { mainHandler.removeCallbacks(it) }
        if (inZone) {
            val runnable = Runnable { setCommandIslandVisible(true, openQuick = false) }
            hoverShowRunnable = runnable
            mainHandler.postDelayed(runnable, prefsRepo.current.commandIslandHoverDelayMs.toLong())
        } else if (!pointerInsideOverlay && !_hudState.value.quickMenuVisible) scheduleAutoHide()
    }

    private fun setCommandIslandVisible(visible: Boolean, openQuick: Boolean) {
        autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
        overlayView?.apply { isFocusable = visible && openQuick; isFocusableInTouchMode = visible && openQuick }
        inputController?.onOverlayVisibilityChanged(visible && openQuick, prefsRepo.current)
        _hudState.value = _hudState.value.copy(commandIslandVisible = visible, quickMenuVisible = visible && openQuick)
        if (visible && !openQuick && !pointerInsideOverlay) scheduleAutoHide()
    }

    private fun scheduleAutoHide() {
        autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { if (!pointerInsideOverlay && !_hudState.value.quickMenuVisible) setCommandIslandVisible(false, openQuick = false) }
        autoHideRunnable = runnable
        mainHandler.postDelayed(runnable, 2500L)
    }

    private fun showStatusToast(message: String, durationMs: Long = 1800L) {
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        _hudState.value = _hudState.value.copy(statusBanner = message)
        val runnable = Runnable { _hudState.value = _hudState.value.copy(statusBanner = null); statusBannerRunnable = null }
        statusBannerRunnable = runnable; mainHandler.postDelayed(runnable, durationMs)
    }

    override fun onToggleInputMode() {
        val next = if (_hudState.value.inputMode == InputMode.DESKTOP_ABSOLUTE) InputMode.GAMING_CAPTURED else InputMode.DESKTOP_ABSOLUTE
        inputController?.applyMode(next, prefsRepo.current)
        _hudState.value = _hudState.value.copy(inputMode = next)
        showStatusToast(if (next == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode")
    }

    override fun onToggleWindowMode() {
        val currentlyWindowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            game.isInMultiWindowMode
        } else {
            _hudState.value.windowMode == WindowMode.WINDOWED
        }
        val next = if (currentlyWindowed) WindowMode.BORDERLESS_FULLSCREEN else WindowMode.WINDOWED
        windowController.applyWindowMode(next, fromUserInput = true) { enteredFullscreen, msg ->
            val resolved = if (enteredFullscreen) WindowMode.BORDERLESS_FULLSCREEN else WindowMode.WINDOWED
            _hudState.value = _hudState.value.copy(windowMode = resolved)
            msg?.let { showStatusToast(it) }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            _hudState.value = _hudState.value.copy(windowMode = next)
            showStatusToast(if (next == WindowMode.WINDOWED) "Windowed Mode" else "Fullscreen Mode")
        }
    }

    override fun onToggleInputGrab() {
        val c = inputController ?: return
        val released = c.toggleUserPointerRelease(prefsRepo.current)
        showStatusToast(when { released -> "Pointer Released"; c.inputMode == InputMode.GAMING_CAPTURED -> "Pointer Captured"; else -> "Pointer Resumed" })
    }

    override fun onToggleStatsHud() { _hudState.value = _hudState.value.copy(statsHudVisible = !_hudState.value.statsHudVisible) }
    override fun onToggleQuickMenu(open: Boolean) = setCommandIslandVisible(open || _hudState.value.commandIslandVisible, openQuick = open)
    override fun onSendCtrlAltDel() = game.sendKeys(shortArrayOf(0xA2.toShort(), 0xA4.toShort(), 0x2E.toShort()))
    override fun onSendWinKey() = game.sendKeys(shortArrayOf(KeyboardTranslator.VK_LWIN.toShort()))
    override fun onSyncClipboardFromHost() = clipboardBridge.pullFromHost(httpConn) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    override fun onSyncClipboardToHost() = clipboardBridge.pushToHost(httpConn) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    override fun onExecServerCommand(cmdId: Int) = game.sendExecServerCmd(cmdId)

    override fun onDisconnect(quitHostApp: Boolean) {
        game.disconnectForDesktop(quitHostApp)
        val caller = returnPackage
        if (!caller.isNullOrBlank() && prefsRepo.current.returnToCallerOnExit) game.packageManager.getLaunchIntentForPackage(caller)?.let { game.startActivity(it) }
    }

    override fun onAcceptResizeToWindow(width: Int, height: Int) = triggerResizeReconnect(width, height)

    private fun triggerResizeReconnect(width: Int, height: Int) {
        val (savedW, savedH) = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, width, height, commitSync = true)
        lastRequestedResize = savedW to savedH
        _hudState.value = _hudState.value.copy(resizePromptSize = null)
        game.intent.putExtra(EXTRA_WINDOW_MODE, _hudState.value.windowMode.name)
        game.intent.putExtra(EXTRA_DESKTOP_MODE, _hudState.value.inputMode.name)
        game.intent.putExtra(EXTRA_IS_RESIZE_RECONNECT, true)
        showStatusToast("Adjusting display to ${savedW}x${savedH}…", 1200L)
        game.reconnectForDesktopResize()
    }

    override fun onDismissResizePrompt() { _hudState.value = _hudState.value.copy(resizePromptSize = null) }

    override fun onHoverStateChanged(pointerInsideOverlay: Boolean) {
        this.pointerInsideOverlay = pointerInsideOverlay
        if (!pointerInsideOverlay && _hudState.value.commandIslandVisible && !_hudState.value.quickMenuVisible) scheduleAutoHide()
        else if (pointerInsideOverlay) autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
    }

    private inline fun <reified T : Enum<T>> parseEnumExtra(key: String, fallback: T): T {
        val raw = game.intent.getStringExtra(key) ?: return fallback
        return enumValues<T>().firstOrNull { it.name == raw } ?: fallback
    }

    companion object {
        const val EXTRA_DESKTOP_MODE = "dev.tortugas.artemis.desktop.EXTRA_DESKTOP_MODE"
        const val EXTRA_WINDOW_MODE = "dev.tortugas.artemis.desktop.EXTRA_WINDOW_MODE"
        const val EXTRA_RETURN_PACKAGE = "dev.tortugas.artemis.desktop.EXTRA_RETURN_PACKAGE"
        const val EXTRA_IS_RESIZE_RECONNECT = "dev.tortugas.artemis.desktop.EXTRA_IS_RESIZE_RECONNECT"
    }
}
