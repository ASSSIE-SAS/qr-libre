package co.asssie.qrlibre.receipt

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.DAVIPLATA_PACKAGE
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ReceiptLocalMatchTest {

    private val occurredAtMs = 1_700_000_000_000L

    private fun capture(
        source: CaptureSource = CaptureSource.NOTIFICATION,
        epochMs: Long = occurredAtMs,
        packageName: String = NEQUI_PACKAGE,
        title: String = "Bre-B",
        body: String = "Te enviaron \$1.500.",
        verified: Boolean = true,
    ) = Capture(
        id = 1L,
        packageName = packageName,
        app = "Nequi",
        title = title,
        body = body,
        epochMs = epochMs,
        source = source,
        verified = verified,
    )

    private fun observation(
        seq: Long = 1L,
        provider: String = "Nequi",
        amountMinor: Long = 150_000L,
        occurredAt: String? = Instant.ofEpochMilli(occurredAtMs).toString(),
        direction: String = "credit",
    ) = EmailObservation(
        seq = seq,
        provider = provider,
        amountMinor = amountMinor,
        currency = "COP",
        occurredAt = occurredAt,
        status = ObservationStatus.VERIFIED,
        direction = direction,
    )

    @Test
    fun matchesANequiNotificationCreditWithinTheWindow() {
        val match = findLocalReceiptDuplicate(
            amountMinor = 150_000L,
            occurredAtMs = occurredAtMs,
            captures = listOf(capture(epochMs = occurredAtMs + 30_000L)),
            observations = emptyList(),
        )

        assertEquals(ReceiptLocalMatch(ReceiptChannel.NOTIFICATION), match)
    }

    @Test
    fun matchesAnEmailRowFromTheLocalCaptures() {
        val match = findLocalReceiptDuplicate(
            amountMinor = 150_000L,
            occurredAtMs = occurredAtMs,
            captures = listOf(
                capture(
                    source = CaptureSource.EMAIL,
                    epochMs = occurredAtMs - 15_000L,
                ),
            ),
            observations = emptyList(),
        )

        assertEquals(ReceiptLocalMatch(ReceiptChannel.EMAIL), match)
    }

    @Test
    fun matchesAPreviousReceiptCapture() {
        val match = findLocalReceiptDuplicate(
            amountMinor = 150_000L,
            occurredAtMs = occurredAtMs,
            captures = listOf(capture(source = CaptureSource.RECEIPT)),
            observations = emptyList(),
        )

        assertEquals(ReceiptLocalMatch(ReceiptChannel.RECEIPT), match)
    }

    @Test
    fun matchesAnObservationInTheEmailCache() {
        val match = findLocalReceiptDuplicate(
            amountMinor = 150_000L,
            occurredAtMs = occurredAtMs,
            captures = emptyList(),
            observations = listOf(observation(occurredAt = Instant.ofEpochMilli(occurredAtMs + 10_000L).toString())),
        )

        assertEquals(ReceiptLocalMatch(ReceiptChannel.EMAIL), match)
    }

    @Test
    fun acceptsTheExactBoundaryOnBothSides() {
        assertEquals(
            ReceiptLocalMatch(ReceiptChannel.NOTIFICATION),
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(capture(epochMs = occurredAtMs + RECEIPT_MATCH_WINDOW_MS)),
                observations = emptyList(),
            ),
        )
        assertEquals(
            ReceiptLocalMatch(ReceiptChannel.NOTIFICATION),
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(capture(epochMs = occurredAtMs - RECEIPT_MATCH_WINDOW_MS)),
                observations = emptyList(),
            ),
        )
        assertEquals(
            ReceiptLocalMatch(ReceiptChannel.EMAIL),
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(
                    observation(
                        occurredAt = Instant.ofEpochMilli(occurredAtMs + RECEIPT_MATCH_WINDOW_MS).toString(),
                    ),
                ),
            ),
        )
    }

    @Test
    fun rejectsTheSameAmountOutsideTheWindow() {
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(capture(epochMs = occurredAtMs + RECEIPT_MATCH_WINDOW_MS + 1L)),
                observations = emptyList(),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(capture(epochMs = occurredAtMs - RECEIPT_MATCH_WINDOW_MS - 1L)),
                observations = emptyList(),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(
                    observation(
                        occurredAt = Instant.ofEpochMilli(occurredAtMs + RECEIPT_MATCH_WINDOW_MS + 1L).toString(),
                    ),
                ),
            ),
        )
    }

    @Test
    fun rejectsADifferentProviderOrAmount() {
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(
                    capture(
                        packageName = DAVIPLATA_PACKAGE,
                        title = "Daviplata",
                        body = "Recibiste \$1.500 desde una cuenta Davivienda.",
                    ),
                ),
                observations = emptyList(),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(capture(body = "Te enviaron \$2.500.")),
                observations = emptyList(),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(observation(provider = "Bancolombia")),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(observation(amountMinor = 250_000L)),
            ),
        )
    }

    @Test
    fun rejectsADebitOrMissingObservationTime() {
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = listOf(
                    capture(
                        title = "Envío de plata exitoso",
                        body = "Envío de plata exitoso por \$1.500.",
                    ),
                ),
                observations = emptyList(),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(observation(direction = "debit")),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(observation(occurredAt = null)),
            ),
        )
        assertNull(
            findLocalReceiptDuplicate(
                amountMinor = 150_000L,
                occurredAtMs = occurredAtMs,
                captures = emptyList(),
                observations = listOf(observation(occurredAt = "not a date")),
            ),
        )
    }

    @Test
    fun mapsTheDuplicateSourceWireValues() {
        assertEquals(ReceiptChannel.EMAIL, receiptChannelFromSource("email"))
        assertEquals(ReceiptChannel.RECEIPT, receiptChannelFromSource("receipt_validation"))
        assertEquals(ReceiptChannel.NOTIFICATION, receiptChannelFromSource("android_notification"))
        assertNull(receiptChannelFromSource(null))
        assertNull(receiptChannelFromSource(""))
        assertNull(receiptChannelFromSource("other"))
    }

    @Test
    fun parsesTheReceiptTimeWithAFallback() {
        assertEquals(
            occurredAtMs,
            receiptHistoryEpochMs("2023-11-14T22:13:20Z", fallbackMs = 42L),
        )
        assertEquals(42L, receiptHistoryEpochMs(null, fallbackMs = 42L))
        assertEquals(42L, receiptHistoryEpochMs("", fallbackMs = 42L))
        assertEquals(42L, receiptHistoryEpochMs("not a date", fallbackMs = 42L))
    }
}
