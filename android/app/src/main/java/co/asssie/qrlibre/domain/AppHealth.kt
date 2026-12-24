package co.asssie.qrlibre.domain

/** The link to the second phone that plays the announcements (#16). */
internal enum class SpeakerLink(
    val wire: String,
) {
    UNPAIRED("unpaired"),
    SEARCHING("searching"),
    CONNECTED("connected"),
    ;

    companion object {
        /** No peer stored: unpaired. A stored peer is connected or searching. */
        fun of(
            hasPeer: Boolean,
            linked: Boolean,
        ): SpeakerLink =
            when {
                !hasPeer -> UNPAIRED
                linked -> CONNECTED
                else -> SEARCHING
            }
    }
}

/**
 * The phone settings that can stop QR Libre from announcing a payment even
 * without a crash: what `PUT /v1/me/app-state` reports (#16).
 */
internal data class AppHealthState(
    val notificationAccess: Boolean,
    val postNotifications: Boolean,
    val batteryUnrestricted: Boolean,
    val speaker: SpeakerLink,
) {
    /** A stable key: equal states report once a day, a change right away. */
    fun key(): String =
        listOf(notificationAccess, postNotifications, batteryUnrestricted, speaker.wire)
            .joinToString(",")
}

internal const val APP_HEALTH_REPORT_INTERVAL_MS = 24L * 60 * 60 * 1000

/** Reports when the state changed or the last report is a day old. */
internal fun shouldReportAppHealth(
    currentKey: String,
    lastKey: String?,
    lastSentAtMs: Long,
    nowMs: Long,
): Boolean = currentKey != lastKey || nowMs - lastSentAtMs >= APP_HEALTH_REPORT_INTERVAL_MS
