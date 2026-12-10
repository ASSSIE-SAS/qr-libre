package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.EMAIL_MIRROR_PACKAGE
import co.asssie.qrlibre.data.EmailObservation
import co.asssie.qrlibre.data.NEQUI_PACKAGE
import co.asssie.qrlibre.ui.formatCop

/**
 * The capture row an email observation mirrors into the local history.
 *
 * The backend already read the bank's own wording and only sends credits, so
 * the row keeps the same sentence the phone speaks. Nequi keeps the exact
 * push shape it has always had, which also lets the notification path drop a
 * duplicate of the same payment. Every other bank uses the synthetic
 * [EMAIL_MIRROR_PACKAGE] and carries its name in the title, so the history can
 * still classify the row as a credit without pretending to be that bank's app.
 */
internal data class EmailHistoryRow(
    val packageName: String,
    val app: String,
    val title: String,
    val body: String,
)

internal fun emailHistoryRow(observation: EmailObservation): EmailHistoryRow {
    val provider = observation.provider.trim().ifBlank { "Banco" }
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
