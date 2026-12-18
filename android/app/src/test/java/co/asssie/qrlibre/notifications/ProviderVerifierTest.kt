package co.asssie.qrlibre.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProviderVerifierTest {

    @Before
    fun resetCache() = ProviderVerifier.clearCache()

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

    @Test
    fun theCertificateIsReadOncePerInstalledVersion() {
        var reads = 0
        val digests = {
            reads++
            listOf(ProviderVerifier.NEQUI_SIGNING_SHA256)
        }

        assertTrue(ProviderVerifier.verifyCached(NEQUI, lastUpdateTime = 100L, digests = digests))
        assertTrue(ProviderVerifier.verifyCached(NEQUI, lastUpdateTime = 100L, digests = digests))
        assertEquals("the same install must reuse the cached verdict", 1, reads)
    }

    @Test
    fun anUpdatedInstallIsVerifiedAgain() {
        var digest = ProviderVerifier.NEQUI_SIGNING_SHA256
        val digests = { listOf(digest) }

        assertTrue(ProviderVerifier.verifyCached(NEQUI, lastUpdateTime = 100L, digests = digests))
        digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

        assertFalse(
            "a new lastUpdateTime must invalidate the cached acceptance",
            ProviderVerifier.verifyCached(NEQUI, lastUpdateTime = 200L, digests = digests),
        )
    }

    @Test
    fun eachPackageKeepsItsOwnCachedVerdict() {
        var reads = 0
        val trusted = {
            reads++
            listOf(ProviderVerifier.NEQUI_SIGNING_SHA256)
        }
        val untrusted = {
            reads++
            listOf("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        }

        assertTrue(ProviderVerifier.verifyCached(NEQUI, 10L, trusted))
        assertFalse(ProviderVerifier.verifyCached(DAVIPLATA, 10L, untrusted))
        assertTrue(ProviderVerifier.verifyCached(NEQUI, 10L, trusted))
        assertFalse(ProviderVerifier.verifyCached(DAVIPLATA, 10L, untrusted))
        assertEquals(2, reads)
    }

    @Test
    fun anUnlistedPackageNeverReadsTheCertificate() {
        var reads = 0
        val digests = {
            reads++
            emptyList<String>()
        }

        assertFalse(ProviderVerifier.verifyCached("com.example.otro", 1L, digests))
        assertEquals(0, reads)
    }

    @Test
    fun aFailedReadIsNotRememberedAsAFakeApp() {
        assertFalse(ProviderVerifier.verifyCached(NEQUI, 10L) { emptyList() })
        assertFalse(ProviderVerifier.verifyCached(NEQUI, 10L) { throw IllegalStateException("busy") })

        assertTrue(
            "the real app must be accepted as soon as its certificate can be read",
            ProviderVerifier.verifyCached(NEQUI, 10L) { listOf(ProviderVerifier.NEQUI_SIGNING_SHA256) },
        )
    }

    private companion object {
        const val NEQUI = "com.nequi.MobileApp"
        const val DAVIPLATA = "com.davivienda.daviplataapp"
    }
}
