package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.persistence.OfficialInstall
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialInstallTest {

    @Test
    fun theReleaseCertificateMatches() {
        assertTrue(OfficialInstall.matchesOfficialCertificate(OfficialInstall.SIGNING_SHA256))
        assertTrue(OfficialInstall.matchesOfficialCertificate(OfficialInstall.SIGNING_SHA256.uppercase()))
    }

    @Test
    fun anyOtherCertificateIsRejected() {
        assertFalse(OfficialInstall.matchesOfficialCertificate("00".repeat(32)))
        assertFalse(OfficialInstall.matchesOfficialCertificate(""))
    }
}
