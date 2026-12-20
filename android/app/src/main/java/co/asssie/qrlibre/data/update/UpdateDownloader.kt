package co.asssie.qrlibre.data.update

import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.data.network.BACKEND_BASE_URL
import co.asssie.qrlibre.data.network.UpdateApk
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

internal sealed interface UpdateDownloadResult {
    data class Success(
        val file: File,
    ) : UpdateDownloadResult

    data class Failure(
        val reason: UpdateFailure,
    ) : UpdateDownloadResult
}

internal enum class UpdateFailure { Network, Http, VersionChanged, Size, Hash, Storage, Verify, Install }

private const val APK_PATH_PREFIX = "/v1/app/apk?edition="
private const val HTTP_OK = 200
private const val HTTP_CONFLICT = 409
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000
private const val BUFFER_SIZE = 8 * 1024
private const val PERCENT_MAX = 100
private const val READ_END = -1
private const val READ_FAILED = -2

private enum class ChunkResult { Copied, End, Network, Size, Storage }

private fun ChunkResult.toFailure(): UpdateFailure? =
    when (this) {
        ChunkResult.Network -> UpdateFailure.Network
        ChunkResult.Size -> UpdateFailure.Size
        ChunkResult.Storage -> UpdateFailure.Storage
        ChunkResult.Copied, ChunkResult.End -> null
    }

/** Downloads the announced APK without redirects and verifies size and SHA-256. */
internal class UpdateDownloader(
    private val baseUrl: String = BACKEND_BASE_URL,
) {
    fun download(
        apk: UpdateApk,
        target: File,
        onProgress: (Int) -> Unit = {},
    ): UpdateDownloadResult {
        if (!apk.path.startsWith(APK_PATH_PREFIX) || apk.size <= 0L) {
            return fail(target, UpdateFailure.Http)
        }
        return try {
            fetch(apk, target, onProgress)
        } catch (_: IOException) {
            fail(target, UpdateFailure.Network)
        } catch (_: SecurityException) {
            fail(target, UpdateFailure.Storage)
        }
    }

    private fun fetch(
        apk: UpdateApk,
        target: File,
        onProgress: (Int) -> Unit,
    ): UpdateDownloadResult {
        val url = URL(baseUrl.trimEnd('/') + apk.path)
        val connection = url.openConnection() as HttpURLConnection
        return try {
            configure(connection)
            when (connection.responseCode) {
                HTTP_CONFLICT -> UpdateDownloadResult.Failure(UpdateFailure.VersionChanged)
                HTTP_OK -> receive(connection, apk, target, onProgress)
                else -> UpdateDownloadResult.Failure(UpdateFailure.Http)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun configure(connection: HttpURLConnection) {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/vnd.android.package-archive")
        connection.setRequestProperty("X-App-Version", BuildConfig.VERSION_NAME)
    }

    private fun receive(
        connection: HttpURLConnection,
        apk: UpdateApk,
        target: File,
        onProgress: (Int) -> Unit,
    ): UpdateDownloadResult {
        val failure = checkBody(connection, apk, target, onProgress)
        return if (failure == null) {
            UpdateDownloadResult.Success(target)
        } else {
            fail(target, failure)
        }
    }

    private fun checkBody(
        connection: HttpURLConnection,
        apk: UpdateApk,
        target: File,
        onProgress: (Int) -> Unit,
    ): UpdateFailure? {
        val tooLarge = connection.contentLengthLong > apk.size
        val output = if (tooLarge) null else openTarget(target)
        return when {
            tooLarge -> UpdateFailure.Size
            output == null -> UpdateFailure.Storage
            else -> writeChecked(connection, output, apk, onProgress)
        }
    }

    private fun writeChecked(
        connection: HttpURLConnection,
        output: FileOutputStream,
        apk: UpdateApk,
        onProgress: (Int) -> Unit,
    ): UpdateFailure? {
        val digest = MessageDigest.getInstance("SHA-256")
        val failure = writeBody(connection, output, apk, digest, onProgress)
        return failure ?: verifyDigest(apk, digest)
    }

    private fun writeBody(
        connection: HttpURLConnection,
        output: FileOutputStream,
        apk: UpdateApk,
        digest: MessageDigest,
        onProgress: (Int) -> Unit,
    ): UpdateFailure? {
        var input: InputStream? = null
        var failure: UpdateFailure? = null
        try {
            input = connection.inputStream
            failure = copyBody(input, output, apk, digest, onProgress)
        } catch (_: IOException) {
            failure = UpdateFailure.Network
        } catch (_: SecurityException) {
            failure = UpdateFailure.Storage
        } finally {
            closeQuietly(input)
            closeQuietly(output)
        }
        return failure
    }

    private fun copyBody(
        input: InputStream,
        output: OutputStream,
        apk: UpdateApk,
        digest: MessageDigest,
        onProgress: (Int) -> Unit,
    ): UpdateFailure? {
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        var lastPercent = -1
        var ended = false
        var failure: UpdateFailure? = null
        while (!ended && failure == null) {
            val read = readChunk(input, buffer)
            val result = classifyChunk(read, buffer, output, digest, apk.size - total)
            when (result) {
                ChunkResult.Copied -> {
                    total += read
                    lastPercent = reportProgress(total, apk.size, lastPercent, onProgress)
                }
                ChunkResult.End -> ended = true
                else -> failure = result.toFailure()
            }
        }
        if (ended && total != apk.size) failure = UpdateFailure.Size
        return failure
    }

    private fun readChunk(
        input: InputStream,
        buffer: ByteArray,
    ): Int =
        try {
            input.read(buffer)
        } catch (_: IOException) {
            READ_FAILED
        }

    private fun classifyChunk(
        read: Int,
        buffer: ByteArray,
        output: OutputStream,
        digest: MessageDigest,
        remaining: Long,
    ): ChunkResult =
        when {
            read == READ_END -> ChunkResult.End
            read == READ_FAILED -> ChunkResult.Network
            read > remaining -> ChunkResult.Size
            !writeChunk(output, buffer, read, digest) -> ChunkResult.Storage
            else -> ChunkResult.Copied
        }

    private fun writeChunk(
        output: OutputStream,
        buffer: ByteArray,
        read: Int,
        digest: MessageDigest,
    ): Boolean =
        try {
            output.write(buffer, 0, read)
            digest.update(buffer, 0, read)
            true
        } catch (_: IOException) {
            false
        }

    private fun reportProgress(
        total: Long,
        size: Long,
        lastPercent: Int,
        onProgress: (Int) -> Unit,
    ): Int {
        val percent = (total * PERCENT_MAX / size).toInt().coerceIn(0, PERCENT_MAX)
        if (percent != lastPercent) onProgress(percent)
        return percent
    }

    private fun verifyDigest(
        apk: UpdateApk,
        digest: MessageDigest,
    ): UpdateFailure? {
        val actual = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
        return if (actual == apk.sha256.lowercase(Locale.ROOT)) null else UpdateFailure.Hash
    }

    private fun openTarget(target: File): FileOutputStream? =
        try {
            target.parentFile?.mkdirs()
            FileOutputStream(target)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }

    private fun closeQuietly(stream: Closeable?) {
        try {
            stream?.close()
        } catch (_: IOException) {
            // Closing a failed download stream must not mask its failure.
        }
    }

    private fun fail(
        target: File,
        reason: UpdateFailure,
    ): UpdateDownloadResult {
        target.delete()
        return UpdateDownloadResult.Failure(reason)
    }
}
