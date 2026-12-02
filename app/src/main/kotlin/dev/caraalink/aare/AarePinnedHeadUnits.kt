package dev.caraalink.aare

import android.content.Context
import net.prototux.aare.aap.PinStore
import java.security.MessageDigest

/**
 * Persistent app-private certificate pins for head units connecting to AARE.
 * This store does not enable trust-on-first-use: session policy must explicitly
 * decide when a newly observed peer is trusted.
 */
class AarePinnedHeadUnits(context: Context) : PinStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    override fun get(peerKey: String): Set<String> =
        preferences.getStringSet(storageKey(peerKey), emptySet())?.toSet().orEmpty()

    override fun add(peerKey: String, sha256: String) {
        require(sha256.matches(FINGERPRINT_PATTERN)) { "Invalid SHA-256 certificate fingerprint" }
        synchronized(preferences) {
            val updated = get(peerKey) + sha256.lowercase()
            check(preferences.edit().putStringSet(storageKey(peerKey), updated).commit()) {
                "Unable to persist trusted AARE head-unit certificate"
            }
        }
    }

    private fun storageKey(peerKey: String): String {
        require(peerKey.isNotBlank()) { "AARE peer key must not be blank" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(peerKey.toByteArray(Charsets.UTF_8))
        val encoded = digest.joinToString("") { "%02x".format(it) }
        return "peer_" + encoded
    }

    companion object {
        private const val PREFERENCES_NAME = "aare_trusted_head_units"
        private val FINGERPRINT_PATTERN = Regex("(?i)[0-9a-f]{64}")
    }
}
