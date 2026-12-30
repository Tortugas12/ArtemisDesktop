package dev.tortugas.artemis.desktop

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.limelight.computers.ComputerManagerListener
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.PairingManager
import dev.tortugas.artemis.desktop.bridge.ComputerServiceBridge
import dev.tortugas.artemis.desktop.bridge.HostOperationsHelper
import dev.tortugas.artemis.desktop.bridge.describeHostFailure
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileNotFoundException
import java.security.cert.X509Certificate

@OptIn(ExperimentalCoroutinesApi::class)
@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class HostBridgeTest {
    private val binder = Mockito.mock(ComputerManagerService.ComputerManagerBinder::class.java)
    private val fetched = mutableListOf<String>()
    private val chosen = mutableListOf<String>()
    private lateinit var poll: ComputerManagerListener

    private fun pc(id: String, online: Boolean = true) = ComputerDetails().apply {
        uuid = id; name = "PC $id"
        state = if (online) ComputerDetails.State.ONLINE else ComputerDetails.State.OFFLINE
        pairState = if (online) PairingManager.PairState.PAIRED else null
        activeAddress = ComputerDetails.AddressTuple("192.168.1.50", 47989)
    }

    private fun TestScope.startedBridge(last: String? = null): ComputerServiceBridge {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Mockito.doAnswer { poll = it.getArgument(0); null }.`when`(binder).startPolling(any(ComputerManagerListener::class.java))
        val context: Context = ApplicationProvider.getApplicationContext()
        return ComputerServiceBridge(
            context, this, dispatcher, dispatcher, prewarmCrypto = {},
            fetchAppsOp = { _, _, d -> fetched += d.uuid; DesktopResult.Success(listOf(AppEntry(1, "Desktop", d.uuid))) },
            lastHostUuid = { last }, onHostChosen = { chosen += it }
        ).also { it.bindAndStart(); it.onServiceBinderConnected(binder); advanceUntilIdle() }
    }

    @Test
    fun `apps load by themselves once the PC answers, and only once`() = runTest {
        val bridge = startedBridge()
        poll.notifyComputerUpdated(pc("a", online = false)); advanceUntilIdle()
        assertTrue(fetched.isEmpty())
        repeat(3) { poll.notifyComputerUpdated(pc("a")); advanceUntilIdle() }
        assertEquals(listOf("a"), fetched)
        assertEquals("Desktop", bridge.state.value.appsByHost["a"]?.single()?.name)
        assertTrue(bridge.state.value.loadingAppsFor.isEmpty())
        bridge.stopAndUnbind()
    }

    @Test
    fun `the last used PC is selected even when another answers first, until the user picks`() = runTest {
        val bridge = startedBridge(last = "b")
        poll.notifyComputerUpdated(pc("a")); advanceUntilIdle()
        assertEquals("a", bridge.state.value.selectedHostUuid)
        poll.notifyComputerUpdated(pc("b")); advanceUntilIdle()
        assertEquals("b", bridge.state.value.selectedHostUuid)
        bridge.selectHost("a")
        poll.notifyComputerUpdated(pc("b")); advanceUntilIdle()
        assertEquals("a", bridge.state.value.selectedHostUuid)
        assertEquals(listOf("a"), chosen)
        bridge.stopAndUnbind()
    }

    @Test
    fun `a removed PC stays gone when a late status update arrives`() = runTest {
        val bridge = startedBridge()
        val a = pc("a")
        poll.notifyComputerUpdated(a); poll.notifyComputerUpdated(pc("b")); advanceUntilIdle()
        bridge.removeHost("a"); advanceUntilIdle()
        Mockito.verify(binder).removeComputer(a)
        poll.notifyComputerUpdated(a); advanceUntilIdle()
        assertEquals(listOf("b"), bridge.state.value.hosts.map { it.uuid })
        assertEquals("b", bridge.state.value.selectedHostUuid)
        assertFalse("a" in bridge.state.value.appsByHost)
        // Found again on the network: the service knows it, so it is shown
        Mockito.`when`(binder.getComputer("a")).thenReturn(a)
        poll.notifyComputerUpdated(a); advanceUntilIdle()
        assertEquals(setOf("a", "b"), bridge.state.value.hosts.map { it.uuid }.toSet())
        bridge.stopAndUnbind()
    }

    @Test
    fun `a paired PC that is off still counts as paired`() {
        val off = pc("a", online = false)
        assertFalse(HostOperationsHelper.toHostSummary(off).pairState)
        off.serverCert = Mockito.mock(X509Certificate::class.java)
        assertTrue(HostOperationsHelper.toHostSummary(off).pairState)
        off.state = ComputerDetails.State.ONLINE; off.pairState = PairingManager.PairState.NOT_PAIRED
        assertFalse(HostOperationsHelper.toHostSummary(off).pairState)
    }

    @Test
    fun `failures never show the request address`() {
        val text = describeHostFailure(FileNotFoundException("https://192.168.1.50:47984/applist?uniqueid=0123456789ABCDEF"))
        assertFalse(text.contains("192.168") || text.contains("uniqueid"))
    }

    @Test
    fun `a known PC is found by id, name or address`() {
        val d = pc("a")
        for (id in listOf("A", "pc a", "192.168.1.50", "192.168.1.50:47989")) assertEquals(id, d, ComputerDetails.find(listOf(d), id))
        assertNull(ComputerDetails.find(listOf(d), "192.168.1.5"))
    }

    @Test
    fun `an address never opens a different PC than the one using it`() {
        fun at(id: String, port: Int, isOnline: Boolean) = ComputerDetails().apply {
            uuid = id; name = id
            manualAddress = ComputerDetails.AddressTuple("192.168.1.50", port)
            state = if (isOnline) ComputerDetails.State.ONLINE else ComputerDetails.State.OFFLINE
            activeAddress = if (isOnline) manualAddress else null
        }
        val second = at("second", 48989, true); val main = at("main", 47989, true); val stale = at("stale", 47989, false)
        assertEquals(main, ComputerDetails.find(listOf(second, main), "192.168.1.50"))
        assertEquals(second, ComputerDetails.find(listOf(main, second), "192.168.1.50:48989"))
        assertNull(ComputerDetails.find(listOf(second), "192.168.1.50"))
        assertEquals(main, ComputerDetails.find(listOf(stale, main), "192.168.1.50"))
        assertNull(ComputerDetails.find(listOf(stale, at("stale2", 47989, false)), "192.168.1.50"))
    }
}
