package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * The email watch speaks and counts only what the backend marked as verified;
 * anything else is kept for manual checking.
 */
class EmailObservationPolicyTest {

    private fun observation(
        status: ObservationStatus,
        provider: String = "Nequi",
        currency: String = "COP",
        direction: String = "credit",
        source: String? = null,
    ) = EmailObservation(
        seq = 1,
        provider = provider,
        amountMinor = 777_700,
        currency = currency,
        occurredAt = null,
        status = status,
        direction = direction,
        source = source,
    )

    @Test
    fun aVerifiedObservationIsAnnouncedAndRecordedAsVerified() {
        val handling = emailObservationHandling(observation(ObservationStatus.VERIFIED))

        assertTrue(handling.announce)
        assertTrue(handling.recordAsVerified)
    }

    @Test
    fun anUnverifiedObservationIsNeitherAnnouncedNorCountedAsVerified() {
        val handling = emailObservationHandling(observation(ObservationStatus.UNVERIFIED))

        assertFalse(handling.announce)
        assertFalse(handling.recordAsVerified)
    }

    @Test
    fun theRuleIsTheSameForEveryBank() {
        listOf("Nequi", "Bancolombia", "Davivienda").forEach { bank ->
            val verified = emailObservationHandling(observation(ObservationStatus.VERIFIED, bank))
            assertTrue(verified.announce)
            assertTrue(verified.recordAsVerified)

            val unverified = emailObservationHandling(observation(ObservationStatus.UNVERIFIED, bank))
            assertFalse(unverified.announce)
            assertFalse(unverified.recordAsVerified)
        }
    }

    @Test
    fun aVerifiedObservationInAnotherCurrencyIsNeitherAnnouncedNorCounted() {
        listOf("USD", "", "pesos", "COPX").forEach { currency ->
            val handling = emailObservationHandling(
                observation(ObservationStatus.VERIFIED, currency = currency),
            )
            assertFalse("announced in '$currency'", handling.announce)
            assertFalse("counted in '$currency'", handling.recordAsVerified)
        }
    }

    @Test
    fun surroundingSpacesAroundCopAreIgnored() {
        val handling = emailObservationHandling(observation(ObservationStatus.VERIFIED, currency = " COP "))

        assertTrue(handling.announce)
        assertTrue(handling.recordAsVerified)
    }

    @Test
    fun anUnknownOrMissingStatusIsTreatedAsUnverified() {
        listOf(null, "", "VERIFIED", "pending", " verified").forEach { raw ->
            assertEquals(ObservationStatus.UNVERIFIED, ObservationStatus.parse(raw))
            assertFalse(emailObservationHandling(observation(ObservationStatus.parse(raw))).announce)
        }
        assertEquals(ObservationStatus.VERIFIED, ObservationStatus.parse("verified"))
    }

    @Test
    fun aPaymentFromHoursAgoIsLateAndARecentOneIsNot() {
        val paid = Instant.parse("2026-12-14T15:00:00Z").toEpochMilli()
        val occurredAt = "2026-12-14T10:00:00-05:00"

        assertFalse(isLateObservation(occurredAt, paid + 30_000L))
        assertFalse(isLateObservation(occurredAt, paid + LATE_AFTER_MS))
        assertTrue(isLateObservation(occurredAt, paid + LATE_AFTER_MS + 1))
        // A phone clock behind the server never makes a payment late.
        assertFalse(isLateObservation(occurredAt, paid - 3_600_000L))
    }

    @Test
    fun aPaymentWithoutAReadableTimeStillSounds() {
        listOf(null, "", "ayer").forEach { raw ->
            assertFalse(isLateObservation(raw, 1_797_000_000_000L))
        }
    }

    @Test
    fun aVerifiedDebitIsNeitherAnnouncedNorRecordedAsVerified() {
        val handling = emailObservationHandling(
            observation(ObservationStatus.VERIFIED, direction = "debit"),
        )

        assertFalse(handling.announce)
        assertFalse(handling.recordAsVerified)
    }

    @Test
    fun anUnverifiedDebitIsNeitherAnnouncedNorRecordedAsVerified() {
        val handling = emailObservationHandling(
            observation(ObservationStatus.UNVERIFIED, direction = "debit"),
        )

        assertFalse(handling.announce)
        assertFalse(handling.recordAsVerified)
    }

    @Test
    fun theEmailWatchNeverAnnouncesAReceiptValidationObservation() {
        val receipt = observation(
            ObservationStatus.VERIFIED,
            source = "receipt_validation",
        )

        assertTrue(emailObservationHandling(receipt).announce)
        assertFalse(shouldAnnounceEmailObservation(receipt))
        assertTrue(shouldAnnounceEmailObservation(observation(ObservationStatus.VERIFIED)))
        assertTrue(shouldAnnounceEmailObservation(observation(ObservationStatus.VERIFIED, source = "email")))
    }

    @Test
    fun onlyTheDebitDirectionIsNotACredit() {
        assertTrue(isCreditObservation(observation(ObservationStatus.VERIFIED)))
        assertTrue(isCreditObservation(observation(ObservationStatus.VERIFIED, direction = "credit")))
        assertTrue(isCreditObservation(observation(ObservationStatus.VERIFIED, direction = "")))
        assertFalse(isCreditObservation(observation(ObservationStatus.VERIFIED, direction = "debit")))
    }
}
