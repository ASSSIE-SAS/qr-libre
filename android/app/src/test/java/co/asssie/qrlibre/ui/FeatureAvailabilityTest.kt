package co.asssie.qrlibre.ui

import co.asssie.qrlibre.data.preferences.DeviceRole
import org.junit.Assert.assertEquals
import org.junit.Test

class FeatureAvailabilityTest {
    private val flags = listOf(false, true)

    @Test
    fun email_is_hidden_only_in_an_unlinked_full_build_without_the_flag() {
        for (lite in flags) for (enabled in flags) for (linked in flags) {
            val hidden = !lite && !enabled && !linked
            assertEquals(
                "lite=$lite enabled=$enabled linked=$linked",
                !hidden,
                emailAvailable(lite = lite, enabled = enabled, linked = linked),
            )
        }
    }

    @Test
    fun the_display_is_only_named_where_it_can_be_paired() {
        for (enabled in flags) for (bonded in flags) {
            assertEquals(
                "enabled=$enabled bonded=$bonded",
                enabled || bonded,
                displayAvailable(lite = false, enabled = enabled, bonded = bonded),
            )
            assertEquals(
                "lite never pairs a display: enabled=$enabled bonded=$bonded",
                false,
                displayAvailable(lite = true, enabled = enabled, bonded = bonded),
            )
        }
    }

    @Test
    fun pairing_is_hidden_only_for_an_unpaired_capture_phone_without_the_flag() {
        for (enabled in flags) for (role in DeviceRole.entries) for (hasPeer in flags) {
            val hidden = !enabled && role == DeviceRole.CAPTURE && !hasPeer
            assertEquals(
                "enabled=$enabled role=$role hasPeer=$hasPeer",
                !hidden,
                speakerAvailable(enabled = enabled, role = role, hasPeer = hasPeer),
            )
        }
    }
}
