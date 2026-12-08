package com.example.service

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.debug.MozukuLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.InetAddress
import java.util.concurrent.Executors

data class MdnsDiscoveryState(
    val isSearching: Boolean = false,
    val pairingHost: String? = null,
    val pairingPort: Int? = null,
    val pairingServiceName: String? = null,
    val connectHost: String? = null,
    val connectPort: Int? = null,
    val connectServiceName: String? = null,
    val statusDetail: String = "Idle",
)

/**
 * Android 17 & MagicOS 11 hardened mDNS discovery helper for:
 * - _adb-tls-pairing._tcp. (Wireless Debugging pairing dialog)
 * - _adb-tls-connect._tcp. (Active Wireless Debugging endpoint)
 */
class AdbMdnsDiscovery(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        runCatching { appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager }.getOrNull()
    private val wifiManager: WifiManager? =
        runCatching { appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }.getOrNull()

    private val resolveExecutor = Executors.newSingleThreadExecutor()
    private var multicastLock: WifiManager.MulticastLock? = null

    private var pairingListener: NsdManager.DiscoveryListener? = null
    private var connectListener: NsdManager.DiscoveryListener? = null
    private val activeServiceCallbacks = mutableListOf<Any>()

    private val _state = MutableStateFlow(MdnsDiscoveryState())
    val state: StateFlow<MdnsDiscoveryState> = _state.asStateFlow()

    @Synchronized
    fun startDiscovery() {
        if (_state.value.isSearching) {
            MozukuLog.d(TAG, "mDNS discovery already running")
            return
        }
        val manager = nsdManager
        if (manager == null) {
            MozukuLog.e(TAG, "NsdManager unavailable on this device")
            _state.update { it.copy(isSearching = false, statusDetail = "NsdManager unavailable") }
            return
        }

        acquireMulticastLock()
        _state.update {
            it.copy(
                isSearching = true,
                statusDetail = "Scanning _adb-tls-pairing._tcp & _adb-tls-connect._tcp",
            )
        }
        MozukuLog.i(TAG, "Starting mDNS Wireless Debugging discovery (SDK ${Build.VERSION.SDK_INT})")

        pairingListener = createDiscoveryListener(PAIRING_SERVICE_TYPE, isPairing = true)
        connectListener = createDiscoveryListener(CONNECT_SERVICE_TYPE, isPairing = false)

        runCatching {
            manager.discoverServices(PAIRING_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, pairingListener)
        }.onFailure { MozukuLog.recordSilentError(TAG, "discoverServices(pairing)", it) }

        runCatching {
            manager.discoverServices(CONNECT_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, connectListener)
        }.onFailure { MozukuLog.recordSilentError(TAG, "discoverServices(connect)", it) }
    }

    @Synchronized
    fun stopDiscovery() {
        val manager = nsdManager
        if (manager != null) {
            pairingListener?.let { listener ->
                runCatching { manager.stopServiceDiscovery(listener) }
                    .onFailure { MozukuLog.w(TAG, "stopServiceDiscovery(pairing): ${it.message}") }
            }
            connectListener?.let { listener ->
                runCatching { manager.stopServiceDiscovery(listener) }
                    .onFailure { MozukuLog.w(TAG, "stopServiceDiscovery(connect): ${it.message}") }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activeServiceCallbacks.forEach { cb ->
                    runCatching {
                        @Suppress("UNCHECKED_CAST")
                        manager.unregisterServiceInfoCallback(cb as NsdManager.ServiceInfoCallback)
                    }
                }
                activeServiceCallbacks.clear()
            }
        }
        pairingListener = null
        connectListener = null
        releaseMulticastLock()
        _state.update { it.copy(isSearching = false, statusDetail = "Discovery stopped") }
        MozukuLog.i(TAG, "Stopped mDNS discovery")
    }

    private fun createDiscoveryListener(
        serviceType: String,
        isPairing: Boolean,
    ): NsdManager.DiscoveryListener = object : NsdManager.DiscoveryListener {
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            MozukuLog.e(TAG, "Start discovery failed for $serviceType (code=$errorCode)")
            _state.update { it.copy(statusDetail = "mDNS start failed (code=$errorCode)") }
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            MozukuLog.w(TAG, "Stop discovery failed for $serviceType (code=$errorCode)")
        }

        override fun onDiscoveryStarted(serviceType: String) {
            MozukuLog.d(TAG, "mDNS listener active for $serviceType")
        }

        override fun onDiscoveryStopped(serviceType: String) {
            MozukuLog.d(TAG, "mDNS listener stopped for $serviceType")
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            MozukuLog.i(TAG, "mDNS found: name=${serviceInfo.serviceName}, type=${serviceInfo.serviceType}")
            resolveFoundService(serviceInfo, isPairing)
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            MozukuLog.d(TAG, "mDNS lost: name=${serviceInfo.serviceName}")
            _state.update { current ->
                if (isPairing && current.pairingServiceName == serviceInfo.serviceName) {
                    current.copy(pairingPort = null, pairingHost = null, pairingServiceName = null)
                } else if (!isPairing && current.connectServiceName == serviceInfo.serviceName) {
                    current.copy(connectPort = null, connectHost = null, connectServiceName = null)
                } else {
                    current
                }
            }
        }
    }

    private fun resolveFoundService(serviceInfo: NsdServiceInfo, isPairing: Boolean) {
        val manager = nsdManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14–17 recommended ServiceInfoCallback avoids deprecated resolveService concurrency bugs
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    MozukuLog.w(TAG, "ServiceInfoCallback registration failed: $errorCode")
                }

                override fun onServiceUpdated(updated: NsdServiceInfo) {
                    val host = updated.hostAddresses.firstOrNull()?.hostAddress
                    val port = updated.port
                    recordResolvedEndpoint(updated.serviceName, host, port, isPairing)
                }

                override fun onServiceLost() {
                    MozukuLog.d(TAG, "ServiceInfoCallback lost for ${serviceInfo.serviceName}")
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            activeServiceCallbacks.add(callback)
            runCatching {
                manager.registerServiceInfoCallback(serviceInfo, resolveExecutor, callback)
            }.onFailure { MozukuLog.recordSilentError(TAG, "registerServiceInfoCallback", it) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                manager.resolveService(
                    serviceInfo,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                            MozukuLog.w(TAG, "resolveService failed for ${info.serviceName}: code=$errorCode")
                        }

                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host: InetAddress? = resolved.host
                            recordResolvedEndpoint(resolved.serviceName, host?.hostAddress, resolved.port, isPairing)
                        }
                    }
                )
            }.onFailure { MozukuLog.recordSilentError(TAG, "resolveService", it) }
        }
    }

    private fun recordResolvedEndpoint(
        serviceName: String,
        host: String?,
        port: Int,
        isPairing: Boolean,
    ) {
        if (port <= 0) return
        val safeHost = host ?: "127.0.0.1"
        MozukuLog.i(
            TAG,
            "Resolved ${if (isPairing) "PAIRING" else "CONNECT"} endpoint: $safeHost:$port ($serviceName)"
        )
        _state.update { current ->
            if (isPairing) {
                current.copy(
                    pairingHost = safeHost,
                    pairingPort = port,
                    pairingServiceName = serviceName,
                    statusDetail = "Pairing service ready on $safeHost:$port",
                )
            } else {
                current.copy(
                    connectHost = safeHost,
                    connectPort = port,
                    connectServiceName = serviceName,
                    statusDetail = "Wireless Debugging active on $safeHost:$port",
                )
            }
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld != true) {
                multicastLock = wifiManager?.createMulticastLock("mozuku_mdns_lock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }.onFailure { MozukuLog.w(TAG, "MulticastLock unavailable: ${it.message}") }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
            multicastLock = null
        }
    }

    companion object {
        private const val TAG = "AdbMdnsDiscovery"
        const val PAIRING_SERVICE_TYPE = "_adb-tls-pairing._tcp."
        const val CONNECT_SERVICE_TYPE = "_adb-tls-connect._tcp."
    }
}
