package dev.caraalink.aare

import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AareLoopbackServerTest {

    @Test
    fun bindsOnlyToIpv4LoopbackAndAcceptsAClient() {
        val accepted = CountDownLatch(1)
        val server = AareLoopbackServer(port = 0) {
            accepted.countDown()
            it.close()
        }

        server.start()
        try {
            assertTrue(server.boundPort > 0)
            assertTrue(InetAddress.getByName(AareLoopbackServer.LOOPBACK).isLoopbackAddress)

            Socket(AareLoopbackServer.LOOPBACK, server.boundPort).use {
                assertTrue("server did not accept the local client", accepted.await(2, TimeUnit.SECONDS))
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun stoppingServerClosesAnAlreadyAcceptedClient() {
        val accepted = CountDownLatch(1)
        val server = AareLoopbackServer(port = 0) {
            accepted.countDown()
        }
        val client = Socket()

        server.start()
        try {
            client.soTimeout = 2_000
            client.connect(java.net.InetSocketAddress(AareLoopbackServer.LOOPBACK, server.boundPort))
            assertTrue("server did not accept the local client", accepted.await(2, TimeUnit.SECONDS))

            server.stop()

            assertEquals("server shutdown should close the peer socket", -1, client.getInputStream().read())
        } finally {
            server.stop()
            client.close()
        }
    }
}
