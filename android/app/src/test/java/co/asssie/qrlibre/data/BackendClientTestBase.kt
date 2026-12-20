package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.network.BackendClient
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before

internal const val VERSION_BODY =
    """{"minimum_version":"9.0.0","latest_version":"9.0.0","update_url":"","message":"Actualizá"}"""

abstract class BackendClientTestBase {
    internal lateinit var server: MockWebServer
    internal lateinit var client: BackendClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = BackendClient(server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }
}
