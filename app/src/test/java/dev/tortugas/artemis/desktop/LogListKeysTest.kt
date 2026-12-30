package dev.tortugas.artemis.desktop

import android.os.Looper
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.DesktopLogEntry
import dev.tortugas.artemis.desktop.ui.LogList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Real key events into the real list, with a full log and a button above it, as in the Logs window. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LogListKeysTest {
    private val state = LazyListState()
    private val button = FocusRequester()
    private var buttonFocused = false
    private lateinit var activity: ComponentActivity

    /** Counts how often rows are read, which is how much of the list Compose built. */
    private class CountingList(private val rows: List<DesktopLogEntry>) : AbstractList<DesktopLogEntry>() {
        var reads = 0
        override val size get() = rows.size
        override fun get(index: Int): DesktopLogEntry { reads++; return rows[index] }
    }

    private val rows = CountingList(List(1000) { DesktopLogEntry(it.toLong(), "INFO", "line $it", it.toLong()) })

    @Before
    fun show() {
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            Column {
                Box(Modifier.size(40.dp).focusRequester(button).onFocusChanged { buttonFocused = it.isFocused }.focusable())
                LogList(rows, state, Modifier.size(400.dp, 300.dp))
            }
        }
        settle()
        activity.window.decorView.findFocusableCompose()?.requestFocus()
        button.requestFocus()
        settle()
        assertTrue("the button starts with the focus", buttonFocused)
    }

    private fun View.findFocusableCompose(): View? =
        (this as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { g.getChildAt(it).findFocusableCompose() } }
            ?: takeIf { it.isFocusable }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))

    private fun press(code: Int) {
        rows.reads = 0
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        settle()
        assertTrue("key $code read ${rows.reads} rows", rows.reads < 300)
    }

    @Test
    fun `keys scroll the log and never build the whole list`() {
        press(KeyEvent.KEYCODE_DPAD_DOWN) // from the button into the log
        assertEquals(false, buttonFocused)
        assertEquals(0, state.firstVisibleItemIndex)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        val afterDown = state.firstVisibleItemIndex
        assertTrue("Down scrolls", afterDown > 0)
        press(KeyEvent.KEYCODE_PAGE_DOWN)
        assertTrue("Page Down goes further", state.firstVisibleItemIndex > afterDown + 3)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_MOVE_END)
        assertTrue("End shows the oldest line", !state.canScrollForward)
        press(KeyEvent.KEYCODE_DPAD_DOWN) // nothing further down: must not search the list
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_MOVE_HOME)
        assertEquals(0, state.firstVisibleItemIndex)
    }

    @Test
    fun `Tab and Up leave the log`() {
        press(KeyEvent.KEYCODE_TAB)
        assertEquals(false, buttonFocused)
        press(KeyEvent.KEYCODE_TAB)
        assertTrue("Tab goes on to the button", buttonFocused)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_UP) // already at the newest line
        assertTrue("Up at the top goes back to the button", buttonFocused)
    }
}
