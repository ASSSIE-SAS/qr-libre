package co.asssie.qrlibre.crash

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportTest {
    @Test
    fun report_omits_the_exception_message() {
        val report = CrashReport.from(
            IllegalStateException("pago de Juan Perez 250000"),
            "0.6.0",
            "Pixel",
            "14",
        )
        assertTrue(report.contains("java.lang.IllegalStateException"))
        assertTrue(report.contains("App: 0.6.0"))
        assertFalse("the exception message can carry payment data", report.contains("Juan Perez"))
    }

    @Test
    fun community_url_points_to_the_whatsapp_community() {
        org.junit.Assert.assertEquals(
            "https://chat.whatsapp.com/GMOSLnJEDTs5Z8kftsyPSX",
            CrashReport.COMMUNITY_URL,
        )
    }
}
