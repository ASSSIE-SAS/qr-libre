package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus

/** The only currency the app speaks and counts: amounts are read as pesos. */
internal const val EMAIL_CURRENCY = "COP"

/**
 * What the email watch does with one new observation. Only a verified
 * observation in [EMAIL_CURRENCY] is announced and counted as money; anything
 * else is kept as an unverified row so the owner can check it by hand, and
 * never spoken.
 */
internal data class EmailObservationHandling(
    val announce: Boolean,
    val recordAsVerified: Boolean,
)

internal fun emailObservationHandling(observation: EmailObservation): EmailObservationHandling {
    val trusted = observation.status == ObservationStatus.VERIFIED &&
        observation.currency.trim() == EMAIL_CURRENCY
    return EmailObservationHandling(announce = trusted, recordAsVerified = trusted)
}
