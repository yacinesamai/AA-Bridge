package dev.caraalink.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog

data class CallEntry(val name: String, val number: String, val date: Long, val typeLabel: String)

object CallHistory {
    fun load(context: Context): List<CallEntry> {
        if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val result = ArrayList<CallEntry>()
        val projection = arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE)
        runCatching {
            context.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC")?.use { cursor ->
                val name = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val number = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val date = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val type = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                while (cursor.moveToNext() && result.size < 30) {
                    val label = when (cursor.getInt(type)) {
                        CallLog.Calls.INCOMING_TYPE -> "Entrant"
                        CallLog.Calls.OUTGOING_TYPE -> "Sortant"
                        CallLog.Calls.MISSED_TYPE -> "Manqué"
                        CallLog.Calls.REJECTED_TYPE -> "Refusé"
                        else -> "Appel"
                    }
                    result.add(CallEntry(cursor.getString(name).orEmpty(), cursor.getString(number).orEmpty(), cursor.getLong(date), label))
                }
            }
        }
        return result
    }
}
