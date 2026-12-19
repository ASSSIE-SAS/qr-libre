package co.asssie.qrlibre.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.image.decodeQrFromImage
import co.asssie.qrlibre.data.preferences.PairingStore
import co.asssie.qrlibre.domain.breBMerchant
import co.asssie.qrlibre.domain.isBreBPayload
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The owner's own Bre-B collection code.
 *
 * With nothing stored the screen offers the ways in: the same embedded ZXing
 * scanner the pairing screen uses, pasting the bank's string, or importing a
 * screenshot with the system photo picker (which needs no storage permission).
 * Once a payload is stored it is painted as a large dark-on-white code and can
 * be replaced or removed. The payload is never parsed: whatever the bank issued
 * is what is stored and drawn. Only the import path shape-checks it first.
 */
@Composable
internal fun QrScreen(
    onOpenSettings: () -> Unit,
    onOpenReceipt: () -> Unit = {},
    share: BreBShare? = null,
    onShareConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PairingStore(context) }
    // A share stores the code before this screen is shown. Keying the state on
    // the share id re-reads it when the QR tab was already on screen.
    var code by remember(share?.id) { mutableStateOf(store.breBCode()) }
    var pasteOpen by remember(share?.id) { mutableStateOf(false) }
    var pasteText by remember(share?.id) { mutableStateOf("") }
    var invalid by remember(share?.id) { mutableStateOf(false) }
    var importError by remember(share?.id) {
        mutableStateOf(
            when (share?.outcome) {
                null, BreBShareOutcome.IMPORTED -> ImportError.NONE
                BreBShareOutcome.NOT_BREB -> ImportError.SHARE
                BreBShareOutcome.IMAGE_UNREADABLE -> ImportError.SHARE_IMAGE
            },
        )
    }

    var pendingCandidate by remember { mutableStateOf<String?>(null) }
    var confirmOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<BreBAuthError?>(null) }

    // Imported payloads are held to the Bre-B shape. The code that was scanned
    // or pasted keeps the existing, looser contract.
    fun completeSave(candidate: String) {
        if (store.saveBreBCode(candidate)) {
            code = store.breBCode()
            pasteOpen = false
            pasteText = ""
            invalid = false
            importError = ImportError.NONE
            authError = null
        } else {
            importError = ImportError.IMAGE
        }
    }

    // The QR is not rewritten between the dialog and the device check, so a
    // cancelled prompt leaves the stored code untouched.
    fun authenticate(
        titleRes: Int,
        onSuccess: () -> Unit,
    ) {
        authError = null
        val activity = context as? FragmentActivity
        if (activity == null) {
            authError = BreBAuthError.UNAVAILABLE
            return
        }
        authenticateToChangeBreb(
            activity = activity,
            titleRes = titleRes,
            onSuccess = onSuccess,
            onError = { authError = it },
        )
    }

    /** True when the candidate was handled (saved, rejected or prompted). */
    fun requestSave(candidate: String): Boolean {
        if (!isBreBPayload(candidate)) {
            importError = ImportError.IMAGE
            return true
        }
        // A share that lands while a confirmation is up must not swap the
        // payload under the open prompt; the owner finishes this one first.
        if (confirmOpen || deleteOpen) return false
        if (!breBSaveNeedsConfirmation(store.breBCode(), store.breBCodeChangedAt())) {
            completeSave(candidate)
            return true
        }
        authError = null
        pendingCandidate = candidate
        confirmOpen = true
        return true
    }

    val saveImported: (String?) -> Unit = { candidate ->
        if (candidate != null) requestSave(candidate) else importError = ImportError.IMAGE
    }
    // The photo picker hands out a readable content URI, so the image is read
    // through the content resolver with no storage permission at all.
    val pick =
        rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val decoded = withContext(Dispatchers.IO) { decodeQrFromImage(context, uri) }
                saveImported(decoded)
            }
        }
    val launchPicker: () -> Unit = {
        invalid = false
        importError = ImportError.NONE
        try {
            pick.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        } catch (_: Exception) {
            // No photo picker to handle the request. Nothing is read or stored.
            importError = ImportError.IMAGE
        }
    }

    // The scanner activity owns the camera permission prompt, exactly as it
    // does on the pairing screen. A cancelled scan changes nothing.
    val scanOptions =
        remember(context) {
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(context.getString(R.string.breb_qr_scan_prompt))
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        }
    val scan =
        rememberLauncherForActivityResult(ScanContract()) { result ->
            val contents = result.contents ?: return@rememberLauncherForActivityResult
            if (isBreBPayload(contents)) requestSave(contents) else invalid = true
        }
    val launchScan: () -> Unit = {
        invalid = false
        importError = ImportError.NONE
        try {
            scan.launch(scanOptions)
        } catch (_: Exception) {
            // No scanner activity to handle the request.
            invalid = true
        }
    }
    val savePasted: () -> Unit = {
        if (isBreBPayload(pasteText)) requestSave(pasteText) else invalid = true
    }

    LaunchedEffect(share?.id) {
        val current = share ?: return@LaunchedEffect
        val candidate = current.payload
        // The activity keeps this share until it is consumed. Without this the
        // effect ran again on every visit to the tab and reopened the prompt.
        val handled =
            if (current.outcome == BreBShareOutcome.IMPORTED && candidate != null) {
                requestSave(candidate)
            } else {
                true
            }
        if (handled) onShareConsumed()
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // The floating bar overlays this screen too: the last control
                // must clear the pill, the fade band and the navigation inset.
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom =
                        FloatingBarClearance +
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
    ) {
        QrHeader(onOpenSettings = onOpenSettings)
        Spacer(Modifier.height(16.dp))

        val storedCode = code
        if (storedCode == null) {
            QrEmptyCard(
                pasteOpen = pasteOpen,
                pasteText = pasteText,
                invalid = invalid,
                importError = importError,
                onScan = launchScan,
                onPasteToggle = {
                    pasteOpen = !pasteOpen
                    invalid = false
                    importError = ImportError.NONE
                },
                onPasteTextChange = {
                    pasteText = it
                    invalid = false
                },
                onSavePaste = savePasted,
                onImport = launchPicker,
            )
        } else {
            QrStoredCard(
                storedCode = storedCode,
                invalid = invalid,
                importError = importError,
                onScan = launchScan,
                onDelete = {
                    authError = null
                    deleteOpen = true
                },
            )
        }
        Spacer(Modifier.height(16.dp))
        FlatCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.receipt_validation_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.receipt_validation_settings_detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onOpenReceipt,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_qr),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.receipt_validation_title),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        if (confirmOpen && pendingCandidate != null) {
            ConfirmBrebDialog(
                current = breBMerchant(store.breBCode() ?: ""),
                candidate = breBMerchant(pendingCandidate!!),
                onDismiss = {
                    confirmOpen = false
                    pendingCandidate = null
                    authError = null
                },
                onConfirm = {
                    // Pin the exact payload before the prompt is shown: a
                    // share arriving while it is up cannot change what the
                    // successful check saves.
                    val target = pendingCandidate
                    if (target != null) {
                        authenticate(R.string.breb_confirm_title) {
                            completeSave(target)
                            confirmOpen = false
                            pendingCandidate = null
                        }
                    }
                },
                error = authError,
            )
        }
        if (deleteOpen) {
            ConfirmBrebDeleteDialog(
                current = breBMerchant(store.breBCode() ?: ""),
                onDismiss = {
                    deleteOpen = false
                    authError = null
                },
                onConfirm = {
                    authenticate(R.string.breb_confirm_delete_title) {
                        store.clearBreBCode()
                        code = null
                        pasteOpen = false
                        pasteText = ""
                        invalid = false
                        importError = ImportError.NONE
                        deleteOpen = false
                    }
                },
                error = authError,
            )
        }
    }
}
