package co.asssie.qrlibre.email

import android.content.Context
import android.database.sqlite.SQLiteException
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.persistence.EmailHistoryDemotion
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.persistence.LegacyEmailRow
import java.time.Instant
import java.time.OffsetDateTime

/** How many stored observations a correction pass looks at. */
private const val CORRECTION_LIMIT = 500

/**
 * The history rows to mark as unverified: one per credit observation whose
 * server status is anything but verified. Debit observations are ignored
 * because they never belong in the received-credit history. Earlier versions
 * mirrored every email observation as verified, whatever its status.
 *
 * Rows mirrored since the history keeps `observation_seq` are found by that
 * sequence. Older rows have no link, so they can only be found by the exact
 * shape and time they were written with, read the way either earlier parser
 * read it; when the observation had no readable time, the row was stamped
 * with the moment it was written and cannot be matched, so it is left as it
 * is.
 */
internal fun emailHistoryDemotions(observations: List<EmailObservation>): List<EmailHistoryDemotion> =
    observations
        .filter { isCreditObservation(it) && !emailObservationHandling(it).recordAsVerified }
        .mapNotNull { observation ->
            val row = emailHistoryRow(observation) ?: return@mapNotNull null
            val legacy = writtenEpochMillis(observation.occurredAt).map { epochMs ->
                LegacyEmailRow(row.packageName, row.title, row.body, epochMs)
            }
            EmailHistoryDemotion(seq = observation.seq, legacy = legacy)
        }

/**
 * The times an older version may have stored for a mirrored row: the first
 * parser read only ISO-8601, the current one also reads the database's text
 * form. Empty when neither could read [raw], because the row then carries the
 * clock time it was written at.
 */
internal fun writtenEpochMillis(raw: String?): Set<Long> {
    if (raw == null) return emptySet()
    val first = runCatching { Instant.parse(raw).toEpochMilli() }
        .recoverCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
        .getOrNull()
    val current = observationEpochMillis(raw, UNREADABLE).takeIf { it != UNREADABLE }
    return setOfNotNull(first, current)
}

private const val UNREADABLE = Long.MIN_VALUE

/**
 * Brings the history in line with the stored observations' statuses: a row
 * mirrored as verified from an observation the server never verified stops
 * counting toward the verified total. Returns how many rows changed.
 */
internal fun correctEmailHistory(context: Context): Int {
    val observations = EmailObservationsDb.get(context).recent(CORRECTION_LIMIT)
    // Best effort: a database the correction cannot read must never take the
    // sync or the email watch down with it.
    return try {
        CapturesDb.get(context).demoteEmailRows(emailHistoryDemotions(observations))
    } catch (_: SQLiteException) {
        0
    }
}
