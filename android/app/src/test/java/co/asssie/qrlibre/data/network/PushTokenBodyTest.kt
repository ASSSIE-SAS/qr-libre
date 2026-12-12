package co.asssie.qrlibre.data.network

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The body of `PUT /v1/me/push` (#65): the FCM token. */
class PushTokenBodyTest {

    @Test
    fun carries_the_token() {
        val body = pushTokenBody("  fMc_example_token_0123456789:APA91b  ")!!
        assertEquals(
            "fMc_example_token_0123456789:APA91b",
            JSONObject(body).getString("token"),
        )
    }

    @Test
    fun refuses_a_short_or_illegal_token() {
        assertNull(pushTokenBody("short"))
        assertNull(pushTokenBody("fMc token with spaces 0123456789"))
    }
}
