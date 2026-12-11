package co.asssie.qrlibre.data.preferences
/**
 * The external display the owner paired, with its BLE identity kept apart.
 *
 * [address] is the MAC address the GATT server sees when the display connects,
 * so the emitter can tell the display apart from the speaker. It is null for a
 * bond migrated from the old single-value field, which never stored a
 * trustworthy address.
 *
 * [label] is what the owner saw when pairing, usually the advertised
 * "QR Libre". Several boards share that name, so it never identifies one.
 */
internal data class DisplayBond(
    val address: String?,
    val label: String,
)

/** The key-value surface the display bond needs from the pairing preferences. */
internal interface DisplayPreferences {
    fun read(key: String): String?

    /** Writes [value], or removes the key when it is null. */
    fun write(key: String, value: String?)
}

/**
 * Reads and writes the display bond on the pairing preferences.
 *
 * Address and label live in separate keys. Older installs stored one value
 * under [LEGACY_ID_KEY]: the advertised name when it was readable and the MAC
 * address otherwise, with no way to tell which. A legacy value is therefore
 * kept as the label and never promoted to an address; the owner has to pair
 * the display again to get a real bond.
 */
internal class DisplayBondStore(private val prefs: DisplayPreferences) {

    /** The stored bond, or null when no display is paired. */
    fun bond(): DisplayBond? {
        val address = prefs.read(ADDRESS_KEY)?.trim()?.takeIf { it.isNotEmpty() }
        val label = prefs.read(LABEL_KEY)?.trim()?.takeIf { it.isNotEmpty() }
        if (address != null || label != null) {
            return DisplayBond(address = address, label = label ?: address.orEmpty())
        }

        val legacy = prefs.read(LEGACY_ID_KEY)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        return DisplayBond(address = null, label = legacy)
    }

    /**
     * Stores a real bond. A blank address is ignored because it can never match
     * a connection, and a blank label falls back to the address so the screen
     * has something to show. The legacy key is dropped: its value is now stale.
     */
    fun save(address: String, label: String) {
        val cleanAddress = address.trim().takeIf { it.isNotEmpty() } ?: return
        val cleanLabel = label.trim().takeIf { it.isNotEmpty() } ?: cleanAddress
        prefs.write(ADDRESS_KEY, cleanAddress)
        prefs.write(LABEL_KEY, cleanLabel)
        prefs.write(LEGACY_ID_KEY, null)
    }

    /** Forgets every stored form of the display. */
    fun clear() {
        prefs.write(ADDRESS_KEY, null)
        prefs.write(LABEL_KEY, null)
        prefs.write(LEGACY_ID_KEY, null)
    }

    private companion object {
        const val ADDRESS_KEY = "display_address"
        const val LABEL_KEY = "display_label"

        /** The single-field key older builds used for the name or the MAC. */
        const val LEGACY_ID_KEY = "display_id"
    }
}
