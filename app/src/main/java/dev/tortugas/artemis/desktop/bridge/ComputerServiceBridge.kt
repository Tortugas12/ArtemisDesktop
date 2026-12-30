package dev.tortugas.artemis.desktop.bridge

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.SystemClock
import com.limelight.LimeLog
import com.limelight.binding.crypto.AndroidCryptoProvider
import com.limelight.computers.ComputerManagerListener
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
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

class ComputerServiceBridge internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val prewarmCrypto: (Context) -> Unit = { ctx ->
        AndroidCryptoProvider(ctx.applicationContext).getClientCertificate()
    },
    private val createStartIntent: StartIntentFactory = ServerHelper::createStartIntent,
    private val quitAppOp: suspend (Context, ComputerManagerService.ComputerManagerBinder, ComputerDetails) -> DesktopResult<Unit> = HostOperationsHelper::quitRunningApp,
    private val fetchAppsOp: suspend (Context, ComputerManagerService.ComputerManagerBinder, ComputerDetails) -> DesktopResult<List<AppEntry>> = HostOperationsHelper::fetchApps,
    private val lastHostUuid: () -> String? = { null },
    private val onHostChosen: (String) -> Unit = {}
) {
    private val rawDetails = linkedMapOf<String, ComputerDetails>()
    private val removedUuids = mutableSetOf<String>()
    private val appsRequestedFor = mutableSetOf<String>()
    private var hostChosen = false
    private var lastLaunchMs: Long? = null // Stops a double click from launching twice
    private var binder: ComputerManagerService.ComputerManagerBinder? = null
    private var readyJob: Job? = null; private var pairJob: Job? = null
    private var bound = false; private var polling = false
    private var pollingPausedForSession = false

    /** Until every saved PC has answered once, a running stream must not leave the library empty. */
    private val firstLookPending get() = rawDetails.isEmpty() || rawDetails.values.any { it.state == ComputerDetails.State.UNKNOWN }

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
                appsRequestedFor.clear()
                startPolling()
                _state.value.selectedHostUuid?.let(::loadAppsOnce)
            }
        }
    }

    fun bindAndStart() {
        if (!bound) {
            bound = true
            context.bindService(Intent(context, ComputerManagerService::class.java), serviceConnection, Context.BIND_AUTO_CREATE)
        } else if (binder != null) {
            startPolling()
        }
    }

    fun stopAndUnbind() {
        pairJob?.cancel(); pairJob = null
        readyJob?.cancel(); readyJob = null
        stopPolling()
        if (bound) {
            try { context.unbindService(serviceConnection) } catch (ex: IllegalArgumentException) { LimeLog.warning("ComputerServiceBridge unbind ignored: ${ex.message}") }
            bound = false; binder = null
        }
    }

    fun isAwaitingAnswer(uuid: String) = binder == null || rawDetails[uuid]?.run { activeAddress == null && state == ComputerDetails.State.UNKNOWN } == true
    fun showError(error: DesktopError) { _state.value = _state.value.copy(error = error) }
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun selectHost(uuid: String) {
        hostChosen = true
        onHostChosen(uuid)
        _state.value = _state.value.copy(selectedHostUuid = uuid, error = null)
        refreshApps(uuid)
    }

    fun removeHost(uuid: String) {
        val cmBinder = binder ?: return
        val details = rawDetails[uuid] ?: cmBinder.getComputer(uuid) ?: return
        scope.launch(mainDispatcher) {
            withContext(ioDispatcher) { cmBinder.removeComputer(details) }
            rawDetails -= uuid
            removedUuids += uuid
            appsRequestedFor -= uuid
            _state.value = _state.value.withoutHost(uuid, rawDetails.values)
            _state.value.selectedHostUuid?.let(::loadAppsOnce)
        }
    }

    fun refreshSelectedHostState() {
        val uuid = _state.value.selectedHostUuid ?: return
        val cmBinder = binder ?: return
        cmBinder.invalidateStateForComputer(uuid)
        refreshApps(uuid)
    }

    fun startPolling() {
        val cmBinder = binder ?: return
        if (polling || (pollingPausedForSession && !firstLookPending)) return
        polling = true
        _state.value = _state.value.copy(isScanning = true)
        cmBinder.startPolling(listener)
    }

    fun stopPolling() {
        if (!polling) return
        binder?.stopPolling()
        polling = false
        _state.value = _state.value.copy(isScanning = false)
    }

    fun setPollingPaused(paused: Boolean) {
        if (pollingPausedForSession == paused) return
        pollingPausedForSession = paused
        if (!paused) { if (bound && binder != null && pairJob == null) startPolling() } else if (!firstLookPending) stopPolling()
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
        val cmBinder = binder ?: return
        val details = rawDetails[hostUuid] ?: cmBinder.getComputer(hostUuid) ?: return
        if (details.pairState != PairingManager.PairState.PAIRED || details.activeAddress == null) return
        appsRequestedFor += hostUuid
        _state.value = _state.value.copy(loadingAppsFor = _state.value.loadingAppsFor + hostUuid)
        scope.launch(mainDispatcher) {
            val res = fetchAppsOp(context, cmBinder, details)
            val now = _state.value.copy(loadingAppsFor = _state.value.loadingAppsFor - hostUuid)
            _state.value = if (hostUuid in removedUuids) now else now.withFetchedApps(hostUuid, res)
        }
    }

    /** The first load after start: runs once the PC has answered, without anyone clicking Refresh. */
    private fun loadAppsOnce(hostUuid: String) {
        if (hostUuid in appsRequestedFor || rawDetails[hostUuid]?.state != ComputerDetails.State.ONLINE) return
        refreshApps(hostUuid)
    }

    fun cancelPairing() {
        val activeJob = pairJob ?: return
        pairJob = null
        activeJob.cancel()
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
        scope.launch {
            val res = HostOperationsHelper.wakeHost(details)
            if (res is DesktopResult.Failure) _state.value = _state.value.copy(error = res.error)
        }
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
                    _state.value = _state.value.withSessionQuit(hostUuid, rawDetails.values)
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
        val now = SystemClock.elapsedRealtime()
        if (lastLaunchMs?.let { now - it < 1500 } == true) return DesktopResult.Success(Unit)
        val cmBinder = binder
        val details = rawDetails[app.hostUuid] ?: cmBinder?.getComputer(app.hostUuid)
        if (cmBinder == null || details == null || details.activeAddress == null) {
            return DesktopResult.Failure(DesktopError.Retryable("Host is offline or not ready yet."))
        }
        return try {
            lastLaunchMs = now
            _state.value = _state.value.copy(lastSessionHostUuid = app.hostUuid, lastSessionAppId = app.appId)
            StreamLauncher.launch(
                activity, details, cmBinder, app, prefs,
                StreamLaunchOptions(modeOverride, windowOverride, virtualDisplayOverride, returnPackage = returnPackage), createStartIntent
            )
            DesktopResult.Success(Unit)
        } catch (ex: Exception) {
            lastLaunchMs = null
            DesktopResult.Failure(DesktopError.Retryable("Could not start the stream: ${describeHostFailure(ex)}.", ex))
        }
    }

    private fun upsertComputerDetails(details: ComputerDetails) {
        if (details.uuid.isNullOrBlank()) return
        // A poll that was already running can report a PC just after it was removed
        if (details.uuid in removedUuids && binder?.getComputer(details.uuid) == null) return
        removedUuids -= details.uuid
        rawDetails[details.uuid] = details
        if (details.state == ComputerDetails.State.OFFLINE) appsRequestedFor -= details.uuid
        _state.value = _state.value.withHosts(rawDetails.values, if (hostChosen) null else lastHostUuid()).withAppsFrom(details)
        if (binder != null) _state.value.selectedHostUuid?.let(::loadAppsOnce)
        if (pollingPausedForSession && !firstLookPending) stopPolling()
    }
}
