package co.asssie.qrlibre.data.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.io.InputStream
import java.io.OutputStream

internal sealed interface InstallOutcome {
    object Success : InstallOutcome

    data class Failed(
        val reason: String?,
    ) : InstallOutcome
}

private const val INSTALL_RESULT_ACTION = "co.asssie.qrlibre.action.UPDATE_INSTALL_RESULT"
private const val APK_NAME = "base.apk"
private const val REQUEST_CODE = 1
private const val BUFFER_SIZE = 8 * 1024
private const val FAILED_SESSION = "session_failed"
private const val FAILED_WRITE = "write_failed"
private const val FAILED_CONFIRM = "confirmation_unavailable"

/**
 * Installs a verified APK through [PackageInstaller] so Android always asks
 * the owner to confirm. Never logs paths or file contents.
 */
internal class UpdateInstaller(
    context: Context,
) {
    private val appContext = context.applicationContext ?: context
    private var receiver: BroadcastReceiver? = null
    private var pendingOutcome: ((InstallOutcome) -> Unit)? = null
    private var activeSessionId: Int? = null

    fun canRequestInstall(): Boolean = appContext.packageManager.canRequestPackageInstalls()

    fun openPermissionSettings() {
        val intent =
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun install(
        apk: File,
        onOutcome: (InstallOutcome) -> Unit,
    ) {
        dispose()
        pendingOutcome = onOutcome
        if (!registerInstallReceiver()) {
            failBeforeCommit(null, FAILED_SESSION)
            return
        }
        val sessionId = createSession(apk)
        if (sessionId == null) {
            failBeforeCommit(null, FAILED_SESSION)
            return
        }
        activeSessionId = sessionId
        if (!copyAndCommit(sessionId, apk)) {
            failBeforeCommit(sessionId, FAILED_WRITE)
        }
    }

    /** Clears callbacks and abandons any session whose result never arrived. */
    fun dispose() {
        pendingOutcome = null
        unregisterReceiver()
        val sessionId = activeSessionId
        activeSessionId = null
        if (sessionId != null) abandonSessionQuietly(sessionId)
    }

    private fun createSession(apk: File): Int? =
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setSize(apk.length())
            appContext.packageManager.packageInstaller.createSession(params)
        } catch (_: Exception) {
            null
        }

    private fun copyAndCommit(
        sessionId: Int,
        apk: File,
    ): Boolean {
        val session =
            try {
                appContext.packageManager.packageInstaller.openSession(sessionId)
            } catch (_: Exception) {
                return false
            }
        return try {
            writeApk(session, apk)
            session.commit(statusIntentSender())
            true
        } catch (_: Exception) {
            abandonQuietly(session)
            false
        } finally {
            try {
                session.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun writeApk(
        session: PackageInstaller.Session,
        apk: File,
    ) {
        val length = apk.length()
        val output = session.openWrite(APK_NAME, 0L, length)
        try {
            apk.inputStream().use { input -> copyStream(input, output) }
            session.fsync(output)
        } finally {
            output.close()
        }
    }

    private fun copyStream(
        input: InputStream,
        output: OutputStream,
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        var read = input.read(buffer)
        while (read >= 0) {
            output.write(buffer, 0, read)
            read = input.read(buffer)
        }
        output.flush()
    }

    private fun statusIntentSender(): IntentSender {
        val intent = Intent(INSTALL_RESULT_ACTION).setPackage(appContext.packageName)
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or mutable
        return PendingIntent.getBroadcast(appContext, REQUEST_CODE, intent, flags).intentSender
    }

    private fun registerInstallReceiver(): Boolean {
        val filter = IntentFilter(INSTALL_RESULT_ACTION)
        val newReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    receiverContext: Context?,
                    intent: Intent?,
                ) {
                    handleResult(intent)
                }
            }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(newReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerLegacyReceiver(newReceiver, filter)
            }
            receiver = newReceiver
            true
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyReceiver(
        receiver: BroadcastReceiver,
        filter: IntentFilter,
    ) {
        appContext.registerReceiver(receiver, filter)
    }

    private fun handleResult(intent: Intent?) {
        val status =
            intent?.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                ?: PackageInstaller.STATUS_FAILURE
        val message = intent?.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> launchConfirmation(intent)
            PackageInstaller.STATUS_SUCCESS -> deliver(InstallOutcome.Success)
            else -> deliver(InstallOutcome.Failed(message))
        }
    }

    private fun launchConfirmation(intent: Intent?) {
        val confirm =
            try {
                confirmationIntent(intent)
            } catch (_: Exception) {
                null
            }
        if (confirm == null) {
            deliver(InstallOutcome.Failed(FAILED_CONFIRM))
            return
        }
        if (confirm.flags and Intent.FLAG_ACTIVITY_NEW_TASK == 0) {
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(confirm)
        } catch (_: Exception) {
            deliver(InstallOutcome.Failed(FAILED_CONFIRM))
        }
    }

    @Suppress("DEPRECATION")
    private fun confirmationIntent(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    private fun deliver(outcome: InstallOutcome) {
        activeSessionId = null
        val callback = pendingOutcome
        dispose()
        callback?.invoke(outcome)
    }

    private fun failBeforeCommit(
        sessionId: Int?,
        reason: String,
    ) {
        activeSessionId = null
        if (sessionId != null) abandonSessionQuietly(sessionId)
        deliver(InstallOutcome.Failed(reason))
    }

    private fun abandonSessionQuietly(sessionId: Int) {
        try {
            appContext.packageManager.packageInstaller.abandonSession(sessionId)
        } catch (_: Exception) {
        }
    }

    private fun abandonQuietly(session: PackageInstaller.Session) {
        try {
            session.abandon()
        } catch (_: Exception) {
        }
    }

    private fun unregisterReceiver() {
        val current = receiver ?: return
        receiver = null
        try {
            appContext.unregisterReceiver(current)
        } catch (_: IllegalArgumentException) {
        }
    }
}
