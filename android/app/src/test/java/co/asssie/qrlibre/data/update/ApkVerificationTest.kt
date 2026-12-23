package co.asssie.qrlibre.data.update

import org.junit.Assert.assertEquals
import org.junit.Test

class ApkVerificationTest {
    private val installed = AppFingerprint("co.asssie.qrlibre", 26, setOf("aa"))

    @Test
    fun verificationRejectsWrongPackageDowngradeAndSignature() {
        assertEquals(
            ApkVerification.Ok,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 27, setOf("aa")), installed),
        )
        assertEquals(
            ApkVerification.WrongPackage,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre.lite", 27, setOf("aa")), installed),
        )
        assertEquals(
            ApkVerification.NotNewer,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 26, setOf("aa")), installed),
        )
        assertEquals(
            ApkVerification.WrongSigner,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 27, setOf("bb")), installed),
        )
        assertEquals(ApkVerification.Unreadable, verifyUpdateArchive(null, installed))
    }

    @Test
    fun verificationAcceptsNewerVersionWithSameSignerSet() {
        val rotated = AppFingerprint("co.asssie.qrlibre", 26, setOf("aa", "cc"))
        val update = AppFingerprint("co.asssie.qrlibre", 27, setOf("cc", "aa"))
        assertEquals(ApkVerification.Ok, verifyUpdateArchive(update, rotated))
    }

    @Test
    fun verificationRejectsEmptyOrPartialSignerSet() {
        assertEquals(
            ApkVerification.WrongSigner,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 27, emptySet()), installed),
        )
        assertEquals(
            ApkVerification.WrongSigner,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 27, setOf("aa", "bb")), installed),
        )
        assertEquals(
            ApkVerification.WrongSigner,
            verifyUpdateArchive(
                AppFingerprint("co.asssie.qrlibre", 27, setOf("aa")),
                AppFingerprint("co.asssie.qrlibre", 26, emptySet()),
            ),
        )
    }

    @Test
    fun verificationRejectsOlderVersion() {
        assertEquals(
            ApkVerification.NotNewer,
            verifyUpdateArchive(AppFingerprint("co.asssie.qrlibre", 25, setOf("aa")), installed),
        )
    }
}
