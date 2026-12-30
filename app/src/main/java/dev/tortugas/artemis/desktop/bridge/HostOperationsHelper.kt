package dev.tortugas.artemis.desktop.bridge

import android.content.Context
import com.limelight.binding.PlatformBinding
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.HostHttpResponseException
import com.limelight.nvstream.http.NvApp
import com.limelight.nvstream.http.NvHTTP
import com.limelight.nvstream.http.PairingManager
import com.limelight.nvstream.wol.WakeOnLanSender
import com.limelight.utils.ServerHelper
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostAddressParser
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.ServerCommandEntry
import dev.tortugas.artemis.desktop.domain.classifyHostHttpError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.security.cert.X509Certificate

internal object HostOperationsHelper {
    suspend fun addManualHost(binder: ComputerManagerService.ComputerManagerBinder, address: String): DesktopResult<ComputerDetails> =
        withContext(Dispatchers.IO) {
            val target = when (val parsed = HostAddressParser.parse(address)) {
                is DesktopResult.Failure -> return@withContext parsed
                is DesktopResult.Success -> parsed.value
            }
            val shown = if (target.port == HostAddressParser.DEFAULT_PORT) target.host else "${target.host} on port ${target.port}"
            try {
                val details = ComputerDetails().apply { manualAddress = ComputerDetails.AddressTuple(target.host, target.port) }
                if (binder.addComputerBlocking(details)) DesktopResult.Success(details)
                else DesktopResult.Failure(DesktopError.Retryable("Could not reach host at $shown."))
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Failed adding host: ${describeHostFailure(ex)}.", ex))
            }
        }

    suspend fun fetchApps(context: Context, binder: ComputerManagerService.ComputerManagerBinder, details: ComputerDetails): DesktopResult<List<AppEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val http = NvHTTP(ServerHelper.getCurrentAddressFromComputer(details), details.httpsPort, binder.uniqueId, details.serverCert, PlatformBinding.getCryptoProvider(context))
                DesktopResult.Success(http.appList.map { toAppEntry(it, details) })
            } catch (httpEx: HostHttpResponseException) {
                DesktopResult.Failure(classifyHostHttpError(httpEx.errorCode, httpEx.message))
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Unable to load apps from ${details.name}: ${describeHostFailure(ex)}.", ex))
            }
        }

    suspend fun pairHost(
        context: Context,
        binder: ComputerManagerService.ComputerManagerBinder,
        details: ComputerDetails,
        pin: String,
        passphrase: String?
    ): DesktopResult<X509Certificate?> = runInterruptible(Dispatchers.IO) {
        try {
            val http = NvHTTP(
                ServerHelper.getCurrentAddressFromComputer(details),
                details.httpsPort,
                binder.uniqueId,
                details.serverCert,
                PlatformBinding.getCryptoProvider(context)
            )
            if (http.pairState == PairingManager.PairState.PAIRED) {
                return@runInterruptible DesktopResult.Success(details.serverCert)
            }
            val pm = http.pairingManager
            when (val state = pm.pair(http.getServerInfo(true), pin, passphrase)) {
                PairingManager.PairState.PAIRED -> {
                    val cert = pm.pairedCert
                    val stored = binder.getComputer(details.uuid) ?: details
                    stored.serverCert = cert
                    binder.saveComputer(stored)
                    binder.invalidateStateForComputer(details.uuid)
                    DesktopResult.Success(cert)
                }
                PairingManager.PairState.PIN_WRONG, PairingManager.PairState.FAILED -> if (passphrase != null) DesktopResult.Failure(
                    DesktopError.UserActionable("Pairing was refused. Check the OTP and the passphrase. An OTP works once and expires, so create a new one before you retry.")
                ) else if (state == PairingManager.PairState.FAILED) DesktopResult.Failure(
                    DesktopError.Retryable("Pairing failed. Confirm the host is not in-game and retry.")
                ) else DesktopResult.Failure(DesktopError.UserActionable("Incorrect PIN or OTP. Generate a new PIN and try again."))
                PairingManager.PairState.ALREADY_IN_PROGRESS -> DesktopResult.Failure(DesktopError.Retryable("Another pairing session is already in progress on the host."))
                else -> DesktopResult.Failure(DesktopError.Retryable("Pairing failed. Confirm the host is not in-game and retry."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            DesktopResult.Failure(DesktopError.Retryable("Pairing error: ${describeHostFailure(ex)}.", ex))
        }
    }

    suspend fun wakeHost(details: ComputerDetails): DesktopResult<Unit> = withContext(Dispatchers.IO) {
        try {
            WakeOnLanSender.sendWolPacket(details)
            DesktopResult.Success(Unit)
        } catch (ex: Exception) {
            DesktopResult.Failure(DesktopError.Retryable("Wake-on-LAN failed: ${describeHostFailure(ex)}.", ex))
        }
    }

    suspend fun quitRunningApp(context: Context, binder: ComputerManagerService.ComputerManagerBinder, details: ComputerDetails): DesktopResult<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val http = NvHTTP(ServerHelper.getCurrentAddressFromComputer(details), details.httpsPort, binder.uniqueId, details.serverCert, PlatformBinding.getCryptoProvider(context))
                val cancelled = http.quitApp()
                if (!cancelled) {
                    return@withContext DesktopResult.Failure(
                        DesktopError.UserActionable("Host did not quit the active session. Check Artemis Desktop's permissions in Vibepollo/Apollo.")
                    )
                }
                binder.invalidateStateForComputer(details.uuid)
                DesktopResult.Success(Unit)
            } catch (httpEx: HostHttpResponseException) {
                if (httpEx.errorCode == 599) {
                    DesktopResult.Failure(
                        DesktopError.UserActionable("Session is owned by another client. Quit it from Vibepollo/Apollo or that device.")
                    )
                } else {
                    DesktopResult.Failure(classifyHostHttpError(httpEx.errorCode, httpEx.message))
                }
            } catch (ex: Exception) {
                DesktopResult.Failure(DesktopError.Retryable("Could not quit running app: ${describeHostFailure(ex)}.", ex))
            }
        }

    fun toAppEntry(nv: NvApp, details: ComputerDetails) = AppEntry(
        appId = nv.appId,
        name = nv.appName,
        hostUuid = details.uuid,
        isRunning = details.runningGameId == nv.appId,
        isHdrSupported = nv.isHdrSupported,
        appUuid = nv.appUUID?.takeIf { it.isNotBlank() }
    )

    fun toHostSummary(d: ComputerDetails): HostSummary {
        // A PC that is off can't report its pairing state, so go by the certificate saved when it was paired
        val paired = d.pairState == PairingManager.PairState.PAIRED ||
            (d.state != ComputerDetails.State.ONLINE && d.serverCert != null)
        val connState = when (d.state) {
            ComputerDetails.State.ONLINE -> HostConnectionState.ONLINE
            ComputerDetails.State.OFFLINE -> HostConnectionState.OFFLINE
            else -> HostConnectionState.UNKNOWN
        }
        val cmds = (d.serverCommands ?: emptyList()).mapIndexed { idx, label -> ServerCommandEntry(idx.toString(), label) }
        return HostSummary(d.uuid, d.name ?: d.activeAddress?.address ?: "Host", d.activeAddress?.address ?: d.manualAddress?.address ?: "", paired, connState, d.runningGameId, d.macAddress, d.httpsPort, cmds)
    }
}
