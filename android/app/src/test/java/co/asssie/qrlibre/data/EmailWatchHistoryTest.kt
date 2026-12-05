package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The row the email watch mirrors into the local history must keep the exact
 * Nequi Bre-B shape the app already classifies and reads, or Home and History
 * would show a credit the rest of the app cannot recognise.
 */
class EmailWatchHistoryTest {

    @Test
    fun mirroredEmailRowStaysAnIncomingNequiCredit() {
        val body = "Te enviaron $7.777."
        assertEquals(NoticeKind.CREDIT, classifyNotice("com.nequi.MobileApp", "Bre-B", body))
        val notice = parsePaymentNotice("com.nequi.MobileApp", "Bre-B", body)
        assertEquals(777_700L, notice?.amountMinor)
        assertEquals("Nequi", notice?.provider)
    }
}
