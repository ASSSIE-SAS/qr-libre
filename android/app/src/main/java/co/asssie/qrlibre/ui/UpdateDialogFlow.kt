package co.asssie.qrlibre.ui

import android.content.Context
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.network.currentUpdateEdition
import co.asssie.qrlibre.data.update.AndroidApkInspector
import co.asssie.qrlibre.data.update.ApkVerification
import co.asssie.qrlibre.data.update.InstallOutcome
import co.asssie.qrlibre.data.update.UpdateDownloadResult
import co.asssie.qrlibre.data.update.UpdateDownloader
import co.asssie.qrlibre.data.update.UpdateFailure
import co.asssie.qrlibre.data.update.UpdateInstaller
import co.asssie.qrlibre.data.update.verifyUpdateArchive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest
import java.util.Locale

private const val UPDATE_DIR = "updates"
private const val UPDATE_PREFIX = "qr-libre-"
private const val APK_SUFFIX = ".apk"
private const val FALLBACK_HASH_CHARS = 16

internal class UpdateFlowCallbacks(
    val onState: (UpdateUiState) -> Unit,
    val onVersionChanged: (AppVersionInfo) -> Unit,
    val onDismiss: () -> Unit,
)

/** Starts at most one download, install or requery request at a time. */
internal class UpdateFlowStarter(
    private val context: Context,
    private val installer: UpdateInstaller,
    private val inspector: AndroidApkInspector,
) {
    private val busy = UpdateBusyGuard()

    fun start(
        scope: CoroutineScope,
        info: AppVersionInfo,
        state: UpdateUiState,
        callbacks: UpdateFlowCallbacks,
    ) {
        if (!busy.tryStart()) return
        val requery = retryNeedsRequery(state)
        if (!requery && !installer.canRequestInstall()) {
            busy.finish()
            callbacks.onState(UpdateUiState.NeedsPermission)
            installer.openPermissionSettings()
            return
        }
        callbacks.onState(if (requery) UpdateUiState.Verifying else UpdateUiState.Downloading(0))
        scope.launch { run(info, requery, callbacks) }
    }

    private suspend fun run(
        info: AppVersionInfo,
        requery: Boolean,
        callbacks: UpdateFlowCallbacks,
    ) {
        try {
            if (requery) {
                requeryVersion(context, callbacks)
            } else {
                runUpdateFlow(context, info, installer, inspector, callbacks)
            }
        } finally {
            busy.finish()
        }
    }
}

/** Downloads, verifies and hands the announced APK to Android's installer. */
internal suspend fun runUpdateFlow(
    context: Context,
    info: AppVersionInfo,
    installer: UpdateInstaller,
    inspector: AndroidApkInspector,
    callbacks: UpdateFlowCallbacks,
) = coroutineScope {
    val progress = MutableStateFlow<Int?>(null)
    val reporter =
        launch {
            progress.collect { percent ->
                if (percent != null) callbacks.onState(UpdateUiState.Downloading(percent))
            }
        }
    val result =
        withContext(Dispatchers.IO) {
            downloadUpdate(context, info) { progress.value = it }
        }
    reporter.cancel()
    when (result) {
        is UpdateDownloadResult.Success ->
            verifyAndInstall(result.file, installer, inspector, callbacks)
        is UpdateDownloadResult.Failure ->
            handleUpdateFailure(context, result.reason, callbacks)
    }
}

/** Builds a cache filename that cannot escape the updates directory. */
internal fun updateCacheFileName(latest: String): String {
    val sanitized = latest.map { if (isSafeVersionChar(it)) it else '_' }.joinToString("")
    val safe =
        sanitized.takeIf { it.isNotEmpty() && it != "." && it != ".." && !it.contains("..") }
            ?: "fallback-${hashPrefix(latest)}"
    return "$UPDATE_PREFIX$safe$APK_SUFFIX"
}

private fun isSafeVersionChar(ch: Char): Boolean =
    when (ch) {
        in '0'..'9', in 'A'..'Z', in 'a'..'z', '.', '-', '_' -> true
        else -> false
    }

