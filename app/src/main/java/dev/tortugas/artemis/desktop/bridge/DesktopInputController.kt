package dev.tortugas.artemis.desktop.bridge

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
import dev.tortugas.artemis.desktop.domain.InputDeviceClassifier
import dev.tortugas.artemis.desktop.domain.InputMode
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
    private val onTopCenterHoverChanged: (Boolean) -> Unit,
    private val onGamepadActivity: () -> Unit,
    private val onCaptureStateChanged: (Boolean) -> Unit
) {
    private val pointerHelper = PointerDispatchHelper()
    private var hoverZoneActive = false
    private var overlayOpen = false
    private var startPressed = false
    private var selectPressed = false

    var inputMode: InputMode = InputMode.DESKTOP_ABSOLUTE; private set
    var isGrabbed: Boolean = false; private set
    var pointerReleasedByUser: Boolean = false; private set

    fun applyMode(mode: InputMode, prefs: DesktopPreferences, grabOverride: Boolean? = null) {
        inputMode = mode
        pointerReleasedByUser = false
        isGrabbed = grabOverride ?: (mode == InputMode.GAMING_CAPTURED)
        pointerHelper.reset()
        updateCaptureAndCursor(prefs)
    }

    fun toggleUserPointerRelease(prefs: DesktopPreferences): Boolean {
        pointerReleasedByUser = !pointerReleasedByUser
        isGrabbed = if (pointerReleasedByUser) false else (inputMode == InputMode.GAMING_CAPTURED)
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
        updateCaptureAndCursor(prefs)
    }

    fun onWindowFocusChanged(hasFocus: Boolean, prefs: DesktopPreferences) {
        if (hasFocus) updateCaptureAndCursor(prefs)
        else { pointerHelper.reset(); onCaptureStateChanged(false) }
    }

    private fun updateCaptureAndCursor(prefs: DesktopPreferences) {
        val shouldCapture = !overlayOpen && !pointerReleasedByUser && isGrabbed
        if (shouldCapture) {
            streamContainer.requestPointerCapture()
            windowController.applyCursorVisibility(streamContainer, hideLocalCursor = true)
            game.setMetaKeyCaptureState(prefs.captureSystemKeysInGaming)
        } else {
            streamContainer.releasePointerCapture()
            val hideCursor = !pointerReleasedByUser &&
                !overlayOpen &&
                inputMode == InputMode.DESKTOP_ABSOLUTE &&
                prefs.cursorBehavior == CursorBehavior.HIDE_LOCAL_IN_DESKTOP
            windowController.applyCursorVisibility(streamContainer, hideLocalCursor = hideCursor)
            game.setMetaKeyCaptureState(false)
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
        updateTopCenterHover(event)
        if (overlayOpen) return false
        if (pointerReleasedByUser || isGrabbed) return true

        val connection = conn ?: return true
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) { pointerHelper.dispatchScrollAxes(connection, event); return true }
        val w = streamContainer.width; val h = streamContainer.height
        if (w > 0 && h > 0) {
            connection.sendMousePosition(event.x.coerceIn(0f, w.toFloat()).toInt().toShort(), event.y.coerceIn(0f, h.toFloat()).toInt().toShort(), w.toShort(), h.toShort())
        }
        pointerHelper.dispatchButtons(connection, event.buttonState)
        return true
    }

    fun handleTouch(view: View, event: MotionEvent): Boolean {
        hardwareMonitor.reportInputEvent(event)
        if (overlayOpen) return false
        val isMouseOrTouchpad = (event.pointerCount > 0 && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) ||
            InputDeviceClassifier.isTouchpadSource(event.source)
        if (!isMouseOrTouchpad) return false
        if (pointerReleasedByUser) return true
        return handleGenericMotion(event, DesktopPrefsRepository.getInstance(game).current)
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
        if (ControllerHandler.isGameControllerDevice(event.device)) {
            onGamepadActivity(); checkGamepadStartSelectCombo(event); return false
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
        if (inputMode == InputMode.DESKTOP_ABSOLUTE && (event.keyCode == KeyEvent.KEYCODE_META_LEFT || event.keyCode == KeyEvent.KEYCODE_META_RIGHT)) return false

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
        connection.sendKeyboardInput(translated, if (isDown) KeyboardPacket.KEY_DOWN else KeyboardPacket.KEY_UP, buildPacketModifiers(event), flags)
        return true
    }

    private fun checkGamepadStartSelectCombo(event: KeyEvent) {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_START -> startPressed = down
            KeyEvent.KEYCODE_BUTTON_SELECT -> selectPressed = down
        }
        if (down && event.repeatCount == 0 && startPressed && selectPressed) onShortcutAction(DesktopShortcutAction.OPEN_QUICK_MENU)
    }

    private fun updateTopCenterHover(event: MotionEvent) {
        val width = streamContainer.width.takeIf { it > 0 } ?: return
        val thresholdPx = 12f * game.resources.displayMetrics.density
        val inZone = event.y <= thresholdPx && event.x in (width * 0.32f)..(width * 0.68f)
        if (inZone != hoverZoneActive) { hoverZoneActive = inZone; onTopCenterHoverChanged(inZone) }
    }

    private fun buildPacketModifiers(event: KeyEvent): Byte {
        var mod = 0
        if (event.isShiftPressed) mod = mod or KeyboardPacket.MODIFIER_SHIFT.toInt()
        if (event.isCtrlPressed) mod = mod or KeyboardPacket.MODIFIER_CTRL.toInt()
        if (event.isAltPressed) mod = mod or KeyboardPacket.MODIFIER_ALT.toInt()
        if (event.isMetaPressed) mod = mod or KeyboardPacket.MODIFIER_META.toInt()
        return mod.toByte()
    }

    private fun flushHostModifiers(connection: NvConnection) {
        for (vk in MODIFIER_VKS) {
            connection.sendKeyboardInput(vk, KeyboardPacket.KEY_UP, 0.toByte(), 0.toByte())
        }
    }

    companion object {
        private val MODIFIER_VKS = shortArrayOf(
            0xA0.toShort(), 0xA1.toShort(),
            0xA2.toShort(), 0xA3.toShort(),
            0xA4.toShort(), 0xA5.toShort()
        )
    }
}
