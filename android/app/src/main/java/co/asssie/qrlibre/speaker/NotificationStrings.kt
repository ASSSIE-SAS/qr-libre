package co.asssie.qrlibre.speaker

/**
 * The localized copy of the foreground-service notification.
 *
 * The service reads it from its own resources, so the fixed notification
 * follows the per-app language like the rest of the app. [connected] keeps the
 * `%1$s` placeholder for the capture phone's name.
 */
data class SpeakerNotificationStrings(
    val title: String,
    val connected: String,
    val searching: String,
    val announcingLocal: String,
    val forwarding: String,
)
