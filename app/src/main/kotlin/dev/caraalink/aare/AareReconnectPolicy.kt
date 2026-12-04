package dev.caraalink.aare

import java.io.IOException

/**
 * Distinguishes recoverable transport loss from protocol, identity and trust failures.
 * Certificate pin refusals are handled separately by the service before this policy is used.
 */
internal object AareReconnectPolicy {
    fun shouldRetry(reason: String, error: Throwable?): Boolean {
        if (reason.contains("read failed", ignoreCase = true) ||
            reason.contains("write failed", ignoreCase = true) ||
            reason.startsWith("watchdog", ignoreCase = true)
        ) return true

        val visited = HashSet<Throwable>()
        var cause = error
        while (cause != null && visited.add(cause)) {
            if (cause is IOException) return true
            cause = cause.cause
        }
        return false
    }
}
