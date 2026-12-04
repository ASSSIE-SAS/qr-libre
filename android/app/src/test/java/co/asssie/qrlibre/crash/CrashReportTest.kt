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
    fun issue_url_points_to_the_public_repo_and_encodes_the_body() {
        val url = CrashReport.issueUrl("line one\nline two")
        assertTrue(url.startsWith("https://github.com/ASSSIE-SAS/qr-libre/issues/new?"))
        assertTrue(url.contains("title=Crash+report"))
        assertFalse(url.contains("\n"))
    }
}
