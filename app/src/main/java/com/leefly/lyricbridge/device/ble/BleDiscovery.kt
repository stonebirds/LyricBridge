package com.leefly.lyricbridge.device.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

data class NearbyScreen(val address: String, val name: String)

class BleDiscovery(private val context: Context) {
    val permissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasPermissions(): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun scan() = callbackFlow {
        if (!hasPermissions()) {
            close(IllegalStateException("请授权查找附近设备"))
            return@callbackFlow
        }

        val manager = context.getSystemService(BluetoothManager::class.java)
        val scanner = manager?.adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("请先开启手机蓝牙"))
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: "LyricBridge 屏幕"
                trySend(NearbyScreen(result.device.address, name))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("蓝牙搜索失败（$errorCode）"))
            }
        }

        val filter = ScanFilter.Builder().setServiceUuid(serviceUuid).build()
        scanner.startScan(listOf(filter), ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    companion object {
        val serviceUuid: ParcelUuid = ParcelUuid(UUID.fromString("680e5301-8e19-4d40-9295-589ee0830e51"))
    }
}
