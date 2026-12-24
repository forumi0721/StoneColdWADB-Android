package kr.stonecold.wadb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class AdbOperationTest {
    @Test fun wifiAddressesExcludeUnusableAndDeduplicate() {
        val addresses = listOf("192.168.1.51", "127.0.0.1", "169.254.1.1", "::1", "192.168.1.51", "10.0.0.2")
            .map(InetAddress::getByName)
        assertEquals(listOf("10.0.0.2", "192.168.1.51"), usableIpv4Addresses(addresses))
    }
    @Test fun matchingStateReportsPort() {
        assertTrue(operationMessage(true, true, null).contains("열려"))
        assertTrue(operationMessage(false, false, null).contains("닫혀"))
    }
    @Test fun mismatchIsReported() {
        assertTrue(operationMessage(false, true, null).contains("적용되지"))
        assertTrue(operationMessage(true, false, null).contains("적용되지"))
    }
    @Test fun rootErrorTakesPrecedenceOverObservedPort() {
        assertEquals("권한 거부", operationMessage(true, true, "권한 거부"))
    }
}
