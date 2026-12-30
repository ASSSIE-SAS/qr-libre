package co.asssie.qrlibre.data.sync

import co.asssie.qrlibre.data.BackendClientTestBase
import co.asssie.qrlibre.domain.AccountPreferences
import co.asssie.qrlibre.domain.SyncAction
import co.asssie.qrlibre.domain.syncAction
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

private val SESSION = SyncSession("account-a", "qru_secret")

/** One phone: its stores in memory. */
private class FakePhone(
    var photo: ByteArray? = null,
    var settings: AccountPreferences = AccountPreferences(),
) : AccountSyncLocal {
    var current: SyncSession? = SESSION
    var name: String? = null
    override var checked = false
    override var syncedAvatar: String? = null
    override var syncedPreferences: String? = null

    override fun session() = current

    override fun avatar() = photo

    override fun saveAvatar(image: ByteArray): Boolean {
        photo = image
        return true
    }

    override fun preferences() = settings

    override fun savePreferences(preferences: AccountPreferences) {
        settings = preferences
    }

    override fun saveName(name: String) {
        this.name = name
    }
}

/** The account routes of the backend, for a single account. */
private class FakeAccount : Dispatcher() {
    var photo: ByteArray? = null
    var settings: JSONObject? = null
    var failUploads = false
    var onDownload: () -> Unit = {}
    val uploads = mutableListOf<String>()

    override fun dispatch(request: RecordedRequest): MockResponse =
        when ("${request.method} ${request.path}") {
            "GET /v1/account/me" -> {
                json("""{"account_id":"account-a","email":"ana@example.com","display_name":"Ana"}""")
            }

            "GET /v1/account/sync" -> {
                val state =
                    JSONObject()
                        .put("avatar_version", photo?.let(::avatarVersion) ?: JSONObject.NULL)
                        .put("preferences", settings ?: JSONObject.NULL)
                json(state.toString())
            }

            "GET /v1/account/avatar" -> {
                onDownload()
                json(JSONObject().put("image", Base64.getEncoder().encodeToString(photo)).toString())
            }

            else -> {
                upload(request)
            }
        }

    private fun upload(request: RecordedRequest): MockResponse {
        if (failUploads) return MockResponse().setResponseCode(503)
        uploads += request.path.orEmpty()
        val body = JSONObject(request.body.readUtf8())
        return if (request.path == "/v1/account/avatar") {
            photo = Base64.getDecoder().decode(body.getString("image"))
            json("{}")
        } else {
            settings = body
            MockResponse().setResponseCode(204)
        }
    }

    private fun json(body: String) = MockResponse().setBody(body)
}

class AccountSyncTest : BackendClientTestBase() {
    private val account = FakeAccount()
    private val chosen = AccountPreferences(darkTheme = true, dayStartHour = 6, dayEndHour = 2, hideBalance = true)

    private fun sync(phone: AccountSyncLocal): AccountSync {
        server.dispatcher = account
        return AccountSync(phone, client)
    }

    @Test
    fun theSideThatChangedWins() {
        assertEquals(SyncAction.NONE, syncAction(null, null, null))
        assertEquals(SyncAction.NONE, syncAction("a", null, "a"))
        assertEquals(SyncAction.PUSH, syncAction("a", null, null))
        assertEquals(SyncAction.PULL, syncAction(null, null, "b"))
        assertEquals(SyncAction.PULL, syncAction("a", null, "b"))
        assertEquals(SyncAction.PULL, syncAction("a", "a", "b"))
        assertEquals(SyncAction.PUSH, syncAction("b", "a", "a"))
        // A photo of unknown owner is marked as synced and never uploaded.
        assertEquals(SyncAction.NONE, syncAction("a", "a", null))
    }

    @Test
    fun aSecondPhoneGetsTheProfileOfTheFirst() {
        val first = FakePhone(photo = byteArrayOf(1, 2), settings = chosen)
        assertFalse(sync(first).run())
        val second = FakePhone()

        assertTrue(sync(second).run())

        assertArrayEquals(first.photo, second.photo)
        assertEquals(chosen, second.settings)
        assertEquals("Ana", second.name)
        assertFalse(sync(second).hasPendingChanges())
        assertFalse(sync(second).run())
    }

    @Test
    fun untouchedDefaultsDoNotReplaceChoicesFromAnotherPhone() {
        sync(FakePhone()).run()
        assertNull(account.settings)
        val phone = FakePhone(settings = chosen)

        sync(phone).run()

        assertEquals(chosen, phone.settings)
        assertTrue(account.settings!!.getBoolean("dark_theme"))
    }

    @Test
    fun goingBackToTheDefaultsAlsoReachesTheOtherPhone() {
        val first = FakePhone(settings = chosen)
        val second = FakePhone()
        sync(first).run()
        sync(second).run()

        first.settings = AccountPreferences()
        assertTrue(sync(first).hasPendingChanges())
        sync(first).run()
        sync(second).run()

        assertEquals(AccountPreferences(), second.settings)
    }

    @Test
    fun aFailedUploadIsRetried() {
        val phone = FakePhone(photo = byteArrayOf(1), settings = chosen)
        account.failUploads = true
        sync(phone).run()
        assertTrue(sync(phone).hasPendingChanges())

        account.failUploads = false
        sync(phone).run()

        assertArrayEquals(phone.photo, account.photo)
        assertFalse(sync(phone).hasPendingChanges())
    }

    @Test
    fun aPhotoPickedDuringTheDownloadIsKept() {
        val picked = byteArrayOf(9)
        val phone = FakePhone(photo = byteArrayOf(1))
        account.photo = byteArrayOf(2)
        account.onDownload = { phone.photo = picked }

        sync(phone).run()

        assertArrayEquals(picked, phone.photo)
        assertNull(phone.syncedAvatar)
    }

    @Test
    fun nothingIsWrittenAfterSigningOut() {
        val phone = FakePhone()
        account.photo = byteArrayOf(2)
        account.onDownload = { phone.current = null }

        assertFalse(sync(phone).run())

        assertNull(phone.photo)
        assertFalse(phone.checked)
    }

    @Test
    fun withoutASessionNothingLeavesThePhone() {
        val phone = FakePhone(photo = byteArrayOf(1), settings = chosen).apply { current = null }
        assertFalse(sync(phone).hasPendingChanges())
        assertFalse(sync(phone).run())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun anOlderBackendChangesNothing() {
        val phone = FakePhone(photo = byteArrayOf(1))
        val sync = sync(phone)
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(404)
            }
        assertFalse(sync.run())
        assertEquals(1, server.requestCount)
        assertFalse(phone.checked)
    }

    @Test
    fun onlyThePhotoAndTheVisualPreferencesAreUploaded() {
        sync(FakePhone(photo = byteArrayOf(1), settings = chosen)).run()
        assertEquals(listOf("/v1/account/avatar", "/v1/account/preferences"), account.uploads)
        assertEquals(
            setOf("dark_theme", "day_start_hour", "day_end_hour", "hide_balance"),
            account.settings!!.keySet(),
        )
    }

    @Test
    fun aPhotoNeverMovesToAnotherAccount() {
        assertEquals(AvatarOnSignIn.KEEP, avatarOnSignIn("a", "a"))
        assertEquals(AvatarOnSignIn.DELETE, avatarOnSignIn("a", "b"))
        assertEquals(AvatarOnSignIn.KEEP_PRIVATE, avatarOnSignIn(null, "b"))
    }
}
