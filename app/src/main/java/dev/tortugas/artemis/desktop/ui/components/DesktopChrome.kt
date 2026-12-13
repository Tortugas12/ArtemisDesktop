package dev.tortugas.artemis.desktop.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    Box(
        modifier = modifier
            .background(NocturneColors.CanvasInk)
            .drawWithCache {
                val amberCenter = Offset(size.width * 0.14f, size.height * 0.12f)
                val amberRadius = (size.maxDimension * 0.45f).coerceAtLeast(1f)
                val amberBrush = Brush.radialGradient(
                    listOf(NocturneColors.AmbientGlowAmber, Color.Transparent),
                    amberCenter,
                    amberRadius
                )
                val cyanCenter = Offset(size.width * 0.88f, size.height * 0.2f)
                val cyanRadius = (size.maxDimension * 0.48f).coerceAtLeast(1f)
                val cyanBrush = Brush.radialGradient(
                    listOf(NocturneColors.AmbientGlowCyan, Color.Transparent),
                    cyanCenter,
                    cyanRadius
                )
                onDrawBehind {
                    if (size.minDimension <= 0f || size.maxDimension <= 0f) return@onDrawBehind
                    drawCircle(brush = amberBrush, center = amberCenter, radius = amberRadius)
                    drawCircle(brush = cyanBrush, center = cyanCenter, radius = cyanRadius)
                }
            }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterAppCard(
    app: AppEntry,
    resolvedMode: InputMode,
    isRunning: Boolean,
    isSelected: Boolean,
    @Suppress("UNUSED_PARAMETER") gamepadActive: Boolean,
    onSelect: () -> Unit,
    onLaunchDefault: () -> Unit,
    modifier: Modifier = Modifier,
    onCycleMode: () -> Unit = {},
    onInspect: () -> Unit = onSelect
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val highlighted = hovered || focused || isSelected
    val scale by animateFloatAsState(if (hovered || focused) 1.025f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "cardScale")
    val accent = if (resolvedMode == InputMode.DESKTOP_ABSOLUTE) NocturneColors.AccentDesktop else NocturneColors.AccentGaming
    val borderBrush = when {
        isSelected -> Brush.linearGradient(listOf(NocturneColors.CardBorderGlowStart, NocturneColors.CardBorderGlowEnd))
        focused -> Brush.linearGradient(listOf(NocturneColors.AccentGaming, NocturneColors.AccentGaming))
        hovered -> Brush.linearGradient(listOf(accent.copy(alpha = 0.7f), accent.copy(alpha = 0.7f)))
        else -> Brush.linearGradient(listOf(NocturneColors.HairlineBorder, NocturneColors.HairlineBorder))
    }

    Column(
        modifier = modifier
            .height(272.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp))
            .background(if (highlighted) NocturneColors.CardSurfaceFocused else NocturneColors.CardSurface)
            .border(if (isSelected || focused) 2.dp else 1.dp, borderBrush, RoundedCornerShape(18.dp))
            .hoverable(interactionSource)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.repeatCount == 0) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_BUTTON_X -> { onCycleMode(); true }
                        android.view.KeyEvent.KEYCODE_BUTTON_A, android.view.KeyEvent.KEYCODE_ENTER -> { onLaunchDefault(); true }
                        else -> false
                    }
                } else false
            }
            .onSecondaryClick(onInspect)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onSelect,
                onDoubleClick = onLaunchDefault,
                onLongClick = onInspect
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(accent)
                    .clickable(role = Role.Button, onClick = onCycleMode).padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    if (resolvedMode == InputMode.DESKTOP_ABSOLUTE) "Desktop" else "Gaming",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = NocturneColors.CanvasInk
                )
            }
            if (isRunning) {
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .background(NocturneColors.StatusOnline.copy(alpha = 0.16f))
                        .border(1.dp, NocturneColors.StatusOnline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(NocturneColors.StatusOnline))
                    Text("Running", style = MaterialTheme.typography.labelMedium, color = NocturneColors.StatusOnline)
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppArtworkIcons.resolveAppArtwork(app.name, resolvedMode == InputMode.DESKTOP_ABSOLUTE),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(76.dp)
                )
            }
        }

        Text(
            text = app.name,
            style = MaterialTheme.typography.titleMedium,
            color = NocturneColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun QuickActionPill(label: String, tint: Color, onClick: () -> Unit) {
    Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha = 0.15f)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp)) {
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
