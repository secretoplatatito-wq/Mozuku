package com.example.debug

import android.app.Application
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Public logging facade for Mozuku.
 * Use MozukuLog.d/i/w/e() and MozukuLog.recordSilentError() anywhere in the app.
 */
object MozukuLog {
    private const val ECHO_TAG = "MozukuLogEcho"

    @Volatile
    private var storage: RollingLogStorage? = null

    internal fun attachStorage(rollingStorage: RollingLogStorage) {
        storage = rollingStorage
    }

    fun entriesFlow(): StateFlow<List<LogEntry>> =
        storage?.entries ?: MutableStateFlow(emptyList())

    fun diskSizeFlow(): StateFlow<Long> =
        storage?.diskSizeBytes ?: MutableStateFlow(0L)

    fun hasPreviousCrashFlow(): StateFlow<Boolean> =
        storage?.hasPreviousCrash ?: MutableStateFlow(false)

    fun d(tag: String, message: String) {
        Log.d("$ECHO_TAG:$tag", message)
        storage?.append(LogLevel.DEBUG, tag, message)
    }

    fun i(tag: String, message: String) {
        Log.i("$ECHO_TAG:$tag", message)
        storage?.append(LogLevel.INFO, tag, message)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val fullMessage = formatWithThrowable(message, throwable)
        Log.w("$ECHO_TAG:$tag", fullMessage)
        storage?.append(LogLevel.WARN, tag, fullMessage)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val fullMessage = formatWithThrowable(message, throwable)
        Log.e("$ECHO_TAG:$tag", fullMessage)
        storage?.append(LogLevel.ERROR, tag, fullMessage)
    }

    fun recordSilentError(tag: String, operation: String, throwable: Throwable) {
        val fullMessage = "Silent Throwable caught during [$operation]:\n${stackTraceOf(throwable)}"
        Log.e("$ECHO_TAG:$tag", fullMessage)
        storage?.append(LogLevel.ERROR, tag, fullMessage, source = "CATCH")
    }

    inline fun <T> safeReflect(tag: String, operation: String, block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (t: Throwable) {
            recordSilentError(tag, operation, t)
            Result.failure(t)
        }

    fun readLatestCrashReport(): String? = storage?.readLatestCrashReport()

    fun dismissPreviousCrashBanner() {
        storage?.dismissPreviousCrashBanner()
    }

    fun exportLogFile(extension: String = "log"): File? =
        storage?.exportLogFile(extension)

    fun exportFilteredLogFile(
        scope: LogExportScope,
        extension: String = "log",
        levelFilter: LogLevel? = null,
        searchQuery: String = "",
    ): RollingLogStorage.FilteredExportResult? =
        storage?.exportFilteredLogFile(scope, extension, levelFilter, searchQuery)

    fun clearLogs() {
        storage?.clearAllLogs()
        i("MozukuLog", "Logs cleared by user.")
    }

    fun logsDirectoryPath(): String = storage?.logsDir?.absolutePath ?: "Unavailable"

    private fun formatWithThrowable(message: String, throwable: Throwable?): String {
        if (throwable == null) return message
        return "$message\n${stackTraceOf(throwable)}"
    }

    private fun stackTraceOf(throwable: Throwable): String =
        StringWriter().apply {
            PrintWriter(this).use { pw -> throwable.printStackTrace(pw) }
        }.toString().trimEnd()
}

/**
 * Central initializer for Mozuku's crash-proof Background Debug & Real-Time Log System.
 * Call MozukuLogger.init(this) inside Application.onCreate().
 */
object MozukuLogger {
    @Volatile
    private var initialized = false

    private var logcatCollector: LogcatCollector? = null
    private lateinit var storage: RollingLogStorage

    val backgroundScope: CoroutineScope = CoroutineScope(
        SupervisorJob() +
            Dispatchers.IO +
            CoroutineExceptionHandler { _, throwable ->
                MozukuLog.recordSilentError("CoroutineScope", "Uncaught coroutine error", throwable)
            }
    )

    @Synchronized
    fun init(application: Application) {
        if (initialized) return
        val appContext: Context = application.applicationContext
        storage = RollingLogStorage(appContext)
        storage.loadInitialHistory()
        MozukuLog.attachStorage(storage)

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(
            CrashHandler(
                context = appContext,
                storage = storage,
                previousHandler = previousHandler,
            )
        )

        logcatCollector = LogcatCollector(storage, backgroundScope).also { it.start() }

        val env = DeviceEnvironmentInspector.capture(appContext)
        MozukuLog.i(
            "MozukuInit",
            "Logger initialized in ${storage.logsDir.absolutePath}\n${env.toFormattedReport()}"
        )
        initialized = true
    }
}
