package co.asssie.qrlibre.data.update

/** Package, version and signer material of an installed or downloaded APK. */
internal data class AppFingerprint(
    val packageName: String,
    val versionCode: Long,
    val signerSha256: Set<String>,
)

internal enum class ApkVerification { Ok, WrongPackage, NotNewer, WrongSigner, Unreadable }

/**
 * Pure verification of a downloaded update against the installed app. The
 * archive is accepted only when every check passes.
 */
internal fun verifyUpdateArchive(
    archive: AppFingerprint?,
    installed: AppFingerprint,
): ApkVerification =
    when {
        archive == null -> ApkVerification.Unreadable
        archive.packageName != installed.packageName -> ApkVerification.WrongPackage
        archive.versionCode <= installed.versionCode -> ApkVerification.NotNewer
        archive.signerSha256.isEmpty() ||
            archive.signerSha256 != installed.signerSha256 -> ApkVerification.WrongSigner
        else -> ApkVerification.Ok
    }
