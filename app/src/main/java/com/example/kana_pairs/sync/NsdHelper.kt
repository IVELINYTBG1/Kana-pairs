package com.example.kana_pairs.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.kana_pairs.domain.SYNC_SERVICE_TYPE
import com.example.kana_pairs.domain.localIpv4

data class Peer(val name: String, val host: String, val port: Int)

/**
 * mDNS advertise/discover so devices find each other without typing IPs.
 * Best effort: some networks block multicast, which is why the sync screen
 * also offers manual address entry.
 */
class NsdHelper(context: Context) {

    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null

    /** Our own advertised name (as finally assigned by the system), so discovery can skip it. */
    @Volatile
    private var ownName: String? = null

    fun register(deviceName: String, port: Int) {
        unregister()
        val requestedName = "KanaPairs $deviceName"
        ownName = requestedName
        val info = NsdServiceInfo().apply {
            serviceName = requestedName
            serviceType = SYNC_SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {
                // The system may have renamed us to resolve a conflict.
                ownName = i.serviceName
            }
            override fun onRegistrationFailed(i: NsdServiceInfo, error: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, error: Int) {}
        }
        registration = listener
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun unregister() {
        registration?.let { runCatching { nsd.unregisterService(it) } }
        registration = null
        ownName = null
    }

    fun discover(onFound: (Peer) -> Unit) {
        stopDiscovery()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onStartDiscoveryFailed(type: String, error: Int) {}
            override fun onStopDiscoveryFailed(type: String, error: Int) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onServiceLost(info: NsdServiceInfo) {}

            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceType != SYNC_SERVICE_TYPE) return
                if (info.serviceName == ownName) return // don't list ourselves
                @Suppress("DEPRECATION")
                runCatching {
                    nsd.resolveService(
                        info,
                        object : NsdManager.ResolveListener {
                            override fun onResolveFailed(i: NsdServiceInfo, error: Int) {}
                            override fun onServiceResolved(i: NsdServiceInfo) {
                                val host = @Suppress("DEPRECATION") i.host?.hostAddress ?: return
                                if (i.serviceName == ownName) return
                                // Second layer: our own service can resolve to our LAN or loopback address.
                                if (host == "127.0.0.1" || host == "::1" || host == localIpv4()) return
                                onFound(Peer(i.serviceName, host, i.port))
                            }
                        },
                    )
                }
            }
        }
        discovery = listener
        runCatching { nsd.discoverServices(SYNC_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun stopDiscovery() {
        discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discovery = null
    }

    fun stopAll() {
        unregister()
        stopDiscovery()
    }
}
