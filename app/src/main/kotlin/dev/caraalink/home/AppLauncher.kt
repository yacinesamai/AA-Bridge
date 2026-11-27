package dev.caraalink.home

import android.content.Context
import android.content.Intent

object AppLauncher {
    /** Package name of the first launcher app whose label contains [needle] (e.g. "yacine"), or null. */
    fun findByLabel(context: Context, needle: String): String? {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .firstOrNull { it.loadLabel(pm).toString().contains(needle, ignoreCase = true) }
            ?.activityInfo?.packageName
    }
}
