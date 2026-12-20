package co.asssie.qrlibre.ui

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val UPDATE_DIR = "updates"
private const val UPDATE_PREFIX = "qr-libre-"
private const val APK_SUFFIX = ".apk"

internal class UpdateFlowCallbacks(
    val onState: (UpdateUiState) -> Unit,
    val onVersionChanged: (AppVersionInfo) -> Unit,
)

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

private fun downloadUpdate(
    context: Context,
    info: AppVersionInfo,
    onProgress: (Int) -> Unit,
): UpdateDownloadResult {
    val apk = info.apk ?: return UpdateDownloadResult.Failure(UpdateFailure.Network)
    val name = "$UPDATE_PREFIX${info.latest}$APK_SUFFIX"
    val target = File(context.cacheDir, "$UPDATE_DIR/$name")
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
    when (outcomes.receive()) {
        InstallOutcome.Success -> file.delete()
        is InstallOutcome.Failed -> {
            file.delete()
            callbacks.onState(UpdateUiState.Failed(UpdateFailure.Install))
        }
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
    val updated =
        withContext(Dispatchers.IO) {
            try {
                BackendClient(signer = DeviceAttestation(context))
                    .appVersion(currentUpdateEdition())
            } catch (_: Exception) {
                null
            }
        }
    if (updated == null) {
        callbacks.onState(UpdateUiState.Failed(UpdateFailure.Network))
    } else {
        callbacks.onState(UpdateUiState.Ready)
        callbacks.onVersionChanged(updated)
    }
}
