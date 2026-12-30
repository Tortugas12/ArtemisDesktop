package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.DesktopLogBuffer
import dev.tortugas.artemis.desktop.bridge.DesktopLogEntry
import dev.tortugas.artemis.desktop.ui.components.focusOutline
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val LOG_REFRESH_MS = 1000L

/** The log, newest line first, read once a second. */
class LogFeed(val listState: LazyListState) {
    var entries by mutableStateOf(DesktopLogBuffer.snapshot().asReversed())
        private set

    fun refresh() {
        val latest = DesktopLogBuffer.snapshot().asReversed()
        if (latest.firstOrNull()?.id == entries.firstOrNull()?.id) return
        // At the top, keep showing the newest lines; further down, stay on the line being read
        val following = !listState.canScrollBackward
        entries = latest
        if (following) listState.requestScrollToItem(0)
    }

    fun clear() {
        DesktopLogBuffer.clear()
        entries = emptyList()
    }
}

@Composable
fun rememberLogFeed(): LogFeed {
    val listState = rememberLazyListState()
    val feed = remember { LogFeed(listState) }
    LaunchedEffect(feed) {
        while (true) {
            delay(LOG_REFRESH_MS)
            feed.refresh()
        }
    }
    return feed
}

/**
 * The panel takes the focus as one item and scrolls with the keys. The list inside must never hold the focus: its rows
 * cannot be selected, so Compose would build every row, one layout at a time, to look for one that can. With a full log
 * that blocked the app for many seconds.
 */
@Composable
fun LogList(entries: List<DesktopLogEntry>, listState: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    Box(
        modifier = modifier.clip(shape).background(NocturneColors.CanvasInk).border(1.dp, NocturneColors.HairlineBorder, shape)
            .focusOutline(interactions, shape)
            .onKeyEvent { event ->
                val scroll = if (event.type == KeyEventType.KeyDown) scrollFor(event.key, listState) else null
                if (scroll != null) scope.launch { scroll() }
                scroll != null
            }
            .focusable(interactionSource = interactions)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(entries, key = { it.id }) { entry -> LogRow(entry, fmt) }
        }
    }
}

/** What a key does to the list, or null to let the key move the focus on, as Up does at the top and Down at the end. */
private fun scrollFor(key: Key, state: LazyListState): (suspend () -> Unit)? {
    val page = state.layoutInfo.viewportSize.height * 0.9f
    val line = state.layoutInfo.visibleItemsInfo.firstOrNull()?.let { (it.size + state.layoutInfo.mainAxisItemSpacing) * 3f } ?: return null
    return when (key) {
        Key.DirectionUp -> if (state.canScrollBackward) ({ state.scrollBy(-line) }) else null
        Key.DirectionDown -> if (state.canScrollForward) ({ state.scrollBy(line) }) else null
        Key.PageUp -> ({ state.scrollBy(-page) })
        Key.PageDown -> ({ state.scrollBy(page) })
        Key.MoveHome -> ({ state.scrollToItem(0) })
        Key.MoveEnd -> ({ state.scrollToItem((state.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) })
        else -> null
    }
}

@Composable
private fun LogRow(entry: DesktopLogEntry, fmt: SimpleDateFormat) {
    val badgeColor = when (entry.level) {
        "SEVERE" -> NocturneColors.Danger
        "WARNING" -> NocturneColors.AccentGaming
        else -> NocturneColors.AccentDesktop
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Text(fmt.format(Date(entry.timestampMs)), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = NocturneColors.TextMuted)
        Text(entry.level.take(4), style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = badgeColor)
        Text(entry.message, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = NocturneColors.TextPrimary)
    }
}
