package dev.caraalink.aare

import net.prototux.aare.aap.SocketTransport
import net.prototux.aare.aap.Transport
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * TCP ingress for the embedded AARE phone-side server.
 *
 * This listener deliberately binds to IPv4 loopback only. It never exposes the
 * AARE server on Wi-Fi, Ethernet, or another network interface.
 *
 * The callback takes ownership of each [Transport] when it returns normally.
 * The listener keeps track of accepted sockets so stop() can unblock both the
 * accept loop and any active AAP session.
 */
class AareLoopbackServer(
    private val port: Int = DEFAULT_PORT,
    private val onConnection: (Transport) -> Unit,
) {
    private val stopped = AtomicBoolean(true)
    private val clients = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    /** Actual bound port; useful for diagnostics and ephemeral-port tests. */
    val boundPort: Int
        get() = serverSocket?.localPort ?: -1

    @Synchronized
    @Throws(IOException::class)
    fun start() {
        if (!stopped.get()) return

        val listener = ServerSocket()
        try {
            listener.reuseAddress = true
            listener.bind(InetSocketAddress(InetAddress.getByName(LOOPBACK), port))
        } catch (error: IOException) {
            runCatching { listener.close() }
            throw error
        }

        stopped.set(false)
        serverSocket = listener
        acceptThread = Thread({ acceptLoop(listener) }, THREAD_NAME).apply {
            isDaemon = true
            start()
        }
    }

    private fun acceptLoop(listener: ServerSocket) {
        while (!stopped.get()) {
            val socket = try {
                listener.accept()
            } catch (error: SocketException) {
                if (!stopped.get()) throw error
                break
            } catch (error: IOException) {
                if (stopped.get()) break
                continue
            }

            if (stopped.get()) {
                runCatching { socket.close() }
                break
            }

            socket.tcpNoDelay = true
            runCatching { socket.sendBufferSize = 512 * 1024 }
            runCatching { socket.receiveBufferSize = 256 * 1024 }
            clients.add(socket)

            val transport = TrackedSocketTransport(socket) { clients.remove(socket) }
            try {
                onConnection(transport)
            } catch (error: Exception) {
                transport.close()
            }
        }
    }

    @Synchronized
    fun stop() {
        if (!stopped.compareAndSet(false, true)) return

        runCatching { serverSocket?.close() }
        serverSocket = null

        clients.toList().forEach { socket -> runCatching { socket.close() } }
        clients.clear()

        acceptThread?.takeIf { it !== Thread.currentThread() }?.let { thread ->
            runCatching { thread.join(STOP_JOIN_MS) }
        }
        acceptThread = null
    }

    private class TrackedSocketTransport(
        private val socket: Socket,
        private val onClosed: () -> Unit,
    ) : Transport {
        private val delegate = SocketTransport(socket)

        override val name: String get() = delegate.name
        override val input get() = delegate.input
        override val output get() = delegate.output

        override fun close() {
            try {
                delegate.close()
            } finally {
                onClosed()
            }
        }
    }

    companion object {
        const val DEFAULT_PORT = 5277
        const val LOOPBACK = "127.0.0.1"

        private const val THREAD_NAME = "aa-bridge-aare-loopback"
        private const val STOP_JOIN_MS = 1_000L
    }
}
