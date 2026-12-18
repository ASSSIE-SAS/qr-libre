package co.asssie.qrlibre.data.persistence

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import co.asssie.qrlibre.notifications.ProviderVerifier

/**
 * Whether the installed APK is signed with the ASSSIE release certificate.
 *
 * The digest is the public certificate of the official release key, the same
 * for the full and lite editions. The check is local and never throws: a
 * missing package or signature simply means the seal is not shown.
 */
internal object OfficialInstall {

    internal const val SIGNING_SHA256 =
        "ac56e66a0279c19d89b6a83cb822d8dc2af365441a86c0c483e7f1a1765ec4e1"

    private val OFFICIAL_PACKAGES = setOf(
        "co.asssie.qrlibre",
        "co.asssie.qrlibre.lite",
    )

    fun isOfficial(context: Context): Boolean {
        if (context.packageName !in OFFICIAL_PACKAGES) return false
        return try {
            signerDigests(context).any(::matchesOfficialCertificate)
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    internal fun matchesOfficialCertificate(sha256: String): Boolean =
        sha256.equals(SIGNING_SHA256, ignoreCase = true)

    private fun signerDigests(context: Context): List<String> {
        val pm = context.packageManager
        val packageName = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signers = info.signingInfo?.apkContentsSigners ?: return emptyList()
            return signers.map { ProviderVerifier.sha256Hex(it.toByteArray()) }
        }
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        return info.signatures.orEmpty().map { ProviderVerifier.sha256Hex(it.toByteArray()) }
    }
}
