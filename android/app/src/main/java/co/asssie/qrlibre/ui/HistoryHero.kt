package co.asssie.qrlibre.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.notifications.ListenerUiState
import co.asssie.qrlibre.pairing.SpeakerConnection

/**
 * The speaker's hero: this phone sounds, it never captures. It shows the link
 * state and the totals built from the verified amounts it received locally.
 */
@Composable
internal fun SpeakerHero(
    connection: SpeakerConnection,
    peerName: String?,
    todayTotal: Long?,
    todayCount: Long?,
    weekTotal: Long?,
    weekCount: Long?,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    topTabs: (@Composable () -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    detailsExpanded: Boolean = false,
    onOpenDetails: () -> Unit = {},
) {
    val connected = connection == SpeakerConnection.CONNECTED
    val statusText = when (connection) {
        SpeakerConnection.CONNECTED ->
            peerName?.takeIf { it.isNotBlank() }?.let { name ->
                stringResource(R.string.hero_speaker_linked, name)
            } ?: stringResource(R.string.pairing_speaker_link_connected)

        SpeakerConnection.CONNECTING,
        SpeakerConnection.DISCONNECTED,
        SpeakerConnection.IDLE,
        -> peerName?.takeIf { it.isNotBlank() }?.let { name ->
            stringResource(R.string.hero_speaker_searching_peer, name)
        } ?: if (connection == SpeakerConnection.IDLE) {
            stringResource(R.string.hero_speaker_unpaired)
        } else {
            stringResource(R.string.hero_speaker_searching)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(
                    topStart = 0.dp,
                    topEnd = 28.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 24.dp,
                ),
            )
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        topTabs?.invoke()
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SpeakerStatusChip(connected = connected, text = statusText)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_label_today),
                    style = MaterialTheme.typography.titleSmall,
                    color = QrLibreColors.Muted,
                )
                Spacer(Modifier.weight(1f))
                val toggleLabel = stringResource(
                    if (hideBalance) R.string.hero_show_balance else R.string.hero_hide_balance,
                )
                IconButton(
                    onClick = onToggleHideBalance,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = toggleLabel
                        },
                ) {
                    Icon(
                        painter = painterResource(
                            if (hideBalance) R.drawable.ic_eye_off else R.drawable.ic_eye,
                        ),
                        contentDescription = null,
                        tint = QrLibreColors.Muted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Text(
                text = todayTotal?.let { heroAmountText(it, hideBalance) } ?: "—",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 44.sp,
                    lineHeight = 48.sp,
                    letterSpacing = (-1.5).sp,
                ),
                color = QrLibreColors.Text,
                maxLines = 1,
            )
            DetailsLink(onClick = onOpenDetails, expanded = detailsExpanded)
        }
    }
}

