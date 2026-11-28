package com.leefly.lyricbridge.device.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

data class BlePairingResult(
    val deviceId: String,
    val address: String,
    val key: String,
)

internal data class BleDeviceInfo(
    val deviceId: String,
    val name: String,
    val paired: Boolean,
)

internal fun parseBleDeviceInfo(value: ByteArray): BleDeviceInfo? = runCatching {
    val json = JSONObject(value.toString(Charsets.UTF_8))
    val deviceId = json.optString("id")
    if (json.optInt("v") != protocolVersion || !deviceId.matches(Regex("[0-9a-f]{12}"))) return null
    BleDeviceInfo(
        deviceId = deviceId,
        name = json.optString("name").take(48).ifBlank { "LyricBridge 屏幕" },
        paired = json.optBoolean("paired"),
    )
}.getOrNull()

class BlePairing(private val context: Context) {
    @SuppressLint("MissingPermission")
    suspend fun pair(screen: NearbyScreen): BlePairingResult {
        check(hasConnectPermission()) { "请授权连接附近设备" }
        check(screen.protocolVersion == null || screen.protocolVersion == protocolVersion) {
            "设备蓝牙协议版本不兼容"
        }
        val manager = context.getSystemService(BluetoothManager::class.java)
            ?: error("手机不支持蓝牙")
        val device = manager.adapter?.getRemoteDevice(screen.address)
            ?: error("找不到该蓝牙设备")
        return withTimeout(pairingTimeoutMs) {
            PairingSession(context, device).use { session ->
                val gatt = session.connect()
                val service = session.discoverService(gatt)
                val info = parseBleDeviceInfo(session.read(gatt, service, infoUuid))
                    ?: error("设备身份信息无效")
                check(screen.deviceId == null || screen.deviceId == info.deviceId) {
                    "扫描结果与连接设备身份不一致"
                }
                session.ensureBonded()
                val key = session.read(gatt, service, pairKeyUuid)
                    .toString(Charsets.US_ASCII)
                check(key.matches(Regex("[0-9a-f]{64}"))) { "设备返回的同步密钥无效" }
                BlePairingResult(info.deviceId, screen.address, key)
            }
        }
    }

    private fun hasConnectPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

    private class PairingSession(
        private val context: Context,
        private val device: BluetoothDevice,
    ) : AutoCloseable {
        private val events = Channel<Event>(Channel.UNLIMITED)
        private var gatt: BluetoothGatt? = null
        private var receiverRegistered = false

        private val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                events.trySend(Event.Connection(status, newState))
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                events.trySend(Event.Services(status))
            }

            @Deprecated("Used on Android 12 and earlier")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                events.trySend(Event.Characteristic(characteristic.uuid, status, characteristic.value ?: byteArrayOf()))
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int,
            ) {
                events.trySend(Event.Characteristic(characteristic.uuid, status, value.copyOf()))
            }
        }

        private val bondReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val changed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (changed?.address != device.address) return
                events.trySend(
                    Event.Bond(
                        intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR),
                    ),
                )
            }
        }

        @SuppressLint("MissingPermission")
        suspend fun connect(): BluetoothGatt {
            ContextCompat.registerReceiver(
                context,
                bondReceiver,
                IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
            val connectedGatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                ?: error("无法连接蓝牙设备")
            gatt = connectedGatt
            val event = next<Event.Connection>()
            check(event.status == BluetoothGatt.GATT_SUCCESS &&
                event.state == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                "蓝牙连接失败（${event.status}）"
            }
            return connectedGatt
        }

        @SuppressLint("MissingPermission")
        suspend fun discoverService(gatt: BluetoothGatt): BluetoothGattService {
            check(gatt.discoverServices()) { "无法读取设备蓝牙服务" }
            val event = next<Event.Services>()
            check(event.status == BluetoothGatt.GATT_SUCCESS) { "读取蓝牙服务失败（${event.status}）" }
            return gatt.getService(serviceUuid) ?: error("设备未提供 LyricBridge 蓝牙服务")
        }

        @SuppressLint("MissingPermission")
        suspend fun ensureBonded() {
            if (device.bondState == BluetoothDevice.BOND_BONDED) return
            if (device.bondState == BluetoothDevice.BOND_NONE) {
                check(device.createBond()) { "无法启动系统蓝牙配对" }
            }
            while (true) {
                when (next<Event.Bond>().state) {
                    BluetoothDevice.BOND_BONDED -> return
                    BluetoothDevice.BOND_NONE -> error("蓝牙配对已取消或失败")
                }
            }
        }

        @SuppressLint("MissingPermission")
        suspend fun read(
            gatt: BluetoothGatt,
            service: BluetoothGattService,
            uuid: UUID,
        ): ByteArray {
            val characteristic = service.getCharacteristic(uuid)
                ?: error("设备缺少必要的蓝牙特征")
            check(gatt.readCharacteristic(characteristic)) { "无法发起蓝牙数据读取" }
            val event = next<Event.Characteristic> { it.uuid == uuid }
            check(event.status == BluetoothGatt.GATT_SUCCESS) {
                "蓝牙数据读取失败（${event.status}）"
            }
            return event.value
        }

        @SuppressLint("MissingPermission")
        override fun close() {
            runCatching { gatt?.disconnect() }
            runCatching { gatt?.close() }
            gatt = null
            if (receiverRegistered) runCatching { context.unregisterReceiver(bondReceiver) }
            receiverRegistered = false
            events.close()
        }

        private suspend inline fun <reified T : Event> next(
            crossinline matches: (T) -> Boolean = { true },
        ): T {
            while (true) {
                val event = events.receive()
                if (event is T && matches(event)) return event
                if (event is Event.Connection &&
                    event.state == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                    error("蓝牙连接已断开（${event.status}）")
                }
            }
        }
    }

    private sealed interface Event {
        data class Connection(val status: Int, val state: Int) : Event
        data class Services(val status: Int) : Event
        data class Characteristic(val uuid: UUID, val status: Int, val value: ByteArray) : Event
        data class Bond(val state: Int) : Event
    }

    companion object {
        val serviceUuid: UUID = UUID.fromString("680e5301-8e19-4d40-9295-589ee0830e51")
        val infoUuid: UUID = UUID.fromString("680e5302-8e19-4d40-9295-589ee0830e51")
        val pairKeyUuid: UUID = UUID.fromString("680e5303-8e19-4d40-9295-589ee0830e51")
    }
}

private const val protocolVersion = 1
private const val pairingTimeoutMs = 60_000L
