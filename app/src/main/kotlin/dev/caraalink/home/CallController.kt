package dev.caraalink.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager

/**
 * Place, answer and end phone calls from the car screen, and follow the call state.
 * The phone keeps its own call screen and the call sound goes where it always goes
 * (Bluetooth to the car); this only drives the call. Use from the main thread.
 */
@Suppress("DEPRECATION")
object CallController {
    enum class State { IDLE, RINGING, ACTIVE }

    var state = State.IDLE
        private set
    var number = ""
        private set
    var name = ""
        private set
    var onChange: (() -> Unit)? = null

    private var listener: PhoneStateListener? = null
    private var telephony: TelephonyManager? = null

    private fun granted(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun canCall(context: Context) = granted(context, Manifest.permission.CALL_PHONE)
    fun canObserve(context: Context) = granted(context, Manifest.permission.READ_PHONE_STATE)
    fun canAnswer(context: Context) = granted(context, Manifest.permission.ANSWER_PHONE_CALLS)

    /** True when every permission the phone page needs is granted. */
    fun allGranted(context: Context) =
        PhoneBook.allowed(context) && canCall(context) && canObserve(context) && canAnswer(context)

    @SuppressLint("MissingPermission")
    fun start(context: Context) {
        if (listener != null || !canObserve(context)) return
        val app = context.applicationContext
        val tm = app.getSystemService(TelephonyManager::class.java) ?: return
        val l = object : PhoneStateListener() {
            override fun onCallStateChanged(callState: Int, incoming: String?) {
                state = when (callState) {
                    TelephonyManager.CALL_STATE_RINGING -> State.RINGING
                    TelephonyManager.CALL_STATE_OFFHOOK -> State.ACTIVE
                    else -> State.IDLE
                }
                if (callState == TelephonyManager.CALL_STATE_RINGING) {
                    number = incoming.orEmpty()
                    name = PhoneBook.nameFor(app, number).orEmpty()
                }
                if (state == State.IDLE) {
                    number = ""
                    name = ""
                }
                onChange?.invoke()
            }
        }
        telephony = tm
        listener = l
        tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
    }

    fun stop() {
        listener?.let { telephony?.listen(it, PhoneStateListener.LISTEN_NONE) }
        listener = null
        telephony = null
    }

    @SuppressLint("MissingPermission")
    fun dial(context: Context, raw: String, displayName: String = ""): Boolean {
        if (!canCall(context)) return false
        val clean = raw.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (clean.isEmpty()) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        number = clean
        name = displayName
        return runCatching { telecom.placeCall(Uri.fromParts("tel", clean, null), Bundle()) }.isSuccess
    }

    @SuppressLint("MissingPermission")
    fun hangUp(context: Context): Boolean {
        if (!canAnswer(context)) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        return runCatching { telecom.endCall() }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun answer(context: Context): Boolean {
        if (!canAnswer(context)) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        return runCatching { telecom.acceptRingingCall(); true }.getOrDefault(false)
    }
}
