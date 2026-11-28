package com.leefly.lyricbridge

import com.leefly.lyricbridge.device.ble.parseBleAdvertisement
import com.leefly.lyricbridge.device.wifi.parseLanScreen
import com.leefly.lyricbridge.device.wifi.takeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceDiscoveryTest {
    @Test
    fun parsesFirmwareBleAdvertisement() {
        val payload = byteArrayOf(1, 1) + deviceId.toByteArray(Charsets.US_ASCII)

        val advertisement = parseBleAdvertisement(payload)

        assertEquals(deviceId, advertisement?.deviceId)
        assertEquals(1, advertisement?.protocolVersion)
        assertTrue(advertisement?.paired == true)
    }

    @Test
    fun rejectsMalformedBleAdvertisement() {
        assertNull(parseBleAdvertisement(byteArrayOf(1, 0)))
        assertNull(parseBleAdvertisement(byteArrayOf(1, 0) + "not-a-device".toByteArray()))
    }

    @Test
    fun parsesResolvedLanService() {
        val screen = parseLanScreen(
            serviceName = "LyricBridge",
            host = "192.168.1.28",
            port = 8787,
            attributes = mapOf(
                "id" to deviceId.toByteArray(Charsets.UTF_8),
                "version" to "1".toByteArray(Charsets.US_ASCII),
            ),
        )

        assertEquals(deviceId, screen?.deviceId)
        assertEquals("192.168.1.28", screen?.address?.host)
        assertEquals(8787, screen?.address?.port)
        assertEquals(1, screen?.protocolVersion)
    }

    @Test
    fun rejectsLanServiceWithoutStableIdentity() {
        assertNull(
            parseLanScreen(
                "LyricBridge",
                "192.168.1.28",
                8787,
                mapOf("version" to "1".toByteArray()),
            ),
        )
    }

    @Test
    fun truncatesLyricsAtCompleteUtf8CodePoints() {
        assertEquals("中文", "中文歌词".takeUtf8(6))
        assertEquals("A😀", "A😀B".takeUtf8(5))
        assertEquals(5, "A😀".takeUtf8(5).toByteArray(Charsets.UTF_8).size)
    }

    private companion object {
        const val deviceId = "102030abcdef"
    }
}
