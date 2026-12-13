package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass
import kotlinx.coroutines.delay

enum class SettingsTab(val title: String) {
    DISPLAY("Display & Virtual Monitor"),
    INPUT("Input & Devices"),
    VIDEO("Video & Snapdragon X Elite"),
    REMOTE("Remote Desktop & Clipboard"),
    INTEGRATIONS("OdinDeck & Integrations")
}

@Composable
fun SettingsModal(
    prefs: DesktopPreferences,
    devices: ConnectedDevicesState,
    onUpdatePrefs: (DesktopPreferences) -> Unit,
    onResetTabDefaults: (SettingsTab) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(SettingsTab.DISPLAY) }
    var savedPulse by remember { mutableStateOf(false) }
    var isInitialEmission by remember { mutableStateOf(true) }

    LaunchedEffect(prefs) {
        if (isInitialEmission) {
            isInitialEmission = false
            return@LaunchedEffect
        }
        savedPulse = true
        delay(1200)
        savedPulse = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true, dismissOnBackPress = true)
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.92f)
                .widthIn(max = 780.dp)
                .heightIn(max = 560.dp)
                .imePadding()
                .onPreviewKeyEvent {
                    if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { onDismiss(); true } else false
                }
                .nocturneGlass(RoundedCornerShape(18.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Desktop & Stream Settings", style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary)
                    if (savedPulse) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(NocturneColors.StatusOnline.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("Saved", style = MaterialTheme.typography.labelMedium, color = NocturneColors.StatusOnline)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ModalButton("Reset Tab to Snapdragon Defaults", NocturneColors.AccentGaming) {
                        onResetTabDefaults(selectedTab)
                    }
                    ModalButton("Close", NocturneColors.TextSecondary, onClick = onDismiss)
                }
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    modifier = Modifier.width(220.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SettingsTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) NocturneColors.CardSurfaceFocused else NocturneColors.CardSurface.copy(alpha = 0.5f))
                                .border(
                                    1.dp,
                                    if (active) NocturneColors.AccentDesktop.copy(alpha = 0.7f) else NocturneColors.HairlineBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(role = Role.Tab) { selectedTab = tab }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary
                            )
                        }
                    }
                }

                key(selectedTab) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(end = 4.dp)
                    ) {
                        when (selectedTab) {
                            SettingsTab.DISPLAY -> DisplaySettingsTab(prefs, onUpdatePrefs)
                            SettingsTab.INPUT -> InputSettingsTab(prefs, devices, onUpdatePrefs)
                            SettingsTab.VIDEO -> VideoSettingsTab(prefs, onUpdatePrefs)
                            SettingsTab.REMOTE -> RemoteDesktopSettingsTab(prefs, onUpdatePrefs)
                            SettingsTab.INTEGRATIONS -> IntegrationsSettingsTab(prefs, onUpdatePrefs)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
