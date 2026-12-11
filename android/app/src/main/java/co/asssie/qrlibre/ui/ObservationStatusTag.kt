package co.asssie.qrlibre.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.network.ObservationStatus
/**
 * The tag an email observation carries in the validation list. A verified one
 * has none; everything else says plainly that it is not a verified payment.
 */
internal enum class ObservationTag { NONE, UNVERIFIED, STALE }

internal fun observationTag(status: ObservationStatus): ObservationTag = when (status) {
    ObservationStatus.VERIFIED -> ObservationTag.NONE
    ObservationStatus.STALE -> ObservationTag.STALE
    ObservationStatus.UNVERIFIED -> ObservationTag.UNVERIFIED
}

@StringRes
internal fun observationTagText(tag: ObservationTag): Int? = when (tag) {
    ObservationTag.NONE -> null
    ObservationTag.UNVERIFIED -> R.string.history_label_unverified
    ObservationTag.STALE -> R.string.validation_tag_stale
}

@Composable
internal fun ObservationStatusTag(status: ObservationStatus, modifier: Modifier = Modifier) {
    val text = observationTagText(observationTag(status)) ?: return
    Box(
        modifier = modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}
