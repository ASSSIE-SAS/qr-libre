package co.asssie.qrlibre.email

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How long without a good answer before the owner is told (firmware #102). */
internal const val OFFLINE_AFTER_MS = 120_000L

/**
 * Failures in a row also needed. A phone that slept for an hour wakes up with
 * an old "last success", and one failed look while the radio comes back is not
 * an outage.
 */
internal const val OFFLINE_MIN_FAILURES = 3

/** What one look at the server changed about the link. */
internal enum class LinkChange { NONE, LOST, RECOVERED }

/**
 * Decides when the email watch is really cut off from the server, so the app
 * never keeps saying "connected" while payments stop arriving.
 *
 * [startedAtMillis] counts as the last success: a watch that never got an
 * answer is also reported once the limit passes.
 */
internal class EmailWatchHealth(startedAtMillis: Long) {

    private var lastSuccess = startedAtMillis

    /** Looks that failed since the last good one. */
    var failures = 0
        private set

    /** When the last good answer came, only while the link is reported lost. */
    var offlineSince: Long? = null
        private set

    fun onSuccess(nowMillis: Long): LinkChange {
        val wasOffline = offlineSince != null
        lastSuccess = nowMillis
        failures = 0
        offlineSince = null
        return if (wasOffline) LinkChange.RECOVERED else LinkChange.NONE
    }

    fun onFailure(nowMillis: Long): LinkChange {
        failures++
        // A clock moved back must not hide an outage for hours.
        if (nowMillis < lastSuccess) lastSuccess = nowMillis
        if (offlineSince != null) return LinkChange.NONE
        if (failures < OFFLINE_MIN_FAILURES) return LinkChange.NONE
        if (nowMillis - lastSuccess < OFFLINE_AFTER_MS) return LinkChange.NONE
        offlineSince = lastSuccess
        return LinkChange.LOST
    }
}

/**
 * The state the running watch shares with the screens of the same process.
 * Null means no known outage, including when the watch is not running.
 */
internal object EmailWatchStatus {
    private val _offlineSince = MutableStateFlow<Long?>(null)
    val offlineSince: StateFlow<Long?> = _offlineSince.asStateFlow()

    fun publish(offlineSinceMillis: Long?) {
        _offlineSince.value = offlineSinceMillis
    }
}
