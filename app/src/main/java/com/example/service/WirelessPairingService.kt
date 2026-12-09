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
import com.example.data.MozukuPreferencesRepository
import com.example.debug.MozukuLog
import com.example.debug.MozukuLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.net.InetSocketAddress
import java.net.Socket

enum class MozukuCoreStatus {
    STANDBY,
    DISCOVERING_PAIRING,
    PAIRING_READY,
    CONNECT_PORT_READY,
    PAIRED_REDIRECTING,
    RUNNING,
}

data class MozukuServiceSnapshot(
    val status: MozukuCoreStatus = MozukuCoreStatus.STANDBY,
    val statusLabel: String = "Standby",
    val detailMessage: String = "Pair Wireless Debugging ('mozuku') to start Mozuku's built-in UID-2000 engine.",
    val activeHost: String? = null,
    val activePort: Int? = null,
    val pairingHost: String? = null,
    val pairingPort: Int? = null,
    val lastPairingCode: String? = null,
    val adbPaired: Boolean = false,
    val adbConnected: Boolean = false,
    val shizukuBinderActive: Boolean = false,
    val shizukuServerUid: Int = -1,
    val shizukuApiVersion: Int = -1,
    val lastServerOutput: String? = null,
    val binderCheckSummary: String = "Standby — start Mozuku engine via Wireless Debugging or Root",
)

/**
 * Coordinates background foreground-service mDNS Wireless Debugging discovery,
 * real SPAKE2+TLS pairing ('mozuku'), ADB-over-TLS shell startup, and live
 * self-contained UID-2000 Binder monitoring.
 */
object MozukuServiceBridge {
    private val _snapshot = MutableStateFlow(MozukuServiceSnapshot())
    val snapshot: StateFlow<MozukuServiceSnapshot> = _snapshot.asStateFlow()

    private var mdnsDiscovery: AdbMdnsDiscovery? = null
    private var watcherJob: Job? = null
    private var shizukuListenersRegistered = false

    internal fun updateSnapshot(transform: (MozukuServiceSnapshot) -> MozukuServiceSnapshot) {
        _snapshot.update(transform)
    }

    @android.annotation.SuppressLint("RestrictedApi")
    @Synchronized
    fun initShizukuListeners(context: Context) {
        MozukuAdbKeyStore.getOrCreate(context.applicationContext)
        MozukuAdbEngine.ensureConscrypt()
        if (shizukuListenersRegistered) return
        shizukuListenersRegistered = true

        runCatching {
            Shizuku.addBinderReceivedListenerSticky {
                val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
                val ver = if (alive) runCatching { Shizuku.getVersion() }.getOrDefault(-1) else -1
                val patch = if (alive) runCatching { Shizuku.getServerPatchVersion() }.getOrDefault(0) else 0
                MozukuLog.i("MozukuCoreBinder", "Mozuku Core Binder RECEIVED! ping=$alive uid=$uid api=v$ver.$patch")
                _snapshot.update {
                    it.copy(
                        shizukuBinderActive = alive,
                        shizukuServerUid = uid,
                        shizukuApiVersion = ver,
                        status = if (alive) MozukuCoreStatus.RUNNING else it.status,
                        statusLabel = if (alive) "Mozuku Active (UID $uid)" else it.statusLabel,
                        binderCheckSummary = if (alive) {
                            "Mozuku Core LIVE (UID=$uid • API v$ver.$patch)"
                        } else {
                            "Built-in Core Standby"
                        },
                    )
                }
            }
            Shizuku.addBinderDeadListener {
                MozukuLog.w("MozukuCoreBinder", "Mozuku Core Binder DEAD callback fired")
                _snapshot.update {
                    it.copy(
                        shizukuBinderActive = false,
                        shizukuServerUid = -1,
                        binderCheckSummary = "Mozuku Core stopped — reconnect Wireless Debugging",
                    )
                }
            }
        }.onFailure {
            MozukuLog.recordSilentError("MozukuCoreBinder", "registerListeners", it)
        }
    }

    @android.annotation.SuppressLint("RestrictedApi")
    fun refreshBinderStatus() {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        val ver = if (alive) runCatching { Shizuku.getVersion() }.getOrDefault(-1) else -1
        val patch = if (alive) runCatching { Shizuku.getServerPatchVersion() }.getOrDefault(0) else 0
        _snapshot.update {
            it.copy(
                shizukuBinderActive = alive,
                shizukuServerUid = uid,
                shizukuApiVersion = ver,
                status = if (alive) MozukuCoreStatus.RUNNING else it.status,
                binderCheckSummary = if (alive) {
                    "Mozuku Core LIVE (UID=$uid • API v$ver.$patch)"
                } else if (it.adbConnected) {
                    "ADB TLS connected — booting Mozuku UID-2000 daemon"
                } else {
                    "Standby — pair or connect Wireless Debugging"
                },
            )
        }
    }

