package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.audio.MozukuSfxEngine
import com.example.debug.DeviceEnvironmentInspector
import com.example.debug.MozukuLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppItem(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val icon: Drawable?,
    val isSystemApp: Boolean,
)

class PackageRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager

    suspend fun loadLauncherApps(): List<InstalledAppItem> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.onFailure {
            MozukuLog.recordSilentError("PackageRepository", "queryIntentActivities", it)
        }.getOrDefault(emptyList())

        val seen = HashSet<String>()
        val apps = resolveList.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName || !seen.add(pkg)) return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
            }.getOrNull()
            val version = pkgInfo?.versionName ?: "1.0"
            val isSys = ((info.activityInfo?.applicationInfo?.flags ?: 0) and
                android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0

            InstalledAppItem(
                appName = label,
                packageName = pkg,
                versionName = version,
                icon = icon,
                isSystemApp = isSys,
            )
        }.sortedBy { it.appName.lowercase() }

        val elapsed = System.currentTimeMillis() - startMs
        MozukuLog.i(
            "PackageManager",
            "Queried ${apps.size} launcher apps in ${elapsed}ms (SDK ${Build.VERSION.SDK_INT})"
        )
        apps
    }
}

object DiagnosticRunner {
    /**
     * Pure Android API diagnostic commands (zero shell subprocesses / sh -c calls)
     * so Play Protect & OEM security scanners never flag shell execution heuristics.
     */
    suspend fun runDiagnosticQuery(context: Context, query: String): String = withContext(Dispatchers.IO) {
        val cmd = query.trim().lowercase()
        MozukuLog.i("DiagnosticRunner", "> $cmd")

        val output = when {
            cmd.isEmpty() -> "Try: env, appinfo, memory, storage, permissions, network, devmode, mdns, apps, sfx, vault, selftest, help"
            cmd == "help" -> "Safe probes: env | appinfo | memory | storage | permissions | network | devmode | mdns | apps | sfx | vault | selftest"
            cmd == "env" || cmd.contains("getprop") || cmd.contains("uname") || cmd == "id" -> {
                DeviceEnvironmentInspector.capture(context).toFormattedReport()
            }
            cmd == "appinfo" -> AppInfoInspector.capture(context).toFormattedReport(context)
            cmd == "memory" || cmd == "ram" -> {
                val info = AppInfoInspector.capture(context)
                "RAM: ${info.usedRamMb}/${info.totalRamMb} MB • JVM Heap: ${info.heapUsedMb}/${info.heapMaxMb} MB"
            }
            cmd == "storage" -> {
                val info = AppInfoInspector.capture(context)
                val logBytes = MozukuLog.diskSizeFlow().value
                "Free Storage: ${"%.1f".format(info.storageFreeGb)}/${"%.1f".format(info.storageTotalGb)} GB • Logs: ${logBytes}B"
            }
            cmd == "permissions" || cmd == "perms" -> {
                val env = DeviceEnvironmentInspector.capture(context)
                "POST_NOTIF=${env.postNotificationsGranted}, SystemNotif=${env.notificationsEnabled}, DevMode=${env.developerOptionsEnabled}"
            }
            cmd == "network" || cmd == "wifi" -> inspectNetworkState(context)
            cmd == "devmode" -> {
                val snap = DeviceEnvironmentInspector.capture(context)
                "dev_enabled=${snap.developerOptionsEnabled}, adb_usb=${snap.usbAdbEnabled}, adb_wifi=${snap.wirelessAdbEnabled}"
            }
            cmd == "mdns" -> {
                val svc = MozukuServiceBridge.snapshot.value
                "status=${svc.statusLabel}, pairing=${svc.pairingHost}:${svc.pairingPort}, connect=${svc.activeHost}:${svc.activePort}"
            }
            cmd == "apps" -> {
                val count = PackageRepository(context).loadLauncherApps().size
                "Visible launcher packages: $count"
            }
            cmd == "sfx" -> MozukuSfxEngine.inspectAudioSystem(context)
            cmd == "vault" -> com.example.security.DeveloperVault.inspectVaultIntegrity()
            cmd == "selftest" -> {
                val res = DeveloperSelfTestRunner.runAllTests(context)
                val pass = res.count { it.passed }
                "SelfTest Suite: $pass/${res.size} passed -> " + res.joinToString("; ") { "${it.id}=${if (it.passed) "OK" else "FAIL"}" }
            }
            else -> "Unknown probe '$query'. Try: help, env, appinfo, memory, storage, selftest, sfx, vault"
        }

        MozukuLog.d("DiagnosticRunner", output)
        output
    }

    suspend fun runSystemCompatibilityProbe(context: Context): String = withContext(Dispatchers.IO) {
        MozukuLog.i("SystemProbe", "Running Android 17 / MagicOS 11 public API compatibility probe...")
        val env = DeviceEnvironmentInspector.capture(context)
        val net = inspectNetworkState(context)
        val summary = "SDK ${env.sdkInt} (${env.androidRelease}) • DevMode=${env.developerOptionsEnabled} • $net"
        MozukuLog.i("SystemProbe", summary)
        MozukuServiceBridge.updateSnapshot {
            it.copy(binderCheckSummary = summary)
        }
        summary
    }

    private fun inspectNetworkState(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "ConnectivityManager unavailable"
        val active = cm.activeNetwork ?: return "No active network"
        val caps = cm.getNetworkCapabilities(active) ?: return "Network capabilities unavailable"
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val cell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        return "WiFi=$wifi, Cellular=$cell"
    }
}
