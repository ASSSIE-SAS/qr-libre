package co.asssie.qrlibre.notifications

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Decides whether a notification comes from a real payment app and not from a
 * sideloaded lookalike.
 *
 * Package names and the installer string are not proof: both can be forged
 * (`adb install -i com.android.vending`). An app is accepted only when the
 * signing certificate of the installed package matches one of the fixed
 * SHA-256 digests for that package.
 */
object ProviderVerifier {

    /** SHA-256 of the certificate that signs Nequi's release build. */
    internal const val NEQUI_SIGNING_SHA256 =
        "55e0dddef5f5c90d949cf88f79d39023a97f19ab884142929ce169af70f93db4"

    // Daviplata is distributed with Play App Signing, which rotates keys: the
    // upload certificate signs devices below API 33 and the Play signing key
    // signs API 33 and up. Both are fixed, so a fake with either is impossible.
    internal const val DAVIPLATA_UPLOAD_SHA256 =
        "88c36e43f6e16fa4f508dac7cd431db3ea82c02de2877599f74cad684a63d5f7"
    internal const val DAVIPLATA_PLAY_SHA256 =
        "43c227ca7705a076234062f3e005468a06b69829ca467746215ee47ebedaa96a"

    /** The allowed certificate digests for each verified payment package. */
    private val PROVIDERS: Map<String, Set<String>> = mapOf(
        "com.nequi.MobileApp" to setOf(NEQUI_SIGNING_SHA256),
        "com.davivienda.daviplataapp" to setOf(DAVIPLATA_UPLOAD_SHA256, DAVIPLATA_PLAY_SHA256),
    )

    /** Package name to the verdict for the install version it was decided on. */
    private data class CachedVerdict(val lastUpdateTime: Long, val trusted: Boolean)

    private val cache = HashMap<String, CachedVerdict>()

    /**
     * True when the installed package is signed with one of its allowed keys.
     *
     * The signature is parsed and hashed only when the package is new or was
     * updated since the last check: the listener calls this for every payment
     * notification, and a `getPackageInfo` result is cached by
     * `(packageName, lastUpdateTime)`. An update changes the version, so the
     * cached verdict cannot outlive the certificate it described.
     */
    fun isTrusted(context: Context, packageName: String): Boolean {
        if (PROVIDERS[packageName] == null) return false
        val pm = context.packageManager
        val info = try {
            pm.getPackageInfo(packageName, 0)
        } catch (_: Exception) {
            return false
        }
        return verifyCached(packageName, info.lastUpdateTime) {
            signingDigests(pm, packageName)
        }
    }

    /**
     * The cached half of [isTrusted]: [digests] is read and hashed at most once
     * per `(packageName, lastUpdateTime)` pair.
     */
    internal fun verifyCached(
        packageName: String,
        lastUpdateTime: Long,
        digests: () -> List<String>,
    ): Boolean {
        val allowed = PROVIDERS[packageName] ?: return false
        synchronized(cache) {
            val cached = cache[packageName]
            if (cached != null && cached.lastUpdateTime == lastUpdateTime) {
                return cached.trusted
            }
        }
        val found = try {
            digests()
        } catch (_: Exception) {
            // The package manager can fail for a moment. The notice is still
            // stored, as unverified, instead of being lost with the exception.
            emptyList()
        }
        // No certificate at all means the read failed, not that the app is
        // fake: caching it would mute a real bank until its next update.
        if (found.isEmpty()) return false
        val trusted = found.any { digest ->
            allowed.any { expected -> digest.equals(expected, ignoreCase = true) }
        }
        synchronized(cache) {
            cache[packageName] = CachedVerdict(lastUpdateTime, trusted)
        }
        return trusted
    }

    /** Forgets every cached verdict; exposed for tests and process-level resets. */
    internal fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    /** True when [sha256Hex] equals the fixed Nequi certificate digest. */
    internal fun matchesExpectedSigner(sha256Hex: String): Boolean =
        sha256Hex.equals(NEQUI_SIGNING_SHA256, ignoreCase = true)

    /** The allowed certificate digests for a verified package, or null. */
    internal fun allowedDigestsFor(packageName: String): Set<String>? = PROVIDERS[packageName]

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
