package dev.tortugas.artemis.desktop.domain

/** The keys the PC believes are down, so each one can be released even when its key-up event is lost or goes elsewhere. */
class HeldKeys<T> {
    private val sent = LinkedHashMap<Int, T>()

    fun onDown(keyCode: Int, key: T) {
        sent[keyCode] = key
    }

    /** What to release, or null when the PC was never told that this key is down. */
    fun onUp(keyCode: Int): T? = sent.remove(keyCode)

    fun releaseAll(): List<T> = sent.values.toList().also { sent.clear() }
}
