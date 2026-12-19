package co.asssie.qrlibre.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.UpdatePromptStore
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.shouldPromptLegalAcceptanceOnLaunch
import com.journeyapps.barcodescanner.ScanContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Remembers the app shell state with its saveable fields, runs the launch
 * checks (legal prompt and update notice) and wires the receipt scanner.
 */
@Composable
internal fun rememberQrLibreAppState(onboardingSeen: Boolean): QrLibreAppState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state =
        rememberSaveable(
            saver =
                Saver<QrLibreAppState, ArrayList<Any?>>(
                    save = { it.saveState() },
                    restore = { saved ->
                        QrLibreAppState(
                            context,
                            scope,
                            initialShowOnboarding = !onboardingSeen,
                        ).also { it.restoreState(saved) }
                    },
                ),
        ) {
            QrLibreAppState(context, scope, initialShowOnboarding = !onboardingSeen)
        }
    val receiptScanner =
        rememberLauncherForActivityResult(ScanContract()) { result ->
            state.onReceiptScanned(result.contents)
        }
    SideEffect {
        state.scannerLauncher = { receiptScanner.launch(receiptScanOptions(context)) }
    }

    LaunchedEffect(Unit) {
        if (
            shouldPromptLegalAcceptanceOnLaunch(
                EmailWatchSetting.isEnabled(state.context),
                DeviceTokenStore(state.context).hasToken(),
                state.legalStore.acceptedVersion(),
            )
        ) {
            state.pendingValidation = true
            state.dest = Dest.LEGAL
        }
    }

    // A new release is a public fact: one request on launch, no identifiers.
    // Offline or failed checks leave the app exactly as it is. The check is
    // gated on the accepted legal version, re-read when the destination
    // changes so accepting it enables the check without restarting the app.
    val acceptedLegalVersion = remember(state.dest) { state.legalStore.acceptedVersion() }
    LaunchedEffect(state.showOnboarding, acceptedLegalVersion) {
        if (state.showOnboarding) return@LaunchedEffect
        // Local mode (no accepted legal version) keeps the network silent: no
        // request is made until the owner opts in to internet use.
        if (!shouldCheckForUpdates(acceptedLegalVersion)) return@LaunchedEffect
        val info =
            withContext(Dispatchers.IO) {
                BackendClient(signer = DeviceAttestation(state.context)).appVersion()
            } ?: return@LaunchedEffect
        state.appNotice = noticeToShow(info.notice, state.appNoticeStore.dismissedId())
        if (!isNewerVersion(info.latest, BuildConfig.VERSION_NAME)) return@LaunchedEffect
        val forced = isNewerVersion(info.minimum, BuildConfig.VERSION_NAME)
        if (!forced && !UpdatePromptStore(state.context).shouldPrompt(info.latest)) {
            return@LaunchedEffect
        }
        state.updateInfo = info
        state.showUpdate = true
    }
    return state
}
