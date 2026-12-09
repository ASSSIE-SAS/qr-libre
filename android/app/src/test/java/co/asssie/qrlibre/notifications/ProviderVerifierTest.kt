package co.asssie.qrlibre.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderVerifierTest {

    @Test
    fun theExpectedNequiDigestMatches() {
        assertTrue(ProviderVerifier.matchesExpectedSigner(ProviderVerifier.NEQUI_SIGNING_SHA256))
    }

    @Test
    fun anyOtherDigestIsRejected() {
        assertFalse(
            ProviderVerifier.matchesExpectedSigner(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ),
        )
    }

    @Test
    fun sha256IsLowercaseHex() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ProviderVerifier.sha256Hex("abc".toByteArray(Charsets.UTF_8)),
        )
    }

    @Test
    fun daviplataAcceptsBothRotatedKeys() {
        assertEquals(
            setOf(
                ProviderVerifier.DAVIPLATA_UPLOAD_SHA256,
                ProviderVerifier.DAVIPLATA_PLAY_SHA256,
            ),
            ProviderVerifier.allowedDigestsFor("com.davivienda.daviplataapp"),
        )
    }

    @Test
    fun anUnlistedPackageHasNoAllowedDigest() {
        assertEquals(null, ProviderVerifier.allowedDigestsFor("com.example.otro"))
    }
}
