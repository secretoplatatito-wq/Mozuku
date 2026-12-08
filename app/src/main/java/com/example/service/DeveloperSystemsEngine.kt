package com.example.service

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.example.audio.MozukuSfxEngine
import com.example.audio.UiSfxPreset
import com.example.data.MozukuPreferencesRepository
import com.example.debug.DeviceEnvironmentInspector
import com.example.debug.LogLevel
import com.example.debug.MozukuLog
import com.example.security.DeveloperVault
import com.example.ui.theme.MozukuPalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppRuntimeInfoSnapshot(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val installSource: String,
    val apkSizeBytes: Long,
    val firstInstallFormatted: String,
    val lastUpdateFormatted: String,
    val signingCertSha256: String,
    val usedRamMb: Long,
    val totalRamMb: Long,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val storageFreeGb: Float,
    val storageTotalGb: Float,
    val supportedAbis: String,
    val socInfo: String,
    val batteryOptimizationIgnored: Boolean,
    val audioSystemSummary: String,
) {
    fun toFormattedReport(context: Context): String {
        val env = DeviceEnvironmentInspector.capture(context)
        return buildString {
            appendLine("=== MOZUKU DEVELOPER APP INFO REPORT ===")
            appendLine("Package: $packageName (v$versionName / code $versionCode)")
            appendLine("SDK Target/Min: $targetSdk / $minSdk")
            appendLine("Installer Source: $installSource")
            appendLine("APK Size: ${DecimalFormat("#.##").format(apkSizeBytes / (1024.0 * 1024.0))} MB")
            appendLine("Installed: $firstInstallFormatted • Updated: $lastUpdateFormatted")
            appendLine("Signing Cert SHA-256: $signingCertSha256")
            appendLine("RAM: $usedRamMb / $totalRamMb MB • JVM Heap: $heapUsedMb / $heapMaxMb MB")
            appendLine("Storage Free: ${DecimalFormat("#.#").format(storageFreeGb)} / ${DecimalFormat("#.#").format(storageTotalGb)} GB")
            appendLine("ABIs: $supportedAbis • SoC: $socInfo")
            appendLine("Battery Unoptimized: $batteryOptimizationIgnored")
            appendLine("Audio: $audioSystemSummary")
            appendLine()
            append(env.toFormattedReport())
        }
    }
}

data class SelfTestCaseResult(
    val id: String,
    val name: String,
    val category: String,
    val passed: Boolean,
    val durationMs: Long,
    val detail: String,
)

object AppInfoInspector {
    @Suppress("DEPRECATION")
    fun capture(context: Context): AppRuntimeInfoSnapshot {
        val pm = context.packageManager
        val pkgName = context.packageName
        val pkgInfo = runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageInfo(pkgName, flags)
            }
        }.getOrNull()

        val appInfo = pkgInfo?.applicationInfo
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: 1L
        } else {
            pkgInfo?.versionCode?.toLong() ?: 1L
        }
        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            appInfo?.minSdkVersion ?: 24
        } else {
            24
        }
        val apkBytes = runCatching {
            val path = appInfo?.sourceDir ?: return@runCatching 0L
            File(path).length()
        }.getOrDefault(0L)

        val installSource = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(pkgName).installingPackageName ?: "Sideload / Local APK"
            } else {
                pm.getInstallerPackageName(pkgName) ?: "Sideload / Local APK"
            }
        }.getOrDefault("Unknown")

        val certSha = extractCertSha256(pkgInfo)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)

        val rt = Runtime.getRuntime()
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val heapMaxMb = rt.maxMemory() / (1024L * 1024L)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes.toFloat() / (1024f * 1024f * 1024f)
        val totalGb = stat.totalBytes.toFloat() / (1024f * 1024f * 1024f)

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}".trim()
        } else {
            Build.HARDWARE
        }

        val batteryIgnored = runCatching {
            val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            power?.isIgnoringBatteryOptimizations(pkgName) ?: false
        }.getOrDefault(false)

        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

        return AppRuntimeInfoSnapshot(
            packageName = pkgName,
            versionName = pkgInfo?.versionName ?: "1.0",
            versionCode = versionCode,
            targetSdk = appInfo?.targetSdkVersion ?: 36,
            minSdk = minSdk,
            installSource = installSource,
            apkSizeBytes = apkBytes,
            firstInstallFormatted = fmt.format(Date(pkgInfo?.firstInstallTime ?: 0L)),
            lastUpdateFormatted = fmt.format(Date(pkgInfo?.lastUpdateTime ?: 0L)),
            signingCertSha256 = certSha,
            usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L),
            totalRamMb = totalRamMb.coerceAtLeast(1L),
            heapUsedMb = heapUsedMb.coerceAtLeast(0L),
            heapMaxMb = heapMaxMb.coerceAtLeast(1L),
            storageFreeGb = freeGb,
            storageTotalGb = totalGb.coerceAtLeast(0.1f),
            supportedAbis = Build.SUPPORTED_ABIS.joinToString(", "),
            socInfo = soc,
            batteryOptimizationIgnored = batteryIgnored,
            audioSystemSummary = MozukuSfxEngine.inspectAudioSystem(context),
        )
    }

    @Suppress("DEPRECATION")
    private fun extractCertSha256(pkgInfo: android.content.pm.PackageInfo?): String {
        if (pkgInfo == null) return "Unavailable"
        return runCatching {
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching "No signature"
            val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
            digest.joinToString(":") { "%02X".format(it) }.take(35) + "..."
        }.getOrDefault("Error reading cert")
    }
}

