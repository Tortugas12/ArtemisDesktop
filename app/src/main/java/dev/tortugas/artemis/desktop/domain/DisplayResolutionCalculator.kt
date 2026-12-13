package dev.tortugas.artemis.desktop.domain

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

data class ComputedStreamResolution(
    val width: Int,
    val height: Int,
    val appliedStrategy: DesktopScalingStrategy,
    val appliedIntegerScale: Int,
    val aspectRatio: AspectRatioMode
) {
    val label: String
        get() = "${width}x${height}"

    val scaleBadge: String
        get() = when {
            appliedStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI -> "1:1 DPI"
            appliedIntegerScale <= 1 -> "1x"
            else -> "${appliedIntegerScale}x"
        }
}

object DisplayResolutionCalculator {
    const val MIN_WIDTH = 640
    const val MIN_HEIGHT = 360
    const val MAX_WIDTH = 7680
    const val MAX_HEIGHT = 4320
    const val DEFAULT_RESIZE_THRESHOLD_PX = 32

    val SUPPORTED_INTEGER_SCALES: List<Int> = listOf(1, 2, 3)

    // 0 = Host Default (do not send a SetDpi server command)
    val SUPPORTED_NATIVE_DPI_PERCENTS: List<Int> = listOf(0, 100, 125, 150, 175, 200, 225)

    fun sanitizeIntegerScale(factor: Int): Int {
        return if (factor in SUPPORTED_INTEGER_SCALES) factor else 1
    }

    fun sanitizeNativeDpiPercent(percent: Int): Int {
        return if (percent in SUPPORTED_NATIVE_DPI_PERCENTS) percent else 0
    }

    /**
     * Matches Vibepollo Server Commands named like "DPI 150%", "DPI 150", "Set DPI 150%", or "150% DPI".
     * Returns the integer command ID to pass to Game.sendExecServerCmd(id), or null if not configured.
     */
    fun findDpiServerCommandId(commands: List<ServerCommandEntry>, dpiPercent: Int): Int? {
        if (dpiPercent <= 0) return null
        val pattern = Regex("""(?i)(?:\bdpi\b[^0-9]*\b$dpiPercent%?(?:\b|$)|(?:^|\b)$dpiPercent%?\s*\bdpi\b)""")
        val match = commands.firstOrNull { pattern.containsMatchIn(it.name.trim()) } ?: return null
        return match.id.toIntOrNull()
    }

    fun compute(
        preset: DisplayPreset,
        aspectRatio: AspectRatioMode,
        scalingStrategy: DesktopScalingStrategy,
        integerScale: Int,
        inputMode: InputMode,
        panelWidth: Int,
        panelHeight: Int,
        windowWidth: Int? = null,
        windowHeight: Int? = null
    ): ComputedStreamResolution {
        val safePanelW = panelWidth.coerceAtLeast(MIN_WIDTH)
        val safePanelH = panelHeight.coerceAtLeast(MIN_HEIGHT)
        val hasValidWindow = windowWidth != null && windowHeight != null && windowWidth > 0 && windowHeight > 0

        val (rawBaseW, rawBaseH) = when (preset) {
            DisplayPreset.AUTO_MATCH_DISPLAY,
            DisplayPreset.MATCH_WINDOW_SIZE -> {
                val boundsW = if (preset == DisplayPreset.MATCH_WINDOW_SIZE && hasValidWindow) windowWidth!! else safePanelW
                val boundsH = if (preset == DisplayPreset.MATCH_WINDOW_SIZE && hasValidWindow) windowHeight!! else safePanelH
                inscribeAspectRatio(boundsW, boundsH, aspectRatio)
            }
            DisplayPreset.DESKTOP_1080P,
            DisplayPreset.QHD_1440P,
            DisplayPreset.UHD_4K -> {
                val tierH = preset.height ?: 1080
                computeMonitorTierDimensions(
                    tierHeight = tierH,
                    aspectRatio = aspectRatio,
                    refWidth = if (hasValidWindow) windowWidth!! else safePanelW,
                    refHeight = if (hasValidWindow) windowHeight!! else safePanelH
                )
            }
        }

        val (baseW, baseH) = clampUpperBounds(rawBaseW, rawBaseH)

        // Gaming Mode and Vibepollo Native DPI always stream 1:1 unscaled pixels
        if (inputMode != InputMode.DESKTOP_ABSOLUTE || scalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
            val (outW, outH) = enforceMinBounds(baseW, baseH, aspectRatio)
            return ComputedStreamResolution(
                width = outW,
                height = outH,
                appliedStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI,
                appliedIntegerScale = 1,
                aspectRatio = aspectRatio
            )
        }

        // Exact integer division (3 -> 2 -> 1 step-down if below 640x360 floor to prevent fractional blur)
        var factor = sanitizeIntegerScale(integerScale)
        while (factor > 1) {
            val candidateW = evenFloor(baseW / factor)
            val candidateH = evenFloor(baseH / factor)
            if (candidateW >= MIN_WIDTH && candidateH >= MIN_HEIGHT) {
                return ComputedStreamResolution(
                    width = candidateW.coerceAtMost(MAX_WIDTH),
                    height = candidateH.coerceAtMost(MAX_HEIGHT),
                    appliedStrategy = DesktopScalingStrategy.INTEGER_SCALING,
                    appliedIntegerScale = factor,
                    aspectRatio = aspectRatio
                )
            }
            factor -= 1
        }

        val (outW, outH) = enforceMinBounds(baseW, baseH, aspectRatio)
        return ComputedStreamResolution(
            width = outW,
            height = outH,
            appliedStrategy = DesktopScalingStrategy.INTEGER_SCALING,
            appliedIntegerScale = 1,
            aspectRatio = aspectRatio
        )
    }

