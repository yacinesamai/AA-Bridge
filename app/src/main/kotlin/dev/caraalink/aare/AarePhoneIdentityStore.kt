package dev.caraalink.aare

import android.content.Context
import android.util.Base64
import net.prototux.aare.aap.PhoneIdentity
import net.prototux.aare.aap.cert.SelfSignedCertificate
import java.io.File
import java.security.PrivateKey
import java.security.Signature
import java.security.KeyFactory
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec

/**
 * Persistent phone-side TLS identity for the embedded AARE server.
 * The key and certificate stay in app-private internal storage.
 */
class AarePhoneIdentityStore(context: Context) {
    private val directory = File(context.applicationContext.filesDir, "aare/identity")

    @Synchronized
    fun loadOrCreate(): PhoneIdentity {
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

    private fun readIdentity(certificatePem: ByteArray, privateKeyPem: ByteArray): PhoneIdentity {
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(certificatePem.inputStream()) as X509Certificate
        val keyText = String(privateKeyPem, Charsets.US_ASCII)
        require("BEGIN RSA PRIVATE KEY" !in keyText && "BEGIN EC PRIVATE KEY" !in keyText) {
            "AARE private key must use PKCS#8 encoding"
        }
        val encodedKey = Base64.decode(stripPem(keyText), Base64.DEFAULT)
        val privateKey = KeyFactory.getInstance(certificate.publicKey.algorithm)
            .generatePrivate(PKCS8EncodedKeySpec(encodedKey))
        verifyKeyPair(certificate, privateKey)
        certificate.checkValidity()
        return PhoneIdentity(certificate, privateKey)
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

    companion object {
        private const val CERTIFICATE_FILE = "phone-cert.pem"
        private const val PRIVATE_KEY_FILE = "phone-key.pem"
    }
}
