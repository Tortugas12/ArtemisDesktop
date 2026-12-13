package dev.tortugas.artemis.desktop.bridge

import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.input.MouseButtonPacket
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScrollTracker
import dev.tortugas.artemis.desktop.domain.HighResScrollAccumulator
import dev.tortugas.artemis.desktop.domain.InputDeviceClassifier
import dev.tortugas.artemis.desktop.domain.PointerScaler
import dev.tortugas.artemis.desktop.domain.TouchpadAction
import dev.tortugas.artemis.desktop.domain.TouchpadCaptureTracker

internal class PointerDispatchHelper {
    private val touchpadTracker = TouchpadCaptureTracker()
    private val desktopScrollTracker = DesktopScrollTracker()
    private val scrollAccumulator = HighResScrollAccumulator()
    private var lastButtonState = 0
    private var moveRemX = 0f
    private var moveRemY = 0f

    fun reset() {
        touchpadTracker.reset()
        desktopScrollTracker.reset()
        scrollAccumulator.reset()
        lastButtonState = 0
        moveRemX = 0f
        moveRemY = 0f
    }

    fun resetDesktopScroll() {
        desktopScrollTracker.reset()
    }

    fun dispatchTwoFingerSwipe(
        connection: NvConnection,
        event: MotionEvent,
        prefs: DesktopPreferences,
        displayDensity: Float
    ) {
        val action = event.actionMasked
        val isDown = action == MotionEvent.ACTION_DOWN
        val isUpOrCancel = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
        val axisX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            event.getAxisValue(MotionEvent.AXIS_GESTURE_SCROLL_X_DISTANCE)
        } else {
            0f
        }
        val axisY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            event.getAxisValue(MotionEvent.AXIS_GESTURE_SCROLL_Y_DISTANCE)
        } else {
            0f
        }
        val delta = desktopScrollTracker.onSwipeEvent(
            isDown = isDown,
            isUpOrCancel = isUpOrCancel,
            x = event.x,
            y = event.y,
            axisScrollX = axisX,
            axisScrollY = axisY,
            displayDensity = displayDensity,
            naturalScroll = prefs.naturalScroll
        )
        if (delta.vScrollUnits.toInt() != 0) connection.sendMouseHighResScroll(delta.vScrollUnits)
        if (delta.hScrollUnits.toInt() != 0) connection.sendMouseHighResHScroll(delta.hScrollUnits)
    }

    fun dispatchCaptured(connection: NvConnection, event: MotionEvent, prefs: DesktopPreferences, displayDensity: Float) {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            dispatchScrollAxes(connection, event)
            return
        }
        val effectiveSensitivity = PointerScaler.scaleRelativeDelta(1f, displayDensity, prefs.trackpadSensitivity)
        val isTouchpad = InputDeviceClassifier.isTouchpadSource(event.source) ||
            (event.source and InputDevice.SOURCE_CLASS_POSITION) != 0
        if (isTouchpad) {
            val action = event.actionMasked
            val isDownOrUp = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
            val count = event.pointerCount
            var sumX = 0f; var sumY = 0f
            for (i in 0 until count) { sumX += event.getX(i); sumY += event.getY(i) }
            val cx = if (count > 0) sumX / count else 0f
            val cy = if (count > 0) sumY / count else 0f
            when (val tp = touchpadTracker.onEvent(
                isDownOrUp, count, cx, cy,
                event.getAxisValue(MotionEvent.AXIS_RELATIVE_X), event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y),
                effectiveSensitivity, prefs.naturalScroll
            )) {
                is TouchpadAction.RelativeMove -> {
                    val dx = tp.dx.toInt().toShort(); val dy = tp.dy.toInt().toShort()
                    if (dx.toInt() != 0 || dy.toInt() != 0) connection.sendMouseMove(dx, dy)
                }
                is TouchpadAction.Scroll -> {
                    if (tp.vScroll != 0f) connection.sendMouseHighResScroll((tp.vScroll * 120f).toInt().toShort())
                    if (tp.hScroll != 0f) connection.sendMouseHighResHScroll((tp.hScroll * 120f).toInt().toShort())
                }
                TouchpadAction.None -> Unit
            }
        } else {
            var relX = 0f
            var relY = 0f
            for (i in 0 until event.historySize) {
                val hx = event.getHistoricalAxisValue(MotionEvent.AXIS_RELATIVE_X, 0, i)
                val hy = event.getHistoricalAxisValue(MotionEvent.AXIS_RELATIVE_Y, 0, i)
                relX += if (hx != 0f) hx else event.getHistoricalX(0, i)
                relY += if (hy != 0f) hy else event.getHistoricalY(0, i)
            }
            relX += event.getAxisValue(MotionEvent.AXIS_RELATIVE_X).let { if (it != 0f) it else event.x }
            relY += event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y).let { if (it != 0f) it else event.y }
            moveRemX += relX * effectiveSensitivity
            moveRemY += relY * effectiveSensitivity
            val dx = moveRemX.toInt()
            val dy = moveRemY.toInt()
            moveRemX -= dx
            moveRemY -= dy
            if (dx != 0 || dy != 0) {
                connection.sendMouseMove(
                    dx.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort(),
                    dy.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                )
            }
        }
        dispatchButtons(connection, event.buttonState)
    }

    fun dispatchScrollAxes(connection: NvConnection, event: MotionEvent) {
        if (event.actionMasked != MotionEvent.ACTION_SCROLL) return
        val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        val h = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
        val delta = scrollAccumulator.accumulate(hAxis = h, vAxis = v)
        if (delta.vScrollUnits.toInt() != 0) connection.sendMouseHighResScroll(delta.vScrollUnits)
        if (delta.hScrollUnits.toInt() != 0) connection.sendMouseHighResHScroll(delta.hScrollUnits)
    }

    fun dispatchButtons(connection: NvConnection, buttonState: Int) {
        val changed = buttonState xor lastButtonState
        if (changed == 0) return
        toggleButton(connection, changed, buttonState, MotionEvent.BUTTON_PRIMARY, MouseButtonPacket.BUTTON_LEFT)
        toggleButton(connection, changed, buttonState, MotionEvent.BUTTON_SECONDARY, MouseButtonPacket.BUTTON_RIGHT)
        toggleButton(connection, changed, buttonState, MotionEvent.BUTTON_TERTIARY, MouseButtonPacket.BUTTON_MIDDLE)
        toggleButton(connection, changed, buttonState, MotionEvent.BUTTON_BACK, MouseButtonPacket.BUTTON_X1)
        toggleButton(connection, changed, buttonState, MotionEvent.BUTTON_FORWARD, MouseButtonPacket.BUTTON_X2)
        lastButtonState = buttonState
    }

    private fun toggleButton(connection: NvConnection, changed: Int, state: Int, androidBit: Int, moonButton: Byte) {
        if ((changed and androidBit) == 0) return
        if ((state and androidBit) != 0) connection.sendMouseButtonDown(moonButton) else connection.sendMouseButtonUp(moonButton)
    }
}
