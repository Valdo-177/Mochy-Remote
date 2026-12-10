// Discovery.kt
// Adapted from Mochy Music (realidkroo/Mochy-Music, GPL-3.0), link/LinkWire.kt: discoverPeers and hostOf.

package com.valdo.mochyremote.link

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address
import java.net.InetAddress
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

// the names the computer puts on the wi-fi, the same ones the official app looks for
object LinkServices {
    // a computer shows up as this only while its "add device" screen is open
    const val Pairing = "_mochytv._tcp."

    // a computer keeps this one up while it has any device paired, so a remote finds it again after its address changes
    const val Paired = "_mochylink._tcp."

    const val PairPort = 47_802
    const val ProtocolVersion = 2
}

// a computer found on the wi-fi; kind is what it says it is, "desktop" for Mochy on a pc
data class LinkPeer(val id: String, val name: String, val host: String, val port: Int, val kind: String)

// everything of one service type on the wi-fi, as a list that updates while it's collected
fun discoverPeers(context: Context, type: String): Flow<List<LinkPeer>> = callbackFlow {
    val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val found = LinkedHashMap<String, LinkPeer>()
    // nsd only resolves one service at a time on older androids, so they wait their turn
    val waiting = ArrayDeque<NsdServiceInfo>()
    val resolving = AtomicBoolean(false)

    fun publish() {
        trySend(found.values.toList())
    }

    fun resolveNext() {
        if (!resolving.compareAndSet(false, true)) return
        val next = synchronized(waiting) { waiting.pollFirst() } ?: run { resolving.set(false); return }
        @Suppress("DEPRECATION")
        val started = runCatching {
            nsd.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                    resolving.set(false)
                    resolveNext()
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    val host = hostOf(info)
                    val attrs = info.attributes.orEmpty()
                    val id = attrs["id"]?.toString(Charsets.UTF_8)
                    if (host != null && id != null) {
                        val name = attrs["n"]?.toString(Charsets.UTF_8) ?: info.serviceName
                        val kind = attrs["k"]?.toString(Charsets.UTF_8).orEmpty()
                        synchronized(found) { found[info.serviceName] = LinkPeer(id, name, host, info.port, kind) }
                        publish()
                    }
                    resolving.set(false)
                    resolveNext()
                }
            })
        }.isSuccess
        if (!started) resolving.set(false)
    }

    val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) = Unit
        override fun onDiscoveryStopped(serviceType: String) = Unit
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

        override fun onServiceFound(info: NsdServiceInfo) {
            synchronized(waiting) { waiting.addLast(info) }
            resolveNext()
        }

        override fun onServiceLost(info: NsdServiceInfo) {
            if (synchronized(found) { found.remove(info.serviceName) } != null) publish()
        }
    }

    publish()
    val started = runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess
    awaitClose { if (started) runCatching { nsd.stopServiceDiscovery(listener) } }
}

private fun hostOf(info: NsdServiceInfo): String? {
    val candidates: List<InetAddress> = if (Build.VERSION.SDK_INT >= 34) {
        info.hostAddresses
    } else {
        @Suppress("DEPRECATION")
        listOfNotNull(info.host)
    }
    val lan = candidates.filter { it.isSiteLocalAddress || it.isLinkLocalAddress }
    val address = lan.firstOrNull { it is Inet4Address } ?: lan.firstOrNull()
    return address?.hostAddress?.substringBefore('%')
}
