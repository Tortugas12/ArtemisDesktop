package dev.tortugas.artemis.desktop.bridge

import android.os.Build
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.limelight.Game
import com.limelight.binding.input.ControllerHandler
import com.limelight.binding.input.KeyboardTranslator
import com.limelight.nvstream.NvConnection
import com.limelight.nvstream.input.KeyboardPacket
import com.limelight.nvstream.jni.MoonBridge
import com.limelight.ui.StreamContainer
import dev.tortugas.artemis.desktop.domain.CursorBehavior
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.HeldKeys
import dev.tortugas.artemis.desktop.domain.InputDeviceClassifier
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.IslandGamepadRouter
import dev.tortugas.artemis.desktop.domain.IslandGamepadRouter.Route
import dev.tortugas.artemis.desktop.domain.MetaKeyDisposition
import dev.tortugas.artemis.desktop.domain.MetaKeyPolicy
import dev.tortugas.artemis.desktop.domain.ModifierState
import dev.tortugas.artemis.desktop.domain.ShortcutChordDetector

class DesktopInputController(
    private val game: Game,
    private val streamContainer: StreamContainer,
    private val conn: NvConnection?,
    private val keyboardTranslator: KeyboardTranslator?,
    private val hardwareMonitor: HardwareDeviceMonitor,
    private val windowController: DesktopWindowController,
    private val onShortcutAction: (DesktopShortcutAction) -> Unit,
    private val onGamepadActivity: () -> Unit,
    private val onCaptureStateChanged: (Boolean) -> Unit,
    private val onPointerRecapturedByClick: () -> Unit = {}
) {
    private val pointerHelper = PointerDispatchHelper()
    private val heldKeys = HeldKeys<Pair<Short, Byte>>()
    private var overlayOpen = false
    private var hasWindowFocus = game.hasWindowFocus()
    private val gamepadRouter = IslandGamepadRouter(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_B)

    var inputMode: InputMode = InputMode.DESKTOP_ABSOLUTE; private set
    var isGrabbed: Boolean = false; private set
    var pointerReleasedByUser: Boolean = false; private set

    fun applyMode(mode: InputMode, prefs: DesktopPreferences, grabOverride: Boolean? = null) {
        inputMode = mode
        pointerReleasedByUser = false
        isGrabbed = grabOverride ?: true
        pointerHelper.reset()
        if (mode == InputMode.GAMING_CAPTURED) conn?.let(::flushMetaKeys)
        updateCaptureAndCursor(prefs)
    }

    fun toggleUserPointerRelease(prefs: DesktopPreferences): Boolean {
        pointerReleasedByUser = !pointerReleasedByUser
        isGrabbed = !pointerReleasedByUser
        pointerHelper.reset()
        updateCaptureAndCursor(prefs)
        return pointerReleasedByUser
    }

    fun reapplyAfterConnect(prefs: DesktopPreferences) {
        if (!pointerReleasedByUser) {
            updateCaptureAndCursor(prefs)
        }
    }

    fun onOverlayVisibilityChanged(visible: Boolean, prefs: DesktopPreferences) {
        overlayOpen = visible
        if (visible) releaseHeldKeys()
        updateCaptureAndCursor(prefs)
    }

    fun onWindowFocusChanged(hasFocus: Boolean, prefs: DesktopPreferences) {
        hasWindowFocus = hasFocus
        if (hasFocus) updateCaptureAndCursor(prefs)
        else { pointerHelper.reset(); releaseHeldKeys(); onCaptureStateChanged(false) }
    }

    private fun updateCaptureAndCursor(prefs: DesktopPreferences) {
        val shouldCapture = !overlayOpen && !pointerReleasedByUser && isGrabbed
        if (shouldCapture) {
            if (!streamContainer.hasFocus()) {
                streamContainer.requestFocus()
            }
            if (hasWindowFocus || game.hasWindowFocus()) {
                streamContainer.requestPointerCapture()
            } else {
                streamContainer.post {
                    if (!overlayOpen && !pointerReleasedByUser && isGrabbed && game.hasWindowFocus()) {
                        if (!streamContainer.hasFocus()) streamContainer.requestFocus()
                        streamContainer.requestPointerCapture()
                    }
                }
            }
            windowController.applyCursorVisibility(streamContainer, hideLocalCursor = true)
        } else {
            streamContainer.releasePointerCapture()
            val hideCursor = !pointerReleasedByUser &&
                !overlayOpen &&
                inputMode == InputMode.DESKTOP_ABSOLUTE &&
                prefs.cursorBehavior == CursorBehavior.HIDE_LOCAL_IN_DESKTOP
            windowController.applyCursorVisibility(streamContainer, hideLocalCursor = hideCursor)
        }
        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            game.setMetaKeyCaptureState(!overlayOpen && (inputMode == InputMode.GAMING_CAPTURED || !pointerReleasedByUser))
        }
        onCaptureStateChanged(shouldCapture)
    }

    fun handleGenericMotion(event: MotionEvent, prefs: DesktopPreferences): Boolean {
        hardwareMonitor.reportInputEvent(event)
        val src = event.source
        if (InputDeviceClassifier.isGamepadSource(src)) { onGamepadActivity(); return false }
        val isPointer = (src and InputDevice.SOURCE_CLASS_POINTER) != 0 ||
            (src and InputDevice.SOURCE_CLASS_POSITION) != 0 ||
            src == InputDevice.SOURCE_MOUSE_RELATIVE
        if (!isPointer) return false
        if (overlayOpen) return false
        if (pointerReleasedByUser || isGrabbed) return true

        val connection = conn ?: return true
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            pointerHelper.dispatchScrollAxes(connection, event, prefs)
            return true
        }
        dispatchAbsolutePointer(connection, event.x, event.y, event.buttonState)
        return true
    }

    fun handleTouch(view: View, event: MotionEvent): Boolean {
        hardwareMonitor.reportInputEvent(event)
        if (overlayOpen) return false
        val isPointerTouch = InputDeviceClassifier.isMouseSource(event.source) ||
            InputDeviceClassifier.isTouchpadSource(event.source) ||
            (event.pointerCount > 0 && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)
        if (!isPointerTouch) return false
        val prefs = DesktopPrefsRepository.getInstance(game).current
        if (pointerReleasedByUser) {
            val isPrimaryDown = event.actionMasked == MotionEvent.ACTION_DOWN &&
                (event.buttonState == 0 || (event.buttonState and MotionEvent.BUTTON_PRIMARY) != 0)
            if (isPrimaryDown && prefs.clickToRecapturePointer) {
                pointerReleasedByUser = false
                isGrabbed = true
                pointerHelper.reset()
                updateCaptureAndCursor(prefs)
                onPointerRecapturedByClick()
            }
            return true
        }
        if (isGrabbed) return true

        val connection = conn ?: return true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            when (event.classification) {
                MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE -> {
                    pointerHelper.dispatchTwoFingerSwipe(connection, event, prefs, game.resources.displayMetrics.density)
                    return true
                }
                MotionEvent.CLASSIFICATION_PINCH,
                4 /* MotionEvent.CLASSIFICATION_MULTI_FINGER_SWIPE (@hide in SDK 36) */ -> {
                    if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        pointerHelper.resetDesktopScroll()
                    }
                    return true
                }
            }
        }

        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            pointerHelper.resetDesktopScroll()
        }
        val x = if (view === streamContainer) event.x else event.x - streamContainer.x
        val y = if (view === streamContainer) event.y else event.y - streamContainer.y
        dispatchAbsolutePointer(connection, x, y, event.buttonState)
        return true
    }

    private fun dispatchAbsolutePointer(connection: NvConnection, x: Float, y: Float, buttonState: Int) {
        val w = streamContainer.width
        val h = streamContainer.height
        if (w > 0 && h > 0) {
            connection.sendMousePosition(
                x.coerceIn(0f, w.toFloat()).toInt().toShort(),
                y.coerceIn(0f, h.toFloat()).toInt().toShort(),
                w.toShort(),
                h.toShort()
            )
        }
        pointerHelper.dispatchButtons(connection, buttonState)
    }

    fun handleCapturedPointer(event: MotionEvent, prefs: DesktopPreferences): Boolean {
        hardwareMonitor.reportInputEvent(event)
        if (overlayOpen) return false
        if (pointerReleasedByUser || !isGrabbed) return true
        val connection = conn ?: return true
        pointerHelper.dispatchCaptured(connection, event, prefs, game.resources.displayMetrics.density)
        return true
    }

    fun handleKeyEvent(event: KeyEvent, prefs: DesktopPreferences): Boolean {
        hardwareMonitor.reportInputEvent(event)
        // First: a keyboard that was just unplugged has no device any more and would pass for a controller
        if (event.action == KeyEvent.ACTION_UP) heldKeys.onUp(event.keyCode)?.let { (key, flags) ->
            conn?.sendKeyboardInput(key, KeyboardPacket.KEY_UP, buildPacketModifiers(event), flags); return true }
        if (ControllerHandler.isGameControllerDevice(event.device)) {
            onGamepadActivity()
            val route = gamepadRouter.onButton(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount > 0, overlayOpen)
            if (route == Route.CLOSE_ISLAND || route == Route.TO_HOST_AND_OPEN_ISLAND) onShortcutAction(DesktopShortcutAction.OPEN_QUICK_MENU)
            return route == Route.ISLAND || route == Route.CLOSE_ISLAND
        }
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val mods = ModifierState(event.isCtrlPressed, event.isAltPressed, event.isShiftPressed)
        ShortcutChordDetector.detect(isDown, event.repeatCount, event.keyCode, mods)?.let { action ->
            conn?.let(::flushHostModifiers)
            onShortcutAction(action)
            return true
        }
        val src = event.source
        if ((src == InputDevice.SOURCE_MOUSE || src == InputDevice.SOURCE_MOUSE_RELATIVE) && event.keyCode == KeyEvent.KEYCODE_BACK) return true
        if (overlayOpen) return false

        val isCaptured = !pointerReleasedByUser && isGrabbed
        when (MetaKeyPolicy.resolve(
            keyCode = event.keyCode,
            isMetaModifierPressed = event.isMetaPressed,
            hasWindowFocus = hasWindowFocus || game.hasWindowFocus(),
            overlayOpen = overlayOpen,
            inputMode = inputMode,
            isFullscreen = !game.isInMultiWindowMode,
            isPointerCaptured = isCaptured,
            pointerReleasedByUser = pointerReleasedByUser
        )) {
            MetaKeyDisposition.PASS_TO_OS -> return false
            MetaKeyDisposition.SWALLOW_LOCKOUT -> return true
            MetaKeyDisposition.SEND_TO_HOST, null -> Unit
        }

        val connection = conn ?: return false
        val translator = keyboardTranslator ?: return false
        val translated = translator.translate(event.keyCode, event.scanCode, event.deviceId)
        if (translated == 0.toShort()) {
            val uni = event.unicodeChar
            if (isDown && (uni and KeyCharacterMap.COMBINING_ACCENT) == 0 && (uni and KeyCharacterMap.COMBINING_ACCENT_MASK) != 0) {
                connection.sendUtf8Text(uni.toChar().toString()); return true
            }
            return false
        }
        if (isDown && event.repeatCount > 0) return true
        val flags: Byte = if (translator.hasNormalizedMapping(event.keyCode, event.deviceId)) 0 else MoonBridge.SS_KBE_FLAG_NON_NORMALIZED.toByte()
        if (isDown) heldKeys.onDown(event.keyCode, translated to flags)
        connection.sendKeyboardInput(translated, if (isDown) KeyboardPacket.KEY_DOWN else KeyboardPacket.KEY_UP, buildPacketModifiers(event), flags)
        return true
    }

    /** True when a controller stick or D-pad should move around in the open Command Island. A stick at rest still reaches the PC. */
    fun islandOwnsGamepad(event: MotionEvent): Boolean = overlayOpen && InputDeviceClassifier.isGamepadSource(event.source) &&
        STICK_AXES.any { axis ->
            kotlin.math.abs(event.getAxisValue(axis)) > STICK_AT_REST ||
                // A quick tap can arrive as one event that already ends at rest
                (0 until event.historySize).any { kotlin.math.abs(event.getHistoricalAxisValue(axis, it)) > STICK_AT_REST }
        }

    private fun buildPacketModifiers(event: KeyEvent): Byte {
        var mod = 0
        if (event.isShiftPressed) mod = mod or KeyboardPacket.MODIFIER_SHIFT.toInt()
        if (event.isCtrlPressed) mod = mod or KeyboardPacket.MODIFIER_CTRL.toInt()
        if (event.isAltPressed) mod = mod or KeyboardPacket.MODIFIER_ALT.toInt()
        if (event.isMetaPressed) mod = mod or KeyboardPacket.MODIFIER_META.toInt()
        return mod.toByte()
    }

    private fun releaseHeldKeys() = heldKeys.releaseAll().forEach { (key, flags) -> conn?.sendKeyboardInput(key, KeyboardPacket.KEY_UP, 0.toByte(), flags) }
    private fun flushMetaKeys(connection: NvConnection) =
        listOf(0x5B, 0x5C).forEach { connection.sendKeyboardInput(it.toShort(), KeyboardPacket.KEY_UP, 0.toByte(), 0.toByte()) }
    private fun flushHostModifiers(connection: NvConnection) =
        MODIFIER_VKS.forEach { connection.sendKeyboardInput(it, KeyboardPacket.KEY_UP, 0.toByte(), 0.toByte()) }

    companion object {
        private const val STICK_AT_REST = 0.15f
        private val STICK_AXES = intArrayOf(
            MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS
        )
        private val MODIFIER_VKS = shortArrayOf(
            0xA0.toShort(), 0xA1.toShort(),
            0xA2.toShort(), 0xA3.toShort(),
            0xA4.toShort(), 0xA5.toShort(),
            0x5B.toShort(), 0x5C.toShort()
        )
    }
}
