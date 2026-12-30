package dev.tortugas.artemis.desktop.bridge

import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvHTTP
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostSummary
import java.io.StringReader

data class DesktopLibraryState(
    val hosts: List<HostSummary> = emptyList(),
    val selectedHostUuid: String? = null,
    val appsByHost: Map<String, List<AppEntry>> = emptyMap(),
    val loadingAppsFor: Set<String> = emptySet(),
    val isScanning: Boolean = false,
    val isQuittingSession: Boolean = false,
    val error: DesktopError? = null,
    val lastSessionHostUuid: String? = null,
    val lastSessionAppId: Int? = null
) {
    internal fun withHosts(details: Collection<ComputerDetails>, remembered: String?): DesktopLibraryState {
        val summaries = details.map(HostOperationsHelper::toHostSummary)
        return copy(
            hosts = summaries,
            selectedHostUuid = summaries.firstOrNull { it.uuid == remembered }?.uuid ?: selectedHostUuid ?: summaries.firstOrNull()?.uuid
        )
    }

    /** Uses the app list that came with a status update, when there is one. */
    internal fun withAppsFrom(details: ComputerDetails): DesktopLibraryState {
        val raw = details.rawAppList
        if (raw.isNullOrBlank()) return this
        return try {
            val apps = NvHTTP.getAppListByReader(StringReader(raw)).map { HostOperationsHelper.toAppEntry(it, details) }
            copy(appsByHost = appsByHost + (details.uuid to apps))
        } catch (ex: Exception) {
            copy(error = DesktopError.Retryable("The PC sent an app list that could not be read.", ex))
        }
    }

    internal fun withFetchedApps(hostUuid: String, result: DesktopResult<List<AppEntry>>): DesktopLibraryState = when (result) {
        is DesktopResult.Success -> copy(appsByHost = appsByHost + (hostUuid to result.value), error = null)
        is DesktopResult.Failure -> copy(error = result.error)
    }

    internal fun withoutHost(uuid: String, remaining: Collection<ComputerDetails>): DesktopLibraryState {
        val summaries = remaining.map(HostOperationsHelper::toHostSummary)
        return copy(
            hosts = summaries,
            selectedHostUuid = selectedHostUuid.takeIf { it != uuid } ?: summaries.firstOrNull()?.uuid,
            appsByHost = appsByHost - uuid,
            loadingAppsFor = loadingAppsFor - uuid,
            error = null
        )
    }

    internal fun withSessionQuit(hostUuid: String, details: Collection<ComputerDetails>): DesktopLibraryState = copy(
        hosts = details.map(HostOperationsHelper::toHostSummary),
        appsByHost = appsByHost.mapValues { (host, apps) -> if (host == hostUuid) apps.map { it.copy(isRunning = false) } else apps },
        isQuittingSession = false,
        error = null
    )
}
