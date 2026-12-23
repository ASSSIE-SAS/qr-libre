package co.asssie.qrlibre.data.network

import co.asssie.qrlibre.BuildConfig

/** Which published APK this build may download and install. */
internal enum class UpdateEdition(
    val wire: String,
) {
    FULL("full"),
    LITE("lite"),
}

/** Verified APK metadata announced by the version endpoint. */
internal data class UpdateApk(
    val path: String,
    val sha256: String,
    val size: Long,
)

internal const val MAX_UPDATE_APK_BYTES: Long = 40L * 1024 * 1024

internal fun currentUpdateEdition(lite: Boolean = BuildConfig.LITE): UpdateEdition =
    if (lite) {
        UpdateEdition.LITE
    } else {
        UpdateEdition.FULL
    }

internal fun expectedApkPath(
    edition: UpdateEdition,
    version: String,
): String = "/v1/app/apk?edition=${edition.wire}&version=$version"
