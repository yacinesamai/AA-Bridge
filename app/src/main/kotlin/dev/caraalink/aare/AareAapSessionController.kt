package dev.caraalink.aare

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import net.prototux.aare.aap.AapLog
import net.prototux.aare.aap.AapSession
import net.prototux.aare.aap.PhoneDescription
import net.prototux.aare.aap.ServiceChannel
import net.prototux.aare.aap.SessionOptions
import net.prototux.aare.aap.Transport
import aap_protobuf.service.control.message.ServiceDiscoveryResponseOuterClass.ServiceDiscoveryResponse
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

/**
 * Owns the phone-side AAP session lifecycle.
 *
 * Production transports (USB or wireless) are supplied by the connection layer.
 * The optional loopback listener is only a developer/test ingress; it is not
 * the normal Android Auto USB transport.
 *
 * Channel selection stays with the caller so AA-Bridge can expose its own
 * dashboard rather than importing AARE's Compose car UI. Head-unit
 * certificates are pinned per peer; unknown peers are rejected until an
 * explicit approval flow is provided.
 */
class AareAapSessionController(
    context: Context,
    private val peerKey: String,
    private val channels: (AapSession, ServiceDiscoveryResponse) -> List<ServiceChannel>,
    private val onSessionRunning: (AapSession) -> Unit = {},
    private val onSessionClosed: (String, Throwable?, String?) -> Unit = { _, _, _ -> },
    private val trustOnFirstUse: Boolean = false,
) {
    private val appContext = context.applicationContext
    private val identityStore = AarePhoneIdentityStore(appContext)
    private val pins = AarePinnedHeadUnits(appContext)
    private val activeSession = AtomicReference<AapSession?>(null)

    @Volatile
    private var server: AareLoopbackServer? = null

    /**
     * Starts AAP directly on an already-opened transport (the normal USB path).
     * Ownership of [transport] passes to this controller.
     */
    @Synchronized
    fun start(transport: Transport) {
        if (server != null) {
            Log.w(TAG, "direct AAP transport refused while developer listener is active")
            runCatching { transport.close() }
            return
        }
        accept(transport)
    }

    /** Starts the optional loopback developer listener; not used for USB projection. */
    @Synchronized
    @Throws(IOException::class)
    fun start(port: Int = AareLoopbackServer.DEFAULT_PORT) {
        if (server != null) return
        // Generate/load the identity before binding so startup failures are immediate and visible.
        identityStore.loadOrCreate()
        val next = AareLoopbackServer(port) { transport -> accept(transport) }
        next.start()
        server = next
        Log.i(TAG, "embedded AARE developer listener started on 127.0.0.1:${next.boundPort}")
    }

    @Synchronized
    fun stop() {
        val listener = server
        server = null
        listener?.stop()
        activeSession.getAndSet(null)?.stop()
        Log.i(TAG, "AAP session controller stopped")
    }

    fun isRunning(): Boolean = server?.boundPort != null && server?.boundPort != -1

    private fun accept(transport: Transport) {
        val previous = activeSession.get()
        if (previous != null && !previous.isClosed) {
            Log.w(TAG, "rejecting additional AARE peer while a session is active")
            runCatching { transport.close() }
            onSessionClosed("AARE session already active", null, null)
            return
        }

        val identity = try {
            identityStore.loadOrCreate()
        } catch (error: Exception) {
            Log.e(TAG, "cannot load embedded AARE phone identity", error)
            runCatching { transport.close() }
            onSessionClosed("AARE identity initialization failed", error, null)
            return
        }

        lateinit var session: AapSession
        val callbacks = object : AapSession.Callbacks {
            override fun onServiceDiscovery(
                session: AapSession,
                response: ServiceDiscoveryResponse,
            ): List<ServiceChannel> {
                Log.i(TAG, "AARE service discovery: ${response.channelsCount} services offered")
                return try {
                    channels(session, response)
                } catch (error: Exception) {
                    Log.e(TAG, "AARE channel selection failed", error)
                    emptyList()
                }
            }

            override fun onRunning(session: AapSession) {
                Log.i(TAG, "AARE AAP session running")
                onSessionRunning.invoke(session)
            }

            override fun onClosed(session: AapSession, reason: String, error: Throwable?) {
                val fingerprint = session.pinRefusal?.fingerprint
                if (fingerprint != null) {
                    Log.w(TAG, "AARE head-unit certificate requires explicit approval: $fingerprint")
                }
                activeSession.compareAndSet(session, null)
                Log.i(TAG, "AARE AAP session closed: $reason", error)
                onSessionClosed.invoke(reason, error, fingerprint)
            }
        }

        session = AapSession(
            transport = transport,
            identity = identity,
            phone = PhoneDescription(
                deviceName = listOf(Build.MANUFACTURER, Build.MODEL)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                    .ifBlank { "Android phone" },
                label = "AA-Bridge",
            ),
            callbacks = callbacks,
            log = AndroidAapLog,
            options = SessionOptions(
                sendPings = false,
                pins = pins,
                peerKey = peerKey,
                trustOnFirstUse = trustOnFirstUse,
                clockNanos = SystemClock::elapsedRealtimeNanos,
            ),
        )

        if (!activeSession.compareAndSet(previous?.takeIf { it.isClosed }, session) &&
            !activeSession.compareAndSet(null, session)
        ) {
            runCatching { transport.close() }
            onSessionClosed("AARE session ownership conflict", null, null)
            return
        }

        try {
            session.start()
        } catch (error: Exception) {
            activeSession.compareAndSet(session, null)
            runCatching { transport.close() }
            Log.e(TAG, "unable to start AARE AAP session", error)
            onSessionClosed("AARE session start failed", error, null)
        }
    }

    private object AndroidAapLog : AapLog {
        override fun d(msg: String) { Log.d(TAG, msg) }
        override fun i(msg: String) { Log.i(TAG, msg) }
        override fun w(msg: String, t: Throwable?) { Log.w(TAG, msg, t) }
        override fun e(msg: String, t: Throwable?) { Log.e(TAG, msg, t) }
    }

    private companion object {
        const val TAG = "AareAapSession"
    }
}
