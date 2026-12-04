package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