    /**
     * Starts a foreground shortService so mDNS discovery and pairing notifications
     * pop reliably in the background while user opens Developer Options (no floating window needed).
     */
    fun startPairingWatcher(context: Context) {
        val appContext = context.applicationContext
        initShizukuListeners(appContext)
        MozukuPairingService.start(appContext)
    }

    @Synchronized
    internal fun ensureMdnsWatcherActive(context: Context) {
        val appContext = context.applicationContext
        initShizukuListeners(appContext)
        if (mdnsDiscovery == null) {
            mdnsDiscovery = AdbMdnsDiscovery(appContext)
        }
        mdnsDiscovery?.startDiscovery()

        _snapshot.update { cur ->
            val keepRunningStatus = cur.shizukuBinderActive || cur.status == MozukuCoreStatus.RUNNING
            cur.copy(
                status = if (keepRunningStatus) cur.status else MozukuCoreStatus.DISCOVERING_PAIRING,
                statusLabel = if (keepRunningStatus) cur.statusLabel else "Watching Wireless Debugging",
                detailMessage = "Background watcher active — open Developer Options -> Wireless debugging -> Pair with code.",
            )
        }

        if (watcherJob?.isActive == true) return
        watcherJob = MozukuLogger.backgroundScope.launch {
            mdnsDiscovery?.state?.collect { mdns ->
                val pairingPort = mdns.pairingPort
                val connectPort = mdns.connectPort
                _snapshot.update { cur ->
                    cur.copy(
                        pairingHost = mdns.pairingHost ?: cur.pairingHost,
                        pairingPort = pairingPort ?: cur.pairingPort,
                        activeHost = mdns.connectHost ?: cur.activeHost,
                        activePort = connectPort ?: cur.activePort,
                    )
                }

                when {
                    pairingPort != null -> {
                        val host = mdns.pairingHost ?: "127.0.0.1"
                        val body = "Pairing service found on $host:$pairingPort! Tap 'Enter Pairing Code' to pair as 'mozuku'."
                        _snapshot.update {
                            it.copy(
                                status = MozukuCoreStatus.PAIRING_READY,
                                statusLabel = "Pairing Service Found",
                                detailMessage = body,
                                pairingHost = host,
                                pairingPort = pairingPort,
                            )
                        }
                        NotificationHelper.showPairingReadyNotification(
                            context = appContext,
                            title = "Pairing Found (Port $pairingPort)",
                            body = body,
                            port = pairingPort,
                            host = host,
                            alertOnce = false,
                        )
                    }
                    connectPort != null -> {
                        val host = mdns.connectHost ?: "127.0.0.1"
                        val body = "Wireless Debugging active on $host:$connectPort."
                        _snapshot.update {
                            it.copy(
                                status = if (it.shizukuBinderActive) MozukuCoreStatus.RUNNING else MozukuCoreStatus.CONNECT_PORT_READY,
                                statusLabel = if (it.shizukuBinderActive) "Mozuku Active (UID ${it.shizukuServerUid})" else "ADB Port Detected ($connectPort)",
                                detailMessage = body,
                                activeHost = host,
                                activePort = connectPort,
                            )
                        }
                    }
                }
            }
        }
        MozukuLog.i("ServiceBridge", "Started background FGS mDNS pairing watcher & notification")
    }

    @Synchronized
    internal fun stopMdnsOnly() {
        watcherJob?.cancel()
        watcherJob = null
        mdnsDiscovery?.stopDiscovery()
        mdnsDiscovery = null
    }

    @Synchronized
    fun stopPairingWatcher(context: Context) {
        val appContext = context.applicationContext
        stopMdnsOnly()
        MozukuPairingService.stop(appContext)
        NotificationHelper.cancelAll(appContext)
        _snapshot.update {
            it.copy(
                status = if (it.shizukuBinderActive) MozukuCoreStatus.RUNNING else MozukuCoreStatus.STANDBY,
                statusLabel = if (it.shizukuBinderActive) "Mozuku Active (UID ${it.shizukuServerUid})" else "Standby",
                detailMessage = "Pairing watcher stopped.",
            )
        }
        MozukuLog.i("ServiceBridge", "Stopped mDNS pairing watcher")
    }

