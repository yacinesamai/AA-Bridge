package dev.caraalink.aare

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AareUsbAccessoryTransportTest {
    @Test
    fun recognizesStandardAndroidAutoAccessoryModels() {
        assertTrue(AareUsbAccessoryTransport.isAndroidAutoModel("Android Auto"))
        assertTrue(AareUsbAccessoryTransport.isAndroidAutoModel("Android Open Automotive Protocol"))
    }

    @Test
    fun trimsModelWhitespaceBeforeMatching() {
        assertTrue(AareUsbAccessoryTransport.isAndroidAutoModel(" Android Auto "))
    }

    @Test
    fun doesNotCaptureUnrelatedAccessoryModels() {
        assertFalse(AareUsbAccessoryTransport.isAndroidAutoModel("CarbitLink"))
        assertFalse(AareUsbAccessoryTransport.isAndroidAutoModel("Android"))
        assertFalse(AareUsbAccessoryTransport.isAndroidAutoModel(""))
        assertFalse(AareUsbAccessoryTransport.isAndroidAutoModel(null))
    }
}
