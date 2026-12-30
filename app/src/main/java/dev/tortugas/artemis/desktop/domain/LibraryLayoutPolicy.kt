package dev.tortugas.artemis.desktop.domain

enum class DevicePillStyle { FULL, ICONS, HIDDEN }

data class LibraryLayout(
    val railExpanded: Boolean,
    val showInspector: Boolean,
    val gridColumns: Int,
    val devicePills: DevicePillStyle,
    val contentWidthDp: Int
)

/** Decides which library panels fit a window width (all values in dp). */
object LibraryLayoutPolicy {
    const val RAIL_EXPANDED = 264
    const val RAIL_COLLAPSED = 76
    const val INSPECTOR = 348
    const val GUTTER = 16
    private const val INSPECTOR_MIN_WINDOW = 960
    private const val RAIL_MIN_WINDOW = 860
    private const val RAIL_MIN_WINDOW_WITH_INSPECTOR = 1100
    private const val CARD_MIN = 180
    private const val CARD_GAP = 18
    private const val MAX_COLUMNS = 3

    fun compute(windowWidthDp: Int, railWanted: Boolean, gamepadActive: Boolean): LibraryLayout {
        val inspector = windowWidthDp >= INSPECTOR_MIN_WINDOW
        val railMin = if (inspector) RAIL_MIN_WINDOW_WITH_INSPECTOR else RAIL_MIN_WINDOW
        val rail = railWanted && !gamepadActive && windowWidthDp >= railMin
        val content = windowWidthDp - 2 * GUTTER -
            (if (rail) RAIL_EXPANDED else RAIL_COLLAPSED) - GUTTER -
            (if (inspector) INSPECTOR + GUTTER else 0)
        return LibraryLayout(
            railExpanded = rail,
            showInspector = inspector,
            gridColumns = ((content + CARD_GAP) / (CARD_MIN + CARD_GAP)).coerceIn(1, MAX_COLUMNS),
            devicePills = when {
                content >= 720 -> DevicePillStyle.FULL
                content >= 460 -> DevicePillStyle.ICONS
                else -> DevicePillStyle.HIDDEN
            },
            contentWidthDp = content
        )
    }
}
