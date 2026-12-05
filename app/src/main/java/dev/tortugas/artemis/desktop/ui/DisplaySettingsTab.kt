package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.DesktopWindowController
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors

@Composable
fun DisplaySettingsTab(prefs: DesktopPreferences, onUpdate: (DesktopPreferences) -> Unit) {
    val context = LocalContext.current
    val probe = remember { DesktopWindowController.detectBestDisplayMode(context) }
    val desktopOut = DisplayResolutionCalculator.compute(
        preset = prefs.displayPreset,
        aspectRatio = prefs.aspectRatio,
        desktopUiScalePercent = prefs.desktopUiScalePercent,
        inputMode = InputMode.DESKTOP_ABSOLUTE,
        panelWidth = probe.width,
        panelHeight = probe.height
    )
    val gamingOut = DisplayResolutionCalculator.compute(
        preset = prefs.displayPreset,
        aspectRatio = prefs.aspectRatio,
        desktopUiScalePercent = prefs.desktopUiScalePercent,
        inputMode = InputMode.GAMING_CAPTURED,
        panelWidth = probe.width,
        panelHeight = probe.height
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingChipGroup("Window Mode", WindowMode.entries, prefs.windowMode, {
            when (it) {
                WindowMode.WINDOWED -> "Windowed"
                WindowMode.BORDERLESS_FULLSCREEN -> "Borderless"
                WindowMode.EXCLUSIVE_FULLSCREEN -> "Fullscreen"
            }
        }) { onUpdate(prefs.copy(windowMode = it)) }

        SettingSwitchRow(
            "Use Vibepollo / Apollo Virtual Display",
            "Matches laptop or external monitor resolution and refresh rate automatically",
            prefs.useVirtualDisplay
        ) { onUpdate(prefs.copy(useVirtualDisplay = it)) }

        SettingSwitchRow(
            "Auto-adjust resolution on window resize",
            "Resizes Virtual Display to match window bounds (with UI Scale & Aspect Ratio) after dragging",
            prefs.autoResizeOnWindowChange
        ) { onUpdate(prefs.copy(autoResizeOnWindowChange = it)) }

        SettingChipGroup("Resolution Preset", DisplayPreset.entries, prefs.displayPreset, { it.label }) {
            onUpdate(prefs.copy(displayPreset = it))
        }

        SettingChipGroup(
            "Desktop UI Scale (Desktop Mode Only)",
            DisplayResolutionCalculator.SUPPORTED_UI_SCALES,
            prefs.desktopUiScalePercent,
            { "${it}%" }
        ) { onUpdate(prefs.copy(desktopUiScalePercent = it)) }

        SettingChipGroup("Aspect Ratio", AspectRatioMode.entries, prefs.aspectRatio, { it.label }) {
            onUpdate(prefs.copy(aspectRatio = it))
        }

        SettingChipGroup("Refresh Rate", listOf(0, 60, 120), prefs.preferredRefreshRate, { if (it == 0) "Auto" else "${it} Hz" }) {
            onUpdate(prefs.copy(preferredRefreshRate = it))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(NocturneColors.CardSurface)
                .border(1.dp, NocturneColors.HairlineBorder, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Effective Virtual Display Output", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
                Text(
                    "Desktop Mode: ${desktopOut.label} (${desktopOut.appliedUiScalePercent}% • ${prefs.aspectRatio.shortLabel})",
                    style = MaterialTheme.typography.bodySmall,
                    color = NocturneColors.AccentDesktop
                )
                Text(
                    "Gaming Mode: ${gamingOut.label} (100% preset • ${prefs.aspectRatio.shortLabel})",
                    style = MaterialTheme.typography.bodySmall,
                    color = NocturneColors.AccentGaming
                )
            }
        }
    }
}
