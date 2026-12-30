package dev.tortugas.artemis.desktop.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class VideoCodecPref(val label: String) {
    AUTO("Auto (AV1 -> HEVC -> H.264)"),
    AV1("AV1"),
    HEVC("HEVC (H.265)"),
    H264("H.264")
}

@Serializable
enum class CursorBehavior(val label: String) {
    HIDE_LOCAL_IN_DESKTOP("Hide Local Cursor Over Stream"),
    SHOW_LOCAL_IN_DESKTOP("Show Local System Cursor")
}

@Serializable
enum class AspectRatioMode(
    val label: String,
    val shortLabel: String,
    val ratio: Double?
) {
    FIT_TO_WINDOW("Fit to Window", "Fit", null),
    RATIO_16_9("16:9", "16:9", 16.0 / 9.0),
    RATIO_16_10("16:10", "16:10", 16.0 / 10.0),
    RATIO_4_3("4:3", "4:3", 4.0 / 3.0),
    RATIO_21_9("21:9", "21:9", 21.0 / 9.0),
    RATIO_32_9("32:9", "32:9", 32.0 / 9.0)
}

@Serializable
enum class DesktopScalingStrategy(val label: String, val shortLabel: String) {
    VIBEPOLLO_NATIVE_DPI("Vibepollo Native DPI (1:1)", "Vibepollo DPI"),
    INTEGER_SCALING("Integer Scaling (1x / 2x / 3x)", "Integer")
}

@Serializable
enum class AudioChannelConfig(val label: String, val channelCount: Int) {
    STEREO("Stereo (2.0)", 2),
    SURROUND_51("Surround (5.1)", 6),
    SURROUND_71("Surround (7.1)", 8)
}

@Serializable
enum class AppModeOverride(val label: String) {
    AUTO("Auto"),
    DESKTOP("Desktop Mode"),
    GAMING("Gaming Mode")
}

/** A stream size and the window it belongs to, both in pixels, kept with "Save for Next Launch". */
@Serializable
data class SavedWindow(val streamWidth: Int, val streamHeight: Int, val windowWidth: Int, val windowHeight: Int)

