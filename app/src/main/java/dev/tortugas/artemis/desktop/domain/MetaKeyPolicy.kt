package dev.tortugas.artemis.desktop.domain

enum class MetaKeyDisposition {
    PASS_TO_OS,
    SWALLOW_LOCKOUT,
    SEND_TO_HOST
}

object MetaKeyPolicy {
    const val KEYCODE_META_LEFT = 117
    const val KEYCODE_META_RIGHT = 118

    fun isMetaKey(keyCode: Int): Boolean {
        return keyCode == KEYCODE_META_LEFT || keyCode == KEYCODE_META_RIGHT
    }

    /**
     * Resolves how a key event involving Meta (solo Meta tap or Meta+key combo)
     * should be handled. Returns null for ordinary non-Meta keys.
     */
    fun resolve(
        keyCode: Int,
        isMetaModifierPressed: Boolean,
        hasWindowFocus: Boolean,
        overlayOpen: Boolean,
        inputMode: InputMode,
        isFullscreen: Boolean,
        isPointerCaptured: Boolean,
        pointerReleasedByUser: Boolean
    ): MetaKeyDisposition? {
        if (!isMetaKey(keyCode) && !isMetaModifierPressed) return null
        if (!hasWindowFocus || overlayOpen) return MetaKeyDisposition.PASS_TO_OS
        if (inputMode == InputMode.GAMING_CAPTURED) return MetaKeyDisposition.SWALLOW_LOCKOUT

        val routeToHost = isFullscreen || isPointerCaptured || !pointerReleasedByUser
        return if (routeToHost) {
            MetaKeyDisposition.SEND_TO_HOST
        } else {
            MetaKeyDisposition.PASS_TO_OS
        }
    }
}
