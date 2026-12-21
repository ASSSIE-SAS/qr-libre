package co.asssie.qrlibre.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/** Reads package, version and signer hashes for the installed app and APK files. */
internal class AndroidApkInspector(
    private val context: Context,
) {
    fun installed(): AppFingerprint {
        val info =
            try {
                context.packageManager.getPackageInfo(context.packageName, signatureFlags())
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        return info?.let(::fingerprint)
            ?: AppFingerprint(context.packageName, 0L, emptySet())
    }

    fun inspect(apk: File): AppFingerprint? =
        try {
            val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, signatureFlags())
            info?.let(::fingerprint)
        } catch (_: RuntimeException) {
            null
        }

    private fun fingerprint(info: PackageInfo): AppFingerprint? {
        val packageName = info.packageName ?: return null
        return AppFingerprint(packageName, versionCode(info), signerDigests(info))
    }

    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            legacyVersionCode(info)
        }

    @Suppress("DEPRECATION")
    private fun legacyVersionCode(info: PackageInfo): Long = info.versionCode.toLong()

    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            legacySignatureFlags()
        }

    @Suppress("DEPRECATION")
    private fun legacySignatureFlags(): Int = PackageManager.GET_SIGNATURES

    private fun signerDigests(info: PackageInfo): Set<String> {
        val hashes = signingCertificates(info).map { sha256(it.toByteArray()) }
        return hashes.toSet()
    }

    private fun signingCertificates(info: PackageInfo): Array<out Signature> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners.orEmpty()
        } else {
            legacySignatures(info)
        }

    @Suppress("DEPRECATION")
    private fun legacySignatures(info: PackageInfo): Array<out Signature> = info.signatures.orEmpty()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(Locale.ROOT, it)
        }
}
