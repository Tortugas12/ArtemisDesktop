package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import dev.tortugas.artemis.desktop.ui.components.FocusWhenActive
import dev.tortugas.artemis.desktop.ui.components.controllerClick
import dev.tortugas.artemis.desktop.ui.components.focusOutline
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

/** The in-stream menu. It wraps and scrolls, so every button can be reached in a small window or with large text. */
@Composable
internal fun CommandIsland(hud: SessionHudState, callbacks: DesktopOverlayCallbacks) {
    val firstButton = remember { FocusRequester() }
    FocusWhenActive(active = true, key = Unit, requester = firstButton)
    Column(
        modifier = Modifier.padding(horizontal = 12.dp).widthIn(max = 1000.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CommandIslandPill(hud, callbacks, firstButton)
        if (hud.quickMenuVisible) QuickCommandsPopover(hud, callbacks)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommandIslandPill(hud: SessionHudState, callbacks: DesktopOverlayCallbacks, firstButton: FocusRequester) {
    val modeTint = if (hud.inputMode == InputMode.DESKTOP_ABSOLUTE) NocturneColors.AccentDesktop else NocturneColors.AccentGaming
    val modeLabel = if (hud.inputMode == InputMode.DESKTOP_ABSOLUTE) "Desktop Mode" else "Gaming Mode"
    val winLabel = if (hud.windowMode == WindowMode.WINDOWED) "Fullscreen" else "Windowed"

    FlowRow(
        modifier = Modifier
            .nocturneGlass(RoundedCornerShape(22.dp), containerColor = NocturneColors.IslandGlass)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("${hud.appName} • ${hud.hostName}", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextSecondary, modifier = Modifier.align(Alignment.CenterVertically))
        IslandButton(modeLabel, DesktopIcons.Mouse, modeTint, Modifier.focusRequester(firstButton)) { callbacks.onToggleInputMode() }
        IslandButton(winLabel, if (hud.windowMode == WindowMode.WINDOWED) DesktopIcons.Fullscreen else DesktopIcons.Windowed, NocturneColors.TextPrimary) { callbacks.onToggleWindowMode() }
        IslandButton("Stats", DesktopIcons.Stats, if (hud.statsHudVisible) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) { callbacks.onToggleStatsHud() }
        IslandButton("Commands", DesktopIcons.Terminal, NocturneColors.AccentGaming) {
            callbacks.onToggleQuickMenu(!hud.quickMenuVisible)
        }
        IslandButton("Disconnect", DesktopIcons.Power, NocturneColors.Danger) {
            callbacks.onDisconnect(quitHostApp = false)
        }
        IslandButton("Close", DesktopIcons.Close, NocturneColors.TextSecondary) { callbacks.onDismissCommandIsland() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCommandsPopover(hud: SessionHudState, callbacks: DesktopOverlayCallbacks) {
    Column(
        modifier = Modifier
            .nocturneGlass(RoundedCornerShape(14.dp), containerColor = NocturneColors.IslandGlass)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ButtonFlow {
            IslandButton("Ctrl+Alt+Del", DesktopIcons.Terminal, NocturneColors.AccentGaming) { callbacks.onSendCtrlAltDel() }
            IslandButton("Win Key", DesktopIcons.Monitor, NocturneColors.AccentDesktop) { callbacks.onSendWinKey() }
            IslandButton("Clipboard -> Host", DesktopIcons.Clipboard, NocturneColors.TextPrimary) { callbacks.onSyncClipboardToHost() }
            IslandButton("Host -> Clipboard", DesktopIcons.Clipboard, NocturneColors.TextPrimary) { callbacks.onSyncClipboardFromHost() }
            IslandButton("Quit Host App", DesktopIcons.Power, NocturneColors.Danger) {
                callbacks.onDisconnect(quitHostApp = true)
            }
        }
        val scaleScopeLabel = if (hud.windowMode == WindowMode.WINDOWED) "Win Scale" else "FS Scale"
        ButtonFlow {
            Text(scaleScopeLabel, style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted, modifier = Modifier.align(Alignment.CenterVertically))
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
            ButtonFlow {
                Text("DPI", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted, modifier = Modifier.align(Alignment.CenterVertically))
                DisplayResolutionCalculator.SUPPORTED_NATIVE_DPI_PERCENTS.forEach { pct ->
                    val active = hud.activeNativeDpiPercent == pct
                    val label = if (pct == 0) "Host" else "${pct}%"
                    IslandButton(label, null, if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) {
                        callbacks.onSetNativeDpiPercent(pct)
                    }
                }
            }
        }
        ButtonFlow {
            Text("Aspect", style = MaterialTheme.typography.labelMedium, color = NocturneColors.TextMuted, modifier = Modifier.align(Alignment.CenterVertically))
            AspectRatioMode.entries.forEach { ratio ->
                val active = hud.aspectRatio == ratio
                IslandButton(ratio.shortLabel, null, if (active) NocturneColors.AccentDesktop else NocturneColors.TextSecondary) {
                    callbacks.onSetAspectRatio(ratio)
                }
            }
        }
        if (hud.serverCommands.isNotEmpty()) {
            ButtonFlow {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonFlow(content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    content = content
)

@Composable
internal fun IslandButton(label: String, icon: ImageVector?, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.35f), shape)
            .focusOutline(interactions, shape)
            .controllerClick(onClick)
            .clickable(interactions, LocalIndication.current, role = Role.Button, onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