private fun hashPrefix(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }.take(FALLBACK_HASH_CHARS)
}

private fun downloadUpdate(
    context: Context,
    info: AppVersionInfo,
    onProgress: (Int) -> Unit,
): UpdateDownloadResult {
    val apk = info.apk ?: return UpdateDownloadResult.Failure(UpdateFailure.Network)
    val target = File(context.cacheDir, "$UPDATE_DIR/${updateCacheFileName(info.latest)}")
    target.delete()
    return UpdateDownloader().download(apk, target, onProgress)
}

private suspend fun verifyAndInstall(
    file: File,
    installer: UpdateInstaller,
    inspector: AndroidApkInspector,
    callbacks: UpdateFlowCallbacks,
) {
    callbacks.onState(UpdateUiState.Verifying)
    val valid =
        withContext(Dispatchers.IO) {
            verifyUpdateArchive(inspector.inspect(file), inspector.installed()) == ApkVerification.Ok
        }
    if (!valid) {
        file.delete()
        callbacks.onState(UpdateUiState.Failed(UpdateFailure.Verify))
        return
    }
    callbacks.onState(UpdateUiState.AwaitingUser)
    val outcomes = Channel<InstallOutcome>(Channel.CONFLATED)
    withContext(Dispatchers.IO) {
        try {
            installer.install(file) { outcome -> outcomes.trySend(outcome) }
        } catch (_: Exception) {
            outcomes.trySend(InstallOutcome.Failed(null))
        }
    }
    val outcome = awaitInstallOutcome(installer, outcomes)
    finishInstall(file, outcome, callbacks)
}

private suspend fun awaitInstallOutcome(
    installer: UpdateInstaller,
    outcomes: Channel<InstallOutcome>,
): InstallOutcome? {
    val outcome = withTimeoutOrNull(UPDATE_INSTALL_TIMEOUT_MS) { outcomes.receive() }
    if (outcome == null) {
        withContext(Dispatchers.IO) { installer.dispose() }
    }
    return outcome
}

private fun finishInstall(
    file: File,
    outcome: InstallOutcome?,
    callbacks: UpdateFlowCallbacks,
) {
    file.delete()
    if (installWaitDecision(outcome) == InstallWaitDecision.Dismiss) {
        callbacks.onDismiss()
    } else {
        callbacks.onState(UpdateUiState.Failed(UpdateFailure.Install))
    }
}

private suspend fun handleUpdateFailure(
    context: Context,
    reason: UpdateFailure,
    callbacks: UpdateFlowCallbacks,
) {
    if (reason != UpdateFailure.VersionChanged) {
        callbacks.onState(UpdateUiState.Failed(reason))
        return
    }
    requeryVersion(context, callbacks)
}

/** Re-queries the version endpoint after a 409 conflict or a failed requery. */
internal suspend fun requeryVersion(
    context: Context,
    callbacks: UpdateFlowCallbacks,
) {
    val updated =
        withContext(Dispatchers.IO) {
            try {
                BackendClient(signer = DeviceAttestation(context))
                    .appVersion(currentUpdateEdition())
            } catch (_: Exception) {
                null
            }
        }
    applyRequeryResult(updated, BuildConfig.VERSION_NAME, callbacks)
}

/** Applies the result of re-querying /v1/app/version after a 409 conflict. */
internal fun applyRequeryResult(
    updated: AppVersionInfo?,
    currentVersion: String,
    callbacks: UpdateFlowCallbacks,
) {
    when {
        updated == null ->
            callbacks.onState(UpdateUiState.Failed(UpdateFailure.Network, requeryRequired = true))
        requeryDecision(updated.latest, currentVersion) == RequeryDecision.Dismiss ->
            callbacks.onDismiss()
        else -> {
            callbacks.onVersionChanged(updated)
            callbacks.onState(UpdateUiState.Ready)
        }
    }
}
