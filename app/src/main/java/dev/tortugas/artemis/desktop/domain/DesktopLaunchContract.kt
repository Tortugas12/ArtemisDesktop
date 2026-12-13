package dev.tortugas.artemis.desktop.domain

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class LaunchModeHint { AUTO, DESKTOP, GAMING }

data class DesktopLaunchRequest(
    val hostIdentifier: String,
    val appIdentifier: String,
    val modeHint: LaunchModeHint = LaunchModeHint.AUTO,
    val windowMode: WindowMode? = null,
    val useVirtualDisplay: Boolean? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Int? = null,
    val returnPackage: String? = null
)

object DesktopLaunchContract {
    private const val WIDTH_MIN = 640
    private const val WIDTH_MAX = 7680
    private const val HEIGHT_MIN = 480
    private const val HEIGHT_MAX = 4320
    private const val FPS_MIN = 30
    private const val FPS_MAX = 240

    fun parseLaunchUri(
        uriString: String,
        expectedScheme: String = "artemisdesktop"
    ): DesktopResult<DesktopLaunchRequest> {
        val trimmed = uriString.trim()
        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) {
            return DesktopResult.Failure(DesktopError.UserActionable("Launch link is missing a URI scheme."))
        }
        val scheme = trimmed.substring(0, schemeIdx).lowercase()
        if (scheme != expectedScheme.lowercase()) {
            return DesktopResult.Failure(
                DesktopError.UserActionable("Unsupported launch scheme '$scheme'; expected '$expectedScheme'.")
            )
        }
        val withoutFragment = trimmed.substring(schemeIdx + 3).substringBefore('#')
        val qIdx = withoutFragment.indexOf('?')
        val authorityAndPath = (if (qIdx >= 0) withoutFragment.substring(0, qIdx) else withoutFragment).trimEnd('/')
        if (!authorityAndPath.equals("launch", ignoreCase = true)) {
            return DesktopResult.Failure(
                DesktopError.UserActionable("Unsupported launch route '$authorityAndPath'; expected 'launch'.")
            )
        }
        val queryRaw = if (qIdx >= 0) withoutFragment.substring(qIdx + 1) else ""
        val params = when (val parsedParams = parseQuery(queryRaw)) {
            is DesktopResult.Success -> parsedParams.value
            is DesktopResult.Failure -> return parsedParams
        }

        val host = params["host"]?.trim().orEmpty()
        if (host.isBlank()) {
            return DesktopResult.Failure(DesktopError.UserActionable("Launch link is missing required 'host' parameter."))
        }
        val app = params["app"]?.trim().orEmpty()
        if (app.isBlank()) {
            return DesktopResult.Failure(DesktopError.UserActionable("Launch link is missing required 'app' parameter."))
        }

        val modeHint = when (params["mode"]?.trim()?.lowercase()) {
            null, "", "auto" -> LaunchModeHint.AUTO
            "desktop" -> LaunchModeHint.DESKTOP
            "gaming" -> LaunchModeHint.GAMING
            else -> return DesktopResult.Failure(
                DesktopError.UserActionable("Invalid mode '${params["mode"]}'; expected auto, desktop, or gaming.")
            )
        }

        val windowMode = when (params["window"]?.trim()?.lowercase()) {
            null, "" -> null
            "windowed" -> WindowMode.WINDOWED
            "borderless" -> WindowMode.BORDERLESS_FULLSCREEN
            "fullscreen" -> WindowMode.EXCLUSIVE_FULLSCREEN
            else -> return DesktopResult.Failure(
                DesktopError.UserActionable("Invalid window '${params["window"]}'; expected fullscreen, borderless, or windowed.")
            )
        }

        val useVirtualDisplay = when (params["vd"]?.trim()?.lowercase()) {
            null, "" -> null
            "true" -> true
            "false" -> false
            else -> return DesktopResult.Failure(
                DesktopError.UserActionable("Invalid vd '${params["vd"]}'; expected true or false.")
            )
        }

