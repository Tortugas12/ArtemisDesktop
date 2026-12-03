package dev.tortugas.artemis.desktop.bridge

import android.content.Context
import com.limelight.binding.PlatformBinding
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.HostHttpResponseException
import com.limelight.nvstream.http.NvHTTP
import com.limelight.nvstream.http.PairingManager
import com.limelight.nvstream.wol.WakeOnLanSender
import com.limelight.utils.ServerHelper
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
import dev.tortugas.artemis.desktop.domain.classifyHostHttpError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object HostOperationsHelper {
    suspend fun addManualHost(binder: ComputerManagerService.ComputerManagerBinder, address: String): DesktopResult<ComputerDetails> =
        withContext(Dispatchers.IO) {
            val clean = address.trim()
            if (clean.isEmpty()) return@withContext DesktopResult.Failure(DesktopError.UserActionable("Enter a valid hostname or IP address."))
            try {
                val details = ComputerDetails().apply { manualAddress = ComputerDetails.AddressTuple(clean, NvHTTP.DEFAULT_HTTP_PORT) }
                if (binder.addComputerBlocking(details)) DesktopResult.Success(details)
                else DesktopResult.Failure(DesktopError.Retryable("Could not reach host at $clean."))
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Failed adding host: ${ex.message ?: "unknown error"}", ex))
            }
        }

    suspend fun fetchApps(context: Context, binder: ComputerManagerService.ComputerManagerBinder, details: ComputerDetails): DesktopResult<List<AppEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val http = NvHTTP(ServerHelper.getCurrentAddressFromComputer(details), details.httpsPort, binder.uniqueId, details.serverCert, PlatformBinding.getCryptoProvider(context))
                DesktopResult.Success(http.appList.map { nv -> AppEntry(nv.appId, nv.appName, details.uuid, details.runningGameId == nv.appId, nv.isHdrSupported) })
            } catch (httpEx: HostHttpResponseException) {
                DesktopResult.Failure(classifyHostHttpError(httpEx.errorCode, httpEx.message))
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Unable to load apps from ${details.name}: ${ex.message}", ex))
            }
        }

    suspend fun pairHost(context: Context, binder: ComputerManagerService.ComputerManagerBinder, details: ComputerDetails, pin: String, passphrase: String?): DesktopResult<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val http = NvHTTP(ServerHelper.getCurrentAddressFromComputer(details), details.httpsPort, binder.uniqueId, details.serverCert, PlatformBinding.getCryptoProvider(context))
                val pm = http.pairingManager
                when (pm.pair(http.getServerInfo(true), pin, passphrase)) {
                    PairingManager.PairState.PAIRED -> {
                        binder.getComputer(details.uuid)?.serverCert = pm.pairedCert
                        binder.invalidateStateForComputer(details.uuid)
                        DesktopResult.Success(Unit)
                    }
                    PairingManager.PairState.PIN_WRONG -> DesktopResult.Failure(DesktopError.UserActionable("Incorrect PIN or OTP."))
                    PairingManager.PairState.ALREADY_IN_PROGRESS -> DesktopResult.Failure(DesktopError.Retryable("Pairing is already in progress on the host."))
                    else -> DesktopResult.Failure(DesktopError.Retryable("Pairing failed. Check PIN/OTP and host status."))
                }
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Pairing error: ${ex.message}", ex))
            }
        }

    suspend fun wakeHost(details: ComputerDetails): DesktopResult<Unit> = withContext(Dispatchers.IO) {
        try {
            WakeOnLanSender.sendWolPacket(details)
            DesktopResult.Success(Unit)
        } catch (ex: Exception) {
            DesktopResult.Failure(DesktopError.Retryable("Wake-on-LAN failed: ${ex.message}", ex))
        }
    }

    suspend fun quitRunningApp(context: Context, binder: ComputerManagerService.ComputerManagerBinder, details: ComputerDetails): DesktopResult<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val http = NvHTTP(ServerHelper.getCurrentAddressFromComputer(details), details.httpsPort, binder.uniqueId, details.serverCert, PlatformBinding.getCryptoProvider(context))
                http.quitApp()
                binder.invalidateStateForComputer(details.uuid)
                DesktopResult.Success(Unit)
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Could not quit running app: ${ex.message}", ex))
            }
        }

    fun toHostSummary(d: ComputerDetails): HostSummary {
        val connState = when (d.state) {
            ComputerDetails.State.ONLINE -> HostConnectionState.ONLINE
            ComputerDetails.State.OFFLINE -> HostConnectionState.OFFLINE
            else -> HostConnectionState.UNKNOWN
        }
        val cmds = (d.serverCommands ?: emptyList()).mapIndexed { idx, label -> ServerCommandEntry(idx.toString(), label) }
        return HostSummary(d.uuid, d.name ?: d.activeAddress?.address ?: "Host", d.activeAddress?.address ?: d.manualAddress?.address ?: "", d.pairState == PairingManager.PairState.PAIRED, connState, d.runningGameId, d.macAddress, d.httpsPort, cmds)
    }
}
