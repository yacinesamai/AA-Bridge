package dev.caraalink.home

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle

/**
 * A see-through screen that only asks for the contacts / phone permissions, then closes.
 * The car screen cannot show system dialogs, so it opens this on the phone (or posts a
 * notification that opens it).
 */
class PhonePermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val missing = PERMISSIONS.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            finish()
            return
        }
        requestPermissions(missing.toTypedArray(), 42)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        finish()
    }

    companion object {
        val PERMISSIONS = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
        )

        /** Opens the permission screen on the phone, and leaves a notification as a fallback. */
        fun request(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, PhonePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            runCatching {
                val nm = app.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(
                    NotificationChannel("phone_perms", "Autorisations téléphone", NotificationManager.IMPORTANCE_HIGH),
                )
                val pi = PendingIntent.getActivity(app, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val n = Notification.Builder(app, "phone_perms")
                    .setSmallIcon(android.R.drawable.sym_action_call)
                    .setContentTitle("Autoriser Contacts et Téléphone")
                    .setContentText("Touchez ici pour autoriser l'accès, puis revenez à la voiture.")
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build()
                nm.notify(4207, n)
            }
        }
    }
}
