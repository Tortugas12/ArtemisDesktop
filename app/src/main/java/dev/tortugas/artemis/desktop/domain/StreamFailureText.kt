package dev.tortugas.artemis.desktop.domain

data class StreamFailure(val title: String, val message: String)

/** Says in plain words why a stream did not start or stopped, and what to try. */
object StreamFailureText {
    const val ERROR_TIMEOUT = -408
    const val ERROR_BAD_REPLY = -409
    private const val NO_VIDEO_TRAFFIC = -100
    private const val NO_VIDEO_FRAME = -101
    private const val EARLY_END = -102
    private const val PROTECTED_CONTENT = -103
    private const val FRAME_CONVERSION = -104
    private const val START_TITLE = "Could not start the stream"
    private const val LOST_TITLE = "Connection lost"
    private const val FIREWALL = "A firewall on the PC or the router may be blocking the stream."

    /** [ports] is a readable list of the ports in question, or blank when no port is involved. */
    fun forStart(stage: String, errorCode: Int, ports: String, host: String): StreamFailure {
        val message = when {
            errorCode == ERROR_TIMEOUT ->
                "$host did not answer in time. Check that the PC is on, awake and on the same network. $FIREWALL"
            errorCode == ERROR_BAD_REPLY ->
                "$host sent a reply that could not be read. Restart Vibepollo/Apollo on the PC, then try again."
            errorCode == 401 || errorCode == 403 ->
                "$host refused to start the app. In Vibepollo/Apollo, open Clients and turn on Launch Apps for this device."
            errorCode in 400..599 -> "$host could not start the app (error $errorCode). Check Vibepollo/Apollo on the PC, then try again."
            ports.isNotBlank() -> "$host answered, but the stream did not start ($stage). $FIREWALL"
            else -> "The stream stopped while starting ($stage, error $errorCode)."
        }
        return StreamFailure(START_TITLE, withPorts(message, if (errorCode == ERROR_BAD_REPLY) "" else ports))
    }

    fun forLostConnection(errorCode: Int, ports: String, host: String): StreamFailure = when (errorCode) {
        NO_VIDEO_TRAFFIC -> StreamFailure(START_TITLE, withPorts("No video arrived from $host. $FIREWALL", ports))
        NO_VIDEO_FRAME -> StreamFailure(START_TITLE, "Video from $host kept breaking up. Lower the bitrate in Settings, or use a stronger connection.")
        EARLY_END, PROTECTED_CONTENT -> StreamFailure(
            LOST_TITLE, "$host stopped the stream. This can happen when the PC can't capture its screen, for example during protected video or after a display driver problem."
        )
        FRAME_CONVERSION -> StreamFailure(LOST_TITLE, "$host could not convert the video. Try turning off HDR in Settings or on the PC.")
        else -> StreamFailure(LOST_TITLE, "The connection to $host was lost. Check the network on both devices. The app on the PC is still running, so you can reconnect.\n\n(Code $errorCode)")
    }

    private fun withPorts(message: String, ports: String) = if (ports.isBlank()) message else "$message\n\nPorts to allow:\n${ports.trim()}"
}