    fun shouldTriggerResize(
        targetWidth: Int,
        targetHeight: Int,
        currentStreamWidth: Int,
        currentStreamHeight: Int,
        thresholdPx: Int = DEFAULT_RESIZE_THRESHOLD_PX
    ): Boolean {
        if (targetWidth <= 0 || targetHeight <= 0 || currentStreamWidth <= 0 || currentStreamHeight <= 0) {
            return false
        }
        return abs(targetWidth - currentStreamWidth) > thresholdPx ||
            abs(targetHeight - currentStreamHeight) > thresholdPx
    }

    private fun clampUpperBounds(w: Int, h: Int): Pair<Int, Int> {
        if (w <= MAX_WIDTH && h <= MAX_HEIGHT) return w to h
        val down = min(MAX_WIDTH.toDouble() / w, MAX_HEIGHT.toDouble() / h)
        return (w * down).roundToInt() to (h * down).roundToInt()
    }

    private fun inscribeAspectRatio(boundsW: Int, boundsH: Int, aspectRatio: AspectRatioMode): Pair<Int, Int> {
        val ratio = aspectRatio.ratio ?: return boundsW to boundsH
        return if (boundsW.toDouble() / boundsH.toDouble() > ratio) {
            (boundsH * ratio).roundToInt() to boundsH
        } else {
            boundsW to (boundsW / ratio).roundToInt()
        }
    }

    private fun computeMonitorTierDimensions(
        tierHeight: Int,
        aspectRatio: AspectRatioMode,
        refWidth: Int,
        refHeight: Int
    ): Pair<Int, Int> {
        val width = when (aspectRatio) {
            AspectRatioMode.FIT_TO_WINDOW -> (tierHeight * (refWidth.toDouble() / refHeight.toDouble())).roundToInt()
            AspectRatioMode.RATIO_21_9 -> when (tierHeight) {
                1080 -> 2560
                1440 -> 3440
                2160 -> 5120
                else -> (tierHeight * (21.0 / 9.0)).roundToInt()
            }
            else -> {
                val ratio = aspectRatio.ratio ?: (16.0 / 9.0)
                (tierHeight * ratio).roundToInt()
            }
        }
        return width to tierHeight
    }

    private fun enforceMinBounds(w: Int, h: Int, aspectRatio: AspectRatioMode): Pair<Int, Int> {
        val ratio = aspectRatio.ratio
        if (ratio != null && (w < MIN_WIDTH || h < MIN_HEIGHT)) {
            val scaledH = MIN_WIDTH / ratio
            val (targetW, targetH) = if (scaledH >= MIN_HEIGHT) {
                MIN_WIDTH.toDouble() to scaledH
            } else {
                (MIN_HEIGHT * ratio) to MIN_HEIGHT.toDouble()
            }
            return evenRound(targetW).coerceIn(MIN_WIDTH, MAX_WIDTH) to evenRound(targetH).coerceIn(MIN_HEIGHT, MAX_HEIGHT)
        }
        return evenFloor(w).coerceIn(MIN_WIDTH, MAX_WIDTH) to evenFloor(h).coerceIn(MIN_HEIGHT, MAX_HEIGHT)
    }

    private fun evenFloor(value: Int): Int = value and 1.inv()

    private fun evenRound(value: Double): Int = (value / 2.0).roundToInt() * 2
}
