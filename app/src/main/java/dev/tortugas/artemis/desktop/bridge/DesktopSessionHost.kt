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
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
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
    private var contentRootRef: View? = null
    private var contentLayoutListener: View.OnLayoutChangeListener? = null
    private var returnPackage: String? = null
    private var statusBannerRunnable: Runnable? = null
    private var pendingDpiRunnable: Runnable? = null
    private var attachTimestampMs = 0L
    private var lastRequestedResize: Pair<Int, Int>? = null
    private var sessionRegistered = false

    private val _hudState = MutableStateFlow(SessionHudState())
    val hudState: StateFlow<SessionHudState> = _hudState.asStateFlow()

    fun attach(container: StreamContainer, connection: NvConnection?, translator: KeyboardTranslator?, http: NvHTTP?) {
        httpConn = http; attachTimestampMs = SystemClock.elapsedRealtime(); lastRequestedResize = null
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
        contentLayoutListener?.let { contentRootRef?.removeOnLayoutChangeListener(it) }
        val contentRoot = game.findViewById<View>(android.R.id.content) ?: container
        val layoutListener = View.OnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (SystemClock.elapsedRealtime() - attachTimestampMs < 1500L) return@OnLayoutChangeListener
            windowController.onSurfaceSizeChanged(r - l, b - t, game.streamWidth, game.streamHeight, _hudState.value.windowMode, prefsRepo.current, _hudState.value.inputMode) { suggested ->
                if (suggested == null) { _hudState.value = _hudState.value.copy(resizePromptSize = null); return@onSurfaceSizeChanged }
                if (suggested == lastRequestedResize) return@onSurfaceSizeChanged
                if (prefsRepo.current.autoResizeOnWindowChange) triggerResizeReconnect(suggested.first, suggested.second)
                else _hudState.value = _hudState.value.copy(resizePromptSize = suggested)
            }
        }
        contentRootRef = contentRoot; contentLayoutListener = layoutListener; contentRoot.addOnLayoutChangeListener(layoutListener)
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

    fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        val actual = if (isInMultiWindowMode) WindowMode.WINDOWED else WindowMode.BORDERLESS_FULLSCREEN
        val prefs = prefsRepo.current
        _hudState.value = _hudState.value.copy(
            windowMode = actual, activeScalingStrategy = prefs.activeScalingStrategy(actual),
            activeIntegerScale = prefs.activeIntegerScale(actual), activeNativeDpiPercent = prefs.activeNativeDpiPercent(actual)
        )
        if (isInMultiWindowMode) windowController.applyWindowMode(WindowMode.WINDOWED, fromUserInput = false)
        if (_hudState.value.inputMode == InputMode.DESKTOP_ABSOLUTE && SystemClock.elapsedRealtime() - attachTimestampMs >= 1500L) {
            if (!applyLiveDisplayChange(prefs, _hudState.value.inputMode, actual, if (isInMultiWindowMode) "Windowed" else "Fullscreen")) {
                scheduleAutoDpiCommand(delayMs = 150L)
            }
        }
    }

    fun onConnectionStarted() {
        inputController?.reapplyAfterConnect(prefsRepo.current)
        scheduleAutoDpiCommand(delayMs = 350L)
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
        contentLayoutListener?.let { contentRootRef?.removeOnLayoutChangeListener(it) }
        contentRootRef = null; contentLayoutListener = null
        statusBannerRunnable?.let { mainHandler.removeCallbacks(it) }; statusBannerRunnable = null
        pendingDpiRunnable?.let { mainHandler.removeCallbacks(it) }; pendingDpiRunnable = null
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
        overlayView?.apply {
            isFocusable = visible; isFocusableInTouchMode = visible
            if (visible) post { requestFocus() }
        }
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
        val reconnected = applyLiveDisplayChange(prefs, next, _hudState.value.windowMode, if (next == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode")
        if (!reconnected && next == InputMode.DESKTOP_ABSOLUTE) scheduleAutoDpiCommand(delayMs = 100L)
    }
    override fun onSetScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int) {
        val curWin = _hudState.value.windowMode
        val updated = prefsRepo.update { it.withScalingForWindowMode(curWin, strategy, integerScale) }
        val activeStrat = updated.activeScalingStrategy(curWin); val activeScale = updated.activeIntegerScale(curWin)
        _hudState.value = _hudState.value.copy(activeScalingStrategy = activeStrat, activeIntegerScale = activeScale, activeNativeDpiPercent = updated.activeNativeDpiPercent(curWin))
        val badge = if (activeStrat == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) "Vibepollo DPI (1:1)" else "Integer ${activeScale}x"
        if (_hudState.value.inputMode == InputMode.GAMING_CAPTURED) { showStatusToast("Saved $badge for Desktop Mode"); return }
        setCommandIslandVisible(visible = false, openQuick = false)
        if (!applyLiveDisplayChange(updated, _hudState.value.inputMode, curWin, badge) && activeStrat == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
            scheduleAutoDpiCommand(delayMs = 50L)
        }
    }
    override fun onSetNativeDpiPercent(dpiPercent: Int) {
        val curWin = _hudState.value.windowMode
        val wasInteger = _hudState.value.activeScalingStrategy == DesktopScalingStrategy.INTEGER_SCALING
        val updated = prefsRepo.update { it.withNativeDpiForWindowMode(curWin, dpiPercent) }
        val safeDpi = updated.activeNativeDpiPercent(curWin)
        _hudState.value = _hudState.value.copy(activeScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, activeNativeDpiPercent = safeDpi)
        val label = if (safeDpi == 0) "Vibepollo DPI (Host Default)" else "Vibepollo DPI ${safeDpi}%"
        if (_hudState.value.inputMode == InputMode.GAMING_CAPTURED) { showStatusToast("Saved $label for Desktop Mode"); return }
        setCommandIslandVisible(visible = false, openQuick = false)
        if (wasInteger) { applyLiveDisplayChange(updated, _hudState.value.inputMode, curWin, label); return }
        if (safeDpi == 0) { showStatusToast(label); return }
        val cmdId = DisplayResolutionCalculator.findDpiServerCommandId(_hudState.value.serverCommands, safeDpi)
        if (cmdId != null) { game.sendExecServerCmd(cmdId); showStatusToast("Windows DPI -> ${safeDpi}%") }
        else showStatusToast("Add 'DPI ${safeDpi}%' Server Command in Vibepollo", 2600L)
    }
    private fun scheduleAutoDpiCommand(delayMs: Long) {
        pendingDpiRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            pendingDpiRunnable = null
            val hud = _hudState.value
            if (hud.inputMode != InputMode.DESKTOP_ABSOLUTE || hud.activeScalingStrategy != DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) return@Runnable
            if (hud.activeNativeDpiPercent <= 0) return@Runnable
            DisplayResolutionCalculator.findDpiServerCommandId(hud.serverCommands, hud.activeNativeDpiPercent)?.let { game.sendExecServerCmd(it) }
        }
        pendingDpiRunnable = r; mainHandler.postDelayed(r, delayMs)
    }
    override fun onSetAspectRatio(aspectRatio: AspectRatioMode) {
        val updated = prefsRepo.update { it.copy(aspectRatio = aspectRatio) }
        _hudState.value = _hudState.value.copy(aspectRatio = updated.aspectRatio)
        setCommandIslandVisible(visible = false, openQuick = false)
        applyLiveDisplayChange(updated, _hudState.value.inputMode, _hudState.value.windowMode, "Aspect ${updated.aspectRatio.shortLabel}")
    }
    private fun applyLiveDisplayChange(prefs: DesktopPreferences, mode: InputMode, targetWindowMode: WindowMode, label: String): Boolean {
        val probe = DesktopWindowController.detectBestDisplayMode(game)
        val winW = if (targetWindowMode == WindowMode.WINDOWED) contentRootRef?.width?.takeIf { it > 0 } else null
        val winH = if (targetWindowMode == WindowMode.WINDOWED) contentRootRef?.height?.takeIf { it > 0 } else null
        val effectivePreset = if (targetWindowMode == WindowMode.WINDOWED && prefs.displayPreset == DisplayPreset.AUTO_MATCH_DISPLAY) DisplayPreset.MATCH_WINDOW_SIZE else prefs.displayPreset
        val target = DisplayResolutionCalculator.compute(effectivePreset, prefs.aspectRatio, prefs.activeScalingStrategy(targetWindowMode), prefs.activeIntegerScale(targetWindowMode), mode, probe.width, probe.height, winW, winH)
        if (target.width == game.streamWidth && target.height == game.streamHeight) { showStatusToast("$label (${target.label})"); return false }
        triggerResizeReconnect(target.width, target.height); return true
    }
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
    override fun onToggleStatsHud() {
        val nextVisible = !_hudState.value.statsHudVisible
        _hudState.value = _hudState.value.copy(statsHudVisible = nextVisible)
        game.setDesktopPerfStatsEnabled(nextVisible)
    }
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
    override fun onAcceptResizeToWindow(width: Int, height: Int) = triggerResizeReconnect(width, height)
    private fun triggerResizeReconnect(width: Int, height: Int) {
        val (savedW, savedH) = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, width, height, commitSync = true)
        lastRequestedResize = savedW to savedH; _hudState.value = _hudState.value.copy(resizePromptSize = null)
        game.intent.putExtra(EXTRA_WINDOW_MODE, _hudState.value.windowMode.name); game.intent.putExtra(EXTRA_DESKTOP_MODE, _hudState.value.inputMode.name)
        game.intent.putExtra(EXTRA_IS_RESIZE_RECONNECT, true); showStatusToast("Adjusting display to ${savedW}x${savedH}…", 1200L); game.reconnectForDesktopResize()
    }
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
