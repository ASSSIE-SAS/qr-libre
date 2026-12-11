package co.asssie.qrlibre.ui

import co.asssie.qrlibre.domain.isBreBPayload
/**
 * Why a share did or did not become the stored Bre-B code.
 *
 * The three cases need different words on screen: an image whose QR could not
 * be read is not the same as a valid QR that turned out not to be Bre-B, and
 * neither is the same as a text-only share that failed validation.
 */
internal enum class BreBShareOutcome {
    IMPORTED,
    NOT_BREB,
    IMAGE_UNREADABLE,
}

/**
 * Classifies a share before anything is stored.
 *
 * [decoded] is the payload decoded from a shared image, or the shared text
 * when there was no image. A null [decoded] only means "unreadable image"
 * when [hadImage] is true; a text-only share that yields nothing is simply
 * not Bre-B. The caption of an image share is never used as a fallback.
 */
internal fun breBShareOutcome(decoded: String?, hadImage: Boolean): BreBShareOutcome = when {
    decoded == null && hadImage -> BreBShareOutcome.IMAGE_UNREADABLE
    decoded != null && isBreBPayload(decoded) -> BreBShareOutcome.IMPORTED
    else -> BreBShareOutcome.NOT_BREB
}

/**
 * An Android share that targeted the QR tab.
 *
 * [id] changes on every share, even when the outcome repeats, so a second
 * invalid share still re-opens the QR tab and re-shows the message. The
 * payload itself is never carried here; the screen re-reads it from the store.
 */
internal data class BreBShare(
    val id: Long,
    val outcome: BreBShareOutcome,
    val payload: String? = null,
)
