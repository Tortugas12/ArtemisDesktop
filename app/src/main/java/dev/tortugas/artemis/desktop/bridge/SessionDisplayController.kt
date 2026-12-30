package dev.tortugas.artemis.desktop.bridge

import android.os.Handler
import android.os.Looper
import android.view.View
import com.limelight.Game
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.SessionHudState
import dev.tortugas.artemis.desktop.domain.WindowMode
import kotlinx.coroutines.flow.MutableStateFlow

/** Scaling, DPI and aspect-ratio changes made during a stream. */
internal class SessionDisplayController(
    private val game: Game,
    private val prefsRepo: DesktopPrefsRepository,
    private val hud: MutableStateFlow<SessionHudState>,
    private val container: () -> View?,
    private val closeIsland: () -> Unit,
    private val toast: (String, Long) -> Unit,
    private val reconnect: (Int, Int, String) -> Unit,
    /** Called when the wanted resolution is the current one, so an earlier queued change is dropped. */
    private val keepCurrent: (Int, Int) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingDpiRunnable: Runnable? = null

    fun cancelPending() {
        pendingDpiRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingDpiRunnable = null
    }

    fun setScalingProfile(strategy: DesktopScalingStrategy, integerScale: Int) {
        val curWin = hud.value.windowMode
        val updated = prefsRepo.update { it.withScalingForWindowMode(curWin, strategy, integerScale) }
        val activeStrat = updated.activeScalingStrategy(curWin); val activeScale = updated.activeIntegerScale(curWin)
        hud.value = hud.value.copy(activeScalingStrategy = activeStrat, activeIntegerScale = activeScale, activeNativeDpiPercent = updated.activeNativeDpiPercent(curWin))
        val badge = if (activeStrat == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) "Vibepollo DPI (1:1)" else "Integer ${activeScale}x"
        if (hud.value.inputMode == InputMode.GAMING_CAPTURED) { toast("Saved $badge for Desktop Mode", TOAST_MS); return }
        closeIsland()
        if (!applyLiveChange(updated, hud.value.inputMode, curWin, badge) && activeStrat == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
            scheduleAutoDpiCommand(delayMs = 50L)
        }
    }
    fun setNativeDpiPercent(dpiPercent: Int) {
        val curWin = hud.value.windowMode
        val wasInteger = hud.value.activeScalingStrategy == DesktopScalingStrategy.INTEGER_SCALING
        val updated = prefsRepo.update { it.withNativeDpiForWindowMode(curWin, dpiPercent) }
        val safeDpi = updated.activeNativeDpiPercent(curWin)
        hud.value = hud.value.copy(activeScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, activeNativeDpiPercent = safeDpi)
        val label = if (safeDpi == 0) "Vibepollo DPI (Host Default)" else "Vibepollo DPI ${safeDpi}%"
        if (hud.value.inputMode == InputMode.GAMING_CAPTURED) { toast("Saved $label for Desktop Mode", TOAST_MS); return }
        closeIsland()
        if (wasInteger) { applyLiveChange(updated, hud.value.inputMode, curWin, label); return }
        if (safeDpi == 0) { toast(label, TOAST_MS); return }
        val cmdId = DisplayResolutionCalculator.findDpiServerCommandId(hud.value.serverCommands, safeDpi)
        if (cmdId != null) { game.sendExecServerCmd(cmdId); toast("Windows DPI -> ${safeDpi}%", TOAST_MS) }
        else toast("Add 'DPI ${safeDpi}%' Server Command in Vibepollo", 2600L)
    }
    fun scheduleAutoDpiCommand(delayMs: Long) {
        pendingDpiRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            pendingDpiRunnable = null
            val now = hud.value
            if (now.inputMode != InputMode.DESKTOP_ABSOLUTE || now.activeScalingStrategy != DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) return@Runnable
            if (now.activeNativeDpiPercent <= 0) return@Runnable
            DisplayResolutionCalculator.findDpiServerCommandId(now.serverCommands, now.activeNativeDpiPercent)?.let { game.sendExecServerCmd(it) }
        }
        pendingDpiRunnable = r; mainHandler.postDelayed(r, delayMs)
    }
    fun setAspectRatio(aspectRatio: AspectRatioMode) {
        val updated = prefsRepo.update { it.copy(aspectRatio = aspectRatio) }
        hud.value = hud.value.copy(aspectRatio = updated.aspectRatio)
        closeIsland()
        applyLiveChange(updated, hud.value.inputMode, hud.value.windowMode, "Aspect ${updated.aspectRatio.shortLabel}")
    }
    fun applyLiveChange(prefs: DesktopPreferences, mode: InputMode, targetWindowMode: WindowMode, label: String): Boolean {
        val probe = DesktopWindowController.detectBestDisplayMode(game)
        val winW = if (targetWindowMode == WindowMode.WINDOWED) container()?.width?.takeIf { it > 0 } else null
        val winH = if (targetWindowMode == WindowMode.WINDOWED) container()?.height?.takeIf { it > 0 } else null
        val effectivePreset = if (targetWindowMode == WindowMode.WINDOWED && prefs.displayPreset == DisplayPreset.AUTO_MATCH_DISPLAY) DisplayPreset.MATCH_WINDOW_SIZE else prefs.displayPreset
        val target = DisplayResolutionCalculator.compute(effectivePreset, prefs.aspectRatio, prefs.activeScalingStrategy(targetWindowMode), prefs.activeIntegerScale(targetWindowMode), mode, probe.width, probe.height, winW, winH)
        if (target.width == game.streamWidth && target.height == game.streamHeight) { keepCurrent(target.width, target.height); toast("$label (${target.label})", TOAST_MS); return false }
        reconnect(target.width, target.height, label); return true
    }

    private companion object { const val TOAST_MS = 1800L }
}
