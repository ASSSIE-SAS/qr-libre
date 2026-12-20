package co.asssie.qrlibre.data.update

import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.data.network.UpdateApk
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class UpdateDownloaderTest {
    @get:Rule
    val tempDir = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var downloader: UpdateDownloader
    private val path = "/v1/app/apk?edition=full&version=0.8.16"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        downloader = UpdateDownloader(baseUrl)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    @Test
    fun downloadVerifiesSizeAndShaAndReportsProgress() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val target = File(tempDir.root, "update.apk")
        val progress = mutableListOf<Int>()
        val apk = UpdateApk(path, sha256(bytes), bytes.size.toLong())
        val result = downloader.download(apk, target) { progress += it }
        assertTrue(result is UpdateDownloadResult.Success)
        assertEquals(target, (result as UpdateDownloadResult.Success).file)
        assertArrayEquals(bytes, target.readBytes())
        assertTrue(progress.isNotEmpty())
        assertTrue(progress.all { it in 0..100 })
        val request = server.takeRequest()
        assertEquals(path, request.path)
        assertEquals("application/vnd.android.package-archive", request.getHeader("Accept"))
        assertEquals(BuildConfig.VERSION_NAME, request.getHeader("X-App-Version"))
    }

    @Test
    fun downloadCreatesMissingParentDirectories() {
        val bytes = byteArrayOf(4, 3, 2, 1)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val target = File(tempDir.root, "updates/nested/update.apk")
        val result = downloader.download(UpdateApk(path, sha256(bytes), bytes.size.toLong()), target)
        assertEquals(UpdateDownloadResult.Success(target), result)
        assertArrayEquals(bytes, target.readBytes())
    }

    @Test
    fun downloadDeletesTheTargetOnHashMismatch() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val target = File(tempDir.root, "update.apk")
        val apk = UpdateApk(path, "0".repeat(64), bytes.size.toLong())
        val result = downloader.download(apk, target)
        assertEquals(UpdateDownloadResult.Failure(UpdateFailure.Hash), result)
        assertFalse(target.exists())
    }

    @Test
    fun downloadDoesNotFollowRedirects() {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/elsewhere")),
        )
        val target = File(tempDir.root, "update.apk")
        val apk = UpdateApk(path, "0".repeat(64), 4)
        val result = downloader.download(apk, target)
        assertEquals(UpdateDownloadResult.Failure(UpdateFailure.Http), result)
        assertFalse(target.exists())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun downloadMapsConflictToVersionChanged() {
        server.enqueue(MockResponse().setResponseCode(409))
        val target = File(tempDir.root, "update.apk")
        val apk = UpdateApk(path, "a".repeat(64), 4)
        val result = downloader.download(apk, target)
        assertEquals(UpdateDownloadResult.Failure(UpdateFailure.VersionChanged), result)
        assertFalse(target.exists())
    }

    @Test
    fun downloadMapsOtherHttpErrorsToHttp() {
        server.enqueue(MockResponse().setResponseCode(500))
        val target = File(tempDir.root, "update.apk")
        val apk = UpdateApk(path, "a".repeat(64), 4)
        val result = downloader.download(apk, target)
        assertEquals(UpdateDownloadResult.Failure(UpdateFailure.Http), result)
        assertFalse(target.exists())
    }

    @Test
    fun downloadRejectsTrustedPathViolationsWithoutConnecting() {
        val target = File(tempDir.root, "update.apk")
        target.writeText("stale")
        val apk = UpdateApk("https://evil.example/apk", "a".repeat(64), 4)
        val result = downloader.download(apk, target)
        assertEquals(UpdateDownloadResult.Failure(UpdateFailure.Http), result)
        assertFalse(target.exists())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun downloadRejectsOversizedOrTruncatedBodiesAndDeletesTarget() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val oversized = File(tempDir.root, "oversized.apk")
        val tooSmall = UpdateApk(path, sha256(bytes), 3)
        assertEquals(
            UpdateDownloadResult.Failure(UpdateFailure.Size),
            downloader.download(tooSmall, oversized),
        )
        assertFalse(oversized.exists())
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val truncated = File(tempDir.root, "truncated.apk")
        val tooBig = UpdateApk(path, sha256(bytes), 5)
        assertEquals(
            UpdateDownloadResult.Failure(UpdateFailure.Size),
            downloader.download(tooBig, truncated),
        )
        assertFalse(truncated.exists())
    }

    @Test
    fun downloadRejectsOversizedContentLengthBeforeOpeningTarget() {
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val parent = File(tempDir.root, "updates")
        val target = File(parent, "oversized.apk")
        val apk = UpdateApk(path, sha256(bytes), 3)
        val result = downloader.download(apk, target)
        assertEquals(UpdateDownloadResult.Failure(UpdateFailure.Size), result)
        assertFalse(parent.exists())
        assertFalse(target.exists())
    }

    @Test
    fun downloadReturnsStorageFailureWhenTargetCannotBeOpened() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val blocker = File(tempDir.root, "blocker")
        blocker.writeText("not a directory")
        assertTrue(blocker.isFile)
        val target = File(blocker, "update.apk")
        val apk = UpdateApk(path, sha256(bytes), bytes.size.toLong())
        assertEquals(
            UpdateDownloadResult.Failure(UpdateFailure.Storage),
            downloader.download(apk, target),
        )
        assertFalse(target.exists())
    }

    @Test
    fun downloadReturnsNetworkFailureWhenServerIsUnreachable() {
        val unreachable = UpdateDownloader("http://127.0.0.1:1")
        val target = File(tempDir.root, "update.apk")
        val apk = UpdateApk(path, "a".repeat(64), 4)
        assertEquals(
            UpdateDownloadResult.Failure(UpdateFailure.Network),
            unreachable.download(apk, target),
        )
        assertFalse(target.exists())
    }
}
