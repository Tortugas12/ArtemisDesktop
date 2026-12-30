package dev.tortugas.artemis.desktop.bridge

import android.content.Context
import android.widget.Toast
import androidx.core.content.edit

/** Notices that are worth showing once, not at every launch. */
object SessionNotices {
    private const val FILE = "desktop_session_notices"

    @JvmStatic
    fun showOnce(context: Context, key: String, message: String) {
        val store = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (store.getBoolean(key, false)) return
        store.edit { putBoolean(key, true) }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
