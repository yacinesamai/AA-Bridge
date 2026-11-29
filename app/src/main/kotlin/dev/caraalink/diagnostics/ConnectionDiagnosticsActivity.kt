package dev.caraalink.diagnostics

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder

/**
 * Live view of the car transport and Android Auto receiver state.
 * Intended to make connection failures diagnosable on-device without adb.
 */
class ConnectionDiagnosticsActivity : Activity() {

    private lateinit var statusView: TextView
    private val mainHandler = Handler(Looper.getMainLooper())

    private val listener: (ConnectionSnapshot) -> Unit = { snapshot ->
        mainHandler.post { render(snapshot) }
    }

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                render(ConnectionStateHolder.snapshot)
                mainHandler.postDelayed(this, REFRESH_INTERVAL_MS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        statusView = TextView(this).apply {
            setTextColor(Color.parseColor("#F2F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setLineSpacing(dp(6).toFloat(), 1f)
        }
        val pad = dp(24)
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.parseColor("#0E1116"))
            addView(TextView(this@ConnectionDiagnosticsActivity).apply {
                text = "Connection diagnostics"
                setTextColor(Color.parseColor("#F2F5F7"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                setPadding(0, 0, 0, dp(20))
            })
            addView(statusView)
        })
        render(ConnectionStateHolder.snapshot)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onResume() {
        super.onResume()
        ConnectionStateHolder.addListener(listener)
        render(ConnectionStateHolder.snapshot)
        mainHandler.removeCallbacks(refreshRunnable)
        mainHandler.post(refreshRunnable)
    }

    override fun onPause() {
        mainHandler.removeCallbacks(refreshRunnable)
        ConnectionStateHolder.removeListener(listener)
        super.onPause()
    }

    @Suppress("DEPRECATION")
    private fun isAndroidAutoInstalled(): Boolean =
        runCatching {
            packageManager.getPackageInfo(ANDROID_AUTO_PACKAGE, 0)
        }.isSuccess

    private fun render(snapshot: ConnectionSnapshot) {
        val probe = AaSessionProbe.active
        val aaInstalled = isAndroidAutoInstalled()
        val serverRunning = AndroidAutoServer.isRunning()
        val videoAge = probe?.lastVideoFrameAt?.takeIf { it > 0L }?.let {
            ((System.currentTimeMillis() - it).coerceAtLeast(0L) / 1000L)
        }

        statusView.text = buildString {
            appendLine("CAR LINK")
            appendLine("Phase: ${snapshot.phase}")
            appendLine("Link: ${snapshot.link}")
            appendLine("Car: ${snapshot.carName ?: "-"}")
            appendLine("Accessory: ${snapshot.accessoryManufacturer ?: "-"} / ${snapshot.accessoryModel ?: "-"}")
            appendLine("Bytes read: ${snapshot.bytesRead}")
            appendLine("Bytes written: ${snapshot.bytesWritten}")
            appendLine("Reconnect attempts: ${snapshot.reconnectAttempts}")
            appendLine("Last error: ${snapshot.lastError ?: "-"}")
            appendLine()
            appendLine("ANDROID AUTO")
            appendLine("App installed: ${if (aaInstalled) "YES" else "NO"}")
            appendLine("Server 127.0.0.1:${AndroidAutoServer.PORT}: ${if (serverRunning) "LISTENING" else "NOT LISTENING"}")
            appendLine("Session: ${if (probe != null) "ACTIVE" else "INACTIVE"}")
            appendLine("Connection: ${if (probe?.isConnectionActive == true) "CONNECTED" else "NOT CONNECTED"}")
            appendLine("Video: ${if (probe?.hasReceivedVideo == true) "RECEIVED" else "NOT RECEIVED"}")
            appendLine("Last video frame: ${videoAge?.let { "${it}s ago" } ?: "-"}")
        }
    }

    companion object {
        private const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"
        private const val REFRESH_INTERVAL_MS = 2_000L
    }
}
