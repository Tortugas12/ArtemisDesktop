package dev.tortugas.artemis.desktop

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import dev.tortugas.artemis.desktop.bridge.ApolloClipboardBridge
import dev.tortugas.artemis.desktop.bridge.DesktopPrefsRepository
import dev.tortugas.artemis.desktop.domain.AudioChannelConfig
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.VideoCodecPref
import dev.tortugas.artemis.desktop.domain.WindowMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [33])
@RunWith(RobolectricTestRunner::class)
class DesktopBridgeTests {

    @Test
    fun `clipboard sha256 produces deterministic distinct digests`() {
        val h1 = ApolloClipboardBridge.sha256("hello desktop")
        val h2 = ApolloClipboardBridge.sha256("hello desktop")
        val h3 = ApolloClipboardBridge.sha256("hello desktop!")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun `syncToLegacyPrefs writes Snapdragon X Elite defaults and disables mobile OSC`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = DesktopPreferences(
            windowMode = WindowMode.WINDOWED,
            displayPreset = DisplayPreset.QHD_1440P,
            preferredRefreshRate = 120,
            videoCodec = VideoCodecPref.AV1,
            qualcommUllDecoder = true,
            hdr10BitEnabled = true,
            bitrateMbps = 220,
            audioConfig = AudioChannelConfig.SURROUND_51,
            clipboardSyncEnabled = true
        )

        DesktopPrefsRepository.syncToLegacyPrefs(context, prefs)
        val legacy = PreferenceManager.getDefaultSharedPreferences(context)

        assertEquals("2560x1440", legacy.getString("list_resolution", null))
        assertEquals("120", legacy.getString("list_fps", null))
        assertEquals(220_000, legacy.getInt("seekbar_bitrate_kbps", 0))
        assertEquals("forceav1", legacy.getString("video_format", null))
        assertEquals("51", legacy.getString("list_audio_config", null))
        assertTrue(legacy.getBoolean("checkbox_ultra_low_latency", false))
        assertTrue(legacy.getBoolean("checkbox_enable_hdr", false))
        assertTrue(legacy.getBoolean("checkbox_unlock_fps", false))
        assertTrue(legacy.getBoolean("checkbox_mouse_nav_buttons", false))
        assertFalse(legacy.getBoolean("checkbox_full_screen", true))
        assertFalse(legacy.getBoolean("checkbox_show_onscreen_controls", true))
        assertFalse(legacy.getBoolean("checkbox_enable_floating_button", true))
    }
}
