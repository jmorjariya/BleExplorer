package com.example.bleexplorer.core.common

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Severity of a [LogEntry]. */
enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/**
 * One diagnostic log line.
 *
 * @property id monotonically increasing identifier used as a stable list key.
 * @property timestamp wall-clock time the entry was recorded.
 * @property level severity.
 * @property tag subsystem that produced the entry (e.g. "Scanner", "GATT").
 * @property message human-readable description.
 */
data class LogEntry(
    val id: Long,
    val timestamp: Instant,
    val level: LogLevel,
    val tag: String,
    val message: String,
)

/**
 * In-memory ring buffer of BLE diagnostic events, mirrored to Logcat.
 *
 * The buffer is exposed as a [StateFlow] so the Settings screen can display and export it.
 * The capacity is bounded to keep memory usage predictable when a device streams frequent
 * notifications. Device payloads are only logged in summarised form (length, not content)
 * to avoid leaking potentially sensitive data into system logs.
 */
@Singleton
class DiagnosticLogger @Inject constructor() {
    private val nextId = AtomicLong(0)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())

    /** Most recent entries, oldest first, at most [CAPACITY] items. */
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    /**
     * Records a debug-level message.
     *
     * @param tag subsystem name.
     * @param message description of the event.
     */
    fun d(tag: String, message: String) = log(LogLevel.DEBUG, tag, message)

    /**
     * Records an informational message.
     *
     * @param tag subsystem name.
     * @param message description of the event.
     */
    fun i(tag: String, message: String) = log(LogLevel.INFO, tag, message)

    /**
     * Records a warning.
     *
     * @param tag subsystem name.
     * @param message description of the event.
     */
    fun w(tag: String, message: String) = log(LogLevel.WARN, tag, message)

    /**
     * Records an error, including the throwable's message when present.
     *
     * @param tag subsystem name.
     * @param message description of the failure.
     * @param throwable optional cause.
     */
    fun e(tag: String, message: String, throwable: Throwable? = null) =
        log(
            LogLevel.ERROR,
            tag,
            if (throwable != null) "$message: ${throwable.message}" else message
        )

    /** Removes all buffered entries. */
    fun clear() = _entries.update { emptyList() }

    /**
     * Formats every buffered entry as plain text, one line per entry, for export.
     *
     * @return the log as a newline-separated string.
     */
    fun export(): String = _entries.value.joinToString("\n") {
        "${it.timestamp} ${it.level.name.first()} [${it.tag}] ${it.message}"
    }

    /**
     * Appends an entry to the ring buffer and mirrors it to Logcat.
     *
     * Logcat calls are wrapped because `android.util.Log` is not available in plain JVM unit
     * tests; logging must never crash a BLE callback.
     */
    private fun log(level: LogLevel, tag: String, message: String) {
        val entry = LogEntry(nextId.incrementAndGet(), Instant.now(), level, tag, message)
        _entries.update { (it + entry).takeLast(CAPACITY) }
        runCatching {
            val logTag = "BleExplorer/$tag"
            when (level) {
                LogLevel.DEBUG -> Log.d(logTag, message)
                LogLevel.INFO -> Log.i(logTag, message)
                LogLevel.WARN -> Log.w(logTag, message)
                LogLevel.ERROR -> Log.e(logTag, message)
            }
        }
    }

    private companion object {
        const val CAPACITY = 500
    }
}
