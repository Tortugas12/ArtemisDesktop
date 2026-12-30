package dev.tortugas.artemis.desktop

import dev.tortugas.artemis.desktop.domain.ConnectionPhaseGate
import dev.tortugas.artemis.desktop.domain.ConnectionPhaseGate.OnOpen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionPhaseGateTest {
    private val gate = ConnectionPhaseGate()

    @Test
    fun `a slow switch to fullscreen never reconnects while connecting`() {
        gate.onSizeWhileClosed(1296, 728)
        gate.onSizeWhileClosed(1920, 1080)
        assertFalse(gate.requestResolution(1296, 728))
        assertFalse(gate.isOpen)
        assertEquals(OnOpen.NOTHING, gate.onWindowSettled())
        assertFalse(gate.requestResolution(1280, 720))
        assertEquals("one change, once connected", OnOpen.RECONNECT, gate.onConnected())
        assertEquals("the latest request wins", 1280 to 720, gate.pendingResolution)
        assertTrue(gate.requestResolution(800, 600))
    }

    @Test
    fun `opens in either order and only once`() {
        assertEquals(OnOpen.NOTHING, gate.onConnected())
        assertFalse(gate.isOpen)
        gate.onSizeWhileClosed(800, 600); gate.onSizeWhileClosed(1000, 600)
        assertEquals(OnOpen.CHECK_WINDOW_SIZE, gate.onWindowSettled())
        assertEquals("the timeout firing late does nothing", OnOpen.NOTHING, gate.onWindowSettled())
        assertEquals(OnOpen.NOTHING, gate.onConnected())
    }

    @Test
    fun `an ordinary windowed launch does not resize itself`() {
        gate.onSizeWhileClosed(1296, 728); gate.onSizeWhileClosed(1296, 700); gate.onSizeWhileClosed(0, 0)
        gate.onWindowSettled()
        assertEquals(OnOpen.NOTHING, gate.onConnected())
        assertNull(gate.pendingResolution)
    }
}