@Serializable
data class DesktopPreferences(
    val windowMode: WindowMode = WindowMode.BORDERLESS_FULLSCREEN,
    val useVirtualDisplay: Boolean = true,
    val displayPreset: DisplayPreset = DisplayPreset.AUTO_MATCH_DISPLAY,
    val preferredRefreshRate: Int = 120,
    val aspectRatio: AspectRatioMode = AspectRatioMode.FIT_TO_WINDOW,
    val fullscreenScalingStrategy: DesktopScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
    val fullscreenIntegerScale: Int = 1,
    val fullscreenNativeDpiPercent: Int = 0,
    val windowedScalingStrategy: DesktopScalingStrategy = DesktopScalingStrategy.INTEGER_SCALING,
    val windowedIntegerScale: Int = 1,
    val windowedNativeDpiPercent: Int = 0,
    val defaultDesktopAppMode: InputMode = InputMode.DESKTOP_ABSOLUTE,
    val defaultGameMode: InputMode = InputMode.GAMING_CAPTURED,
    val trackpadSensitivity: Float = 1.0f,
    val naturalScroll: Boolean = true,
    val cursorBehavior: CursorBehavior = CursorBehavior.HIDE_LOCAL_IN_DESKTOP,
    val clickToRecapturePointer: Boolean = true,
    val gamepadRumbleEnabled: Boolean = true,
    val multiControllerEnabled: Boolean = true,
    val videoCodec: VideoCodecPref = VideoCodecPref.AUTO,
    val qualcommUllDecoder: Boolean = true,
    val hdr10BitEnabled: Boolean = true,
    val bitrateMbps: Int = 150,
    val reduceQualityOnMetered: Boolean = false,
    val audioConfig: AudioChannelConfig = AudioChannelConfig.STEREO,
    val muteWhenUnfocused: Boolean = false,
    val clipboardSyncEnabled: Boolean = true,
    val showShortcutHintsOnStart: Boolean = true,
    val returnToCallerOnExit: Boolean = true,
    val autoWakeOnDeepLink: Boolean = true,
    val appModeOverrides: Map<String, AppModeOverride> = emptyMap(),
    val autoResizeOnWindowChange: Boolean = true,
    val appWindowOverrides: Map<String, WindowMode> = emptyMap(),
    val appVdOverrides: Map<String, Boolean> = emptyMap(),
    val lastHostUuid: String? = null,
    val savedWindow: SavedWindow? = null
) {
    /** What a stream may use on a metered network. */
    val meteredBitrateMbps: Int get() = if (reduceQualityOnMetered) (bitrateMbps / 4).coerceAtLeast(5) else bitrateMbps

    /** A window size saved for the next launch only makes sense with the display settings it was saved under. */
    fun droppingStaleWindow(previous: DesktopPreferences): DesktopPreferences {
        val sameDisplay = displayPreset == previous.displayPreset && aspectRatio == previous.aspectRatio &&
            windowedScalingStrategy == previous.windowedScalingStrategy && windowedIntegerScale == previous.windowedIntegerScale
        return if (sameDisplay) this else copy(savedWindow = null)
    }
    /** Forgets everything saved for a removed PC. */
    fun withoutHost(hostUuid: String): DesktopPreferences {
        val prefix = "$hostUuid:"
        return copy(
            appModeOverrides = appModeOverrides.filterKeys { !it.startsWith(prefix) },
            appWindowOverrides = appWindowOverrides.filterKeys { !it.startsWith(prefix) },
            appVdOverrides = appVdOverrides.filterKeys { !it.startsWith(prefix) },
            lastHostUuid = lastHostUuid.takeIf { it != hostUuid }
        )
    }

    fun resolveInputMode(app: AppEntry, hint: LaunchModeHint = LaunchModeHint.AUTO): InputMode {
        return when (hint) {
            LaunchModeHint.DESKTOP -> InputMode.DESKTOP_ABSOLUTE
            LaunchModeHint.GAMING -> InputMode.GAMING_CAPTURED
            LaunchModeHint.AUTO -> {
                val overrideKey = "${app.hostUuid}:${app.appId}"
                when (appModeOverrides[overrideKey] ?: AppModeOverride.AUTO) {
                    AppModeOverride.DESKTOP -> InputMode.DESKTOP_ABSOLUTE
                    AppModeOverride.GAMING -> InputMode.GAMING_CAPTURED
                    AppModeOverride.AUTO -> {
                        if (app.isDesktopApp) defaultDesktopAppMode else defaultGameMode
                    }
                }
            }
        }
    }

    fun cycleAppModeOverride(app: AppEntry): DesktopPreferences {
        val overrideKey = "${app.hostUuid}:${app.appId}"
        val next = when (appModeOverrides[overrideKey] ?: AppModeOverride.AUTO) {
            AppModeOverride.AUTO -> AppModeOverride.DESKTOP
            AppModeOverride.DESKTOP -> AppModeOverride.GAMING
            AppModeOverride.GAMING -> AppModeOverride.AUTO
        }
        val updated = if (next == AppModeOverride.AUTO) {
            appModeOverrides - overrideKey
        } else {
            appModeOverrides + (overrideKey to next)
        }
        return copy(appModeOverrides = updated)
    }

    fun resolveWindowMode(app: AppEntry, override: WindowMode? = null): WindowMode {
        if (override != null) return override
        return appWindowOverrides["${app.hostUuid}:${app.appId}"] ?: windowMode
    }

    fun resolveVirtualDisplay(app: AppEntry, override: Boolean? = null): Boolean {
        if (override != null) return override
        return appVdOverrides["${app.hostUuid}:${app.appId}"] ?: useVirtualDisplay
    }

    fun withAppDefaults(
        app: AppEntry,
        inputMode: InputMode,
        targetWindowMode: WindowMode,
        virtualDisplay: Boolean
    ): DesktopPreferences {
        val key = "${app.hostUuid}:${app.appId}"
        val modeOverride = if (inputMode == InputMode.DESKTOP_ABSOLUTE) AppModeOverride.DESKTOP else AppModeOverride.GAMING
        return copy(
            appModeOverrides = appModeOverrides + (key to modeOverride),
            appWindowOverrides = appWindowOverrides + (key to targetWindowMode),
            appVdOverrides = appVdOverrides + (key to virtualDisplay)
        )
    }

    fun activeScalingStrategy(targetWindowMode: WindowMode): DesktopScalingStrategy =
        if (targetWindowMode == WindowMode.WINDOWED) windowedScalingStrategy else fullscreenScalingStrategy

    fun activeIntegerScale(targetWindowMode: WindowMode): Int =
        if (targetWindowMode == WindowMode.WINDOWED) windowedIntegerScale else fullscreenIntegerScale

    fun withScalingForWindowMode(
        targetWindowMode: WindowMode,
        strategy: DesktopScalingStrategy,
        integerScale: Int
    ): DesktopPreferences {
        val safeScale = DisplayResolutionCalculator.sanitizeIntegerScale(integerScale)
        return if (targetWindowMode == WindowMode.WINDOWED) {
            copy(windowedScalingStrategy = strategy, windowedIntegerScale = safeScale)
        } else {
            copy(fullscreenScalingStrategy = strategy, fullscreenIntegerScale = safeScale)
        }
    }

    fun activeNativeDpiPercent(targetWindowMode: WindowMode): Int =
        if (targetWindowMode == WindowMode.WINDOWED) windowedNativeDpiPercent else fullscreenNativeDpiPercent

    fun withNativeDpiForWindowMode(targetWindowMode: WindowMode, dpiPercent: Int): DesktopPreferences {
        val safeDpi = DisplayResolutionCalculator.sanitizeNativeDpiPercent(dpiPercent)
        return if (targetWindowMode == WindowMode.WINDOWED) {
            copy(windowedScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, windowedNativeDpiPercent = safeDpi)
        } else {
            copy(fullscreenScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, fullscreenNativeDpiPercent = safeDpi)
        }
    }

    fun sanitized(): DesktopPreferences = copy(
        trackpadSensitivity = trackpadSensitivity.coerceIn(0.15f, 3.0f),
        bitrateMbps = bitrateMbps.coerceIn(10, 300),
        fullscreenIntegerScale = DisplayResolutionCalculator.sanitizeIntegerScale(fullscreenIntegerScale),
        windowedIntegerScale = DisplayResolutionCalculator.sanitizeIntegerScale(windowedIntegerScale),
        fullscreenNativeDpiPercent = DisplayResolutionCalculator.sanitizeNativeDpiPercent(fullscreenNativeDpiPercent),
        windowedNativeDpiPercent = DisplayResolutionCalculator.sanitizeNativeDpiPercent(windowedNativeDpiPercent),
        preferredRefreshRate = when (preferredRefreshRate) {
            0, 60, 120 -> preferredRefreshRate
            else -> 120
        }
    )

    companion object {
        fun snapdragonDefaults(): DesktopPreferences = DesktopPreferences()
    }
}

object DesktopPreferencesCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(prefs: DesktopPreferences): String = json.encodeToString(prefs.sanitized())

    fun decode(raw: String): DesktopResult<DesktopPreferences> {
        if (raw.isBlank()) {
            return DesktopResult.Failure(
                DesktopError.Retryable("Saved desktop settings are empty; using Snapdragon X Elite defaults.")
            )
        }
        return try {
            DesktopResult.Success(json.decodeFromString<DesktopPreferences>(raw).sanitized())
        } catch (ex: SerializationException) {
            DesktopResult.Failure(
                DesktopError.Retryable("Saved desktop settings could not be parsed; using defaults.", ex)
            )
        } catch (ex: IllegalArgumentException) {
            DesktopResult.Failure(
                DesktopError.Retryable("Saved desktop settings contained invalid values; using defaults.", ex)
            )
        }
    }
}
