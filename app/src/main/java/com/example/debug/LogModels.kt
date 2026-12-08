package com.example.debug

import java.util.UUID

enum class LogLevel(val shortCode: String) {
    DEBUG("D"),
    INFO("I"),
    WARN("W"),
    ERROR("E"),
    CRASH("F"),
    LOGCAT("L");

    companion object {
        fun fromShortCode(code: String): LogLevel =
            entries.firstOrNull { it.shortCode.equals(code, ignoreCase = true) } ?: DEBUG
    }
}

data class LogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: String,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val source: String = "MOZUKU",
) {
    fun formatLine(): String = "$timestamp [${level.shortCode}/$source] $tag: $message"
}
