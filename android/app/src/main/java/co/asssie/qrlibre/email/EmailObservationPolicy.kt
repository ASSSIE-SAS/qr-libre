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

/**
 * Age from which a verified payment is no longer announced as new. The server
 * accepts an email up to 10 minutes after the payment; the rest covers a slow
 * poll and a phone clock that is slightly off.
 */
internal const val LATE_AFTER_MS = 15 * 60_000L

/**
 * Whether a verified payment reached this phone too late to sound like one that
 * just arrived, for example after hours without internet. Without a readable
 * time it counts as new: a payment is never silenced by a missing field.
 */
internal fun isLateObservation(occurredAt: String?, nowMillis: Long): Boolean =
    nowMillis - observationEpochMillis(occurredAt, nowMillis) > LATE_AFTER_MS
