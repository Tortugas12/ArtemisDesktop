package dev.tortugas.artemis.desktop.bridge

import android.app.AlertDialog
import com.limelight.Game
import com.limelight.LimeLog
import com.limelight.nvstream.jni.MoonBridge
import dev.tortugas.artemis.desktop.domain.StreamFailure
import dev.tortugas.artemis.desktop.domain.StreamFailureText

/** Shows why a stream failed, with a way to reconnect. Contacts nobody but the PC. */
internal class SessionFailurePresenter(private val game: Game, private val hostName: () -> String, private val reconnect: () -> Unit) {
    private var dialog: AlertDialog? = null

    fun startFailed(stage: String, portFlags: Int, errorCode: Int) =
        show(StreamFailureText.forStart(stage, errorCode, ports(portFlags), hostName()))

    fun connectionLost(errorCode: Int) =
        show(StreamFailureText.forLostConnection(errorCode, ports(MoonBridge.getPortFlagsFromTerminationErrorCode(errorCode)), hostName()))

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }

    private fun ports(flags: Int) = if (flags == 0) "" else MoonBridge.stringifyPortFlags(flags, "\n")

    private fun show(failure: StreamFailure) {
        if (game.isFinishing || game.isDestroyed) return
        LimeLog.warning("Stream failure shown: ${failure.message.lineSequence().first()}")
        dismiss()
        dialog = AlertDialog.Builder(game, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(failure.title)
            .setMessage(failure.message)
            .setPositiveButton("Reconnect") { _, _ -> reconnect() }
            .setNegativeButton("Close") { _, _ -> game.finish() }
            .setCancelable(false)
            .showReadable()
    }
}
