package com.example.service

import android.content.Context
import android.os.Build
import com.example.debug.MozukuLog
import com.example.shizuku.MozukuAuthBridge
import com.example.shizuku.MozukuPrivilegedServer
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.LocalServices
import org.conscrypt.Conscrypt
import java.io.ByteArrayOutputStream
import java.security.PrivateKey
import java.security.Security
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

data class AdbCommandResult(
    val success: Boolean,
    val output: String,
    val error: String? = null,
)

/**
 * Real Android 11–17 ADB Wireless Debugging client built on libadb-android + Conscrypt TLSv1.3.
 *
 * Sets device name to "mozuku" so Android's Settings -> Wireless debugging -> PAIRED DEVICES
 * registers and displays "mozuku", then connects over _adb-tls-connect._tcp to start
 * Mozuku's UID-2000 Shizuku-compatible Binder server.
 */
object MozukuAdbEngine {
    private const val TAG = "MozukuAdbEngine"
    const val ADB_DEVICE_NAME = "mozuku"

    @Volatile
    private var conscryptInstalled = false

    @Volatile
    private var managerInstance: MozukuConnectionManager? = null

    @Synchronized
    fun ensureConscrypt() {
        if (conscryptInstalled) return
        runCatching {
            val provider = Conscrypt.newProvider()
            if (Security.getProvider(provider.name) == null) {
                Security.insertProviderAt(provider, 1)
            }
            conscryptInstalled = true
            MozukuLog.d(TAG, "Conscrypt TLSv1.3 provider registered (${provider.name})")
        }.onFailure {
            MozukuLog.recordSilentError(TAG, "ensureConscrypt", it)
        }
    }

    @Synchronized
    fun getManager(context: Context): MozukuConnectionManager {
        ensureConscrypt()
        return managerInstance ?: MozukuConnectionManager(context.applicationContext).also {
            managerInstance = it
        }
    }

    fun isAdbConnected(context: Context): Boolean = runCatching {
        getManager(context).isConnected
    }.getOrDefault(false)

    /**
     * Executes real SPAKE2 + TLSv1.3 pairing against Android's Wireless Debugging pairing port.
     * On success, Android adds "mozuku" to Developer Options -> Wireless debugging -> Paired devices.
     */
    fun pairWithCode(context: Context, host: String, port: Int, pairingCode: String): Result<String> {
        return runCatching {
            val manager = getManager(context)
            MozukuLog.i(TAG, "Starting real SPAKE2+TLS pairing at $host:$port as '$ADB_DEVICE_NAME'...")
            val ok = manager.pair(host, port, pairingCode)
            if (!ok) {
                error("ADB pairing handshake returned false for $host:$port")
            }
            val msg = "Paired '$ADB_DEVICE_NAME' at $host:$port! Check Settings -> Wireless debugging -> Paired devices."
            MozukuLog.i(TAG, msg)
            msg
        }.onFailure { err ->
            MozukuLog.recordSilentError(TAG, "pairWithCode($host:$port)", err)
        }
    }

    /**
     * Connects to Android's active Wireless Debugging daemon (_adb-tls-connect._tcp).
     */
    fun connectWirelessAdb(
        context: Context,
        knownHost: String? = null,
        knownPort: Int? = null,
    ): Result<String> {
        return runCatching {
            val appContext = context.applicationContext
            val manager = getManager(appContext)
            if (manager.isConnected) {
                return@runCatching "Already connected to ADB over TLS (${manager.hostAddress})"
            }

            val connected = if (!knownHost.isNullOrBlank() && knownPort != null && knownPort > 0) {
                MozukuLog.i(TAG, "Connecting to resolved ADB TLS endpoint $knownHost:$knownPort...")
                runCatching { manager.connect(knownHost, knownPort) }
                    .onFailure { MozukuLog.w(TAG, "Direct connect($knownHost:$knownPort) failed (${it.message}); trying mDNS connectTls...") }
                    .getOrDefault(false) || manager.connectTls(appContext, 6500L)
            } else {
                MozukuLog.i(TAG, "Scanning _adb-tls-connect._tcp via connectTls(6.5s)...")
                manager.connectTls(appContext, 6500L)
            }

            if (!connected || !manager.isConnected) {
                error("Could not connect to Wireless Debugging. Make sure Wireless Debugging is ON and 'mozuku' is paired.")
            }

            val endpoint = manager.hostAddress.ifBlank { knownHost ?: "127.0.0.1" }
            MozukuLog.i(TAG, "ADB-over-TLS connected! host=$endpoint (identity=$ADB_DEVICE_NAME)")
            "Connected to ADB-over-TLS ($endpoint)"
        }.onFailure { err ->
            MozukuLog.recordSilentError(TAG, "connectWirelessAdb", err)
        }
    }

