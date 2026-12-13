package dev.tortugas.artemis.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.DesktopOverlayCallbacks
import dev.tortugas.artemis.desktop.domain.AspectRatioMode
import dev.tortugas.artemis.desktop.domain.DesktopScalingStrategy
import dev.tortugas.artemis.desktop.domain.DisplayResolutionCalculator
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.SessionHudState
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.components.DesktopIcons
import dev.tortugas.artemis.desktop.ui.theme.ArtemisDesktopTheme
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass
import kotlinx.coroutines.flow.StateFlow

@Composable
fun SessionOverlayRoot(
    hudFlow: StateFlow<SessionHudState>,
    callbacks: DesktopOverlayCallbacks
) {
    val hud by hudFlow.collectAsState()
    ArtemisDesktopTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent {
                    if (hud.commandIslandVisible && it.type == KeyEventType.KeyDown &&
                        (it.key == Key.Escape || it.key == Key.ButtonB)
                    ) {
                        callbacks.onDismissCommandIsland()
                        true
                    } else {
                        false
                    }
                }
        ) {
            AnimatedVisibility(
                visible = hud.commandIslandVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommandIslandPill(hud, callbacks)
                    if (hud.quickMenuVisible) {
                        QuickCommandsPopover(hud, callbacks)
                    }
                }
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
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                        .nocturneGlass(RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Window resized to ${w}x${h}", style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextPrimary)
                    IslandButton("Save ${w}x${h} for Next Launch", null, NocturneColors.AccentDesktop) {
                        callbacks.onAcceptResizeToWindow(w, h)
                    }
                    IslandButton("Dismiss", DesktopIcons.Close, NocturneColors.TextSecondary, callbacks::onDismissResizePrompt)
                }
            }
        }
    }
}

@Composable
fun CommandIslandPill(hud: SessionHudState, callbacks: DesktopOverlayCallbacks) {
    val modeTint = if (hud.inputMode == InputMode.DESKTOP_ABSOLUTE) NocturneColors.AccentDesktop else NocturneColors.AccentGaming
    val modeLabel = if (hud.inputMode == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode"
    val winLabel = if (hud.windowMode == WindowMode.WINDOWED) "Fullscreen" else "Windowed"

    Row(
        modifier = Modifier
            .nocturneGlass(RoundedCornerShape(22.dp), containerColor = NocturneColors.IslandGlass)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${hud.appName} • ${hud.hostName}", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextSecondary)
        IslandButton(modeLabel, DesktopIcons.Mouse, modeTint, callbacks::onToggleInputMode)
        IslandButton(winLabel, if (hud.windowMode == WindowMode.WINDOWED) DesktopIcons.Fullscreen else DesktopIcons.Windowed, NocturneColors.TextPrimary, callbacks::onToggleWindowMode)
        IslandButton("Stats", DesktopIcons.Stats, if (hud.statsHudVisible) NocturneColors.AccentDesktop else NocturneColors.TextSecondary, callbacks::onToggleStatsHud)
        IslandButton("Commands", DesktopIcons.Terminal, NocturneColors.AccentGaming) {
            callbacks.onToggleQuickMenu(!hud.quickMenuVisible)
        }
        IslandButton("Disconnect", DesktopIcons.Power, NocturneColors.Danger) {
            callbacks.onDisconnect(quitHostApp = false)
        }
        IslandButton("Close", DesktopIcons.Close, NocturneColors.TextSecondary, callbacks::onDismissCommandIsland)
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
        Text("${hud.stats.codecLabel} • ${hud.stats.resolutionLabel} ($scaleTag • ${hud.aspectRatio.shortLabel})", style = MaterialTheme.typography.labelMedium, color = NocturneColors.AccentDesktop)
        Text("${hud.stats.fps} FPS • Decode ${"%.1f".format(hud.stats.decodeLatencyMs)} ms", style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextPrimary)
        Text("Input: ${hud.activeInputSource.name} • Pads: ${hud.connectedGamepadCount}", style = MaterialTheme.typography.bodySmall, color = NocturneColors.TextSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickCommandsPopover(hud: SessionHudState, callbacks: DesktopOverlayCallbacks) {
    Column(
        modifier = Modifier
            .nocturneGlass(RoundedCornerShape(14.dp), containerColor = NocturneColors.IslandGlass)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IslandButton("Ctrl+Alt+Del", DesktopIcons.Terminal, NocturneColors.AccentGaming, callbacks::onSendCtrlAltDel)
            IslandButton("Win Key", DesktopIcons.Monitor, NocturneColors.AccentDesktop, callbacks::onSendWinKey)
            IslandButton("Clipboard -> Host", DesktopIcons.Clipboard, NocturneColors.TextPrimary, callbacks::onSyncClipboardToHost)
            IslandButton("Host -> Clipboard", DesktopIcons.Clipboard, NocturneColors.TextPrimary, callbacks::onSyncClipboardFromHost)
            IslandButton("Quit Host App", DesktopIcons.Power, NocturneColors.Danger) {
                callbacks.onDisconnect(quitHostApp = true)
            }
        }
        val scaleScopeLabel = if (hud.windowMode == WindowMode.WINDOWED) "Win Scale" else "FS Scale"
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(scaleScopeLabel, style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted)
            val dpiActive = hud.activeScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI
            IslandButton("Vibepollo DPI", null, if (dpiActive) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) {
                callbacks.onSetScalingProfile(DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI, hud.activeIntegerScale)
            }
            DisplayResolutionCalculator.SUPPORTED_INTEGER_SCALES.forEach { factor ->
                val active = !dpiActive && hud.activeIntegerScale == factor
                IslandButton("${factor}x", null, if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) {
                    callbacks.onSetScalingProfile(DesktopScalingStrategy.INTEGER_SCALING, factor)
                }
            }
        }
        if (hud.activeScalingStrategy == DesktopScalingStrategy.VIBEPOLLO_NATIVE_DPI) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("DPI", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted)
                DisplayResolutionCalculator.SUPPORTED_NATIVE_DPI_PERCENTS.forEach { pct ->
                    val active = hud.activeNativeDpiPercent == pct
                    val label = if (pct == 0) "Host" else "${pct}%"
                    IslandButton(label, null, if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) {
                        callbacks.onSetNativeDpiPercent(pct)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Aspect", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted)
            AspectRatioMode.entries.forEach { ratio ->
                val active = hud.aspectRatio == ratio
                IslandButton(ratio.shortLabel, null, if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) {
                    callbacks.onSetAspectRatio(ratio)
                }
            }
        }
        if (hud.serverCommands.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                hud.serverCommands.forEach { cmd ->
                    IslandButton(cmd.name, DesktopIcons.Play, NocturneColors.AccentDesktop) {
                        cmd.id.toIntOrNull()?.let(callbacks::onExecServerCommand)
                    }
                }
            }
        }
        hud.lastClipboardSyncSummary?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = NocturneColors.StatusOnline)
        }
    }
}

@Composable
private fun IslandButton(label: String, icon: ImageVector?, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(it, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
