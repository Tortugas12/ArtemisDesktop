package dev.tortugas.artemis.desktop.bridge

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.PersistableBundle
import com.limelight.nvstream.http.NvHTTP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

class ApolloClipboardBridge(
    private val clipboardManager: ClipboardManager?,
    private val scope: CoroutineScope
) {
    private val syncInFlight = AtomicBoolean(false)

    /** Call when a session starts. A reconnect keeps what was already sent, so the same text isn't sent again. */
    fun onSessionStarted(isReconnect: Boolean) {
        if (!isReconnect) lastSyncedSha256 = null
    }

    fun onWindowFocusGained(
        httpConn: NvHTTP?,
        enabled: Boolean,
        onStatus: (String) -> Unit
    ) {
        if (!enabled || httpConn == null || clipboardManager == null) return
        val localText = readLocalText() ?: return
        val hash = sha256(localText)
        if (hash == lastSyncedSha256) return
        pushToHost(httpConn, localText, hash, onStatus)
    }

    fun onWindowFocusLost(
        httpConn: NvHTTP?,
        enabled: Boolean,
        onStatus: (String) -> Unit
    ) {
        if (!enabled || httpConn == null || clipboardManager == null) return
        pullFromHost(httpConn, onStatus)
    }

    fun pullFromHost(
        httpConn: NvHTTP?,
        onStatus: (String) -> Unit
    ) {
        if (httpConn == null || clipboardManager == null) return
        if (!syncInFlight.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val remoteText = httpConn.clipboard
                if (!remoteText.isNullOrEmpty()) {
                    val hash = sha256(remoteText)
                    if (hash != lastSyncedSha256) {
                        lastSyncedSha256 = hash
                        withContext(Dispatchers.Main) {
                            writeLocalText(remoteText)
                            onStatus("Synced clipboard from host")
                        }
                    }
                }
            } catch (ex: Exception) {
                withContext(Dispatchers.Main) {
                    onStatus("Clipboard pull failed: ${describeHostFailure(ex)}")
                }
            } finally {
                syncInFlight.set(false)
            }
        }
    }

    fun pushToHost(
        httpConn: NvHTTP?,
        explicitText: String? = null,
        explicitHash: String? = null,
        onStatus: (String) -> Unit
    ) {
        if (httpConn == null) return
        val text = explicitText ?: readLocalText() ?: return
        val hash = explicitHash ?: sha256(text)
        if (!syncInFlight.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val ok = httpConn.sendClipboard(text)
                if (ok) {
                    lastSyncedSha256 = hash
                    withContext(Dispatchers.Main) {
                        onStatus("Clipboard sent to host")
                    }
                }
            } catch (ex: Exception) {
                withContext(Dispatchers.Main) {
                    onStatus("Clipboard push failed: ${describeHostFailure(ex)}")
                }
            } finally {
                syncInFlight.set(false)
            }
        }
    }

    private fun readLocalText(): String? {
        val manager = clipboardManager ?: return null
        if (!manager.hasPrimaryClip()) return null
        val desc = manager.primaryClipDescription
        if (desc?.extras?.getBoolean(REMOTE_MARKER) == true) {
            return null
        }
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0).text?.toString()?.takeIf { it.isNotEmpty() }
    }

    private fun writeLocalText(text: String) {
        val manager = clipboardManager ?: return
        val clip = ClipData.newPlainText(CLIP_LABEL, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(REMOTE_MARKER, true)
        }
        manager.setPrimaryClip(clip)
    }

    companion object {
        private const val CLIP_LABEL = "ArtemisDesktopClipboard"
        private const val REMOTE_MARKER = "dev.tortugas.artemis.desktop.REMOTE_CLIP"

        // Shared by the session objects of one stream: a reconnect builds new ones
        @Volatile
        private var lastSyncedSha256: String? = null

        fun sha256(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
