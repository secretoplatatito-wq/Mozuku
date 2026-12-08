package com.example.debug

import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Safely collects live logcat lines filtered to Mozuku's own PID in a background coroutine,
 * capturing mDNS discovery, Wireless Debugging, PackageManager, and Binder diagnostic traces.
 */
class LogcatCollector(
    private val storage: RollingLogStorage,
    private val scope: CoroutineScope,
) {
    private var collectorJob: Job? = null

    fun start() {
        if (collectorJob?.isActive == true) return
        collectorJob = scope.launch(Dispatchers.IO) {
            val pid = Process.myPid()
            var consecutiveFailures = 0
            while (isActive) {
                var process: java.lang.Process? = null
                try {
                    process = ProcessBuilder(
                        "logcat",
                        "-v",
                        "tag",
                        "--pid=$pid"
                    ).redirectErrorStream(true).start()

                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) continue
                            // Avoid infinite feedback loop with our own storage echo tag
                            if (line.contains("MozukuLogEcho")) continue
                            val parsed = parseLogcatTagLine(line)
                            storage.append(
                                level = parsed.first,
                                tag = parsed.second,
                                message = parsed.third,
                                source = "LOGCAT",
                            )
                        }
                    }
                    consecutiveFailures = 0
                } catch (t: Throwable) {
                    consecutiveFailures++
                    storage.append(
                        level = LogLevel.WARN,
                        tag = "LogcatCollector",
                        message = "Logcat stream interrupted (attempt=$consecutiveFailures): ${t.message}",
                        source = "SYS",
                    )
                    if (consecutiveFailures >= 4) {
                        // Avoid busy loop on locked-down OEM ROMs; custom MozukuLog calls still work.
                        break
                    }
                } finally {
                    runCatching { process?.destroy() }
                }
                delay(1500L)
            }
        }
    }

    fun stop() {
        collectorJob?.cancel()
        collectorJob = null
    }

    private fun parseLogcatTagLine(line: String): Triple<LogLevel, String, String> {
        // Typical "-v tag" format: "D/NsdManager: ..."
        val idx = line.indexOf('/')
        val colonIdx = line.indexOf(": ")
        if (idx == 1 && colonIdx > 2) {
            val level = LogLevel.fromShortCode(line.substring(0, 1))
            val tag = line.substring(2, colonIdx).trim()
            val msg = line.substring(colonIdx + 2)
            return Triple(level, tag, msg)
        }
        return Triple(LogLevel.LOGCAT, "logcat", line)
    }
}
