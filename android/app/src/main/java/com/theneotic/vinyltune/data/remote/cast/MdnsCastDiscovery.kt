package com.theneotic.vinyltune.data.remote.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

enum class CastProtocol(val serviceType: String, val prefKey: String, val label: String) {
    GOOGLE_CAST("_googlecast._tcp.", "enable_google_cast", "Google Cast"),
    FCAST("_fcast._tcp.", "enable_fcast", "FCast"),
    DLNA_SONOS("_sonos._tcp.", "enable_dlna", "DLNA / Sonos"),
}

data class DiscoveredCastDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val protocol: CastProtocol,
)

/**
 * Zero-dependency LAN discovery for Google Cast, FCast, and DLNA/Sonos receivers
 * via Android NsdManager (mDNS). Acquires a Wi-Fi MulticastLock and serializes
 * resolveService() calls to avoid FAILURE_ALREADY_ACTIVE on API < 34.
 */
class MdnsCastDiscovery(private val context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val lock = Any()
    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val pendingResolves = ArrayDeque<Pair<CastProtocol, NsdServiceInfo>>()
    private var resolveInFlight = false
    private var multicastLock: WifiManager.MulticastLock? = null
    private val _devices = MutableStateFlow<List<DiscoveredCastDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredCastDevice>> = _devices.asStateFlow()

    fun start() {
        stop()
        val mgr = nsdManager ?: return
        runCatching {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mLock = wifi?.createMulticastLock("vinyltune_mdns_cast")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            synchronized(lock) { multicastLock = mLock }
        }
        val prefs = appContext.getSharedPreferences("vinyltune_runtime_prefs", Context.MODE_PRIVATE)
        CastProtocol.entries.forEach { protocol ->
            if (!prefs.getBoolean(protocol.prefKey, true)) return@forEach
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                override fun onDiscoveryStarted(serviceType: String?) = Unit
                override fun onDiscoveryStopped(serviceType: String?) = Unit
                override fun onServiceLost(serviceInfo: NsdServiceInfo?) {
                    val name = serviceInfo?.serviceName ?: return
                    _devices.value = _devices.value.filterNot { it.name == name && it.protocol == protocol }
                }
                override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                    val info = serviceInfo ?: return
                    enqueueResolve(protocol, info)
                }
            }
            runCatching {
                mgr.discoverServices(protocol.serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                synchronized(lock) { listeners.add(listener) }
            }
        }
    }

    private fun enqueueResolve(protocol: CastProtocol, info: NsdServiceInfo) {
        val next = synchronized(lock) {
            pendingResolves.addLast(protocol to info)
            if (resolveInFlight) return
            resolveInFlight = true
            pendingResolves.pollFirst()
        } ?: return
        runResolve(next.first, next.second)
    }

    private fun runResolve(protocol: CastProtocol, info: NsdServiceInfo) {
        val mgr = nsdManager ?: run {
            synchronized(lock) { resolveInFlight = false }
            return
        }
        val started = runCatching {
            mgr.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                    drainNextResolve()
                }
                override fun onServiceResolved(resolved: NsdServiceInfo?) {
                    resolved?.let { r ->
                        @Suppress("DEPRECATION")
                        val host = r.host?.hostAddress
                        if (!host.isNullOrBlank()) {
                            val entry = DiscoveredCastDevice(
                                id = "${protocol.name}:$host:${r.port}",
                                name = r.serviceName.orEmpty().ifBlank { protocol.label },
                                host = host,
                                port = r.port,
                                protocol = protocol,
                            )
                            _devices.value = (_devices.value.filterNot { it.id == entry.id } + entry)
                                .sortedBy { it.name.lowercase() }
                        }
                    }
                    drainNextResolve()
                }
            })
        }.isSuccess
        if (!started) {
            drainNextResolve()
        }
    }

    private fun drainNextResolve() {
        val next = synchronized(lock) {
            val item = pendingResolves.pollFirst()
            if (item == null) resolveInFlight = false
            item
        } ?: return
        runResolve(next.first, next.second)
    }

    fun stop() {
        val mgr = nsdManager
        val toStop: List<NsdManager.DiscoveryListener>
        val mLock: WifiManager.MulticastLock?
        synchronized(lock) {
            toStop = listeners.toList()
            listeners.clear()
            pendingResolves.clear()
            resolveInFlight = false
            mLock = multicastLock
            multicastLock = null
        }
        toStop.forEach { listener ->
            runCatching { mgr?.stopServiceDiscovery(listener) }
        }
        runCatching {
            if (mLock?.isHeld == true) mLock.release()
        }
    }
}
