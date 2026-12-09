package com.example.debug

import android.content.Context
import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Global crash and uncaught exception catcher installed via Thread.setDefaultUncaughtExceptionHandler.
 * Persists full stack trace, timestamp, device model, MagicOS/Android SDK version, and permission
 * states synchronously to disk before delegating to the system default handler.
 */
class CrashHandler(
    private val context: Context,
    private val storage: RollingLogStorage,
    private val previousHandler: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        try {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
            val env = runCatching { DeviceEnvironmentInspector.capture(context) }.getOrNull()
            val stackTrace = StringWriter().apply {
                PrintWriter(this).use { pw -> throwable.printStackTrace(pw) }
            }.toString()

            val report = buildString {
                appendLine("================ FATAL UNCAUGHT CRASH ================")
                appendLine("Timestamp        : $timestamp")
                val tid = if (android.os.Build.VERSION.SDK_INT >= 36) thread.threadId() else @Suppress("DEPRECATION") thread.id
                appendLine("Thread           : ${thread.name} (id=$tid)")
                appendLine("Exception        : ${throwable::class.java.name}: ${throwable.message}")
                if (env != null) {
                    append(env.toFormattedReport())
                }
                appendLine("Stack Trace:")
                appendLine(stackTrace)
                appendLine("======================================================")
            }

            storage.writeFatalCrashSync(report)
            Log.e("MozukuCrash", report)
        } catch (internalFailure: Throwable) {
            Log.e("MozukuCrash", "Failed while persisting crash report", internalFailure)
        } finally {
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
