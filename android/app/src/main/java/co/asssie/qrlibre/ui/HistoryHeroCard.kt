package co.asssie.qrlibre.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.asssie.qrlibre.R
import co.asssie.qrlibre.notifications.ListenerUiState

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
        ListenerUiState.PERMISSION_MISSING ->
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topTabs?.invoke()
                PermissionCard(onOpenNotificationSettings = onOpenNotificationSettings)
            }

        ListenerUiState.NO_APPS ->
            Column(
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

        ListenerUiState.CONNECTING ->
            if (showsHeroWhileConnecting(connectingGraceExpired)) {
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

        ListenerUiState.ACTIVE ->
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
                topTabs = topTabs,
                onSelectTab = onSelectTab,
                onOpenSettings = onOpenSettings,
                onOpenReceipt = onOpenReceipt,
                detailsExpanded = detailsExpanded,
                onOpenDetails = onOpenDetails,
            )
    }
}
