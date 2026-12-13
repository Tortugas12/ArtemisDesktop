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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.limelight.BuildConfig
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
    onOpenSettings: () -> Unit, onOpenDiagnostics: () -> Unit, onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier,
    onRemoveHost: (HostSummary) -> Unit = {}
) {
    Column(
        modifier = modifier.width(if (expanded) 264.dp else 76.dp)
            .nocturneGlass(RoundedCornerShape(18.dp), containerColor = NocturneColors.SidebarSurface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggleExpand).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(10.dp) else Arrangement.Center
        ) {
            Icon(AppArtworkIcons.ArtemisEmblem, contentDescription = BuildConfig.APP_DISPLAY_NAME, tint = NocturneColors.AccentDesktop, modifier = Modifier.size(28.dp))
            if (expanded) {
                Text(BuildConfig.APP_DISPLAY_NAME, style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                Icon(DesktopIcons.ChevronDown, contentDescription = "Collapse", tint = NocturneColors.TextMuted, modifier = Modifier.size(16.dp))
            }
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (expanded) Text("HOSTS", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            hosts.forEach { host ->
                val selected = host.uuid == selectedHostUuid
                val statusColor = when (host.connectionState) {
                    HostConnectionState.ONLINE -> NocturneColors.StatusOnline
                    HostConnectionState.OFFLINE -> NocturneColors.StatusOffline
                    else -> NocturneColors.AccentGaming
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (selected) NocturneColors.CardSurfaceFocused else NocturneColors.CardSurface.copy(alpha = 0.5f))
                        .border(1.dp, if (selected) NocturneColors.AccentDesktop.copy(alpha = 0.65f) else NocturneColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .clickable { if (!host.pairState && host.connectionState == HostConnectionState.ONLINE) onPairHost(host) else onSelectHost(host) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
                ) {
                    Icon(DesktopIcons.Monitor, contentDescription = null, tint = NocturneColors.AccentDesktop, modifier = Modifier.size(20.dp))
                    if (expanded) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(host.name, style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = when {
                                !host.pairState -> "Tap to Pair"
                                host.connectionState == HostConnectionState.OFFLINE -> "Offline"
                                host.address.isNotBlank() -> "(${host.address})"
                                else -> "Online"
                            }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (host.connectionState == HostConnectionState.OFFLINE && !host.macAddress.isNullOrBlank()) {
                            Icon(DesktopIcons.Power, contentDescription = "Wake on LAN", tint = NocturneColors.AccentGaming, modifier = Modifier.size(18.dp).clickable(role = Role.Button) { onWakeHost(host) })
                        } else {
                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(statusColor))
                        }
                        Icon(
                            DesktopIcons.Close,
                            contentDescription = "Remove ${host.name}",
                            tint = NocturneColors.TextMuted,
                            modifier = Modifier.size(15.dp).clickable(role = Role.Button) { onRemoveHost(host) }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(NocturneColors.CardSurface)
                .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(12.dp)).clickable(onClick = onAddHost).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Center else Arrangement.Center
        ) {
            Icon(DesktopIcons.Add, contentDescription = "Add Host", tint = NocturneColors.AccentDesktop, modifier = Modifier.size(18.dp))
            if (expanded) {
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Host", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
            }
        }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RailNavItem(DesktopIcons.Library, "Library", selected = true, expanded = expanded, onClick = {})
                RailNavItem(DesktopIcons.Settings, "Settings", selected = false, expanded = expanded, onClick = onOpenSettings)
                RailNavItem(DesktopIcons.Diagnostics, "Diagnostics", selected = false, expanded = expanded, onClick = onOpenDiagnostics)
                RailNavItem(DesktopIcons.Logs, "Logs", selected = false, expanded = expanded, onClick = onOpenLogs)
            }
        }
    }
}

@Composable
private fun RailNavItem(icon: ImageVector, label: String, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (selected) NocturneColors.CardSurfaceFocused else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) NocturneColors.AccentDesktop else NocturneColors.TextSecondary, modifier = Modifier.size(18.dp))
        if (expanded) Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) NocturneColors.TextPrimary else NocturneColors.TextSecondary)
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
            .padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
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
