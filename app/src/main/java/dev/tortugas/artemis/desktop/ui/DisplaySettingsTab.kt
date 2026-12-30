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
import dev.tortugas.artemis.desktop.bridge.StreamLauncher
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DisplayPreset
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors

@Composable
fun DisplaySettingsTab(prefs: DesktopPreferences, onUpdate: (DesktopPreferences) -> Unit) {
    val context = LocalContext.current
    val probe = remember { DesktopWindowController.detectBestDisplayMode(context) }
    val fullscreenOut = DisplayResolutionCalculator.compute(
        preset = prefs.displayPreset, aspectRatio = prefs.aspectRatio,
        scalingStrategy = prefs.fullscreenScalingStrategy, integerScale = prefs.fullscreenIntegerScale,
        inputMode = InputMode.DESKTOP_ABSOLUTE, panelWidth = probe.width, panelHeight = probe.height
    )
    // With auto-adjust on, the stream takes the size of the window it opens in
    val windowSize = if (prefs.autoResizeOnWindowChange) StreamLauncher.newWindowSize(context, null) else null
    val windowedPreset = if (windowSize != null && prefs.displayPreset == DisplayPreset.AUTO_MATCH_DISPLAY) DisplayPreset.MATCH_WINDOW_SIZE else prefs.displayPreset
    val windowedOut = DisplayResolutionCalculator.compute(
        windowWidth = windowSize?.first, windowHeight = windowSize?.second,
        preset = windowedPreset, aspectRatio = prefs.aspectRatio,
        scalingStrategy = prefs.windowedScalingStrategy, integerScale = prefs.windowedIntegerScale,
        inputMode = InputMode.DESKTOP_ABSOLUTE, panelWidth = probe.width, panelHeight = probe.height
    )
    val gamingOut = DisplayResolutionCalculator.compute(
        preset = prefs.displayPreset, aspectRatio = prefs.aspectRatio,
        scalingStrategy = DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, integerScale = 1,
        inputMode = InputMode.GAMING_CAPTURED, panelWidth = probe.width, panelHeight = probe.height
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
            "Resizes Virtual Display to match window bounds (with active scaling & aspect ratio) after dragging",
            prefs.autoResizeOnWindowChange
        ) { onUpdate(prefs.copy(autoResizeOnWindowChange = it)) }

        SettingChipGroup("Resolution Preset", DisplayPreset.entries, prefs.displayPreset, { it.label }) {
            onUpdate(prefs.copy(displayPreset = it))
        }

        SettingChipGroup("Aspect Ratio", AspectRatioMode.entries, prefs.aspectRatio, { it.label }) {
            onUpdate(prefs.copy(aspectRatio = it))
        }

        ScalingProfileBlock(
            title = "Fullscreen Desktop Scaling",
            strategy = prefs.fullscreenScalingStrategy,
            integerScale = prefs.fullscreenIntegerScale,
            nativeDpiPercent = prefs.fullscreenNativeDpiPercent,
            onStrategyChange = { onUpdate(prefs.copy(fullscreenScalingStrategy = it)) },
            onIntegerScaleChange = { onUpdate(prefs.copy(fullscreenIntegerScale = it)) },
            onNativeDpiChange = { onUpdate(prefs.copy(fullscreenNativeDpiPercent = it)) }
        )

        ScalingProfileBlock(
            title = "Windowed Desktop Scaling",
            strategy = prefs.windowedScalingStrategy,
            integerScale = prefs.windowedIntegerScale,
            nativeDpiPercent = prefs.windowedNativeDpiPercent,
            onStrategyChange = { onUpdate(prefs.copy(windowedScalingStrategy = it)) },
            onIntegerScaleChange = { onUpdate(prefs.copy(windowedIntegerScale = it)) },
            onNativeDpiChange = { onUpdate(prefs.copy(windowedNativeDpiPercent = it)) }
        )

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
                val fsDpiNote = if (prefs.fullscreenScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
                    if (prefs.fullscreenNativeDpiPercent > 0) "1:1 • ${prefs.fullscreenNativeDpiPercent}% DPI" else "1:1 • Host DPI"
                } else fullscreenOut.scaleBadge
                val winDpiNote = if (prefs.windowedScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
                    if (prefs.windowedNativeDpiPercent > 0) "1:1 • ${prefs.windowedNativeDpiPercent}% DPI" else "1:1 • Host DPI"
                } else windowedOut.scaleBadge
                Text("Effective Virtual Display Output", style = MaterialTheme.typography.titleSmall, color = NocturneColors.TextPrimary)
                Text("Fullscreen Desktop: ${fullscreenOut.label} ($fsDpiNote • ${prefs.aspectRatio.shortLabel})", style = MaterialTheme.typography.bodySmall, color = NocturneColors.AccentDesktop)
                Text("Windowed Desktop${if (windowSize != null) " (new window)" else ""}: about ${windowedOut.label} ($winDpiNote • ${prefs.aspectRatio.shortLabel})", style = MaterialTheme.typography.bodySmall, color = NocturneColors.AccentDesktop)
                Text("Gaming Mode: ${gamingOut.label} (1:1 preset • ${prefs.aspectRatio.shortLabel})", style = MaterialTheme.typography.bodySmall, color = NocturneColors.AccentGaming)
            }
        }
    }
}

@Composable
private fun ScalingProfileBlock(
    title: String,
    strategy: DesktopScalingStrategy,
    integerScale: Int,
    nativeDpiPercent: Int,
    onStrategyChange: (DesktopScalingStrategy) -> Unit,
    onIntegerScaleChange: (Int) -> Unit,
    onNativeDpiChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingChipGroup(title, DesktopScalingStrategy.entries, strategy, { it.label }, onStrategyChange)
        if (strategy == DesktopScalingStrategy.INTEGER_SCALING) {
            SettingChipGroup(
                label = "$title Ratio",
                options = DisplayResolutionCalculator.SUPPORTED_INTEGER_SCALES,
                selected = integerScale,
                titleFor = { "${it}x (${it * 100}%)" },
                onSelect = onIntegerScaleChange
            )
        } else {
            SettingChipGroup(
                label = "$title (Vibepollo SetDpi Command)",
                options = DisplayResolutionCalculator.SUPPORTED_NATIVE_DPI_PERCENTS,
                selected = nativeDpiPercent,
                titleFor = { if (it == 0) "Host Default" else "${it}%" },
                onSelect = onNativeDpiChange
            )
        }
    }
}
