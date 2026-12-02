package co.asssie.qrlibre.notifications

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * Decides whether a notification comes from the real payment app and not from
 * a sideloaded lookalike.
 *
 * Package names are not proof by themselves: a fake APK can use the same
 * package when the real app is not installed. The app is accepted only when it
 * is not debuggable and came from Google Play, or when it is a preinstalled
 * system app. That is the trust boundary the wire marks as
 * `provider_verified`; the firmware requires it for a credit when present.
 */
object ProviderVerifier {

    const val NEQUI_PACKAGE = "com.nequi.MobileApp"
    private const val PLAY_STORE = "com.android.vending"

    fun isTrusted(context: Context, packageName: String): Boolean {
        if (packageName != NEQUI_PACKAGE) return false
        val pm = context.packageManager
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            val installSource = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
            isTrustedInstallSource(
                installer = installSource,
                isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                isDebuggable = (info.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
            )
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Pure policy, kept outside the Android lookup for the host test.
     *
     * A Play-installed, non-debuggable app is trusted; a system app with no
     * installer is also trusted. A sideloaded app with no installer, or any
     * debuggable build, is not.
     */
    internal fun isTrustedInstallSource(
        installer: String?,
        isSystem: Boolean,
        isDebuggable: Boolean,
    ): Boolean {
        if (isDebuggable) return false
        return installer == PLAY_STORE || (installer == null && isSystem)
    }
}
