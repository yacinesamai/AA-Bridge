package dev.caraalink.home

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle

/** Requests sensitive phone/calendar permissions on the handset, never on the projected display. */
class CarDataPermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = intent.getStringArrayExtra(EXTRA_PERMISSIONS)?.toList().orEmpty()
        val missing = requested.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) { finish(); return }
        requestPermissions(missing.toTypedArray(), 73)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        finish()
    }

    companion object {
        private const val EXTRA_PERMISSIONS = "permissions"
        fun request(context: Context, permissions: Array<String>, title: String) {
            val app = context.applicationContext
            val intent = Intent(app, CarDataPermissionActivity::class.java)
                .putExtra(EXTRA_PERMISSIONS, permissions)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(intent) }
            runCatching {
                val nm = app.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel("car_data_perms", "Autorisations AA-Bridge", NotificationManager.IMPORTANCE_HIGH))
                val pi = PendingIntent.getActivity(app, permissions.contentHashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                nm.notify(4273, Notification.Builder(app, "car_data_perms")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Autoriser $title")
                    .setContentText("Touchez ici pour accorder l'autorisation sur le téléphone.")
                    .setContentIntent(pi).setAutoCancel(true).build())
            }
        }
    }
}
