@file:Suppress("FunctionNaming", "ktlint:standard:function-naming") // Compose naming: composables use PascalCase.

package co.asssie.qrlibre.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.data.preferences.DeviceTokenStore
import co.asssie.qrlibre.data.preferences.ProfileStore

/**
 * The title block of the screen: big "Historial" headline (only on the ALL
 * tab, "Inicio" already answers with its hero), the disclaimer chip and the
 * trash/settings actions. On Historial it rides inside the pinned header so
 * the whole header stays still while only the rows move.
 */
@Composable
internal fun HistoryTitleRow(
    tab: HistoryTab,
    hasList: Boolean,
    onOpenSettings: () -> Unit,
    onClearRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settingsLabel = stringResource(R.string.settings_open)
    val clearLabel = stringResource(R.string.history_clear)
    if (tab == HistoryTab.ALL) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_headline_history),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasList) {
                    IconButton(
                        onClick = onClearRequested,
                        modifier =
                            Modifier
                                .size(48.dp)
                                .semantics {
                                    contentDescription = clearLabel
                                },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_trash),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier =
                        Modifier
                            .size(48.dp)
                            .semantics {
                                contentDescription = settingsLabel
                            },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            HistoryNoteChip()
        }
    } else {
        HomeTitleRow(
            onOpenSettings = onOpenSettings,
            onOpenNotifications = {},
            modifier = modifier,
        )
    }
}

/**
 * The Inicio/Cuentas header: brand and profile chip together on the left and
 * the notifications bell on the right, which opens the Historial tab.
 */
@Composable
internal fun HomeTitleRow(
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settingsLabel = stringResource(R.string.settings_open)
    val notificationsLabel = stringResource(R.string.notifications_open)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_splash_logo),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.width(10.dp))
        val context = LocalContext.current
        val fallbackName = stringResource(R.string.profile_default_name)
        val profileName =
            if (DeviceTokenStore(context).hasToken()) {
                ProfileStore(context).name() ?: fallbackName
            } else {
                fallbackName
            }
        ProfileChip(
            name = profileName,
            settingsLabel = settingsLabel,
            onClick = onOpenSettings,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onOpenNotifications,
            modifier =
                Modifier
                    .size(48.dp)
                    .semantics {
                        contentDescription = notificationsLabel
                    },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_bell),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun ProfileChip(
    name: String,
    settingsLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClickLabel = settingsLabel, onClick = onClick)
                .semantics { contentDescription = settingsLabel }
                .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(QrLibreColors.Lime),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase().ifEmpty { "Q" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = QrLibreColors.OnLime,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HistoryNoteChip() {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(QrLibreColors.LimeSoft)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bell),
            contentDescription = null,
            tint = QrLibreColors.OnLimeSoft,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.history_note),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = QrLibreColors.OnLimeSoft,
        )
    }
}

@Composable
private fun HistorySearchFilters(
    state: HistoryHeaderState,
    onQueryChange: (String) -> Unit,
    onAppFilterChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            placeholder = { Text(stringResource(R.string.history_search_hint)) },
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = state.appFilter.isBlank(),
                    onClick = { onAppFilterChange("") },
                    label = { Text(stringResource(R.string.history_filter_all)) },
                )
            }
            items(state.apps, key = { it }) { app ->
                FilterChip(
                    selected = state.appFilter == app,
                    onClick = { onAppFilterChange(if (state.appFilter == app) "" else app) },
                    label = { Text(app) },
                )
            }
        }
    }
}

/**
 * The pinned block of the Historial tab: title, search, app chips and count
 * band on an opaque floor, then a trailing fade strip over the scrolling rows.
 */
@Composable
internal fun HistoryPinnedHeader(
    state: HistoryHeaderState,
    onOpenSettings: () -> Unit,
    onClearRequested: () -> Unit,
    onQueryChange: (String) -> Unit,
    onAppFilterChange: (String) -> Unit,
) {
    val pageColor = MaterialTheme.colorScheme.background
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(pageColor)
                    .padding(bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HistoryTitleRow(
                tab = state.tab,
                hasList = state.hasList,
                onOpenSettings = onOpenSettings,
                onClearRequested = onClearRequested,
            )
            if (state.hasList) {
                HistorySearchFilters(
                    state = state,
                    onQueryChange = onQueryChange,
                    onAppFilterChange = onAppFilterChange,
                )
                if (state.toolbarCount > 0) {
                    Text(
                        text =
                            pluralStringResource(
                                R.plurals.history_all_count,
                                state.toolbarCount,
                                state.toolbarCount,
                            ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        // Fade strip: no background here so the gradient sits over the scrolling
        // rows, not over an opaque floor.
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(20.dp)
                .drawWithCache {
                    val fade =
                        Brush.verticalGradient(
                            colors = listOf(pageColor, Color.Transparent),
                        )
                    onDrawBehind { drawRect(fade) }
                },
        )
    }
}

/** State consumed by [HistoryPinnedHeader]. */
internal data class HistoryHeaderState(
    val tab: HistoryTab,
    val hasList: Boolean,
    val query: String,
    val apps: List<String>,
    val appFilter: String,
    val toolbarCount: Int,
)
