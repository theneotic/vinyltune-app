package com.theneotic.vinyltune.data.remote.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
 * via Android NsdManager (mDNS). Strictly honors Appearance Studio › Features flags.
 */
class MdnsCastDiscovery(private val context: Context) {
    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val _devices = MutableStateFlow<List<DiscoveredCastDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredCastDevice>> = _devices.asStateFlow()

    fun start() {
        stop()
        val mgr = nsdManager ?: return
        val prefs = context.getSharedPreferences("vinyltune_runtime_prefs", Context.MODE_PRIVATE)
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
                    runCatching {
                        mgr.resolveService(info, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo?) {
                                val r = resolved ?: return
                                @Suppress("DEPRECATION")
                                val host = r.host?.hostAddress ?: return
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
                        })
                    }
                }
            }
            runCatching {
                mgr.discoverServices(protocol.serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            }
        }
    }

    fun stop() {
        val mgr = nsdManager
        listeners.forEach { listener ->
            runCatching { mgr?.stopServiceDiscovery(listener) }
        }
        listeners.clear()
    }
}
