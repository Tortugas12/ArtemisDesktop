package dev.tortugas.artemis.desktop.bridge

import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.input.MouseButtonPacket
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScrollTracker
import dev.tortugas.artemis.desktop.domain.HighResScrollAccumulator
import dev.tortugas.artemis.desktop.domain.HighResScrollDelta
import dev.tortugas.artemis.desktop.domain.InputDeviceClassifier
import dev.tortugas.artemis.desktop.domain.PointerScaler
import dev.tortugas.artemis.desktop.domain.RelativeMoveAccumulator
import dev.tortugas.artemis.desktop.domain.TouchpadAction
import dev.tortugas.artemis.desktop.domain.TouchpadCaptureTracker

internal class PointerDispatchHelper {
    private val touchpadTracker = TouchpadCaptureTracker()
    private val desktopScrollTracker = DesktopScrollTracker()
    private val scrollAccumulator = HighResScrollAccumulator()
    private val touchpadScroll = HighResScrollAccumulator()
    private val moves = RelativeMoveAccumulator()
    private var lastButtonState = 0

    fun reset() {
        touchpadScroll.reset()
        moves.reset()
        touchpadTracker.reset()
        desktopScrollTracker.reset()
        scrollAccumulator.reset()
        lastButtonState = 0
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
                sumOverBatch(event, MotionEvent.AXIS_RELATIVE_X), sumOverBatch(event, MotionEvent.AXIS_RELATIVE_Y),
                effectiveSensitivity, prefs.naturalScroll
            )) {
                is TouchpadAction.RelativeMove -> move(connection, tp.dx, tp.dy)
                is TouchpadAction.Scroll -> send(connection, touchpadScroll.accumulate(tp.hScroll, tp.vScroll))
                TouchpadAction.None -> Unit
            }
        } else if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            dispatchScrollAxes(connection, event, prefs)
            return
        } else {
            val relX = sumOverBatch(event, MotionEvent.AXIS_RELATIVE_X).let { if (it != 0f) it else sumOverBatch(event, MotionEvent.AXIS_X) }
            val relY = sumOverBatch(event, MotionEvent.AXIS_RELATIVE_Y).let { if (it != 0f) it else sumOverBatch(event, MotionEvent.AXIS_Y) }
            move(connection, relX * effectiveSensitivity, relY * effectiveSensitivity)
        }
        dispatchButtons(connection, event.buttonState)
    }

    /** Android can deliver several movements in one event; every one of them counts. */
    private fun sumOverBatch(event: MotionEvent, axis: Int): Float {
        var sum = event.getAxisValue(axis)
        for (i in 0 until event.historySize) sum += event.getHistoricalAxisValue(axis, i)
        return sum
    }

    private fun move(connection: NvConnection, dx: Float, dy: Float) {
        val (x, y) = moves.add(dx, dy)
        if (x != 0 || y != 0) connection.sendMouseMove(x.toShort(), y.toShort())
    }

    /** Natural Scrolling is a trackpad setting: mouse wheels keep their direction. */
    fun dispatchScrollAxes(connection: NvConnection, event: MotionEvent, prefs: DesktopPreferences) {
        if (event.actionMasked != MotionEvent.ACTION_SCROLL) return
        val fromTrackpad = InputDeviceClassifier.isTouchpadSource(event.source) || event.device?.supportsSource(InputDevice.SOURCE_TOUCHPAD) == true
        val sign = if (fromTrackpad && !prefs.naturalScroll) -1f else 1f
        val v = sumOverBatch(event, MotionEvent.AXIS_VSCROLL) * sign
        val h = sumOverBatch(event, MotionEvent.AXIS_HSCROLL) * sign
        send(connection, scrollAccumulator.accumulate(hAxis = h, vAxis = v))
    }

    private fun send(connection: NvConnection, delta: HighResScrollDelta) {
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
