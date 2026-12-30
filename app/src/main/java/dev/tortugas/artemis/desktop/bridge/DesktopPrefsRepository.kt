package dev.tortugas.artemis.desktop.bridge

import android.content.Context
import android.content.SharedPreferences
import android.hardware.display.DisplayManager
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import android.view.Display
import dev.tortugas.artemis.desktop.domain.AudioChannelConfig
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopPreferencesCodec
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.VideoCodecPref
import dev.tortugas.artemis.desktop.domain.WindowMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DesktopPrefsRepository(private val appContext: Context) {
    private val store: SharedPreferences =
        appContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    // Must come before _preferences: loadInitial() reports a damaged file here
    private val _lastLoadError = MutableStateFlow<String?>(null)
    val lastLoadError: StateFlow<String?> = _lastLoadError.asStateFlow()

    private val _preferences = MutableStateFlow(loadInitial())
    val preferences: StateFlow<DesktopPreferences> = _preferences.asStateFlow()

    val current: DesktopPreferences
        get() = _preferences.value

    private fun loadInitial(): DesktopPreferences {
        val raw = store.getString(KEY_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = DesktopPreferences.snapdragonDefaults()
            persist(defaults)
            syncToLegacyPrefs(appContext, defaults)
            return defaults
        }
        return when (val decoded = DesktopPreferencesCodec.decode(raw)) {
            is DesktopResult.Success -> {
                syncToLegacyPrefs(appContext, decoded.value)
                decoded.value
            }
            is DesktopResult.Failure -> {
                // Keep the damaged text for diagnosis and start clean, so the next start is normal
                store.edit { putString(KEY_DAMAGED_JSON, raw) }
                _lastLoadError.value = "Your settings file was damaged, so settings were reset to defaults. Paired PCs are not affected."
                DesktopPreferences.snapdragonDefaults().also { persist(it); syncToLegacyPrefs(appContext, it) }
            }
        }
    }

    fun clearLoadError() { _lastLoadError.value = null }

    fun update(transform: (DesktopPreferences) -> DesktopPreferences): DesktopPreferences {
        val next = transform(_preferences.value).droppingStaleWindow(_preferences.value).sanitized()
        _preferences.value = next
        persist(next)
        syncToLegacyPrefs(appContext, next)
        return next
    }

    fun resetToSnapdragonDefaults(): DesktopPreferences {
        val defaults = DesktopPreferences.snapdragonDefaults()
        _preferences.value = defaults
        persist(defaults)
        syncToLegacyPrefs(appContext, defaults)
        return defaults
    }

    private fun persist(prefs: DesktopPreferences) {
        store.edit {
            putString(KEY_JSON, DesktopPreferencesCodec.encode(prefs))
        }
    }

    companion object {
        private const val PREFS_FILE = "artemis_desktop_prefs"
        private const val KEY_JSON = "desktop_preferences_v1"
        private const val KEY_DAMAGED_JSON = "desktop_preferences_v1_damaged"

        @Volatile
        private var instance: DesktopPrefsRepository? = null

        fun getInstance(context: Context): DesktopPrefsRepository {
            return instance ?: synchronized(this) {
                instance ?: DesktopPrefsRepository(context.applicationContext).also { instance = it }
            }
        }

        fun syncToLegacyPrefs(
            context: Context,
            prefs: DesktopPreferences,
            inputMode: InputMode = InputMode.DESKTOP_ABSOLUTE,
            windowMode: WindowMode = prefs.windowMode,
            windowBounds: Pair<Int, Int>? = null
        ) {
            val legacy = PreferenceManager.getDefaultSharedPreferences(context)
            val computed = resolveTargetResolution(context, prefs, inputMode, windowMode, windowBounds)
            val targetFps = resolveTargetRefreshRate(context, prefs.preferredRefreshRate)

            val videoFormat = when (prefs.videoCodec) {
                VideoCodecPref.AUTO -> "auto"
                VideoCodecPref.AV1 -> "forceav1"
                VideoCodecPref.HEVC -> "forceh265"
                VideoCodecPref.H264 -> "neverh265"
            }
            val audioConfig = when (prefs.audioConfig) {
                AudioChannelConfig.STEREO -> "2"
                AudioChannelConfig.SURROUND_51 -> "51"
                AudioChannelConfig.SURROUND_71 -> "71"
            }

            legacy.edit {
                putString("list_resolution", computed.label)
                putString("list_fps", targetFps.toString())
                putInt("seekbar_bitrate_kbps", prefs.bitrateMbps * 1000)
                putInt("seekbar_metered_bitrate_kbps", prefs.meteredBitrateMbps * 1000)
                putString("video_format", videoFormat)
                putBoolean("checkbox_ultra_low_latency", prefs.qualcommUllDecoder)
                putBoolean("checkbox_enable_hdr", prefs.hdr10BitEnabled)
                putBoolean("checkbox_use_virtual_display", prefs.useVirtualDisplay)
                putString("list_video_scale_mode", "fit")
                putString("list_audio_config", audioConfig)
                putBoolean("checkbox_full_screen", prefs.windowMode != WindowMode.WINDOWED)
                putBoolean("checkbox_multi_controller", prefs.multiControllerEnabled)
                putBoolean("checkbox_enable_rumble", prefs.gamepadRumbleEnabled)
                // ApolloClipboardBridge does the syncing; the older code would send everything a second time
                putBoolean("checkbox_smart_clipboard_sync", false)
                putBoolean("checkbox_smart_clipboard_sync_toast", false)
                putBoolean("checkbox_show_onscreen_controls", false)
                putBoolean("checkbox_enable_floating_button", false)
                putBoolean("checkbox_show_overlay_zoom_toggle_button", false)
                putBoolean("checkbox_mouse_nav_buttons", true)
                putBoolean("checkbox_unlock_fps", targetFps > 60)
                putBoolean("checkbox_enable_quit_dialog", false)
            }
        }

        fun resolveTargetResolution(
            context: Context,
            prefs: DesktopPreferences,
            inputMode: InputMode = InputMode.DESKTOP_ABSOLUTE,
            windowMode: WindowMode = prefs.windowMode,
            windowBounds: Pair<Int, Int>? = null
        ) = DisplayResolutionCalculator.compute(
            preset = prefs.displayPreset,
            aspectRatio = prefs.aspectRatio,
            scalingStrategy = prefs.activeScalingStrategy(windowMode),
            integerScale = prefs.activeIntegerScale(windowMode),
            inputMode = inputMode,
            panelWidth = probePanelSize(context).first,
            panelHeight = probePanelSize(context).second,
            windowWidth = windowBounds?.first,
            windowHeight = windowBounds?.second
        )

        private fun probePanelSize(context: Context): Pair<Int, Int> {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val mode = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.mode
            return if (mode != null &&
                mode.physicalWidth >= DisplayResolutionCalculator.MIN_WIDTH &&
                mode.physicalHeight >= DisplayResolutionCalculator.MIN_HEIGHT
            ) {
                mode.physicalWidth to mode.physicalHeight
            } else {
                1920 to 1080
            }
        }

        fun saveWindowResolutionForNextLaunch(
            context: Context,
            width: Int,
            height: Int,
            commitSync: Boolean = false
        ): Pair<Int, Int> {
            val evenW = (width and 1.inv()).coerceAtLeast(640)
            val evenH = (height and 1.inv()).coerceAtLeast(360)
            PreferenceManager.getDefaultSharedPreferences(context).edit(commit = commitSync) {
                putString("list_resolution", "${evenW}x${evenH}")
            }
            return evenW to evenH
        }

        private fun resolveTargetRefreshRate(context: Context, preferredHz: Int): Int {
            if (preferredHz > 0) return preferredHz
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val rate = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.mode?.refreshRate ?: 60f
            return if (rate >= 100f) 120 else 60
        }
    }
}
