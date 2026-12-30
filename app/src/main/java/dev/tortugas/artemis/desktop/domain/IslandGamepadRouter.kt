package dev.tortugas.artemis.desktop.domain

/**
 * Decides whether a controller button goes to the PC or to the Command Island. While the island is open it gets every
 * press. Buttons that were pressed before it opened are still released on the PC, so nothing stays held down there.
 */
class IslandGamepadRouter(private val startButton: Int, private val selectButton: Int, private val backButton: Int) {
    enum class Route { TO_HOST, TO_HOST_AND_OPEN_ISLAND, ISLAND, CLOSE_ISLAND }

    private val islandButtons = mutableSetOf<Int>()
    private val held = mutableSetOf<Int>()

    fun onButton(button: Int, isDown: Boolean, isRepeat: Boolean, islandOpen: Boolean): Route {
        if (!isDown) {
            held -= button
            return if (islandButtons.remove(button)) Route.ISLAND else Route.TO_HOST
        }
        held += button
        val combo = !isRepeat && (button == startButton || button == selectButton) && startButton in held && selectButton in held
        if (!islandOpen) {
            if (button in islandButtons) return Route.ISLAND
            return if (combo) Route.TO_HOST_AND_OPEN_ISLAND else Route.TO_HOST
        }
        // Still held from before the island opened: only its release matters
        if (isRepeat && button !in islandButtons) return Route.ISLAND
        islandButtons += button
        return if (combo || (button == backButton && !isRepeat)) Route.CLOSE_ISLAND else Route.ISLAND
    }
}