    /**
     * Executes a single command over ADB shell stream (UID 2000) and captures bounded output.
     */
    fun runShellCommand(context: Context, command: String, timeoutMs: Long = 6000L): AdbCommandResult {
        val manager = getManager(context)
        if (!manager.isConnected) {
            return AdbCommandResult(false, "", "ADB is not connected")
        }
        return runCatching {
            val stream = manager.openStream(LocalServices.SHELL, command)
            val buffer = ByteArray(4096)
            val baos = ByteArrayOutputStream()
            val deadline = System.currentTimeMillis() + timeoutMs
            stream.use { s ->
                while (!s.isClosed && System.currentTimeMillis() < deadline) {
                    val avail = runCatching { s.available() }.getOrDefault(0)
                    if (avail > 0) {
                        val read = s.read(buffer, 0, minOf(buffer.size, avail))
                        if (read > 0) {
                            baos.write(buffer, 0, read)
                        } else if (read < 0) {
                            break
                        }
                    } else {
                        Thread.sleep(60)
                    }
                    if (baos.size() > 64 * 1024) break
                }
                // Drain final bytes briefly
                val tail = runCatching { s.available() }.getOrDefault(0)
                if (tail > 0) {
                    val r = s.read(buffer, 0, minOf(buffer.size, tail))
                    if (r > 0) baos.write(buffer, 0, r)
                }
            }
            val text = baos.toString("UTF-8").trim()
            MozukuLog.d(TAG, "ADB shell [$command] -> ${text.take(240)}")
            AdbCommandResult(true, text)
        }.getOrElse { err ->
            MozukuLog.recordSilentError(TAG, "runShellCommand($command)", err)
            AdbCommandResult(false, "", err.message ?: err.javaClass.simpleName)
        }
    }

    /**
     * Launches MozukuPrivilegedServer as UID 2000 (shell) via app_process on the device.
     * This daemon exposes IShizukuService and pushes its BinderContainer into Shizuku clients
     * such as ZArchiver as well as Mozuku itself.
     */
    fun startPrivilegedShizukuServer(
        context: Context,
        authorizedPackages: Set<String>,
    ): Result<String> {
        return runCatching {
            val appContext = context.applicationContext
            val manager = getManager(appContext)
            if (!manager.isConnected) {
                error("ADB TLS is not connected yet")
            }

            // Write authorized packages to both app provider & /data/local/tmp/mozuku_auth.txt
            val authPayload = (authorizedPackages + appContext.packageName)
                .filter { it.isNotBlank() }
                .sorted()
                .joinToString("\n")
            val escapedAuth = authPayload.replace("'", "")
            val pkg = appContext.packageName
            val serverClass = MozukuPrivilegedServer::class.java.name
            val apkPath = appContext.applicationInfo.sourceDir

            val launchCmd = buildString {
                append("printf '%s\n' '$escapedAuth' > ${MozukuAuthBridge.AUTH_FILE_PATH}; ")
                append("pkill -f mozuku_server >/dev/null 2>&1 || true; ")
                append("APK=\$(pm path $pkg | head -n 1 | cut -d: -f2); ")
                append("if [ -z \"\$APK\" ]; then APK='$apkPath'; fi; ")
                append("nohup env CLASSPATH=\"\$APK\" app_process /system/bin --nice-name=mozuku_server ")
                append("$serverClass $pkg > ${MozukuAuthBridge.SERVER_LOG_PATH} 2>&1 < /dev/null & ")
                append("sleep 1; cat ${MozukuAuthBridge.SERVER_LOG_PATH} | head -n 20")
            }

            MozukuLog.i(TAG, "Launching UID-2000 MozukuPrivilegedServer ($serverClass)...")
            val res = runShellCommand(appContext, launchCmd, timeoutMs = 5500L)
            if (!res.success) {
                error(res.error ?: "Failed to execute app_process over ADB")
            }
            MozukuLog.i(TAG, "MozukuPrivilegedServer startup log:\n${res.output.ifBlank { "(started in background)" }}")
            res.output
        }.onFailure { err ->
            MozukuLog.recordSilentError(TAG, "startPrivilegedShizukuServer", err)
        }
    }

    /**
     * Pushes a fresh authorization list to the running UID-2000 daemon & asks it to re-sync binders.
     */
    fun syncAuthorizedPackages(context: Context, authorizedPackages: Set<String>) {
        val manager = getManager(context)
        if (!manager.isConnected) return
        val pkgList = (authorizedPackages + context.packageName)
            .filter { it.isNotBlank() }
            .sorted()
            .joinToString("\\n")
            .replace("'", "")
        runCatching {
            runShellCommand(
                context,
                "printf '$pkgList\n' > ${MozukuAuthBridge.AUTH_FILE_PATH}",
                timeoutMs = 2000L,
            )
        }
    }

    fun syncPackageScopes(context: Context, scopesMap: Map<String, Set<String>>) {
        val manager = getManager(context)
        if (!manager.isConnected) return
        val lines = scopesMap.entries
            .filter { it.key.isNotBlank() && it.value.isNotEmpty() }
            .joinToString("\\n") { "${it.key}=${it.value.sorted().joinToString(",")}" }
            .replace("'", "")
        runCatching {
            runShellCommand(
                context,
                "printf '$lines\n' > ${MozukuAuthBridge.SCOPES_FILE_PATH}",
                timeoutMs = 2000L,
            )
        }
    }

    fun disconnect(context: Context) {
        runCatching { getManager(context).disconnect() }
            .onFailure { MozukuLog.w(TAG, "ADB disconnect note: ${it.message}") }
    }
}

class MozukuConnectionManager(
    private val appContext: Context,
) : AbsAdbConnectionManager() {

    init {
        api = Build.VERSION.SDK_INT
        setTimeout(8L, TimeUnit.SECONDS)
        isThrowOnUnauthorised = true
    }

    override fun getPrivateKey(): PrivateKey =
        MozukuAdbKeyStore.getOrCreate(appContext).privateKey

    override fun getCertificate(): Certificate =
        MozukuAdbKeyStore.getOrCreate(appContext).certificate

    override fun getDeviceName(): String = MozukuAdbEngine.ADB_DEVICE_NAME
}
