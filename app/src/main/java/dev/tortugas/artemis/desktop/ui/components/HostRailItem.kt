package dev.tortugas.artemis.desktop.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors

data class HostRailActions(
    val onSelect: (HostSummary) -> Unit,
    val onPair: (HostSummary) -> Unit,
    val onWake: (HostSummary) -> Unit,
    val onRemove: (HostSummary) -> Unit
)

/** Offline comes first: a PC that is off can't say whether it is paired. */
internal fun hostStatusText(host: HostSummary): String = when {
    host.connectionState == HostConnectionState.OFFLINE -> "Offline"
    !host.pairState -> "Tap to Pair"
    host.address.isNotBlank() -> "(${host.address})"
    else -> "Online"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HostRailItem(host: HostSummary, selected: Boolean, expanded: Boolean, actions: HostRailActions) {
    var menuOpen by remember(host.uuid) { mutableStateOf(false) }
    val statusColor = when (host.connectionState) {
        HostConnectionState.ONLINE -> NocturneColors.StatusOnline
        HostConnectionState.OFFLINE -> NocturneColors.StatusOffline
        else -> NocturneColors.AccentGaming
    }
    val canPair = !host.pairState && host.connectionState == HostConnectionState.ONLINE
    val shape = RoundedCornerShape(14.dp)
    Box {
        Row(
            modifier = Modifier.fillMaxWidth().clip(shape)
                .background(if (selected) NocturneColors.CardSurfaceFocused else NocturneColors.CardSurface.copy(alpha = 0.5f))
                .border(1.dp, if (selected) NocturneColors.AccentDesktop.copy(alpha = 0.65f) else NocturneColors.HairlineBorder, shape)
                .onSecondaryClick { menuOpen = true }
                .combinedClickable(
                    onLongClickLabel = "PC options", onLongClick = { menuOpen = true },
                    onClick = { if (canPair) actions.onPair(host) else actions.onSelect(host) }
                )
                .padding(if (expanded) 12.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.spacedBy(10.dp) else Arrangement.Center
        ) {
            Icon(
                DesktopIcons.Monitor, contentDescription = if (expanded) null else "${host.name}, ${hostStatusText(host)}",
                tint = if (expanded) NocturneColors.AccentDesktop else statusColor, modifier = Modifier.size(20.dp)
            )
            if (expanded) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(host.name, style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hostStatusText(host), style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (host.connectionState == HostConnectionState.OFFLINE && !host.macAddress.isNullOrBlank()) {
                    Icon(DesktopIcons.Power, contentDescription = "Wake on LAN", tint = NocturneColors.AccentGaming, modifier = Modifier.size(18.dp).clickable { actions.onWake(host) })
                } else {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(statusColor))
                }
                Icon(
                    DesktopIcons.More, contentDescription = "Options for ${host.name}", tint = NocturneColors.TextSecondary,
                    modifier = Modifier.clip(CircleShape).clickable { menuOpen = true }.size(24.dp).padding(3.dp)
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (!host.macAddress.isNullOrBlank()) {
                DropdownMenuItem(text = { Text("Wake PC") }, onClick = { menuOpen = false; actions.onWake(host) })
            }
            DropdownMenuItem(text = { Text("Remove PC", color = NocturneColors.Danger) }, onClick = { menuOpen = false; actions.onRemove(host) })
        }
    }
}
