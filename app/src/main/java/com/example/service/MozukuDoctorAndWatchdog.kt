package com.example.service

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.example.data.MozukuPreferencesRepository
import com.example.debug.DeviceEnvironmentSnapshot
import com.example.debug.MozukuLog
import com.example.debug.MozukuLogger
import com.example.shizuku.MozukuAuthBridge
import com.example.shizuku.MozukuPrivilegedServer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.File

enum class DoctorSeverity {
    OK,
    WARN,
    ACTION_REQUIRED,
}

data class ServiceDoctorCheck(
    val id: String,
    val title: String,
    val detail: String,
    val severity: DoctorSeverity,
    val actionLabel: String? = null,
    val actionKey: String? = null,
)

/**
 * Automated Service Doctor diagnosing Android 17 / MagicOS 11 Wireless Debugging,
 * Battery Optimization, Root (`su`) availability, and Watchdog auto-recovery.
 */
object MozukuServiceDoctor {
    fun runDiagnosis(
        context: Context,
        env: DeviceEnvironmentSnapshot?,
        service: MozukuServiceSnapshot,
        watchdogEnabled: Boolean,
    ): List<ServiceDoctorCheck> {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val rootAvailable = isRootBinaryPresent()

        return listOf(
            ServiceDoctorCheck(
                id = "dev_opts",
                title = "Developer Options",
                detail = if (env?.developerOptionsEnabled == true) {
                    "Unlocked and visible to Mozuku"
                } else {
                    "Tap Build number in About phone to unlock Developer Options"
                },
                severity = if (env?.developerOptionsEnabled == true) DoctorSeverity.OK else DoctorSeverity.ACTION_REQUIRED,
                actionLabel = if (env?.developerOptionsEnabled == true) null else "Device Info",
                actionKey = "device_info",
            ),
            ServiceDoctorCheck(
                id = "wifi_adb",
                title = "Wireless Debugging & mDNS",
                detail = when {
                    service.adbConnected -> "ADB-over-TLS connected as 'mozuku'"
                    service.adbPaired -> "Paired as 'mozuku' — tap Start/Connect when Wireless debugging is ON"
                    service.pairingPort != null -> "Pairing service active on port ${service.pairingPort}"
                    env?.wirelessAdbEnabled == true -> "Wireless Debugging ON — waiting for mDNS scan"
                    else -> "Switch ON Wireless debugging in Developer Options"
                },
                severity = when {
                    service.adbConnected -> DoctorSeverity.OK
                    service.adbPaired || service.pairingPort != null -> DoctorSeverity.WARN
                    else -> DoctorSeverity.ACTION_REQUIRED
                },
                actionLabel = if (!service.adbConnected) "Developer Opts" else null,
                actionKey = "dev_options",
            ),
            ServiceDoctorCheck(
                id = "shizuku_binder",
                title = "Mozuku Built-in Core (UID-2000 • API v13)",
                detail = if (service.shizukuBinderActive) {
                    "Live! Serving UID=${service.shizukuServerUid} directly to ZArchiver & enabled clients (no external Shizuku needed)."
                } else {
                    "Core standby — start Mozuku's built-in daemon via Wireless Debugging, Root, or USB ADB."
                },
                severity = if (service.shizukuBinderActive) DoctorSeverity.OK else DoctorSeverity.ACTION_REQUIRED,
                actionLabel = if (service.shizukuBinderActive) "Refresh" else "Start Core",
                actionKey = "start_bridge",
            ),
            ServiceDoctorCheck(
                id = "battery_exempt",
                title = "MagicOS / OEM Background Keep-Alive",
                detail = if (batteryExempt) {
                    "Battery optimization exempted — Watchdog stays alive in background"
                } else {
                    "OEM power saving may freeze Mozuku or stop pairing notifications"
                },
                severity = if (batteryExempt) DoctorSeverity.OK else DoctorSeverity.WARN,
                actionLabel = if (batteryExempt) null else "Battery Settings",
                actionKey = "battery_settings",
            ),
            ServiceDoctorCheck(
                id = "notifications",
                title = "Pairing Notification & Reply",
                detail = if (env?.notificationsEnabled == true && env.postNotificationsGranted) {
                    "Notification channel active for inline 6-digit code pairing"
                } else {
                    "Enable notifications for automatic Wireless Debugging pairing"
                },
                severity = if (env?.notificationsEnabled == true && env.postNotificationsGranted) DoctorSeverity.OK else DoctorSeverity.ACTION_REQUIRED,
                actionLabel = if (env?.notificationsEnabled == true && env.postNotificationsGranted) null else "Notif Settings",
                actionKey = "notif_settings",
            ),
            ServiceDoctorCheck(
                id = "android17_pm",
                title = "Android 17+ Package Manager Bridge",
                detail = "Multi-strategy IPackageManager compat active for SDK ${Build.VERSION.SDK_INT} (PackageInfoList & ParceledListSlice).",
                severity = DoctorSeverity.OK,
            ),
            ServiceDoctorCheck(
                id = "watchdog_state",
                title = "Auto-Recovery Watchdog",
                detail = if (watchdogEnabled) {
                    "Armed — monitors Binder health every 15s and auto-restarts if frozen"
                } else {
                    "Paused — toggle Watchdog ON for unattended server recovery"
                },
                severity = if (watchdogEnabled) DoctorSeverity.OK else DoctorSeverity.WARN,
            ),
            ServiceDoctorCheck(
                id = "root_su",
                title = "Root (`su`) / PC ADB Start Options",
                detail = if (rootAvailable) {
                    "`su` binary detected — instant Root start available"
                } else {
                    "Non-rooted device: use Wireless Debugging or copy-paste USB `adb shell` command"
                },
                severity = if (rootAvailable) DoctorSeverity.OK else DoctorSeverity.WARN,
                actionLabel = if (rootAvailable) "Start via Root" else "Copy ADB Cmd",
                actionKey = if (rootAvailable) "start_root" else "copy_adb_cmd",
            ),
        )
    }