    fun submitPairingCode(context: Context, code: String, hostOverride: String? = null, portOverride: Int? = null) {
        val appContext = context.applicationContext
        val cleaned = code.trim()
        val current = _snapshot.value
        val targetHost = hostOverride ?: current.pairingHost ?: "127.0.0.1"
        val targetPort = portOverride ?: current.pairingPort ?: 0

        if (cleaned.length != 6 || !cleaned.all { it.isDigit() }) {
            val err = "Invalid pairing code format (expected 6 digits)."
            MozukuLog.w("WirelessPairing", err)
            NotificationHelper.showPairingReadyNotification(
                context = appContext,
                title = "Mozuku: Enter 6-digit pairing code",
                body = err,
                port = targetPort.takeIf { it > 0 },
                host = targetHost,
                alertOnce = false,
            )
            return
        }

        if (targetPort <= 0) {
            val err = "No active Wireless Debugging pairing port detected yet. Keep Developer Options -> 'Pair device with pairing code' open."
            MozukuLog.w("WirelessPairing", err)
            _snapshot.update { it.copy(detailMessage = err) }
            NotificationHelper.showPairingReadyNotification(appContext, "Open Pairing Code Dialog", err, null)
            return
        }

        MozukuLog.i(
            "WirelessPairing",
            "Executing SPAKE2+TLS pairing at $targetHost:$targetPort (code len=${cleaned.length}) as 'mozuku'"
        )
        _snapshot.update {
            it.copy(
                statusLabel = "Pairing as 'mozuku'...",
                detailMessage = "Performing SPAKE2+TLS handshake at $targetHost:$targetPort...",
            )
        }

        MozukuLogger.backgroundScope.launch {
            val pairResult = MozukuAdbEngine.pairWithCode(appContext, targetHost, targetPort, cleaned)
            if (pairResult.isFailure) {
                val msg = "Pairing failed: ${pairResult.exceptionOrNull()?.message ?: "Handshake rejected (re-open pairing code dialog and retry)"}"
                MozukuLog.e("WirelessPairing", msg)
                _snapshot.update {
                    it.copy(
                        adbPaired = false,
                        status = MozukuCoreStatus.PAIRING_READY,
                        statusLabel = "Pairing Failed",
                        detailMessage = msg,
                    )
                }
                NotificationHelper.showPairingReadyNotification(
                    context = appContext,
                    title = "Pairing Failed — Retry Code",
                    body = msg,
                    port = targetPort,
                    host = targetHost,
                    alertOnce = false,
                )
                return@launch
            }

            // Real SPAKE2 pairing succeeded! Device now appears as "mozuku" in Paired devices.
            val successMsg = pairResult.getOrDefault("Paired 'mozuku' in Wireless Debugging!")
            _snapshot.update {
                it.copy(
                    adbPaired = true,
                    lastPairingCode = cleaned,
                    status = MozukuCoreStatus.PAIRED_REDIRECTING,
                    statusLabel = "Paired as 'mozuku'",
                    detailMessage = "$successMsg Starting Mozuku UID-2000 engine...",
                )
            }

            // Let adbd commit keys & bring up TLS connect service, then connect + start UID-2000 server
            delay(650)
            connectAndStartServerInternal(appContext)
            MozukuPairingService.stop(appContext)

            val snapNow = _snapshot.value
            NotificationHelper.showRedirectToMozukuNotification(
                appContext,
                snapNow.detailMessage,
            )

            val shouldAutoRedirect = runCatching {
                MozukuPreferencesRepository(appContext).preferencesFlow.first().autoRedirectOnPair
            }.getOrDefault(true)

            if (shouldAutoRedirect) {
                delay(250)
                val redirectIntent = Intent(appContext, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_REDIRECT_READY
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                runCatching { appContext.startActivity(redirectIntent) }
                    .onFailure { MozukuLog.w("WirelessPairing", "Background activity redirect via notification tap: ${it.message}") }
            }
        }
    }

    fun activateMozukuEngine(context: Context? = null, host: String? = null, port: Int? = null) {
        val ctx = context?.applicationContext ?: return
        initShizukuListeners(ctx)
        MozukuLogger.backgroundScope.launch {
            connectAndStartServerInternal(ctx, host, port)
        }
    }

    private suspend fun connectAndStartServerInternal(
        appContext: Context,
        hostOverride: String? = null,
        portOverride: Int? = null,
    ) {
        val cur = _snapshot.value
        val host = hostOverride ?: cur.activeHost
        val port = portOverride ?: cur.activePort

        _snapshot.update {
            it.copy(
                statusLabel = "Connecting ADB-over-TLS...",
                detailMessage = "Connecting to _adb-tls-connect._tcp${if (port != null) " ($host:$port)" else ""}...",
            )
        }

        val connectResult = MozukuAdbEngine.connectWirelessAdb(appContext, host, port)
        if (connectResult.isFailure) {
            val err = connectResult.exceptionOrNull()?.message ?: "ADB TLS connect failed"
            MozukuLog.w("MozukuCore", "connectAndStartServer: $err")
            _snapshot.update {
                it.copy(
                    adbConnected = false,
                    status = if (it.shizukuBinderActive) MozukuCoreStatus.RUNNING else MozukuCoreStatus.STANDBY,
                    statusLabel = if (it.adbPaired) "Paired ('mozuku') • Connect Needed" else "Standby",
                    detailMessage = "$err (Verify Wireless Debugging is ON & 'mozuku' appears in Paired devices).",
                )
            }
            refreshBinderStatus()
            return
        }

        val authorizedPkgs = runCatching {
            MozukuPreferencesRepository(appContext).preferencesFlow.first().authorizedPackages
        }.getOrDefault(emptySet())

        val launchResult = MozukuAdbEngine.startPrivilegedShizukuServer(appContext, authorizedPkgs)
        val serverOut = launchResult.getOrElse { "Error starting UID-2000 daemon: ${it.message}" }

        // Poll briefly for MozukuPrivilegedServer to deliver BinderContainer back to Mozuku
        var alive = false
        for (attempt in 1..6) {
            delay(350)
            alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            if (alive) break
        }
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        val ver = if (alive) runCatching { Shizuku.getVersion() }.getOrDefault(-1) else -1

        _snapshot.update {
            it.copy(
                adbPaired = true,
                adbConnected = true,
                shizukuBinderActive = alive,
                shizukuServerUid = uid,
                shizukuApiVersion = ver,
                lastServerOutput = serverOut,
                status = MozukuCoreStatus.RUNNING,
                statusLabel = if (alive) "Mozuku Active (UID $uid)" else "ADB Connected (Booting Daemon)",
                detailMessage = if (alive) {
                    "Built-in UID-$uid core ACTIVE (API v$ver) — serving authorized apps without external Shizuku."
                } else {
                    "ADB TLS connected! Server output: ${serverOut.lines().firstOrNull() ?: "starting..."}"
                },
                binderCheckSummary = if (alive) {
                    "Mozuku Core LIVE (UID=$uid • API v$ver)"
                } else {
                    "ADB TLS connected — tap Refresh to verify UID-2000 Core"
                },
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
    const val CHANNEL_PAIRING = "mozuku_pairing_alerts_v2"
    const val NOTIF_ID_PAIRING = 2001
    const val NOTIF_ID_REDIRECT = 2002
    const val KEY_PAIRING_CODE_REPLY = "key_pairing_code_reply"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_PAIRING) == null) {
                val pairingChannel = NotificationChannel(
                    CHANNEL_PAIRING,
                    context.getString(R.string.notif_channel_pairing_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notif_channel_pairing_desc)
                    enableVibration(true)
                }
                nm.createNotificationChannel(pairingChannel)
            }
        }
    }

