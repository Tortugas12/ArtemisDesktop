package dev.tortugas.artemis.desktop

import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.IslandGamepadRouter
import dev.tortugas.artemis.desktop.domain.IslandGamepadRouter.Route
import dev.tortugas.artemis.desktop.domain.RelativeMoveAccumulator
import dev.tortugas.artemis.desktop.domain.SavedWindow
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
import dev.tortugas.artemis.desktop.domain.StreamFailureText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRulesTest {
    private val start = 1
    private val select = 2
    private val b = 3
    private val a = 4
    private fun router() = IslandGamepadRouter(start, select, b)
    private fun IslandGamepadRouter.down(button: Int, open: Boolean) = onButton(button, isDown = true, isRepeat = false, islandOpen = open)
    private fun IslandGamepadRouter.up(button: Int, open: Boolean) = onButton(button, isDown = false, isRepeat = false, islandOpen = open)

    @Test
    fun startAndSelectOpenTheIslandAndAreStillReleasedOnTheHost() {
        val r = router()
        assertEquals(Route.TO_HOST, r.down(start, false))
        assertEquals(Route.TO_HOST_AND_OPEN_ISLAND, r.down(select, false))
        assertEquals(Route.TO_HOST, r.up(start, true))
        assertEquals(Route.TO_HOST, r.up(select, true))
    }

    @Test
    fun buttonsPressedInTheIslandNeverReachTheHost() {
        val r = router()
        assertEquals(Route.ISLAND, r.down(a, true))
        assertEquals(Route.ISLAND, r.up(a, true))
        assertEquals(Route.CLOSE_ISLAND, r.down(b, true))
        assertEquals("B is released after the island has closed", Route.ISLAND, r.up(b, false))
        assertEquals(Route.TO_HOST, r.down(b, false))
    }

    @Test
    fun startAndSelectAlsoCloseTheIsland() {
        val r = router()
        assertEquals(Route.ISLAND, r.down(select, true))
        assertEquals(Route.CLOSE_ISLAND, r.down(start, true))
        assertEquals(Route.ISLAND, r.up(start, false))
    }

    @Test
    fun slowMovementAddsUp() {
        val moves = RelativeMoveAccumulator()
        var x = 0
        repeat(100) { x += moves.add(0.3f, -0.3f).first }
        assertTrue("moved $x of 30", x in 29..30)
    }

    @Test
    fun firewallIsOnlyMentionedWhenItFits() {
        assertTrue("firewall" in StreamFailureText.forStart("RTSP handshake", 60, "TCP 48010", "PC").message)
        assertTrue("TCP 48010" in StreamFailureText.forStart("RTSP handshake", 60, "TCP 48010", "PC").message)
        assertFalse("firewall" in StreamFailureText.forStart("video", 1, "", "PC").message)
        assertFalse("firewall" in StreamFailureText.forStart("Steam", 403, "", "PC").message)
        val badReply = StreamFailureText.forStart("Steam", StreamFailureText.ERROR_BAD_REPLY, "TCP 47984", "PC").message
        assertFalse("firewall" in badReply || "Ports" in badReply)
        assertFalse("firewall" in StreamFailureText.forLostConnection(-1, "", "PC").message)
    }

    @Test
    fun dpiCommandNamesAreRecognised() {
        fun find(name: String, dpi: Int) = DisplayResolutionCalculator.findDpiServerCommandId(listOf(ServerCommandEntry("7", name)), dpi)
        listOf("SetDpi 150", "Set DPI 150%", "DPI 150", "150% DPI", "Set-DPI150", "set_dpi_150").forEach { assertEquals(it, 7, find(it, 150)) }
        assertNull(find("SetDpi 1500", 150))
        assertNull(find("SetDpi 100", 150))
        assertNull(find("Sleep", 150))
    }

    @Test
    fun meteredBitrateIsOnlyReducedOnRequest() {
        assertEquals(150, DesktopPreferences(bitrateMbps = 150).meteredBitrateMbps)
        assertEquals(37, DesktopPreferences(bitrateMbps = 150, reduceQualityOnMetered = true).meteredBitrateMbps)
        assertEquals(5, DesktopPreferences(bitrateMbps = 10, reduceQualityOnMetered = true).meteredBitrateMbps)
    }

    @Test
    fun savedWindowIsDroppedWhenTheDisplaySettingsChange() {
        val saved = DesktopPreferences(savedWindow = SavedWindow(1280, 720, 1300, 800))
        assertEquals(saved.savedWindow, saved.copy(bitrateMbps = 20).droppingStaleWindow(saved).savedWindow)
        val other = AspectRatioMode.entries.first { it != saved.aspectRatio }
        assertNull(saved.copy(aspectRatio = other).droppingStaleWindow(saved).savedWindow)
    }

    @Test
    fun lockedRatiosHoldAtTheMinimumSize() {
        AspectRatioMode.entries.mapNotNull { mode -> mode.ratio?.let { mode to it } }.forEach { (mode, ratio) ->
            for ((w, h) in listOf(200 to 900, 640 to 360, 700 to 300, 500 to 500, 1280 to 361)) {
                val out = DisplayResolutionCalculator.compute(
                    DisplayPreset.MATCH_WINDOW_SIZE, mode, DesktopScalingStrategy.INTEGER_SCALING, 1, InputMode.DESKTOP_ABSOLUTE, 1920, 1080, w, h
                )
                assertTrue("$mode at ${w}x$h gave ${out.label}", out.width >= 640 && out.height >= 360)
                assertEquals("$mode at ${w}x$h gave ${out.label}", ratio, out.width.toDouble() / out.height, 0.02)
            }
        }
    }
}
