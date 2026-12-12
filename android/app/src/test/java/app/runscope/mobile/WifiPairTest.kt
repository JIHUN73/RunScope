package app.runscope.mobile

import app.runscope.mobile.data.*
import org.junit.Assert.*
import org.junit.Test

class WifiPairTest {
    @Test fun samePrivateNetworkOnly() {
        val pc = privateIp("192.168.3.5")!!
        assertTrue(sameLan(pc, privateIp("192.168.3.6")!!,24))
        for (bad in listOf("192.168.4.2","192.168.3.0","192.168.3.255","192.168.3.5")) {
            assertFalse(sameLan(pc, privateIp(bad)!!,24))
        }
        assertFalse(sameLan(pc, privateIp("192.168.3.6")!!,8))
        for (bad in listOf("example.com","127.0.0.1","0.0.0.0","172.32.2.1","203.0.113.1",
            "192.168.2.257","192.168.1.01","10.0.0.1:443","10.1.1.1/path","::1")) assertNull(privateIp(bad))
    }

    @Test fun pairingProofIsBoundToCertificate() {
        val code = cleanCode("a234 bcde-5678")
        assertEquals("A234BCDE5678", code)
        val der = ByteArray(512) { it.toByte() }
        val proof = "16672719981d8197557085400a8e25fb8e6da175f872cb56ef612616eba4c475".chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val packet = "RunScope2\u0000".toByteArray()+proof+der
        val result = requireNotNull(verifyPc(packet,code))
        assertArrayEquals(der,result.certificate)
        assertNotEquals(result.token,verifyPc(packet,code)?.token)
        assertNull(verifyPc(packet,"B234BCDE5678"))
        packet[packet.lastIndex] = 0
        assertNull(verifyPc(packet,code))
        assertNull(verifyPc(ByteArray(0),code))
    }
}
