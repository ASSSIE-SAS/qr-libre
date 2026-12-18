package co.asssie.qrlibre

import android.app.Application
import android.os.Build
import co.asssie.qrlibre.crash.CrashReport
import co.asssie.qrlibre.crash.CrashStore
import co.asssie.qrlibre.crash.crashFile
import co.asssie.qrlibre.notifications.ListenerRebindWatchdog

/**
 * Installs a last-resort handler that saves a sanitized crash report in the
 * private files directory. The next launch offers to open a prefilled GitHub
 * issue in the browser; the app itself never uses the network.
 */
class QrLibreApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ListenerRebindWatchdog.ensureStarted(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val version = runCatching {
                packageManager.getPackageInfo(packageName, 0).versionName
            }.getOrNull() ?: "unknown"
            CrashStore(crashFile(filesDir)).write(
                CrashReport.from(throwable, version, Build.MODEL, Build.VERSION.RELEASE),
            )
            previous?.uncaughtException(thread, throwable)
        }
    }
}