    fun isRootBinaryPresent(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/adb/magisk", "/data/adb/ksu")
        return paths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    fun buildUsbAdbCommand(context: Context): String {
        val pkg = context.packageName
        val serverCls = MozukuPrivilegedServer::class.java.name
        return "adb shell sh -c 'APK=\$(pm path $pkg | head -n 1 | cut -d: -f2); nohup env CLASSPATH=\$APK app_process /system/bin --nice-name=mozuku_server $serverCls $pkg >/data/local/tmp/mozuku_server.log 2>&1 &'"
    }

    fun startViaRoot(context: Context, authorizedPackages: Set<String>): Result<String> {
        return runCatching {
            if (!isRootBinaryPresent()) {
                error("No `su` binary found on this device. Use Wireless Debugging instead.")
            }
            val pkg = context.packageName
            val apkPath = context.applicationInfo.sourceDir
            val serverCls = MozukuPrivilegedServer::class.java.name
            val authPayload = (authorizedPackages + pkg).filter { it.isNotBlank() }.sorted().joinToString("\n").replace("'", "")
            val script = buildString {
                append("printf '%s\n' '$authPayload' > ${MozukuAuthBridge.AUTH_FILE_PATH}; ")
                append("pkill -f mozuku_server >/dev/null 2>&1 || true; ")
                append("APK=\$(pm path $pkg | head -n 1 | cut -d: -f2); ")
                append("if [ -z \"\$APK\" ]; then APK='$apkPath'; fi; ")
                append("nohup env CLASSPATH=\"\$APK\" app_process /system/bin --nice-name=mozuku_server $serverCls $pkg > ${MozukuAuthBridge.SERVER_LOG_PATH} 2>&1 < /dev/null & ")
                append("sleep 1; cat ${MozukuAuthBridge.SERVER_LOG_PATH} | head -n 10")
            }
            val proc = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            proc.waitFor()
            MozukuLog.i("RootLauncher", "Root start result: ${out.ifBlank { "started" }}")
            out.ifBlank { "Started via su!" }
        }.onFailure {
            MozukuLog.recordSilentError("RootLauncher", "startViaRoot", it)
        }
    }
}

/**
 * Monitors UID-2000 Shizuku Binder liveness when Watchdog is enabled and automatically
 * triggers ADB-over-TLS recovery if the background daemon stops while Wireless Debugging stays up.
 */
object MozukuWatchdogManager {
    private var watchdogJob: Job? = null

    @Volatile
    var recoveryAttempts: Int = 0
        private set

    fun syncState(context: Context, enabled: Boolean) {
        if (!enabled) {
            watchdogJob?.cancel()
            watchdogJob = null
            return
        }
        if (watchdogJob?.isActive == true) return
        val appContext = context.applicationContext
        watchdogJob = MozukuLogger.backgroundScope.launch {
            while (true) {
                delay(15_000L)
                val prefs = runCatching { MozukuPreferencesRepository(appContext).preferencesFlow.first() }.getOrNull()
                if (prefs?.watchdogEnabled != true) break

                val snap = MozukuServiceBridge.snapshot.value
                val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                if (!binderAlive && (snap.adbPaired || snap.adbConnected)) {
                    recoveryAttempts++
                    MozukuLog.w("Watchdog", "Binder dropped (attempt #$recoveryAttempts) — attempting ADB recovery...")
                    MozukuServiceBridge.activateMozukuEngine(appContext)
                }
            }
        }
    }
}
