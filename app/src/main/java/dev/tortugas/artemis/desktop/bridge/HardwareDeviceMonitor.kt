package dev.tortugas.artemis.desktop.bridge

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.SparseIntArray
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.InputDeviceClassifier
import dev.tortugas.artemis.desktop.domain.InputDeviceDescriptor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConnectedDevicesState(
    val devices: List<InputDeviceDescriptor> = emptyList(),
    val activeSource: ActiveInputSource = ActiveInputSource.TRACKPAD,
    val gamepadCount: Int = 0,
    val hasExternalMouse: Boolean = false,
    val hasTouchpad: Boolean = false,
    val hasKeyboard: Boolean = false
)

class HardwareDeviceMonitor(context: Context) {
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var registered = false
    private var lastDeviceId = Int.MIN_VALUE
    private var lastEventSource = 0
    private var lastToolType = Int.MIN_VALUE
    private val deviceClassCache = SparseIntArray()

    private val _state = MutableStateFlow(ConnectedDevicesState())
    val state: StateFlow<ConnectedDevicesState> = _state.asStateFlow()

    private val listener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshDevices()
        override fun onInputDeviceChanged(deviceId: Int) = refreshDevices()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshDevices()
    }

    fun start() {
        if (registered) return
        registered = true
        inputManager.registerInputDeviceListener(listener, mainHandler)
        refreshDevices()
    }

    fun stop() {
        if (!registered) return
        registered = false
        lastDeviceId = Int.MIN_VALUE
        lastEventSource = 0
        lastToolType = Int.MIN_VALUE
        deviceClassCache.clear()
        inputManager.unregisterInputDeviceListener(listener)
    }

    fun refreshDevices() {
        lastDeviceId = Int.MIN_VALUE
        lastEventSource = 0
        lastToolType = Int.MIN_VALUE
        deviceClassCache.clear()
        val descriptors = inputManager.inputDeviceIds.toList().mapNotNull { id ->
            val dev = inputManager.getInputDevice(id) ?: return@mapNotNull null
            if (dev.isVirtual) return@mapNotNull null
            val sources = dev.sources
            val isClassifiedHardware = InputDeviceClassifier.isGamepadSource(sources) ||
                InputDeviceClassifier.isTouchpadSource(sources) ||
                InputDeviceClassifier.isMouseSource(sources) ||
                InputDeviceClassifier.isKeyboardSource(sources)
            if (!isClassifiedHardware) return@mapNotNull null
            val isExternal = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && dev.isExternal
            val classified = InputDeviceClassifier.classifySource(sources, isExternal)
            deviceClassCache.put(dev.id, classified.ordinal)
            InputDeviceDescriptor(
                id = dev.id,
                name = dev.name ?: "Input Device",
                sources = sources,
                isExternal = isExternal
            )
        }

        val gamepads = descriptors.count { InputDeviceClassifier.isGamepadSource(it.sources) }
        val hasMouse = descriptors.any {
            InputDeviceClassifier.isMouseSource(it.sources) && !InputDeviceClassifier.isTouchpadSource(it.sources)
        }
        val hasTouchpad = descriptors.any { InputDeviceClassifier.isTouchpadSource(it.sources) }
        val hasKeyboard = descriptors.any {
            InputDeviceClassifier.isKeyboardSource(it.sources) && !InputDeviceClassifier.isGamepadSource(it.sources)
        }

        val currentActive = _state.value.activeSource
        val nextActive = if (gamepads == 0 && currentActive == ActiveInputSource.GAMEPAD) {
            if (hasMouse) ActiveInputSource.MOUSE else ActiveInputSource.TRACKPAD
        } else {
            currentActive
        }

        _state.value = ConnectedDevicesState(
            devices = descriptors,
            activeSource = nextActive,
            gamepadCount = gamepads,
            hasExternalMouse = hasMouse,
            hasTouchpad = hasTouchpad,
            hasKeyboard = hasKeyboard
        )
    }

    fun reportInputEvent(event: InputEvent) {
        val sources = event.source
        val devId = event.deviceId
        val toolType = if (event is MotionEvent && event.pointerCount > 0) event.getToolType(0) else Int.MIN_VALUE
        if (devId == lastDeviceId && sources == lastEventSource && toolType == lastToolType) return
        lastDeviceId = devId
        lastEventSource = sources
        lastToolType = toolType

        val cachedOrdinal = deviceClassCache.get(devId, -1)
        val detected = when {
            InputDeviceClassifier.isGamepadSource(sources) -> ActiveInputSource.GAMEPAD
            event is MotionEvent && InputDeviceClassifier.isTouchpadSource(sources) -> ActiveInputSource.TRACKPAD
            event is MotionEvent && (event.pointerCount > 0 && event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER &&
                (sources and InputDevice.SOURCE_TOUCHSCREEN) != InputDevice.SOURCE_TOUCHSCREEN) -> ActiveInputSource.TRACKPAD
            event is MotionEvent && InputDeviceClassifier.isMouseSource(sources) -> {
                if (cachedOrdinal == ActiveInputSource.TRACKPAD.ordinal) {
                    ActiveInputSource.TRACKPAD
                } else if (cachedOrdinal == ActiveInputSource.MOUSE.ordinal) {
                    ActiveInputSource.MOUSE
                } else {
                    val device = event.device
                    val isExternal = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (device?.isExternal == true)
                    if (device != null && InputDeviceClassifier.isTouchpadSource(device.sources) && !isExternal) {
                        ActiveInputSource.TRACKPAD
                    } else {
                        ActiveInputSource.MOUSE
                    }
                }
            }
            event is KeyEvent && InputDeviceClassifier.isKeyboardSource(sources) -> ActiveInputSource.KEYBOARD
            cachedOrdinal >= 0 -> ActiveInputSource.entries[cachedOrdinal]
            else -> {
                val isExternal = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && (event.device?.isExternal == true)
                InputDeviceClassifier.classifySource(sources, isExternal)
            }
        }

        if (detected != _state.value.activeSource && detected != ActiveInputSource.TOUCH) {
            _state.value = _state.value.copy(activeSource = detected)
        }
    }
}
