package dev.tortugas.artemis.desktop

import dev.tortugas.artemis.desktop.bridge.PendingLaunch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PendingLaunchTest {
    private var awaiting = true
    private var launches = 0

    @Test
    fun aKnownPcLaunchesStraightAway() = runTest {
        awaiting = false
        PendingLaunch(this) { awaiting }.launchWhenKnown("a") { launches++ }
        assertEquals(1, launches)
    }

    @Test
    fun aLaunchWaitsForTheAnswerAndHappensOnce() = runTest {
        val pending = PendingLaunch(this) { awaiting }
        repeat(3) { pending.launchWhenKnown("a") { launches++ } }
        advanceTimeBy(5_000)
        assertEquals(0, launches)
        assertTrue(pending.waiting.value)
        awaiting = false
        advanceUntilIdle()
        assertEquals(1, launches)
        assertFalse(pending.waiting.value)
    }

    @Test
    fun aPcThatNeverAnswersStillEndsInAnAttemptThatReportsTheProblem() = runTest {
        PendingLaunch(this) { awaiting }.launchWhenKnown("a") { launches++ }
        advanceUntilIdle()
        assertEquals(1, launches)
    }

    @Test
    fun leavingTheLibraryDropsTheLaunch() = runTest {
        val pending = PendingLaunch(this) { awaiting }
        pending.launchWhenKnown("a") { launches++ }
        advanceTimeBy(1_000)
        pending.cancel(); awaiting = false
        advanceUntilIdle()
        assertEquals(0, launches)
        assertFalse(pending.waiting.value)
    }
}
