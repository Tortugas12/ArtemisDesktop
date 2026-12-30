package dev.tortugas.artemis.desktop.domain

/** Rules for launch links that need no Android types. */
object LaunchLinkPolicy {
    const val ODINDECK_PACKAGE = "dev.tortugas.odindeck"
    /** Commands typed over ADB. Whoever can do that already controls the device. */
    const val ADB_PACKAGE = "com.android.shell"

    /**
     * A link starts a stream without asking only when Android itself names the sender and it is OdinDeck,
     * a home screen or launcher, ADB, or this app. Browsers, chat apps and unknown senders are asked about.
     * [referrerClaim] is the referrer the sender wrote itself: it can only add doubt (a web page), never trust.
     */
    fun needsConfirmation(
        senderPackage: String?, ownPackage: String, homeApps: Set<String>, isBrowsable: Boolean, referrerClaim: String?
    ): Boolean {
        val trusted = senderPackage == ownPackage || senderPackage == ODINDECK_PACKAGE ||
            senderPackage == ADB_PACKAGE || senderPackage in homeApps
        return !trusted || isBrowsable || referrerClaim?.startsWith("http", ignoreCase = true) == true
    }

    /** By numeric ID first, then by exact title, ignoring case. */
    fun findApp(apps: List<AppEntry>, identifier: String): AppEntry? {
        val wanted = identifier.trim()
        val id = wanted.toIntOrNull()
        return apps.firstOrNull { id != null && it.appId == id }
            ?: apps.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }
    }
}
