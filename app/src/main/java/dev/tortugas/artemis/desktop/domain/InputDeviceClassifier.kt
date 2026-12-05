package dev.tortugas.artemis.desktop.domain

object InputSourceFlags {
    const val SOURCE_KEYBOARD = 0x00000101
    const val SOURCE_DPAD = 0x00000201
    const val SOURCE_GAMEPAD = 0x00000401
    const val SOURCE_TOUCHSCREEN = 0x00001002
    const val SOURCE_MOUSE = 0x00002002
    const val SOURCE_MOUSE_RELATIVE = 0x00020002
    const val SOURCE_TOUCHPAD = 0x00100008
    const val SOURCE_JOYSTICK = 0x01000010
}

data class InputDeviceDescriptor(
    val id: Int,
    val name: String,
    val sources: Int,
    val isExternal: Boolean
) {
    val primarySource: ActiveInputSource
        get() = InputDeviceClassifier.classifySource(sources, isExternal)
}

object InputDeviceClassifier {
    fun hasSource(sources: Int, target: Int): Boolean {
        return (sources and target) == target
    }

    fun isGamepadSource(sources: Int): Boolean {
        return hasSource(sources, InputSourceFlags.SOURCE_GAMEPAD) ||
            hasSource(sources, InputSourceFlags.SOURCE_JOYSTICK)
    }

    fun isTouchpadSource(sources: Int): Boolean {
        return hasSource(sources, InputSourceFlags.SOURCE_TOUCHPAD)
    }

    fun isMouseSource(sources: Int): Boolean {
        return hasSource(sources, InputSourceFlags.SOURCE_MOUSE) ||
            hasSource(sources, InputSourceFlags.SOURCE_MOUSE_RELATIVE)
    }

    fun isKeyboardSource(sources: Int): Boolean {
        return hasSource(sources, InputSourceFlags.SOURCE_KEYBOARD)
    }

    fun classifySource(sources: Int, isExternal: Boolean = false): ActiveInputSource {
        return when {
            isGamepadSource(sources) -> ActiveInputSource.GAMEPAD
            isTouchpadSource(sources) -> ActiveInputSource.TRACKPAD
            isMouseSource(sources) -> ActiveInputSource.MOUSE
            isKeyboardSource(sources) -> ActiveInputSource.KEYBOARD
            hasSource(sources, InputSourceFlags.SOURCE_TOUCHSCREEN) -> ActiveInputSource.TOUCH
            isExternal -> ActiveInputSource.MOUSE
            else -> ActiveInputSource.TRACKPAD
        }
    }
}

sealed interface TouchpadAction {
    data object None : TouchpadAction
    data class RelativeMove(val dx: Float, val dy: Float) : TouchpadAction
    data class Scroll(val hScroll: Float, val vScroll: Float) : TouchpadAction
}

class TouchpadCaptureTracker {
    private var lastPointerCount = 0
    private var lastX = 0f
    private var lastY = 0f
    private var hasLast = false

    fun reset() {
        lastPointerCount = 0
        hasLast = false
    }

    fun onEvent(
        isDownOrUp: Boolean,
        pointerCount: Int,
        centroidX: Float,
        centroidY: Float,
        axisRelX: Float,
        axisRelY: Float,
        sensitivity: Float,
        naturalScroll: Boolean
    ): TouchpadAction {
        if (isDownOrUp || pointerCount == 0) {
            reset()
            return TouchpadAction.None
        }
        if (pointerCount != lastPointerCount || !hasLast) {
            lastPointerCount = pointerCount
            lastX = centroidX
            lastY = centroidY
            hasLast = true
            return TouchpadAction.None
        }
        val dx = if (pointerCount == 1 && (axisRelX != 0f || axisRelY != 0f)) axisRelX else (centroidX - lastX)
        val dy = if (pointerCount == 1 && (axisRelX != 0f || axisRelY != 0f)) axisRelY else (centroidY - lastY)
        lastX = centroidX
        lastY = centroidY

        return when (pointerCount) {
            1 -> TouchpadAction.RelativeMove(dx * sensitivity, dy * sensitivity)
            2 -> {
                val sign = if (naturalScroll) 1f else -1f
                TouchpadAction.Scroll(hScroll = dx * 0.05f * sign, vScroll = dy * 0.05f * sign)
            }
            else -> TouchpadAction.None
        }
    }
}

