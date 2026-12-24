package kr.stonecold.wadb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbOperationTest {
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
