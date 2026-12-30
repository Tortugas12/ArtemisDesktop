package dev.tortugas.artemis.desktop

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.limelight.nvstream.http.NvHTTP
import dev.tortugas.artemis.desktop.bridge.ApolloClipboardBridge
import dev.tortugas.artemis.desktop.bridge.DesktopPrefsRepository
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.timeout
import org.mockito.Mockito.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ClipboardAndPrefsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private fun settle() {
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun copiedTextIsSentOnceEvenAfterAReconnect() {
        val host = mock(NvHTTP::class.java)
        `when`(host.sendClipboard("hello")).thenReturn(true)
        clipboard.setPrimaryClip(ClipData.newPlainText("t", "hello"))
        val scope = CoroutineScope(Dispatchers.Main)
        val first = ApolloClipboardBridge(clipboard, scope)
        first.onSessionStarted(isReconnect = false)
        repeat(3) { first.onWindowFocusGained(host, true) {}; settle() }
        val afterResize = ApolloClipboardBridge(clipboard, scope)
        afterResize.onSessionStarted(isReconnect = true)
        afterResize.onWindowFocusGained(host, true) {}
        settle()
        verify(host, timeout(1000).times(1)).sendClipboard("hello")
    }

    @Test
    fun hostTextIsNotSentBack() {
        val host = mock(NvHTTP::class.java)
        `when`(host.clipboard).thenReturn("from the PC")
        val bridge = ApolloClipboardBridge(clipboard, CoroutineScope(Dispatchers.Main))
        bridge.onSessionStarted(isReconnect = false)
        bridge.onWindowFocusLost(host, true) {}
        settle()
        assertEquals("from the PC", clipboard.primaryClip?.getItemAt(0)?.text)
        bridge.onWindowFocusGained(host, true) {}
        settle()
        verify(host, never()).sendClipboard("from the PC")
    }

    @Test
    fun oldSettingsStillLoadAfterTheKeysOptionWasRemoved() {
        val json = Json { ignoreUnknownKeys = true }
        val old = """{"captureSystemKeysInGaming":false,"bitrateMbps":42}"""
        assertEquals(42, json.decodeFromString(DesktopPreferences.serializer(), old).bitrateMbps)
    }

    @Test
    fun theOlderClipboardSyncStaysOff() {
        val repo = DesktopPrefsRepository.getInstance(context)
        repo.update { it.copy(clipboardSyncEnabled = true) }
        @Suppress("DEPRECATION")
        val legacy = android.preference.PreferenceManager.getDefaultSharedPreferences(context)
        assertFalse(legacy.getBoolean("checkbox_smart_clipboard_sync", true))
    }
}
