package dev.caraalink.aare

import net.prototux.aare.aap.cert.SelfSignedCertificate
import org.junit.Assert.assertThrows
import org.junit.Test

class AarePhoneIdentityStoreTest {
    @Test
    fun rejectsSelfSignedCertificateAsGoogleIssuedIdentity() {
        val selfSigned = SelfSignedCertificate.generate("AA-Bridge test").certificate

        assertThrows(IllegalStateException::class.java) {
            AarePhoneIdentityStore.verifyGoogleCertificateChain(listOf(selfSigned))
        }
    }
}
