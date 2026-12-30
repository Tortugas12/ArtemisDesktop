package dev.tortugas.artemis.desktop.bridge

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import com.limelight.computers.ComputerManagerService.ComputerManagerBinder
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvApp
import com.limelight.utils.ServerHelper
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.SavedWindow
import dev.tortugas.artemis.desktop.domain.WindowMode

internal typealias StartIntentFactory = (Activity, NvApp, ComputerDetails, ComputerManagerBinder, Boolean) -> Intent

/** One launch, with anything the library or a link chose for this session only. Null means "use the saved choice". */
internal data class StreamLaunchOptions(
    val mode: LaunchModeHint = LaunchModeHint.AUTO,
    val window: WindowMode? = null,
    val virtualDisplay: Boolean? = null,
    val size: Pair<Int, Int>? = null,
    val fps: Int? = null,
    val returnPackage: String? = null
)

/** Starts the stream window. The library and launch links share it, so both honour the same saved choices. */
internal object StreamLauncher {
    // ActivityOptions.setLaunchWindowingMode is not public; the system reads the same value from this key.
    private const val KEY_WINDOWING_MODE = "android.activity.windowingMode"
    private const val WINDOWING_MODE_FREEFORM = 5
    private const val DEFAULT_WIDTH_DP = 1280
    private const val DEFAULT_HEIGHT_DP = 800
    private const val MAX_DISPLAY_FRACTION = 0.85f

    fun launch(
        activity: Activity,
        details: ComputerDetails,
        binder: ComputerManagerBinder,
        app: AppEntry,
        prefs: DesktopPreferences,
        options: StreamLaunchOptions,
        createStartIntent: StartIntentFactory = ServerHelper::createStartIntent
    ) {
        val mode = prefs.resolveInputMode(app, options.mode)
        val window = prefs.resolveWindowMode(app, options.window)
        val launchPrefs = options.fps?.let { prefs.copy(preferredRefreshRate = it) } ?: prefs
        DesktopPrefsRepository.syncToLegacyPrefs(activity, launchPrefs, inputMode = mode, windowMode = window)
        val saved = prefs.savedWindow?.takeIf { window == WindowMode.WINDOWED && !prefs.autoResizeOnWindowChange }
        (options.size ?: saved?.let { it.streamWidth to it.streamHeight })?.let { (w, h) -> DesktopPrefsRepository.saveWindowResolutionForNextLaunch(activity, w, h, commitSync = true) }

        val nvApp = NvApp(app.name, app.appUuid, app.appId, app.isHdrSupported)
        val intent = createStartIntent(activity, nvApp, details, binder, prefs.resolveVirtualDisplay(app, options.virtualDisplay))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Without this flag Android ignores the size below and copies the window this was started from.
        // The stream stays single: its launch mode still finds a window that is already open.
        if (window == WindowMode.WINDOWED) intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        intent.putExtra(DesktopSessionHost.EXTRA_DESKTOP_MODE, mode.name)
        intent.putExtra(DesktopSessionHost.EXTRA_WINDOW_MODE, window.name)
        options.fps?.let { intent.putExtra(DesktopSessionHost.EXTRA_FPS, it) }
        options.returnPackage?.takeIf { it.isNotBlank() }?.let { intent.putExtra(DesktopSessionHost.EXTRA_RETURN_PACKAGE, it) }
        activity.startActivity(intent, if (window == WindowMode.WINDOWED) windowedOptions(activity, saved) else null)
    }

    /** The size a new stream window opens at. */
    fun newWindowSize(context: Context, saved: SavedWindow?): Pair<Int, Int> {
        val density = context.resources.displayMetrics.density
        val panel = DesktopWindowController.detectBestDisplayMode(context)
        val maxFraction = if (saved != null) 1f else MAX_DISPLAY_FRACTION
        return minOf(saved?.windowWidth ?: (DEFAULT_WIDTH_DP * density).toInt(), (panel.width * maxFraction).toInt()) to
            minOf(saved?.windowHeight ?: (DEFAULT_HEIGHT_DP * density).toInt(), (panel.height * maxFraction).toInt())
    }

    /** Without these, a new task copies the full screen state of the window it was started from. */
    private fun windowedOptions(activity: Activity, saved: SavedWindow?): Bundle {
        val panel = DesktopWindowController.detectBestDisplayMode(activity)
        val (w, h) = newWindowSize(activity, saved)
        val left = (panel.width - w) / 2
        val top = (panel.height - h) / 2
        return ActivityOptions.makeBasic().setLaunchBounds(Rect(left, top, left + w, top + h)).toBundle()
            .apply { putInt(KEY_WINDOWING_MODE, WINDOWING_MODE_FREEFORM) }
    }
}
