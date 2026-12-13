package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.ui.components.DesktopIcons
import dev.tortugas.artemis.desktop.ui.components.DeviceStatusPills
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

@Composable
fun LibraryTopToolbar(
    searchQuery: String, searchFocusRequester: FocusRequester, devicesState: ConnectedDevicesState,
    onSearchChange: (String) -> Unit, onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f).nocturneGlass(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(DesktopIcons.Search, contentDescription = "Search", tint = NocturneColors.TextMuted, modifier = Modifier.size(18.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) Text("Search apps or games (Ctrl+F)", style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextMuted)
                BasicTextField(
                    value = searchQuery, onValueChange = onSearchChange, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = NocturneColors.TextPrimary),
                    cursorBrush = SolidColor(NocturneColors.AccentDesktop),
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
                )
            }
        }
        DeviceStatusPills(devicesState)
        ToolbarIconButton(DesktopIcons.Refresh, "Refresh", onRefresh)
    }
}

@Composable
private fun ToolbarIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(NocturneColors.CardSurface)
            .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = NocturneColors.TextPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun LibraryHeroStrip(
    selectedHost: HostSummary?, apps: List<AppEntry>,
    onLaunchRemoteDesktop: (AppEntry) -> Unit, onResumeRunning: (AppEntry) -> Unit, onQuitRunning: () -> Unit
) {
    if (selectedHost == null || !selectedHost.pairState) return
    val desktopApp = apps.firstOrNull { it.isDesktopApp }
    val runningApp = apps.firstOrNull { it.isRunning || it.appId == selectedHost.runningAppId }
    if (desktopApp == null && runningApp == null) return

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 560.dp
        if (stacked) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                desktopApp?.let { app ->
                    HeroCard("Remote Desktop", "${selectedHost.name} • Desktop Mode & Clipboard Sync", NocturneColors.AccentDesktop, "Open Desktop", { onLaunchRemoteDesktop(app) }, modifier = Modifier.fillMaxWidth())
                }
                runningApp?.let { app ->
                    HeroCard("Continue ${app.name}", "Active stream on ${selectedHost.name}", NocturneColors.AccentGaming, "Resume", { onResumeRunning(app) }, Modifier.fillMaxWidth(), "Quit", onQuitRunning)
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                desktopApp?.let { app ->
                    HeroCard("Remote Desktop", "${selectedHost.name} • Desktop Mode & Clipboard Sync", NocturneColors.AccentDesktop, "Open Desktop", { onLaunchRemoteDesktop(app) }, modifier = Modifier.weight(1f))
                }
                runningApp?.let { app ->
                    HeroCard("Continue ${app.name}", "Active stream on ${selectedHost.name}", NocturneColors.AccentGaming, "Resume", { onResumeRunning(app) }, Modifier.weight(1f), "Quit", onQuitRunning)
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    title: String, subtitle: String, accent: Color, actionLabel: String, onAction: () -> Unit,
    modifier: Modifier = Modifier, secondaryLabel: String? = null, onSecondary: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.nocturneGlass(RoundedCornerShape(14.dp), borderColor = accent.copy(alpha = 0.45f)).clickable(onClick = onAction).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (secondaryLabel != null && onSecondary != null) {
                Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(NocturneColors.Danger.copy(alpha = 0.16f)).clickable(onClick = onSecondary).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(secondaryLabel, style = MaterialTheme.typography.labelMedium, color = NocturneColors.Danger)
                }
            }
            Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.2f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = accent)
            }
        }
    }
}
