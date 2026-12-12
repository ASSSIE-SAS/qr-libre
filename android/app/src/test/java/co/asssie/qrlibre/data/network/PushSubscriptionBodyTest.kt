package co.asssie.qrlibre.data.network

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The body of `PUT /v1/me/push` (#65, Fase 3). */
class PushSubscriptionBodyTest {

    @Test
    fun carries_the_endpoint_and_the_web_push_keys() {
        val body = pushSubscriptionBody(
            "https://ntfy.asssie.co/upAbCdEf",
            "BOrV8p8n9q5pM0m3V8d1jV0m8x0",
            "kZ0m0m0m0m0m0m0m0m0m0m0",
        )!!
        val json = JSONObject(body)
        assertEquals("https://ntfy.asssie.co/upAbCdEf", json.getString("endpoint"))
        val keys = json.getJSONObject("keys")
        assertEquals("BOrV8p8n9q5pM0m3V8d1jV0m8x0", keys.getString("p256dh"))
        assertEquals("kZ0m0m0m0m0m0m0m0m0m0m0", keys.getString("auth"))
    }

    @Test
    fun refuses_a_plain_http_endpoint() {
        assertNull(pushSubscriptionBody("http://ntfy.asssie.co/upAbCdEf", "k", "a"))
    }
}
