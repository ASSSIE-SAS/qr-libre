package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import co.asssie.qrlibre.data.preferences.DisplayBondStore
import co.asssie.qrlibre.data.preferences.DisplayPreferences

class DisplayBondStoreTest {

    private val prefs = InMemoryDisplayPreferences()
    private val store = DisplayBondStore(prefs)

    @Test
    fun savingADisplayRoundTripsItsAddressAndLabel() {
        store.save(address = "AA:BB:CC:DD:EE:FF", label = "QR Libre")

        val bond = store.bond()
        assertEquals("AA:BB:CC:DD:EE:FF", bond?.address)
        assertEquals("QR Libre", bond?.label)
    }

    @Test
    fun aNewDisplayReplacesThePreviousAddressAndLabel() {
        store.save(address = "AA:BB:CC:DD:EE:FF", label = "QR Libre")
        store.save(address = "11:22:33:44:55:66", label = "Mostrador")

        val bond = store.bond()
        assertEquals("11:22:33:44:55:66", bond?.address)
        assertEquals("Mostrador", bond?.label)
    }

    @Test
    fun theLegacyValueIsALabelAndNeverAnAddress() {
        prefs.values[LEGACY_ID_KEY] = "QR Libre"

        val bond = store.bond()
        assertNull("a legacy name must not become an address", bond?.address)
        assertEquals("QR Libre", bond?.label)
    }

    @Test
    fun aLegacyValueThatLooksLikeAnAddressIsStillOnlyALabel() {
        // Old installs stored the name or, when unreadable, the MAC address in
        // the same field. The direction is unknown, so no address is invented.
        prefs.values[LEGACY_ID_KEY] = "AA:BB:CC:DD:EE:FF"

        val bond = store.bond()
        assertNull(bond?.address)
        assertEquals("AA:BB:CC:DD:EE:FF", bond?.label)
    }

    @Test
    fun savingADisplayDropsTheLegacyValue() {
        prefs.values[LEGACY_ID_KEY] = "QR Libre"

        store.save(address = "AA:BB:CC:DD:EE:FF", label = "Mostrador")

        assertNull(prefs.values[LEGACY_ID_KEY])
        assertEquals("AA:BB:CC:DD:EE:FF", store.bond()?.address)
        assertEquals("Mostrador", store.bond()?.label)
    }

    @Test
    fun clearingForgetsTheAddressTheLabelAndTheLegacyValue() {
        prefs.values[LEGACY_ID_KEY] = "QR Libre"
        store.save(address = "AA:BB:CC:DD:EE:FF", label = "Mostrador")

        store.clear()

        assertNull(store.bond())
        assertNull(prefs.values[ADDRESS_KEY])
        assertNull(prefs.values[LABEL_KEY])
        assertNull(prefs.values[LEGACY_ID_KEY])
    }

    @Test
    fun aBlankLabelFallsBackToTheAddress() {
        store.save(address = "AA:BB:CC:DD:EE:FF", label = "   ")

        val bond = store.bond()
        assertEquals("AA:BB:CC:DD:EE:FF", bond?.address)
        assertEquals("AA:BB:CC:DD:EE:FF", bond?.label)
    }

    @Test
    fun aBlankAddressKeepsTheStoredBond() {
        store.save(address = "AA:BB:CC:DD:EE:FF", label = "QR Libre")

        store.save(address = "  ", label = "Otro")

        val bond = store.bond()
        assertEquals("AA:BB:CC:DD:EE:FF", bond?.address)
        assertEquals("QR Libre", bond?.label)
    }

    @Test
    fun anEmptyStoreHasNoBond() {
        assertNull(store.bond())
    }

    private class InMemoryDisplayPreferences(
        val values: MutableMap<String, String> = mutableMapOf(),
    ) : DisplayPreferences {
        override fun read(key: String): String? = values[key]

        override fun write(key: String, value: String?) {
            if (value == null) values.remove(key) else values[key] = value
        }
    }

    private companion object {
        const val ADDRESS_KEY = "display_address"
        const val LABEL_KEY = "display_label"
        const val LEGACY_ID_KEY = "display_id"
    }
}
