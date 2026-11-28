package com.leefly.lyricbridge.ui.device

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.leefly.lyricbridge.device.DeviceAddress
import com.leefly.lyricbridge.device.PairingCode
import com.leefly.lyricbridge.device.PairedScreenStore
import com.leefly.lyricbridge.device.wifi.LanPairing
import com.leefly.lyricbridge.device.ble.BleDiscovery
import com.leefly.lyricbridge.device.ble.BlePairing
import com.leefly.lyricbridge.device.ble.NearbyScreen
import com.leefly.lyricbridge.device.wifi.LanDiscovery
import com.leefly.lyricbridge.device.wifi.LanDiscoveryEvent
import com.leefly.lyricbridge.device.wifi.LanNetwork
import com.leefly.lyricbridge.device.wifi.LanScreen
import com.leefly.lyricbridge.device.wifi.ScreenInfoClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun DeviceScreen() {
    val context = LocalContext.current
    val bluetooth = remember(context) { BleDiscovery(context.applicationContext) }
    val bluetoothPairing = remember(context) { BlePairing(context.applicationContext) }
    val lan = remember(context) { LanDiscovery(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val localNetwork = remember(context) { LanNetwork(context.applicationContext) }
    val profile = remember(context) { PairedScreenStore(context.applicationContext) }
    var pairedScreen by remember { mutableStateOf(profile.load()) }
    var pairing by remember { mutableStateOf<PairingCode?>(null) }
    var pairingNonce by remember { mutableStateOf<String?>(null) }
    var nearby by remember { mutableStateOf(emptyMap<String, NearbyScreen>()) }
    var local by remember { mutableStateOf(emptyMap<String, LanScreen>()) }
    var address by remember { mutableStateOf("") }
    var scanBluetooth by remember { mutableIntStateOf(0) }
    var scanLan by remember { mutableIntStateOf(0) }
    var bluetoothStatus by remember { mutableStateOf<String?>(null) }
    var lanStatus by remember { mutableStateOf<String?>(null) }
    var lookupStatus by remember { mutableStateOf<String?>(null) }
    var qrStatus by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    fun pair(code: PairingCode, ip: DeviceAddress) {
        val nonce = pairingNonce ?: return
        checking = true
        qrStatus = "正在验证桌面屏"
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val key = LanPairing.pair(localNetwork.forAddress(ip), ip, code, nonce)
                    profile.saveWifi(code.deviceId, ip, key)
                }
                pairedScreen = profile.load()
                pairing = null
                pairingNonce = null
                qrStatus = "已添加桌面屏"
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                qrStatus = "配对失败。确认同一 Wi-Fi，长按桌面屏 BOOT 生成新二维码后重试"
            } finally {
                checking = false
            }
        }
    }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringExtra(PairingScannerActivity.ERROR)?.let { qrStatus = it }
        result.data?.getStringExtra(PairingScannerActivity.CONTENT)?.let { contents ->
            val scanned = PairingCode.parse(contents)
            if (pairing?.token != scanned?.token || pairing?.deviceId != scanned?.deviceId) {
                pairingNonce = scanned?.let { LanPairing.newNonce() }
            }
            pairing = scanned
            qrStatus = pairing?.let { "已识别设备 ${it.deviceId}，等待设备配对" }
                ?: "二维码无效，请扫描桌面屏的 LyricBridge 配对码"
            pairing?.let { code -> code.address?.let { pair(code, it) } }
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (bluetooth.hasPermissions()) scanBluetooth++ else bluetoothStatus = "需要附近设备权限才能搜索蓝牙"
    }

    LaunchedEffect(scanBluetooth) {
        if (scanBluetooth == 0) return@LaunchedEffect
        nearby = emptyMap()
        bluetoothStatus = "正在搜索蓝牙设备"
        try {
            withTimeoutOrNull(10_000L) {
                bluetooth.scan().collect { screen ->
                    nearby = nearby.filterValues { existing ->
                        existing.address != screen.address &&
                            (screen.deviceId == null || existing.deviceId != screen.deviceId)
                    } + (screen.address to screen)
                }
            }
            bluetoothStatus = if (nearby.isEmpty()) "未发现附近的 LyricBridge 屏幕" else "搜索完成"
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            bluetoothStatus = exception.localizedMessage ?: "蓝牙搜索失败"
        }
    }

    LaunchedEffect(scanLan) {
        if (scanLan == 0) return@LaunchedEffect
        local = emptyMap()
        lanStatus = "正在搜索同一局域网的设备"
        try {
            withTimeoutOrNull(8_000L) {
                lan.scan().collect { event ->
                    local = when (event) {
                        is LanDiscoveryEvent.Found -> local + (event.screen.deviceId to event.screen)
                        is LanDiscoveryEvent.Lost -> local.filterValues {
                            it.serviceName != event.serviceName
                        }
                    }
                }
            }
            lanStatus = if (local.isEmpty()) "未发现局域网设备，可核对网络或输入 IP" else "搜索完成"
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            lanStatus = exception.localizedMessage ?: "局域网搜索失败"
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("设备", style = MaterialTheme.typography.headlineMedium)
        Text(
            pairedScreen?.let {
                if (it.address == null) "已配对桌面屏 · ${it.deviceId} · 等待局域网地址"
                else "已添加桌面屏 · ${it.deviceId}"
            } ?: "设备尚未配对",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(enabled = !checking, onClick = {
            scanner.launch(Intent(context, PairingScannerActivity::class.java))
        }, modifier = Modifier.fillMaxWidth()) { Text("扫描桌面屏二维码") }
        qrStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

        HorizontalDivider()
        Text("附近蓝牙设备", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = {
            if (bluetooth.hasPermissions()) scanBluetooth++ else permissions.launch(bluetooth.permissions)
        }) { Text("搜索附近设备") }
        bluetoothStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        for (screen in nearby.values) {
            val alreadyPaired = screen.deviceId != null && screen.deviceId == pairedScreen?.deviceId
            TextButton(enabled = !checking, onClick = {
                if (screen.protocolVersion != null && screen.protocolVersion != 1) {
                    bluetoothStatus = "该设备的蓝牙协议版本暂不兼容"
                } else {
                    checking = true
                    bluetoothStatus = if (alreadyPaired) {
                        "正在验证 ${screen.name} 的蓝牙绑定"
                    } else {
                        "正在连接 ${screen.name}，请留意系统配对窗口"
                    }
                    scope.launch {
                        try {
                            val result = bluetoothPairing.pair(screen)
                            profile.saveBle(result.deviceId, result.address, result.key)
                            pairedScreen = profile.load()
                            bluetoothStatus = if (alreadyPaired) {
                                "蓝牙绑定已恢复；歌词仍通过当前可用的局域网通道同步"
                            } else {
                                "蓝牙配对成功；同一 Wi-Fi 下发现设备后可同步歌词"
                            }
                        } catch (_: TimeoutCancellationException) {
                            bluetoothStatus = "蓝牙配对超时，可重新点击设备再试"
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            bluetoothStatus = exception.localizedMessage ?: "蓝牙配对失败"
                        } finally {
                            checking = false
                        }
                    }
                }
            }) {
                Text(
                    "${screen.name} · ${screen.address.takeLast(5)}" +
                        if (alreadyPaired) " · 已配对" else "",
                )
            }
        }

        HorizontalDivider()
        Text("局域网设备", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { scanLan++ }) { Text("搜索同网络设备") }
        lanStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        for (screen in local.values.sortedBy { it.serviceName }) {
            val alreadyPaired = screen.deviceId == pairedScreen?.deviceId
            TextButton(onClick = {
                address = screen.address.displayText()
                if (screen.protocolVersion != 1) {
                    lanStatus = "该设备的局域网协议版本暂不兼容"
                } else if (alreadyPaired) {
                    checking = true
                    lanStatus = "正在验证 ${screen.serviceName} 的已配对身份"
                    scope.launch {
                        try {
                            val saved = profile.load() ?: error("配对记录不存在")
                            withContext(Dispatchers.IO) {
                                ScreenInfoClient.verifyPaired(
                                    localNetwork.forAddress(screen.address),
                                    screen.address,
                                    saved,
                                )
                            }
                            profile.updateWifiAddress(screen.deviceId, screen.address)
                            pairedScreen = profile.load()
                            lanStatus = "已恢复与 ${screen.serviceName} 的局域网连接"
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (_: Exception) {
                            lanStatus = "设备身份验证失败，请确认选择的是已配对屏幕"
                        } finally {
                            checking = false
                        }
                    }
                } else {
                    lanStatus = "已找到 ${screen.serviceName}，请扫描它屏幕上的二维码完成安全配对"
                }
            }) {
                Text("${screen.serviceName} · ${screen.address.host}" + if (alreadyPaired) " · 已配对" else "")
            }
        }
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.take(24) },
            label = { Text("手动输入设备 IP") },
            placeholder = { Text("192.168.1.10") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(enabled = address.isNotBlank() && !checking, onClick = {
            val parsed = DeviceAddress.parse(address)
            if (parsed == null) {
                lookupStatus = "请输入有效的 IPv4 地址或 IPv4:端口"
            } else if (pairing != null) {
                pairing?.let { pair(it, parsed) }
            } else {
                checking = true
                lookupStatus = "正在查询设备信息"
                scope.launch {
                    try {
                        val screen = withContext(Dispatchers.IO) { ScreenInfoClient.query(localNetwork.forAddress(parsed), parsed) }
                        if (screen.id == pairedScreen?.deviceId) {
                            val saved = profile.load() ?: error("配对记录不存在")
                            withContext(Dispatchers.IO) {
                                ScreenInfoClient.verifyPaired(localNetwork.forAddress(parsed), parsed, saved)
                            }
                            profile.updateWifiAddress(screen.id, parsed)
                            pairedScreen = profile.load()
                            lookupStatus = "已恢复与 ${screen.name} 的局域网连接"
                        } else {
                            lookupStatus = "已找到 ${screen.name}，扫描桌面屏二维码配对"
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        lookupStatus = "未读到设备信息，请核对 IP、局域网和固件版本"
                    } finally {
                        checking = false
                    }
                }
            }
        }) { Text(if (checking) "验证中" else if (pairing != null) "使用此 IP 配对" else "验证 IP") }
        lookupStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun DeviceAddress.displayText(): String =
    if (port == DeviceAddress.defaultPort) host else "$host:$port"
