package dev.tortugas.artemis.desktop.bridge

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import com.limelight.BuildConfig
import com.limelight.LimeLog
import com.limelight.R
import com.limelight.computers.ComputerManagerService
import com.limelight.computers.ComputerManagerService.ComputerManagerBinder
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.wol.WakeOnLanSender
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopLaunchContract
import dev.tortugas.artemis.desktop.domain.DesktopLaunchRequest
import dev.tortugas.artemis.desktop.domain.DesktopResult
import dev.tortugas.artemis.desktop.domain.HostAddressParser
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.LaunchLinkPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Handles `artemisdesktop://launch` links: check, ask when the sender is a browser or unknown, then start the stream. */
class DesktopLaunchTrampolineActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bound = false
    private var dialog: AlertDialog? = null
    private var pendingRequest: DesktopLaunchRequest? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? ComputerManagerBinder ?: return failAndFinish("Computer manager service unavailable.")
            val request = pendingRequest ?: return
            pendingRequest = null
            scope.launch { handle(binder, request) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            LimeLog.warning("Launch link: computer service disconnected")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uriString = intent?.dataString
        if (uriString.isNullOrBlank()) return failAndFinish("Launch link missing URI data.")
        when (val parsed = DesktopLaunchContract.parseLaunchUri(uriString, BuildConfig.DEEP_LINK_SCHEME)) {
            is DesktopResult.Failure -> failAndFinish(parsed.error.userMessage)
            is DesktopResult.Success -> {
                pendingRequest = parsed.value
                bound = bindService(Intent(this, ComputerManagerService::class.java), connection, Context.BIND_AUTO_CREATE)
                if (!bound) failAndFinish("Computer manager service unavailable.")
            }
        }
    }

    private suspend fun handle(binder: ComputerManagerBinder, req: DesktopLaunchRequest) {
        try {
            withContext(Dispatchers.IO) { binder.waitForReady() }
            val known = binder.findComputer(req.hostIdentifier)
            // Ask before anything is sent over the network, so a web page can't make the app contact an address
            if (senderNeedsConfirmation() && !confirm(req.appIdentifier, known?.name ?: req.hostIdentifier)) return finish()

            val prefs = DesktopPrefsRepository.getInstance(this).current
            val host = withContext(Dispatchers.IO) { reachHost(binder, known, req.hostIdentifier, prefs.autoWakeOnDeepLink) }
                ?: return failAndFinish("Could not reach '${known?.name ?: req.hostIdentifier}'. Check that the PC is on and added in Artemis Desktop.")
            val summary = HostOperationsHelper.toHostSummary(host)
            if (!summary.pairState) return failAndFinish("'${summary.name}' is not paired. Pair it in Artemis Desktop first.")
            if (summary.connectionState != HostConnectionState.ONLINE || host.activeAddress == null) {
                return failAndFinish(
                    if (prefs.autoWakeOnDeepLink && !host.macAddress.isNullOrBlank()) "'${summary.name}' is offline. A wake signal was sent, so try again in a minute."
                    else "'${summary.name}' is offline."
                )
            }
            val apps = when (val res = HostOperationsHelper.fetchApps(this, binder, host)) {
                is DesktopResult.Failure -> return failAndFinish(res.error.userMessage)
                is DesktopResult.Success -> res.value
            }
            val app: AppEntry = LaunchLinkPolicy.findApp(apps, req.appIdentifier)
                ?: return failAndFinish("'${req.appIdentifier}' was not found on '${summary.name}'.")
            val size = if (req.width != null && req.height != null) req.width to req.height else null
            StreamLauncher.launch(
                this, host, binder, app, prefs,
                StreamLaunchOptions(req.modeHint, req.windowMode, req.useVirtualDisplay, size, req.fps, req.returnPackage)
            )
            finish()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (ex: Exception) {
            LimeLog.warning("Launch link failed: ${ex.javaClass.simpleName}")
            failAndFinish("Could not open the link: ${describeHostFailure(ex)}.")
        }
    }

    /** Null when the PC is unknown and does not answer. A known PC is returned even when it is offline. */
    private suspend fun reachHost(binder: ComputerManagerBinder, known: ComputerDetails?, identifier: String, wake: Boolean): ComputerDetails? {
        if (known == null) {
            val address = (HostAddressParser.parse(identifier) as? DesktopResult.Success)?.value ?: return null
            val probe = ComputerDetails().apply { manualAddress = ComputerDetails.AddressTuple(address.host, address.port) }
            return if (binder.addComputerBlocking(probe)) binder.getComputer(probe.uuid) ?: probe else null
        }
        if (known.state != ComputerDetails.State.ONLINE || known.activeAddress == null) {
            // Polls a copy: the call fills in what it was given, and the known entry is shared with the library
            fun poll() = binder.addComputerBlocking(ComputerDetails(known))
            if (!poll() && wake && !known.macAddress.isNullOrBlank()) {
                WakeOnLanSender.sendWolPacket(known)
                delay(WAKE_RETRY_MS)
                poll()
            }
        }
        return binder.getComputer(known.uuid) ?: known
    }

    private fun senderNeedsConfirmation(): Boolean {
        @Suppress("DEPRECATION")
        val claim = (intent.getParcelableExtra(Intent.EXTRA_REFERRER) as? Uri)?.toString() ?: intent.getStringExtra(Intent.EXTRA_REFERRER_NAME)
        // Only the sender recorded by Android counts, so drop what the sender wrote about itself
        intent.removeExtra(Intent.EXTRA_REFERRER)
        intent.removeExtra(Intent.EXTRA_REFERRER_NAME)
        val sender = callingPackage
            ?: (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) launchedFromPackage else null)
            ?: referrer?.takeIf { it.scheme == "android-app" }?.host
        // Only the home app in use: any app can declare that it is one
        val homeApps = setOfNotNull(
            packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        )
        val ask = LaunchLinkPolicy.needsConfirmation(sender, packageName, homeApps, intent.hasCategory(Intent.CATEGORY_BROWSABLE), claim)
        LimeLog.info("Launch link from ${sender ?: "an unknown app"}: ${if (ask) "asking first" else "starting"}")
        return ask
    }

    private suspend fun confirm(app: String, host: String): Boolean = suspendCancellableCoroutine { waiting ->
        fun answer(value: Boolean) { if (waiting.isActive) waiting.resume(value) }
        dialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.desktop_link_prompt_title)
            .setMessage(getString(R.string.desktop_link_prompt_message, app.take(MAX_SHOWN), host.take(MAX_SHOWN)))
            .setPositiveButton(R.string.desktop_link_prompt_launch) { _, _ -> answer(true) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> answer(false) }
            .setOnCancelListener { answer(false) }
            .showReadable()
    }

    private fun failAndFinish(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        dialog?.dismiss()
        if (bound) {
            unbindService(connection)
            bound = false
        }
        scope.cancel()
    }

    private companion object {
        const val WAKE_RETRY_MS = 1500L
        const val MAX_SHOWN = 80
    }
}
