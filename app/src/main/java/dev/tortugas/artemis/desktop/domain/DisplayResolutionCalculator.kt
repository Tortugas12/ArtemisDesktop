package dev.tortugas.artemis.desktop.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ComputedStreamResolution(
    val width: Int,
    val height: Int,
    val appliedUiScalePercent: Int,
    val aspectRatio: AspectRatioMode
) {
    val label: String
        get() = "${width}x${height}"
}

object DisplayResolutionCalculator {
    const val MIN_WIDTH = 640
    const val MIN_HEIGHT = 360
    const val MAX_WIDTH = 7680
    const val MAX_HEIGHT = 4320
    const val DEFAULT_RESIZE_THRESHOLD_PX = 32

    val SUPPORTED_UI_SCALES: List<Int> = listOf(100, 125, 150, 175, 200, 225)

    fun sanitizeUiScale(percent: Int): Int {
        return if (percent in SUPPORTED_UI_SCALES) percent else 100
    }

    fun compute(
        preset: DisplayPreset,
        aspectRatio: AspectRatioMode,
        desktopUiScalePercent: Int,
        inputMode: InputMode,
        panelWidth: Int,
        panelHeight: Int,
        windowWidth: Int? = null,
        windowHeight: Int? = null
    ): ComputedStreamResolution {
        val safePanelW = panelWidth.coerceAtLeast(MIN_WIDTH)
        val safePanelH = panelHeight.coerceAtLeast(MIN_HEIGHT)
        val hasValidWindow = windowWidth != null && windowHeight != null && windowWidth > 0 && windowHeight > 0

        val (baseW, baseH) = when (preset) {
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

        val effectiveScale = if (inputMode == InputMode.DESKTOP_ABSOLUTE) {
            sanitizeUiScale(desktopUiScalePercent)
        } else {
            100
        }
        val scaleDivisor = effectiveScale / 100.0
        var scaledW = baseW / scaleDivisor
        var scaledH = baseH / scaleDivisor

        // Aspect-preserving clamp within SudoVDA [640..7680] x [360..4320]
        if (scaledW < MIN_WIDTH || scaledH < MIN_HEIGHT) {
            val up = max(MIN_WIDTH / max(scaledW, 1.0), MIN_HEIGHT / max(scaledH, 1.0))
            scaledW *= up
            scaledH *= up
        }
        if (scaledW > MAX_WIDTH || scaledH > MAX_HEIGHT) {
            val down = min(MAX_WIDTH / scaledW, MAX_HEIGHT / scaledH)
            scaledW *= down
            scaledH *= down
        }

        val outW = evenRound(scaledW).coerceIn(MIN_WIDTH, MAX_WIDTH)
        val outH = evenRound(scaledH).coerceIn(MIN_HEIGHT, MAX_HEIGHT)
        return ComputedStreamResolution(
            width = outW,
            height = outH,
            appliedUiScalePercent = effectiveScale,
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

    private fun evenRound(value: Double): Int = ((value / 2.0).roundToInt()) * 2
}
