package co.asssie.qrlibre.bluetooth

/** Where the provisioning screen is in the scan/connect/bond/write sequence. */
enum class DisplayPairingStep {
    IDLE,
    SEARCHING,
    FOUND,
    NONE_FOUND,
    CONNECTING,
    WAITING_CODE,
    PAIRED,
    FAILED,
}

/** Why pairing failed, when the UI can say something more useful than "try again". */
enum class DisplayPairingError {
    PROVISIONING_TOO_LARGE,
}

/** One display the scan reported, named as advertised or by its address. */
data class FoundDisplay(
    val name: String,
    val address: String,
)

/** What [DisplayPairer] publishes: the step, the scan results and a name. */
data class DisplayPairingUiState(
    val step: DisplayPairingStep = DisplayPairingStep.IDLE,
    val found: List<FoundDisplay> = emptyList(),
    /** The selected device while connecting, or the paired device afterwards. */
    val name: String? = null,
    /** A specific failure the screen can explain, or null for the generic one. */
    val error: DisplayPairingError? = null,
)
