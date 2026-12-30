package dev.tortugas.artemis.desktop.domain

data class HostAddress(val host: String, val port: Int)

/** Turns what people type or paste (IP, name, host:port, web address, [IPv6]:port) into an address and base port. */
object HostAddressParser {
    const val DEFAULT_PORT = 47989
    private const val WEB_UI_OFFSET = 1 // Vibepollo/Apollo serve their web page on base port + 1, over https
    private val HOST_NAME = Regex("[\\p{L}\\p{N}]([\\p{L}\\p{N}._-]*[\\p{L}\\p{N}])?\\.?")
    private val IPV6 = Regex("[0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*(%[\\w.-]+)?")

    fun parse(raw: String): DesktopResult<HostAddress> {
        var text = raw.trim()
        val scheme = text.substringBefore("://", "").lowercase()
        if (scheme.isNotEmpty()) {
            if (scheme != "http" && scheme != "https") return invalid()
            text = text.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        }
        val host: String
        val portText: String?
        when {
            text.startsWith("[") -> {
                val end = text.indexOf(']')
                if (end < 0) return invalid()
                host = text.substring(1, end)
                val rest = text.substring(end + 1)
                if (rest.isNotEmpty() && !rest.startsWith(":")) return invalid()
                portText = rest.removePrefix(":").takeIf { rest.isNotEmpty() }
                if (!IPV6.matches(host)) return invalid()
            }
            text.count { it == ':' } > 1 -> {
                host = text
                portText = null
                if (!IPV6.matches(host)) return invalid()
            }
            else -> {
                host = text.substringBefore(':')
                portText = if (':' in text) text.substringAfter(':') else null
                if (!HOST_NAME.matches(host)) return invalid()
            }
        }
        if (portText == null) return DesktopResult.Success(HostAddress(host, DEFAULT_PORT))
        val port = portText.toIntOrNull()?.takeIf { it in 2..65535 }
            ?: return DesktopResult.Failure(DesktopError.UserActionable("Port '$portText' is not valid. Use a number up to 65535, or leave it out."))
        return DesktopResult.Success(HostAddress(host, if (scheme == "https") port - WEB_UI_OFFSET else port))
    }

    private fun invalid() = DesktopResult.Failure(
        DesktopError.UserActionable("Enter a valid hostname or IP address, for example 192.168.1.50 or 192.168.1.50:47989.")
    )
}
