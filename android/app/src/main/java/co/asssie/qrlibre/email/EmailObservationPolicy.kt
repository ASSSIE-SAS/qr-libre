package co.asssie.qrlibre.email

import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus
/**
 * What the email watch does with one new observation. Only a verified
 * observation is announced and counted as money; an unverified one is kept as
 * an unverified row so the owner can check it by hand, and never spoken.
 */
internal data class EmailObservationHandling(
    val announce: Boolean,
    val recordAsVerified: Boolean,
)

internal fun emailObservationHandling(observation: EmailObservation): EmailObservationHandling {
    val verified = observation.status == ObservationStatus.VERIFIED
    return EmailObservationHandling(announce = verified, recordAsVerified = verified)
}
