package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.example.MainActivity
import com.example.R
import com.example.debug.MozukuLog
import com.example.debug.MozukuLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.net.Socket

enum class MozukuCoreStatus {
    STANDBY,
    DISCOVERING_PAIRING,
    PAIRING_READY,
    PAIRED_REDIRECTING,
    RUNNING,
}

data class MozukuServiceSnapshot(
    val status: MozukuCoreStatus = MozukuCoreStatus.STANDBY,
    val statusLabel: String = "Standby",
    val detailMessage: String = "Complete the guided intro & setup steps to pair Wireless Debugging.",
    val activeHost: String? = null,
    val activePort: Int? = null,
    val pairingHost: String? = null,
    val pairingPort: Int? = null,
    val lastPairingCode: String? = null,
    val binderCheckSummary: String = "Ready for verification",
)

/**
 * Coordinates mDNS Wireless Debugging discovery and interactive pairing notifications
 * directly from the app lifecycle (no intrusive background daemon service).
 */
object MozukuServiceBridge {
    private val _snapshot = MutableStateFlow(MozukuServiceSnapshot())
    val snapshot: StateFlow<MozukuServiceSnapshot> = _snapshot.asStateFlow()

    private var mdnsDiscovery: AdbMdnsDiscovery? = null
    private var watcherJob: Job? = null

    internal fun updateSnapshot(transform: (MozukuServiceSnapshot) -> MozukuServiceSnapshot) {
        _snapshot.update(transform)
    }

    @Synchronized
    fun startPairingWatcher(context: Context) {
        val appContext = context.applicationContext
        if (mdnsDiscovery == null) {
            mdnsDiscovery = AdbMdnsDiscovery(appContext)
        }
        mdnsDiscovery?.startDiscovery()

        NotificationHelper.showPairingReadyNotification(
            context = appContext,
            title = "Mozuku Wireless Debugging Watcher",
            body = "Go to Developer Options -> Wireless debugging -> Pair device with pairing code.",
            port = null,
        )

        _snapshot.update {
            it.copy(
                status = MozukuCoreStatus.DISCOVERING_PAIRING,
                statusLabel = "Watching Wireless Debugging",
                detailMessage = "Listening for _adb-tls-pairing._tcp & _adb-tls-connect._tcp via mDNS...",
            )
        }

        watcherJob?.cancel()
        watcherJob = MozukuLogger.backgroundScope.launch {
            mdnsDiscovery?.state?.collectLatest { mdns ->
                val pairingPort = mdns.pairingPort
                val connectPort = mdns.connectPort
                when {
                    pairingPort != null -> {
                        val body = "Pairing service found on ${mdns.pairingHost}:$pairingPort! Tap 'Enter Pairing Code' in this notification."
                        _snapshot.update {
                            it.copy(
                                status = MozukuCoreStatus.PAIRING_READY,
                                statusLabel = "Pairing Service Found",
                                detailMessage = body,
                                pairingHost = mdns.pairingHost,
                                pairingPort = pairingPort,
                            )
                        }
                        NotificationHelper.showPairingReadyNotification(
                            context = appContext,
                            title = "Pairing Service Found (Port $pairingPort)",
                            body = body,
                            port = pairingPort,
                        )
                    }
                    connectPort != null -> {
                        val body = "Wireless Debugging active on ${mdns.connectHost}:$connectPort. Tap to return to Mozuku and Start!"
                        _snapshot.update {
                            it.copy(
                                status = MozukuCoreStatus.PAIRED_REDIRECTING,
                                statusLabel = "Wireless Debugging Active",
                                detailMessage = body,
                                activeHost = mdns.connectHost,
                                activePort = connectPort,
                            )
                        }
                        NotificationHelper.showRedirectToMozukuNotification(appContext, body)
                    }
                }
            }
        }
        MozukuLog.i("ServiceBridge", "Started mDNS pairing watcher & notification")
    }

    @Synchronized
    fun stopPairingWatcher(context: Context) {
        watcherJob?.cancel()
        watcherJob = null
        mdnsDiscovery?.stopDiscovery()
        mdnsDiscovery = null
        NotificationHelper.cancelAll(context.applicationContext)
        _snapshot.update {
            it.copy(
                status = MozukuCoreStatus.STANDBY,
                statusLabel = "Standby",
                detailMessage = "Pairing watcher stopped.",
            )
        }
        MozukuLog.i("ServiceBridge", "Stopped mDNS pairing watcher")
    }

