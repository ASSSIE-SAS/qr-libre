package co.asssie.qrlibre.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.asssie.qrlibre.attest.DeviceAttestation
import co.asssie.qrlibre.attest.ensureDeviceAttestation
import co.asssie.qrlibre.data.network.AppNotice
import co.asssie.qrlibre.data.network.AppVersionInfo
import co.asssie.qrlibre.data.network.BackendClient
import co.asssie.qrlibre.data.persistence.EmailObservationsDb
import co.asssie.qrlibre.data.preferences.AppNoticeStore
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.LegalStore
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.data.preferences.UpdatePromptStore
import co.asssie.qrlibre.domain.LegalGate
import co.asssie.qrlibre.email.EmailWatchSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State of the app shell: destination, root tabs, legal and receipt gates,
 * update prompt, pairing-derived balance mask and the stable navigation
 * callbacks. Kept outside the composable so the shell only arranges screens.
 */
internal class QrLibreAppState(
    val context: Context,
    val scope: CoroutineScope,
    initialShowOnboarding: Boolean = true,
) {
    val legalStore = LegalStore(context)
    val appNoticeStore = AppNoticeStore(context)
    val pairingStore = PairingStore(context)

    var dest by mutableStateOf(Dest.HISTORY)

    // Where back from Validación lands: Settings when it was opened there,
    // Home when the lite onboarding sent the owner straight to pairing.
    var validationParent by mutableStateOf(Dest.SETTINGS)

    // Where back from the receipt screen lands: Settings or the QR tab shell.
    var receiptParent by mutableStateOf(Dest.SETTINGS)

    // True only while Legal was opened because a data feature asked for it, so
    // «Acepto» can continue to that feature and «Ahora no» can step back.
    var pendingValidation by mutableStateOf(false)
    var pendingReceipt by mutableStateOf(false)
    var revokingLegal by mutableStateOf(false)
    var revokeLegalError by mutableStateOf<String?>(null)

    // True once the backend emailed the code that confirms the withdrawal.
    var withdrawCodeSent by mutableStateOf(false)

    // Receipt validation opens the camera directly from wherever it was
    // requested and reports the result in a modal, without a dedicated screen.
    var receiptOutcome by mutableStateOf<ReceiptOutcome?>(null)
    var receiptUnpaired by mutableStateOf(false)
    var receiptBusy by mutableStateOf(false)
    var scannerLauncher: (() -> Unit)? = null

    // The bottom bar's selection. Kept apart from [dest] so Settings and the
    // other pushed screens return to the root tab they were opened from.
    var rootTab by mutableStateOf(RootTab.INICIO)

    // The bar selection follows the finger immediately, while the shell's
    // rootTab changes only when the pager has settled.
    val barTab = mutableStateOf(rootTab)

    // Pill taps swap Inicio <-> Cuentas instantly and the entering content
    // rises into place, like the reference wallet.
    val rise = Animatable(0f)
    var riseTab by mutableStateOf<RootTab?>(null)

    // Settled page, separate from rootTab: a tab tap sets rootTab at once,
    // but the history list only loads once its page has actually landed.
    var settledTab by mutableStateOf(rootTab)

    var showOnboarding by mutableStateOf(initialShowOnboarding)
    var showUpdate by mutableStateOf(false)
    var appNotice by mutableStateOf<AppNotice?>(null)
    var updateInfo by mutableStateOf<AppVersionInfo?>(null)

    // Shared between Inicio and Cuentas so the eye masks money on both.
    var hideBalance by mutableStateOf(pairingStore.hideBalance())

    // A granted-but-unbound listener is not something the user can wait out.
    var accessSettingsOpened by mutableStateOf(false)

    val selectRootTab: (RootTab) -> Unit = { next ->
        barTab.value = next
        rootTab = next
    }

    // Stable callbacks keep the two home pages skippable when the shell
    // recomposes (a tab change, the bar state).
    val openSettings: () -> Unit = { dest = gearDestination(Dest.HISTORY) }
    val openApps: () -> Unit = { dest = Dest.APPS }
    val openPairing: () -> Unit = { dest = Dest.PAIRING }
    val historyListAllowed: () -> Boolean = { settledTab == RootTab.HISTORIAL }
    val toggleHideBalance: () -> Unit = {
        val hidden = !hideBalance
        hideBalance = hidden
        pairingStore.setHideBalance(hidden)
    }

    /** Forgets the linked account on this phone after the backend revoked it. */
    fun clearLinkedAccount() {
        EmailWatchSetting.stop(context)
        EmailWatchSetting.resetCursor(context)
        DeviceTokenStore(context).clear()
        EmailObservationsDb.get(context).clear()
        legalStore.clear()
        withdrawCodeSent = false
        pendingValidation = false
        pendingReceipt = false
        dest = Dest.SETTINGS
    }

    /**
     * The single gate in front of email validation. Everything else (Inicio,
     * Historial, QR) is local and never asks; this only decides where the
     * Validación entry points actually go.
     */
    fun requestValidation() {
        pendingReceipt = false
        if (LegalGate.canUseDataFeatures(legalStore.acceptedVersion())) {
            dest = Dest.VALIDATION
        } else {
            pendingValidation = true
            dest = Dest.LEGAL
        }
    }

    /** The same gate in front of receipt validation. */
    fun requestReceipt(parent: Dest) {
        receiptParent = parent
        pendingValidation = false
        if (LegalGate.canUseDataFeatures(legalStore.acceptedVersion())) {
            pendingReceipt = false
            launchReceiptScan()
        } else {
            pendingReceipt = true
            dest = Dest.LEGAL
        }
    }

    /** Opens the camera when there is a saved token; shows the unpaired dialog otherwise. */
    fun launchReceiptScan() {
        if (receiptBusy) return
        val stored = DeviceTokenStore(context).load()
        if (stored == null) {
            receiptUnpaired = true
            return
        }
        try {
            val launch = scannerLauncher ?: return
            launch()
        } catch (_: Exception) {
            receiptOutcome = ReceiptOutcome.Unavailable
        }
    }

    /** Handles the scanned receipt contents on the IO dispatcher. */
    fun onReceiptScanned(contents: String?) {
        if (contents == null || receiptBusy) return
        val stored = DeviceTokenStore(context).load()
        if (stored == null) {
            receiptUnpaired = true
            return
        }
        receiptBusy = true
        scope.launch {
            val outcome =
                withContext(Dispatchers.IO) {
                    try {
                        val client = BackendClient(signer = DeviceAttestation(context))
                        runCatching {
                            ensureDeviceAttestation(
                                context,
                                client,
                                stored.deviceId,
                                stored.token,
                            )
                        }
                        validateReceipt(context, client, stored.token, contents)
                    } catch (_: Exception) {
                        ReceiptOutcome.Unavailable
                    }
                }
            receiptOutcome = outcome
            receiptBusy = false
        }
    }

    /** Records the owner's update dismissal for this release. */
    fun dismissUpdate(info: AppVersionInfo) {
        UpdatePromptStore(context).dismiss(info.latest)
        showUpdate = false
    }

    /** System back inside the shell: gates first, then one level down. */
    fun handleBack() {
        if (dest == Dest.LEGAL && pendingReceipt) {
            pendingReceipt = false
            dest = receiptParent
        } else if (dest == Dest.LEGAL && pendingValidation) {
            pendingValidation = false
            dest = validationParent
        } else if (dest == Dest.VALIDATION) {
            dest = validationParent
        } else {
            backDestination(dest)?.let { dest = it }
        }
    }

    /** Saveable shell fields for `rememberSaveable`. */
    fun saveState(): ArrayList<Any?> =
        arrayListOf(
            dest.name,
            validationParent.name,
            receiptParent.name,
            pendingValidation,
            pendingReceipt,
            rootTab.name,
            showOnboarding,
            showUpdate,
            accessSettingsOpened,
        )

    /** Restores the saveable shell fields after process recreation. */
    fun restoreState(saved: List<Any?>) {
        dest = Dest.valueOf(saved[0] as String)
        validationParent = Dest.valueOf(saved[1] as String)
        receiptParent = Dest.valueOf(saved[2] as String)
        pendingValidation = saved[3] as Boolean
        pendingReceipt = saved[4] as Boolean
        rootTab = RootTab.valueOf(saved[5] as String)
        showOnboarding = saved[6] as Boolean
        showUpdate = saved[7] as Boolean
        accessSettingsOpened = saved[8] as Boolean
        barTab.value = rootTab
        settledTab = rootTab
    }
}
