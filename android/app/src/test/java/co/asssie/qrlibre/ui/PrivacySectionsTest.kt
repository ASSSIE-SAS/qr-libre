package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacySectionsTest {

    @Test
    fun localReassuranceComesFirstAndNoSectionIsDropped() {
        val expectedTitles = listOf(
            R.string.privacy_stays_title,
            R.string.privacy_email_title,
            R.string.privacy_receipt_title,
            R.string.privacy_reads_title,
            R.string.privacy_limit_title,
            R.string.privacy_delete_title,
            R.string.privacy_identity_title,
        )

        for (displayAvailable in listOf(false, true)) {
            assertEquals(
                "privacy must lead with where the data stays and keep all seven disclosures",
                expectedTitles,
                privacySections(displayAvailable).map { it.title },
            )
        }
    }

    @Test
    fun eachSectionKeepsItsOwnBody() {
        val expectedBodies = mapOf(
            R.string.privacy_stays_title to R.string.privacy_stays_body,
            R.string.privacy_email_title to R.string.privacy_email_body,
            R.string.privacy_receipt_title to R.string.privacy_receipt_body,
            R.string.privacy_reads_title to R.string.privacy_reads_body,
            R.string.privacy_limit_title to R.string.privacy_limit_body,
            R.string.privacy_delete_title to R.string.privacy_delete_body,
            R.string.privacy_identity_title to R.string.privacy_identity_body,
        )

        val sections = privacySections(displayAvailable = true)
        assertEquals("exactly seven disclosures are rendered", 7, sections.size)
        sections.forEach { section ->
            assertEquals(
                "section ${section.title} must keep its own body",
                expectedBodies.getValue(section.title),
                section.body,
            )
        }
    }

    @Test
    fun withoutADisplayOnlyTheFirstBodyChanges() {
        val with = privacySections(displayAvailable = true).map { it.body }
        val without = privacySections(displayAvailable = false).map { it.body }

        assertEquals(R.string.privacy_stays_body_phones, without.first())
        assertEquals(with.drop(1), without.drop(1))
    }
}
