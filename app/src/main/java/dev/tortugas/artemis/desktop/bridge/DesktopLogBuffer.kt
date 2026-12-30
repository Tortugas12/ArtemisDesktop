package dev.tortugas.artemis.desktop.bridge

import com.limelight.LimeLog
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger

data class DesktopLogEntry(
    val timestampMs: Long,
    val level: String,
    val message: String,
    val id: Long = 0L
)

object DesktopLogBuffer {
    const val MAX_ENTRIES = 1000
    private val installed = AtomicBoolean(false)
    private val lock = Any()
    private val buffer = ArrayDeque<DesktopLogEntry>(MAX_ENTRIES)
    private var nextId = 0L

    /** A copy to read. Streams log many lines a second, so readers ask when they need it instead of being told about each line. */
    fun snapshot(): List<DesktopLogEntry> = synchronized(lock) { buffer.toList() }

    internal fun shouldDropRoutineNoise(level: String, message: String): Boolean {
        if (level != "INFO") return false
        if (message.startsWith("Starting parallel poll for ")) return true
        if (message.startsWith("Parallel poll for ") && !message.endsWith("returned address: null")) return true
        return false
    }

    private val handler = object : Handler() {
        override fun publish(record: LogRecord?) {
            if (record == null) return
            val msg = record.message?.takeIf { it.isNotBlank() } ?: return
            val level = record.level.name
            if (shouldDropRoutineNoise(level, msg)) return
            append(DesktopLogEntry(record.millis, level, msg))
        }

        override fun flush() = Unit
        override fun close() = Unit
    }

    fun install() {
        if (!installed.compareAndSet(false, true)) return
        Logger.getLogger(LimeLog::class.java.name).addHandler(handler)
    }

    fun append(entry: DesktopLogEntry) {
        synchronized(lock) {
            while (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(entry.copy(id = nextId++))
        }
    }

    fun clear() {
        synchronized(lock) { buffer.clear() }
    }

    fun formatAll(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return snapshot().joinToString("\n") { entry ->
            "[${fmt.format(Date(entry.timestampMs))}] ${entry.level}: ${entry.message}"
        }
    }
}
