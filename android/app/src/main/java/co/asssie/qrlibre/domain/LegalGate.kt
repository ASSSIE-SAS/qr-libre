package co.asssie.qrlibre.domain
/** Pure decision point: which data features need an accepted legal version. */
internal object LegalGate {
    const val LEGAL_VERSION = 2

    fun canUseDataFeatures(acceptedVersion: Int): Boolean = acceptedVersion >= LEGAL_VERSION

    fun needsAcceptance(acceptedVersion: Int): Boolean = !canUseDataFeatures(acceptedVersion)
}
