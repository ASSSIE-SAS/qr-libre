package co.asssie.qrlibre.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.blocksDuplicateNotification
import co.asssie.qrlibre.domain.isDuplicateCapture

class CaptureDedupeTest {

    private val packageName = "com.bancolombia.app"
    private val title = "Recibiste"
    private val body = "Recibiste $ 35.000 de Ana"
    private val epochMs = 1_700_000_000_000L

    private fun isDuplicate(
        existingEpochMs: Long = epochMs,
        newEpochMs: Long = epochMs,
        newPackage: String = packageName,
        newTitle: String = title,
        newBody: String = body,
        windowMs: Long = 3_000,
    ): Boolean = isDuplicateCapture(
        existingPackage = packageName,
        existingTitle = title,
        existingBody = body,
        existingEpochMs = existingEpochMs,
        packageName = newPackage,
        title = newTitle,
        body = newBody,
        epochMs = newEpochMs,
        windowMs = windowMs,
    )

    @Test
    fun identicalWithinWindowIsDuplicate() {
        assertTrue(isDuplicate(newEpochMs = epochMs + 2_500))
    }

    @Test
    fun identicalAtSameMillisecondIsDuplicate() {
        assertTrue(isDuplicate())
    }

    @Test
    fun identicalOutsideWindowIsNotDuplicate() {
        assertFalse(isDuplicate(newEpochMs = epochMs + 3_001))
    }

    @Test
    fun boundaryExactlyAtWindowIsDuplicate() {
        assertTrue(isDuplicate(newEpochMs = epochMs + 3_000))
    }

    @Test
    fun earlierPostTimeWithinWindowIsDuplicate() {
        // The absolute value makes the order of the two timestamps irrelevant.
        assertTrue(isDuplicate(newEpochMs = epochMs - 2_000))
    }

    @Test
    fun samePackageDifferentBodyIsNotDuplicate() {
        assertFalse(isDuplicate(newBody = "Recibiste $ 50.000 de Ana"))
    }

    @Test
    fun samePackageDifferentTitleIsNotDuplicate() {
        assertFalse(isDuplicate(newTitle = "Pago recibido"))
    }

    @Test
    fun differentPackageSameTextIsNotDuplicate() {
        assertFalse(isDuplicate(newPackage = "com.otro.app"))
    }

    @Test
    fun twoRealPaymentsSameTextDifferentTimeAreSeparate() {
        assertFalse(isDuplicate(newEpochMs = epochMs + 60_000))
    }

    @Test
    fun anUnverifiedEmailMirrorNeverHidesTheRealNotification() {
        assertFalse(blocksDuplicateNotification(CaptureSource.EMAIL, existingVerified = false))
    }

    @Test
    fun anyOtherStoredRowStillBlocksTheRepeatedCallback() {
        assertTrue(blocksDuplicateNotification(CaptureSource.EMAIL, existingVerified = true))
        assertTrue(blocksDuplicateNotification(CaptureSource.NOTIFICATION, existingVerified = true))
        assertTrue(blocksDuplicateNotification(CaptureSource.NOTIFICATION, existingVerified = false))
        assertTrue(blocksDuplicateNotification(CaptureSource.IMPORTED, existingVerified = false))
    }
}
