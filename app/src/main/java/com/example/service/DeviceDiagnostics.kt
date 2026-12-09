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

import rikka.shizuku.Shizuku

data class InstalledAppItem(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val icon: Drawable?,
    val isSystemApp: Boolean,
    val hasShizukuProvider: Boolean = false,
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
                val flags = (PackageManager.GET_PROVIDERS or
                    PackageManager.GET_META_DATA or
                    PackageManager.GET_PERMISSIONS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, flags)
                }
            }.getOrNull()
            val version = pkgInfo?.versionName ?: "1.0"
            val isSys = ((info.activityInfo?.applicationInfo?.flags ?: 0) and
                android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            val shizukuProvider = runCatching {
                val directResolve = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.resolveContentProvider("$pkg.shizuku", PackageManager.ComponentInfoFlags.of(0L)) != null
                } else {
                    @Suppress("DEPRECATION")
                    pm.resolveContentProvider("$pkg.shizuku", 0) != null
                }
                val hasDeclaredProvider = pkgInfo?.providers?.any { p ->
                    (p.authority?.endsWith(".shizuku") == true) ||
                        p.name == "rikka.shizuku.ShizukuProvider"
                } == true
                val hasPermission = pkgInfo?.requestedPermissions?.contains(
                    "moe.shizuku.manager.permission.API_V23"
                ) == true
                val hasV3Meta = pkgInfo?.applicationInfo?.metaData?.getBoolean(
                    "moe.shizuku.client.V3_SUPPORT",
                    false,
                ) == true
                directResolve || hasDeclaredProvider || hasPermission || hasV3Meta
            }.getOrDefault(false)

            InstalledAppItem(
                appName = label,
                packageName = pkg,
                versionName = version,
                icon = icon,
                isSystemApp = isSys,
                hasShizukuProvider = shizukuProvider,
            )
        }.sortedWith(
            compareByDescending<InstalledAppItem> { it.hasShizukuProvider }
                .thenBy { it.appName.lowercase() }
        )

        val elapsed = System.currentTimeMillis() - startMs
        val shizukuCount = apps.count { it.hasShizukuProvider }
        MozukuLog.i(
            "PackageManager",
            "Queried ${apps.size} launcher apps ($shizukuCount Shizuku-compatible) in ${elapsed}ms (SDK ${Build.VERSION.SDK_INT})"
        )
        apps
    }
}

object DiagnosticRunner {
    suspend fun runDiagnosticQuery(context: Context, query: String): String = withContext(Dispatchers.IO) {
        val raw = query.trim()
        val cmd = raw.lowercase()
        MozukuLog.i("DiagnosticRunner", "> $raw")

        val output = when {
            cmd.isEmpty() -> "Try: env, adb, shizuku, binder, appinfo, memory, storage, permissions, network, devmode, mdns, apps, sfx, vault, selftest, help"
            cmd == "help" -> "Probes: adb | shizuku | binder | env | appinfo | memory | storage | permissions | network | devmode | mdns | apps | sfx | vault | selftest | shell <cmd>"
            cmd == "adb" -> {
                val id = MozukuAdbKeyStore.getOrCreate(context)
                val connected = MozukuAdbEngine.isAdbConnected(context)
                val svc = MozukuServiceBridge.snapshot.value
                "Identity='${MozukuAdbEngine.ADB_DEVICE_NAME}' • CertSHA=${MozukuAdbKeyStore.certFingerprint(id.certificate)} • Connected=$connected • PairedHost=${svc.activeHost}:${svc.activePort}"
            }
            cmd == "shizuku" || cmd == "binder" -> {
                val ping = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                if (ping) {
                    val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
                    val ver = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
                    val se = runCatching { Shizuku.getSELinuxContext() }.getOrDefault("?")
                    "Mozuku Built-in Core ACTIVE • ping=true • uid=$uid • api=v$ver • selinux=$se"
                } else {
                    "Mozuku Built-in Core STANDBY (ping=false). Pair 'mozuku' & tap Start Mozuku."
                }
            }
            cmd.startsWith("shell ") -> {
                val shellCmd = raw.removePrefix("shell ").removePrefix("SHELL ").trim()
                if (!MozukuAdbEngine.isAdbConnected(context)) {
                    "ADB-over-TLS not connected. Pair & connect Wireless Debugging first."
                } else {
                    val res = MozukuAdbEngine.runShellCommand(context, shellCmd)
                    if (res.success) res.output.ifBlank { "(empty output)" } else "ADB error: ${res.error}"
                }
            }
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
                val all = PackageRepository(context).loadLauncherApps()
                val shizukuApps = all.filter { it.hasShizukuProvider }.joinToString { it.packageName }
                "Visible launcher apps: ${all.size} • Shizuku clients: ${shizukuApps.ifBlank { "none detected" }}"
            }
            cmd == "sfx" -> MozukuSfxEngine.inspectAudioSystem(context)
            cmd == "vault" -> com.example.security.DeveloperVault.inspectVaultIntegrity()
            cmd == "selftest" -> {
                val res = DeveloperSelfTestRunner.runAllTests(context)
                val pass = res.count { it.passed }
                "SelfTest Suite: $pass/${res.size} passed -> " + res.joinToString("; ") { "${it.id}=${if (it.passed) "OK" else "FAIL"}" }
            }
            else -> "Unknown probe '$query'. Try: help, adb, shizuku, env, appinfo, memory, storage, selftest, sfx, vault"
        }

        MozukuLog.d("DiagnosticRunner", output)
        output
    }

    suspend fun runSystemCompatibilityProbe(context: Context): String = withContext(Dispatchers.IO) {
        MozukuLog.i("SystemProbe", "Running Android 17 / MagicOS 11 & Shizuku compatibility probe...")
        val env = DeviceEnvironmentInspector.capture(context)
        val net = inspectNetworkState(context)
        val adbOk = MozukuAdbEngine.isAdbConnected(context)
        val binderOk = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val uid = if (binderOk) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        val summary = "SDK ${env.sdkInt} (${env.androidRelease}) • ADB=$adbOk • ShizukuBinder=$binderOk (UID=$uid) • $net"
        MozukuLog.i("SystemProbe", summary)
        MozukuServiceBridge.updateSnapshot {
            it.copy(
                adbConnected = adbOk,
                shizukuBinderActive = binderOk,
                shizukuServerUid = uid,
                binderCheckSummary = summary,
            )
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
