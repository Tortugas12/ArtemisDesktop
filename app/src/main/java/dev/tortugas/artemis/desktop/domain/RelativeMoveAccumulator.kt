package dev.tortugas.artemis.desktop.domain

/** Turns fractional movement into whole pixels and keeps the remainder, so slow movement is not lost. */
class RelativeMoveAccumulator {
    private var restX = 0f
    private var restY = 0f

    fun reset() {
        restX = 0f
        restY = 0f
    }

    fun add(dx: Float, dy: Float): Pair<Int, Int> {
        restX += dx
        restY += dy
        val x = restX.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        val y = restY.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        restX -= x
        restY -= y
        return x to y
    }
}
