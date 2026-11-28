package com.leefly.lyricbridge.device.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

sealed interface LanDiscoveryEvent {
    data class Found(val name: String) : LanDiscoveryEvent
    data class Lost(val name: String) : LanDiscoveryEvent
}

class LanDiscovery(context: Context) {
    private val manager = context.getSystemService(NsdManager::class.java)

    fun scan() = callbackFlow {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                close(IllegalStateException("局域网搜索失败（$errorCode）"))
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                trySend(LanDiscoveryEvent.Found(info.serviceName))
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                trySend(LanDiscoveryEvent.Lost(info.serviceName))
            }
        }

        manager.discoverServices("_lyricbridge._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { runCatching { manager.stopServiceDiscovery(listener) } }
    }
}
