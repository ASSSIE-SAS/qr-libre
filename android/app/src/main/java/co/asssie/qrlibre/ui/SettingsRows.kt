package co.asssie.qrlibre.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.BuildConfig
import co.asssie.qrlibre.R
import co.asssie.qrlibre.pairing.PairingSummary
import java.util.Locale

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState

    data object Checking : UpdateCheckState

    data object UpToDate : UpdateCheckState

    data object Failed : UpdateCheckState

    data object Offline : UpdateCheckState
}

@Composable
internal fun HourChipRow(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val state =
        rememberLazyListState(
            initialFirstVisibleItemIndex = (selected - 4).coerceAtLeast(0),
        )
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items((0..23).toList()) { hour ->
            FilterChip(
                selected = hour == selected,
                onClick = { onSelect(hour) },
                label = { Text(formatDayStartHour(hour)) },
            )
        }
    }
}

@Composable
internal fun SettingsSectionCard(
    title: String,
    rows: List<@Composable () -> Unit>,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                row()
                if (index < rows.lastIndex) SettingsDivider()
            }
        }
    }
}

/** A value that comes from the paired capture phone and cannot be edited here. */
@Composable
internal fun SettingsReadOnlyRow(
    title: String,
    detail: String?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ValidationSettingsRow(
    validationConnected: Boolean,
    validationAvailable: Boolean,
    onOpenValidation: () -> Unit,
) {
    SettingsRow(
        title = stringResource(R.string.validation_title),
        detail =
            stringResource(
                when {
                    validationConnected -> R.string.validation_detail_connected
                    validationAvailable -> R.string.validation_detail
                    else -> R.string.settings_coming_soon
                },
            ),
        enabled = validationAvailable,
        onClick = { if (validationAvailable) onOpenValidation() },
    )
}

@Composable
internal fun ReceiptSettingsRow(onOpenReceipt: () -> Unit) {
    SettingsRow(
        title = stringResource(R.string.receipt_validation_title),
        detail = stringResource(R.string.receipt_validation_settings_detail),
        onClick = onOpenReceipt,
    )
}

@Composable
internal fun PairingSettingsRow(
    pairingAvailable: Boolean,
    pairing: PairingSummary,
    onOpenPairing: () -> Unit,
) {
    SettingsRow(
        title = stringResource(R.string.pairing_title),
        detail =
            if (pairingAvailable) {
                pairingSettingsDetail(pairing)
            } else {
                stringResource(R.string.settings_coming_soon)
            },
        enabled = pairingAvailable,
        onClick = { if (pairingAvailable) onOpenPairing() },
    )
}

@Composable
internal fun DisplaySettingsRow(
    displayId: String?,
    onOpenDisplay: () -> Unit,
) {
    SettingsRow(
        title = stringResource(R.string.display_title),
        detail =
            if (displayId != null) {
                stringResource(R.string.display_settings_paired, displayId)
            } else {
                stringResource(R.string.display_settings_unpaired)
            },
        onClick = onOpenDisplay,
    )
}

internal fun formatDayStartHour(hour: Int): String = String.format(Locale.ROOT, "%02d:00", hour)

@Composable
internal fun SettingsRow(
    title: String,
    onClick: () -> Unit,
    detail: String? = null,
    enabled: Boolean = true,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    detail: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // The row owns the toggle and its accessibility state; the switch is
        // only its visual indicator, so it is not focusable on its own.
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
internal fun SettingsUpdateCheckRow(
    updateCheck: UpdateCheckState,
    onCheck: () -> Unit,
) {
    SettingsRow(
        title = stringResource(R.string.settings_check_updates),
        detail =
            when (updateCheck) {
                UpdateCheckState.Idle ->
                    stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)
                UpdateCheckState.Checking ->
                    stringResource(R.string.settings_update_checking)
                UpdateCheckState.UpToDate ->
                    stringResource(
                        R.string.settings_update_up_to_date,
                        BuildConfig.VERSION_NAME,
                    )
                UpdateCheckState.Failed ->
                    stringResource(R.string.settings_update_failed)
                UpdateCheckState.Offline ->
                    stringResource(R.string.settings_update_offline)
            },
        enabled = updateCheck != UpdateCheckState.Checking,
        onClick = onCheck,
    )
}