        val width = parseBoundedInt(params["width"], "width", WIDTH_MIN, WIDTH_MAX)
            ?: if (params.containsKey("width") && !params["width"].isNullOrBlank()) {
                return DesktopResult.Failure(
                    DesktopError.UserActionable("Invalid width '${params["width"]}'; expected $WIDTH_MIN..$WIDTH_MAX.")
                )
            } else null

        val height = parseBoundedInt(params["height"], "height", HEIGHT_MIN, HEIGHT_MAX)
            ?: if (params.containsKey("height") && !params["height"].isNullOrBlank()) {
                return DesktopResult.Failure(
                    DesktopError.UserActionable("Invalid height '${params["height"]}'; expected $HEIGHT_MIN..$HEIGHT_MAX.")
                )
            } else null

        val fps = parseBoundedInt(params["fps"], "fps", FPS_MIN, FPS_MAX)
            ?: if (params.containsKey("fps") && !params["fps"].isNullOrBlank()) {
                return DesktopResult.Failure(
                    DesktopError.UserActionable("Invalid fps '${params["fps"]}'; expected $FPS_MIN..$FPS_MAX.")
                )
            } else null

        val returnPackage = params["returnPackage"]?.trim()?.takeIf { it.isNotEmpty() }

        return DesktopResult.Success(
            DesktopLaunchRequest(
                hostIdentifier = host,
                appIdentifier = app,
                modeHint = modeHint,
                windowMode = windowMode,
                useVirtualDisplay = useVirtualDisplay,
                width = width,
                height = height,
                fps = fps,
                returnPackage = returnPackage
            )
        )
    }

    fun buildLaunchUri(
        request: DesktopLaunchRequest,
        scheme: String = "artemisdesktop"
    ): String {
        val pairs = buildList {
            add("host=${encode(request.hostIdentifier)}")
            add("app=${encode(request.appIdentifier)}")
            if (request.modeHint != LaunchModeHint.AUTO) {
                add("mode=${request.modeHint.name.lowercase()}")
            }
            request.windowMode?.let { mode ->
                val token = when (mode) {
                    WindowMode.WINDOWED -> "windowed"
                    WindowMode.BORDERLESS_FULLSCREEN -> "borderless"
                    WindowMode.EXCLUSIVE_FULLSCREEN -> "fullscreen"
                }
                add("window=$token")
            }
            request.useVirtualDisplay?.let { add("vd=$it") }
            request.width?.let { add("width=$it") }
            request.height?.let { add("height=$it") }
            request.fps?.let { add("fps=$it") }
            request.returnPackage?.takeIf { it.isNotBlank() }?.let { add("returnPackage=${encode(it)}") }
        }
        return "$scheme://launch?${pairs.joinToString("&")}"
    }

    private fun parseBoundedInt(raw: String?, field: String, min: Int, max: Int): Int? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = trimmed.toIntOrNull() ?: return null
        return if (parsed in min..max) parsed else null
    }

    private fun parseQuery(query: String): DesktopResult<Map<String, String>> {
        if (query.isBlank()) return DesktopResult.Success(emptyMap())
        val result = linkedMapOf<String, String>()
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            val key = when (val decodedKey = decode(if (eq >= 0) part.substring(0, eq) else part)) {
                is DesktopResult.Success -> decodedKey.value
                is DesktopResult.Failure -> return decodedKey
            }
            val value = if (eq >= 0) {
                when (val decodedVal = decode(part.substring(eq + 1))) {
                    is DesktopResult.Success -> decodedVal.value
                    is DesktopResult.Failure -> return decodedVal
                }
            } else {
                ""
            }
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return DesktopResult.Success(result)
    }

    private fun decode(raw: String): DesktopResult<String> = try {
        DesktopResult.Success(URLDecoder.decode(raw.replace("+", "%2B"), StandardCharsets.UTF_8.name()))
    } catch (ex: IllegalArgumentException) {
        DesktopResult.Failure(DesktopError.UserActionable("Malformed percent-encoding in launch URI.", ex))
    }

    private fun encode(raw: String): String =
        URLEncoder.encode(raw, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
