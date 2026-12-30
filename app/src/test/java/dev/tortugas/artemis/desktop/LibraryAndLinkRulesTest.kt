package dev.tortugas.artemis.desktop

import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopLaunchContract
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopPreferencesCodec
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.DevicePillStyle
import dev.tortugas.artemis.desktop.domain.HostAddress
import dev.tortugas.artemis.desktop.domain.HostAddressParser
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.LaunchLinkPolicy
import dev.tortugas.artemis.desktop.domain.LibraryLayoutPolicy
import dev.tortugas.artemis.desktop.domain.WindowMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryAndLinkRulesTest {
    private fun address(raw: String) = (HostAddressParser.parse(raw) as? DesktopResult.Success)?.value

    @Test
    fun `addresses are accepted the way people type and paste them`() {
        val cases = mapOf(
            "192.168.1.50" to HostAddress("192.168.1.50", 47989),
            "  gaming-pc.local  " to HostAddress("gaming-pc.local", 47989),
            "192.168.1.50:48989" to HostAddress("192.168.1.50", 48989),
            "http://192.168.1.50" to HostAddress("192.168.1.50", 47989),
            "http://192.168.1.50:48989/serverinfo?x=1" to HostAddress("192.168.1.50", 48989),
            "https://192.168.1.50:47990/welcome" to HostAddress("192.168.1.50", 47989),
            "[fd00::5]:48989" to HostAddress("fd00::5", 48989),
            "[fd00::5]" to HostAddress("fd00::5", 47989),
            "fd7a:115c:a1e0::1" to HostAddress("fd7a:115c:a1e0::1", 47989)
        )
        cases.forEach { (raw, expected) -> assertEquals(raw, expected, address(raw)) }
    }

    @Test
    fun `bad addresses are refused with a message`() {
        for (raw in listOf("", "@@@", "ftp://pc", "pc:abc", "pc:70000", "pc:", "[fd00::5", "[pc]", "a b", "http://")) {
            assertNull(raw, address(raw))
        }
    }

    @Test
    fun `library panels always leave usable room for the grid`() {
        for (width in 480..2600 step 10) for (pad in listOf(true, false)) for (rail in listOf(true, false)) {
            val layout = LibraryLayoutPolicy.compute(width, rail, pad)
            assertTrue("$width: content ${layout.contentWidthDp}", layout.contentWidthDp >= 350)
            assertTrue("$width: cards too narrow", (layout.contentWidthDp - 18 * (layout.gridColumns - 1)) / layout.gridColumns >= 180)
        }
        assertFalse(LibraryLayoutPolicy.compute(1000, railWanted = true, gamepadActive = false).railExpanded)
        assertTrue(LibraryLayoutPolicy.compute(1100, railWanted = true, gamepadActive = false).railExpanded)
        assertEquals(DevicePillStyle.FULL, LibraryLayoutPolicy.compute(1920, railWanted = true, gamepadActive = false).devicePills)
        assertEquals(DevicePillStyle.HIDDEN, LibraryLayoutPolicy.compute(500, railWanted = true, gamepadActive = false).devicePills)
    }

    @Test
    fun `links from browsers and unknown apps are asked about, known apps are not`() {
        fun asks(sender: String?, browsable: Boolean = false, claim: String? = null) =
            LaunchLinkPolicy.needsConfirmation(sender, "own.app", setOf("com.launcher"), browsable, claim)
        assertTrue(asks(null))
        assertTrue(asks("com.android.chrome"))
        assertTrue(asks("com.chat.app"))
        assertTrue(asks("com.launcher", browsable = true))
        assertTrue(asks("com.android.shell", claim = "https://evil.example"))
        for (known in listOf("own.app", "com.launcher", "dev.tortugas.odindeck", "com.android.shell")) assertFalse(known, asks(known))
    }

    @Test
    fun `link apps match by id then title and never fall back to something else`() {
        val apps = listOf(AppEntry(1, "Virtual Desktop", "h"), AppEntry(2, "1", "h"), AppEntry(7, "Ünïcode & Friends", "h"))
        assertEquals(1, LaunchLinkPolicy.findApp(apps, "virtual desktop")?.appId)
        assertEquals(1, LaunchLinkPolicy.findApp(apps, "1")?.appId)
        assertEquals(7, LaunchLinkPolicy.findApp(apps, "ÜNÏCODE & friends")?.appId)
        assertNull(LaunchLinkPolicy.findApp(apps, "Nope"))
        assertNull(LaunchLinkPolicy.findApp(apps, "424242"))
    }

    @Test
    fun `a link with only one of width and height is refused`() {
        for (q in listOf("width=1280", "height=720")) {
            val res = DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=a&app=1&$q")
            assertTrue((res as DesktopResult.Failure).error.userMessage.contains("both"))
        }
        assertTrue(DesktopLaunchContract.parseLaunchUri("artemisdesktop://launch?host=a&app=1&width=1280&height=720") is DesktopResult.Success)
    }

    @Test
    fun `apps with the same id get different list keys`() {
        val keys = AppEntry.listKeys(listOf(AppEntry(9, "First", "h"), AppEntry(9, "Second", "h"), AppEntry(1, "Third", "h")))
        assertEquals(listOf("h:9", "h:9#2", "h:1"), keys)
    }

    @Test
    fun `removing a pc forgets its saved choices only`() {
        val prefs = DesktopPreferences(lastHostUuid = "h1")
            .withAppDefaults(AppEntry(1, "A", "h1"), InputMode.GAMING_CAPTURED, WindowMode.WINDOWED, false)
            .withAppDefaults(AppEntry(1, "A", "h10"), InputMode.GAMING_CAPTURED, WindowMode.WINDOWED, false)
        val after = prefs.withoutHost("h1")
        assertNull(after.lastHostUuid)
        assertEquals(setOf("h10:1"), after.appModeOverrides.keys + after.appWindowOverrides.keys + after.appVdOverrides.keys)
        assertEquals(after, (DesktopPreferencesCodec.decode(DesktopPreferencesCodec.encode(after)) as DesktopResult.Success).value)
    }
}
