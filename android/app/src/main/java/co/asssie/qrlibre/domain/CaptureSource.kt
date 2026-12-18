package co.asssie.qrlibre.domain
/**
 * How a capture reached the local history. Stored in the database and in the
 * export document, so the wire values must stay stable.
 */
enum class CaptureSource(val wire: String) {
    NOTIFICATION("notification"),
    EMAIL("email"),
    IMPORTED("imported"),
    RECEIPT("receipt"),
    ;

    companion object {
        fun fromWire(value: String?): CaptureSource =
            entries.firstOrNull { it.wire == value } ?: NOTIFICATION
    }
}
