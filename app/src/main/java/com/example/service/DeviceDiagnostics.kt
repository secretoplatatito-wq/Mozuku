package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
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
    suspend fun runShellCommand(command: String): String = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return@withContext "Empty command."
        MozukuLog.i("CommandRunner", "$ $trimmed")
        val result = runCatching {
            val process = ProcessBuilder("sh", "-c", trimmed)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            val summary = buildString {
                if (output.isNotBlank()) {
                    appendLine(output.trimEnd())
                }
                append("[exit code: $exitCode]")
            }
            MozukuLog.d("CommandRunner", summary)
            summary
        }.getOrElse { t ->
            MozukuLog.recordSilentError("CommandRunner", "exec($trimmed)", t)
            "Error: ${t.javaClass.simpleName}: ${t.message}"
        }
        result
    }

    suspend fun runBinderAndSystemProbe(context: Context): String = withContext(Dispatchers.IO) {
        MozukuLog.i("BinderProbe", "Running Android 17 / MagicOS 11 Binder & System probe...")
        val env = DeviceEnvironmentInspector.capture(context)
        MozukuLog.d("BinderProbe", env.toFormattedReport())

        // Safely probe android.os.ServiceManager for Shizuku/Mozuku binder visibility
        val binderResult = MozukuLog.safeReflect("BinderProbe", "ServiceManager.checkService(user_service)") {
            val smClass = Class.forName("android.os.ServiceManager")
            val checkService = smClass.getMethod("checkService", String::class.java)
            val shizukuBinder = checkService.invoke(null, "shizuku")
            val activityBinder = checkService.invoke(null, Context.ACTIVITY_SERVICE)
            "shizuku_binder=${shizukuBinder != null}, activity_binder=${activityBinder != null}"
        }

        val summary = binderResult.fold(
            onSuccess = {
                MozukuLog.i("BinderProbe", "Binder reflection check succeeded: $it")
                it
            },
            onFailure = {
                "Restricted on current OS policy (${it.javaClass.simpleName}); fallback active"
            }
        )

        MozukuServiceBridge.updateSnapshot {
            it.copy(binderCheckSummary = summary)
        }
        summary
    }
}
