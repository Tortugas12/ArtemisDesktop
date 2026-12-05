package dev.tortugas.artemis.desktop.bridge

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.OutcomeReceiver
import android.view.Display
import android.view.PointerIcon
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.WindowMode

data class DisplayProbeResult(
    val width: Int,
    val height: Int,
    val maxRefreshRateHz: Int
)

class DesktopWindowController(private val activity: Activity) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingResizeRunnable: Runnable? = null

    fun applyWindowMode(
        mode: WindowMode,
        fromUserInput: Boolean = false,
        onResult: ((enteredFullscreen: Boolean, statusMessage: String?) -> Unit)? = null
    ) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val wantFullscreen = mode != WindowMode.WINDOWED

        if (fromUserInput && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val req = if (wantFullscreen) {
                Activity.FULLSCREEN_MODE_REQUEST_ENTER
            } else {
                Activity.FULLSCREEN_MODE_REQUEST_EXIT
            }
            activity.requestFullscreenMode(req, object : OutcomeReceiver<Void, Throwable> {
                override fun onResult(result: Void?) {
                    activity.runOnUiThread {
                        applyInsets(window, controller, mode)
                        onResult?.invoke(wantFullscreen, if (wantFullscreen) "Fullscreen Mode" else "Windowed Mode")
                    }
                }

                override fun onError(error: Throwable) {
                    activity.runOnUiThread {
                        val actualFullscreen = !activity.isInMultiWindowMode
                        applyInsets(window, controller, if (actualFullscreen) mode else WindowMode.WINDOWED)
                        val msg = if (wantFullscreen && !actualFullscreen) null else if (wantFullscreen) "Fullscreen Mode" else "Windowed Mode"
                        onResult?.invoke(actualFullscreen, msg)
                    }
                }
            })
        } else {
            applyInsets(window, controller, mode)
            onResult?.invoke(!activity.isInMultiWindowMode, null)
        }
    }

    private fun applyInsets(window: Window, controller: WindowInsetsControllerCompat, mode: WindowMode) {
        when (mode) {
            WindowMode.WINDOWED -> {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            WindowMode.BORDERLESS_FULLSCREEN -> {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            WindowMode.EXCLUSIVE_FULLSCREEN -> {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    fun applyCursorVisibility(targetView: View, hideLocalCursor: Boolean) {
        val iconType = if (hideLocalCursor) PointerIcon.TYPE_NULL else PointerIcon.TYPE_ARROW
        targetView.pointerIcon = PointerIcon.getSystemIcon(activity, iconType)
    }

    fun onSurfaceSizeChanged(
        newWidth: Int,
        newHeight: Int,
        streamWidth: Int,
        streamHeight: Int,
        windowMode: WindowMode,
        prefs: DesktopPreferences,
        inputMode: InputMode,
        onSuggestResize: (Pair<Int, Int>?) -> Unit
    ) {
        pendingResizeRunnable?.let { mainHandler.removeCallbacks(it) }
        if (windowMode != WindowMode.WINDOWED || newWidth <= 0 || newHeight <= 0) {
            onSuggestResize(null)
            return
        }
        val probe = detectBestDisplayMode(activity)
        val effectivePreset = if (prefs.displayPreset == DisplayPreset.AUTO_MATCH_DISPLAY) {
            DisplayPreset.MATCH_WINDOW_SIZE
        } else {
            prefs.displayPreset
        }
        val computed = DisplayResolutionCalculator.compute(
            preset = effectivePreset,
            aspectRatio = prefs.aspectRatio,
            scalingStrategy = prefs.activeScalingStrategy(windowMode),
            integerScale = prefs.activeIntegerScale(windowMode),
            inputMode = inputMode,
            panelWidth = probe.width,
            panelHeight = probe.height,
            windowWidth = newWidth,
            windowHeight = newHeight
        )
        if (!DisplayResolutionCalculator.shouldTriggerResize(computed.width, computed.height, streamWidth, streamHeight)) {
            onSuggestResize(null)
            return
        }
        val targetResolution = computed.width to computed.height
        val runnable = Runnable {
            onSuggestResize(targetResolution)
        }
        pendingResizeRunnable = runnable
        mainHandler.postDelayed(runnable, RESIZE_DEBOUNCE_MS)
    }

    fun destroy() {
        pendingResizeRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingResizeRunnable = null
    }

    companion object {
        private const val RESIZE_DEBOUNCE_MS = 550L

        fun detectBestDisplayMode(context: Context): DisplayProbeResult {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val current = display?.mode
            val maxHz = display?.supportedModes
                ?.maxOfOrNull { it.refreshRate.toInt() }
                ?.coerceAtLeast(60)
                ?: 60
            return DisplayProbeResult(
                width = current?.physicalWidth ?: 1920,
                height = current?.physicalHeight ?: 1080,
                maxRefreshRateHz = if (maxHz >= 115) 120 else 60
            )
        }
    }
}
