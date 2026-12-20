package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.UpdateApk
import co.asssie.qrlibre.data.network.UpdateEdition
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendClientUpdateTest : BackendClientTestBase() {
    @Test
    fun appVersionReadsNotesAndValidApkForTheRunningEdition() {
        val sha = "a".repeat(64)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"minimum_version":"0.8.0","latest_version":"0.8.16","update_url":"","message":"",
                "notes":["Cuentas y Radar 4×1000","Sincronización del parlante"],
                "apk":{"path":"/v1/app/apk?edition=full&version=0.8.16",
                "sha256":"$sha","size":3759987}}""",
            ),
        )
        val info = client.appVersion(UpdateEdition.FULL)!!
        assertEquals(listOf("Cuentas y Radar 4×1000", "Sincronización del parlante"), info.notes)
        assertEquals(
            UpdateApk("/v1/app/apk?edition=full&version=0.8.16", "a".repeat(64), 3759987),
            info.apk,
        )
        assertEquals("/v1/app/version?edition=full", server.takeRequest().path)
    }

    @Test
    fun invalidApkFieldsAreIgnoredAndLegacyPayloadStillWorks() {
        val sha = "a".repeat(64)
        for (apk in listOf(
            """{"path":"https://evil.example/apk","sha256":"$sha","size":10}""",
            """{"path":"/v1/app/apk?edition=full&version=0.8.16","sha256":"abc","size":10}""",
            """{"path":"/v1/app/apk?edition=lite&version=0.8.16","sha256":"$sha","size":10}""",
            """{"path":"/v1/app/apk?edition=full&version=0.8.16","sha256":"$sha","size":0}""",
        )) {
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"minimum_version":"0.8.0","latest_version":"0.8.16","update_url":"","message":"","apk":$apk}""",
                ),
            )
            assertNull(client.appVersion(UpdateEdition.FULL)!!.apk)
        }
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"minimum_version":"0.8.0","latest_version":"0.8.16",
                "update_url":"","message":"","notes":[""],"apk":null}""",
            ),
        )
        val legacy = client.appVersion(UpdateEdition.FULL)!!
        assertTrue(legacy.notes.isEmpty())
        assertNull(legacy.apk)
    }

    @Test
    fun notesAreTrimmedLimitedToThreeAndIgnoreInvalidEntries() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"minimum_version":"0.8.0","latest_version":"0.8.16","update_url":"","message":"",
                "notes":["  Primera  ","   ","Segunda",7,"Tercera","Cuarta"]}""",
            ),
        )
        val info = client.appVersion(UpdateEdition.LITE)!!
        assertEquals(listOf("Primera", "Segunda", "Tercera"), info.notes)
        assertEquals("/v1/app/version?edition=lite", server.takeRequest().path)
    }
}
