package dev.tortugas.artemis.desktop

import dev.tortugas.artemis.desktop.domain.HeldKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeldKeysTest {
    private val keys = HeldKeys<String>()

    @Test
    fun aKeyIsReleasedOnce() {
        keys.onDown(29, "A")
        assertEquals("A", keys.onUp(29))
        assertNull(keys.onUp(29))
    }

    @Test
    fun aKeyThatWasNeverSentIsNotReleased() = assertNull(keys.onUp(29))

    @Test
    fun repeatedDownsStillReleaseOnce() {
        repeat(3) { keys.onDown(29, "A") }
        assertEquals(listOf("A"), keys.releaseAll())
    }

    @Test
    fun openingTheMenuReleasesEverythingAndForgetsIt() {
        keys.onDown(51, "W"); keys.onDown(59, "Shift")
        assertEquals(listOf("W", "Shift"), keys.releaseAll())
        assertEquals(emptyList<String>(), keys.releaseAll())
        assertNull(keys.onUp(51))
    }
}
