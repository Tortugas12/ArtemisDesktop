package dev.tortugas.artemis.desktop.bridge

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

object DesktopSessionRegistry {
    private val activeCount = AtomicInteger(0)
    private val _isSessionActive = MutableStateFlow(false)
    val isSessionActive: StateFlow<Boolean> = _isSessionActive.asStateFlow()

    fun onSessionAttached() {
        val count = activeCount.incrementAndGet()
        _isSessionActive.value = count > 0
    }

    fun onSessionDetached() {
        val count = activeCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        _isSessionActive.value = count > 0
    }

    internal fun resetForTest() {
        activeCount.set(0)
        _isSessionActive.value = false
    }
}
