package co.asssie.qrlibre

import android.app.Application
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import co.asssie.qrlibre.crash.CrashReport
import co.asssie.qrlibre.crash.CrashStore
import co.asssie.qrlibre.crash.CrashUpload
import co.asssie.qrlibre.crash.crashFile
import co.asssie.qrlibre.crash.pendingCrashUploadFile
import co.asssie.qrlibre.notifications.ListenerRebindWatchdog

/**
 * Installs a last-resort handler that saves a sanitized crash report in the
 * private files directory. The next launch offers to open a prefilled GitHub
 * issue in the browser, and a paired phone also sends it to the backend.
 */
class QrLibreApplication : Application() {
    /** Builds the app's shared dependencies on first use; see [AppContainer]. */
    internal val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        ListenerRebindWatchdog.ensureStarted(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val info = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
            val version = info?.versionName ?: "unknown"
            CrashStore(crashFile(filesDir)).write(
                CrashReport.from(throwable, version, Build.MODEL, Build.VERSION.RELEASE),
            )
            // Sent to the backend on the next launch, once (#16).
            val versionCode = info?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L
            CrashUpload.body(throwable, version, versionCode, Build.MODEL)?.let {
                CrashStore(pendingCrashUploadFile(filesDir)).write(it)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
