package org.pianojockl.netmap.scan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.pianojockl.netmap.domain.DiscoveredService
import kotlin.coroutines.resume

class NsdScanner(private val context: Context) {
    private val serviceTypes = listOf(
        "_http._tcp",
        "_https._tcp",
        "_ssh._tcp",
        "_smb._tcp",
        "_afpovertcp._tcp",
        "_airplay._tcp",
        "_raop._tcp",
        "_googlecast._tcp",
        "_ipp._tcp",
        "_printer._tcp",
        "_workstation._tcp",
        "_homekit._tcp",
        "_hap._tcp",
        "_spotify-connect._tcp",
    )

    @Suppress("DEPRECATION")
    fun discover(): Flow<DiscoveredService> = callbackFlow {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsdManager == null) {
            close()
            awaitClose { }
            return@callbackFlow
        }
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("netmap-mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()
        val pending = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val resolveJob = launch(Dispatchers.IO) {
            for (service in pending) {
                val resolved = resolve(nsdManager, service)
                if (resolved != null) {
                    val addresses = if (Build.VERSION.SDK_INT >= 34) {
                        resolved.hostAddresses.mapNotNull { it.hostAddress }
                    } else {
                        listOfNotNull(resolved.host?.hostAddress)
                    }
                    val host = addresses.firstOrNull()
                    trySend(
                        DiscoveredService(
                            name = resolved.serviceName,
                            type = resolved.serviceType,
                            host = host,
                            port = resolved.port.takeIf { it > 0 },
                            addresses = addresses,
                        ),
                    )
                }
            }
        }

        val listeners = serviceTypes.mapNotNull { type ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit
                override fun onServiceFound(service: NsdServiceInfo) {
                    pending.trySend(service)
                }
                override fun onServiceLost(service: NsdServiceInfo) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
            val started = runCatching {
                nsdManager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            }.isSuccess
            if (started) listener else null
        }

        awaitClose {
            listeners.forEach { listener ->
                runCatching { nsdManager.stopServiceDiscovery(listener) }
            }
            pending.close()
            resolveJob.cancel()
            runCatching { multicastLock?.release() }
        }
    }

    private suspend fun resolve(nsdManager: NsdManager, service: NsdServiceInfo): NsdServiceInfo? =
        suspendCancellableCoroutine { cont ->
            try {
                nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(serviceInfo)
                    }
                })
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
}
