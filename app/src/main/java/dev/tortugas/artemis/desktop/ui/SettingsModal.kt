package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.ui.components.focusOutline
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

@OptIn(ExperimentalLayoutApi::class)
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

    var shownPrefs by remember { mutableStateOf(prefs) }
    LaunchedEffect(prefs) {
        if (prefs == shownPrefs) return@LaunchedEffect
        shownPrefs = prefs
        savedPulse = true
        delay(1200)
        savedPulse = false
    }

    ModalScrim(onDismiss = onDismiss) {
        BoxWithConstraints(modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth().heightIn(max = 560.dp).nocturneGlass(RoundedCornerShape(18.dp)).padding(20.dp)) {
            // Beside each other when there is room for both, otherwise the tabs go on top and everything scrolls together
            val sideBySide = maxWidth / LocalDensity.current.fontScale >= 460.dp
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ModalHeader(if (savedPulse) "Desktop & Stream Settings • Saved" else "Desktop & Stream Settings", onDismiss)
                val tabs: @Composable () -> Unit = { SettingsTab.entries.forEach { tab -> TabButton(tab, tab == selectedTab, sideBySide) { selectedTab = tab } } }
                val body: @Composable () -> Unit = {
                    when (selectedTab) {
                        SettingsTab.DISPLAY -> DisplaySettingsTab(prefs, onUpdatePrefs)
                        SettingsTab.INPUT -> InputSettingsTab(prefs, devices, onUpdatePrefs)
                        SettingsTab.VIDEO -> VideoSettingsTab(prefs, onUpdatePrefs)
                        SettingsTab.REMOTE -> RemoteDesktopSettingsTab(prefs, onUpdatePrefs)
                        SettingsTab.INTEGRATIONS -> IntegrationsSettingsTab(prefs, onUpdatePrefs)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    ModalButton("Reset Tab to Snapdragon Defaults", NocturneColors.AccentGaming) { onResetTabDefaults(selectedTab) }
                }
                if (sideBySide) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(
                            modifier = Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) { tabs() }
                        key(selectedTab) {
                            Column(modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 4.dp)) { body() }
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tabs() }
                        Spacer(modifier = Modifier.height(14.dp))
                        body()
                    }
                }
            }
        }
    }
}

@Composable
private fun TabButton(tab: SettingsTab, active: Boolean, fullWidth: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(shape)
            .background(if (active) NocturneColors.CardSurfaceFocused else NocturneColors.CardSurface.copy(alpha = 0.5f))
            .border(1.dp, if (active) NocturneColors.AccentDesktop.copy(alpha = 0.7f) else NocturneColors.HairlineBorder, shape)
            .focusOutline(interactions, shape)
            .selectable(active, interactions, LocalIndication.current, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(tab.title, style = MaterialTheme.typography.titleSmall, color = if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary)
    }
}
