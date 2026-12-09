package com.example.debug

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thread-safe rolling log storage backed by getExternalFilesDir("logs")
 * with automatic 5 MB per-file rotation and zero storage permissions required.
 */
class RollingLogStorage(
    context: Context,
    private val maxFileSizeBytes: Long = DEFAULT_MAX_FILE_BYTES,
    private val maxArchiveCount: Int = 3,
) {
    private val lock = Any()
    private val appContext = context.applicationContext
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val fileStampFormatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    val logsDir: File by lazy {
        val external = runCatching { appContext.getExternalFilesDir("logs") }.getOrNull()
        val chosen = external ?: File(appContext.filesDir, "logs")
        if (!chosen.exists()) {
            chosen.mkdirs()
        }
        chosen
    }

    val activeLogFile: File
        get() = File(logsDir, ACTIVE_LOG_FILENAME)

    val latestCrashFile: File
        get() = File(logsDir, LATEST_CRASH_FILENAME)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val _diskSizeBytes = MutableStateFlow(0L)
    val diskSizeBytes: StateFlow<Long> = _diskSizeBytes.asStateFlow()

    private val _hasPreviousCrash = MutableStateFlow(false)
    val hasPreviousCrash: StateFlow<Boolean> = _hasPreviousCrash.asStateFlow()

    fun loadInitialHistory() {
        synchronized(lock) {
            val loaded = mutableListOf<LogEntry>()
            val file = activeLogFile
            if (file.exists()) {
                runCatching {
                    val lines = file.readLines()
                    val tail = if (lines.size > MAX_MEMORY_ENTRIES) {
                        lines.takeLast(MAX_MEMORY_ENTRIES)
                    } else {
                        lines
                    }
                    tail.forEach { raw ->
                        if (raw.isNotBlank()) {
                            loaded.add(parseRawLine(raw))
                        }
                    }
                }
            }
            _entries.value = loaded
            _hasPreviousCrash.value = latestCrashFile.exists() && latestCrashFile.length() > 0L
            refreshDiskSizeLocked()
        }
    }

    fun append(level: LogLevel, tag: String, message: String, source: String = "MOZUKU") {
        val entry = LogEntry(
            timestamp = formatNow(),
            level = level,
            tag = tag,
            message = message,
            source = source,
        )
        synchronized(lock) {
            rotateIfNeededLocked()
            val formatted = entry.formatLine()
            runCatching {
                FileWriter(activeLogFile, true).use { writer ->
                    writer.appendLine(formatted)
                    writer.flush()
                }
            }
            val current = _entries.value
            val updated = if (current.size >= MAX_MEMORY_ENTRIES) {
                current.drop(current.size - MAX_MEMORY_ENTRIES + 1) + entry
            } else {
                current + entry
            }
            _entries.value = updated
            refreshDiskSizeLocked()
        }
    }

    fun writeFatalCrashSync(crashReport: String) {
        synchronized(lock) {
            runCatching {
                rotateIfNeededLocked()
                FileWriter(activeLogFile, true).use { writer ->
                    writer.appendLine(crashReport)
                    writer.flush()
                }
            }
            runCatching {
                FileWriter(latestCrashFile, false).use { writer ->
                    writer.write(crashReport)
                    writer.flush()
                }
            }
            val entry = LogEntry(
                timestamp = formatNow(),
                level = LogLevel.CRASH,
                tag = "CrashHandler",
                message = crashReport,
                source = "FATAL",
            )
            _entries.value = (_entries.value + entry).takeLast(MAX_MEMORY_ENTRIES)
            _hasPreviousCrash.value = true
            refreshDiskSizeLocked()
        }
    }

    fun readLatestCrashReport(): String? {
        synchronized(lock) {
            return if (latestCrashFile.exists()) {
                runCatching { latestCrashFile.readText() }.getOrNull()
            } else {
                null
            }
        }
    }

    fun dismissPreviousCrashBanner() {
        synchronized(lock) {
            _hasPreviousCrash.value = false
        }
    }

    data class FilteredExportResult(
        val file: File,
        val matchedEntries: Int,
        val scope: LogExportScope,
    )

    fun exportLogFile(extension: String = "log"): File =
        exportFilteredLogFile(scope = LogExportScope.ALL, extension = extension).file

    fun exportFilteredLogFile(
        scope: LogExportScope,
        extension: String = "log",
        levelFilter: LogLevel? = null,
        searchQuery: String = "",
    ): FilteredExportResult {
        synchronized(lock) {
            val exportDir = File(logsDir, "exports").apply { if (!exists()) mkdirs() }
            // Keep export folder tidy
            exportDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(8)?.forEach {
                it.delete()
            }
            val safeExt = if (extension.equals("txt", ignoreCase = true)) "txt" else "log"
            val exportName = "mozuku_${scope.fileSuffix}_${fileStampFormatter.format(Date())}.$safeExt"
            val outFile = File(exportDir, exportName)

            val snapshot = runCatching { DeviceEnvironmentInspector.capture(appContext) }.getOrNull()
            var matchedCount = 0

            val includeCrashSnapshot = scope == LogExportScope.ALL ||
                scope == LogExportScope.ERRORS_ONLY ||
                scope == LogExportScope.WARN_AND_ERRORS

            FileWriter(outFile, false).use { writer ->
                writer.appendLine("============================================================")
                writer.appendLine("MOZUKU DIAGNOSTIC LOG EXPORT")
                writer.appendLine("Export Scope     : ${scope.label}")
                writer.appendLine("Generated        : ${formatNow()}")
                writer.appendLine("App Package      : ${appContext.packageName}")
                writer.appendLine("Attribution      : Made by secrettoplatatito-wq / Yuangames77")
                if (snapshot != null) {
                    writer.appendLine("------------------------------------------------------------")
                    writer.append(snapshot.toFormattedReport())
                }
                writer.appendLine("============================================================")
                writer.appendLine()

                if (includeCrashSnapshot && latestCrashFile.exists() && latestCrashFile.length() > 0L) {
                    writer.appendLine("----- LATEST CRASH SNAPSHOT -----")
                    writer.appendLine(latestCrashFile.readText())
                    writer.appendLine("---------------------------------")
                    writer.appendLine()
                    matchedCount++
                }

                // Append rotated files from oldest to newest, then active file
                for (index in maxArchiveCount downTo 1) {
                    val rotated = File(logsDir, "mozuku_runtime.$index.log")
                    if (rotated.exists() && rotated.length() > 0L) {
                        if (scope == LogExportScope.ALL) {
                            writer.appendLine("----- ARCHIVE #$index (${rotated.name}) -----")
                            rotated.bufferedReader().use { reader -> reader.copyTo(writer) }
                            writer.appendLine()
                            matchedCount++
                        } else {
                            matchedCount += writeFilteredRecords(
                                sourceFile = rotated,
                                sectionTitle = "ARCHIVE #$index (${rotated.name})",
                                scope = scope,
                                levelFilter = levelFilter,
                                searchQuery = searchQuery,
                                writer = writer,
                            )
                        }
                    }
                }

                if (activeLogFile.exists() && activeLogFile.length() > 0L) {
                    if (scope == LogExportScope.ALL) {
                        writer.appendLine("----- ACTIVE LOG (${activeLogFile.name}) -----")
                        activeLogFile.bufferedReader().use { reader -> reader.copyTo(writer) }
                        matchedCount += _entries.value.size
                    } else {
                        matchedCount += writeFilteredRecords(
                            sourceFile = activeLogFile,
                            sectionTitle = "ACTIVE LOG (${activeLogFile.name})",
                            scope = scope,
                            levelFilter = levelFilter,
                            searchQuery = searchQuery,
                            writer = writer,
                        )
                    }
                }

                if (matchedCount == 0 && scope != LogExportScope.ALL) {
                    writer.appendLine("(No log entries matched scope '${scope.label}' yet.)")
                }
                writer.flush()
            }
            return FilteredExportResult(file = outFile, matchedEntries = matchedCount, scope = scope)
        }
    }

    /**
     * Groups multi-line stack traces with their parent timestamped header line so
     * filtering for ERRORS_ONLY preserves full stack traces.
     */
    private fun writeFilteredRecords(
        sourceFile: File,
        sectionTitle: String,
        scope: LogExportScope,
        levelFilter: LogLevel?,
        searchQuery: String,
        writer: FileWriter,
    ): Int {
        val blocks = mutableListOf<Pair<LogEntry, MutableList<String>>>()
        runCatching {
            sourceFile.bufferedReader().useLines { lines ->
                var currentLines: MutableList<String>? = null
                lines.forEach { raw ->
                    if (LOG_HEADER_REGEX.containsMatchIn(raw)) {
                        val parsed = parseRawLine(raw)
                        val list = mutableListOf(raw)
                        blocks.add(parsed to list)
                        currentLines = list
                    } else if (raw.isNotBlank()) {
                        val activeList = currentLines
                        if (activeList != null) {
                            activeList.add(raw)
                        } else {
                            val standalone = parseRawLine(raw)
                            val list = mutableListOf(raw)
                            blocks.add(standalone to list)
                            currentLines = list
                        }
                    }
                }
            }
        }

        val matchingBlocks = blocks.filter { (entry, _) ->
            scope.matches(entry, levelFilter, searchQuery)
        }
        if (matchingBlocks.isEmpty()) return 0

        writer.appendLine("----- $sectionTitle (${matchingBlocks.size} matched) -----")
        matchingBlocks.forEach { (_, rawLines) ->
            rawLines.forEach { line -> writer.appendLine(line) }
        }
        writer.appendLine()
        return matchingBlocks.size
    }

    fun clearAllLogs() {
        synchronized(lock) {
            runCatching {
                logsDir.listFiles()?.forEach { child ->
                    if (child.isDirectory) {
                        child.deleteRecursively()
                    } else {
                        child.delete()
                    }
                }
            }
            _entries.value = emptyList()
            _hasPreviousCrash.value = false
            refreshDiskSizeLocked()
        }
    }

    private fun rotateIfNeededLocked() {
        val current = activeLogFile
        if (!current.exists() || current.length() < maxFileSizeBytes) return

        val oldest = File(logsDir, "mozuku_runtime.$maxArchiveCount.log")
        if (oldest.exists()) oldest.delete()

        for (index in (maxArchiveCount - 1) downTo 1) {
            val src = File(logsDir, "mozuku_runtime.$index.log")
            val dst = File(logsDir, "mozuku_runtime.${index + 1}.log")
            if (src.exists()) {
                src.renameTo(dst)
            }
        }
        current.renameTo(File(logsDir, "mozuku_runtime.1.log"))
    }

    private fun refreshDiskSizeLocked() {
        val total = logsDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() }
            ?: 0L
        _diskSizeBytes.value = total
    }

    private fun formatNow(): String = synchronized(dateFormatter) {
        dateFormatter.format(Date())
    }

    private fun parseRawLine(raw: String): LogEntry {
        // Format: yyyy-MM-dd HH:mm:ss.SSS [D/MOZUKU] Tag: Message
        val regex = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}) \[([A-Z])/([^\]]+)] ([^:]+): (.*)$""")
        val match = regex.matchEntire(raw)
        return if (match != null) {
            val (ts, lvl, src, tag, msg) = match.destructured
            LogEntry(
                timestamp = ts,
                level = LogLevel.fromShortCode(lvl),
                tag = tag.trim(),
                message = msg,
                source = src.trim(),
            )
        } else {
            LogEntry(
                timestamp = "--:--:--.---",
                level = LogLevel.INFO,
                tag = "History",
                message = raw,
                source = "DISK",
            )
        }
    }

    companion object {
        const val DEFAULT_MAX_FILE_BYTES: Long = 5L * 1024L * 1024L // 5 MB
        const val MAX_MEMORY_ENTRIES: Int = 1500
        const val ACTIVE_LOG_FILENAME = "mozuku_runtime.log"
        const val LATEST_CRASH_FILENAME = "mozuku_crash_latest.log"
        private val LOG_HEADER_REGEX = Regex("""^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3} \[([A-Z])/""")
    }
}
