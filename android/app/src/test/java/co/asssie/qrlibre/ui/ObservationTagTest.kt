package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.ObservationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The validation list says which email observations are not verified
 * payments; only a verified one goes without a tag.
 */
class ObservationTagTest {

    @Test
    fun onlyAVerifiedObservationHasNoTag() {
        assertEquals(ObservationTag.NONE, observationTag(ObservationStatus.VERIFIED))
        assertNull(observationTagText(ObservationTag.NONE))
    }

    @Test
    fun anUnverifiedObservationIsTaggedUnverified() {
        assertEquals(ObservationTag.UNVERIFIED, observationTag(ObservationStatus.UNVERIFIED))
        assertEquals(
            R.string.history_label_unverified,
            observationTagText(ObservationTag.UNVERIFIED),
        )
    }

    @Test
    fun aStaleObservationIsTaggedLate() {
        assertEquals(ObservationTag.STALE, observationTag(ObservationStatus.parse("stale")))
        assertEquals(R.string.validation_tag_stale, observationTagText(ObservationTag.STALE))
    }

    @Test
    fun anUnknownStatusIsTaggedAndNeverShownAsVerified() {
        listOf(null, "", "pending", "VERIFIED", "a-future-status").forEach { raw ->
            val tag = observationTag(ObservationStatus.parse(raw))
            assertEquals(ObservationTag.UNVERIFIED, tag)
            assertNotNull(observationTagText(tag))
        }
    }
}
