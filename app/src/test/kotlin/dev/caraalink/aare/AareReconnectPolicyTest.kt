package dev.caraalink.aare

import java.io.EOFException
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AareReconnectPolicyTest {
    @Test
    fun retriesKnownTransportFailureReasons() {
        assertTrue(AareReconnectPolicy.shouldRetry("read failed: EIO", null))
        assertTrue(AareReconnectPolicy.shouldRetry("write failed", null))
        assertTrue(AareReconnectPolicy.shouldRetry("watchdog timeout", null))
    }

    @Test
    fun retriesIoExceptionsIncludingNestedCauses() {
        assertTrue(AareReconnectPolicy.shouldRetry("session closed", IOException("USB disconnected")))
        assertTrue(AareReconnectPolicy.shouldRetry("session closed", IllegalStateException("transport", EOFException())))
    }

    @Test
    fun doesNotRetryNonTransportProtocolFailures() {
        assertFalse(AareReconnectPolicy.shouldRetry("invalid handshake", IllegalArgumentException("bad protocol")))
        assertFalse(AareReconnectPolicy.shouldRetry("session closed", null))
    }
}
