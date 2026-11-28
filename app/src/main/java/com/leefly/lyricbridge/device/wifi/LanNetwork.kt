package com.leefly.lyricbridge.device.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.leefly.lyricbridge.device.DeviceAddress
import java.net.Inet4Address

class LanNetwork(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION") // Include Wi-Fi without internet when Android makes cellular the default.
    fun forAddress(address: DeviceAddress): Network {
        val target = address.host.split('.').fold(0) { number, part -> (number shl 8) or part.toInt() }
        return manager.allNetworks.firstOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network)
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                manager.getLinkProperties(network)?.linkAddresses?.any { link ->
                    val source = link.address as? Inet4Address ?: return@any false
                    val prefix = link.prefixLength
                    if (prefix !in 1..32) return@any false
                    val local = source.address.fold(0) { number, byte -> (number shl 8) or (byte.toInt() and 0xFF) }
                    val mask = -1 shl (32 - prefix)
                    target != local && (target and mask) == (local and mask)
                } == true
        } ?: error("请让手机和桌面屏连接同一个 Wi-Fi")
    }
}
