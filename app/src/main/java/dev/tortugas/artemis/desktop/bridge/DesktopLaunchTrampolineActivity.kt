package dev.tortugas.artemis.desktop.bridge

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import com.limelight.BuildConfig
import com.limelight.computers.ComputerManagerService
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.NvApp
import com.limelight.nvstream.http.NvHTTP
import com.limelight.nvstream.http.PairingManager
import com.limelight.nvstream.wol.WakeOnLanSender
import com.limelight.utils.ServerHelper
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopLaunchContract
import dev.tortugas.artemis.desktop.domain.DesktopLaunchRequest
import dev.tortugas.artemis.desktop.domain.DesktopResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.StringReader

class DesktopLaunchTrampolineActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var binder: ComputerManagerService.ComputerManagerBinder? = null
    private var bound = false
    private var pendingRequest: DesktopLaunchRequest? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder = service as? ComputerManagerService.ComputerManagerBinder
            val req = pendingRequest ?: return
            resolveAndLaunch(req)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uriString = intent?.dataString
        if (uriString.isNullOrBlank()) {
            failAndFinish("Launch link missing URI data.")
            return
        }

        when (val parsed = DesktopLaunchContract.parseLaunchUri(uriString, BuildConfig.DEEP_LINK_SCHEME)) {
            is DesktopResult.Failure -> failAndFinish(parsed.error.userMessage)
            is DesktopResult.Success -> {
                pendingRequest = parsed.value
                val svcIntent = Intent(this, ComputerManagerService::class.java)
                bindService(svcIntent, connection, Context.BIND_AUTO_CREATE)
                bound = true
            }
        }
    }

    private fun resolveAndLaunch(req: DesktopLaunchRequest) {
        val cmBinder = binder
        if (cmBinder == null) {
            failAndFinish("Computer manager service unavailable.")
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                cmBinder.waitForReady()
                val prefsRepo = DesktopPrefsRepository.getInstance(this@DesktopLaunchTrampolineActivity)
                val prefs = prefsRepo.current
                val targetHost = findHost(cmBinder, req.hostIdentifier)
                if (targetHost == null) {
                    failAndFinish("Host '${req.hostIdentifier}' is not paired in Artemis Desktop.")
                    return@launch
                }
                if (targetHost.activeAddress == null) {
                    cmBinder.addComputerBlocking(targetHost)
                }
                if (targetHost.state == ComputerDetails.State.OFFLINE && prefs.autoWakeOnDeepLink) {
                    WakeOnLanSender.sendWolPacket(targetHost)
                    delay(1500)
                    cmBinder.addComputerBlocking(targetHost)
                }
                val refreshed = cmBinder.getComputer(targetHost.uuid) ?: targetHost
                if (refreshed.pairState != PairingManager.PairState.PAIRED || refreshed.activeAddress == null) {
                    failAndFinish("Host '${refreshed.name}' is offline or unpaired.")
                    return@launch
                }

                val nvApp = resolveApp(cmBinder, refreshed, req.appIdentifier)
                if (nvApp == null) {
                    failAndFinish("App '${req.appIdentifier}' was not found on '${refreshed.name}'.")
                    return@launch
                }
                val entry = AppEntry(
                    appId = nvApp.appId,
                    name = nvApp.appName,
                    hostUuid = refreshed.uuid,
                    isHdrSupported = nvApp.isHdrSupported,
                    appUuid = nvApp.appUUID?.takeIf { it.isNotBlank() }
                )
                val resolvedMode = prefs.resolveInputMode(entry, req.modeHint)
                val resolvedWindow = prefs.resolveWindowMode(entry, req.windowMode)
                val withVd = prefs.resolveVirtualDisplay(entry, req.useVirtualDisplay)
                val hasOneShotOverrides = req.width != null || req.height != null || req.fps != null

                withContext(Dispatchers.Main) {
                    DesktopPrefsRepository.syncToLegacyPrefs(
                        this@DesktopLaunchTrampolineActivity,
                        prefs,
                        inputMode = resolvedMode,
                        windowMode = resolvedWindow,
                        fpsOverride = req.fps
                    )
                    if (req.width != null && req.height != null) {
                        DesktopPrefsRepository.saveWindowResolutionForNextLaunch(
                            this@DesktopLaunchTrampolineActivity,
                            req.width,
                            req.height,
                            commitSync = true
                        )
                    }
                    val startIntent = ServerHelper.createStartIntent(
                        this@DesktopLaunchTrampolineActivity,
                        nvApp,
                        refreshed,
                        cmBinder,
                        withVd
                    )
                    startIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startIntent.putExtra(DesktopSessionHost.EXTRA_DESKTOP_MODE, resolvedMode.name)
                    startIntent.putExtra(DesktopSessionHost.EXTRA_WINDOW_MODE, resolvedWindow.name)
                    if (hasOneShotOverrides) {
                        startIntent.putExtra(DesktopSessionHost.EXTRA_HAS_ONE_SHOT_OVERRIDES, true)
                    }
                    req.returnPackage?.let {
                        startIntent.putExtra(DesktopSessionHost.EXTRA_RETURN_PACKAGE, it)
                    }
                    startActivity(startIntent)
                    finish()
                }
            } catch (ex: Exception) {
                failAndFinish("Failed deep-link launch: ${ex.message ?: "unknown error"}")
            }
        }
    }

    private fun findHost(
        cmBinder: ComputerManagerService.ComputerManagerBinder,
        identifier: String
    ): ComputerDetails? = cmBinder.findPairedComputer(identifier)

    private suspend fun resolveApp(
        cmBinder: ComputerManagerService.ComputerManagerBinder,
        details: ComputerDetails,
        appIdentifier: String
    ): NvApp? {
        val numericId = appIdentifier.toIntOrNull()
        val parsedApps = details.rawAppList?.takeIf { it.isNotBlank() }?.let { raw ->
            NvHTTP.getAppListByReader(StringReader(raw))
        } ?: emptyList()

        parsedApps.firstOrNull { app ->
            (numericId != null && app.appId == numericId) ||
                app.appName.equals(appIdentifier, ignoreCase = true)
        }?.let { return it }

        val fetched = HostOperationsHelper.fetchApps(this, cmBinder, details)
        if (fetched is DesktopResult.Success) {
            fetched.value.firstOrNull { entry ->
                (numericId != null && entry.appId == numericId) ||
                    entry.name.equals(appIdentifier, ignoreCase = true)
            }?.let { entry ->
                return NvApp(entry.name, entry.appUuid ?: "", entry.appId, entry.isHdrSupported)
            }
        }

        return if (numericId != null && numericId > 0) {
            NvApp(appIdentifier, "", numericId, false)
        } else {
            null
        }
    }

    private fun failAndFinish(message: String) {
        runOnUiThread {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (bound) {
            unbindService(connection)
            bound = false
        }
        scope.cancel()
    }
}