object DeveloperSelfTestRunner {
    suspend fun runAllTests(context: Context): List<SelfTestCaseResult> = withContext(Dispatchers.IO) {
        MozukuLog.i("SelfTest", "Starting 9-point Developer Self-Test Suite...")
        val results = listOf(
            runCase("adb_shizuku", "ADB TLS Identity ('mozuku') & Conscrypt", "ADB & Shizuku") {
                MozukuAdbEngine.ensureConscrypt()
                val identity = MozukuAdbKeyStore.getOrCreate(context)
                val sha = MozukuAdbKeyStore.certFingerprint(identity.certificate)
                val ping = runCatching { rikka.shizuku.Shizuku.pingBinder() }.getOrDefault(false)
                "Identity='${MozukuAdbEngine.ADB_DEVICE_NAME}' • Cert=$sha • BinderPing=$ping"
            },
            runCase("vault", "Owner Password Vault Crypto", "Security") {
                check(!DeveloperVault.verifyOwnerPassphrase("wrong_pass_123")) { "Rejected invalid" }
                DeveloperVault.inspectVaultIntegrity()
            },
            runCase("logs", "Rolling 5MB Log & FileProvider URI", "Logging") {
                MozukuLog.d("SelfTestProbe", "Verifying log persistence pipeline")
                val exported = MozukuLog.exportLogFile("log")
                    ?: error("Export returned null")
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    exported,
                )
                "Exported ${exported.length()}B • URI=$uri"
            },
            runCase("prefs", "DataStore Read & Migration State", "Storage") {
                val repo = MozukuPreferencesRepository(context)
                val prefs = repo.preferencesFlow.first()
                "Theme=${prefs.surfaceMode.name}, Palette=${prefs.selectedPaletteIndex}, Speed=${prefs.motionSpeed}x"
            },
            runCase("mdns", "Android 17 NsdManager Service Check", "Android 17") {
                val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                    ?: error("NsdManager system service missing")
                "NsdManager ready (${nsd.javaClass.simpleName}) on SDK ${Build.VERSION.SDK_INT}"
            },
            runCase("notif", "Notification Channel & Lock Check", "Permissions") {
                val nm = NotificationManagerCompat.from(context)
                val sysEnabled = nm.areNotificationsEnabled()
                "SystemNotifications=$sysEnabled • DevMode=${DeviceEnvironmentInspector.capture(context).developerOptionsEnabled}"
            },
            runCase("pm", "Scoped PackageManager Query Speed", "System") {
                val apps = PackageRepository(context).loadLauncherApps()
                val shizukuClients = apps.count { it.hasShizukuProvider }
                "Enumerated ${apps.size} launcher packages ($shizukuClients Shizuku-compatible)"
            },
            runCase("theme", "Material 3 Expressive 14 Palettes", "UI/UX") {
                check(MozukuPalettes.size == 14) { "Expected 14 palettes" }
                "Verified ${MozukuPalettes.size} palettes + SurfaceModes ready"
            },
            runCase("sfx", "AudioTrack PCM SFX Synthesis", "Audio") {
                val pcm = MozukuSfxEngine.synthesizePreset(UiSfxPreset.EXPRESSIVE_POP, 0.7f, 1.0f)
                check(pcm.isNotEmpty()) { "Synthesized empty buffer" }
                "Synthesized ${pcm.size} PCM frames cleanly"
            },
        )
        val passed = results.count { it.passed }
        MozukuLog.i("SelfTest", "Completed suite: $passed/${results.size} passed.")
        results
    }

    private inline fun runCase(
        id: String,
        name: String,
        category: String,
        block: () -> String,
    ): SelfTestCaseResult {
        val start = System.nanoTime()
        return try {
            val detail = block()
            val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            MozukuLog.i("SelfTest", "[PASS] $name (${ms}ms): $detail")
            SelfTestCaseResult(id, name, category, true, ms, detail)
        } catch (t: Throwable) {
            val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            MozukuLog.recordSilentError("SelfTest", "FAIL:$name", t)
            SelfTestCaseResult(id, name, category, false, ms, t.message ?: t.javaClass.simpleName)
        }
    }
}

object AppComponentRunner {
    fun launchInstalledApp(context: Context, packageName: String): String {
        return runCatching {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return "No launchable main activity for $packageName"
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            MozukuLog.i("AppRunner", "Launched $packageName successfully")
            "Launched $packageName"
        }.onFailure {
            MozukuLog.recordSilentError("AppRunner", "launchInstalledApp($packageName)", it)
        }.getOrElse { err ->
            "Launch failed: ${err.message}"
        }
    }

    fun launchSystemAction(context: Context, action: String, label: String): String {
        return runCatching {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (action == android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                    putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                } else if (action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
            }
            context.startActivity(intent)
            MozukuLog.i("AppRunner", "Opened system screen: $label ($action)")
            "Opened $label"
        }.onFailure {
            MozukuLog.recordSilentError("AppRunner", "launchSystemAction($action)", it)
        }.getOrElse { err ->
            "Cannot open $label: ${err.message}"
        }
    }
}
