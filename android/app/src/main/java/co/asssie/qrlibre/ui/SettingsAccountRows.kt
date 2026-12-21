package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.ProfileStore

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
internal fun SettingsAccountProfileRow(
    name: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(QrLibreColors.Lime),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase().ifEmpty { "Q" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = QrLibreColors.OnLime,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_account_name_detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Suppress("FunctionNaming", "ktlint:standard:function-naming")
@Composable
internal fun SettingsAccountSection(
    showEmail: Boolean,
    validationConnected: Boolean,
    validationAvailable: Boolean,
    onOpenValidation: () -> Unit,
) {
    val context = LocalContext.current
    val profileStore = remember(context) { ProfileStore(context) }
    val defaultName = stringResource(R.string.profile_default_name)
    var accountName by remember(profileStore) {
        mutableStateOf(profileStore.name() ?: defaultName)
    }
    var showNameDialog by remember { mutableStateOf(false) }
    val rows =
        buildList<@Composable () -> Unit> {
            add {
                SettingsAccountProfileRow(
                    name = accountName,
                    onClick = { showNameDialog = true },
                )
            }
            if (showEmail) {
                add {
                    SettingsRow(
                        title = stringResource(R.string.settings_account_email),
                        detail =
                            stringResource(
                                if (validationConnected) {
                                    R.string.settings_account_email_connected
                                } else {
                                    R.string.settings_account_email_unlinked
                                },
                            ),
                        enabled = validationAvailable,
                        onClick = { if (validationAvailable) onOpenValidation() },
                    )
                }
            }
        }
    SettingsSectionCard(
        title = stringResource(R.string.settings_section_account),
        rows = rows,
    )
    SettingsAccountNameDialog(
        visible = showNameDialog,
        currentName = accountName,
        onDismiss = { showNameDialog = false },
        onConfirm = { newName ->
            profileStore.setDisplayName(newName)
            accountName = profileStore.name() ?: defaultName
            showNameDialog = false
        },
    )
}
