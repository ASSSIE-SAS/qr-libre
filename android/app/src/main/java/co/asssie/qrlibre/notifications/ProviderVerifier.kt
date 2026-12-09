package co.asssie.qrlibre.notifications

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Decides whether a notification comes from the real Nequi app and not from a
 * sideloaded lookalike.
 *
 * Package names and the installer string are not proof: both can be forged
 * (`adb install -i com.android.vending`). The app is accepted only when the
 * signing certificate of the installed package matches the fixed SHA-256 of
 * Nequi's release certificate. The installer is no longer part of the
 * decision; it is only ever read for display elsewhere.
 */
object ProviderVerifier {

    const val NEQUI_PACKAGE = "com.nequi.MobileApp"

    /** SHA-256 of the certificate that signs Nequi's release build. */
    internal const val NEQUI_SIGNING_SHA256 =
        "55e0dddef5f5c90d949cf88f79d39023a97f19ab884142929ce169af70f93db4"

    fun isTrusted(context: Context, packageName: String): Boolean {
        if (packageName != NEQUI_PACKAGE) return false
        val pm = context.packageManager
        return try {
            signingDigests(pm, packageName).any { matchesExpectedSigner(it) }
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** True when [sha256Hex] equals the fixed Nequi certificate digest. */
    internal fun matchesExpectedSigner(sha256Hex: String): Boolean =
        sha256Hex.equals(NEQUI_SIGNING_SHA256, ignoreCase = true)

    /** Lowercase hexadecimal SHA-256 of [bytes], for a signature or certificate. */
    internal fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xFF)
        }
    }

    private fun signingDigests(pm: PackageManager, packageName: String): List<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(
                packageName,
                PackageManager.GET_SIGNING_CERTIFICATES,
            )
            val signers = info.signingInfo?.apkContentsSigners ?: return emptyList()
            return signers.map { sha256Hex(it.toByteArray()) }
        }
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        return info.signatures.orEmpty().map { sha256Hex(it.toByteArray()) }
    }
}
