package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.ui.components.DesktopIcons
import dev.tortugas.artemis.desktop.ui.components.focusOutline
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import dev.tortugas.artemis.desktop.ui.theme.nocturneGlass

/** A dialog over the library. Clicking outside closes it; keyboard and controller focus moves into it and stays there. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ModalScrim(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val dialog = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        dialog.requestFocus()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.focusRequester(dialog).focusProperties { exit = { FocusRequester.Cancel } }.focusGroup()
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            content()
        }
    }
}

/** The card inside a dialog. It gets narrower and scrolls when the window is small or the text is large. */
@Composable
fun ModalCard(maxWidth: Dp, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth().nocturneGlass(RoundedCornerShape(18.dp))
        .verticalScroll(rememberScrollState()).padding(22.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    content = content
)

@Composable
fun ModalHeader(title: String, onDismiss: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = NocturneColors.TextPrimary, modifier = Modifier.weight(1f))
        ModalCloseIcon(onDismiss)
    }
}

@Composable
fun ModalCloseIcon(onDismiss: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    Icon(
        imageVector = DesktopIcons.Close, contentDescription = "Close", tint = NocturneColors.TextSecondary,
        modifier = Modifier.clip(CircleShape).focusOutline(interactions, CircleShape)
            .clickable(interactions, LocalIndication.current, role = Role.Button, onClick = onDismiss).size(34.dp).padding(7.dp)
    )
}

@Composable
fun ModalButton(label: String, accent: Color, enabled: Boolean = true, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(accent.copy(alpha = if (enabled) 0.2f else 0.08f))
            .border(1.dp, accent.copy(alpha = if (enabled) 0.55f else 0.2f), shape)
            .focusOutline(interactions, shape)
            .clickable(interactions, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = if (enabled) accent else NocturneColors.TextMuted)
    }
}
