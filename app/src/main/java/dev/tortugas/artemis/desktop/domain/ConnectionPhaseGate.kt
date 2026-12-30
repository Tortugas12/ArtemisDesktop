package dev.tortugas.artemis.desktop.domain

import kotlin.math.abs

/**
 * Holds back display changes until a new stream is connected and its window has settled.
 *
 * A stream opens as a window and only then goes fullscreen, so its size changes while the first
 * connection is still being made. Reconnecting for that change breaks the connection in progress.
 */
class ConnectionPhaseGate(private val jitterPx: Int = DisplayResolutionCalculator.DEFAULT_RESIZE_THRESHOLD_PX) {
    enum class OnOpen { NOTHING, CHECK_WINDOW_SIZE, RECONNECT }

    private var connected = false
    private var windowSettled = false
    private var firstSize: Pair<Int, Int>? = null
    private var lastSize: Pair<Int, Int>? = null

    /** The display change asked for while the gate was closed. The latest one wins. */
    var pendingResolution: Pair<Int, Int>? = null
        private set

    val isOpen: Boolean get() = connected && windowSettled

    fun onSizeWhileClosed(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (firstSize == null) firstSize = width to height
        lastSize = width to height
    }

    /** Returns true if the change can be made now; otherwise it is remembered until the gate opens. */
    fun requestResolution(width: Int, height: Int): Boolean {
        if (isOpen) return true
        pendingResolution = width to height
        return false
    }

    fun onConnected(): OnOpen = open { connected = true }

    fun onWindowSettled(): OnOpen = open { windowSettled = true }

    private fun open(change: () -> Unit): OnOpen {
        val wasOpen = isOpen
        change()
        return when {
            wasOpen || !isOpen -> OnOpen.NOTHING
            pendingResolution != null -> OnOpen.RECONNECT
            windowWasResized() -> OnOpen.CHECK_WINDOW_SIZE
            else -> OnOpen.NOTHING
        }
    }

    private fun windowWasResized(): Boolean {
        val (w0, h0) = firstSize ?: return false
        val (w1, h1) = lastSize ?: return false
        return abs(w1 - w0) > jitterPx || abs(h1 - h0) > jitterPx
    }
}
