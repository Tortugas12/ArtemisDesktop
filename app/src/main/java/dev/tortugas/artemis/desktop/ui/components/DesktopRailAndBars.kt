package dev.tortugas.artemis.desktop.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

@Composable
fun FloatingHostRail(
    hosts: List<HostSummary>, selectedHostUuid: String?, expanded: Boolean,
    onSelectHost: (HostSummary) -> Unit, onPairHost: (HostSummary) -> Unit,
    onWakeHost: (HostSummary) -> Unit, onAddHost: () -> Unit, onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.width(if (expanded) 240.dp else 76.dp).nocturneGlass(RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggleExpand).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Center
        ) {
            if (expanded) Text("HOSTS", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted)
            Icon(DesktopIcons.Monitor, contentDescription = "Toggle Hosts Rail", tint = NocturneColors.AccentDesktop, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            hosts.forEach { host ->
                val selected = host.uuid == selectedHostUuid
                val statusColor = when (host.connectionState) {
                    HostConnectionState.ONLINE -> NocturneColors.StatusOnline
                    HostConnectionState.OFFLINE -> NocturneColors.StatusOffline
                    else -> NocturneColors.AccentGaming
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (selected) NocturneColors.CardSurfaceFocused else Color.Transparent)
                        .border(1.dp, if (selected) NocturneColors.AccentDesktop.copy(alpha = 0.65f) else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable { if (!host.pairState && host.connectionState == HostConnectionState.ONLINE) onPairHost(host) else onSelectHost(host) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(statusColor).border(2.dp, statusColor.copy(alpha = 0.35f), CircleShape))
                    if (expanded) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(host.name, style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = when {
                                host.connectionState == HostConnectionState.OFFLINE -> "Offline • Tap WoL"
                                !host.pairState -> "Unpaired • Click to pair"
                                host.runningAppId > 0 -> "Streaming"
                                else -> host.address
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary, maxLines = 1)
                        }
                        if (host.connectionState == HostConnectionState.OFFLINE && !host.macAddress.isNullOrBlank()) {
                            Icon(DesktopIcons.Power, contentDescription = "Wake on LAN", tint = NocturneColors.AccentGaming, modifier = Modifier.size(18.dp).clickable { onWakeHost(host) })
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(NocturneColors.CardSurface)
                .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(12.dp)).clickable(onClick = onAddHost)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(8.dp) else Arrangement.Center
        ) {
            Icon(DesktopIcons.Add, contentDescription = "Add Host", tint = NocturneColors.AccentDesktop, modifier = Modifier.size(18.dp))
            if (expanded) Text("Add Host", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
        }
    }
}

@Composable
fun DeviceStatusPills(devices: ConnectedDevicesState, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (devices.hasTouchpad) DevicePill(DesktopIcons.Mouse, "Trackpad", devices.activeSource == ActiveInputSource.TRACKPAD)
        if (devices.hasExternalMouse) DevicePill(DesktopIcons.Mouse, "Mouse", devices.activeSource == ActiveInputSource.MOUSE)
        if (devices.hasKeyboard) DevicePill(DesktopIcons.Keyboard, "Keyboard", devices.activeSource == ActiveInputSource.KEYBOARD)
        if (devices.gamepadCount > 0) DevicePill(DesktopIcons.Gamepad, "${devices.gamepadCount} Pad", devices.activeSource == ActiveInputSource.GAMEPAD)
    }
}

@Composable
private fun DevicePill(icon: ImageVector, label: String, active: Boolean) {
    val tint = if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary
    Row(
        modifier = Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (active) NocturneColors.AccentDesktop.copy(alpha = 0.15f) else NocturneColors.CardSurface)
            .border(1.dp, if (active) NocturneColors.AccentDesktop.copy(alpha = 0.5f) else NocturneColors.HairlineBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
fun GamepadGlyphBar(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Row(
            modifier = Modifier.nocturneGlass(RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            GlyphHint("A", "Launch", NocturneColors.StatusOnline)
            GlyphHint("X", "Mode", NocturneColors.AccentDesktop)
            GlyphHint("Y", "Options", NocturneColors.AccentGaming)
            GlyphHint("LB/RB", "Host", NocturneColors.TextSecondary)
            GlyphHint("Start", "Settings", NocturneColors.TextSecondary)
        }
    }
}

@Composable
private fun GlyphHint(button: String, action: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.2f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
            Text(button, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color)
        }
        Text(action, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextPrimary)
    }
}
