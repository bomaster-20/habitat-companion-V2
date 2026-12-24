package com.habitat.companion.core.diag

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Thread-safe in-app ring buffer storing the last 100 structured diagnostic lines
 * (API version, command, return code, verify result, pass reconciliation, skipped events).
 * Viewable and copyable inside the Curbox tab without needing ADB.
 */
object HabitatDiag {
    private const val MAX_ENTRIES = 100
    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    private data class Entry(val tsMs: Long, val tag: String, val message: String)

    private val buffer = ArrayDeque<Entry>(MAX_ENTRIES)
    private val _entriesVersion = MutableStateFlow(0L)
    val linesFlow: StateFlow<List<String>>
        get() = _lines

    private val _lines = MutableStateFlow<List<String>>(emptyList())

    private fun formatEntry(entry: Entry): String {
        val ts = Instant.ofEpochMilli(entry.tsMs)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(fmt)
        return "$ts [${entry.tag}] ${entry.message}"
    }

    @Synchronized
    fun log(tag: String, message: String) {
        if (buffer.size >= MAX_ENTRIES) {
            buffer.removeFirst()
        }
        buffer.addLast(Entry(System.currentTimeMillis(), tag, message))
        _entriesVersion.value = _entriesVersion.value + 1L
        // Only materialize formatted strings when at least one UI collector is actively observing.
        if (_lines.subscriptionCount.value > 0) {
            _lines.value = formattedLinesReversedLocked()
        }
    }

    @Synchronized
    fun currentLinesReversed(): List<String> = formattedLinesReversedLocked()

    private fun formattedLinesReversedLocked(): List<String> {
        val out = ArrayList<String>(buffer.size)
        for (i in buffer.size - 1 downTo 0) {
            out.add(formatEntry(buffer[i]))
        }
        return out
    }

    @Synchronized
    fun clear() {
        buffer.clear()
        _entriesVersion.value = _entriesVersion.value + 1L
        _lines.value = emptyList()
    }

    @Synchronized
    fun dumpText(): String = buildString(buffer.size * 48) {
        for (i in buffer.indices) {
            if (i > 0) append('\n')
            append(formatEntry(buffer[i]))
        }
    }
}
