package dev.caraalink.aare

import android.content.Context
import android.util.Base64
import android.util.Log
import net.prototux.aare.aap.PhoneIdentity
import net.prototux.aare.aap.cert.SelfSignedCertificate
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.PrivateKey
import java.security.Signature
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/**
 * Persistent phone-side TLS identity for the embedded AARE server.
 *
 * Factory head units commonly require the Google Automotive Link-issued phone identity used by
 * Android Auto. We therefore prefer the current, independently verified Android Auto certificate
 * when it is available. A local self-signed identity remains the offline fallback for head units
 * that accept it. Both identities and private keys stay in app-private internal storage.
 */
class AarePhoneIdentityStore(context: Context) {
    private val appContext = context.applicationContext
    private val directory = File(appContext.filesDir, "aare/identity")
    private val googleDirectory = File(appContext.filesDir, "aare/google-identity")

    @Synchronized
    fun loadOrCreate(): PhoneIdentity =
        loadGoogleIdentity() ?: loadOrCreateGenerated()

    /**
     * Refreshes the Google-issued identity on a worker thread before a car connection is attempted.
     * Returns true when a currently valid Google identity is available; false means the caller can
     * still use the generated fallback on head units that do not require Google's certificate.
     */
    @Synchronized
    fun refreshGoogleIdentityIfNeeded(): Boolean {
        val current = loadGoogleIdentity()
        if (current != null && current.certificate.notAfter.time - System.currentTimeMillis() > REFRESH_BEFORE_EXPIRY_MS) {
            return true
        }

        return try {
            val metadata = JSONObject(download("$CERTIFICATE_BASE/metadata.json"))
            val version = metadata.optString("version").ifBlank { "latest" }
            val certificatePem = download("$CERTIFICATE_BASE/certificate.pem")
            val privateKeyPem = download("$CERTIFICATE_BASE/private-key.pem")
            val verified = readIdentity(certificatePem.toByteArray(Charsets.US_ASCII), privateKeyPem.toByteArray(Charsets.US_ASCII), requireGoogleIssuer = true)
            replaceGoogleIdentity(certificatePem, privateKeyPem)
            Log.i(TAG, "verified Android Auto phone identity downloaded (version=$version, expires=${verified.certificate.notAfter})")
            true
        } catch (error: Exception) {
            Log.w(TAG, "Google-issued AARE phone identity unavailable; keeping the self-signed fallback", error)
            loadGoogleIdentity() != null
        }
    }

    private fun loadOrCreateGenerated(): PhoneIdentity {
        val certificateFile = File(directory, CERTIFICATE_FILE)
        val keyFile = File(directory, PRIVATE_KEY_FILE)

        val existing = runCatching {
            require(certificateFile.isFile && keyFile.isFile) { "AARE identity is incomplete" }
            readIdentity(certificateFile.readBytes(), keyFile.readBytes())
        }.getOrNull()
        if (existing != null) return existing

        directory.deleteRecursively()
        check(directory.mkdirs() || directory.isDirectory) {
            "Unable to create private AARE identity directory"
        }

        val generated = SelfSignedCertificate.generate("AA-Bridge " + android.os.Build.MODEL)
        val certificateBytes = pem("CERTIFICATE", generated.certificate.encoded)
        val privateKeyBytes = pem("PRIVATE KEY", generated.keyPair.private.encoded)
        writeAtomically(certificateFile, certificateBytes)
        writeAtomically(keyFile, privateKeyBytes)
        return readIdentity(certificateBytes, privateKeyBytes)
    }

    private fun loadGoogleIdentity(): PhoneIdentity? = runCatching {
        val certificateFile = File(googleDirectory, CERTIFICATE_FILE)
        val keyFile = File(googleDirectory, PRIVATE_KEY_FILE)
        require(certificateFile.isFile && keyFile.isFile) { "Google-issued AARE identity is not installed" }
        readIdentity(certificateFile.readBytes(), keyFile.readBytes(), requireGoogleIssuer = true)
    }.getOrNull()

    private fun readIdentity(
        certificatePem: ByteArray,
        privateKeyPem: ByteArray,
        requireGoogleIssuer: Boolean = false,
    ): PhoneIdentity {
        val chain = CertificateFactory.getInstance("X.509")
            .generateCertificates(certificatePem.inputStream())
            .map { it as X509Certificate }
        val certificate = chain.firstOrNull() ?: error("AARE identity has no certificate")
        val keyText = String(privateKeyPem, Charsets.US_ASCII)
        require("BEGIN RSA PRIVATE KEY" !in keyText && "BEGIN EC PRIVATE KEY" !in keyText) {
            "AARE private key must use PKCS#8 encoding"
        }
        val encodedKey = Base64.decode(stripPem(keyText), Base64.DEFAULT)
        val privateKey = KeyFactory.getInstance(certificate.publicKey.algorithm)
            .generatePrivate(PKCS8EncodedKeySpec(encodedKey))
        verifyKeyPair(certificate, privateKey)
        certificate.checkValidity()
        if (requireGoogleIssuer) verifyGoogleCertificateChain(chain)
        return PhoneIdentity(certificate, privateKey, chain.drop(1))
    }

