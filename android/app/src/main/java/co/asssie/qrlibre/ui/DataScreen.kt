package co.asssie.qrlibre.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.R
import co.asssie.qrlibre.appContainer
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.transfer.ImportSummary
import co.asssie.qrlibre.data.transfer.exportCaptures
import co.asssie.qrlibre.data.transfer.exportFileName
import co.asssie.qrlibre.data.transfer.parseImport
import co.asssie.qrlibre.data.transfer.readImportText
import co.asssie.qrlibre.domain.Capture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ExportFeedback { DONE, FAILED }

private sealed interface ImportFeedback {
    data class Done(val summary: ImportSummary) : ImportFeedback
    data object Failed : ImportFeedback
}

/**
 * The standalone "Datos" screen: export and import live in their own cards,
 * with the saved count and each result visible in place. The system document
 * picker still owns the destination; nothing is written without the owner's
 * confirmation.
 */
@Composable
internal fun DataScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val captures = remember(context) { context.appContainer.captures }
    val version by CaptureEvents.version.collectAsStateWithLifecycle()

    var rows by remember { mutableStateOf<List<Capture>?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<ExportFeedback?>(null) }
    var pendingExport by remember { mutableStateOf<List<Capture>?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importFeedback by remember { mutableStateOf<ImportFeedback?>(null) }

    LaunchedEffect(version) {
        rows = try {
            withContext(Dispatchers.IO) { captures.recentCaptures() }
        } catch (_: Exception) {
            // A failed read is unknown, not an empty history. The export
            // button stays disabled rather than claiming there is nothing.
            null
        }
    }

    val createDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        val snapshot = pendingExport
        pendingExport = null
        if (uri == null || snapshot == null) {
            exporting = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                try {
                    val document = exportCaptures(snapshot).toByteArray(Charsets.UTF_8)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(document)
                        out.flush()
                    } != null
                } catch (_: Exception) {
                    false
                }
            }
            exporting = false
            feedback = if (written) ExportFeedback.DONE else ExportFeedback.FAILED
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            importing = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    // The stream is read through the bounded reader: an
                    // oversized file fails with the friendly message instead
                    // of building an unbounded string in memory.
                    val parsed = context.contentResolver.openInputStream(uri)?.use { input ->
                        readImportText(input)?.let(::parseImport)
                    } ?: return@withContext null
                    captures
                        .importCaptures(parsed.captures)
                        .copy(invalid = parsed.invalid)
                } catch (_: Exception) {
                    null
                }
            }
            importing = false
            importFeedback = result?.let { ImportFeedback.Done(it) } ?: ImportFeedback.Failed
            if (result != null) CaptureEvents.notifyChanged()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_section_data),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.data_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlatCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_export),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_export_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val saved = rows
                    Text(
                        text = when {
                            saved == null -> stringResource(R.string.data_loading)
                            saved.isEmpty() -> stringResource(R.string.settings_export_empty)
                            else -> stringResource(R.string.data_export_count, saved.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            val snapshot = rows
                            if (!snapshot.isNullOrEmpty()) {
                                feedback = null
                                pendingExport = snapshot
                                exporting = true
                                try {
                                    createDocument.launch(
                                        exportFileName(System.currentTimeMillis()),
                                    )
                                } catch (_: Exception) {
                                    pendingExport = null
                                    exporting = false
                                    feedback = ExportFeedback.FAILED
                                }
                            }
                        },
                        enabled = !rows.isNullOrEmpty() && !exporting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                if (exporting) R.string.data_exporting else R.string.settings_export,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    when (feedback) {
                        ExportFeedback.DONE -> DataFeedback(
                            text = stringResource(R.string.settings_export_done),
                            success = true,
                        )

                        ExportFeedback.FAILED -> DataFeedback(
                            text = stringResource(R.string.settings_export_failed),
                            success = false,
                        )

                        null -> Unit
                    }
                }
            }

            FlatCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_import),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_import_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            importFeedback = null
                            importing = true
                            try {
                                openDocument.launch(arrayOf("*/*"))
                            } catch (_: Exception) {
                                importing = false
                                importFeedback = ImportFeedback.Failed
                            }
                        },
                        enabled = !importing,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                if (importing) R.string.data_importing else R.string.settings_import,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    when (val result = importFeedback) {
                        is ImportFeedback.Done -> DataFeedback(
                            text = stringResource(
                                R.string.settings_import_done,
                                result.summary.imported,
                                result.summary.skipped,
                                result.summary.invalid,
                            ),
                            success = true,
                        )

                        ImportFeedback.Failed -> DataFeedback(
                            text = stringResource(R.string.settings_import_failed),
                            success = false,
                        )

                        null -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun DataFeedback(text: String, success: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = if (success) QrLibreColors.Green else QrLibreColors.DangerText,
    )
}
