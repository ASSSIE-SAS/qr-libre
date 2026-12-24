package co.asssie.qrlibre.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.asssie.qrlibre.R
import co.asssie.qrlibre.email.EmailWatchSetting
import co.asssie.qrlibre.email.clockTime

/**
 * "Offline since 10:42" while the running watch gets no answer from the
 * server, or null. Being linked is not the same as receiving payments.
 */
@Composable
internal fun emailWatchOfflineText(): String? {
    val context = LocalContext.current
    val setting = remember(context) { EmailWatchSetting(context) }
    val updates = remember(setting) { setting.offlineSinceUpdates() }
    val offlineSince by updates.collectAsStateWithLifecycle(initialValue = setting.offlineSince)
    return offlineSince?.let {
        stringResource(R.string.email_watch_offline_since, clockTime(context, it))
    }
}

/** What the home screen says while the email watch is on. */
@Composable
internal fun emailWatchOnText(): String = emailWatchOfflineText() ?: stringResource(R.string.hero_email_watch_on)