    fun buildPairingNotification(
        context: Context,
        title: String,
        body: String,
        port: Int?,
        host: String? = null,
        alertOnce: Boolean = true,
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
            if (!host.isNullOrBlank()) putExtra(PairingReplyReceiver.EXTRA_HOST, host)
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

        val stopIntent = Intent(context, MozukuPairingService::class.java).apply {
            action = MozukuPairingService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            103,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop",
            stopPendingIntent,
        ).build()

        return NotificationCompat.Builder(context, CHANNEL_PAIRING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(alertOnce)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openPendingIntent)
            .addAction(replyAction)
            .addAction(stopAction)
            .build()
    }

    fun showPairingReadyNotification(
        context: Context,
        title: String,
        body: String,
        port: Int?,
        host: String? = null,
        alertOnce: Boolean = true,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = buildPairingNotification(context, title, body, port, host, alertOnce)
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
            .setContentTitle("Mozuku Active — Paired as 'mozuku'")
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

    fun cancelPairingNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(NOTIF_ID_PAIRING) }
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
        val host = intent.getStringExtra(EXTRA_HOST)
        MozukuLog.i("PairingReplyReceiver", "Received inline notification reply (host=$host port=$port)")
        MozukuServiceBridge.submitPairingCode(
            context = context.applicationContext,
            code = code,
            hostOverride = host,
            portOverride = port,
        )
    }

    companion object {
        const val ACTION_SUBMIT_PAIRING_CODE = "com.example.mozuku.ACTION_SUBMIT_PAIRING_CODE"
        const val EXTRA_PORT = "extra_port"
        const val EXTRA_HOST = "extra_host"
    }
}
