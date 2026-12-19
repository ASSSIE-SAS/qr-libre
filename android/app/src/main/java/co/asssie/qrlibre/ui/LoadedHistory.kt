package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.LocalDayRange

/** One completed read of the table for the screen; null fields are unknown. */
internal data class LoadedHistory(
    val recent: List<Capture>,
    val total: Long?,
    val count: Long?,
    val weekTotal: Long?,
    val weekCount: Long?,
    val dayRange: LocalDayRange,
    val weekRange: LocalDayRange,
    val speakerCredits: List<SpeakerCredit>? = null,
)
