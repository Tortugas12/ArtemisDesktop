package dev.tortugas.artemis.desktop.bridge

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.limelight.KeyboardAccessibilityService

object SystemKeyCaptureHelper {
    fun isKeyboardServiceEnabled(context: Context): Boolean {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val component = ComponentName(context, KeyboardAccessibilityService::class.java)
        val full = component.flattenToString()
        val shortName = component.flattenToShortString()
        val classSuffix = "/${KeyboardAccessibilityService::class.java.name}"
        return raw.split(':').any { entry ->
            val trimmed = entry.trim()
            trimmed.equals(full, ignoreCase = true) ||
                trimmed.equals(shortName, ignoreCase = true) ||
                trimmed.endsWith(classSuffix, ignoreCase = true)
        }
    }

    fun isKeyboardServiceConnected(): Boolean = KeyboardAccessibilityService.isServiceConnected

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