object PointerScaler {
    const val MIN_WIDTH = 640
    const val MIN_HEIGHT = 360
    const val DEFAULT_RESIZE_THRESHOLD_PX = 32

    fun scaleRelativeDelta(rawDelta: Float, displayDensity: Float, sensitivity: Float): Float {
        val safeDensity = displayDensity.coerceAtLeast(1f)
        return (rawDelta / safeDensity) * sensitivity
    }

    fun computeEvenWindowResolution(width: Int, height: Int): Pair<Int, Int> {
        val evenW = (width and 1.inv()).coerceAtLeast(MIN_WIDTH)
        val evenH = (height and 1.inv()).coerceAtLeast(MIN_HEIGHT)
        return evenW to evenH
    }

    fun shouldTriggerAutoResize(
        windowW: Int,
        windowH: Int,
        streamW: Int,
        streamH: Int,
        thresholdPx: Int = DEFAULT_RESIZE_THRESHOLD_PX
    ): Boolean {
        if (windowW <= 0 || windowH <= 0 || streamW <= 0 || streamH <= 0) return false
        val (targetW, targetH) = computeEvenWindowResolution(windowW, windowH)
        return kotlin.math.abs(targetW - streamW) > thresholdPx ||
            kotlin.math.abs(targetH - streamH) > thresholdPx
    }
}

data class HighResScrollDelta(
    val hScrollUnits: Short,
    val vScrollUnits: Short
) {
    val isNonZero: Boolean
        get() = hScrollUnits.toInt() != 0 || vScrollUnits.toInt() != 0
}

class DesktopScrollTracker {
    private var hasLast = false
    private var lastX = 0f
    private var lastY = 0f
    private var accumH = 0f
    private var accumV = 0f

    fun reset() {
        hasLast = false
        accumH = 0f
        accumV = 0f
    }

    fun onSwipeEvent(
        isDown: Boolean,
        isUpOrCancel: Boolean,
        x: Float,
        y: Float,
        axisScrollX: Float,
        axisScrollY: Float,
        displayDensity: Float,
        naturalScroll: Boolean
    ): HighResScrollDelta {
        if (isUpOrCancel) {
            reset()
            return ZERO
        }
        if (isDown || !hasLast) {
            lastX = x
            lastY = y
            hasLast = true
            return ZERO
        }

        var dx = x - lastX
        var dy = y - lastY
        lastX = x
        lastY = y

        if (dx == 0f && dy == 0f) {
            dx = -axisScrollX
            dy = -axisScrollY
        }

        val safeDensity = displayDensity.coerceAtLeast(1f)
        val sign = if (naturalScroll) 1f else -1f
        accumH += (dx / safeDensity) * HIGH_RES_UNITS_PER_DP * sign
        accumV += (dy / safeDensity) * HIGH_RES_UNITS_PER_DP * sign

        val emitH = accumH.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        val emitV = accumV.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        accumH -= emitH
        accumV -= emitV
        return HighResScrollDelta(emitH.toShort(), emitV.toShort())
    }

    companion object {
        private const val HIGH_RES_UNITS_PER_DP = 12f
        val ZERO = HighResScrollDelta(0, 0)
    }
}

class HighResScrollAccumulator {
    private var accumH = 0f
    private var accumV = 0f

    fun reset() {
        accumH = 0f
        accumV = 0f
    }

    fun accumulate(hAxis: Float, vAxis: Float): HighResScrollDelta {
        accumH += hAxis * WHEEL_UNITS_PER_NOTCH
        accumV += vAxis * WHEEL_UNITS_PER_NOTCH

        val emitH = accumH.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        val emitV = accumV.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        accumH -= emitH
        accumV -= emitV
        return HighResScrollDelta(emitH.toShort(), emitV.toShort())
    }

    companion object {
        private const val WHEEL_UNITS_PER_NOTCH = 120f
    }
}
