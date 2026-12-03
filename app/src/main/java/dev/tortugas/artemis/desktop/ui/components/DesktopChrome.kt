package dev.tortugas.artemis.desktop.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopError
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

fun Modifier.onSecondaryClick(onRightClick: () -> Unit): Modifier = pointerInput(onRightClick) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                event.changes.forEach { it.consume() }
                onRightClick()
            }
        }
    }
}

@Composable
fun AmbientHeroBackdrop(modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(NocturneColors.CanvasInk)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 0f || size.maxDimension <= 0f) return@Canvas
            val amberRadius = (size.maxDimension * 0.45f).coerceAtLeast(1f)
            val cyanRadius = (size.maxDimension * 0.48f).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(NocturneColors.AmbientGlowAmber, Color.Transparent),
                    Offset(size.width * 0.14f, size.height * 0.12f),
                    amberRadius
                ),
                center = Offset(size.width * 0.14f, size.height * 0.12f),
                radius = amberRadius
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(NocturneColors.AmbientGlowCyan, Color.Transparent),
                    Offset(size.width * 0.88f, size.height * 0.2f),
                    cyanRadius
                ),
                center = Offset(size.width * 0.88f, size.height * 0.2f),
                radius = cyanRadius
            )
        }
    }
}

@Composable
fun PosterAppCard(
    app: AppEntry, resolvedMode: InputMode, gamepadActive: Boolean,
    onLaunchDefault: () -> Unit, onLaunchDesktop: () -> Unit, onLaunchWindowed: () -> Unit, onOpenContextMenu: () -> Unit,
    modifier: Modifier = Modifier,
    onCycleMode: () -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val highlighted = hovered || focused
    val scale by animateFloatAsState(if (highlighted) 1.035f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "cardScale")
    val accent = if (resolvedMode == InputMode.DESKTOP_ABSOLUTE) NocturneColors.AccentDesktop else NocturneColors.AccentGaming
    val borderColor = when {
        focused && gamepadActive -> NocturneColors.AccentGaming
        highlighted -> accent.copy(alpha = 0.8f)
        else -> NocturneColors.HairlineBorder
    }

    Column(
        modifier = modifier.scale(scale).clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) NocturneColors.CardSurfaceFocused else NocturneColors.CardSurface)
            .border(if (highlighted) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .hoverable(interactionSource).focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.repeatCount == 0) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_BUTTON_X -> { onCycleMode(); true }
                        android.view.KeyEvent.KEYCODE_BUTTON_Y -> { onOpenContextMenu(); true }
                        else -> false
                    }
                } else false
            }
            .onSecondaryClick(onOpenContextMenu).clickable(onClick = onLaunchDefault).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            QuickActionPill(if (resolvedMode == InputMode.DESKTOP_ABSOLUTE) "Desktop" else "Gaming", accent, onClick = onLaunchDefault)
            if (app.isRunning) QuickActionPill("Running", NocturneColors.StatusOnline, onClick = onLaunchDefault)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(app.name, style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        AnimatedVisibility(visible = hovered && !gamepadActive) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                QuickActionPill("Launch", accent, onClick = onLaunchDefault)
                QuickActionPill("Desktop", NocturneColors.AccentDesktop, onClick = onLaunchDesktop)
                QuickActionPill("Windowed", NocturneColors.TextSecondary, onClick = onLaunchWindowed)
                Spacer(modifier = Modifier.weight(1f))
                Icon(DesktopIcons.More, contentDescription = "Options", tint = NocturneColors.TextSecondary, modifier = Modifier.size(20.dp).clickable(onClick = onOpenContextMenu))
            }
        }
    }
}

@Composable
fun QuickActionPill(label: String, tint: Color, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha = 0.15f)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
fun DesktopErrorBanner(error: DesktopError, onRetry: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().nocturneGlass(RoundedCornerShape(12.dp), borderColor = NocturneColors.Danger.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(error.userMessage, style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextPrimary, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionPill("Retry", NocturneColors.AccentDesktop, onClick = onRetry)
            QuickActionPill("Dismiss", NocturneColors.TextSecondary, onClick = onDismiss)
        }
    }
}

@Composable
fun DesktopEmptyState(title: String, subtitle: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.nocturneGlass(RoundedCornerShape(16.dp)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(DesktopIcons.Monitor, contentDescription = null, tint = NocturneColors.AccentDesktop, modifier = Modifier.size(34.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = NocturneColors.TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        QuickActionPill(actionLabel, NocturneColors.AccentDesktop, onClick = onAction)
    }
}