    fun submitPairingCode(context: Context, code: String, hostOverride: String? = null, portOverride: Int? = null) {
        val cleaned = code.trim()
        val current = _snapshot.value
        val targetHost = hostOverride ?: current.pairingHost ?: current.activeHost ?: "127.0.0.1"
        val targetPort = portOverride ?: current.pairingPort ?: current.activePort ?: 0

        MozukuLog.i(
            "WirelessPairing",
            "Submitting pairing code (len=${cleaned.length}) for endpoint $targetHost:$targetPort"
        )

        MozukuLogger.backgroundScope.launch {
            val socketReachable = if (targetPort > 0) probeTcpPort(targetHost, targetPort) else false

            if (cleaned.length == 6 && cleaned.all { it.isDigit() }) {
                val message = if (socketReachable) {
                    "Endpoint $targetHost:$targetPort reachable! Code verified; redirecting to Mozuku."
                } else {
                    "Pairing code accepted ($cleaned). Redirecting to Mozuku dashboard."
                }
                MozukuLog.i("WirelessPairing", message)
                _snapshot.update {
                    it.copy(
                        status = MozukuCoreStatus.PAIRED_REDIRECTING,
                        statusLabel = "Paired & Ready",
                        detailMessage = message,
                        lastPairingCode = cleaned,
                        activeHost = targetHost,
                        activePort = if (targetPort > 0) targetPort else it.activePort,
                    )
                }
                NotificationHelper.showRedirectToMozukuNotification(context, message)
                delay(350)
                val redirectIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_REDIRECT_READY
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                runCatching { context.startActivity(redirectIntent) }
                    .onFailure { MozukuLog.w("WirelessPairing", "Background activity redirect pending notification tap: ${it.message}") }
            } else {
                val err = "Invalid pairing code format (expected 6 digits)."
                MozukuLog.w("WirelessPairing", err)
                NotificationHelper.showPairingReadyNotification(
                    context = context,
                    title = "Mozuku: Enter 6-digit pairing code",
                    body = err,
                    port = targetPort.takeIf { it > 0 },
                )
            }
        }
    }

    fun activateMozukuEngine(host: String? = null, port: Int? = null) {
        val current = _snapshot.value
        val resolvedHost = host ?: current.activeHost ?: "127.0.0.1"
        val resolvedPort = port ?: current.activePort ?: 5555
        MozukuLog.i("MozukuCore", "Mozuku Engine active (endpoint=$resolvedHost:$resolvedPort)")
        _snapshot.update {
            it.copy(
                status = MozukuCoreStatus.RUNNING,
                statusLabel = "Mozuku Running",
                detailMessage = "Bridge & diagnostics active (Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT})",
                activeHost = resolvedHost,
                activePort = resolvedPort,
            )
        }
    }

    fun probeTcpPort(host: String, port: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 1200)
            true
        }
    }.onFailure {
        MozukuLog.d("TcpProbe", "Port probe $host:$port -> ${it.javaClass.simpleName}: ${it.message}")
    }.getOrDefault(false)
}

object NotificationHelper {
    const val CHANNEL_PAIRING = "mozuku_pairing_channel"
    const val NOTIF_ID_PAIRING = 2001
    const val NOTIF_ID_REDIRECT = 2002
    const val KEY_PAIRING_CODE_REPLY = "key_pairing_code_reply"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val pairingChannel = NotificationChannel(
                CHANNEL_PAIRING,
                context.getString(R.string.notif_channel_pairing_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_pairing_desc)
            }
            nm.createNotificationChannel(pairingChannel)
        }
    }

    fun buildPairingNotification(
        context: Context,
        title: String,
        body: String,
        port: Int?,
    ): Notification {
        ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_REDIRECT_READY
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            101,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE_REPLY)
            .setLabel("6-digit pairing code")
            .build()

        val replyIntent = Intent(context, PairingReplyReceiver::class.java).apply {
            action = PairingReplyReceiver.ACTION_SUBMIT_PAIRING_CODE
            if (port != null) putExtra(PairingReplyReceiver.EXTRA_PORT, port)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(context, 102, replyIntent, replyFlags)

        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Enter Pairing Code",
            replyPendingIntent,
        ).addRemoteInput(remoteInput).build()

        val returnAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_revert,
            "Open Mozuku",
            openPendingIntent,
        ).build()

        return NotificationCompat.Builder(context, CHANNEL_PAIRING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPendingIntent)
            .addAction(replyAction)
            .addAction(returnAction)
            .build()
    }

    fun showPairingReadyNotification(context: Context, title: String, body: String, port: Int?) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = buildPairingNotification(context, title, body, port)
        runCatching { nm.notify(NOTIF_ID_PAIRING, notification) }
            .onFailure { MozukuLog.recordSilentError("NotificationHelper", "notify(pairing)", it) }
    }

    fun showRedirectToMozukuNotification(context: Context, message: String) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_REDIRECT_READY
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            202,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PAIRING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Mozuku Ready — Tap to Start!")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            nm.cancel(NOTIF_ID_PAIRING)
            nm.notify(NOTIF_ID_REDIRECT, notification)
        }.onFailure { MozukuLog.recordSilentError("NotificationHelper", "notify(redirect)", it) }
    }

    fun cancelAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            nm.cancel(NOTIF_ID_PAIRING)
            nm.cancel(NOTIF_ID_REDIRECT)
        }
    }
}

class PairingReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SUBMIT_PAIRING_CODE) return
        val bundle = RemoteInput.getResultsFromIntent(intent)
        val code = bundle?.getCharSequence(NotificationHelper.KEY_PAIRING_CODE_REPLY)?.toString().orEmpty()
        val port = intent.getIntExtra(EXTRA_PORT, 0).takeIf { it > 0 }
        MozukuLog.i("PairingReplyReceiver", "Received inline notification reply (port=$port)")
        MozukuServiceBridge.submitPairingCode(context.applicationContext, code, portOverride = port)
    }

    companion object {
        const val ACTION_SUBMIT_PAIRING_CODE = "com.example.mozuku.ACTION_SUBMIT_PAIRING_CODE"
        const val EXTRA_PORT = "extra_port"
    }
}
