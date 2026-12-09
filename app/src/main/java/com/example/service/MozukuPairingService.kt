package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.debug.MozukuLog

/**
 * True Foreground Service (shortService) that keeps NsdManager mDNS discovery and the
 * inline Wireless Debugging pairing notification alive while the user switches out of
 * Mozuku into System Settings -> Developer Options (no floating window needed).
 */
class MozukuPairingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                MozukuLog.i(TAG, "Stopping foreground pairing monitor")
                MozukuServiceBridge.stopMdnsOnly()
                NotificationHelper.cancelPairingNotification(this)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val snap = MozukuServiceBridge.snapshot.value
        val title = if (snap.pairingPort != null) {
            "Pairing Ready (Port ${snap.pairingPort})"
        } else {
            "Mozuku Wireless Debugging Watcher"
        }
        val body = if (snap.pairingPort != null) {
            "Tap 'Enter Pairing Code' and type the 6-digit Wireless Debugging code."
        } else {
            "Open Settings -> Developer Options -> Wireless debugging -> Pair device with pairing code."
        }
        val notification = NotificationHelper.buildPairingNotification(
            context = this,
            title = title,
            body = body,
            port = snap.pairingPort,
            host = snap.pairingHost,
        )

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NotificationHelper.NOTIF_ID_PAIRING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
                )
            } else {
                startForeground(NotificationHelper.NOTIF_ID_PAIRING, notification)
            }
        }.onFailure { err ->
            MozukuLog.w(TAG, "startForeground fallback notify: ${err.message}")
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || err !is ForegroundServiceStartNotAllowedException) {
                MozukuLog.recordSilentError(TAG, "startForeground", err)
            }
            NotificationHelper.showPairingReadyNotification(this, title, body, snap.pairingPort, snap.pairingHost)
        }

        MozukuServiceBridge.ensureMdnsWatcherActive(this)
        return START_REDELIVER_INTENT
    }

    override fun onTimeout(startId: Int) {
        MozukuLog.w(TAG, "shortService 3-min window reached; detaching pairing monitor")
        MozukuServiceBridge.stopMdnsOnly()
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        onTimeout(startId)
    }

    override fun onDestroy() {
        super.onDestroy()
        MozukuServiceBridge.stopMdnsOnly()
    }

    companion object {
        private const val TAG = "MozukuPairingService"
        const val ACTION_START = "com.example.mozuku.pairing.ACTION_START"
        const val ACTION_STOP = "com.example.mozuku.pairing.ACTION_STOP"

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, MozukuPairingService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }.onFailure { err ->
                MozukuLog.recordSilentError(TAG, "ContextCompat.startForegroundService", err)
                NotificationHelper.showPairingReadyNotification(
                    appCtx,
                    "Mozuku Wireless Debugging Watcher",
                    "Tap 'Enter Pairing Code' once Wireless Debugging pairing dialog is open.",
                    null,
                )
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, MozukuPairingService::class.java))
            }
        }
    }
}
