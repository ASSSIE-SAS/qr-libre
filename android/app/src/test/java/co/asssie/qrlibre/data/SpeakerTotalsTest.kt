package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.preferences.SpeakerTotalEntry
import co.asssie.qrlibre.data.preferences.decodeSpeakerTotals
import co.asssie.qrlibre.data.preferences.encodeSpeakerTotals
import co.asssie.qrlibre.data.preferences.mergeSpeakerTotals
import co.asssie.qrlibre.data.preferences.speakerWindowTotals
import co.asssie.qrlibre.domain.localDayRange
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerTotalsTest {

    private val bogota = ZoneId.of("America/Bogota")

    private fun at(local: String): Long =
        LocalDateTime.parse(local).atZone(bogota).toInstant().toEpochMilli()

    @Test
    fun entriesSurviveTheCodecRoundTrip() {
        val entries = listOf(
            SpeakerTotalEntry(epochMs = 1_000L, amountMinor = 20_000L),
            SpeakerTotalEntry(epochMs = 2_000L, amountMinor = 5_500L),
        )

        assertEquals(entries, decodeSpeakerTotals(encodeSpeakerTotals(entries)))
    }

    @Test
    fun anEmptyOrMalformedStoreReadsAsNoEntries() {
        assertTrue(decodeSpeakerTotals(null).isEmpty())
        assertTrue(decodeSpeakerTotals("").isEmpty())
        assertTrue(decodeSpeakerTotals("nope;123:x;5:-2;9:0").isEmpty())
        assertEquals(
            listOf(SpeakerTotalEntry(10L, 300L)),
            decodeSpeakerTotals("10:300;bad;20:-1"),
        )
    }

    @Test
    fun onlyCreditsInsideTheBusinessDayCount() {
        val range = localDayRange(at("2026-12-15T21:00:00"), bogota, startHour = 20)
        val entries = listOf(
            SpeakerTotalEntry(at("2026-12-15T19:59:59"), 100_000L),
            SpeakerTotalEntry(at("2026-12-15T20:00:00"), 30_000L),
            SpeakerTotalEntry(at("2026-12-16T01:00:00"), 20_000L),
            SpeakerTotalEntry(at("2026-12-16T20:00:00"), 70_000L),
            SpeakerTotalEntry(at("2026-12-15T22:00:00"), 0L),
        )

        val totals = speakerWindowTotals(entries, range)

        assertEquals(50_000L, totals.totalMinor)
        assertEquals(2L, totals.count)
    }

    @Test
    fun theTotalSaturatesInsteadOfWrapping() {
        val range = localDayRange(at("2026-12-15T12:00:00"), bogota)
        val entries = listOf(
            SpeakerTotalEntry(at("2026-12-15T11:00:00"), Long.MAX_VALUE - 2),
            SpeakerTotalEntry(at("2026-12-15T12:00:00"), 100L),
        )

        val totals = speakerWindowTotals(entries, range)

        assertEquals(Long.MAX_VALUE, totals.totalMinor)
        assertEquals(2L, totals.count)
    }

    @Test
    fun mergingTheSameLegacyEntryTwiceDoesNotDuplicateIt() {
        val base = listOf(SpeakerTotalEntry(epochMs = 1_000L, amountMinor = 20_000L))

        val merged = mergeSpeakerTotals(base, epochMs = 1_000L, amountMinor = 20_000L)
        assertEquals(base, merged)

        val added = mergeSpeakerTotals(base, epochMs = 2_000L, amountMinor = 20_000L)
        assertEquals(2, added.size)
    }
}
