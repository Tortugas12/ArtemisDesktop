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

    private val _hudState = MutableStateFlow(SessionHudState())
    val hudState: StateFlow<SessionHudState> = _hudState.asStateFlow()

    fun attach(container: StreamContainer, connection: NvConnection?, translator: KeyboardTranslator?, http: NvHTTP?) {
        httpConn = http
        attachTimestampMs = SystemClock.elapsedRealtime()
        lastRequestedResize = null
        val prefs = prefsRepo.current
        val initialInputMode = parseEnumExtra(EXTRA_DESKTOP_MODE, InputMode.DESKTOP_ABSOLUTE)
        val initialWindowMode = parseEnumExtra(EXTRA_WINDOW_MODE, prefs.windowMode)
        returnPackage = game.intent.getStringExtra(EXTRA_RETURN_PACKAGE)
        val cmds = (game.serverCmds ?: emptyList()).mapIndexed { idx, name -> ServerCommandEntry(idx.toString(), name) }

        _hudState.value = SessionHudState(
            hostName = game.intent.getStringExtra(Game.EXTRA_PC_NAME) ?: "Remote Host",
            appName = game.intent.getStringExtra(Game.EXTRA_APP_NAME) ?: "Stream",
            inputMode = initialInputMode,
            windowMode = initialWindowMode,
            serverCommands = cmds
        )
        if (prefs.showShortcutHintsOnStart) {
            showStatusToast("Ctrl+Alt+Shift+M Mode • Ctrl+Alt+Shift+X Island", 3000L)
        }

        hardwareMonitor.start()
        scope.launch {
            hardwareMonitor.state.collect { hw ->
                _hudState.value = _hudState.value.copy(activeInputSource = hw.activeSource, connectedGamepadCount = hw.gamepadCount)
            }
        }
        windowController.applyWindowMode(initialWindowMode)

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
                if (suggested == null) {
                    _hudState.value = _hudState.value.copy(resizePromptSize = null)
                    return@onSurfaceSizeChanged
                }
                if (suggested == lastRequestedResize) return@onSurfaceSizeChanged
                val (targetW, targetH) = suggested
                if (prefsRepo.current.autoResizeOnWindowChange) {
                    lastRequestedResize = suggested
                    DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, targetW, targetH)
                    showStatusToast("Adjusting display to ${targetW}x${targetH}…", 1200L)
                    game.reconnectForDesktopResize()
                } else {
                    _hudState.value = _hudState.value.copy(resizePromptSize = suggested)
                }
            }
        }
        attachNonFocusableOverlay()
    }

    private fun attachNonFocusableOverlay() {
        val root = game.findViewById<ViewGroup>(android.R.id.content) ?: return
        val compose = ComposeView(game).apply {
            isFocusable = false
            isFocusableInTouchMode = false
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

    fun onWindowFocusChanged(hasFocus: Boolean) {
        val prefs = prefsRepo.current
        inputController?.onWindowFocusChanged(hasFocus, prefs)
        if (hasFocus) clipboardBridge.onWindowFocusGained(httpConn, prefs.clipboardSyncEnabled) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
        else clipboardBridge.onWindowFocusLost(httpConn, prefs.clipboardSyncEnabled) { _hudState.value = _hudState.value.copy(lastClipboardSyncSummary = it) }
    }

    fun onPerfTextUpdate(rawText: String) {
        val fpsMatch = Regex("FPS[:\\s]+(\\d+)", RegexOption.IGNORE_CASE).find(rawText)
        val decMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*ms", RegexOption.IGNORE_CASE).find(rawText)
        val cur = _hudState.value.stats
        _hudState.value = _hudState.value.copy(
            stats = cur.copy(
                fps = fpsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: cur.fps,
                decodeLatencyMs = decMatch?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: cur.decodeLatencyMs,
                codecLabel = prefsRepo.current.videoCodec.name,
                resolutionLabel = "${game.streamWidth}x${game.streamHeight}"
            )
        )
    }

    fun detach() {
        hoverShowRunnable?.let { mainHandler.removeCallbacks(it) }
        autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        statusBannerRunnable = null
        hardwareMonitor.stop(); windowController.destroy(); scope.cancel(); overlayView = null
    }

    private fun handleShortcut(action: DesktopShortcutAction) {
        when (action) {
            DesktopShortcutAction.QUIT_SESSION -> onDisconnect(quitHostApp = false)
            DesktopShortcutAction.TOGGLE_INPUT_GRAB -> onToggleInputGrab()
            DesktopShortcutAction.TOGGLE_INPUT_MODE -> onToggleInputMode()
            DesktopShortcutAction.TOGGLE_FULLSCREEN -> onToggleWindowMode()
            DesktopShortcutAction.TOGGLE_STATS_HUD -> onToggleStatsHud()
            DesktopShortcutAction.OPEN_QUICK_MENU -> {
                val next = !_hudState.value.commandIslandVisible
                setCommandIslandVisible(next, openQuick = next)
            }
        }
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
        val runnable = Runnable {
            _hudState.value = _hudState.value.copy(statusBanner = null)
            statusBannerRunnable = null
        }
        statusBannerRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)
    }

    override fun onToggleInputMode() {
        val next = if (_hudState.value.inputMode == InputMode.DESKTOP_ABSOLUTE) InputMode.GAMING_CAPTURED else InputMode.DESKTOP_ABSOLUTE
        inputController?.applyMode(next, prefsRepo.current)
        _hudState.value = _hudState.value.copy(inputMode = next)
        showStatusToast(if (next == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode")
    }

    override fun onToggleWindowMode() {
        val next = if (_hudState.value.windowMode == WindowMode.WINDOWED) WindowMode.BORDERLESS_FULLSCREEN else WindowMode.WINDOWED
        _hudState.value = _hudState.value.copy(windowMode = next)
        windowController.applyWindowMode(next, fromUserInput = true) { showStatusToast(it) }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            showStatusToast(if (next == WindowMode.WINDOWED) "Windowed Mode" else "Fullscreen Mode")
        }
    }

    override fun onToggleInputGrab() {
        val c = inputController ?: return
        val nextGrab = !c.isGrabbed
        c.applyMode(c.inputMode, prefsRepo.current, grabOverride = nextGrab)
        showStatusToast(if (nextGrab) "Pointer Captured" else "Pointer Released")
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
        if (!caller.isNullOrBlank() && prefsRepo.current.returnToCallerOnExit) {
            game.packageManager.getLaunchIntentForPackage(caller)?.let { game.startActivity(it) }
        }
    }

    override fun onAcceptResizeToWindow(width: Int, height: Int) {
        val (savedW, savedH) = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, width, height)
        lastRequestedResize = savedW to savedH
        _hudState.value = _hudState.value.copy(resizePromptSize = null)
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
    }
}
