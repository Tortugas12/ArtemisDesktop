package dev.tortugas.artemis.desktop.domain

import kotlinx.serialization.Serializable

@Serializable
enum class InputMode {
    DESKTOP_ABSOLUTE,
    GAMING_CAPTURED
}

enum class ActiveInputSource {
    MOUSE,
    TRACKPAD,
    KEYBOARD,
    GAMEPAD,
    TOUCH
}

@Serializable
enum class WindowMode {
    WINDOWED,
    BORDERLESS_FULLSCREEN,
    EXCLUSIVE_FULLSCREEN
}

@Serializable
enum class DisplayPreset(
    val label: String,
    val width: Int?,
    val height: Int?
) {
    AUTO_MATCH_DISPLAY("Auto Match Display", null, null),
    MATCH_WINDOW_SIZE("Match Window Size", null, null),
    DESKTOP_1080P("1080p Crisp Remote Desktop", 1920, 1080),
    QHD_1440P("1440p Desktop & Gaming", 2560, 1440),
    UHD_4K("4K External Monitor", 3840, 2160)
}

enum class HostConnectionState {
    ONLINE,
    OFFLINE,
    UNKNOWN,
    PAIRING
}

data class ServerCommandEntry(
    val id: String,
    val name: String
)

data class HostSummary(
    val uuid: String,
    val name: String,
    val address: String,
    val pairState: Boolean,
    val connectionState: HostConnectionState,
    val runningAppId: Int = 0,
    val macAddress: String? = null,
    val httpsPort: Int = 47984,
    val serverCommands: List<ServerCommandEntry> = emptyList()
)

data class AppEntry(
    val appId: Int,
    val name: String,
    val hostUuid: String,
    val isRunning: Boolean = false,
    val isHdrSupported: Boolean = false,
    val isDesktopApp: Boolean = isLikelyDesktopApp(name),
    val boxArtPath: String? = null,
    val appUuid: String? = null
) {
    companion object {
        private val DESKTOP_KEYWORDS = listOf(
            "virtual desktop",
            "desktop",
            "windows desktop",
            "explorer",
            "mstsc"
        )

        /** One stable list key per app, even when a PC sends two apps with the same ID. */
        fun listKeys(apps: List<AppEntry>): List<String> {
            val seen = mutableMapOf<String, Int>()
            return apps.map { app ->
                val key = "${app.hostUuid}:${app.appId}"
                val count = seen.merge(key, 1, Int::plus) ?: 1
                if (count == 1) key else "$key#$count"
            }
        }

        fun isLikelyDesktopApp(title: String): Boolean {
            val normalized = title.trim().lowercase()
            return DESKTOP_KEYWORDS.any { keyword ->
                normalized == keyword || normalized.contains(keyword)
            }
        }
    }
}

data class SessionStatsSnapshot(
    val fps: Int = 0,
    val bitrateMbps: Float = 0f,
    val decodeLatencyMs: Float = 0f,
    val networkLatencyMs: Float = 0f,
    val packetLossPercent: Float = 0f,
    val codecLabel: String = "AV1",
    val resolutionLabel: String = ""
)

data class SessionHudState(
    val hostName: String = "",
    val appName: String = "",
    val inputMode: InputMode = InputMode.DESKTOP_ABSOLUTE,
    val windowMode: WindowMode = WindowMode.WINDOWED,
    val isPointerCaptured: Boolean = false,
    val commandIslandVisible: Boolean = false,
    val quickMenuVisible: Boolean = false,
    val statsHudVisible: Boolean = false,
    val activeInputSource: ActiveInputSource = ActiveInputSource.TRACKPAD,
    val connectedGamepadCount: Int = 0,
    val resizePromptSize: Pair<Int, Int>? = null,
    val activeScalingStrategy: DesktopScalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
    val activeIntegerScale: Int = 1,
    val activeNativeDpiPercent: Int = 0,
    val aspectRatio: AspectRatioMode = AspectRatioMode.FIT_TO_WINDOW,
    val stats: SessionStatsSnapshot = SessionStatsSnapshot(),
    val serverCommands: List<ServerCommandEntry> = emptyList(),
    val lastClipboardSyncSummary: String? = null,
    val statusBanner: String? = null
)