@Composable
internal fun SpeakerStatusChip(connected: Boolean, text: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (connected) QrLibreColors.LimeSoft else QrLibreColors.Elevated)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (connected) QrLibreColors.Green else QrLibreColors.Muted),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (connected) {
                QrLibreColors.OnLimeSoft
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
internal fun HeroCard(
    status: ListenerUiState,
    emailOnly: Boolean,
    emailWatch: Boolean,
    todayTotal: Long?,
    todayCount: Long?,
    weekTotal: Long?,
    weekCount: Long?,
    selectedApps: Int,
    announcingLocally: Boolean,
    peerName: String?,
    speakerLinked: Boolean,
    displayBonded: Boolean,
    displayLinked: Boolean,
    localFallbackEnabled: Boolean,
    hideBalance: Boolean,
    onToggleHideBalance: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    connectingGraceExpired: Boolean = false,
    topTabs: (@Composable () -> Unit)? = null,
    onSelectTab: ((RootTab) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onOpenReceipt: (() -> Unit)? = null,
    detailsExpanded: Boolean = false,
    onOpenDetails: () -> Unit = {},
) {
    // The lite edition has no listener to set up: its money arrives through
    // the email watch, so the panel is always the money summary.
    if (emailOnly) {
        ActiveSummary(
            todayTotal = todayTotal,
            todayCount = todayCount,
            weekTotal = weekTotal,
            weekCount = weekCount,
            selectedApps = selectedApps,
            announcingLocally = announcingLocally,
            peerName = peerName,
            speakerLinked = speakerLinked,
            displayBonded = displayBonded,
            displayLinked = displayLinked,
            localFallbackEnabled = localFallbackEnabled,
            hideBalance = hideBalance,
            onToggleHideBalance = onToggleHideBalance,
            emailOnly = true,
            emailWatch = emailWatch,
            topTabs = topTabs,
            onSelectTab = onSelectTab,
            onOpenSettings = onOpenSettings,
            onOpenReceipt = onOpenReceipt,
            detailsExpanded = detailsExpanded,
            onOpenDetails = onOpenDetails,
        )
        return
    }
    when (status) {
        ListenerUiState.PERMISSION_MISSING -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            topTabs?.invoke()
            PermissionCard(onOpenNotificationSettings = onOpenNotificationSettings)
        }

        ListenerUiState.NO_APPS -> Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            topTabs?.invoke()
            SetupCard(
                title = stringResource(R.string.apps_headline),
                body = stringResource(R.string.apps_explanation),
                actionLabel = stringResource(R.string.hero_no_apps_action),
                onAction = onOpenApps,
            )
        }

        ListenerUiState.CONNECTING -> if (showsHeroWhileConnecting(connectingGraceExpired)) {
            // The stored totals do not need the listener, so the hero stays
            // up while the system binds it: the eye answers on the first tap
            // and the status line says where things stand.
            ActiveSummary(
                todayTotal = todayTotal,
                todayCount = todayCount,
                weekTotal = weekTotal,
                weekCount = weekCount,
                selectedApps = selectedApps,
                announcingLocally = announcingLocally,
                peerName = peerName,
                speakerLinked = speakerLinked,
                displayBonded = displayBonded,
                displayLinked = displayLinked,
                localFallbackEnabled = localFallbackEnabled,
                hideBalance = hideBalance,
                onToggleHideBalance = onToggleHideBalance,
                connecting = true,
                topTabs = topTabs,
                onSelectTab = onSelectTab,
                onOpenSettings = onOpenSettings,
                onOpenReceipt = onOpenReceipt,
                detailsExpanded = detailsExpanded,
                onOpenDetails = onOpenDetails,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                topTabs?.invoke()
                StatusCard(
                title = stringResource(R.string.hero_connecting),
                    body = stringResource(R.string.hero_connecting_body),
                    actionLabel = stringResource(R.string.hero_connecting_action),
                    onAction = onOpenNotificationSettings,
                )
            }
        }

        ListenerUiState.ACTIVE -> ActiveSummary(
            todayTotal = todayTotal,
            todayCount = todayCount,
            weekTotal = weekTotal,
            weekCount = weekCount,
            selectedApps = selectedApps,
            announcingLocally = announcingLocally,
            peerName = peerName,
            speakerLinked = speakerLinked,
            displayBonded = displayBonded,
            displayLinked = displayLinked,
            localFallbackEnabled = localFallbackEnabled,
            hideBalance = hideBalance,
            onToggleHideBalance = onToggleHideBalance,
            topTabs = topTabs,
            onSelectTab = onSelectTab,
            onOpenSettings = onOpenSettings,
            onOpenReceipt = onOpenReceipt,
            detailsExpanded = detailsExpanded,
            onOpenDetails = onOpenDetails,
        )
    }
}

/** Compact permission card: the single primary action is the system grant. */
@Composable
internal fun PermissionCard(onOpenNotificationSettings: () -> Unit) {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.permission_missing_headline),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.permission_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onOpenNotificationSettings,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(stringResource(R.string.permission_grant_action))
            }
        }
    }
}

/** Compact first-run card with one primary setup action. */
@Composable
internal fun SetupCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    FlatCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onAction,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}