    private fun verifyKeyPair(certificate: X509Certificate, privateKey: PrivateKey) {
        val signatureAlgorithm = when (privateKey.algorithm.uppercase()) {
            "RSA" -> "SHA256withRSA"
            "EC" -> "SHA256withECDSA"
            else -> error("Unsupported AARE identity key algorithm: " + privateKey.algorithm)
        }
        val challenge = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val signature = Signature.getInstance(signatureAlgorithm).run {
            initSign(privateKey)
            update(challenge)
            sign()
        }
        val matches = Signature.getInstance(signatureAlgorithm).run {
            initVerify(certificate.publicKey)
            update(challenge)
            verify(signature)
        }
        require(matches) { "AARE certificate and private key do not match" }
    }

    private fun replaceGoogleIdentity(certificatePem: String, privateKeyPem: String) {
        val parent = googleDirectory.parentFile ?: error("AARE identity directory has no parent")
        check(parent.mkdirs() || parent.isDirectory) { "Unable to create AARE identity directory" }
        val staging = File(parent, "google-identity.tmp")
        val backup = File(parent, "google-identity.bak")
        staging.deleteRecursively()
        backup.deleteRecursively()
        check(staging.mkdirs() || staging.isDirectory) { "Unable to stage Google-issued AARE identity" }
        File(staging, CERTIFICATE_FILE).writeText(certificatePem, Charsets.US_ASCII)
        File(staging, PRIVATE_KEY_FILE).writeText(privateKeyPem, Charsets.US_ASCII)
        readIdentity(
            File(staging, CERTIFICATE_FILE).readBytes(),
            File(staging, PRIVATE_KEY_FILE).readBytes(),
            requireGoogleIssuer = true,
        )

        if (googleDirectory.exists() && !googleDirectory.renameTo(backup)) {
            staging.deleteRecursively()
            error("Unable to preserve the previous Google-issued AARE identity")
        }
        if (!staging.renameTo(googleDirectory)) {
            if (backup.exists()) backup.renameTo(googleDirectory)
            staging.deleteRecursively()
            error("Unable to activate the verified Google-issued AARE identity")
        }
        backup.deleteRecursively()
    }

    private fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = DOWNLOAD_TIMEOUT_MS
        connection.readTimeout = DOWNLOAD_TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "AA-Bridge")
        return try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("certificate source returned HTTP $status")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun writeAtomically(destination: File, bytes: ByteArray) {
        val temporary = File(directory, destination.name + ".tmp")
        temporary.outputStream().use { stream ->
            stream.write(bytes)
            stream.fd.sync()
        }
        if (destination.exists() && !destination.delete()) {
            temporary.delete()
            error("Unable to replace AARE identity file")
        }
        if (!temporary.renameTo(destination)) {
            temporary.delete()
            error("Unable to commit AARE identity file")
        }
    }

    private fun pem(type: String, der: ByteArray): ByteArray {
        val encoded = Base64.encodeToString(der, Base64.NO_WRAP)
        return buildString {
            append("-----BEGIN ").append(type).append("-----\n")
            encoded.chunked(64).forEach { append(it).append('\n') }
            append("-----END ").append(type).append("-----\n")
        }.toByteArray(Charsets.US_ASCII)
    }

    private fun stripPem(text: String): String = text.lineSequence()
        .filterNot { it.startsWith("-----") }
        .joinToString("")

    private fun sha256(der: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

    companion object {
        private const val TAG = "AarePhoneIdentity"
        private const val CERTIFICATE_FILE = "phone-cert.pem"
        private const val PRIVATE_KEY_FILE = "phone-key.pem"
        private const val DOWNLOAD_TIMEOUT_MS = 10_000
        private const val REFRESH_BEFORE_EXPIRY_MS = 14L * 24 * 60 * 60 * 1000
        private const val GOOGLE_CA_SHA256 = "49e52efc13ad2ed09f204c3b10698bd84bb7105f510558aa14b8119a5c4ad17f"
        private const val CERTIFICATE_BASE = "https://raw.githubusercontent.com/iscle/android-auto-certificates/main/android-auto/latest"

        /** Verifies the issuer chain against the pinned Google Automotive Link CA. */
        internal fun verifyGoogleCertificateChain(chain: List<X509Certificate>) {
            val leaf = chain.firstOrNull() ?: error("Google-issued identity has no leaf certificate")
            val googleCa = chain.firstOrNull { certificate ->
                MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
                    .joinToString("") { "%02x".format(it) } == GOOGLE_CA_SHA256
            } ?: error("phone certificate is not chained to the pinned Google Automotive Link CA")
            require(leaf.issuerX500Principal == googleCa.subjectX500Principal) {
                "phone certificate issuer does not match the pinned Google Automotive Link CA"
            }
            googleCa.checkValidity(Date())
            leaf.verify(googleCa.publicKey)
        }
    }
}
