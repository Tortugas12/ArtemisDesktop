package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.limelight.BuildConfig
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.bridge.SystemKeyCaptureHelper
import dev.tortugas.artemis.desktop.domain.AudioChannelConfig
import dev.tortugas.artemis.desktop.domain.CursorBehavior
import dev.tortugas.artemis.desktop.domain.DesktopLaunchContract
import dev.tortugas.artemis.desktop.domain.DesktopLaunchRequest
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopShortcutAction
import dev.tortugas.artemis.desktop.domain.DevicePillStyle
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.VideoCodecPref
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.components.DeviceStatusPills
import dev.tortugas.artemis.desktop.ui.components.focusOutline
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors

@Composable
fun InputSettingsTab(prefs: DesktopPreferences, devices: ConnectedDevicesState, onUpdate: (DesktopPreferences) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Connected Devices (${devices.shownCount})", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
        DeviceStatusPills(devices, DevicePillStyle.FULL)

        SettingChipGroup("Default Mode for Desktop Apps", InputMode.entries, prefs.defaultDesktopAppMode, {
            if (it == InputMode.DESKTOP_ABSOLUTE) "Desktop (Captured)" else "Gaming (Captured)"
        }) { onUpdate(prefs.copy(defaultDesktopAppMode = it)) }

        SettingChipGroup("Default Mode for Games", InputMode.entries, prefs.defaultGameMode, {
            if (it == InputMode.DESKTOP_ABSOLUTE) "Desktop (Captured)" else "Gaming (Captured)"
        }) { onUpdate(prefs.copy(defaultGameMode = it)) }

        Column {
            Text("Trackpad & Mouse Sensitivity: ${"%.2f".format(prefs.trackpadSensitivity)}x", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
            Slider(value = prefs.trackpadSensitivity.coerceIn(0.15f, 2.5f), onValueChange = { onUpdate(prefs.copy(trackpadSensitivity = it)) }, valueRange = 0.15f..2.5f, modifier = Modifier.semantics { contentDescription = "Trackpad and mouse sensitivity" })
        }
        SettingSwitchRow("Natural Trackpad Scrolling", "Two-finger scroll follows content direction. Mouse wheels are not affected", prefs.naturalScroll) {
            onUpdate(prefs.copy(naturalScroll = it))
        }
        SettingSwitchRow("Hide Local Cursor in Desktop Mode", "Uses PointerIcon.TYPE_NULL over stream to avoid double cursor", prefs.cursorBehavior == CursorBehavior.HIDE_LOCAL_IN_DESKTOP) {
            onUpdate(prefs.copy(cursorBehavior = if (it) CursorBehavior.HIDE_LOCAL_IN_DESKTOP else CursorBehavior.SHOW_LOCAL_IN_DESKTOP))
        }
        SettingSwitchRow(
            "Click Stream to Re-Capture Pointer",
            "Clicking inside a released stream window immediately locks the pointer again",
            prefs.clickToRecapturePointer
        ) {
            onUpdate(prefs.copy(clickToRecapturePointer = it))
        }
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var metaCaptureEnabled by remember { mutableStateOf(SystemKeyCaptureHelper.isKeyboardServiceEnabled(context)) }
        var metaCaptureConnected by remember { mutableStateOf(SystemKeyCaptureHelper.isKeyboardServiceConnected()) }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    metaCaptureEnabled = SystemKeyCaptureHelper.isKeyboardServiceEnabled(context)
                    metaCaptureConnected = SystemKeyCaptureHelper.isKeyboardServiceConnected()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(NocturneColors.CardSurface)
                .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("System Key Capture (Meta Key)", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
                    Text(
                        text = when {
                            metaCaptureEnabled && metaCaptureConnected -> "Active"
                            metaCaptureEnabled -> "Enabled (Re-toggle if needed)"
                            else -> "Setup Required"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (metaCaptureEnabled && metaCaptureConnected) NocturneColors.StatusOnline else NocturneColors.AccentGaming
                    )
                }
                Text(
                    text = "Gaming Mode locks out Meta to prevent accidental launcher pops. Desktop Mode sends Meta to the host (or Googlebook OS when windowed and pointer-released).",
                    style = MaterialTheme.typography.bodySmall,
                    color = NocturneColors.TextSecondary
                )
                ModalButton(
                    label = if (metaCaptureEnabled) "Manage Accessibility Service" else "Enable in Accessibility Settings",
                    accent = if (metaCaptureEnabled) NocturneColors.AccentDesktop else NocturneColors.AccentGaming
                ) {
                    SystemKeyCaptureHelper.openAccessibilitySettings(context)
                }
            }
        }
        SettingSwitchRow("Gamepad Rumble & Multi-Controller", "Supports USB, Bluetooth, and 2.4G controllers", prefs.gamepadRumbleEnabled && prefs.multiControllerEnabled) {
            onUpdate(prefs.copy(gamepadRumbleEnabled = it, multiControllerEnabled = it))
        }
    }
}

