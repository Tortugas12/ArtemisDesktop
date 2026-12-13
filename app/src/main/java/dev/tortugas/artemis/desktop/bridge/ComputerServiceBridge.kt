package dev.tortugas.artemis.desktop.bridge

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.limelight.LimeLog
import com.limelight.binding.crypto.AndroidCryptoProvider
import com.limelight.computers.ComputerManagerListener
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvApp
import com.limelight.nvstream.http.NvHTTP
import com.limelight.nvstream.http.PairingManager
import com.limelight.utils.ServerHelper
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.WindowMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.StringReader
import java.util.concurrent.atomic.AtomicBoolean

data class DesktopLibraryState(
    val hosts: List<HostSummary> = emptyList(),
    val selectedHostUuid: String? = null,
    val appsByHost: Map<String, List<AppEntry>> = emptyMap(),
    val isScanning: Boolean = false,
    val isQuittingSession: Boolean = false,
    val error: DesktopError? = null,
    val lastSessionHostUuid: String? = null,
    val lastSessionAppId: Int? = null
)

class ComputerServiceBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val prewarmCrypto: (Context) -> Unit = { ctx ->
        AndroidCryptoProvider(ctx.applicationContext).getClientCertificate()
    },
    private val createStartIntent: (Activity, NvApp, ComputerDetails, ComputerManagerService.ComputerManagerBinder, Boolean) -> Intent = ServerHelper::createStartIntent,
    private val quitAppOp: suspend (Context, ComputerManagerService.ComputerManagerBinder, ComputerDetails) -> DesktopResult<Unit> = HostOperationsHelper::quitRunningApp
) {
    private val rawDetails = linkedMapOf<String, ComputerDetails>()
    private val inFlightAppFetches = mutableSetOf<String>()
    private val isConnecting = AtomicBoolean(false)
    private var binder: ComputerManagerService.ComputerManagerBinder? = null
    private var readyJob: Job? = null
    private var pairJob: Job? = null
    private var bound = false
    private var polling = false
    private var pollingPausedForSession = false

    private val _state = MutableStateFlow(DesktopLibraryState())
    val state: StateFlow<DesktopLibraryState> = _state.asStateFlow()

    private val listener = ComputerManagerListener { details ->
        scope.launch(mainDispatcher) { upsertComputerDetails(details) }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val cmBinder = service as? ComputerManagerService.ComputerManagerBinder ?: return
            onServiceBinderConnected(cmBinder)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            readyJob?.cancel(); readyJob = null; binder = null; polling = false
            _state.value = _state.value.copy(isScanning = false)
        }
    }

    internal fun onServiceBinderConnected(cmBinder: ComputerManagerService.ComputerManagerBinder) {
        readyJob?.cancel()
        readyJob = scope.launch(ioDispatcher) {
            cmBinder.waitForReady()
            try { prewarmCrypto(context) } catch (ex: Exception) { LimeLog.warning("Client certificate pre-warm failed: ${ex.message}") }
            withContext(mainDispatcher) {
                if (!bound || !isActive) return@withContext
                binder = cmBinder
                startPolling()
            }
        }
    }

    fun bindAndStart() {
        isConnecting.set(false)
        if (!bound) { bound = true; context.bindService(Intent(context, ComputerManagerService::class.java), serviceConnection, Context.BIND_AUTO_CREATE) }
        else if (binder != null) startPolling()
    }
    fun stopAndUnbind() {
        pairJob?.cancel(); pairJob = null; readyJob?.cancel(); readyJob = null; stopPolling()
        if (bound) {
            try { context.unbindService(serviceConnection) } catch (ex: IllegalArgumentException) { LimeLog.warning("ComputerServiceBridge unbind ignored: ${ex.message}") }
            bound = false; binder = null
        }
    }

    fun resetConnectGuard() = isConnecting.set(false)
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun selectHost(uuid: String) { _state.value = _state.value.copy(selectedHostUuid = uuid, error = null); refreshApps(uuid) }

    fun removeHost(uuid: String) {
        val cmBinder = binder ?: return
        val details = rawDetails.remove(uuid) ?: cmBinder.getComputer(uuid) ?: return
        inFlightAppFetches.remove(uuid)
        val remainingHosts = rawDetails.values.map(HostOperationsHelper::toHostSummary)
        val remainingApps = _state.value.appsByHost - uuid
        val nextSelected = if (_state.value.selectedHostUuid == uuid) remainingHosts.firstOrNull()?.uuid else _state.value.selectedHostUuid
        _state.value = _state.value.copy(hosts = remainingHosts, appsByHost = remainingApps, selectedHostUuid = nextSelected, error = null)
        scope.launch(ioDispatcher) { cmBinder.removeComputer(details) }
    }

    fun refreshSelectedHostState() {
        val uuid = _state.value.selectedHostUuid ?: return
        val cmBinder = binder ?: return
        scope.launch(ioDispatcher) {
            cmBinder.invalidateStateForComputer(uuid)
            withContext(mainDispatcher) { refreshApps(uuid) }
        }
    }

    fun startPolling() {
        val cmBinder = binder ?: return
        if (polling || pollingPausedForSession) return
        polling = true; _state.value = _state.value.copy(isScanning = true); cmBinder.startPolling(listener)
    }
    fun stopPolling() {
        if (!polling) return
        binder?.stopPolling(); polling = false; _state.value = _state.value.copy(isScanning = false)
    }
    fun setPollingPaused(paused: Boolean) {
        if (pollingPausedForSession == paused) return
        pollingPausedForSession = paused
        if (paused) stopPolling() else if (bound && binder != null && pairJob == null) startPolling()
    }

    fun addManualHost(address: String, onComplete: (DesktopResult<HostSummary>) -> Unit) {
        val cmBinder = binder ?: return onComplete(DesktopResult.Failure(DesktopError.Retryable("Computer service is still starting.")))
        scope.launch {
            when (val res = HostOperationsHelper.addManualHost(cmBinder, address)) {
                is DesktopResult.Success -> {
                    upsertComputerDetails(res.value); selectHost(res.value.uuid)
                    onComplete(DesktopResult.Success(HostOperationsHelper.toHostSummary(res.value)))
                }
                is DesktopResult.Failure -> onComplete(res)
            }
        }
    }

    fun refreshApps(hostUuid: String) {
        val cmBinder = binder ?: run { inFlightAppFetches.remove(hostUuid); return }
        val details = rawDetails[hostUuid] ?: cmBinder.getComputer(hostUuid) ?: run { inFlightAppFetches.remove(hostUuid); return }
        if (details.pairState != PairingManager.PairState.PAIRED || details.activeAddress == null) { inFlightAppFetches.remove(hostUuid); return }
        inFlightAppFetches.add(hostUuid)
        scope.launch(mainDispatcher) {
            try {
                when (val res = HostOperationsHelper.fetchApps(context, cmBinder, details)) {
                    is DesktopResult.Success -> _state.value = _state.value.copy(appsByHost = _state.value.appsByHost + (hostUuid to res.value), error = null)
                    is DesktopResult.Failure -> _state.value = _state.value.copy(error = res.error)
                }
            } finally { inFlightAppFetches.remove(hostUuid) }
        }
    }

    fun cancelPairing() {
        val activeJob = pairJob ?: return
        pairJob = null; activeJob.cancel()
        if (bound && binder != null) startPolling()
    }

    fun pairHost(hostUuid: String, pin: String, passphrase: String?, onResult: (DesktopResult<Unit>) -> Unit) {
        val cmBinder = binder ?: return onResult(DesktopResult.Failure(DesktopError.Retryable("Computer service is still starting.")))
        val details = rawDetails[hostUuid] ?: cmBinder.getComputer(hostUuid)
        if (details == null || details.activeAddress == null) {
            return onResult(DesktopResult.Failure(DesktopError.Retryable("Host is offline or unreachable.")))
        }
        pairJob?.cancel()
        pairJob = scope.launch(mainDispatcher) {
            stopPolling()
            withContext(ioDispatcher) { cmBinder.waitForPollingStopped() }
            val res = try {
                HostOperationsHelper.pairHost(context, cmBinder, details, pin, passphrase)
            } finally {
                pairJob = null
            }
            if (res is DesktopResult.Success) {
                details.pairState = PairingManager.PairState.PAIRED
                res.value?.let { details.serverCert = it }
                upsertComputerDetails(details)
            }
            if (bound && binder != null) startPolling()
            when (res) {
                is DesktopResult.Success -> {
                    refreshApps(details.uuid)
                    onResult(DesktopResult.Success(Unit))
                }
                is DesktopResult.Failure -> onResult(res)
            }
        }
    }

    fun wakeHost(hostUuid: String) {
        val details = rawDetails[hostUuid] ?: return
        scope.launch { val res = HostOperationsHelper.wakeHost(details); if (res is DesktopResult.Failure) _state.value = _state.value.copy(error = res.error) }
    }

    fun quitRunningApp(hostUuid: String) {
        if (_state.value.isQuittingSession) return
        val cmBinder = binder ?: return
        val details = rawDetails[hostUuid] ?: cmBinder.getComputer(hostUuid) ?: return
        if (details.activeAddress == null) return
        _state.value = _state.value.copy(isQuittingSession = true, error = null)
        scope.launch(mainDispatcher) {
            when (val res = quitAppOp(context, cmBinder, details)) {
                is DesktopResult.Success -> {
                    details.runningGameId = 0
                    val clearedApps = _state.value.appsByHost[hostUuid]?.map { it.copy(isRunning = false) }
                    val updatedApps = if (clearedApps != null) _state.value.appsByHost + (hostUuid to clearedApps) else _state.value.appsByHost
                    val updatedHosts = rawDetails.values.map(HostOperationsHelper::toHostSummary)
                    _state.value = _state.value.copy(hosts = updatedHosts, appsByHost = updatedApps, isQuittingSession = false, error = null)
                    refreshApps(hostUuid)
                }
                is DesktopResult.Failure -> _state.value = _state.value.copy(isQuittingSession = false, error = res.error)
            }
        }
    }

    fun launchApp(
        activity: Activity, app: AppEntry, prefs: DesktopPreferences,
        modeOverride: LaunchModeHint = LaunchModeHint.AUTO, windowOverride: WindowMode? = null,
        virtualDisplayOverride: Boolean? = null, returnPackage: String? = null
    ): DesktopResult<Unit> {
        if (!isConnecting.compareAndSet(false, true)) return DesktopResult.Failure(DesktopError.Retryable("Session launch already in progress."))
        val cmBinder = binder
        val details = rawDetails[app.hostUuid] ?: cmBinder?.getComputer(app.hostUuid)
        if (cmBinder == null || details == null || details.activeAddress == null) {
            isConnecting.set(false)
            return DesktopResult.Failure(DesktopError.Retryable("Host is offline or not ready yet."))
        }
        return try {
            val resolvedMode = prefs.resolveInputMode(app, modeOverride)
            val resolvedWindow = prefs.resolveWindowMode(app, windowOverride)
            DesktopPrefsRepository.syncToLegacyPrefs(activity, prefs, inputMode = resolvedMode, windowMode = resolvedWindow)
            val nvApp = NvApp(app.name, app.appUuid, app.appId, app.isHdrSupported)
            val resolvedVd = prefs.resolveVirtualDisplay(app, virtualDisplayOverride)
            val intent = createStartIntent(activity, nvApp, details, cmBinder, resolvedVd)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.putExtra(DesktopSessionHost.EXTRA_DESKTOP_MODE, resolvedMode.name)
            intent.putExtra(DesktopSessionHost.EXTRA_WINDOW_MODE, resolvedWindow.name)
            if (!returnPackage.isNullOrBlank()) intent.putExtra(DesktopSessionHost.EXTRA_RETURN_PACKAGE, returnPackage)
            _state.value = _state.value.copy(lastSessionHostUuid = app.hostUuid, lastSessionAppId = app.appId)
            activity.startActivity(intent)
            DesktopResult.Success(Unit)
        } catch (ex: Exception) {
            isConnecting.set(false)
            DesktopResult.Failure(DesktopError.Retryable("Failed starting stream: ${ex.message}", ex))
        }
    }

    private fun upsertComputerDetails(details: ComputerDetails) {
        if (details.uuid.isNullOrBlank()) return
        rawDetails[details.uuid] = details
        val summaries = rawDetails.values.map(HostOperationsHelper::toHostSummary)
        val selected = _state.value.selectedHostUuid ?: summaries.firstOrNull()?.uuid
        val updatedApps = _state.value.appsByHost.toMutableMap()
        if (!details.rawAppList.isNullOrBlank()) {
            try {
                updatedApps[details.uuid] = NvHTTP.getAppListByReader(StringReader(details.rawAppList)).map { nv ->
                    AppEntry(nv.appId, nv.appName, details.uuid, isRunning = details.runningGameId == nv.appId, isHdrSupported = nv.isHdrSupported, appUuid = nv.appUUID?.takeIf { it.isNotBlank() })
                }
            } catch (ex: Exception) {
                _state.value = _state.value.copy(error = DesktopError.Retryable("Failed parsing app list: ${ex.message}", ex))
            }
        }
        _state.value = _state.value.copy(hosts = summaries, selectedHostUuid = selected, appsByHost = updatedApps)
        if (selected == details.uuid && details.pairState == PairingManager.PairState.PAIRED &&
            details.state == ComputerDetails.State.ONLINE && updatedApps[selected].isNullOrEmpty() &&
            inFlightAppFetches.add(selected)
        ) refreshApps(selected)
    }
}
