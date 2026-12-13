package dev.tortugas.artemis.desktop.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

@Composable
fun LaunchInspectorPanel(
    selectedApp: AppEntry?,
    selectedHost: HostSummary?,
    prefs: DesktopPreferences,
    selectedAppIsRunning: Boolean,
    anyAppRunningOnHost: Boolean,
    isQuittingSession: Boolean = false,
    onLaunch: (AppEntry, InputMode, WindowMode, Boolean) -> Unit,
    onSaveAppDefaults: (AppEntry, InputMode, WindowMode, Boolean) -> Unit,
    onQuitRunningApp: () -> Unit,
    modifier: Modifier = Modifier,
    onResetAppDefaults: (AppEntry) -> Unit = {}
) {
    Column(
        modifier = modifier
            .nocturneGlass(RoundedCornerShape(18.dp), containerColor = NocturneColors.GlassSurface)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (selectedApp == null) {
            Text("Launch Inspector", style = MaterialTheme.typography.labelLarge, color = NocturneColors.TextMuted)
            Spacer(modifier = Modifier.weight(1f))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(DesktopIcons.Monitor, contentDescription = null, tint = NocturneColors.TextMuted, modifier = Modifier.size(36.dp))
                Text("Select an app", style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary)
                Text(
                    "Choose an app to customize input capture, window mode, and Virtual Display.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NocturneColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            return@Column
        }

        val resolvedInput = prefs.resolveInputMode(selectedApp)
        val resolvedWindow = prefs.resolveWindowMode(selectedApp)
        val resolvedVd = prefs.resolveVirtualDisplay(selectedApp)

        val hasOverrides = prefs.hasAppOverrides(selectedApp)
        var draftInput by remember(selectedApp.hostUuid, selectedApp.appId, resolvedInput) { mutableStateOf(resolvedInput) }
        var draftWindow by remember(selectedApp.hostUuid, selectedApp.appId, resolvedWindow) { mutableStateOf(resolvedWindow) }
        var draftVd by remember(selectedApp.hostUuid, selectedApp.appId, resolvedVd) { mutableStateOf(resolvedVd) }
        var saveAsDefault by remember(selectedApp.hostUuid, selectedApp.appId, hasOverrides) { mutableStateOf(hasOverrides) }

        val accent = if (draftInput == InputMode.DESKTOP_ABSOLUTE) NocturneColors.AccentDesktop else NocturneColors.AccentGaming

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Launch Inspector", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted)
            Text(
                selectedApp.name,
                style = MaterialTheme.typography.titleLarge,
                color = NocturneColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (selectedAppIsRunning && selectedHost != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(NocturneColors.StatusOnline.copy(alpha = 0.14f))
                        .border(1.dp, NocturneColors.StatusOnline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(NocturneColors.StatusOnline))
                    Text("Active on ${selectedHost.name}", style = MaterialTheme.typography.labelMedium, color = NocturneColors.StatusOnline)
                }
            }
        }

        InspectorSegmentedRow(
            label = "Input Mode",
            leftLabel = "Desktop",
            rightLabel = "Gaming",
            leftSelected = draftInput == InputMode.DESKTOP_ABSOLUTE,
            leftAccent = NocturneColors.AccentDesktop,
            rightAccent = NocturneColors.AccentGaming,
            onSelectLeft = {
                draftInput = InputMode.DESKTOP_ABSOLUTE
                if (saveAsDefault) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd)
            },
            onSelectRight = {
                draftInput = InputMode.GAMING_CAPTURED
                if (saveAsDefault) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd)
            }
        )

        InspectorSegmentedRow(
            label = "Window",
            leftLabel = "New Window",
            rightLabel = "Fullscreen",
            leftSelected = draftWindow == WindowMode.WINDOWED,
            leftAccent = NocturneColors.AccentDesktop,
            rightAccent = NocturneColors.AccentDesktop,
            onSelectLeft = {
                draftWindow = WindowMode.WINDOWED
                if (saveAsDefault) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd)
            },
            onSelectRight = {
                draftWindow = WindowMode.BORDERLESS_FULLSCREEN
                if (saveAsDefault) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd)
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text("Virtual Display", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
                Text("Auto-matches window resolution", style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (draftVd) "On" else "Off", style = MaterialTheme.typography.labelLarge, color = if (draftVd) NocturneColors.AccentDesktop else NocturneColors.TextMuted)
                Switch(checked = draftVd, onCheckedChange = { draftVd = it; if (saveAsDefault) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd) })
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .clickable { val next = !saveAsDefault; saveAsDefault = next; if (next) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = saveAsDefault,
                onCheckedChange = { next -> saveAsDefault = next; if (next) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd) },
                colors = CheckboxDefaults.colors(checkedColor = accent)
            )
                Text("Save as default for this app", style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextPrimary, modifier = Modifier.weight(1f))
                if (hasOverrides) {
                    Text(
                        "Reset to Default",
                        style = MaterialTheme.typography.labelMedium,
                        color = NocturneColors.AccentGaming,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) {
                            saveAsDefault = false
                            onResetAppDefaults(selectedApp)
                        }.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val primaryText = if (selectedAppIsRunning) "Resume ${selectedApp.name}" else "Launch ${selectedApp.name}"
            val ctaBrush = if (draftInput == InputMode.DESKTOP_ABSOLUTE) {
                Brush.horizontalGradient(listOf(NocturneColors.AccentDesktop, NocturneColors.AccentDesktopBright))
            } else {
                Brush.horizontalGradient(listOf(NocturneColors.AccentGaming, NocturneColors.AccentGamingBright))
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(ctaBrush)
                    .clickable {
                        if (saveAsDefault) onSaveAppDefaults(selectedApp, draftInput, draftWindow, draftVd)
                        onLaunch(selectedApp, draftInput, draftWindow, draftVd)
                    }
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(DesktopIcons.Play, contentDescription = null, tint = NocturneColors.CanvasInk, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(primaryText, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = NocturneColors.CanvasInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            if (anyAppRunningOnHost) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
                        .background(NocturneColors.CardSurface)
                        .border(1.dp, NocturneColors.Danger.copy(alpha = if (isQuittingSession) 0.25f else 0.45f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isQuittingSession, onClick = onQuitRunningApp).padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(DesktopIcons.Power, contentDescription = null, tint = NocturneColors.Danger, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (isQuittingSession) "Quitting Session…" else "Quit Active Session", style = MaterialTheme.typography.labelLarge, color = NocturneColors.Danger)
                }
            }
        }
    }
}

@Composable
private fun InspectorSegmentedRow(
    label: String,
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    leftAccent: Color,
    rightAccent: Color,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NocturneColors.CardSurface)
                .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentOption(leftLabel, leftSelected, leftAccent, onSelectLeft, Modifier.weight(1f))
            SegmentOption(rightLabel, !leftSelected, rightAccent, onSelectRight, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SegmentOption(label: String, selected: Boolean, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else Color.Transparent)
            .border(1.dp, if (selected) accent.copy(alpha = 0.65f) else Color.Transparent, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else NocturneColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
