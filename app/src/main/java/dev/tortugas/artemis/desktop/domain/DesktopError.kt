package dev.tortugas.artemis.desktop.domain

sealed interface DesktopError {
    val userMessage: String
    val cause: Throwable?

    data class Retryable(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : DesktopError

    data class UserActionable(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : DesktopError

    data class Fatal(
        override val userMessage: String,
        override val cause: Throwable? = null
    ) : DesktopError
}

sealed interface DesktopResult<out T> {
    data class Success<T>(val value: T) : DesktopResult<T>
    data class Failure(val error: DesktopError) : DesktopResult<Nothing>
}

fun DesktopError.toUserMessage(): String = userMessage

fun classifyHostHttpError(statusCode: Int, detail: String? = null): DesktopError {
    return when (statusCode) {
        401, 403 -> DesktopError.UserActionable(
            "Host denied permission (HTTP $statusCode). Open Vibepollo/Apollo -> Clients and enable Launch Apps, Mouse, Keyboard, and Controller permissions."
        )
        404 -> DesktopError.UserActionable(
            "Requested app or endpoint was not found on the host."
        )
        in 500..599 -> DesktopError.Retryable(
            detail?.takeIf { it.isNotBlank() } ?: "Host returned a temporary server error (HTTP $statusCode). Retry shortly."
        )
        else -> DesktopError.Retryable(
            detail?.takeIf { it.isNotBlank() } ?: "Host request failed (HTTP $statusCode)."
        )
    }
}
