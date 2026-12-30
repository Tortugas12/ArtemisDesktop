package dev.tortugas.artemis.desktop.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.bridge.DesktopLogBuffer
import dev.tortugas.artemis.desktop.bridge.DesktopWindowController
import dev.tortugas.artemis.desktop.bridge.SystemKeyCaptureHelper
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun DiagnosticsModal(
    selectedHost: HostSummary?,
    prefs: DesktopPreferences,
    devicesState: ConnectedDevicesState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val displayProbe = remember { DesktopWindowController.detectBestDisplayMode(context) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ModalCard(640.dp) {
            ModalHeader("Session & System Diagnostics", onDismiss)
            DiagSection("Active Host") {
                DiagRow("Host Name", selectedHost?.name ?: "None selected")
                DiagRow("Address", selectedHost?.address?.ifBlank { "Pending" } ?: "—")
                DiagRow("HTTPS Port", selectedHost?.httpsPort?.toString() ?: "—")
                DiagRow("Status", when {
                    selectedHost == null -> "No host"
                    selectedHost.connectionState == HostConnectionState.OFFLINE -> "Offline"
                    !selectedHost.pairState -> "Unpaired"
                    else -> "${selectedHost.connectionState.name} (Running ID: ${selectedHost.runningAppId})"
                })
            }
            DiagSection("Display Probe") {
                DiagRow("Native Panel", "${displayProbe.width} × ${displayProbe.height} @ ${displayProbe.maxRefreshRateHz} Hz")
                DiagRow("Preferred Preset", "${prefs.displayPreset.name} (${prefs.preferredRefreshRate} Hz)")
                val fsLabel = if (prefs.fullscreenScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
                    if (prefs.fullscreenNativeDpiPercent > 0) "Vibepollo DPI (${prefs.fullscreenNativeDpiPercent}%)" else "Vibepollo DPI (Host)"
                } else "Integer ${prefs.fullscreenIntegerScale}x"
                val winLabel = if (prefs.windowedScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
                    if (prefs.windowedNativeDpiPercent > 0) "Vibepollo DPI (${prefs.windowedNativeDpiPercent}%)" else "Vibepollo DPI (Host)"
                } else "Integer ${prefs.windowedIntegerScale}x"
                DiagRow("Desktop Scaling / Aspect", "FS: $fsLabel • Win: $winLabel • ${prefs.aspectRatio.shortLabel}")
                DiagRow("Auto-Resize Window", if (prefs.autoResizeOnWindowChange) "Enabled" else "Manual Prompt")
            }
            DiagSection("Stream Pipeline & Inputs") {
                DiagRow("Video Codec / Bitrate", "${prefs.videoCodec.name} • ${prefs.bitrateMbps} Mbps • HDR10: ${if (prefs.hdr10BitEnabled) "On" else "Off"}")
                DiagRow("Qualcomm ULL / Virtual Display", "ULL: ${if (prefs.qualcommUllDecoder) "On" else "Off"} • VD: ${if (prefs.useVirtualDisplay) "On" else "Off"}")
                DiagRow("Connected Inputs", buildString {
                    if (devicesState.hasTouchpad) append("Trackpad ")
                    if (devicesState.hasExternalMouse) append("Mouse ")
                    if (devicesState.hasKeyboard) append("Keyboard ")
                    if (devicesState.gamepadCount > 0) append("${devicesState.gamepadCount}× Gamepad")
                    if (isEmpty()) append("None detected")
                }.trim())
                DiagRow(
                    "System Key Capture (Meta)",
                    when {
                        SystemKeyCaptureHelper.isKeyboardServiceEnabled(context) && SystemKeyCaptureHelper.isKeyboardServiceConnected() -> "Active"
                        SystemKeyCaptureHelper.isKeyboardServiceEnabled(context) -> "Enabled (Not Bound)"
                        else -> "Setup Required"
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogsModal(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var entries by remember { mutableStateOf(DesktopLogBuffer.snapshot().asReversed()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(LOG_REFRESH_MS)
            val latest = DesktopLogBuffer.snapshot().asReversed()
            if (latest.firstOrNull()?.id == entries.firstOrNull()?.id) continue
            // At the top, keep showing the newest lines; further down, stay on the line being read
            val following = !listState.canScrollBackward
            entries = latest
            if (following) listState.requestScrollToItem(0)
        }
    }
    var copiedNotice by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.padding(12.dp).widthIn(max = 760.dp).fillMaxWidth().heightIn(max = 520.dp).nocturneGlass(RoundedCornerShape(20.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ModalHeader("Artemis Desktop Logs (${entries.size})", onDismiss)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModalActionPill(if (copiedNotice) "Copied" else "Copy Logs", NocturneColors.AccentDesktop) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Artemis Desktop Logs", DesktopLogBuffer.formatAll()))
                        copiedNotice = true
                    }
                ModalActionPill("Clear", NocturneColors.AccentGaming) { DesktopLogBuffer.clear(); entries = emptyList(); copiedNotice = false }
            }

            if (entries.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NocturneColors.CanvasInk), contentAlignment = Alignment.Center) {
                    Text("No log entries captured yet in this session.", style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextMuted)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(NocturneColors.CanvasInk).border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        val badgeColor = when (entry.level) {
                            "SEVERE" -> NocturneColors.Danger
                            "WARNING" -> NocturneColors.AccentGaming
                            else -> NocturneColors.AccentDesktop
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Text(fmt.format(Date(entry.timestampMs)), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = NocturneColors.TextMuted)
                            Text(entry.level.take(4), style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = badgeColor)
                            Text(entry.message, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = NocturneColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

private const val LOG_REFRESH_MS = 1000L

@Composable
private fun DiagSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NocturneColors.CardSurface)
            .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = NocturneColors.AccentDesktop)
        content()
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary, modifier = Modifier.weight(1f, fill = false))
        Spacer(modifier = Modifier.width(12.dp))
        Text(value, modifier = Modifier.weight(1.4f, fill = false), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = NocturneColors.TextPrimary)
    }
}

@Composable
private fun ModalActionPill(label: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f))
            .border(1.dp, tint.copy(alpha = 0.5f), RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
