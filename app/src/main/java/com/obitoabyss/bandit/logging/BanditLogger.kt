package com.obitoabyss.bandit.logging

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class LogEntry(
    val id: Long,
    val time: String,
    val tag: String,
    val message: String,
    val isError: Boolean = false
)

object BanditLogger {
    private const val MAX_ENTRIES = 200
    private val idCounter = AtomicLong(0L)
    private val lock = Any()
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun log(tag: String, message: String, isError: Boolean = false) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = LogEntry(
            id = idCounter.incrementAndGet(),
            time = time,
            tag = tag,
            message = message,
            isError = isError
        )
        synchronized(lock) {
            val current = _entries.value
            val updated = ArrayList<LogEntry>(minOf(current.size + 1, MAX_ENTRIES))
            updated.add(entry)
            val keepCount = minOf(current.size, MAX_ENTRIES - 1)
            for (i in 0 until keepCount) {
                updated.add(current[i])
            }
            _entries.value = updated
        }
    }

    fun clear() {
        synchronized(lock) {
            _entries.value = emptyList()
        }
    }

    fun exportAsText(): String {
        val snapshot = _entries.value
        if (snapshot.isEmpty()) return "No Bandit logs recorded."
        return snapshot.joinToString("\n") { e ->
            val level = if (e.isError) "ERR" else "INF"
            "${e.time} [$level/${e.tag}] ${e.message}"
        }
    }
}
