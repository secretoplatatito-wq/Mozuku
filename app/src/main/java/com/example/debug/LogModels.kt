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

/**
 * Controls what subset of logs gets exported/downloaded ("Download Only" mode).
 */
enum class LogExportScope(
    val label: String,
    val chipLabel: String,
    val fileSuffix: String,
) {
    ALL("All Logs", "All", "all"),
    ERRORS_ONLY("Only Errors & Crashes", "Only Errors", "errors_only"),
    WARN_AND_ERRORS("Only Warn + Errors", "Only Warn+Err", "warn_errors"),
    ADB_PAIRING("Only Pairing / ADB", "Only Pairing", "pairing_adb"),
    CURRENT_FILTER("Only Current Filter", "Only Filtered", "filtered");

    fun matches(
        entry: LogEntry,
        levelFilter: LogLevel? = null,
        searchQuery: String = "",
    ): Boolean = when (this) {
        ALL -> true
        ERRORS_ONLY -> entry.level == LogLevel.ERROR || entry.level == LogLevel.CRASH ||
            entry.source.equals("FATAL", ignoreCase = true) ||
            entry.source.equals("CATCH", ignoreCase = true) ||
            entry.message.contains("Exception", ignoreCase = false) ||
            entry.message.contains("FATAL", ignoreCase = true)
        WARN_AND_ERRORS -> entry.level == LogLevel.WARN ||
            ERRORS_ONLY.matches(entry, levelFilter, searchQuery)
        ADB_PAIRING -> {
            val tag = entry.tag.lowercase()
            val msg = entry.message.lowercase()
            tag.contains("adb") || tag.contains("pair") || tag.contains("mdns") ||
                tag.contains("tls") || tag.contains("spake") || tag.contains("shizuku") ||
                tag.contains("binder") || tag.contains("watchdog") ||
                msg.contains("wireless") || msg.contains("pairing") || msg.contains("binder")
        }
        CURRENT_FILTER -> {
            val levelOk = levelFilter == null || entry.level == levelFilter
            val q = searchQuery.trim()
            val queryOk = q.isEmpty() ||
                entry.tag.contains(q, ignoreCase = true) ||
                entry.message.contains(q, ignoreCase = true)
            levelOk && queryOk
        }
    }
}
