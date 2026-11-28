package com.leefly.lyricbridge.device.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.leefly.lyricbridge.device.DeviceAddress
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import java.util.ArrayDeque

data class LanScreen(
    val serviceName: String,
    val deviceId: String,
    val address: DeviceAddress,
    val protocolVersion: Int,
)

sealed interface LanDiscoveryEvent {
    data class Found(val screen: LanScreen) : LanDiscoveryEvent
    data class Lost(val serviceName: String) : LanDiscoveryEvent
}

internal fun parseLanScreen(
    serviceName: String,
    host: String?,
    port: Int,
    attributes: Map<String, ByteArray>,
): LanScreen? {
    val address = DeviceAddress.parse("$host:$port") ?: return null
    val deviceId = attributes["id"]?.toString(Charsets.UTF_8).orEmpty()
    if (!deviceId.matches(Regex("[0-9a-f]{12}"))) return null
    val version = attributes["version"]?.toString(Charsets.US_ASCII)?.toIntOrNull() ?: return null
    return LanScreen(serviceName.take(48), deviceId, address, version)
}

class LanDiscovery(context: Context) {
    private val manager = context.getSystemService(NsdManager::class.java)

    fun scan() = callbackFlow {
        val pending = ArrayDeque<NsdServiceInfo>()
        val available = mutableSetOf<String>()
        var resolving: String? = null
        lateinit var resolveNext: () -> Unit
        resolveNext = next@{
            if (resolving != null) return@next
            val info = pending.pollFirst() ?: return@next
            if (info.serviceName !in available) {
                resolveNext()
                return@next
            }
            resolving = info.serviceName
            @Suppress("DEPRECATION")
            manager.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    resolving = null
                    resolveNext()
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    if (serviceInfo.serviceName in available) {
                        parseLanScreen(
                            serviceInfo.serviceName,
                            serviceInfo.host?.hostAddress,
                            serviceInfo.port,
                            serviceInfo.attributes,
                        )?.let { trySend(LanDiscoveryEvent.Found(it)) }
                    }
                    resolving = null
                    resolveNext()
                }
            })
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                close(IllegalStateException("局域网搜索失败（$errorCode）"))
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                available += info.serviceName
                pending.removeAll { it.serviceName == info.serviceName }
                pending.addLast(info)
                resolveNext()
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                available -= info.serviceName
                pending.removeAll { it.serviceName == info.serviceName }
                trySend(LanDiscoveryEvent.Lost(info.serviceName))
            }
        }

        manager.discoverServices("_lyricbridge._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            available.clear()
            pending.clear()
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }
}
