package com.finial.clock.data.plinth

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.finial.clock.domain.PlinthEndpoint
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Discovers Plinth desk-clock instances advertised via DNS-SD (`_plinth-alarm._tcp.`).
 * Matches on service type or case-insensitive `"Plinth"` prefix (never exact name equality)
 * and prefers IPv4 addresses per PLINTH_CLIENT_GUIDELINES.md §2B.
 */
class PlinthNsdDiscovery(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val resolveMutex = Mutex()
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    fun discoverEndpoints(): Flow<List<PlinthEndpoint>> = callbackFlow {
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("finial_plinth_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val foundByServiceKey = LinkedHashMap<String, PlinthEndpoint>()
        val scopeLock = Mutex()

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!matchesPlinthService(serviceInfo)) return
                launch {
                    val resolved = resolveService(serviceInfo)
                    if (resolved != null) {
                        scopeLock.withLock {
                            foundByServiceKey[serviceInfo.serviceName] = resolved
                            trySend(foundByServiceKey.values.toList())
                        }
                    }
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                launch {
                    scopeLock.withLock {
                        if (foundByServiceKey.remove(serviceInfo.serviceName) != null) {
                            trySend(foundByServiceKey.values.toList())
                        }
                    }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                trySend(emptyList())
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }

        val started = runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            true
        }.getOrDefault(false)

        if (!started) {
            trySend(emptyList())
        }

        awaitClose {
            if (started) {
                runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
            }
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }

    /**
     * Attempts a bounded one-shot discovery on the LAN to re-resolve a Plinth endpoint
     * (e.g. after DHCP IP change or device wake) before reporting a reachability error.
     */
    suspend fun resolveFirstOrMatch(
        preferredServiceName: String?,
        timeoutMs: Long = 4_000L
    ): PlinthEndpoint? {
        return withTimeoutOrNull(timeoutMs) {
            var latestList: List<PlinthEndpoint> = emptyList()
            val match = discoverEndpoints()
                .firstOrNull { endpoints ->
                    latestList = endpoints
                    if (endpoints.isEmpty()) return@firstOrNull false
                    if (preferredServiceName != null) {
                        endpoints.any { it.serviceName.equals(preferredServiceName, ignoreCase = true) }
                    } else {
                        true
                    }
                }
            if (match != null) {
                if (preferredServiceName != null) {
                    match.firstOrNull { it.serviceName.equals(preferredServiceName, ignoreCase = true) }
                        ?: match.firstOrNull()
                } else {
                    match.firstOrNull()
                }
            } else {
                latestList.firstOrNull()
            }
        }
    }

    private suspend fun resolveService(serviceInfo: NsdServiceInfo): PlinthEndpoint? {
        return resolveMutex.withLock {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                resolveApi34(serviceInfo)
            } else {
                resolveLegacy(serviceInfo)
            }
        }
    }

    private suspend fun resolveApi34(serviceInfo: NsdServiceInfo): PlinthEndpoint? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val deferred = CompletableDeferred<PlinthEndpoint?>()
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                if (!deferred.isCompleted) deferred.complete(null)
            }

            override fun onServiceUpdated(resolvedInfo: NsdServiceInfo) {
                val addr = selectPreferredIpv4(resolvedInfo.hostAddresses) ?: return
                val port = resolvedInfo.port
                if (port in 1..65535 && !deferred.isCompleted) {
                    deferred.complete(
                        PlinthEndpoint(
                            host = addr,
                            port = port,
                            serviceName = resolvedInfo.serviceName,
                            isManual = false
                        )
                    )
                }
            }

            override fun onServiceLost() {
                if (!deferred.isCompleted) deferred.complete(null)
            }

            override fun onServiceInfoCallbackUnregistered() {
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        val registered = runCatching {
            nsdManager.registerServiceInfoCallback(serviceInfo, callbackExecutor, callback)
            true
        }.getOrDefault(false)

        if (!registered) return null
        return try {
            withTimeoutOrNull(3_000L) { deferred.await() }
        } finally {
            runCatching { nsdManager.unregisterServiceInfoCallback(callback) }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveLegacy(serviceInfo: NsdServiceInfo): PlinthEndpoint? {
        val deferred = CompletableDeferred<PlinthEndpoint?>()
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                if (!deferred.isCompleted) deferred.complete(null)
            }

            override fun onServiceResolved(info: NsdServiceInfo) {
                val host = info.host
                val ipv4 = (host as? Inet4Address)?.hostAddress
                    ?: host?.hostAddress?.takeIf { !it.contains(':') }
                val port = info.port
                if (ipv4 != null && port in 1..65535 && !deferred.isCompleted) {
                    deferred.complete(
                        PlinthEndpoint(
                            host = ipv4,
                            port = port,
                            serviceName = info.serviceName,
                            isManual = false
                        )
                    )
                } else if (!deferred.isCompleted) {
                    deferred.complete(null)
                }
            }
        }

        runCatching {
            nsdManager.resolveService(serviceInfo, listener)
        }.onFailure {
            if (!deferred.isCompleted) deferred.complete(null)
        }
        return withTimeoutOrNull(3_000L) { deferred.await() }
    }

    private fun selectPreferredIpv4(addresses: List<InetAddress>): String? {
        val v4 = addresses.firstOrNull { it is Inet4Address }?.hostAddress
        if (!v4.isNullOrBlank()) return v4
        return addresses.firstOrNull()?.hostAddress?.takeIf { !it.contains(':') }
    }

    companion object {
        const val SERVICE_TYPE = "_plinth-alarm._tcp."

        fun matchesPlinthService(serviceInfo: NsdServiceInfo): Boolean {
            val typeMatches = serviceInfo.serviceType?.contains("_plinth-alarm._tcp", ignoreCase = true) == true
            val nameMatches = serviceInfo.serviceName?.trim()?.startsWith("Plinth", ignoreCase = true) == true
            return typeMatches || nameMatches
        }
    }
}
