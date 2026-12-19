package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.SpeakerCredit
import co.asssie.qrlibre.domain.Capture
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One stored capture inside the "Historial" tab: app, date and time, and a
 * three-line preview. This tab lists credits, debits and marketing alike; only
 * "Hoy" reads through the credit rule.
 */
@Composable
internal fun CaptureListRow(
    capture: Capture,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = captureLabel(capture)
    FlatCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        onClickLabel = stringResource(R.string.history_open_detail),
                        onClick = onOpen,
                    ).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(QrLibreColors.LimeSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text =
                            capture.app
                                .trim()
                                .take(1)
                                .uppercase()
                                .ifEmpty { "?" },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = capture.app,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatTimestamp(capture.epochMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (label != CaptureLabel.NONE) {
                    Spacer(Modifier.width(8.dp))
                    CaptureLabelPill(stringResource(captureLabelText(label)))
                }
            }
            Text(
                text = capture.body.ifEmpty { capture.title },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 46.dp),
            )
        }
    }
}

@Composable
internal fun SpeakerCreditRow(
    credit: SpeakerCredit,
    hideBalance: Boolean,
    modifier: Modifier = Modifier,
) {
    FlatCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(QrLibreColors.LimeSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text =
                        credit.app
                            .trim()
                            .take(1)
                            .uppercase()
                            .ifEmpty { "?" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = credit.app,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatTimestamp(credit.epochMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = heroAmountText(credit.amountMinor, hideBalance),
                style =
                    MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                    ),
                color = QrLibreColors.Text,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CaptureLabelPill(text: String) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun captureLabelText(label: CaptureLabel): Int =
    when (label) {
        CaptureLabel.UNVERIFIED -> R.string.history_label_unverified
        CaptureLabel.EMAIL -> R.string.history_label_email
        CaptureLabel.IMPORTED -> R.string.history_label_imported
        CaptureLabel.RECEIPT -> R.string.history_label_receipt
        CaptureLabel.NONE -> error("no label")
    }

private fun formatTimestamp(epochMs: Long): String = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(epochMs))
