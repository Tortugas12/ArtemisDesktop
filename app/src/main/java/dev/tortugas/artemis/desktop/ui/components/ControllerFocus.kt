package dev.tortugas.artemis.desktop.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import com.limelight.LimeLog
import dev.tortugas.artemis.desktop.ui.theme.NocturneColors

/** Lets the A button press this control. A release whose press happened elsewhere is left for whoever saw that press. */
@Composable
fun Modifier.controllerClick(onClick: () -> Unit): Modifier {
    var pressed by remember { mutableStateOf(false) }
    return onKeyEvent { event ->
        val key = event.nativeKeyEvent
        if (key.keyCode != KeyEvent.KEYCODE_BUTTON_A) return@onKeyEvent false
        if (key.action == KeyEvent.ACTION_DOWN) {
            if (key.repeatCount == 0) pressed = true
            return@onKeyEvent pressed
        }
        val clicked = pressed
        pressed = false
        if (clicked && !key.isCanceled) onClick()
        clicked
    }
}

/** A bright outline while the keyboard or controller is on this control. */
@Composable
fun Modifier.focusOutline(interactions: InteractionSource, shape: Shape): Modifier {
    val focused by interactions.collectIsFocusedAsState()
    return if (focused) border(2.dp, NocturneColors.TextPrimary, shape) else this
}

/** Moves the focus to [requester] when [active] turns true, or when [key] changes while it is. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FocusWhenActive(active: Boolean, key: Any?, requester: FocusRequester) {
    val inputModes = LocalInputModeManager.current
    LaunchedEffect(active, key) {
        if (!active) return@LaunchedEffect
        withFrameNanos { }
        inputModes.requestInputMode(InputMode.Keyboard)
        try {
            requester.requestFocus()
        } catch (ex: IllegalStateException) {
            LimeLog.warning("Nothing to focus yet: ${ex.message}")
        }
    }
}
