package dev.tortugas.artemis.desktop.domain

enum class DesktopShortcutAction(
    val shortcutLabel: String,
    val description: String
) {
    QUIT_SESSION("Ctrl+Alt+Shift+Q", "Disconnect active stream cleanly"),
    TOGGLE_INPUT_GRAB("Ctrl+Alt+Shift+Z", "Release or re-grab pointer capture"),
    TOGGLE_INPUT_MODE("Ctrl+Alt+Shift+M", "Toggle Desktop Mode <-> Gaming Mode"),
    TOGGLE_FULLSCREEN("Ctrl+Alt+Shift+F", "Toggle Fullscreen <-> Windowed"),
    TOGGLE_STATS_HUD("Ctrl+Alt+Shift+S", "Toggle Snapdragon X Elite performance HUD"),
    OPEN_QUICK_MENU("Ctrl+Alt+Shift+X", "Open Command Island & quick commands")
}

data class ModifierState(
    val ctrl: Boolean,
    val alt: Boolean,
    val shift: Boolean
) {
    val isDesktopChordMask: Boolean
        get() = ctrl && alt && shift
}

object DesktopKeyCodes {
    const val KEYCODE_F = 34
    const val KEYCODE_M = 41
    const val KEYCODE_Q = 45
    const val KEYCODE_S = 47
    const val KEYCODE_X = 52
    const val KEYCODE_Z = 54
}

object ShortcutChordDetector {
    fun detect(
        isKeyDown: Boolean,
        repeatCount: Int,
        keyCode: Int,
        modifiers: ModifierState
    ): DesktopShortcutAction? {
        if (!isKeyDown || repeatCount > 0 || !modifiers.isDesktopChordMask) {
            return null
        }
        return when (keyCode) {
            DesktopKeyCodes.KEYCODE_Q -> DesktopShortcutAction.QUIT_SESSION
            DesktopKeyCodes.KEYCODE_Z -> DesktopShortcutAction.TOGGLE_INPUT_GRAB
            DesktopKeyCodes.KEYCODE_M -> DesktopShortcutAction.TOGGLE_INPUT_MODE
            DesktopKeyCodes.KEYCODE_F -> DesktopShortcutAction.TOGGLE_FULLSCREEN
            DesktopKeyCodes.KEYCODE_S -> DesktopShortcutAction.TOGGLE_STATS_HUD
            DesktopKeyCodes.KEYCODE_X -> DesktopShortcutAction.OPEN_QUICK_MENU
            else -> null
        }
    }
}
