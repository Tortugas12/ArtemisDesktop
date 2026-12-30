package dev.tortugas.artemis.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.DesktopOverlayCallbacks
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.SessionHudState
import dev.tortugas.artemis.desktop.ui.components.DesktopIcons
import dev.tortugas.artemis.desktop.ui.theme.ArtemisDesktopTheme
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionOverlayRoot(
    hudFlow: StateFlow<SessionHudState>,
    callbacks: DesktopOverlayCallbacks
) {
    val hud by hudFlow.collectAsState()
    ArtemisDesktopTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = hud.commandIslandVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
            ) {
                CommandIsland(hud, callbacks)
            }

            AnimatedVisibility(
                visible = hud.statsHudVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
            ) {
                StatsHudOverlay(hud)
            }

            AnimatedVisibility(
                visible = !hud.statusBanner.isNullOrBlank(),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (hud.resizePromptSize != null) 78.dp else 24.dp)
            ) {
                Text(
                    text = hud.statusBanner.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = NocturneColors.TextPrimary,
                    modifier = Modifier
                        .nocturneGlass(RoundedCornerShape(20.dp), containerColor = NocturneColors.IslandGlass)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }

            hud.resizePromptSize?.let { (w, h) ->
                FlowRow(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                        .nocturneGlass(RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Window resized to ${w}x${h}", style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextPrimary, modifier = Modifier.align(Alignment.CenterVertically))
                    IslandButton("Resize Now", null, NocturneColors.AccentGaming) { callbacks.onResizeNow(w, h) }
                    IslandButton("Save for Next Launch", null, NocturneColors.AccentDesktop) { callbacks.onSaveSizeForNextLaunch(w, h) }
                    IslandButton("Dismiss", DesktopIcons.Close, NocturneColors.TextSecondary) { callbacks.onDismissResizePrompt() }
                }
            }
        }
    }
}

@Composable
fun StatsHudOverlay(hud: SessionHudState) {
    Column(
        modifier = Modifier
            .nocturneGlass(RoundedCornerShape(12.dp), containerColor = NocturneColors.IslandGlass)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val scaleTag = when {
            hud.inputMode != InputMode.DESKTOP_ABSOLUTE -> "1:1"
            hud.activeScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI -> {
                if (hud.activeNativeDpiPercent > 0) "1:1 • ${hud.activeNativeDpiPercent}% DPI" else "1:1 DPI"
            }
            else -> "${hud.activeIntegerScale}x"
        }
        Text("${hud.stats.codecLabel.ifBlank { "Measuring" }} • ${hud.stats.resolutionLabel} ($scaleTag • ${hud.aspectRatio.shortLabel})", style = MaterialTheme.typography.labelMedium, color = NocturneColors.AccentDesktop)
        Text("${hud.stats.fps} FPS • Decode ${"%.1f".format(hud.stats.decodeLatencyMs)} ms", style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextPrimary)
        Text("Input: ${hud.activeInputSource.name} • Pads: ${hud.connectedGamepadCount}", style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
    }
}
