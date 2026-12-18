package co.asssie.qrlibre.email

import android.content.Context
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.domain.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.domain.NEQUI_PACKAGE
import co.asssie.qrlibre.ui.formatCop

/**
 * The capture row an email observation mirrors into the local history, or null
 * for an outgoing debit, which never belongs in the received-credit history.
 *
 * The history only carries incoming credits, so the row keeps the sentence the
 * phone speaks. Nequi keeps the exact push shape it has always had, which also
 * lets the notification path drop a duplicate of the same payment. Every other
 * bank uses the synthetic [EMAIL_MIRROR_PACKAGE] and carries its name in the
 * title, so the history can still classify the row as a credit without
 * pretending to be that bank's app.
 */
internal data class EmailHistoryRow(
    val packageName: String,
    val app: String,
    val title: String,
    val body: String,
)

/** Banks whose email notices the backend reads, spelled as the app shows them. */
internal val KNOWN_EMAIL_BANKS = listOf("Nequi", "Bancolombia")

private const val BANK_LABEL_MAX = 32

/**
 * The bank name the app shows for an email observation. A known bank is shown
 * with its own spelling; any other name the server sends is reduced to
 * letters, digits, spaces, dots and dashes, cut to [BANK_LABEL_MAX], so a
 * server-side value can never carry markup or a long message into the screen.
 */
internal fun emailBankLabel(provider: String): String {
    val raw = provider.trim()
    KNOWN_EMAIL_BANKS.firstOrNull { it.equals(raw, ignoreCase = true) }?.let { return it }
    val cleaned = raw
        .filter { it.isLetterOrDigit() || it == ' ' || it == '.' || it == '-' }
        .replace(Regex(" {2,}"), " ")
        .trim()
        .take(BANK_LABEL_MAX)
        .trim()
    return cleaned.ifBlank { "Banco" }
}

internal fun emailHistoryRow(observation: EmailObservation): EmailHistoryRow? {
    if (!isCreditObservation(observation)) return null
    val provider = emailBankLabel(observation.provider)
    val pesos = formatCop(observation.amountMinor).removePrefix("$ ").trim()
    val body = "Te enviaron \$$pesos."
    return if (provider.equals("Nequi", ignoreCase = true)) {
        EmailHistoryRow(
            packageName = NEQUI_PACKAGE,
            app = "Nequi",
            title = "Bre-B",
            body = body,
        )
    } else {
        EmailHistoryRow(
            packageName = EMAIL_MIRROR_PACKAGE,
            app = provider,
            title = provider,
            body = body,
        )
    }
}

/**
 * The instant an observation happened, in millis.
 *
 * The service sends the bank's own timestamp when the email carried one, and
 * the server text form (`2026-12-10 14:42:54.878138+00`) otherwise. Both shapes
 * are read here; [fallbackNow] is used only when the value is missing or
 * unreadable, and that fallback is why the caller must dedupe by the resulting
 * time instead of trusting the string.
 */
internal fun observationEpochMillis(occurredAt: String?, fallbackNow: Long): Long {
    val raw = occurredAt?.trim().orEmpty()
    if (raw.isEmpty()) return fallbackNow
    val normalized = raw
        .replace(' ', 'T')
        .replace(Regex("""([+-]\d{2})$"""), "$1:00")
    return runCatching { java.time.OffsetDateTime.parse(normalized).toInstant().toEpochMilli() }
        .getOrElse {
            runCatching { java.time.Instant.parse(raw).toEpochMilli() }
                .getOrDefault(fallbackNow)
        }
}

/** A credit observation paired with the history row it mirrors into. */
internal data class EmailHistoryEntry(
    val observation: EmailObservation,
    val row: EmailHistoryRow,
)

/**
 * The observations the local credit history should mirror, paired with their
 * rows. Debits are outgoing transfers and never become received credits.
 */
internal fun emailHistoryEntries(observations: List<EmailObservation>): List<EmailHistoryEntry> =
    observations.mapNotNull { observation ->
        emailHistoryRow(observation)?.let { EmailHistoryEntry(observation, it) }
    }

/**
 * Mirrors new [observations] into the local history table idempotently so
 * both the background watch and manual sync reflect credits in Home/History
 * without creating duplicates. Debit observations are skipped. The row keeps
 * the server's verification status.
 */
internal fun mirrorEmailObservationsToHistory(
    context: Context,
    observations: List<EmailObservation>,
): Boolean {
    val entries = emailHistoryEntries(observations)
    if (entries.isEmpty()) return false
    val db = CapturesDb.get(context)
    val now = System.currentTimeMillis()
    var changed = false
    entries.forEach { (observation, row) ->
        if (db.hasObservation(observation.seq)) return@forEach
        val epochMs = observationEpochMillis(observation.occurredAt, now)
        if (db.adoptExactObservation(row.packageName, row.title, row.body, epochMs, observation.seq)) {
            return@forEach
        }
        db.insertCapture(
            packageName = row.packageName,
            app = row.app,
            title = row.title,
            body = row.body,
            epochMs = epochMs,
            source = CaptureSource.EMAIL,
            // Only a verified observation counts as money; the rest is
            // labelled for manual checking.
            verified = emailObservationHandling(observation).recordAsVerified,
            observationSeq = observation.seq,
        )
        changed = true
    }
    if (changed) CaptureEvents.notifyChanged()
    return changed
}
