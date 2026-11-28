package com.leefly.lyricbridge

import com.leefly.lyricbridge.device.DeviceAddress
import com.leefly.lyricbridge.device.PairingCode
import com.leefly.lyricbridge.device.wifi.LanPairing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingCodeTest {
    private val uri = "lyricbridge://pair?v=1&id=screen_001&token=Abcdefg1234567890_Hijk"

    @Test
    fun acceptsOnlyExpectedPairingPayload() {
        assertEquals("screen_001", PairingCode.parse(uri)?.deviceId)
        assertNull(PairingCode.parse(uri + "&id=screen_002"))
        assertNull(PairingCode.parse(uri.replace("v=1", "v=2")))
        assertNull(PairingCode.parse(uri.replace("lyricbridge://", "https://")))
        assertNull(PairingCode.parse(uri + "#fragment"))
        assertEquals("192.168.0.12", PairingCode.parse(uri + "&ip=192.168.0.12")?.address?.host)
        assertNull(PairingCode.parse(uri + "&ip=localhost"))
        assertTrue(PairingCode.isShortCode("012345"))
        assertFalse(PairingCode.isShortCode("12345"))
    }

    @Test
    fun pairingProofMatchesFirmwareWireFormat() {
        assertEquals(
            "fb53c20acef4683d317f26973a667f5c515684c42f95c1178a8f134b3f84a8b0",
            LanPairing.signature("Abcdefg1234567890_Hijk", "client", "screen_001", "01234567890123456789012345678901"),
        )
    }

    @Test
    fun manualAddressRequiresExplicitIpv4AndValidPort() {
        assertEquals(DeviceAddress.defaultPort, DeviceAddress.parse("192.168.1.10")?.port)
        assertNotNull(DeviceAddress.parse("10.0.0.15:9000"))
        assertNull(DeviceAddress.parse("192.168.1.256"))
        assertNull(DeviceAddress.parse("192.168.1.01"))
        assertNull(DeviceAddress.parse("192.168.1.10:99999"))
        assertNull(DeviceAddress.parse("http://192.168.1.10"))
    }
}