@Composable
fun VideoSettingsTab(prefs: DesktopPreferences, onUpdate: (DesktopPreferences) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingChipGroup("Video Codec (Snapdragon X Elite)", VideoCodecPref.entries, prefs.videoCodec, { it.label }) {
            onUpdate(prefs.copy(videoCodec = it))
        }
        SettingSwitchRow("Qualcomm Ultra-Low Latency (ULL) Decoder", "Minimizes MediaCodec frame queue latency on Snapdragon X Elite", prefs.qualcommUllDecoder) {
            onUpdate(prefs.copy(qualcommUllDecoder = it))
        }
        SettingSwitchRow("HDR 10-bit Output", "Streams 10-bit HEVC/AV1 when supported by host and display", prefs.hdr10BitEnabled) {
            onUpdate(prefs.copy(hdr10BitEnabled = it))
        }
        Column {
            Text("Target Bitrate: ${prefs.bitrateMbps} Mbps (Wi-Fi 7 Ready)", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
            Slider(value = prefs.bitrateMbps.toFloat(), onValueChange = { onUpdate(prefs.copy(bitrateMbps = it.toInt())) }, valueRange = 10f..300f, modifier = Modifier.semantics { contentDescription = "Target bitrate" })
        }
        SettingSwitchRow("Reduce Quality on Metered Networks", "Uses ${(prefs.bitrateMbps / 4).coerceAtLeast(5)} Mbps when Android says the network is metered, such as a phone hotspot", prefs.reduceQualityOnMetered) {
            onUpdate(prefs.copy(reduceQualityOnMetered = it))
        }
        SettingChipGroup("Audio Channels", AudioChannelConfig.entries, prefs.audioConfig, { it.label }) {
            onUpdate(prefs.copy(audioConfig = it))
        }
        SettingSwitchRow("Mute When Unfocused", "Silences the stream while you use another window", prefs.muteWhenUnfocused) {
            onUpdate(prefs.copy(muteWhenUnfocused = it))
        }
    }
}

@Composable
fun RemoteDesktopSettingsTab(prefs: DesktopPreferences, onUpdate: (DesktopPreferences) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingSwitchRow("Automatic Two-Way Clipboard Sync", "SHA-256 loop-safe clipboard sync on window focus", prefs.clipboardSyncEnabled) {
            onUpdate(prefs.copy(clipboardSyncEnabled = it))
        }
        SettingSwitchRow("Show Shortcut Hints on Session Start", "Displays non-blocking hotkey tip when stream opens", prefs.showShortcutHintsOnStart) {
            onUpdate(prefs.copy(showShortcutHintsOnStart = it))
        }
        Text("Moonlight-PC Keyboard Chords", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
        DesktopShortcutAction.entries.forEach { action ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(action.description, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
                Text(action.shortcutLabel, style = MaterialTheme.typography.labelMedium, color = NocturneColors.AccentDesktop)
            }
        }
    }
}

@Composable
fun IntegrationsSettingsTab(prefs: DesktopPreferences, onUpdate: (DesktopPreferences) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val sampleUri = DesktopLaunchContract.buildLaunchUri(
        DesktopLaunchRequest(
            hostIdentifier = "192.168.1.50",
            appIdentifier = "Virtual Desktop",
            modeHint = LaunchModeHint.DESKTOP,
            windowMode = WindowMode.WINDOWED,
            useVirtualDisplay = true
        ),
        scheme = BuildConfig.DEEP_LINK_SCHEME
    )
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("OdinDeck Deep-Link Contract", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(NocturneColors.CardSurface)
                .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Registered URI: ${BuildConfig.DEEP_LINK_SCHEME}://launch", style = MaterialTheme.typography.labelMedium, color = NocturneColors.StatusOnline)
                Text(sampleUri, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
                ModalButton("Copy Sample URI", NocturneColors.AccentDesktop) {
                    clipboard.setText(AnnotatedString(sampleUri))
                }
            }
        }
        SettingSwitchRow("Return Focus to Caller App on Exit", "Refocuses OdinDeck or caller package after clean disconnect", prefs.returnToCallerOnExit) {
            onUpdate(prefs.copy(returnToCallerOnExit = it))
        }
        SettingSwitchRow("Auto-Wake Host (WoL) on Deep-Link Launch", "Sends Wake-on-LAN packet if paired host is sleeping", prefs.autoWakeOnDeepLink) {
            onUpdate(prefs.copy(autoWakeOnDeepLink = it))
        }
    }
}

@Composable
internal fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    // The whole row is the switch, for clicks and for screen readers
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape).focusOutline(interactions, shape)
            .toggleable(checked, interactions, LocalIndication.current, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> SettingChipGroup(
    label: String,
    options: List<T>,
    selected: T,
    titleFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val active = option == selected
                val interactions = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) NocturneColors.AccentDesktop.copy(alpha = 0.18f) else NocturneColors.CardSurface)
                        .border(1.dp, if (active) NocturneColors.AccentDesktop else NocturneColors.HairlineBorder, RoundedCornerShape(10.dp))
                        .focusOutline(interactions, RoundedCornerShape(10.dp))
                        .selectable(active, interactions, LocalIndication.current, role = Role.RadioButton) { onSelect(option) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = titleFor(option),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary
                    )
                }
            }
        }
    }
}
