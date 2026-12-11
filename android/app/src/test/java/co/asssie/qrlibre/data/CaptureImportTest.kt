package co.asssie.qrlibre.data

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.transfer.MAX_IMPORT_BYTES
import co.asssie.qrlibre.data.transfer.parseImport
import co.asssie.qrlibre.data.transfer.readImportText
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.Verdict

class CaptureImportTest {
    @Test
    fun parses_the_export_shape() {
        val json = """
            [
              {"package":"com.nequi.MobileApp","app":"Nequi","title":"Nequi · Bre-B","body":"Te enviaron ${'$'}1.000.","epoch_ms":123,"verdict":null},
              {"package":"com.bancolombia.app","app":"Bancolombia","title":"Bancolombia","body":"Recibiste ${'$'}2.500","epoch_ms":456,"verdict":"payment"}
            ]
        """.trimIndent()
        val parsed = parseImport(json)
        assertEquals(2, parsed.captures.size)
        assertEquals(0, parsed.invalid)
        assertNull(parsed.captures[0].verdict)
        assertEquals(Verdict.PAYMENT, parsed.captures[1].verdict)
    }

    @Test
    fun skips_invalid_rows_and_bad_documents() {
        val json =
            """[{"package":"","app":"","title":"","body":"","epoch_ms":0},{"package":"p","app":"a","title":"t","body":"b","epoch_ms":10}]"""
        val parsed = parseImport(json)
        assertEquals(1, parsed.captures.size)
        assertEquals(1, parsed.invalid)
        assertEquals(1, parseImport("not json").invalid)
        assertEquals(0, parseImport("[]").captures.size)
    }

    @Test
    fun anOversizedStreamIsRejectedBeforeItIsReadIntoOneString() {
        val oversized = ByteArray(MAX_IMPORT_BYTES + 1) { 'a'.code.toByte() }

        assertNull(readImportText(ByteArrayInputStream(oversized)))
    }

    @Test
    fun aStreamInsideTheLimitIsReadWhole() {
        val text =
            """[{"package":"p","app":"a","title":"t","body":"b","epoch_ms":10}]"""

        assertEquals(text, readImportText(ByteArrayInputStream(text.toByteArray())))
    }

    @Test
    fun anOversizedDocumentIsMalformed() {
        val oversized = " ".repeat(MAX_IMPORT_BYTES + 1)

        assertEquals(1, parseImport(oversized).invalid)
    }

    @Test
    fun theVerifiedFlagTravelsWithAnImportedRow() {
        val json = """
            [
              {"package":"com.nequi.MobileApp","app":"Nequi","title":"Nequi · Bre-B","body":"Te enviaron ${'$'}1.000.","epoch_ms":123,"verdict":null,"verified":true},
              {"package":"com.otra.app","app":"Otra","title":"Aviso","body":"Cuerpo","epoch_ms":456}
            ]
        """.trimIndent()

        val parsed = parseImport(json)

        assertEquals(2, parsed.captures.size)
        assertTrue(parsed.captures[0].verified)
        assertFalse(parsed.captures[1].verified)
        assertTrue(parsed.captures.all { it.source == CaptureSource.IMPORTED })
    }
}
