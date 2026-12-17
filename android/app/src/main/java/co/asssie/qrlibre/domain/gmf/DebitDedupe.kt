package co.asssie.qrlibre.domain.gmf

import kotlin.math.abs

/** Window around an existing debit in which another notice is considered a duplicate. */
internal const val DEBIT_DEDUPE_WINDOW_MS = 120_000L

/**
 * True when [candidate] repeats an existing debit for the same entity and
 * amount within [windowMs]. The source is ignored: a notification and an
 * email notice of the same payment must collapse into one movement.
 */
internal fun isDuplicateDebit(
    existing: List<RadarDebit>,
    candidate: RadarDebit,
    windowMs: Long = DEBIT_DEDUPE_WINDOW_MS,
): Boolean = existing.any { debit ->
    debit.entityKey == candidate.entityKey &&
        debit.amountMinor == candidate.amountMinor &&
        abs(debit.occurredAtMs - candidate.occurredAtMs) <= windowMs
}
