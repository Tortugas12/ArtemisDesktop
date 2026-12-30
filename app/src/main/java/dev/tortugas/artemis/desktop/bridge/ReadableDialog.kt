package dev.tortugas.artemis.desktop.bridge

import android.app.AlertDialog
import android.content.DialogInterface

/** The system tints dialog buttons with the wallpaper colour, which can be almost invisible on the dark dialog. */
internal fun AlertDialog.Builder.showReadable(): AlertDialog = show().apply {
    listOf(DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE).forEach { getButton(it)?.setTextColor(DIALOG_BUTTON_COLOR) }
}

private const val DIALOG_BUTTON_COLOR = 0xFF22D3EE.toInt()
