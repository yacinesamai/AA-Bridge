package dev.caraalink.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract

data class Contact(val name: String, val number: String)

/** The phone's contacts, read live (nothing is copied or stored). */
object PhoneBook {
    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Blocking: call off the main thread. Sorted by name, one entry per distinct name+number. */
    fun load(context: Context): List<Contact> {
        if (!allowed(context)) return emptyList()
        val out = ArrayList<Contact>()
        val seen = HashSet<String>()
        runCatching {
            val phone = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val nameCol = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            val numCol = ContactsContract.CommonDataKinds.Phone.NUMBER
            context.contentResolver.query(phone, arrayOf(nameCol, numCol), null, null, "$nameCol COLLATE LOCALIZED ASC")?.use { c ->
                val ni = c.getColumnIndexOrThrow(nameCol)
                val pi = c.getColumnIndexOrThrow(numCol)
                while (c.moveToNext()) {
                    val name = c.getString(ni)?.trim().orEmpty()
                    val number = c.getString(pi)?.trim().orEmpty()
                    if (name.isEmpty() || number.isEmpty()) continue
                    if (seen.add(name.lowercase() + "|" + number.filter { it.isDigit() })) out.add(Contact(name, number))
                }
            }
        }
        return out
    }

    /** Name of the contact with this number, or null. */
    fun nameFor(context: Context, number: String): String? {
        if (!allowed(context) || number.isBlank()) return null
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
    }
}
