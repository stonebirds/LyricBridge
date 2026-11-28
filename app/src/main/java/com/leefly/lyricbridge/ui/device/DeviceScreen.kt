package com.leefly.lyricbridge.ui.device

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.leefly.lyricbridge.device.DeviceAddress
import com.leefly.lyricbridge.device.PairingCode
import com.leefly.lyricbridge.device.PairedScreenStore
import com.leefly.lyricbridge.device.wifi.LanPairing
import com.leefly.lyricbridge.device.ble.BleDiscovery
import com.leefly.lyricbridge.device.ble.NearbyScreen
import com.leefly.lyricbridge.device.wifi.LanDiscovery
import com.leefly.lyricbridge.device.wifi.LanNetwork
import com.leefly.lyricbridge.device.wifi.LanDiscoveryEvent
import com.leefly.lyricbridge.device.wifi.ScreenInfoClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun DeviceScreen() {
    val context = LocalContext.current
    val bluetooth = remember(context) { BleDiscovery(context.applicationContext) }
    val lan = remember(context) { LanDiscovery(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val localNetwork = remember(context) { LanNetwork(context.applicationContext) }
    val profile = remember(context) { PairedScreenStore(context.applicationContext) }
    var pairedId by remember { mutableStateOf(profile.deviceId()) }
    var pairing by remember { mutableStateOf<PairingCode?>(null) }
    var pairingNonce by remember { mutableStateOf<String?>(null) }
    var nearby by remember { mutableStateOf(emptyMap<String, NearbyScreen>()) }
    var local by remember { mutableStateOf(emptySet<String>()) }
    var selected by remember { mutableStateOf<NearbyScreen?>(null) }
    var shortCode by remember { mutableStateOf("") }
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
                    profile.save(code.deviceId, ip, key)
                }
                pairedId = code.deviceId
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

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { contents ->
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
        selected = null
        shortCode = ""
        bluetoothStatus = "正在搜索蓝牙设备"
        try {
            withTimeoutOrNull(10_000L) {
                bluetooth.scan().collect { screen -> nearby = nearby + (screen.address to screen) }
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
        local = emptySet()
        lanStatus = "正在搜索同一局域网的设备"
        try {
            withTimeoutOrNull(8_000L) {
                lan.scan().collect { event ->
                    local = when (event) {
                        is LanDiscoveryEvent.Found -> local + event.name
                        is LanDiscoveryEvent.Lost -> local - event.name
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
        Text(if (pairedId == null) "设备尚未配对" else "已添加桌面屏 · $pairedId", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(enabled = !checking, onClick = {
            val options = ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("请对准桌面屏的配对二维码")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
            scanner.launch(options)
        }, modifier = Modifier.fillMaxWidth()) { Text("扫描桌面屏二维码") }
        qrStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

        HorizontalDivider()
        Text("附近蓝牙设备", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = {
            if (bluetooth.hasPermissions()) scanBluetooth++ else permissions.launch(bluetooth.permissions)
        }) { Text("搜索附近设备") }
        bluetoothStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        for (screen in nearby.values) {
            TextButton(onClick = {
                selected = screen
                shortCode = ""
            }) { Text("${screen.name}  ·  ${screen.address.takeLast(5)}") }
        }
        selected?.let {
            OutlinedTextField(
                value = shortCode,
                onValueChange = { code -> shortCode = code.filter { digit -> digit in '0'..'9' }.take(6) },
                label = { Text("屏幕上的 6 位配对码") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                supportingText = {
                    Text(if (PairingCode.isShortCode(shortCode)) "已输入 6 位，等待固件配对支持" else "输入短码以准备配对")
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        HorizontalDivider()
        Text("局域网设备", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { scanLan++ }) { Text("搜索同网络设备") }
        lanStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        for (name in local.sorted()) Text(name, style = MaterialTheme.typography.bodyMedium)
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
                        lookupStatus = "已找到 ${screen.name}，扫描桌面屏二维码配对"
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
