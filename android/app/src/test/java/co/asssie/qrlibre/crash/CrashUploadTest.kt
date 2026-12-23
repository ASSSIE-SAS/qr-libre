package co.asssie.qrlibre.crash

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashUploadTest {
    @Test
    fun body_carries_the_type_and_frames_but_never_the_message() {
        val body =
            CrashUpload.body(
                IllegalStateException("pago de Juan Perez 250000"),
                "0.8.18",
                28,
                "Pixel",
            )!!
        val json = JSONObject(body)
        assertEquals("0.8.18", json.getString("app_version"))
        assertEquals(28L, json.getLong("version_code"))
        assertEquals("java.lang.IllegalStateException", json.getString("exception_type"))
        assertEquals("", json.getString("message"))
        assertTrue(json.getString("stack_trace").startsWith("at "))
        assertFalse("the message can carry payment data", body.contains("Juan Perez"))
    }

    @Test
    fun a_throwable_without_frames_is_not_sent() {
        val error = IllegalStateException("x").apply { stackTrace = emptyArray() }
        assertEquals(null, CrashUpload.body(error, "0.8.18", 28, "Pixel"))
    }
}
