package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The three legal documents, shipped as plain text in `res/raw`. The body is
 * Spanish only (the Spanish version prevails); [labelRes] is the translated
 * tab label.
 */
internal enum class LegalDocument(val labelRes: Int, val rawRes: Int) {
    AVISO(R.string.legal_aviso, R.raw.legal_aviso),
    TERMINOS(R.string.legal_terminos, R.raw.legal_terminos),
    POLITICA(R.string.legal_politica, R.raw.legal_politica),
}

/**
 * Aviso, Términos and Política in one screen.
 *
 * When [gate] is true the user arrived here because a data feature (email
 * validation) needs an accepted legal version: «Acepto» accepts, «Ahora no»
 * returns without accepting. Otherwise the screen is read-only and only
 * offers «Volver». The selected document survives rotation via
 * [rememberSaveable]; the raw text is re-read only when the selection changes.
 *
 * A missing or empty `res/raw` file shows [R.string.legal_unavailable] instead
 * of crashing.
 */
@Composable
internal fun LegalScreen(
    acceptedVersion: Int,
    acceptedAt: Long,
    gate: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onBack: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(LegalDocument.AVISO) }
    val context = LocalContext.current
    val body = remember(selected) {
        runCatching {
            context.resources.openRawResource(selected.rawRes).bufferedReader().use { it.readText() }
        }.getOrNull().orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BackHeader(
            onBack = onBack,
            title = stringResource(R.string.legal_title),
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
        )
        if (acceptedVersion > 0) {
            Text(
                text = stringResource(
                    R.string.legal_accepted,
                    formatAcceptedDate(acceptedAt),
                    acceptedVersion,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LegalDocument.entries.forEach { document ->
                val isSelected = document == selected
                Text(
                    text = stringResource(document.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) QrLibreColors.Text else QrLibreColors.Muted,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.large)
                        .background(if (isSelected) QrLibreColors.LimeSoft else Color.Transparent)
                        .clickable { selected = document }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(MaterialTheme.shapes.large)
                .background(QrLibreColors.Page)
                .border(1.dp, QrLibreColors.Divider, MaterialTheme.shapes.large),
        ) {
            if (body.isBlank()) {
                Text(
                    text = stringResource(R.string.legal_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = QrLibreColors.Muted,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                ) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                        ),
                        color = QrLibreColors.CodeText,
                    )
                }
            }
        }
        if (gate) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDecline) {
                    Text(stringResource(R.string.legal_decline))
                }
                Button(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.legal_accept))
                }
            }
        } else {
            TextButton(
                onClick = onBack,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.legal_back))
            }
        }
    }
}

private fun formatAcceptedDate(epochMs: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(epochMs))
