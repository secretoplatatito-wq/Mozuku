package com.example.debug

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class DeviceEnvironmentSnapshot(
    val manufacturer: String,
    val model: String,
    val device: String,
    val androidRelease: String,
    val sdkInt: Int,
    val codename: String,
    val magicOsVersion: String,
    val buildDisplay: String,
    val pid: Int,
    val notificationsEnabled: Boolean,
    val postNotificationsGranted: Boolean,
    val developerOptionsEnabled: Boolean,
    val wirelessAdbEnabled: Boolean?,
    val usbAdbEnabled: Boolean?,
    val isAndroid17OrNewer: Boolean,
    val isHonorMagicOs: Boolean,
) {
    fun toFormattedReport(): String = buildString {
        appendLine("Device           : $manufacturer $model ($device)")
        appendLine("Android OS       : Android $androidRelease (SDK $sdkInt, codename=$codename)")
        appendLine("Android 17+ Ready: $isAndroid17OrNewer")
        appendLine("MagicOS / OEM    : $magicOsVersion (Honor/MagicOS=$isHonorMagicOs)")
        appendLine("Build Display    : $buildDisplay")
        appendLine("Process PID      : $pid")
        appendLine("Notifications    : systemEnabled=$notificationsEnabled, permissionGranted=$postNotificationsGranted")
        appendLine("Developer Mode   : enabled=$developerOptionsEnabled")
        appendLine("ADB / Wireless   : adb_enabled=$usbAdbEnabled, adb_wifi_enabled=$wirelessAdbEnabled")
    }
}

object DeviceEnvironmentInspector {

    fun capture(context: Context): DeviceEnvironmentSnapshot {
        val isMagicOs = Build.MANUFACTURER.equals("HONOR", ignoreCase = true) ||
            Build.BRAND.equals("HONOR", ignoreCase = true) ||
            (Build.DISPLAY?.contains("Magic", ignoreCase = true) == true)

        val magicVersion = if (isMagicOs) {
            Build.DISPLAY?.takeIf { it.isNotBlank() } ?: "Honor MagicOS"
        } else {
            "${Build.MANUFACTURER} (${Build.DISPLAY ?: "AOSP"})"
        }

        val notificationsEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)

        val postNotificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            notificationsEnabled
        }

        val devEnabled = runCatching {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
            ) == 1
        }.getOrDefault(false)

        val adbWifi = runCatching {
            Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", -1)
        }.getOrNull()?.takeIf { it >= 0 }?.let { it == 1 }

        val adbUsb = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, -1)
        }.getOrNull()?.takeIf { it >= 0 }?.let { it == 1 }

        val codename = Build.VERSION.CODENAME
        val isAndroid17 = Build.VERSION.SDK_INT >= 36 ||
            codename.equals("CinnamonBun", ignoreCase = true) ||
            Build.VERSION.RELEASE.startsWith("17")

        return DeviceEnvironmentSnapshot(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            device = Build.DEVICE,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            codename = codename,
            magicOsVersion = magicVersion,
            buildDisplay = Build.DISPLAY ?: "Unknown",
            pid = Process.myPid(),
            notificationsEnabled = notificationsEnabled,
            postNotificationsGranted = postNotificationsGranted,
            developerOptionsEnabled = devEnabled,
            wirelessAdbEnabled = adbWifi,
            usbAdbEnabled = adbUsb,
            isAndroid17OrNewer = isAndroid17,
            isHonorMagicOs = isMagicOs,
        )
    }
}
