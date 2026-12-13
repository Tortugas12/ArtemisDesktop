package dev.tortugas.artemis.desktop.bridge

import android.os.Handler
import android.os.SystemClock
import android.view.View
import com.limelight.Game
import com.limelight.ui.StreamContainer
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.SessionHudState
import dev.tortugas.artemis.desktop.domain.WindowMode
import kotlinx.coroutines.flow.MutableStateFlow

internal class DesktopDisplayCoordinator(
    private val game: Game,
    private val prefsRepo: DesktopPrefsRepository,
    private val windowController: DesktopWindowController,
    private val mainHandler: Handler,
    private val hudState: MutableStateFlow<SessionHudState>,
    private val setCommandIslandVisible: (visible: Boolean, openQuick: Boolean) -> Unit,
    private val showStatusToast: (message: String, durationMs: Long) -> Unit
) {
    private var contentRootRef: View? = null
    private var contentLayoutListener: View.OnLayoutChangeListener? = null
    private var pendingDpiRunnable: Runnable? = null
    private var lastRequestedResize: Pair<Int, Int>? = null
    private var attachTimestampMs = 0L

    fun attachLayoutObserver(container: StreamContainer) {
        attachTimestampMs = SystemClock.elapsedRealtime()
        lastRequestedResize = null
        detachLayoutObserver()
        val contentRoot = game.findViewById<View>(android.R.id.content) ?: container
        val listener = View.OnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (SystemClock.elapsedRealtime() - attachTimestampMs < 1500L) return@OnLayoutChangeListener
            windowController.onSurfaceSizeChanged(
                r - l, b - t, game.streamWidth, game.streamHeight,
                hudState.value.windowMode, prefsRepo.current, hudState.value.inputMode,
                ::handleSuggestedResize
            )
        }
        contentRootRef = contentRoot
        contentLayoutListener = listener
        contentRoot.addOnLayoutChangeListener(listener)
    }

    fun detachLayoutObserver() {
        contentLayoutListener?.let { contentRootRef?.removeOnLayoutChangeListener(it) }
        contentRootRef = null
        contentLayoutListener = null
    }

    fun destroy() {
        detachLayoutObserver()
        pendingDpiRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingDpiRunnable = null
    }

    fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        val actual = if (isInMultiWindowMode) WindowMode.WINDOWED else WindowMode.BORDERLESS_FULLSCREEN
        val prefs = prefsRepo.current
        hudState.value = hudState.value.copy(
            windowMode = actual,
            activeScalingStrategy = prefs.activeScalingStrategy(actual),
            activeIntegerScale = prefs.activeIntegerScale(actual),
            activeNativeDpiPercent = prefs.activeNativeDpiPercent(actual)
        )
        if (isInMultiWindowMode) windowController.applyWindowMode(WindowMode.WINDOWED, fromUserInput = false)
        if (hudState.value.inputMode == InputMode.DESKTOP_ABSOLUTE && SystemClock.elapsedRealtime() - attachTimestampMs >= 1500L) {
            if (!applyLiveDisplayChange(prefs, hudState.value.inputMode, actual, if (isInMultiWindowMode) "Windowed" else "Fullscreen")) {
                scheduleAutoDpiCommand(delayMs = 150L)
            }
        }
    }

    private fun handleSuggestedResize(suggested: Pair<Int, Int>?) {
        if (suggested == null) {
            hudState.value = hudState.value.copy(resizePromptSize = null)
            return
        }
        if (suggested == lastRequestedResize) return
        if (prefsRepo.current.autoResizeOnWindowChange) triggerResizeReconnect(suggested.first, suggested.second)
        else hudState.value = hudState.value.copy(resizePromptSize = suggested)
    }

    fun onSetScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int) {
        val curWin = hudState.value.windowMode
        val updated = prefsRepo.update { it.withScalingForWindowMode(curWin, strategy, integerScale) }
        val activeStrat = updated.activeScalingStrategy(curWin)
        val activeScale = updated.activeIntegerScale(curWin)
        hudState.value = hudState.value.copy(
            activeScalingStrategy = activeStrat,
            activeIntegerScale = activeScale,
            activeNativeDpiPercent = updated.activeNativeDpiPercent(curWin)
        )
        val badge = if (activeStrat == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) "Vibepollo DPI (1:1)" else "Integer ${activeScale}x"
        if (hudState.value.inputMode == InputMode.GAMING_CAPTURED) {
            showStatusToast("Saved $badge for Desktop Mode", 1800L)
            return
        }
        setCommandIslandVisible(false, false)
        if (!applyLiveDisplayChange(updated, hudState.value.inputMode, curWin, badge) && activeStrat == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
            scheduleAutoDpiCommand(delayMs = 50L)
        }
    }

    fun onSetNativeDpiPercent(dpiPercent: Int) {
        val curWin = hudState.value.windowMode
        val wasInteger = hudState.value.activeScalingStrategy == DesktopScalingStrategy.INTEGER_SCALING
        val updated = prefsRepo.update { it.withNativeDpiForWindowMode(curWin, dpiPercent) }
        val safeDpi = updated.activeNativeDpiPercent(curWin)
        hudState.value = hudState.value.copy(
            activeScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
            activeNativeDpiPercent = safeDpi
        )
        val label = if (safeDpi == 0) "Vibepollo DPI (Host Default)" else "Vibepollo DPI ${safeDpi}%"
        if (hudState.value.inputMode == InputMode.GAMING_CAPTURED) {
            showStatusToast("Saved $label for Desktop Mode", 1800L)
            return
        }
        setCommandIslandVisible(false, false)
        if (wasInteger) {
            applyLiveDisplayChange(updated, hudState.value.inputMode, curWin, label)
            return
        }
        if (safeDpi == 0) {
            showStatusToast(label, 1800L)
            return
        }
        val cmdId = DisplayResolutionCalculator.findDpiServerCommandId(hudState.value.serverCommands, safeDpi)
        if (cmdId != null) {
            game.sendExecServerCmd(cmdId)
            showStatusToast("Windows DPI -> ${safeDpi}%", 1800L)
        } else {
            showStatusToast("Add 'DPI ${safeDpi}%' Server Command in Vibepollo", 2600L)
        }
    }

    fun onSetAspectRatio(aspectRatio: AspectRatioMode) {
        val updated = prefsRepo.update { it.copy(aspectRatio = aspectRatio) }
        hudState.value = hudState.value.copy(aspectRatio = updated.aspectRatio)
        setCommandIslandVisible(false, false)
        applyLiveDisplayChange(updated, hudState.value.inputMode, hudState.value.windowMode, "Aspect ${updated.aspectRatio.shortLabel}")
    }

    fun scheduleAutoDpiCommand(delayMs: Long) {
        pendingDpiRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingDpiRunnable = null
            val hud = hudState.value
            if (hud.inputMode != InputMode.DESKTOP_ABSOLUTE || hud.activeScalingStrategy != DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) return@Runnable
            if (hud.activeNativeDpiPercent <= 0) return@Runnable
            DisplayResolutionCalculator.findDpiServerCommandId(hud.serverCommands, hud.activeNativeDpiPercent)?.let { game.sendExecServerCmd(it) }
        }
        pendingDpiRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun applyLiveDisplayChange(prefs: DesktopPreferences, mode: InputMode, targetWindowMode: WindowMode, label: String): Boolean {
        val probe = DesktopWindowController.detectBestDisplayMode(game)
        val winW = if (targetWindowMode == WindowMode.WINDOWED) contentRootRef?.width?.takeIf { it > 0 } else null
        val winH = if (targetWindowMode == WindowMode.WINDOWED) contentRootRef?.height?.takeIf { it > 0 } else null
        val effectivePreset = if (targetWindowMode == WindowMode.WINDOWED && prefs.displayPreset == DisplayPreset.AUTO_MATCH_DISPLAY) DisplayPreset.MATCH_WINDOW_SIZE else prefs.displayPreset
        val target = DisplayResolutionCalculator.compute(
            effectivePreset, prefs.aspectRatio,
            prefs.activeScalingStrategy(targetWindowMode), prefs.activeIntegerScale(targetWindowMode),
            mode, probe.width, probe.height, winW, winH
        )
        if (target.width == game.streamWidth && target.height == game.streamHeight) {
            showStatusToast("$label (${target.label})", 1800L)
            return false
        }
        triggerResizeReconnect(target.width, target.height)
        return true
    }

    fun triggerResizeReconnect(width: Int, height: Int) {
        val (savedW, savedH) = DesktopPrefsRepository.saveWindowResolutionForNextLaunch(game, width, height, commitSync = true)
        lastRequestedResize = savedW to savedH
        hudState.value = hudState.value.copy(resizePromptSize = null)
        game.intent.putExtra(DesktopSessionHost.EXTRA_WINDOW_MODE, hudState.value.windowMode.name)
        game.intent.putExtra(DesktopSessionHost.EXTRA_DESKTOP_MODE, hudState.value.inputMode.name)
        game.intent.putExtra(DesktopSessionHost.EXTRA_IS_RESIZE_RECONNECT, true)
        showStatusToast("Adjusting display to ${savedW}x${savedH}…", 1200L)
        game.reconnectForDesktopResize()
    }
}
